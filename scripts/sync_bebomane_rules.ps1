<#
.SYNOPSIS
    bebomane-rules リポジトリの静的コンテンツを app/src/main/assets/bebomane-rules/ へ同期するスクリプト。

.DESCRIPTION
    - デフォルトでは GitHub の bebomane-rules リポジトリを浅くクローンして同期します。
    - -SourcePath を指定した場合は、そのローカルディレクトリから同期します。
    - package.json に scripts.build がある場合は npm ci && npm run build -- --base ./ を実行し、
      生成された dist/ の中身をコピーします。静的構成の場合はリポジトリ直下のファイルをコピーします。
    - Service Worker (sw.js) や開発用ファイルはアプリ内アセットには含めません。
#>
[CmdletBinding()]
param(
    [string]$Ref = "main",
    [string]$SourcePath = "",
    [string]$RepoUrl = "https://github.com/cogito-droidk/bebomane-rules.git"
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

$repoRoot = Split-Path -Parent $PSScriptRoot
$targetDir = Join-Path $repoRoot "app\src\main\assets\bebomane-rules"
$tempCloneDir = $null

function Invoke-CheckedCommand {
    param(
        [string]$FilePath,
        [string[]]$Arguments,
        [string]$WorkingDirectory = ""
    )
    if (-not [string]::IsNullOrWhiteSpace($WorkingDirectory)) {
        Push-Location $WorkingDirectory
    }
    try {
        & $FilePath @Arguments
        if ($LASTEXITCODE -ne 0) {
            throw "Command failed ($LASTEXITCODE): $FilePath $($Arguments -join ' ')"
        }
    } finally {
        if (-not [string]::IsNullOrWhiteSpace($WorkingDirectory)) {
            Pop-Location
        }
    }
}

try {
    if ([string]::IsNullOrWhiteSpace($SourcePath)) {
        $tempCloneDir = Join-Path $env:TEMP ("bebomane-rules-sync-" + [guid]::NewGuid().ToString("N"))
        Write-Host "Cloning $RepoUrl (ref: $Ref)..."
        Invoke-CheckedCommand -FilePath "git" -Arguments @("clone", "--depth", "1", "--branch", $Ref, $RepoUrl, $tempCloneDir)
        $effectiveSource = $tempCloneDir
    } else {
        if (-not (Test-Path -LiteralPath $SourcePath)) {
            throw "SourcePath does not exist: $SourcePath"
        }
        $effectiveSource = (Resolve-Path -LiteralPath $SourcePath).Path
        Write-Host "Syncing from local path: $effectiveSource"
    }

    # コミットハッシュの取得（git リポジトリでない場合は unknown）
    $commitHash = "unknown"
    $gitDir = Join-Path $effectiveSource ".git"
    if (Test-Path -LiteralPath $gitDir) {
        $revOutput = & git -C $effectiveSource rev-parse HEAD 2>$null
        if ($LASTEXITCODE -eq 0 -and -not [string]::IsNullOrWhiteSpace($revOutput)) {
            $commitHash = $revOutput.Trim()
        }
    }

    # ビルド構成の判定（Vite / React 等で package.json に build スクリプトがある場合）
    $copyRoot = $effectiveSource
    $packageJsonPath = Join-Path $effectiveSource "package.json"
    if (Test-Path -LiteralPath $packageJsonPath) {
        $pkg = Get-Content -LiteralPath $packageJsonPath -Raw -Encoding UTF8 | ConvertFrom-Json
        if ($null -ne $pkg.scripts -and $null -ne $pkg.scripts.build) {
            Write-Host "Detected package.json build script. Running npm ci and build..."
            Invoke-CheckedCommand -FilePath "npm" -Arguments @("ci") -WorkingDirectory $effectiveSource
            Invoke-CheckedCommand -FilePath "npm" -Arguments @("run", "build", "--", "--base", "./") -WorkingDirectory $effectiveSource
            $distDir = Join-Path $effectiveSource "dist"
            if (-not (Test-Path -LiteralPath $distDir)) {
                throw "Build completed, but dist/ directory was not found."
            }
            $copyRoot = $distDir
        }
    }

    # 出力先を初期化
    if (Test-Path -LiteralPath $targetDir) {
        Remove-Item -LiteralPath $targetDir -Recurse -Force
    }
    New-Item -ItemType Directory -Path $targetDir -Force | Out-Null

    $excludedExactNames = @(
        "sw.js",
        "README.md",
        "package.json",
        "package-lock.json",
        "pnpm-lock.yaml",
        "yarn.lock"
    )
    $excludedDirNames = @(".git", ".github", "node_modules", "scripts")

    $allFiles = Get-ChildItem -LiteralPath $copyRoot -Recurse -File
    $copiedCount = 0

    foreach ($file in $allFiles) {
        $relativePath = $file.FullName.Substring($copyRoot.Length).TrimStart('\', '/')
        $segments = $relativePath -split '[\\/]'

        # ドットファイル・ドットディレクトリ・除外ディレクトリをスキップ
        $skip = $false
        for ($i = 0; $i -lt ($segments.Length - 1); $i++) {
            $dirName = $segments[$i]
            if ($dirName.StartsWith(".") -or ($excludedDirNames -contains $dirName)) {
                $skip = $true
                break
            }
        }
        if ($skip) { continue }

        $fileName = $file.Name
        if ($fileName.StartsWith(".") -or
            ($excludedExactNames -contains $fileName) -or
            ($file.Extension -ieq ".md") -or
            ($file.Extension -ieq ".py")) {
            continue
        }

        $destFile = Join-Path $targetDir $relativePath
        $destParent = Split-Path -Parent $destFile
        if (-not (Test-Path -LiteralPath $destParent)) {
            New-Item -ItemType Directory -Path $destParent -Force | Out-Null
        }
        Copy-Item -LiteralPath $file.FullName -Destination $destFile -Force
        $copiedCount++
    }

    $indexHtml = Join-Path $targetDir "index.html"
    if (-not (Test-Path -LiteralPath $indexHtml)) {
        throw "Required file index.html was not found in output directory: $targetDir"
    }

    Write-Host "Synced $copiedCount files to $targetDir (commit: $commitHash)."
} finally {
    if (-not [string]::IsNullOrWhiteSpace($tempCloneDir) -and (Test-Path -LiteralPath $tempCloneDir)) {
        Remove-Item -LiteralPath $tempCloneDir -Recurse -Force -ErrorAction SilentlyContinue
    }
}
