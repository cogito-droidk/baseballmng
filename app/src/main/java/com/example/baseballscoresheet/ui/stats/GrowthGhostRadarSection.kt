package com.example.baseballscoresheet.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.GrowthGhostComparison
import com.example.baseballscoresheet.data.GrowthGhostPeriod
import com.example.baseballscoresheet.data.PlayerRadarParams
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 「過去の自分 vs 今の自分」成長ゴースト（2重レーダー比較）セクション（#122）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GrowthGhostRadarSection(
    currentRadar: PlayerRadarParams,
    selectedPeriod: GrowthGhostPeriod,
    comparison: GrowthGhostComparison,
    onSelectPeriod: (GrowthGhostPeriod) -> Unit,
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val currentColor = MaterialTheme.colorScheme.primary
    val ghostColor = MaterialTheme.colorScheme.onSurfaceVariant

    FlatSectionCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Text(
                text = "成長ゴースト比較（過去 vs 現在）",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                GrowthGhostPeriod.entries.forEach { p ->
                    FilterChip(
                        selected = selectedPeriod == p,
                        onClick = { onSelectPeriod(p) },
                        label = { Text(p.label) }
                    )
                }
            }

            if (selectedPeriod != GrowthGhostPeriod.NONE) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                ) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val maxRadius = (minOf(size.width, size.height) / 2f) - 16f
                    if (maxRadius <= 0f) return@Canvas

                    fun polygonPath(values: List<Int>): Path {
                        val path = Path()
                        values.forEachIndexed { idx, value ->
                            val angle = (-PI / 2.0) + (2.0 * PI * idx / 6.0)
                            val r = maxRadius * (value.coerceIn(0, 99) / 99f)
                            val x = cx + (r * cos(angle)).toFloat()
                            val y = cy + (r * sin(angle)).toFloat()
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        path.close()
                        return path
                    }

                    // Outer & mid grid rings
                    listOf(50, 99).forEach { ringVal ->
                        drawPath(
                            path = polygonPath(List(6) { ringVal }),
                            color = gridColor,
                            style = Stroke(width = 1.5f)
                        )
                    }
                    // Spokes
                    for (i in 0 until 6) {
                        val angle = (-PI / 2.0) + (2.0 * PI * i / 6.0)
                        drawLine(
                            color = gridColor,
                            start = Offset(cx, cy),
                            end = Offset(cx + (maxRadius * cos(angle)).toFloat(), cy + (maxRadius * sin(angle)).toFloat()),
                            strokeWidth = 1f
                        )
                    }

                    // Ghost radar (past)
                    comparison.pastRadar?.let { past ->
                        val ghostPath = polygonPath(
                            listOf(
                                past.contact, past.power, past.speed,
                                past.eye, past.defense, past.pitchingOrContribution
                            )
                        )
                        drawPath(path = ghostPath, color = ghostColor.copy(alpha = 0.14f))
                        drawPath(
                            path = ghostPath,
                            color = ghostColor,
                            style = Stroke(
                                width = 3f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                            )
                        )
                    }

                    // Current radar
                    val currentPath = polygonPath(
                        listOf(
                            currentRadar.contact, currentRadar.power, currentRadar.speed,
                            currentRadar.eye, currentRadar.defense, currentRadar.pitchingOrContribution
                        )
                    )
                    drawPath(path = currentPath, color = currentColor.copy(alpha = 0.22f))
                    drawPath(path = currentPath, color = currentColor, style = Stroke(width = 4f))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = comparison.summaryText(currentRadar.isPitcherAxis),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = if (comparison.hasData) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}
