package com.example.baseballscoresheet.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal val SprayHomeRunColor = Color(0xFFD32F2F)
internal val SprayExtraBaseColor = Color(0xFFF57C00)
internal val SpraySingleColor = Color(0xFF2E7D32)
internal val SprayOutColor = Color(0xFF78909C)

internal fun sprayResultComposeColor(result: SprayBallResult): Color = when (result) {
    SprayBallResult.HOME_RUN -> SprayHomeRunColor
    SprayBallResult.EXTRA_BASE -> SprayExtraBaseColor
    SprayBallResult.SINGLE -> SpraySingleColor
    SprayBallResult.OUT -> SprayOutColor
}

/**
 * グラウンド図 Canvas（外野扇形・内野ダイヤモンド・3ゾーン区切り・打球軌跡＆ドット）。
 * animationProgress = 1f で静止完了状態を描画する。
 */
@Composable
fun SprayChartCanvas(
    data: SprayChartData,
    modifier: Modifier = Modifier,
    animationProgress: Float = 1f
) {
    val turfColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
    val dirtColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
    val fieldLineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val zoneDividerColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            data.zoneStats.forEach { stat ->
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "${stat.zone.label} ${stat.sharePercent}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                    Text(
                        text = "安打率 ${stat.hitRatePercent?.let { "$it%" } ?: "-"} (${stat.count})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.12f)
        ) {
            val w = size.width
            val h = size.height
            val scale = minOf(w, h)
            val offsetX = (w - scale) / 2f
            val offsetY = (h - scale) / 2f
            val home = Offset(offsetX + SPRAY_HOME_X * scale, offsetY + SPRAY_HOME_Y * scale)
            val radius = SPRAY_OUTFIELD_RADIUS * scale
            val arcTopLeft = Offset(home.x - radius, home.y - radius)
            val arcSize = Size(radius * 2f, radius * 2f)

            drawArc(
                color = turfColor,
                startAngle = -135f,
                sweepAngle = 90f,
                useCenter = true,
                topLeft = arcTopLeft,
                size = arcSize
            )
            drawArc(
                color = fieldLineColor,
                startAngle = -135f,
                sweepAngle = 90f,
                useCenter = true,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = 2.dp.toPx())
            )

            // 3ゾーン区切り線（75° / 105°）
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            listOf(75.0, 105.0).forEach { deg ->
                val rad = deg * (PI / 180.0)
                drawLine(
                    color = zoneDividerColor,
                    start = home,
                    end = Offset(
                        home.x - (cos(rad) * radius).toFloat(),
                        home.y - (sin(rad) * radius).toFloat()
                    ),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = dashEffect
                )
            }

            // 内野ダイヤモンド
            val infieldDist = radius * 0.34f
            val diamond = Path().apply {
                moveTo(home.x, home.y)
                lineTo(home.x + infieldDist * 0.71f, home.y - infieldDist * 0.71f)
                lineTo(home.x, home.y - infieldDist * 1.42f)
                lineTo(home.x - infieldDist * 0.71f, home.y - infieldDist * 0.71f)
                close()
            }
            drawPath(diamond, color = dirtColor)
            drawPath(diamond, color = fieldLineColor, style = Stroke(width = 1.5.dp.toPx()))

            // 各打球の軌跡＋着弾ドット（総時間を保った均等分散アニメーション）
            val total = data.points.size
            data.points.forEachIndexed { index, point ->
                val localProgress = computeStaggeredProgress(
                    globalProgress = animationProgress,
                    index = index,
                    total = total
                )
                if (localProgress <= 0f) return@forEachIndexed

                val target = Offset(offsetX + point.x * scale, offsetY + point.y * scale)
                val current = Offset(
                    x = home.x + (target.x - home.x) * localProgress,
                    y = home.y + (target.y - home.y) * localProgress
                )
                val color = sprayResultComposeColor(point.result)
                drawLine(
                    color = color.copy(alpha = 0.38f),
                    start = home,
                    end = current,
                    strokeWidth = if (point.result == SprayBallResult.HOME_RUN) 2.5.dp.toPx() else 1.5.dp.toPx()
                )
                val dotRadius = when (point.result) {
                    SprayBallResult.HOME_RUN -> 6.dp.toPx()
                    SprayBallResult.EXTRA_BASE -> 5.dp.toPx()
                    SprayBallResult.SINGLE -> 4.2.dp.toPx()
                    SprayBallResult.OUT -> 3.4.dp.toPx()
                }
                drawCircle(
                    color = color,
                    radius = dotRadius * (0.4f + 0.6f * localProgress),
                    center = current
                )
            }
        }
    }
}

private fun computeStaggeredProgress(
    globalProgress: Float,
    index: Int,
    total: Int
): Float {
    val clamped = globalProgress.coerceIn(0f, 1f)
    if (clamped >= 1f || total <= 1) return clamped
    val maxDelay = 0.45f
    val span = 1f - maxDelay
    val delay = (index.toFloat() / (total - 1)) * maxDelay
    return ((clamped - delay) / span).coerceIn(0f, 1f)
}
