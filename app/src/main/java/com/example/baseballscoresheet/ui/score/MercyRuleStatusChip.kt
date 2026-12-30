package com.example.baseballscoresheet.ui.score

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.MercyRuleEvaluation
import com.example.baseballscoresheet.data.MercyRuleState

/**
 * スコア記録画面スコアボード直下に表示する控えめなコールド状況チップ（#129）。
 * コールド規定が未設定の場合は呼び出されない。
 */
@Composable
fun MercyRuleStatusChip(
    evaluation: MercyRuleEvaluation,
    onClickCalled: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = when (evaluation.state) {
        MercyRuleState.CALLED -> MaterialTheme.colorScheme.primaryContainer
        MercyRuleState.PENDING_HALF_END -> MaterialTheme.colorScheme.secondaryContainer
        MercyRuleState.TRAILING_DANGER -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
        MercyRuleState.LEADING_APPROACHING -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
    }
    val contentColor = when (evaluation.state) {
        MercyRuleState.CALLED -> MaterialTheme.colorScheme.onPrimaryContainer
        MercyRuleState.PENDING_HALF_END -> MaterialTheme.colorScheme.onSecondaryContainer
        MercyRuleState.TRAILING_DANGER -> MaterialTheme.colorScheme.onErrorContainer
        MercyRuleState.LEADING_APPROACHING -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    val borderColor = when (evaluation.state) {
        MercyRuleState.CALLED -> MaterialTheme.colorScheme.primary
        MercyRuleState.TRAILING_DANGER -> MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    val clickableModifier = if (evaluation.state == MercyRuleState.CALLED) {
        modifier.clickable(onClick = onClickCalled)
    } else {
        modifier
    }

    Surface(
        modifier = clickableModifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (evaluation.state == MercyRuleState.CALLED) 48.dp else 32.dp)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = if (evaluation.state == MercyRuleState.CALLED) {
                Arrangement.SpaceBetween
            } else {
                Arrangement.Center
            },
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (evaluation.state == MercyRuleState.CALLED) {
                Text(
                    text = evaluation.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Text(
                        text = "試合終了",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            } else {
                Text(
                    text = evaluation.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
