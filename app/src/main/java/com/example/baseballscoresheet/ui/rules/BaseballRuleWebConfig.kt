package com.example.baseballscoresheet.ui.rules

import java.net.URI
import java.util.Locale

/**
 * 野球ルール図解 WebView のローカル配信 URL・ナビゲーション判定・埋め込みスタイル定義。
 */
internal object BaseballRuleWebConfig {

    const val ASSET_HOST = "appassets.androidplatform.net"
    const val START_URL = "https://$ASSET_HOST/assets/bebomane-rules/index.html"
    const val THEME_STORAGE_KEY = "bebomane-theme"

    /**
     * WebView 上の遷移先 URL に対する処理方針。
     */
    enum class UrlAction {
        /** アプリ同梱アセット領域として WebView 内で読み込む。 */
        LOAD_IN_WEBVIEW,

        /** 外部ブラウザ（Intent.ACTION_VIEW）へ委譲する。 */
        OPEN_EXTERNAL,

        /** 危険または未対応スキームのため遷移を遮断する。 */
        BLOCK
    }

    /**
     * 遷移先 URL を解析し、WebView 内表示・外部ブラウザ委譲・遮断のいずれかを返す。
     */
    fun classify(url: String?): UrlAction {
        val trimmed = url?.trim()
        if (trimmed.isNullOrEmpty()) return UrlAction.BLOCK

        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return UrlAction.BLOCK
        }

        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return UrlAction.BLOCK
        val host = uri.host?.lowercase(Locale.ROOT)
        if (host.isNullOrBlank()) return UrlAction.BLOCK

        val rawPath = uri.rawPath.orEmpty()
        val decodedPath = uri.path.orEmpty()
        val hasEncodedTraversal = listOf("%2e", "%2f", "%5c", "%25", "\\").any { token ->
            rawPath.contains(token, ignoreCase = true) || decodedPath.contains(token, ignoreCase = true)
        }
        val normalizedPath = uri.normalize().path.orEmpty()
        val isValidAssetPath = !hasEncodedTraversal && normalizedPath.startsWith("/assets/bebomane-rules/")
        val normalizedPathOk = uri.port == -1 && uri.userInfo == null && isValidAssetPath
        return when {
            scheme == "https" && host == ASSET_HOST -> {
                if (normalizedPathOk) {
                    UrlAction.LOAD_IN_WEBVIEW
                } else {
                    UrlAction.BLOCK
                }
            }
            scheme == "http" || scheme == "https" -> UrlAction.OPEN_EXTERNAL
            else -> UrlAction.BLOCK
        }
    }

    /**
     * アプリ側 TopAppBar との二重タイトル・アイコン表示、バージョンチップ、アプリテーマ連動により不要な Web 側テーマ切替ボタン、
     * およびアプリ内では不要な PWA インストール／外部共有ボタンを非表示にし、トップバー余白を圧縮する CSS。
     */
    const val EMBED_CSS =
        "#list-view .app-title, #list-view .app-version-chip, #list-view .brand-icon, #btn-theme, #btn-qr-home, #btn-install-help, #btn-share { display: none !important; } " +
            "#list-view .top-bar-inner { padding: 4px 16px 6px !important; min-height: 0 !important; } " +
            "#list-view .app-subtitle { margin: 0 !important; }"

    /**
     * 隠しミニゲーム起動用のアイコンクリックを転送するスクリプト。
     */
    const val TRIGGER_SECRET_ICON_JS = "document.getElementById('brand-secret-icon')?.click();"

    /**
     * ページ読み込み完了時に埋め込み調整用スタイルシートを 1 度だけ差し込み、
     * 非表示化したアイコンの代わりに #topic-count タップで隠しミニゲームを起動できるようバインドするスクリプト。
     */
    val INJECT_EMBED_CSS_JS: String =
        "(function(){" +
            "if(!document.getElementById('bsm-embed-style')){" +
            "var s=document.createElement('style');" +
            "s.id='bsm-embed-style';" +
            "s.textContent='$EMBED_CSS';" +
            "document.head.appendChild(s);" +
            "}" +
            "var tc=document.getElementById('topic-count');" +
            "if(tc&&!tc.dataset.bsmSecretBound){" +
            "tc.dataset.bsmSecretBound='1';" +
            "tc.addEventListener('click',function(e){e.stopPropagation();$TRIGGER_SECRET_ICON_JS});" +
            "}" +
            "})();"

    /**
     * アプリ側のダーク／ライト設定を Web 側の localStorage および data-theme 属性へ反映するスクリプトを生成する。
     */
    fun buildApplyThemeJs(isDark: Boolean): String {
        val mode = if (isDark) "dark" else "light"
        return "(function(){" +
            "var m='$mode';" +
            "try{localStorage.setItem('$THEME_STORAGE_KEY',m);}catch(e){}" +
            "var r=document.documentElement;" +
            "if(r){r.setAttribute('data-theme',m);}" +
            "})();"
    }
}
