package com.example.baseballscoresheet.ui.rules

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.baseballscoresheet.ui.components.AppToast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.baseballscoresheet.BuildConfig
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.theme.LocalIsDarkTheme
import com.example.baseballscoresheet.ui.rules.BaseballRuleWebConfig.UrlAction
import com.example.baseballscoresheet.util.SecurityUtils

/**
 * 初心者向け「野球ルール図解」画面。
 * アプリ内 assets/bebomane-rules/ に同梱されたコンテンツを WebViewAssetLoader 経由で完全オフライン表示する。
 */
@SuppressLint("SetJavaScriptEnabled") // GEMINI.md §10 の例外: 同梱アセットのみを WebViewAssetLoader 経由で動作させるため JS を有効化（file/content アクセスは無効、外部 URL は外部ブラウザへ委譲）
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BaseballRuleGuideScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isInPreview = LocalInspectionMode.current
    val isDarkTheme = LocalIsDarkTheme.current
    val currentIsDark by rememberUpdatedState(isDarkTheme)
    val backgroundColorArgb = MaterialTheme.colorScheme.background.toArgb()

    val assetLoader = remember(context) {
        WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .build()
    }

    var webView by remember { mutableStateOf<WebView?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    val themeScriptHolder = remember { arrayOfNulls<ScriptHandler>(1) }

    fun registerThemeScript(view: WebView, dark: Boolean) {
        themeScriptHolder[0]?.remove()
        themeScriptHolder[0] = null
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            themeScriptHolder[0] = WebViewCompat.addDocumentStartJavaScript(
                view,
                BaseballRuleWebConfig.buildApplyThemeJs(dark),
                setOf("https://${BaseballRuleWebConfig.ASSET_HOST}")
            )
        }
    }

    LaunchedEffect(isDarkTheme) {
        webView?.let { currentView ->
            registerThemeScript(currentView, isDarkTheme)
            currentView.evaluateJavascript(BaseballRuleWebConfig.buildApplyThemeJs(isDarkTheme), null)
        }
    }

    val handleNavigateBack: () -> Unit = {
        val currentWebView = webView
        if (currentWebView != null && currentWebView.canGoBack()) {
            currentWebView.goBack()
        } else {
            onBack()
        }
    }

    BackHandler { handleNavigateBack() }

    DisposableEffect(Unit) {
        onDispose {
            themeScriptHolder[0]?.remove()
            themeScriptHolder[0] = null
            webView?.apply {
                stopLoading()
                webChromeClient = null
                destroy()
            }
            webView = null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "野球ルール図解",
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            webView?.evaluateJavascript(
                                BaseballRuleWebConfig.TRIGGER_SECRET_ICON_JS,
                                null
                            )
                        }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = handleNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "戻る"
                        )
                    }
                }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        if (isInPreview) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "野球ルール図解（WebView）",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            var webViewInitError by remember(reloadKey) { mutableStateOf<String?>(null) }
            if (webViewInitError != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(androidx.compose.ui.unit.Dp(24f)),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.foundation.layout.Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(androidx.compose.ui.unit.Dp(12f))
                    ) {
                        Text(
                            text = "ルール図解を表示できませんでした（WebViewの初期化に失敗しました）",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        androidx.compose.material3.Button(onClick = { reloadKey++ }) {
                            Text("再試行")
                        }
                    }
                }
            } else key(reloadKey) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    factory = { ctx ->
                        try {
                            if (BuildConfig.DEBUG) {
                                WebView.setWebContentsDebuggingEnabled(true)
                            }
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                                setBackgroundColor(backgroundColorArgb)
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    allowFileAccess = false
                                    allowContentAccess = false
                                }
                                webChromeClient = WebChromeClient()
                                webViewClient = object : WebViewClient() {
                                    override fun shouldInterceptRequest(
                                        view: WebView,
                                        request: WebResourceRequest
                                    ): WebResourceResponse? {
                                        val url = request.url.toString()
                                        if (BaseballRuleWebConfig.classify(url) != UrlAction.LOAD_IN_WEBVIEW) {
                                            return WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden", emptyMap(), java.io.ByteArrayInputStream(ByteArray(0)))
                                        }
                                        return assetLoader.shouldInterceptRequest(request.url)
                                            ?: WebResourceResponse(
                                                "text/plain",
                                                "UTF-8",
                                                404,
                                                "Not Found",
                                                emptyMap(),
                                                java.io.ByteArrayInputStream(ByteArray(0))
                                            )
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView,
                                        request: WebResourceRequest
                                    ): Boolean {
                                        val targetUrl = request.url.toString()
                                        return when (BaseballRuleWebConfig.classify(targetUrl)) {
                                            UrlAction.LOAD_IN_WEBVIEW -> false
                                            UrlAction.OPEN_EXTERNAL -> {
                                                if (SecurityUtils.isAllowedExternalUrl(targetUrl)) {
                                                    try {
                                                        ctx.startActivity(Intent(Intent.ACTION_VIEW, request.url))
                                                    } catch (_: ActivityNotFoundException) {
                                                        AppToast.show("ブラウザを開けませんでした")
                                                    }
                                                }
                                                true
                                            }
                                            UrlAction.BLOCK -> true
                                        }
                                    }

                                    override fun onPageFinished(view: WebView, url: String?) {
                                        super.onPageFinished(view, url)
                                        if (BaseballRuleWebConfig.classify(url) == UrlAction.LOAD_IN_WEBVIEW) {
                                            view.evaluateJavascript(BaseballRuleWebConfig.INJECT_EMBED_CSS_JS, null)
                                            view.evaluateJavascript(
                                                BaseballRuleWebConfig.buildApplyThemeJs(currentIsDark),
                                                null
                                            )
                                        }
                                    }

                                    override fun onRenderProcessGone(
                                        view: WebView,
                                        detail: RenderProcessGoneDetail
                                    ): Boolean {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                            themeScriptHolder[0]?.remove()
                                            themeScriptHolder[0] = null
                                            if (webView === view) {
                                                webView = null
                                            }
                                            view.destroy()
                                            AppToast.show("表示を再読み込みしました")
                                            reloadKey++
                                            return true
                                        }
                                        return super.onRenderProcessGone(view, detail)
                                    }
                                }
                                registerThemeScript(this, currentIsDark)
                                loadUrl(BaseballRuleWebConfig.START_URL)
                            }.also { created ->
                                webView = created
                            }
                        } catch (e: Throwable) {
                            webViewInitError = e.message ?: "WebView init error"
                            View(ctx)
                        }
                    },
                    update = { view ->
                        view.setBackgroundColor(backgroundColorArgb)
                    }
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun BaseballRuleGuideScreenPreview() {
    BaseballScoreSheetTheme {
        BaseballRuleGuideScreen(onBack = {})
    }
}
