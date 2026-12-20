#!/usr/bin/env bash
# Antigravity クラウド環境向けの初回自動セットアップスクリプト
# (.agents/environment.json の install から新規セッション開始時に自動実行される)
#
# 主な処理:
# 1. 非対話シェルでも環境変数 (ANDROID_HOME / JAVA_HOME / PATH) が読まれるよう ~/.bashrc を整備
# 2. クラウド環境からの Maven Central アクセス時の HTTP 429 回避用 Gradle init script を配置
# 3. 必要な Android SDK コンポーネント (build-tools;36.0.0 / platforms;android-36) を確認・導入
# 4. Gradle Wrapper と主要依存ライブラリを事前解決 (ウォームアップ)

set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$REPO_ROOT"

# 1. ~/.bashrc の非対話早期リターンガード除去と環境変数の冪等登録
touch "$HOME/.bashrc"
sed -i '/case \$- in/,/esac/d' "$HOME/.bashrc" 2>/dev/null || true

ensure_bashrc_line() {
  local line="$1"
  grep -qxF "$line" "$HOME/.bashrc" || printf '%s\n' "$line" >> "$HOME/.bashrc"
}

if [[ -n "${ANDROID_HOME:-}" ]]; then
  ensure_bashrc_line "export ANDROID_HOME=\"${ANDROID_HOME}\""
  ensure_bashrc_line "export PATH=\"\$ANDROID_HOME/cmdline-tools/latest/bin:\$ANDROID_HOME/platform-tools:\$PATH\""
elif [[ -d "/opt/android-sdk" ]]; then
  export ANDROID_HOME="/opt/android-sdk"
  export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"
  ensure_bashrc_line 'export ANDROID_HOME="/opt/android-sdk"'
  ensure_bashrc_line 'export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"'
fi

if [[ -n "${JAVA_HOME:-}" ]]; then
  ensure_bashrc_line "export JAVA_HOME=\"${JAVA_HOME}\""
fi

# 2. Maven Central レート制限 (HTTP 429) 回避用の Gradle init script を冪等配置
mkdir -p "$HOME/.gradle/init.d"
cat <<'EOF' > "$HOME/.gradle/init.d/maven-central-mirror.gradle"
// Redirect Maven Central to Google's Maven Central mirror to avoid HTTP 429
// rate limits from shared cloud VM egress IPs.
gradle.beforeSettings { settings ->
    def mirrorUrl = "https://maven-central.storage-download.googleapis.com/maven2/"
    def rewrite = { repos ->
        repos.all { repo ->
            if (repo instanceof MavenArtifactRepository) {
                def url = repo.url?.toString() ?: ""
                if (url.startsWith("https://repo.maven.apache.org/maven2") ||
                    url.startsWith("https://repo1.maven.org/maven2")) {
                    repo.setUrl(mirrorUrl)
                }
            }
        }
    }
    rewrite(settings.pluginManagement.repositories)
    rewrite(settings.dependencyResolutionManagement.repositories)
}
EOF

# 3. 必要な Android SDK パッケージの不足分のみ導入
if [[ -n "${ANDROID_HOME:-}" ]] && command -v sdkmanager >/dev/null 2>&1; then
  missing_pkgs=()
  [[ -d "$ANDROID_HOME/build-tools/36.0.0" ]] || missing_pkgs+=("build-tools;36.0.0")
  [[ -d "$ANDROID_HOME/platforms/android-36" ]] || missing_pkgs+=("platforms;android-36")

  if [[ ${#missing_pkgs[@]} -gt 0 ]]; then
    yes | sdkmanager --licenses >/dev/null 2>&1 || true
    sdkmanager --install "${missing_pkgs[@]}"
  fi
fi

# 4. Gradle Wrapper と依存キャッシュのウォームアップ
chmod +x ./gradlew
./gradlew --version --no-daemon >/dev/null
./gradlew :app:dependencies \
  --configuration debugUnitTestRuntimeClasspath \
  --no-daemon >/dev/null

echo "Cloud environment setup complete."
