package com.example.baseballscoresheet.ui.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.HealthCheckItem
import com.example.baseballscoresheet.data.HealthCheckSeverity
import com.example.baseballscoresheet.data.HealthCheckTarget
import com.example.baseballscoresheet.data.ScoreHealthReport
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.FlatSectionCard

/**
 * 試合詳細上部カードに配置する「スコア診断」サマリー（#126）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScoreHealthCheckCard(
    report: ScoreHealthReport,
    onOpenSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    FlatSectionCard(
        onClick = onOpenSheet,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(44.dp)) {
                    CircularProgressIndicator(
                        progress = { (report.healthScorePercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.size(44.dp),
                        strokeWidth = 4.dp,
                        color = if (report.isAllClear) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    Text(
                        text = "${report.healthScorePercent}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (report.isAllClear) {
                            "記録チェック済"
                        } else {
                            "スコア診断（要確認 ${report.issueCount}）"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (report.isAllClear) {
                            "オールクリア！タップで検査詳細を確認"
                        } else {
                            "タップして確認・既存修正導線へジャンプ"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (report.items.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    report.items.forEach { item ->
                        val shortLabel = when (item.target) {
                            HealthCheckTarget.PENDING_PLAY -> "保留?"
                            HealthCheckTarget.RETROACTIVE_SUB -> "球数上限"
                            HealthCheckTarget.ZERO_PITCH_AT_BAT -> "0球打席"
                            HealthCheckTarget.INNING_CONSISTENCY -> "打順"
                        }
                        val prefix = when (item.severity) {
                            HealthCheckSeverity.CRITICAL -> "!"
                            HealthCheckSeverity.WARNING -> "△"
                            HealthCheckSeverity.OK -> "✓"
                        }
                        val chipBg = when (item.severity) {
                            HealthCheckSeverity.CRITICAL -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                            HealthCheckSeverity.WARNING -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                            HealthCheckSeverity.OK -> MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                        val chipFg = when (item.severity) {
                            HealthCheckSeverity.CRITICAL -> MaterialTheme.colorScheme.onErrorContainer
                            HealthCheckSeverity.WARNING -> MaterialTheme.colorScheme.onSecondaryContainer
                            HealthCheckSeverity.OK -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = chipBg
                        ) {
                            Text(
                                text = "$prefix $shortLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = chipFg,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScoreHealthCheckSheet(
    report: ScoreHealthReport,
    onDismiss: () -> Unit,
    onActionItem: (HealthCheckItem) -> Unit,
    onDismissItem: (HealthCheckItem) -> Unit,
    onShare: () -> Unit
) {
    AppFormBottomSheet(
        title = "スコア健康診断",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            if (report.isAllClear) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "オールクリア！記録はバッチリです",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(AppSpacing.md)
                    )
                }
            }

            report.items.forEach { item ->
                val bg = when (item.severity) {
                    HealthCheckSeverity.CRITICAL -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                    HealthCheckSeverity.WARNING -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    HealthCheckSeverity.OK -> MaterialTheme.colorScheme.surfaceContainerLow
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = bg,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(AppSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = item.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (item.severity != HealthCheckSeverity.OK) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                OutlinedButton(onClick = { onActionItem(item) }) {
                                    Text("該当箇所へ")
                                }
                                if (item.severity == HealthCheckSeverity.WARNING) {
                                    OutlinedButton(onClick = { onDismissItem(item) }) {
                                        Text("このままOK")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onShare,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = AppSpacing.xs, bottom = AppSpacing.md)
            ) {
                Text("LINE速報・共有へ進む")
            }
        }
    }
}
