package com.example.baseballscoresheet.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.theme.LocalIsDarkTheme

/**
 * 試合一覧・直近試合一覧で自チーム視点の勝敗・進行状況を表示するカラーバッジ。
 * ライト／ダーク両モードで WCAG AA (4.5:1 以上) のコントラスト比を確保し、
 * 色に加えて記号（○ / × / △ / ドット）でも判別できるようにする。
 */
@Composable
fun GameOutcomeBadge(
    badgeType: GameResultBadgeType,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val isDark = LocalIsDarkTheme.current
    val palette = GameOutcomeBadgeLogic.resolveSemanticPalette(badgeType, isDark)
        ?: GameOutcomeBadgePalette(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            borderColor = MaterialTheme.colorScheme.outlineVariant
        )

    val horizontalPadding = AppSpacing.sm
    val verticalPadding = if (compact) 2.dp else AppSpacing.xs

    Surface(
        modifier = modifier.semantics {
            contentDescription = badgeType.contentDescription
        },
        shape = RoundedCornerShape(6.dp),
        color = palette.containerColor,
        border = BorderStroke(1.dp, palette.borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = verticalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            palette.dotColor?.let { dot ->
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dot)
                )
            }
            Text(
                text = badgeType.displayText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = palette.contentColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Preview(name = "Badges Light", showBackground = true, widthDp = 360)
@Composable
private fun GameOutcomeBadgeLightPreview() {
    BaseballScoreSheetTheme(darkTheme = false) {
        Row(
            modifier = Modifier.padding(AppSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            GameResultBadgeType.entries.forEach { type ->
                GameOutcomeBadge(badgeType = type)
            }
        }
    }
}

@Preview(name = "Badges Dark", showBackground = true, widthDp = 360)
@Composable
private fun GameOutcomeBadgeDarkPreview() {
    BaseballScoreSheetTheme(darkTheme = true) {
        Surface {
            Row(
                modifier = Modifier.padding(AppSpacing.md),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                GameResultBadgeType.entries.forEach { type ->
                    GameOutcomeBadge(badgeType = type)
                }
            }
        }
    }
}
