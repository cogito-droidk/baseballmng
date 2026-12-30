package com.example.baseballscoresheet.ui.stats

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.AbilityGrade
import com.example.baseballscoresheet.data.PlayerRadarParams
import com.example.baseballscoresheet.theme.AppSpacing
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal fun abilityGradeColor(grade: AbilityGrade, isDark: Boolean = false): Color = if (isDark) {
    when (grade) {
        AbilityGrade.S -> Color(0xFFFCD34D)
        AbilityGrade.A -> Color(0xFFFCA5A5)
        AbilityGrade.B -> Color(0xFFFDBA74)
        AbilityGrade.C -> Color(0xFF93C5FD)
        AbilityGrade.D -> Color(0xFF86EFAC)
        AbilityGrade.E -> Color(0xFFCBD5E1)
    }
} else {
    when (grade) {
        AbilityGrade.S -> Color(0xFFD97706) // ゴールド
        AbilityGrade.A -> Color(0xFFDC2626) // クリムゾン
        AbilityGrade.B -> Color(0xFFEA580C) // オレンジ
        AbilityGrade.C -> Color(0xFF2563EB) // ブルー
        AbilityGrade.D -> Color(0xFF16A34A) // グリーン
        AbilityGrade.E -> Color(0xFF64748B) // スレート
    }
}

internal fun abilityGradeBgColor(grade: AbilityGrade, isDark: Boolean = false): Color = if (isDark) {
    when (grade) {
        AbilityGrade.S -> Color(0xFF3B280A)
        AbilityGrade.A -> Color(0xFF3D161A)
        AbilityGrade.B -> Color(0xFF3C1E0C)
        AbilityGrade.C -> Color(0xFF172554)
        AbilityGrade.D -> Color(0xFF143522)
        AbilityGrade.E -> Color(0xFF252E38)
    }
} else {
    when (grade) {
        AbilityGrade.S -> Color(0xFFFEF3C7)
        AbilityGrade.A -> Color(0xFFFEE2E2)
        AbilityGrade.B -> Color(0xFFFFEDD5)
        AbilityGrade.C -> Color(0xFFDBEAFE)
        AbilityGrade.D -> Color(0xFFDCFCE7)
        AbilityGrade.E -> Color(0xFFF1F5F9)
    }
}

/**
 * 能力ランク（S〜E）バッジチップ。
 */
@Composable
fun AbilityGradeBadge(
    grade: AbilityGrade,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val isDark = com.example.baseballscoresheet.theme.LocalIsDarkTheme.current
    val fg = abilityGradeColor(grade, isDark = isDark)
    val bg = abilityGradeBgColor(grade, isDark = isDark)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.6f))
    ) {
        Box(
            modifier = Modifier
                .padding(
                    horizontal = if (compact) 6.dp else 8.dp,
                    vertical = if (compact) 2.dp else 3.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = grade.label,
                style = if (compact) {
                    MaterialTheme.typography.labelSmall
                } else {
                    MaterialTheme.typography.labelMedium
                },
                fontWeight = FontWeight.ExtraBold,
                color = fg
            )
        }
    }
}

/**
 * 野球ゲーム風の6角形レーダーチャートと6軸ステータス一覧。
 */
