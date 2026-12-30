package com.example.baseballscoresheet.ui.score

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.theme.LocalRefinedUi
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import kotlin.math.abs
import kotlin.math.hypot

/**
 * フリック入力の方向
 */
enum class FlickDirection {
    CENTER,
    UP,
    DOWN,
    LEFT,
    RIGHT
}

/**
 * ドラッグ変位量からフリック方向を判定する純粋関数（単体テスト対象）
 */
fun resolveFlickDirection(
    dx: Float,
    dy: Float,
    thresholdPx: Float,
    allowedDirections: Set<FlickDirection>
): FlickDirection {
    if (!dx.isFinite() || !dy.isFinite() || !thresholdPx.isFinite() || thresholdPx <= 0f) {
        return FlickDirection.CENTER
    }
    val dist = hypot(dx, dy)
    if (dist < thresholdPx) return FlickDirection.CENTER

    val allowHorizontal = FlickDirection.LEFT in allowedDirections || FlickDirection.RIGHT in allowedDirections
    val allowVertical = FlickDirection.UP in allowedDirections || FlickDirection.DOWN in allowedDirections

    val candidate = when {
        allowHorizontal && allowVertical -> {
            if (abs(dx) >= abs(dy)) {
                if (dx > 0f) FlickDirection.RIGHT else FlickDirection.LEFT
            } else {
                if (dy < 0f) FlickDirection.UP else FlickDirection.DOWN
            }
        }
        allowVertical -> {
            if (abs(dy) >= thresholdPx) {
                if (dy < 0f) FlickDirection.UP else FlickDirection.DOWN
            } else FlickDirection.CENTER
        }
        allowHorizontal -> {
            if (abs(dx) >= thresholdPx) {
                if (dx > 0f) FlickDirection.RIGHT else FlickDirection.LEFT
            } else FlickDirection.CENTER
        }
        else -> FlickDirection.CENTER
    }

    return if (candidate in allowedDirections) candidate else FlickDirection.CENTER
}

/**
 * フリック入力対応アクションボタン
 * - タップで通常アクション（onTap）
 * - 押し込み＆スライドでボタン直上に十字ガイドを表示し、離した方向で onFlick を発火
 * - 指を中央に戻して離せば無操作キャンセルできる安全設計（一度もフリック領域に入らずに離した場合のみ onTap）
 */
