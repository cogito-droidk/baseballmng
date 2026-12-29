package com.example.baseballscoresheet.ui.score

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * グラウンド図タップ＆一筆書きドラッグ式・守備位置＆送球経路ピッカー
 * - 単一選択（フライ・ヒット・エラー）と送球つなぎ（ゴロ・犠打・併殺）の両対応
 * - 送球つなぎ時は「1タップ自動補完」と「指でなぞる一筆書きドラッグ（例: 6→4→3）」が完全共存
 */
@Composable
fun FieldDirectionPicker(
    selectedFielders: List<Int>,
    onFielderTapped: (Int) -> Unit,
    onUndoFielder: () -> Unit,
    onClearFielders: () -> Unit,
    modifier: Modifier = Modifier,
    allowChaining: Boolean = true,
    quickSuggestions: List<Pair<String, List<Int>>> = emptyList(),
    onSuggestionSelected: (List<Int>) -> Unit = {},
    onChainDragged: (List<Int>) -> Unit = onSuggestionSelected,
    showOutfieldGapButtons: Boolean = false,
    hitLocation: String? = null,
    onGapTapped: (List<Int>) -> Unit = {},
    helperHint: String = "グラウンドの守備位置をタップ／なぞって選択",
    maxFielders: Int = 9
) {
    // 守備位置の定義 (番号, 略称, 正規化座標 X: 0..1, Y: 0..1)
    // 三塁(5)→一塁(3)の直線ドラッグで投手(1)を誤って巻き込まないようY座標クリアランスを確保
    val positions = remember(maxFielders) {
        buildList {
            add(Triple(1, "投", Offset(0.50f, 0.64f)))
            add(Triple(2, "捕", Offset(0.50f, 0.88f)))
            add(Triple(3, "一", Offset(0.76f, 0.55f)))
            add(Triple(4, "二", Offset(0.62f, 0.40f)))
            add(Triple(5, "三", Offset(0.24f, 0.55f)))
            add(Triple(6, "遊", Offset(0.38f, 0.40f)))
            add(Triple(7, "左", Offset(0.20f, 0.22f)))
            add(Triple(8, "中", Offset(0.50f, 0.14f)))
            add(Triple(9, "右", Offset(0.80f, 0.22f)))
            if (maxFielders >= 10) {
                add(Triple(10, "中セ", Offset(0.50f, 0.30f)))
            }
        }
    }

    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val startHitRadiusPx = with(density) { 30.dp.toPx() }
    val dragHitRadiusPx = with(density) { 18.dp.toPx() }

    // 一筆書きドラッグ中の一時状態
    val activeDragChain = remember { mutableStateListOf<Int>() }
    var activePointerPos by remember { mutableStateOf<Offset?>(null) }

    val displayedFielders = if (activeDragChain.isNotEmpty()) activeDragChain.toList() else selectedFielders

    val currentAllowChaining by rememberUpdatedState(allowChaining)
    val currentOnTap by rememberUpdatedState(onFielderTapped)
    val currentOnChainDragged by rememberUpdatedState(onChainDragged)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 送球経路・打球方向の表示バー
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 36.dp)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (allowChaining) "送球経路: " else "打球方向: ",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val routeText = when {
                    displayedFielders.isEmpty() -> helperHint
                    showOutfieldGapButtons && hitLocation == "GAP" && displayedFielders == listOf(7, 8) -> "左中間 (7・8)"
                    showOutfieldGapButtons && hitLocation == "GAP" && displayedFielders == listOf(8, 9) -> "右中間 (8・9)"
                    else -> displayedFielders.joinToString(" → ") { num ->
                        val name = positions.find { it.first == num }?.second ?: ""
                        "$num($name)"
                    }
                }
                Text(
                    text = routeText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (displayedFielders.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f) else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )

                if (selectedFielders.isNotEmpty() && activeDragChain.isEmpty()) {
                    if (allowChaining && selectedFielders.size > 1) {
                        TextButton(
                            onClick = onUndoFielder,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text("1つ戻す", fontSize = 11.sp)
                        }
                    }
                    TextButton(
                        onClick = onClearFielders,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text("クリア", fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        // ワンタップ候補チップ（ゴロ・併殺・ヒット方向など）
        if (quickSuggestions.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                quickSuggestions.forEach { (label, route) ->
                    val isMatched = displayedFielders == route
                    FilterChip(
                        selected = isMatched,
                        onClick = { onSuggestionSelected(route) },
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isMatched) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    )
                }
            }
        }

        // グラウンド描画 + 統合タップ＆一筆書きドラッグ検出コンテナ
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(232.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF103416))
                .border(1.5.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
        ) {
            val widthPx = constraints.maxWidth.toFloat()
            val heightPx = constraints.maxHeight.toFloat()

            fun findHitFielder(pos: Offset, radius: Float): Int? {
                var bestNum: Int? = null
                var bestDist = radius
                for ((num, _, norm) in positions) {
                    val cx = norm.x * widthPx
                    val cy = norm.y * heightPx
                    val d = hypot(pos.x - cx, pos.y - cy)
                    if (d <= bestDist) {
                        bestDist = d
                        bestNum = num
                    }
                }
                return bestNum
            }

            // グラウンド背景＋送球矢印ライン＋一筆書き中のライブ補助線
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(widthPx, heightPx, maxFielders) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = true)
                            down.consume()
                            val firstHit = findHitFielder(down.position, startHitRadiusPx)
                            if (firstHit == null) {
                                // グラウンド図内の余白タップが ModalBottomSheet のスワイプクローズへ漏れないよう消費する
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    change.consume()
                                    if (!change.pressed) break
                                }
                                return@awaitEachGesture
                            }

                            val dragTracker = FieldDragChainTracker(dwellMs = 170L)
                            dragTracker.start(firstHit, down.uptimeMillis)
                            activeDragChain.clear()
                            activeDragChain.add(firstHit)
                            activePointerPos = down.position
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)

                            var finishedNormally = false
                            var lastPointerPos = down.position
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        finishedNormally = true
                                        lastPointerPos = change.position
                                        break
                                    }
                                    change.consume()
                                    activePointerPos = change.position
                                    lastPointerPos = change.position
                                    if (currentAllowChaining) {
                                        val hit = findHitFielder(change.position, dragHitRadiusPx)
                                        val added = dragTracker.onMove(hit, change.uptimeMillis)
                                        if (added != null) {
                                            activeDragChain.add(added)
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    } else {
                                        val hit = findHitFielder(change.position, dragHitRadiusPx)
                                        if (hit != null && activeDragChain.firstOrNull() != hit) {
                                            activeDragChain.clear()
                                            activeDragChain.add(hit)
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                }
                            } finally {
                                if (finishedNormally && currentAllowChaining) {
                                    val endHit = findHitFielder(lastPointerPos, startHitRadiusPx)
                                    val endAdded = dragTracker.finish(endHit)
                                    if (endAdded != null) {
                                        activeDragChain.add(endAdded)
                                    }
                                }
                                val resultChain = activeDragChain.toList()
                                activeDragChain.clear()
                                activePointerPos = null
                                if (finishedNormally && resultChain.isNotEmpty()) {
                                    if (resultChain.size >= 2 && currentAllowChaining) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        currentOnChainDragged(resultChain)
                                    } else {
                                        currentOnTap(resultChain.first())
                                    }
                                }
                            }
                        }
                    }
            ) {
                val cx = widthPx * 0.5f
                val homeY = heightPx * 0.88f
                val moundY = heightPx * 0.62f
                val firstX = widthPx * 0.74f
                val firstY = heightPx * 0.58f
                val thirdX = widthPx * 0.26f
                val thirdY = heightPx * 0.58f
                val secondX = widthPx * 0.5f
                val secondY = heightPx * 0.36f

                val home = Offset(cx, homeY)
                val first = Offset(firstX, firstY)
                val second = Offset(secondX, secondY)
                val third = Offset(thirdX, thirdY)
                val mound = Offset(cx, moundY)

                val grassLight = Color(0xFF236B2E)
                val grassDark = Color(0xFF1C5A26)
                val dirtColor = Color(0xFFB87B4B)
                val dirtTrackColor = Color(0xFF8C5A34)
                val moundDirtColor = Color(0xFFC48858)

                // 1. 外野ウォーニングトラック（外周の土アーチ：パネル下端まで覆いフェアゾーン欠けを防止）
                val fenceEdgeY = heightPx * 0.36f
                val fenceCtrlY = -heightPx * 0.22f
                val trackOffset = heightPx * 0.065f
                val warningTrackPath = Path().apply {
                    moveTo(-widthPx * 0.15f, heightPx * 1.05f)
                    lineTo(-widthPx * 0.15f, fenceEdgeY)
                    quadraticTo(widthPx * 0.5f, fenceCtrlY, widthPx * 1.15f, fenceEdgeY)
                    lineTo(widthPx * 1.15f, heightPx * 1.05f)
                    close()
                }
                drawPath(warningTrackPath, color = dirtTrackColor)

                // 2. 外野フェンス内側の芝エリアに天然芝ストライプをクリップ描画（インフィールド周囲まで継ぎ目なく描画）
                val outfieldGrassPath = Path().apply {
                    moveTo(-widthPx * 0.15f, heightPx * 1.05f)
                    lineTo(-widthPx * 0.15f, fenceEdgeY + trackOffset)
                    quadraticTo(widthPx * 0.5f, fenceCtrlY + trackOffset * 1.35f, widthPx * 1.15f, fenceEdgeY + trackOffset)
                    lineTo(widthPx * 1.15f, heightPx * 1.05f)
                    close()
                }
                clipPath(outfieldGrassPath) {
                    val stripeCount = 12
                    val stripeWidth = widthPx / stripeCount
                    for (i in 0 until stripeCount) {
                        drawRect(
                            color = if (i % 2 == 0) grassLight else grassDark,
                            topLeft = Offset(i * stripeWidth, 0f),
                            size = Size(stripeWidth + 1f, heightPx)
                        )
                    }
                }

                // 外野フェンス白線アーチ
                val fenceArcPath = Path().apply {
                    moveTo(-widthPx * 0.15f, fenceEdgeY)
                    quadraticTo(widthPx * 0.5f, fenceCtrlY, widthPx * 1.15f, fenceEdgeY)
                }
                drawPath(fenceArcPath, color = Color.White.copy(alpha = 0.55f), style = Stroke(width = 2.8f))

                // 3. 内野アンツーカー（扇形の土）
                val infieldDirtPath = Path().apply {
                    moveTo(home.x, home.y + 8f)
                    lineTo(first.x + 28f, first.y + 6f)
                    cubicTo(
                        first.x + 42f, second.y - 20f,
                        third.x - 42f, second.y - 20f,
                        third.x - 28f, third.y + 6f
                    )
                    close()
                }
                drawPath(infieldDirtPath, color = dirtColor)

                // 4. 内野芝生ダイヤモンド
                val infieldInset = 0.76f
                val centerInfield = Offset(cx, moundY)
                fun lerpInfield(p: Offset): Offset = Offset(
                    centerInfield.x + (p.x - centerInfield.x) * infieldInset,
                    centerInfield.y + (p.y - centerInfield.y) * infieldInset
                )
                val innerGrassPath = Path().apply {
                    val hIn = lerpInfield(home)
                    val fIn = lerpInfield(first)
                    val sIn = lerpInfield(second)
                    val tIn = lerpInfield(third)
                    moveTo(hIn.x, hIn.y)
                    lineTo(fIn.x, fIn.y)
                    lineTo(sIn.x, sIn.y)
                    lineTo(tIn.x, tIn.y)
                    close()
                }
                drawPath(innerGrassPath, color = grassLight)

                // マウンド＆各ベース周囲の土サークル
                drawCircle(color = moundDirtColor, radius = widthPx * 0.062f, center = mound)
                drawCircle(color = dirtColor, radius = widthPx * 0.072f, center = home)
                drawCircle(color = dirtColor, radius = widthPx * 0.036f, center = first)
                drawCircle(color = dirtColor, radius = widthPx * 0.036f, center = second)
                drawCircle(color = dirtColor, radius = widthPx * 0.036f, center = third)

                // 5. ファウルライン
                val foulLength = 2.4f
                val rightFoulEnd = Offset(home.x + (first.x - home.x) * foulLength, home.y + (first.y - home.y) * foulLength)
                val leftFoulEnd = Offset(home.x + (third.x - home.x) * foulLength, home.y + (third.y - home.y) * foulLength)
                drawLine(Color.White.copy(alpha = 0.85f), home, rightFoulEnd, strokeWidth = 2.6f)
                drawLine(Color.White.copy(alpha = 0.85f), home, leftFoulEnd, strokeWidth = 2.6f)

                // 6. ダイヤモンドベースライン
                val diamondPath = Path().apply {
                    moveTo(home.x, home.y)
                    lineTo(first.x, first.y)
                    lineTo(second.x, second.y)
                    lineTo(third.x, third.y)
                    close()
                }
                drawPath(diamondPath, color = Color.White.copy(alpha = 0.78f), style = Stroke(width = 2f))

                // ピッチャープレート
                drawRect(color = Color.White, topLeft = Offset(mound.x - 6f, mound.y - 2f), size = Size(12f, 4f))

                // 各ベース
                val baseSize = 7.5f
                fun drawSquareBase(center: Offset) {
                    val p = Path().apply {
                        moveTo(center.x, center.y - baseSize)
                        lineTo(center.x + baseSize, center.y)
                        lineTo(center.x, center.y + baseSize)
                        lineTo(center.x - baseSize, center.y)
                        close()
                    }
                    drawPath(p, color = Color.White)
                    drawPath(p, color = Color.Gray, style = Stroke(width = 1f))
                }
                drawSquareBase(first)
                drawSquareBase(second)
                drawSquareBase(third)

                // ホームベース（五角形）＆バッターボックス
                val homePlate = Path().apply {
                    moveTo(home.x, home.y - 6f)
                    lineTo(home.x + 6f, home.y)
                    lineTo(home.x + 6f, home.y + 6f)
                    lineTo(home.x - 6f, home.y + 6f)
                    lineTo(home.x - 6f, home.y)
                    close()
                }
                drawPath(homePlate, color = Color.White)
                drawRect(color = Color.White.copy(alpha = 0.6f), topLeft = Offset(home.x - 16f, home.y - 5f), size = Size(6.5f, 13f), style = Stroke(width = 1.3f))
                drawRect(color = Color.White.copy(alpha = 0.6f), topLeft = Offset(home.x + 9.5f, home.y - 5f), size = Size(6.5f, 13f), style = Stroke(width = 1.3f))

                // 確定／ドラッグ中の送球矢印ライン
                if (displayedFielders.size >= 2) {
                    for (i in 0 until displayedFielders.size - 1) {
                        val fromPos = positions.find { it.first == displayedFielders[i] }?.third
                        val toPos = positions.find { it.first == displayedFielders[i + 1] }?.third
                        if (fromPos != null && toPos != null) {
                            val start = Offset(fromPos.x * widthPx, fromPos.y * heightPx)
                            val end = Offset(toPos.x * widthPx, toPos.y * heightPx)
                            drawLine(
                                color = com.example.baseballscoresheet.theme.FieldThrowLine,
                                start = start,
                                end = end,
                                strokeWidth = 5.5f,
                                cap = StrokeCap.Round
                            )
                            val mid = Offset((start.x + end.x) / 2f, (start.y + end.y) / 2f)
                            val angle = atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
                            val arrowLen = 12f
                            val p1 = Offset(
                                mid.x - arrowLen * cos(angle - 0.55).toFloat(),
                                mid.y - arrowLen * sin(angle - 0.55).toFloat()
                            )
                            val p2 = Offset(
                                mid.x - arrowLen * cos(angle + 0.55).toFloat(),
                                mid.y - arrowLen * sin(angle + 0.55).toFloat()
                            )
                            drawLine(com.example.baseballscoresheet.theme.FieldThrowLine, mid, p1, strokeWidth = 4f, cap = StrokeCap.Round)
                            drawLine(com.example.baseballscoresheet.theme.FieldThrowLine, mid, p2, strokeWidth = 4f, cap = StrokeCap.Round)
                        }
                    }
                }

                // 一筆書きドラッグ中：最後のノードから現在の指先まで破線ガイドを描画
                val pointer = activePointerPos
                val lastNodeNum = activeDragChain.lastOrNull()
                if (allowChaining && pointer != null && lastNodeNum != null) {
                    val lastPos = positions.find { it.first == lastNodeNum }?.third
                    if (lastPos != null) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.85f),
                            start = Offset(lastPos.x * widthPx, lastPos.y * heightPx),
                            end = pointer,
                            strokeWidth = 3.5f,
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                        )
                    }
                }
            }

            // ポジションノードのビジュアル表示（ジェスチャーは下の Canvas が一括処理）
            positions.forEach { (num, name, offset) ->
                val indices = displayedFielders.mapIndexedNotNull { idx, f -> if (f == num) idx else null }
                val isSelected = indices.isNotEmpty()
                val firstIdx = indices.firstOrNull() ?: -1
                val isActiveHead = activeDragChain.lastOrNull() == num

                val nodeBgColor = when {
                    firstIdx == 0 -> com.example.baseballscoresheet.theme.FieldNodeFirst
                    isSelected -> com.example.baseballscoresheet.theme.FieldNodeOther
                    else -> Color.White.copy(alpha = 0.94f)
                }
                val nodeTextColor = if (isSelected) Color.White else Color(0xFF1E293B)
                val nodeSize = 40.dp

                Box(
                    modifier = Modifier
                        .offset(
                            x = (maxWidth * offset.x) - (nodeSize / 2),
                            y = (maxHeight * offset.y) - (nodeSize / 2)
                        )
                        .size(nodeSize)
                        .scale(if (isActiveHead) 1.18f else 1f)
                        .shadow(if (isActiveHead) 8.dp else 4.dp, shape = CircleShape)
                        .background(nodeBgColor, shape = CircleShape)
                        .then(
                            if (isSelected) Modifier.border(2.dp, Color.White, CircleShape) else Modifier
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (isSelected && allowChaining) {
                            val badge = indices.joinToString(",") { idx ->
                                "①②③④⑤".getOrNull(idx)?.toString() ?: "${idx + 1}"
                            }
                            Text(
                                text = badge,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFFEF08A),
                                lineHeight = 9.sp
                            )
                        }
                        Text(
                            text = "$num$name",
                            fontSize = if (isSelected && allowChaining) 10.sp else 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = nodeTextColor,
                            textAlign = TextAlign.Center,
                            lineHeight = 12.sp
                        )
                    }
                }
            }

            // 安打時の「左中間」「右中間」1タップボタン（7-8間・8-9間）
            if (showOutfieldGapButtons) {
                val gapButtons = listOf(
                    Triple("左中間", listOf(7, 8), Offset(0.35f, 0.18f)),
                    Triple("右中間", listOf(8, 9), Offset(0.65f, 0.18f))
                )
                gapButtons.forEach { (label, gapRoute, normOffset) ->
                    val isGapSelected = hitLocation == "GAP" && displayedFielders == gapRoute
                    val btnWidth = 52.dp
                    val btnHeight = 26.dp
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onGapTapped(gapRoute)
                        },
                        shape = RoundedCornerShape(13.dp),
                        color = if (isGapSelected) {
                            com.example.baseballscoresheet.theme.FieldNodeFirst
                        } else {
                            Color.Black.copy(alpha = 0.58f)
                        },
                        border = androidx.compose.foundation.BorderStroke(
                            width = if (isGapSelected) 1.5.dp else 1.dp,
                            color = if (isGapSelected) Color.White else Color.White.copy(alpha = 0.65f)
                        ),
                        shadowElevation = if (isGapSelected) 6.dp else 2.dp,
                        modifier = Modifier
                            .offset(
                                x = (maxWidth * normOffset.x) - (btnWidth / 2),
                                y = (maxHeight * normOffset.y) - (btnHeight / 2)
                            )
                            .size(width = btnWidth, height = btnHeight)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = label,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 一筆書きドラッグ送球経路の誤通過（例：三塁→一塁で投手を通過して5-1-3になる問題）を防ぐトラッカー。
 * - 開始点と指を離した終点は確実に記録する
 * - 途中の野手は [dwellMs] 以上滞在した場合のみ中継点として追加し、素早い直線通過を無視する
 */
internal class FieldDragChainTracker(
    private val dwellMs: Long = 170L
) {
    private val chain = mutableListOf<Int>()
    private var pendingFielder: Int? = null
    private var pendingSinceMs: Long = 0L

    fun start(firstFielder: Int, timeMs: Long) {
        chain.clear()
        chain.add(firstFielder)
        pendingFielder = null
        pendingSinceMs = timeMs
    }

    /**
     * ドラッグ移動時に呼び出し、新たに確定した中継野手番号（なければ null）を返す。
     */
    fun onMove(hitFielder: Int?, timeMs: Long): Int? {
        if (hitFielder == null || hitFielder == chain.lastOrNull()) {
            pendingFielder = null
            return null
        }
        if (pendingFielder != hitFielder) {
            pendingFielder = hitFielder
            pendingSinceMs = timeMs
            return null
        }
        if (timeMs - pendingSinceMs >= dwellMs) {
            chain.add(hitFielder)
            pendingFielder = null
            return hitFielder
        }
        return null
    }

    /**
     * 指を離した際に呼び出し、終点野手が未登録なら追加して返す。
     */
    fun finish(endHitFielder: Int?): Int? {
        if (endHitFielder != null && endHitFielder != chain.lastOrNull()) {
            chain.add(endHitFielder)
            return endHitFielder
        }
        return null
    }

    fun currentChain(): List<Int> = chain.toList()
}

@Preview(showBackground = true)
@Composable
private fun FieldDirectionPickerPreview() {
    BaseballScoreSheetTheme {
        FieldDirectionPicker(
            selectedFielders = listOf(6, 4, 3),
            onFielderTapped = {},
            onUndoFielder = {},
            onClearFielders = {},
            quickSuggestions = listOf("6-4-3" to listOf(6, 4, 3), "4-6-3" to listOf(4, 6, 3)),
            modifier = Modifier.padding(12.dp)
        )
    }
}
