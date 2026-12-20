package com.example.baseballscoresheet.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * タブレット・大画面向けの標準最大コンテンツ幅トークン。
 * スマホ縦画面（幅 360〜440dp）では上限値より小さいため、従来表示と完全同一になる。
 */
object ResponsiveMaxWidth {
    val Form: Dp = 720.dp
    val List: Dp = 840.dp
    val Dashboard: Dp = 1040.dp
    val Wide: Dp = 1120.dp
}

/**
 * Material 3 の標準ブレイクポイントに準拠したウィンドウ幅クラス。
 */
enum class AppWindowWidthClass {
    COMPACT,
    MEDIUM,
    EXPANDED
}

object ResponsiveWindowPolicy {
    const val MEDIUM_MIN_WIDTH_DP = 600
    const val EXPANDED_MIN_WIDTH_DP = 840

    fun resolveWindowWidthClass(widthDp: Int): AppWindowWidthClass {
        return when {
            widthDp < MEDIUM_MIN_WIDTH_DP -> AppWindowWidthClass.COMPACT
            widthDp < EXPANDED_MIN_WIDTH_DP -> AppWindowWidthClass.MEDIUM
            else -> AppWindowWidthClass.EXPANDED
        }
    }

    fun shouldUseTwoPane(widthDp: Int, heightDp: Int): Boolean {
        return widthDp >= EXPANDED_MIN_WIDTH_DP ||
            (widthDp >= MEDIUM_MIN_WIDTH_DP && widthDp > heightDp)
    }
}

/**
 * タブレット等の広幅画面でコンテンツが横に間延びするのを防ぎ、中央寄せで表示する共通コンテナ。
 */
@Composable
fun ResponsiveContentContainer(
    maxWidth: Dp = ResponsiveMaxWidth.List,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = maxWidth)
                .fillMaxWidth(),
            content = content
        )
    }
}

/**
 * 控え選手グリッド等の適応列数ポリシー。
 * スマホ縦画面（< 520dp）では従来の 3 列固定をそのまま維持する。
 */
object ResponsiveGridPolicy {
    const val BENCH_EXPAND_MIN_WIDTH_DP = 520
    const val BENCH_DEFAULT_COLUMNS = 3
    const val BENCH_MAX_COLUMNS = 6
    const val BENCH_TARGET_CELL_WIDTH_DP = 128

    fun resolveBenchColumns(availableWidthDp: Int): Int {
        if (availableWidthDp < BENCH_EXPAND_MIN_WIDTH_DP) {
            return BENCH_DEFAULT_COLUMNS
        }
        return (availableWidthDp / BENCH_TARGET_CELL_WIDTH_DP).coerceIn(4, BENCH_MAX_COLUMNS)
    }
}

/**
 * スコアボード・グラウンド図・高密度操作デッキなどの図表／固定枠で、
 * システムのフォント拡大・縮小による文字崩れや過剰な余白を防ぐためのスケールクランプ。
 */
@Composable
fun ClampFontScale(
    maxFontScale: Float = 1.15f,
    minFontScale: Float = 0.85f,
    content: @Composable () -> Unit
) {
    val currentDensity = LocalDensity.current
    val clampedScale = currentDensity.fontScale.coerceIn(minFontScale, maxFontScale)
    if (clampedScale == currentDensity.fontScale) {
        content()
    } else {
        CompositionLocalProvider(
            LocalDensity provides Density(
                density = currentDensity.density,
                fontScale = clampedScale
            ),
            content = content
        )
    }
}