@Composable
fun FlickActionButton(
    label: String,
    subHint: String,
    containerColor: Color,
    contentColor: Color,
    flickLabels: Map<FlickDirection, String>,
    onTap: () -> Unit,
    onFlick: (FlickDirection) -> Unit,
    modifier: Modifier = Modifier,
    centerPopupLabel: String = label,
    enabled: Boolean = true
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val thresholdPx = with(density) { 26.dp.toPx() }
    val popupVerticalGapPx = with(density) { 10.dp.roundToPx() }
    val popupHorizontalMarginPx = with(density) { 8.dp.roundToPx() }
    val popupPositionProvider = remember(popupVerticalGapPx, popupHorizontalMarginPx) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ): IntOffset {
                val idealX = anchorBounds.left + (anchorBounds.width - popupContentSize.width) / 2
                val maxX = (windowSize.width - popupContentSize.width - popupHorizontalMarginPx)
                    .coerceAtLeast(popupHorizontalMarginPx)
                val clampedX = idealX.coerceIn(popupHorizontalMarginPx, maxX)
                val topClampPx = popupHorizontalMarginPx + with(density) { 28.dp.roundToPx() }
                val idealY = anchorBounds.top - popupContentSize.height - popupVerticalGapPx
                val clampedY = idealY.coerceAtLeast(topClampPx)
                return IntOffset(clampedX, clampedY)
            }
        }
    }

    val allowedDirections = remember(flickLabels) { flickLabels.keys }

    var isPressed by remember { mutableStateOf(false) }
    var activeDirection by remember { mutableStateOf(FlickDirection.CENTER) }
    var hasLeftCenter by remember { mutableStateOf(false) }

    // 最新のコールバックを pointerInput 内で安全に参照するため rememberUpdatedState を使用
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnFlick by rememberUpdatedState(onFlick)
    val currentAllowed by rememberUpdatedState(allowedDirections)
    val currentEnabled by rememberUpdatedState(enabled)

    val refined = LocalRefinedUi.current
    val btnShape = RoundedCornerShape(if (refined) 10.dp else 14.dp)

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = if (!enabled) containerColor.copy(alpha = 0.4f)
            else if (isPressed) containerColor.copy(alpha = 0.85f)
            else containerColor,
            contentColor = contentColor,
            shape = btnShape,
            shadowElevation = if (refined || isPressed) 0.dp else 2.dp,
            modifier = Modifier
                .fillMaxSize()
                .clip(btnShape)
                .semantics {
                    role = Role.Button
                    contentDescription = if (subHint.isNotBlank()) "$label（$subHint）" else label
                    onClick(label = label) {
                        if (currentEnabled) {
                            currentOnTap()
                            true
                        } else {
                            false
                        }
                    }
                }
                .pointerInput(thresholdPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!currentEnabled) return@awaitEachGesture

                        isPressed = true
                        activeDirection = FlickDirection.CENTER
                        hasLeftCenter = false
                        var totalDelta = Offset.Zero
                        var lastDir = FlickDirection.CENTER
                        var enteredFlick = false
                        var completedNormally = false

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    completedNormally = true
                                    break
                                }
                                val delta = change.positionChange()
                                if (delta != Offset.Zero) {
                                    totalDelta += delta
                                    change.consume()
                                    val newDir = resolveFlickDirection(
                                        dx = totalDelta.x,
                                        dy = totalDelta.y,
                                        thresholdPx = thresholdPx,
                                        allowedDirections = currentAllowed
                                    )
                                    if (newDir != lastDir) {
                                        if (newDir != FlickDirection.CENTER) {
                                            enteredFlick = true
                                            hasLeftCenter = true
                                        }
                                        lastDir = newDir
                                        activeDirection = newDir
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            }
                        } finally {
                            isPressed = false
                            activeDirection = FlickDirection.CENTER
                            hasLeftCenter = false
                        }

                        if (completedNormally) {
                            when {
                                lastDir == FlickDirection.CENTER && !enteredFlick -> {
                                    currentOnTap()
                                }
                                lastDir == FlickDirection.CENTER && enteredFlick -> {
                                    // 一度フリック方向へ移動した後に中央へ戻して離した場合は無操作キャンセル
                                }
                                else -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    currentOnFlick(lastDir)
                                }
                            }
                        }
                    }
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp, vertical = if (refined) 2.dp else 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = label,
                    fontSize = when {
                        refined && label.length >= 7 -> 10.5.sp
                        label.length >= 7 -> 11.5.sp
                        else -> 14.sp
                    },
                    fontWeight = if (refined) FontWeight.Bold else FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                if (subHint.isNotBlank()) {
                    Text(
                        text = subHint,
                        fontSize = 11.sp,
                        color = contentColor.copy(alpha = 0.92f),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 12.sp
                    )
                }
            }
        }

        // 押し込み中にボタン直上へフローティング十字ガイドを表示（画面左右端からはみ出さないようクランプ）
        if (isPressed) {
            Popup(
                popupPositionProvider = popupPositionProvider,
                properties = PopupProperties(focusable = false, clippingEnabled = false)
            ) {
                FlickCrossGuidePopup(
                    centerLabel = if (hasLeftCenter) "キャンセル" else centerPopupLabel,
                    flickLabels = flickLabels,
                    activeDirection = activeDirection,
                    accentColor = containerColor
                )
            }
        }
    }
}

@Composable
private fun FlickCrossGuidePopup(
    centerLabel: String,
    flickLabels: Map<FlickDirection, String>,
    activeDirection: FlickDirection,
    accentColor: Color
) {
    val hasHorizontal = FlickDirection.LEFT in flickLabels || FlickDirection.RIGHT in flickLabels

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        shadowElevation = 8.dp,
        border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // 上
            flickLabels[FlickDirection.UP]?.let { upText ->
                FlickGuideChip(
                    text = "↑ $upText",
                    isSelected = activeDirection == FlickDirection.UP,
                    accentColor = accentColor
                )
            }

            // 中段（左・中央・右）
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (hasHorizontal) {
                    flickLabels[FlickDirection.LEFT]?.let { leftText ->
                        FlickGuideChip(
                            text = "← $leftText",
                            isSelected = activeDirection == FlickDirection.LEFT,
                            accentColor = accentColor
                        )
                    }
                }
                FlickGuideChip(
                    text = centerLabel,
                    isSelected = activeDirection == FlickDirection.CENTER,
                    accentColor = MaterialTheme.colorScheme.secondary,
                    isCenter = true
                )
                if (hasHorizontal) {
                    flickLabels[FlickDirection.RIGHT]?.let { rightText ->
                        FlickGuideChip(
                            text = "$rightText →",
                            isSelected = activeDirection == FlickDirection.RIGHT,
                            accentColor = accentColor
                        )
                    }
                }
            }

            // 下
            flickLabels[FlickDirection.DOWN]?.let { downText ->
                FlickGuideChip(
                    text = "↓ $downText",
                    isSelected = activeDirection == FlickDirection.DOWN,
                    accentColor = accentColor
                )
            }
        }
    }
}

