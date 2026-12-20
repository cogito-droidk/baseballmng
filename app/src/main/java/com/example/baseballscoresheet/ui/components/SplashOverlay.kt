package com.example.baseballscoresheet.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.example.baseballscoresheet.ui.icons.outlined.BarChart
import com.example.baseballscoresheet.ui.icons.outlined.DirectionsCar
import com.example.baseballscoresheet.ui.icons.outlined.EditNote
import com.example.baseballscoresheet.ui.icons.outlined.EventNote
import com.example.baseballscoresheet.ui.icons.outlined.Groups
import com.example.baseballscoresheet.ui.icons.outlined.SportsBaseball
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import kotlinx.coroutines.delay

/**
 * 起動時のスプラッシュオーバーレイ。
 * 早稲田式スコアブックの1マス（ダイヤモンド）をモチーフに、主要機能を端的に表現し、
 * 約 1.1 秒で自動的にフェードアウトする（タップで即スキップ可能）。
 */
@Composable
fun SplashOverlay(
    visible: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lineProgress = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (visible) {
            lineProgress.snapTo(0f)
            lineProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
            )
            delay(580L)
            onFinished()
        }
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(animationSpec = tween(durationMillis = 280)),
        modifier = modifier
    ) {
        SplashContent(
            progress = lineProgress.value,
            onSkip = onFinished
        )
    }
}

@Composable
private fun SplashContent(
    progress: Float,
    onSkip: () -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val hitRedColor = Color(0xFFC62828)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onSkip
            )
            .padding(AppSpacing.xl),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.lg)
        ) {
            // 早稲田式スコアブックの1マスをモチーフにしたシンボル
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, outlineColor),
                modifier = Modifier.size(112.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(AppSpacing.md)
                ) {
                    val w = size.width
                    val h = size.height
                    val bcW = w * 0.22f
                    val diaAreaW = w - bcW
                    val midX = bcW + diaAreaW / 2f
                    val midY = h / 2f
                    val d = minOf(diaAreaW, h) * 0.34f

                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)

                    // セル外枠＋ボールカウント仕切り
                    drawRoundRect(
                        color = outlineColor,
                        topLeft = Offset.Zero,
                        size = Size(w, h),
                        cornerRadius = CornerRadius(10f, 10f),
                        style = Stroke(width = 2.5f)
                    )
                    drawLine(
                        color = outlineColor,
                        start = Offset(bcW, 0f),
                        end = Offset(bcW, h),
                        strokeWidth = 2f
                    )

                    // ボールカウント記号（上から順に点灯）
                    val dotX = bcW * 0.5f
                    if (progress > 0.15f) {
                        drawCircle(color = primaryColor, radius = 4f, center = Offset(dotX, h * 0.28f))
                    }
                    if (progress > 0.35f) {
                        drawCircle(color = primaryColor, radius = 4f, center = Offset(dotX, h * 0.50f), style = Stroke(width = 2.2f))
                    }
                    if (progress > 0.55f) {
                        drawCircle(color = primaryColor, radius = 4f, center = Offset(dotX, h * 0.72f))
                    }

                    // 四分割点線ガイド
                    val home = Offset(midX, midY + d)
                    val first = Offset(midX + d, midY)
                    val second = Offset(midX, midY - d)
                    val third = Offset(midX - d, midY)

                    drawLine(outlineColor, Offset(midX, 0f), second, strokeWidth = 2f, pathEffect = dashEffect)
                    drawLine(outlineColor, home, Offset(midX, h), strokeWidth = 2f, pathEffect = dashEffect)
                    drawLine(outlineColor, Offset(bcW, midY), third, strokeWidth = 2f, pathEffect = dashEffect)
                    drawLine(outlineColor, first, Offset(w, midY), strokeWidth = 2f, pathEffect = dashEffect)

                    // ダイヤモンドのベースライン（点線）
                    drawLine(outlineColor, home, first, strokeWidth = 2f, pathEffect = dashEffect)
                    drawLine(outlineColor, first, second, strokeWidth = 2f, pathEffect = dashEffect)
                    drawLine(outlineColor, second, third, strokeWidth = 2f, pathEffect = dashEffect)
                    drawLine(outlineColor, third, home, strokeWidth = 2f, pathEffect = dashEffect)

                    // 進塁ラインアニメーション（1塁→2塁→3塁→本塁）
                    val segments = listOf(
                        home to first,
                        first to second,
                        second to third,
                        third to home
                    )
                    val totalSeg = segments.size.toFloat()
                    segments.forEachIndexed { idx, (start, end) ->
                        val segProgress = ((progress * totalSeg) - idx).coerceIn(0f, 1f)
                        if (segProgress > 0f) {
                            val curEnd = Offset(
                                x = start.x + (end.x - start.x) * segProgress,
                                y = start.y + (end.y - start.y) * segProgress
                            )
                            drawLine(
                                color = if (idx == 0) hitRedColor else primaryColor,
                                start = start,
                                end = curEnd,
                                strokeWidth = 5.5f,
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // 中央の得点ドット（完了時に表示）
                    if (progress >= 0.85f) {
                        val dotAlpha = ((progress - 0.85f) / 0.15f).coerceIn(0f, 1f)
                        drawCircle(
                            color = hitRedColor.copy(alpha = dotAlpha),
                            radius = 6f,
                            center = Offset(midX, midY)
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                Text(
                    text = "ベボマネ",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "少年野球スコア＆チーム管理ノート",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = AppSpacing.lg),
                color = outlineColor
            )

            // アプリ主要機能の6アイコン（2列×3行）
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    SplashFeatureItem(
                        icon = Icons.Outlined.EditNote,
                        label = "スコア記録",
                        modifier = Modifier.weight(1f)
                    )
                    SplashFeatureItem(
                        icon = Icons.Outlined.BarChart,
                        label = "成績・対戦分析",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    SplashFeatureItem(
                        icon = Icons.Outlined.DirectionsCar,
                        label = "出欠・配車管理",
                        modifier = Modifier.weight(1f)
                    )
                    SplashFeatureItem(
                        icon = Icons.Outlined.Groups,
                        label = "チーム・スタメン",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    SplashFeatureItem(
                        icon = Icons.Outlined.EventNote,
                        label = "練習・審判",
                        modifier = Modifier.weight(1f)
                    )
                    SplashFeatureItem(
                        icon = Icons.Outlined.SportsBaseball,
                        label = "ドリル・ルール図解",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.xs))

            Text(
                text = "タップしてスキップ",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
private fun SplashFeatureItem(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SplashOverlayLightPreview() {
    BaseballScoreSheetTheme(darkTheme = false) {
        SplashContent(progress = 1f, onSkip = {})
    }
}

@Preview(showBackground = true)
@Composable
private fun SplashOverlayDarkPreview() {
    BaseballScoreSheetTheme(darkTheme = true) {
        SplashContent(progress = 1f, onSkip = {})
    }
}
