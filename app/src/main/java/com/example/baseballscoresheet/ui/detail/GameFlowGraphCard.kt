package com.example.baseballscoresheet.ui.detail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.GameFlowSummary
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 試合の「流れグラフ（RE24 + ロジスティック勝率推移）」＆影のMVPカード（#118）。
 */
@Composable
fun GameFlowGraphCard(
    summary: GameFlowSummary,
    modifier: Modifier = Modifier
) {
    if (summary.points.isEmpty()) return

    val lineColor = MaterialTheme.colorScheme.primary
    val midColor = MaterialTheme.colorScheme.outlineVariant
    val markerColor = MaterialTheme.colorScheme.tertiary

    FlatSectionCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "試合の流れグラフ（勝率推移）",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "RE24 + ロジスティック",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
            ) {
                val w = size.width
                val h = size.height
                val midY = h * 0.5f

                drawLine(
                    color = midColor,
                    start = Offset(0f, midY),
                    end = Offset(w, midY),
                    strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                )

                val pts = summary.points
                if (w <= 0f || h <= 12f || pts.isEmpty()) return@Canvas
                val stepX = if (pts.size > 1) w / (pts.size - 1) else w
                val path = Path()
                pts.forEachIndexed { i, p ->
                    val x = i * stepX
                    val safeWp = if (p.winProbability.isFinite()) p.winProbability.coerceIn(0.0, 1.0) else 0.5
                    val y = ((1.0 - safeWp) * (h - 12f) + 6f).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = lineColor,
                    style = Stroke(width = 5f, cap = StrokeCap.Round)
                )

                summary.shadowMvpPlay?.let { mvp ->
                    val safeIdx = mvp.index.coerceIn(0, pts.lastIndex)
                    val safeWp = if (mvp.winProbability.isFinite()) mvp.winProbability.coerceIn(0.0, 1.0) else 0.5
                    val mx = safeIdx * stepX
                    val my = ((1.0 - safeWp) * (h - 12f) + 6f).toFloat()
                    drawCircle(color = markerColor, radius = 9f, center = Offset(mx, my))
                }
            }

            summary.shadowMvpPlay?.let { mvp ->
                val pct = (mvp.wpaDelta * 100.0).roundToInt()
                val mvpPlayText = buildString {
                    append(mvp.label)
                    if (mvp.playerName.isNotBlank()) {
                        append("・")
                        append(mvp.playerName)
                    }
                    append("（${mvp.myScore}-${mvp.oppScore}）")
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "影のMVP（ターニングポイント）",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = mvpPlayText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        Text(
                            text = String.format(Locale.US, "%+d%%", pct),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            val topPoints = summary.topTurningPoints
                .filter { it.recordId != summary.shadowMvpPlay?.recordId }
                .take(2)
            if (topPoints.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "その他のターニングポイント",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    topPoints.forEachIndexed { idx, pt ->
                        val pct = (pt.wpaDelta * 100.0).roundToInt()
                        val nameSuffix = if (pt.playerName.isNotBlank()) "・${pt.playerName}" else ""
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 2}. ${pt.label}$nameSuffix（${pt.myScore}-${pt.oppScore}）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = String.format(Locale.US, "%+d%%", pct),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                color = if (pct >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}
