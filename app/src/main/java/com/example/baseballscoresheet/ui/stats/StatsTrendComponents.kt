package com.example.baseballscoresheet.ui.stats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.MetricTrend
import com.example.baseballscoresheet.data.StatsTrendCalculator
import com.example.baseballscoresheet.data.TrendDirection
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BadgeInProgressBgDark
import com.example.baseballscoresheet.theme.BadgeInProgressBgLight
import com.example.baseballscoresheet.theme.BadgeInProgressBorderDark
import com.example.baseballscoresheet.theme.BadgeInProgressBorderLight
import com.example.baseballscoresheet.theme.BadgeInProgressFgDark
import com.example.baseballscoresheet.theme.BadgeInProgressFgLight
import com.example.baseballscoresheet.theme.BadgeWinBgDark
import com.example.baseballscoresheet.theme.BadgeWinBgLight
import com.example.baseballscoresheet.theme.BadgeWinBorderDark
import com.example.baseballscoresheet.theme.BadgeWinBorderLight
import com.example.baseballscoresheet.theme.BadgeWinFgDark
import com.example.baseballscoresheet.theme.BadgeWinFgLight
import com.example.baseballscoresheet.theme.LocalIsDarkTheme

private data class TrendBadgePalette(
    val containerColor: Color,
    val contentColor: Color,
    val borderColor: Color
)

@Composable
private fun resolveTrendPalette(direction: TrendDirection): TrendBadgePalette {
    val isDark = LocalIsDarkTheme.current
    return when (direction) {
        TrendDirection.UP -> if (isDark) {
            TrendBadgePalette(
                containerColor = BadgeWinBgDark,
                contentColor = BadgeWinFgDark,
                borderColor = BadgeWinBorderDark
            )
        } else {
            TrendBadgePalette(
                containerColor = BadgeWinBgLight,
                contentColor = BadgeWinFgLight,
                borderColor = BadgeWinBorderLight
            )
        }

        TrendDirection.DOWN -> if (isDark) {
            TrendBadgePalette(
                containerColor = BadgeInProgressBgDark,
                contentColor = BadgeInProgressFgDark,
                borderColor = BadgeInProgressBorderDark
            )
        } else {
            TrendBadgePalette(
                containerColor = BadgeInProgressBgLight,
                contentColor = BadgeInProgressFgLight,
                borderColor = BadgeInProgressBorderLight
            )
        }

        TrendDirection.FLAT -> TrendBadgePalette(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            borderColor = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

/**
 * 個人成績の直近トレンド方向を示す控えめなバッジ。
 * FLAT は描画しない。UP は緑系「↑」、DOWN はオレンジ系「↓」で表示する。
 */
@Composable
fun TrendBadge(
    direction: TrendDirection,
    compact: Boolean = true,
    modifier: Modifier = Modifier
) {
    if (direction == TrendDirection.FLAT) return

    val palette = resolveTrendPalette(direction)
    val text = when (direction) {
        TrendDirection.UP -> if (compact) "↑" else "↑ 上昇"
        TrendDirection.DOWN -> if (compact) "↓" else "↓ 下降"
        TrendDirection.FLAT -> ""
    }
    val accessibilityLabel = when (direction) {
        TrendDirection.UP -> "直近上昇トレンド"
        TrendDirection.DOWN -> "直近下降トレンド"
        TrendDirection.FLAT -> ""
    }

    val horizontalPadding = if (compact) 4.dp else AppSpacing.sm
    val verticalPadding = if (compact) 1.dp else 2.dp

    Surface(
        modifier = modifier.semantics {
            contentDescription = accessibilityLabel
        },
        shape = RoundedCornerShape(4.dp),
        color = palette.containerColor,
        border = BorderStroke(1.dp, palette.borderColor)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = verticalPadding),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = palette.contentColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * 選手詳細ダイアログ用のトレンド根拠比較カード。
 * 「通算 .280 → 直近5試合 .429（↑）」のように比較の根拠を分かりやすく表示する。
 */
@Composable
fun TrendComparisonCard(
    title: String,
    trends: List<MetricTrend>,
    recentWindowGames: Int,
    modifier: Modifier = Modifier
) {
    if (trends.isEmpty()) return

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            trends.forEach { trend ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = trend.metricLabel,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "通算 ${trend.baselineDisplay} → 直近${recentWindowGames}試合 ${trend.recentDisplay}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                        TrendBadge(
                            direction = trend.direction,
                            compact = true
                        )
                    }
                }
            }
        }
    }
}

/**
 * 打撃・投球成績一覧の上部に控えめに配置できるトレンドON/OFF＆直近試合数切替バー。
 */
@Composable
fun TrendToggleBar(
    enabled: Boolean,
    recentWindowGames: Int,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectWindow: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterChip(
            selected = enabled,
            onClick = { onToggleEnabled(!enabled) },
            label = {
                Text(
                    text = if (enabled) "トレンド表示 ON" else "トレンド表示",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    softWrap = false
                )
            }
        )

        if (enabled) {
            StatsTrendCalculator.WINDOW_OPTIONS.forEach { window ->
                FilterChip(
                    selected = recentWindowGames == window,
                    onClick = { onSelectWindow(window) },
                    label = {
                        Text(
                            text = "直近${window}試合",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                )
            }
        }
    }
}