@Composable
private fun FlickGuideChip(
    text: String,
    isSelected: Boolean,
    accentColor: Color,
    isCenter: Boolean = false
) {
    val bg = when {
        isSelected -> accentColor
        isCenter -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    }
    val fg = when {
        isSelected -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    Box(
        modifier = Modifier
            .background(bg, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = if (isSelected) 12.sp else 11.sp,
            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * フリック入力・一筆書き送球つなぎの操作ガイドダイアログ
 */
@Composable
fun FlickOperationGuideDialog(
    onDismiss: () -> Unit
) {
    AppFormBottomSheet(
        title = "フリック・一筆書き操作ガイド",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "各ボタンを押し込んでスライドすると、ボタンの上に方向ガイドが表示されます。指を中央に戻して離せばキャンセルでき、通常のタップ操作もそのまま使えます。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // 1. ストライク
            GuideCard(
                title = "1. ストライク（上・下・右フリック）",
                accentColor = com.example.baseballscoresheet.theme.ButtonStrike,
                center = "ストライク",
                up = "見逃し (○) ※2S時は即「見逃し三振」",
                down = "空振り (×) ※2S時は即「空振り三振」",
                right = "バント空振 (◎) ※2S時は即「バント空振り三振」"
            )

            // 2. ファウル
            GuideCard(
                title = "2. ファウル（上フリック）",
                accentColor = com.example.baseballscoresheet.theme.ButtonFoul,
                center = "ファウル (△)",
                up = "バントファウル (◬) ※2S時は即「スリーバント失敗」"
            )

            // 3. ヒット
            GuideCard(
                title = "3. ヒット（ベース配置の4方向）",
                accentColor = com.example.baseballscoresheet.theme.ButtonBatting,
                center = "ヒット",
                up = "二塁打",
                down = "本塁打",
                left = "三塁打",
                right = "単打"
            )

            // 4. アウト
            GuideCard(
                title = "4. アウト（打球軌道の4方向）",
                accentColor = com.example.baseballscoresheet.theme.OutRed,
                center = "アウト",
                up = "フライ",
                down = "ゴロ",
                left = "併殺打",
                right = "ライナー"
            )

            // 5. 四死球・他
            GuideCard(
                title = "5. 四死球・他（四球/死球は即確定！）",
                accentColor = MaterialTheme.colorScheme.primary,
                center = "四死球・他",
                up = "エラー",
                down = "野選",
                left = "死球(即記録)",
                right = "四球(即記録)"
            )

            // 6. 走塁（走者あり時）
            GuideCard(
                title = "6. 走塁（走者あり時・4方向フリック）",
                accentColor = MaterialTheme.colorScheme.primary,
                center = "走塁入力",
                up = "暴投 (WP)",
                down = "牽制",
                left = "ディレードスチール (DS)",
                right = "盗塁 (S)"
            )

            // 7. グラウンド一筆書き
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "7. グラウンド図「一筆書き送球つなぎ」",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "・普通のゴロ：1人目（例：6遊）をポンと1タップするだけで自動で「6-3」を補完します。\n・併殺・中継（例：6-4-3）：6(遊)に指を置き、離さずに 4(二) → 3(一) となぞるだけで1ストロークで送球経路を繋げます。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun GuideCard(
    title: String,
    accentColor: Color,
    center: String,
    up: String? = null,
    down: String? = null,
    left: String? = null,
    right: String? = null
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                modifier = Modifier.align(Alignment.Start)
            )
            if (up != null) {
                Text("↑ $up", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (left != null) {
                    Text("← $left", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accentColor,
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = center,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                if (right != null) {
                    Text("$right →", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                }
            }
            if (down != null) {
                Text("↓ $down", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun FlickActionButtonPreview() {
    BaseballScoreSheetTheme {
        Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FlickActionButton(
                label = "アウト",
                subHint = "↓ゴロ ↑飛 →直 ←併",
                containerColor = com.example.baseballscoresheet.theme.OutRed,
                contentColor = Color.White,
                flickLabels = mapOf(
                    FlickDirection.DOWN to "ゴロ",
                    FlickDirection.UP to "フライ",
                    FlickDirection.RIGHT to "ライナー",
                    FlickDirection.LEFT to "併殺打"
                ),
                onTap = {},
                onFlick = {},
                modifier = Modifier.weight(1f).height(54.dp)
            )
        }
    }
}