@Composable
fun PlayerAbilityRadarChart(
    radar: PlayerRadarParams,
    modifier: Modifier = Modifier,
    animationProgress: Float = 1f,
    ghostRadar: PlayerRadarParams? = null
) {
    val safeProgress = animationProgress.coerceIn(0f, 1f)
    val primaryColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val axisColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val labelTextColor = MaterialTheme.colorScheme.onSurface
    val subLabelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        // 総合ランクヘッダー
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "総合パラメータ",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    Text(
                        text = "6軸バランス評価",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (radar.isLowSample) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            )
                        ) {
                            Text(
                                text = "参考値（打席数少）",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Text(
                    text = "OVR ${radar.overallScore}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                AbilityGradeBadge(grade = radar.overallGrade)
            }
        }

        // 6角形レーダーチャート Canvas
        val isDarkChart = com.example.baseballscoresheet.theme.LocalIsDarkTheme.current
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(272.dp)
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val radius = min(size.width, size.height) * 0.34f
            val labels = radar.axisLabels
            val values = radar.axisValues
            val grades = radar.axisGrades
            val axisCount = 6

            fun vertexOffset(axisIndex: Int, ratio: Float): Offset {
                val angleRad = (-90.0 + axisIndex * 60.0) * PI / 180.0
                return Offset(
                    x = cx + (radius * ratio * cos(angleRad)).toFloat(),
                    y = cy + (radius * ratio * sin(angleRad)).toFloat()
                )
            }

            // 同心6角形グリッド（20%, 40%, 60%, 80%, 100%）
            val levels = listOf(0.2f, 0.4f, 0.6f, 0.8f, 1.0f)
            for (lv in levels) {
                val hexPath = Path()
                for (i in 0 until axisCount) {
                    val pt = vertexOffset(i, lv)
                    if (i == 0) hexPath.moveTo(pt.x, pt.y) else hexPath.lineTo(pt.x, pt.y)
                }
                hexPath.close()
                drawPath(
                    path = hexPath,
                    color = gridColor,
                    style = Stroke(width = if (lv == 1.0f) 1.5.dp.toPx() else 1.dp.toPx())
                )
            }

            // 中心から各頂点への補助線
            for (i in 0 until axisCount) {
                val outer = vertexOffset(i, 1.0f)
                drawLine(
                    color = axisColor,
                    start = Offset(cx, cy),
                    end = outer,
                    strokeWidth = 1.dp.toPx()
                )
            }

            // 成長ゴースト（過去）の破線ポリゴン
            if (ghostRadar != null) {
                val ghostValues = ghostRadar.axisValues
                val ghostPath = Path()
                for (i in 0 until axisCount) {
                    val ratio = (ghostValues[i] / 99f).coerceIn(0.05f, 1.0f)
                    val pt = vertexOffset(i, ratio)
                    if (i == 0) ghostPath.moveTo(pt.x, pt.y) else ghostPath.lineTo(pt.x, pt.y)
                }
                ghostPath.close()
                drawPath(
                    path = ghostPath,
                    color = subLabelColor.copy(alpha = 0.12f)
                )
                drawPath(
                    path = ghostPath,
                    color = subLabelColor.copy(alpha = 0.7f),
                    style = Stroke(
                        width = 1.8.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )
                )
            }

            // 選手の能力ポリゴン
            val dataPath = Path()
            val dataPoints = mutableListOf<Offset>()
            for (i in 0 until axisCount) {
                val ratio = (values[i] / 99f).coerceIn(0.05f, 1.0f) * safeProgress
                val pt = vertexOffset(i, ratio)
                dataPoints.add(pt)
                if (i == 0) dataPath.moveTo(pt.x, pt.y) else dataPath.lineTo(pt.x, pt.y)
            }
            dataPath.close()

            val fillAlpha = if (radar.isLowSample) 0.12f else 0.24f
            val strokeColor = if (radar.isLowSample) primaryColor.copy(alpha = 0.55f) else primaryColor
            drawPath(
                path = dataPath,
                color = primaryColor.copy(alpha = fillAlpha)
            )
            drawPath(
                path = dataPath,
                color = strokeColor,
                style = Stroke(width = 2.5.dp.toPx())
            )

            // 頂点ドット
            for (pt in dataPoints) {
                drawCircle(
                    color = strokeColor,
                    radius = 4.dp.toPx(),
                    center = pt
                )
                drawCircle(
                    color = Color.White,
                    radius = 2.dp.toPx(),
                    center = pt
                )
            }

            // 軸ラベル＋ランク＋数値の描画
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = labelTextColor.toArgb()
                textSize = 11.5.dp.toPx()
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = subLabelColor.toArgb()
                textSize = 10.5.dp.toPx()
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }

            val labelOffsetRadius = radius + 24.dp.toPx()
            for (i in 0 until axisCount) {
                val angleRad = (-90.0 + i * 60.0) * PI / 180.0
                val lx = cx + (labelOffsetRadius * cos(angleRad)).toFloat()
                val ly = cy + (labelOffsetRadius * sin(angleRad)).toFloat()
                val adjustedY = when (i) {
                    0 -> ly - 2.dp.toPx()
                    3 -> ly + 10.dp.toPx()
                    else -> ly + 4.dp.toPx()
                }
                drawContext.canvas.nativeCanvas.drawText(
                    labels[i],
                    lx,
                    adjustedY,
                    labelPaint
                )
                valuePaint.color = abilityGradeColor(grades[i], isDarkChart).toArgb()
                drawContext.canvas.nativeCanvas.drawText(
                    "${grades[i].label} ${values[i]}",
                    lx,
                    adjustedY + 13.dp.toPx(),
                    valuePaint
                )
            }
        }

        // 6軸の詳細数値グリッド（2列×3行）
        val labels = radar.axisLabels
        val values = radar.axisValues
        val grades = radar.axisGrades
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            for (rowIndex in 0 until 3) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    for (colIndex in 0 until 2) {
                        val idx = rowIndex * 2 + colIndex
                        RadarAxisStatTile(
                            label = labels[idx],
                            value = values[idx],
                            grade = grades[idx],
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RadarAxisStatTile(
    label: String,
    value: Int,
    grade: AbilityGrade,
    modifier: Modifier = Modifier
) {
    val gradeColor = abilityGradeColor(
        grade,
        isDark = com.example.baseballscoresheet.theme.LocalIsDarkTheme.current
    )
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(AppSpacing.xs))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    AbilityGradeBadge(grade = grade, compact = true)
                    Text(
                        text = value.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            LinearProgressIndicator(
                progress = { (value / 99f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = gradeColor,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
        }
    }
}
