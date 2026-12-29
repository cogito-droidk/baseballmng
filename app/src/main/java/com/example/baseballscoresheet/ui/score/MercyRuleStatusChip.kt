package com.example.baseballscoresheet.ui.score

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (evaluation.state == MercyRuleState.CALLED) {
                    "${evaluation.label}（タップで試合終了）"
                } else {
                    evaluation.label
                },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
