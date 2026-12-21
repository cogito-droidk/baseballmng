package com.example.baseballscoresheet.ui.rules

import com.example.baseballscoresheet.ui.rules.BaseballRuleWebConfig.UrlAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BaseballRuleWebConfigTest {

    @Test
    fun classify_localAssetUrls_loadInWebView() {
        assertEquals(UrlAction.LOAD_IN_WEBVIEW, BaseballRuleWebConfig.classify(BaseballRuleWebConfig.START_URL))
        assertEquals(
            UrlAction.LOAD_IN_WEBVIEW,
            BaseballRuleWebConfig.classify("https://appassets.androidplatform.net/assets/bebomane-rules/index.html#topic1")
        )
        assertEquals(
            UrlAction.LOAD_IN_WEBVIEW,
            BaseballRuleWebConfig.classify("HTTPS://APPASSETS.ANDROIDPLATFORM.NET/assets/bebomane-rules/rules.json")
        )
    }

    @Test
    fun classify_externalHttpAndHttpsUrls_openExternal() {
        assertEquals(UrlAction.OPEN_EXTERNAL, BaseballRuleWebConfig.classify("https://example.com"))
        assertEquals(UrlAction.OPEN_EXTERNAL, BaseballRuleWebConfig.classify("http://example.com/path?a=1"))
        // http (非https) の appassets やサブドメイン偽装は内部扱いしない
        assertEquals(
            UrlAction.OPEN_EXTERNAL,
            BaseballRuleWebConfig.classify("http://appassets.androidplatform.net/assets/bebomane-rules/index.html")
        )
        assertEquals(
            UrlAction.OPEN_EXTERNAL,
            BaseballRuleWebConfig.classify("https://appassets.androidplatform.net.evil.com/assets/bebomane-rules/index.html")
        )
    }

    @Test
    fun classify_unsafeOrMalformedUrls_block() {
        assertEquals(UrlAction.BLOCK, BaseballRuleWebConfig.classify(null))
        assertEquals(UrlAction.BLOCK, BaseballRuleWebConfig.classify(""))
        assertEquals(UrlAction.BLOCK, BaseballRuleWebConfig.classify("   "))
        assertEquals(UrlAction.BLOCK, BaseballRuleWebConfig.classify("javascript:alert(1)"))
        assertEquals(UrlAction.BLOCK, BaseballRuleWebConfig.classify("intent://example.com#Intent;end"))
        assertEquals(UrlAction.BLOCK, BaseballRuleWebConfig.classify("file:///sdcard/secret.txt"))
        assertEquals(UrlAction.BLOCK, BaseballRuleWebConfig.classify("data:text/html,<script>alert(1)</script>"))
        assertEquals(UrlAction.BLOCK, BaseballRuleWebConfig.classify("not a valid uri :::"))
    }

    @Test
    fun buildApplyThemeJs_reflectsDarkAndLightMode() {
        val darkJs = BaseballRuleWebConfig.buildApplyThemeJs(isDark = true)
        assertTrue(darkJs.contains("'dark'"))
        assertTrue(darkJs.contains(BaseballRuleWebConfig.THEME_STORAGE_KEY))
        assertFalse(darkJs.contains("'light'"))

        val lightJs = BaseballRuleWebConfig.buildApplyThemeJs(isDark = false)
        assertTrue(lightJs.contains("'light'"))
        assertTrue(lightJs.contains(BaseballRuleWebConfig.THEME_STORAGE_KEY))
        assertFalse(lightJs.contains("'dark'"))
    }

    @Test
    fun embedCss_hidesWebThemeToggleAndDuplicateChrome() {
        assertTrue(BaseballRuleWebConfig.EMBED_CSS.contains("#btn-theme"))
        assertTrue(BaseballRuleWebConfig.EMBED_CSS.contains("#list-view .app-title"))
        assertTrue(BaseballRuleWebConfig.EMBED_CSS.contains("#list-view .app-version-chip"))
        assertTrue(BaseballRuleWebConfig.EMBED_CSS.contains("#list-view .brand-icon"))
        assertTrue(BaseballRuleWebConfig.EMBED_CSS.contains("#list-view .top-bar-inner"))
        assertTrue(BaseballRuleWebConfig.EMBED_CSS.contains("min-height: 0"))
    }

    @Test
    fun injectEmbedCssJs_bindsTopicCountSecretTriggerOnce() {
        val js = BaseballRuleWebConfig.INJECT_EMBED_CSS_JS
        assertTrue(js.contains("bsm-embed-style"))
        assertTrue(js.contains("#topic-count") || js.contains("'topic-count'"))
        assertTrue(js.contains("bsmSecretBound"))
        assertTrue(js.contains("stopPropagation()"))
        assertTrue(js.contains("brand-secret-icon"))
    }

    @Test
    fun classify_allowsOnlyNormalizedRulesAssetPathWithoutCustomPortOrUserInfo() {
        assertEquals(
            BaseballRuleWebConfig.UrlAction.LOAD_IN_WEBVIEW,
            BaseballRuleWebConfig.classify("https://${BaseballRuleWebConfig.ASSET_HOST}/assets/bebomane-rules/index.html")
        )
        assertEquals(
            BaseballRuleWebConfig.UrlAction.BLOCK,
            BaseballRuleWebConfig.classify("https://${BaseballRuleWebConfig.ASSET_HOST}/assets/other/secret.html")
        )
        assertEquals(
            BaseballRuleWebConfig.UrlAction.BLOCK,
            BaseballRuleWebConfig.classify("https://${BaseballRuleWebConfig.ASSET_HOST}/assets/bebomane-rules/../other/secret.html")
        )
        assertEquals(
            BaseballRuleWebConfig.UrlAction.BLOCK,
            BaseballRuleWebConfig.classify("https://${BaseballRuleWebConfig.ASSET_HOST}:8443/assets/bebomane-rules/index.html")
        )
        assertEquals(
            BaseballRuleWebConfig.UrlAction.BLOCK,
            BaseballRuleWebConfig.classify("https://user@${BaseballRuleWebConfig.ASSET_HOST}/assets/bebomane-rules/index.html")
        )
    }
}
