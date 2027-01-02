package com.example.baseballscoresheet.ui.practicetools

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.FormCheckItemResult
import com.example.baseballscoresheet.data.FormCheckLandmarks
import com.example.baseballscoresheet.data.FormCheckMode
import com.example.baseballscoresheet.data.FormCheckPhase
import com.example.baseballscoresheet.data.FormCheckReferencePoses
import com.example.baseballscoresheet.data.PosePoint
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import kotlinx.coroutines.delay

private const val LOOP_DURATION_MS = 3200L // 0.5x スロー再生
private const val FRAME_TICK_MS = 16L

private val REFERENCE_EDGES: List<Pair<Int, Int>> = listOf(
    FormCheckLandmarks.LEFT_SHOULDER to FormCheckLandmarks.RIGHT_SHOULDER,
    FormCheckLandmarks.LEFT_SHOULDER to FormCheckLandmarks.LEFT_HIP,
    FormCheckLandmarks.RIGHT_SHOULDER to FormCheckLandmarks.RIGHT_HIP,
    FormCheckLandmarks.LEFT_HIP to FormCheckLandmarks.RIGHT_HIP,
    FormCheckLandmarks.LEFT_SHOULDER to FormCheckLandmarks.LEFT_ELBOW,
    FormCheckLandmarks.LEFT_ELBOW to FormCheckLandmarks.LEFT_WRIST,
    FormCheckLandmarks.RIGHT_SHOULDER to FormCheckLandmarks.RIGHT_ELBOW,
    FormCheckLandmarks.RIGHT_ELBOW to FormCheckLandmarks.RIGHT_WRIST,
    FormCheckLandmarks.LEFT_HIP to FormCheckLandmarks.LEFT_KNEE,
    FormCheckLandmarks.LEFT_KNEE to FormCheckLandmarks.LEFT_ANKLE,
    FormCheckLandmarks.RIGHT_HIP to FormCheckLandmarks.RIGHT_KNEE,
    FormCheckLandmarks.RIGHT_KNEE to FormCheckLandmarks.RIGHT_ANKLE
)

/**
 * 診断項目カードから開く「お手本フォーム」スローアニメーション用ボトムシート。
 * DESIGN.md / ReleaseQualityGuardTest に準拠し `AppFormBottomSheet` を使用する。
 */
@Composable
internal fun FormCheckReferenceSheet(
    mode: FormCheckMode,
    item: FormCheckItemResult,
    initialFacingRight: Boolean,
    onDismiss: () -> Unit
) {
    var facingRight by remember(initialFacingRight) { mutableStateOf(initialFacingRight) }
    var progress by remember { mutableFloatStateOf(0f) }

    val targetPhase = remember(mode, item.key) {
        FormCheckReferencePoses.phaseForItemKey(mode, item.key)
    }
    val phases = remember(mode) { FormCheckReferencePoses.phasesFor(mode) }

    LaunchedEffect(mode, item.key) {
        var elapsed = 0L
        while (true) {
            progress = (elapsed.toFloat() / LOOP_DURATION_MS.toFloat()).coerceIn(0f, 1f)
            delay(FRAME_TICK_MS)
            elapsed = (elapsed + FRAME_TICK_MS) % LOOP_DURATION_MS
        }
    }

    val activePhase = FormCheckReferencePoses.phaseAtProgress(mode, progress)
    val isHighlightingTarget = activePhase == targetPhase
    val points = FormCheckReferencePoses.interpolateReferencePose(mode, progress)

    AppFormBottomSheet(
        title = item.title,
        subtitle = item.coachingCue,
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            // 向き切替チップ（右向き / 左向き）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = facingRight,
                        onClick = { facingRight = true },
                        label = { Text("右向き", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    )
                    FilterChip(
                        selected = !facingRight,
                        onClick = { facingRight = false },
                        label = { Text("左向き", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    )
                }
                Text(
                    text = "0.5x スロー再生",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // お手本骨格アニメ Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0F172A))
            ) {
                ReferencePoseCanvas(
                    points = points,
                    facingRight = facingRight,
                    highlight = isHighlightingTarget,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isHighlightingTarget) Color(0xFF0284C7) else Color(0xAA1E293B),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(AppSpacing.sm)
                ) {
                    Text(
                        text = if (isHighlightingTarget) "★ ${activePhase.label}（ここがポイント）" else activePhase.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // 4フェーズインジケーター
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                phases.forEach { phase ->
                    ReferencePhaseChip(
                        phase = phase,
                        isActive = phase == activePhase,
                        isTarget = phase == targetPhase
                    )
                }
            }
        }
    }
}

@Composable
private fun ReferencePhaseChip(
    phase: FormCheckPhase,
    isActive: Boolean,
    isTarget: Boolean
) {
    val bg = when {
        isActive && isTarget -> MaterialTheme.colorScheme.primary
        isActive -> MaterialTheme.colorScheme.secondaryContainer
        isTarget -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val fg = when {
        isActive && isTarget -> MaterialTheme.colorScheme.onPrimary
        isActive -> MaterialTheme.colorScheme.onSecondaryContainer
        isTarget -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg
    ) {
        Text(
            text = if (isTarget) "★ ${phase.label}" else phase.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isActive || isTarget) FontWeight.SemiBold else FontWeight.Normal,
            color = fg,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ReferencePoseCanvas(
    points: Map<Int, PosePoint>,
    facingRight: Boolean,
    highlight: Boolean,
    modifier: Modifier = Modifier
) {
    val lineColor = if (highlight) Color(0xFF38BDF8) else Color(0xFF7DD3FC).copy(alpha = 0.85f)
    val headColor = if (highlight) Color(0xFFFACC15) else Color(0xFFBAE6FD)
    val groundColor = Color.White.copy(alpha = 0.22f)
    val dirX = if (facingRight) 1f else -1f

    Canvas(modifier = modifier) {
        val centerX = size.width * 0.5f
        val hipY = size.height * 0.53f
        val scale = minOf(size.width, size.height) * 0.72f
        val groundY = hipY + 0.52f * scale

        // 地面ガイド線
        drawLine(
            color = groundColor,
            start = Offset(size.width * 0.1f, groundY),
            end = Offset(size.width * 0.9f, groundY),
            strokeWidth = 2f
        )

        REFERENCE_EDGES.forEach { (fromIdx, toIdx) ->
            val a = points[fromIdx]
            val b = points[toIdx]
            if (a != null && b != null) {
                drawLine(
                    color = lineColor,
                    start = Offset(centerX + a.x * dirX * scale, hipY + a.y * scale),
                    end = Offset(centerX + b.x * dirX * scale, hipY + b.y * scale),
                    strokeWidth = if (highlight) 9f else 7f,
                    cap = StrokeCap.Round
                )
            }
        }
        points.forEach { (idx, pt) ->
            val cx = centerX + pt.x * dirX * scale
            val cy = hipY + pt.y * scale
            val radius = if (idx == FormCheckLandmarks.NOSE) 14f else 7f
            val color = if (idx == FormCheckLandmarks.NOSE) headColor else Color.White
            drawCircle(color = color, radius = radius, center = Offset(cx, cy))
        }
    }
}
