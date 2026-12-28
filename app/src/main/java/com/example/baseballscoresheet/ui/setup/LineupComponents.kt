package com.example.baseballscoresheet.ui.setup

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import com.example.baseballscoresheet.ui.icons.outlined.DragHandle
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.ui.PositionUtils
import com.example.baseballscoresheet.ui.components.ClampFontScale
import com.example.baseballscoresheet.ui.components.ResponsiveGridPolicy
import com.example.baseballscoresheet.ui.getMultiColorBrush
import com.example.baseballscoresheet.ui.toPositionShort
import com.example.baseballscoresheet.ui.toPositionShortMulti

@Composable
fun GroundFieldView(
    lineups: List<GameLineup>,
    teamPlayers: List<Player>,
    selectedPlayerId: Long?,
    pulseAlpha: Float,
    onPlayerTapped: (Long) -> Unit,
    onPositionTapped: (String) -> Unit = {},
    isSwapCandidate: (Long) -> Boolean,
    useDH: Boolean = false,
    isTeeBall: Boolean = false,
    isTossBall: Boolean = false,
    changedPlayerIds: Set<Long> = emptySet(),
    selectedEmptyPosition: String? = null
) {
    val positionsWithCoords = remember(useDH, isTeeBall, isTossBall) {
        if (isTeeBall) {
            // Tボール用 10ポジション配置 (セカンドは2塁ベース、第1遊撃手は一二塁間、第2遊撃手は二三塁間)
            listOf(
                Triple("キャッチャー", 0.50f, 0.88f),
                Triple("ファースト", 0.78f, 0.60f),
                Triple("第1遊撃手", 0.66f, 0.46f),
                Triple("セカンド", 0.50f, 0.32f),
                Triple("第2遊撃手", 0.34f, 0.46f),
                Triple("サード", 0.22f, 0.60f),
                Triple("レフト", 0.13f, 0.20f),
                Triple("レフトセンター", 0.37f, 0.12f),
                Triple("ライトセンター", 0.63f, 0.12f),
                Triple("ライト", 0.87f, 0.20f)
            )
        } else if (isTossBall) {
            // トスボール用 10ポジション配置（通常の野球位置＋内野とセンターの間の「中セン」）
            listOf(
                Triple("ピッチャー", 0.50f, 0.58f),
                Triple("キャッチャー", 0.50f, 0.86f),
                Triple("ファースト", 0.77f, 0.58f),
                Triple("セカンド", 0.67f, 0.42f),
                Triple("サード", 0.23f, 0.58f),
                Triple("ショート", 0.33f, 0.42f),
                Triple("中セン", 0.50f, 0.26f),
                Triple("レフト", 0.18f, 0.22f),
                Triple("センター", 0.50f, 0.12f),
                Triple("ライト", 0.82f, 0.22f)
            )
        } else {
            val list = mutableListOf(
                Triple("ピッチャー", 0.50f, 0.58f),
                Triple("キャッチャー", 0.50f, 0.86f),
                Triple("ファースト", 0.77f, 0.58f),
                Triple("セカンド", 0.67f, 0.42f),
                Triple("サード", 0.23f, 0.58f),
                Triple("ショート", 0.33f, 0.42f),
                Triple("レフト", 0.18f, 0.22f),
                Triple("センター", 0.50f, 0.12f),
                Triple("ライト", 0.82f, 0.22f)
            )
            if (useDH) {
                list.add(Triple("ＤＨ", 0.14f, 0.84f))
            }
            list
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(304.dp)
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF103416))
            .border(1.5.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            val home = Offset(w * 0.5f, h * 0.86f)
            val first = Offset(w * 0.77f, h * 0.58f)
            val second = Offset(w * 0.5f, h * 0.30f)
            val third = Offset(w * 0.23f, h * 0.58f)
            val mound = Offset(w * 0.5f, h * 0.58f)

            val grassLight = Color(0xFF236B2E)
            val grassDark = Color(0xFF1C5A26)
            val dirtColor = Color(0xFFB87B4B)
            val dirtTrackColor = Color(0xFF8C5A34)
            val moundDirtColor = Color(0xFFC48858)

            // 1. 外野ウォーニングトラック（外周の土アーチ）
            val warningTrackPath = Path().apply {
                moveTo(home.x, home.y)
                lineTo(w * 1.05f, h * 0.30f)
                quadraticTo(w * 0.5f, -h * 0.16f, -w * 0.05f, h * 0.30f)
                close()
            }
            drawPath(path = warningTrackPath, color = dirtTrackColor)

            // 2. 外野フェンス内側の芝エリアに天然芝ストライプをクリップ描画
            val outfieldGrassPath = Path().apply {
                moveTo(home.x, home.y)
                lineTo(w * 1.02f, h * 0.33f)
                quadraticTo(w * 0.5f, -h * 0.09f, -w * 0.02f, h * 0.33f)
                close()
            }
            clipPath(outfieldGrassPath) {
                val stripeCount = 12
                val stripeWidth = w / stripeCount
                for (i in 0 until stripeCount) {
                    drawRect(
                        color = if (i % 2 == 0) grassLight else grassDark,
                        topLeft = Offset(i * stripeWidth, 0f),
                        size = androidx.compose.ui.geometry.Size(stripeWidth + 1f, h)
                    )
                }
            }

            // 外野フェンス白線（アーチ）
            val fenceArcPath = Path().apply {
                moveTo(-w * 0.05f, h * 0.30f)
                quadraticTo(w * 0.5f, -h * 0.16f, w * 1.05f, h * 0.30f)
            }
            drawPath(
                path = fenceArcPath,
                color = Color.White.copy(alpha = 0.55f),
                style = Stroke(width = 3f)
            )

            // 3. 内野ダートエリア（扇形の土）
            val dirtPath = Path().apply {
                moveTo(home.x, home.y + 10f)
                lineTo(first.x + 26f, first.y + 8f)
                cubicTo(
                    first.x + 42f, second.y - 22f,
                    third.x - 42f, second.y - 22f,
                    third.x - 26f, third.y + 8f
                )
                close()
            }
            drawPath(path = dirtPath, color = dirtColor)

            // 4. 内野芝（ダイヤモンド内側のグリーン）
            val infieldInset = 0.78f
            val centerInfield = Offset(w * 0.5f, h * 0.58f)
            fun lerpPoint(p: Offset, t: Float): Offset {
                return Offset(
                    centerInfield.x + (p.x - centerInfield.x) * t,
                    centerInfield.y + (p.y - centerInfield.y) * t
                )
            }
            val infieldGrassPath = Path().apply {
                val hIn = lerpPoint(home, infieldInset)
                val fIn = lerpPoint(first, infieldInset)
                val sIn = lerpPoint(second, infieldInset)
                val tIn = lerpPoint(third, infieldInset)
                moveTo(hIn.x, hIn.y)
                lineTo(fIn.x, fIn.y)
                lineTo(sIn.x, sIn.y)
                lineTo(tIn.x, tIn.y)
                close()
            }
            drawPath(path = infieldGrassPath, color = grassLight)

            // マウンド周囲の土＆ホーム周囲の土
            drawCircle(color = moundDirtColor, radius = w * 0.075f, center = mound)
            drawCircle(color = dirtColor, radius = w * 0.085f, center = home)
            drawCircle(color = dirtColor, radius = w * 0.042f, center = first)
            drawCircle(color = dirtColor, radius = w * 0.042f, center = second)
            drawCircle(color = dirtColor, radius = w * 0.042f, center = third)

            // 5. ファウルライン（白）
            val foulLength = 2.4f
            val rightFoulEnd = Offset(
                home.x + (first.x - home.x) * foulLength,
                home.y + (first.y - home.y) * foulLength
            )
            val leftFoulEnd = Offset(
                home.x + (third.x - home.x) * foulLength,
                home.y + (third.y - home.y) * foulLength
            )

            drawLine(color = Color.White.copy(alpha = 0.85f), start = home, end = rightFoulEnd, strokeWidth = 3f)
            drawLine(color = Color.White.copy(alpha = 0.85f), start = home, end = leftFoulEnd, strokeWidth = 3f)

            // 6. 内野ダイヤモンドライン
            val diamondPath = Path().apply {
                moveTo(home.x, home.y)
                lineTo(first.x, first.y)
                lineTo(second.x, second.y)
                lineTo(third.x, third.y)
                close()
            }
            drawPath(path = diamondPath, color = Color.White.copy(alpha = 0.75f), style = Stroke(width = 2.2f))

            // 7. ベース・プレート描画
            val baseSize = 9.5f
            listOf(first, second, third).forEach { pos ->
                val baseSquare = Path().apply {
                    moveTo(pos.x, pos.y - baseSize)
                    lineTo(pos.x + baseSize, pos.y)
                    lineTo(pos.x, pos.y + baseSize)
                    lineTo(pos.x - baseSize, pos.y)
                    close()
                }
                drawPath(path = baseSquare, color = Color.White)
                drawPath(path = baseSquare, color = Color.Gray, style = Stroke(width = 1f))
            }

            // ホームベース（白い五角形）
            val homePlate = Path().apply {
                moveTo(home.x, home.y - 8f)
                lineTo(home.x + 8f, home.y)
                lineTo(home.x + 8f, home.y + 8f)
                lineTo(home.x - 8f, home.y + 8f)
                lineTo(home.x - 8f, home.y)
                close()
            }
            drawPath(path = homePlate, color = Color.White)

            // バッターボックス / ティーボール用バッターズサークル
            if (isTeeBall) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.7f),
                    radius = w * 0.12f,
                    center = home,
                    style = Stroke(width = 2.5f)
                )
                val teeCenter = Offset(home.x, home.y + 14f)
                drawCircle(color = Color(0xFFFFD54F), radius = 6f, center = teeCenter)
                drawCircle(color = Color.Black, radius = 6f, center = teeCenter, style = Stroke(width = 1.5f))
            } else {
                drawRect(color = Color.White.copy(alpha = 0.6f), topLeft = Offset(home.x - 20f, home.y - 6f), size = androidx.compose.ui.geometry.Size(8f, 16f), style = Stroke(width = 1.5f))
                drawRect(color = Color.White.copy(alpha = 0.6f), topLeft = Offset(home.x + 12f, home.y - 6f), size = androidx.compose.ui.geometry.Size(8f, 16f), style = Stroke(width = 1.5f))
            }

            // ピッチャープレート (通常野球のみ)
            if (!isTeeBall) {
                drawRect(color = Color.White, topLeft = Offset(mound.x - 7f, mound.y - 2.5f), size = androidx.compose.ui.geometry.Size(14f, 5f))
            }
        }

        ClampFontScale(maxFontScale = 1.1f) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val w = maxWidth
            val h = maxHeight

            // 画面幅に応じたレスポンシブなカード幅（10人制や幅狭端末での重なりを軽減）
            val cardWidth = (w * 0.205f).coerceIn(66.dp, 82.dp)
            val cardHeight = 44.dp

            positionsWithCoords.forEach { (posName, pctX, pctY) ->
                val lineupItem = lineups.find { it.position == posName && (it.isStarter || it.battingOrder > 0) && it.position != "控え" }
                val player = teamPlayers.find { it.id == lineupItem?.playerId }

                val rawOffsetX = (w * pctX) - (cardWidth / 2)
                val rawOffsetY = (h * pctY) - (cardHeight / 2)
                val offsetX = rawOffsetX.coerceIn(4.dp, (w - cardWidth - 4.dp).coerceAtLeast(4.dp))
                val offsetY = rawOffsetY.coerceIn(4.dp, (h - cardHeight - 4.dp).coerceAtLeast(4.dp))

                val isSelected = (selectedPlayerId != null && selectedPlayerId == player?.id) ||
                    (player == null && selectedEmptyPosition == posName)
                val isCandidate = player != null && (selectedPlayerId != null || selectedEmptyPosition != null) && isSwapCandidate(player.id)
                val isChanged = player != null && player.id in changedPlayerIds

                PositionCard(
                    positionName = posName,
                    player = player,
                    battingOrder = lineupItem?.battingOrder,
                    isSelected = isSelected,
                    isSwapCandidate = isCandidate,
                    isChangedInInning = isChanged,
                    pulseAlpha = pulseAlpha,
                    onClick = {
                        if (player != null) {
                            onPlayerTapped(player.id)
                        } else {
                            onPositionTapped(posName)
                        }
                    },
                    modifier = Modifier
                        .absoluteOffset(x = offsetX, y = offsetY)
                        .size(width = cardWidth, height = cardHeight)
                )
            }
        }
        }
    }
}

@Composable
fun BattingOrderList(
    lineups: List<GameLineup>,
    teamPlayers: List<Player>,
    selectedPlayerId: Long?,
    pulseAlpha: Float,
    draggingOrder: Int?,
    dragOverOrder: Int?,
    onPlayerTapped: (Long) -> Unit,
    isSwapCandidate: (Long) -> Boolean,
    onDragStart: (Int) -> Unit = {},
    onDragEnd: () -> Unit = {},
    onDragCancel: () -> Unit = {},
    onDrag: (change: androidx.compose.ui.input.pointer.PointerInputChange, dragAmount: Offset, order: Int) -> Unit = { _, _, _ -> },
    onEmptySlotTapped: (Int) -> Unit = {},
    onPositionClick: (Int) -> Unit = {},
    onMoveUp: ((Int) -> Unit)? = null,
    onMoveDown: ((Int) -> Unit)? = null,
    onMoveItem: ((fromIndex: Int, toIndex: Int) -> Unit)? = null,
    useDH: Boolean = false,
    maxBattingOrder: Int = 9,
    canReorder: Boolean = true,
    absentPlayerIds: Set<Long> = emptySet(),
    selectedEmptyOrder: Int? = null
) {
    val reorderEnabled = canReorder && (onMoveItem != null || onMoveUp != null || onMoveDown != null)
    var draggedOrder by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var rowHeightPx by remember { mutableFloatStateOf(150f) }

    for (order in 1..maxBattingOrder) {
        val lineup = lineups.find { (it.isStarter || it.battingOrder > 0) && it.position != "控え" && it.battingOrder == order }
        val player = teamPlayers.find { it.id == lineup?.playerId }
        val isSelected = (selectedPlayerId != null && selectedPlayerId == player?.id) ||
            (player == null && selectedEmptyOrder == order)
        val isCandidate = player != null && (selectedPlayerId != null || selectedEmptyOrder != null) && isSwapCandidate(player.id)
        val isAttendanceAbsent = player != null && player.id in absentPlayerIds

        val isDragging = reorderEnabled && (draggedOrder == order || draggingOrder == order)
        val isDragOver = reorderEnabled && dragOverOrder == order

        val brush = player?.getMultiColorBrush()
            ?: if (lineup == null) {
                Brush.linearGradient(listOf(Color(0xFFFFEBEE), Color(0xFFFFEBEE)))
            } else {
                Brush.linearGradient(listOf(Color.LightGray.copy(alpha = 0.2f), Color.LightGray.copy(alpha = 0.2f)))
            }

        val borderColor = when {
            isDragging -> MaterialTheme.colorScheme.primary
            isDragOver -> Color.Cyan
            isSelected -> Color(0xFFFF9800)
            isCandidate -> Color(0xFF00E676).copy(alpha = pulseAlpha)
            lineup == null -> Color.Red.copy(alpha = 0.6f)
            else -> Color.LightGray.copy(alpha = 0.4f)
        }
        val borderWidth = when {
            isDragging || isDragOver -> 2.5.dp
            isSelected || isCandidate || lineup == null -> 2.dp
            else -> 1.dp
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .zIndex(if (reorderEnabled && draggedOrder == order) 10f else 0f)
                .graphicsLayer {
                    if (reorderEnabled && draggedOrder == order) {
                        translationY = dragOffsetY
                        scaleX = 1.02f
                        scaleY = 1.02f
                        shadowElevation = 14f
                    }
                }
                .onGloballyPositioned { coords ->
                    if (coords.size.height > 0) {
                        rowHeightPx = coords.size.height.toFloat()
                    }
                }
                .padding(horizontal = 12.dp, vertical = 2.dp)
                .border(width = borderWidth, color = borderColor, shape = RoundedCornerShape(8.dp))
                .clickable {
                    if (player != null) {
                        onPlayerTapped(player.id)
                    } else {
                        onEmptySlotTapped(order)
                    }
                },
            shape = RoundedCornerShape(8.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (reorderEnabled) {
                            val latestOnMoveItem = rememberUpdatedState(onMoveItem)
                            // ドラッグハンドル（タッチして上下ドラッグでリアルタイム並び替え）
                            Box(
                                modifier = Modifier
                                    .size(width = 24.dp, height = 30.dp)
                                    .pointerInput(reorderEnabled, maxBattingOrder) {
                                        var currentOrder = order
                                        try {
                                            detectDragGestures(
                                                onDragStart = {
                                                    currentOrder = order
                                                    draggedOrder = currentOrder
                                                    dragOffsetY = 0f
                                                },
                                                onDragEnd = {
                                                    draggedOrder = null
                                                    dragOffsetY = 0f
                                                },
                                                onDragCancel = {
                                                    draggedOrder = null
                                                    dragOffsetY = 0f
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragOffsetY += dragAmount.y
                                                    val stepPx = (rowHeightPx + 8f).coerceAtLeast(64f)
                                                    val threshold = stepPx * 0.6f
                                                    while (dragOffsetY > threshold && currentOrder < maxBattingOrder) {
                                                        latestOnMoveItem.value?.invoke(currentOrder - 1, currentOrder)
                                                        currentOrder += 1
                                                        draggedOrder = currentOrder
                                                        dragOffsetY -= stepPx
                                                    }
                                                    while (dragOffsetY < -threshold && currentOrder > 1) {
                                                        latestOnMoveItem.value?.invoke(currentOrder - 1, currentOrder - 2)
                                                        currentOrder -= 1
                                                        draggedOrder = currentOrder
                                                        dragOffsetY += stepPx
                                                    }
                                                }
                                            )
                                        } finally {
                                            if (draggedOrder == currentOrder) {
                                                draggedOrder = null
                                                dragOffsetY = 0f
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DragHandle,
                                    contentDescription = "ドラッグして打順変更",
                                    modifier = Modifier.size(18.dp),
                                    tint = if (draggedOrder == order) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }

                            Column(
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(20.dp)
                                    .padding(end = 2.dp)
                            ) {
                                IconButton(
                                    onClick = { onMoveUp?.invoke(order) },
                                    enabled = order > 1,
                                    modifier = Modifier.size(18.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.KeyboardArrowUp,
                                        contentDescription = "上へ",
                                        modifier = Modifier.size(15.dp),
                                        tint = if (order > 1) Color.DarkGray else Color.LightGray
                                    )
                                }
                                IconButton(
                                    onClick = { onMoveDown?.invoke(order) },
                                    enabled = order < maxBattingOrder,
                                    modifier = Modifier.size(18.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.KeyboardArrowDown,
                                        contentDescription = "下へ",
                                        modifier = Modifier.size(15.dp),
                                        tint = if (order < maxBattingOrder) Color.DarkGray else Color.LightGray
                                    )
                                }
                            }
                        }

                        Text(
                            text = "$order",
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            color = Color.Gray,
                            modifier = Modifier.width(22.dp)
                        )

                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isAttendanceAbsent) MaterialTheme.colorScheme.error else Color.LightGray.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 6.dp)
                                .alpha(if (isAttendanceAbsent) 0.55f else 1.0f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .background(brush = brush)
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            ) {
                                Column {
                                    if (player != null) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (isAttendanceAbsent) {
                                                Surface(
                                                    color = MaterialTheme.colorScheme.errorContainer,
                                                    shape = RoundedCornerShape(4.dp),
                                                    modifier = Modifier.padding(end = 4.dp)
                                                ) {
                                                    Text(
                                                        text = "欠席",
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                                                shape = RoundedCornerShape(4.dp),
                                                modifier = Modifier.padding(end = 6.dp)
                                            ) {
                                                Text(
                                                    text = player.uniformNumberDisplay,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                )
                                            }
                                            Text(
                                                text = player.name,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.Black,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = "(タップして選手を配置)",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.Red
                                        )
                                    }
                                    if (isSelected && player != null) {
                                        Text(
                                            text = "◀ 選択中 / 交代相手をタップ",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFE65100)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (lineup != null) {
                        Surface(
                            onClick = { onPositionClick(order - 1) },
                            shape = RoundedCornerShape(6.dp),
                            color = if (lineup.position == "未設定") MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, if (lineup.position == "未設定") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary),
                            modifier = Modifier.padding(end = 4.dp)
                        ) {
                            Text(
                                text = lineup.position.toPositionShort(),
                                color = if (lineup.position == "未設定") MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    } else {
                        Text(
                            text = "—",
                            color = Color.Gray,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(end = 6.dp)
                        )
                    }
                }
            }
        }
    }

    if (useDH) {
        val lineup = lineups.find { it.isStarter && it.position == "ピッチャー" }
        val player = teamPlayers.find { it.id == lineup?.playerId }
        val isSelected = (selectedPlayerId != null && selectedPlayerId == player?.id) ||
            (player == null && selectedEmptyOrder == 0)
        val isCandidate = player != null && (selectedPlayerId != null || selectedEmptyOrder != null) && isSwapCandidate(player.id)
        val isAttendanceAbsent = player != null && player.id in absentPlayerIds

        val brush = player?.getMultiColorBrush()
            ?: if (lineup == null) {
                Brush.linearGradient(listOf(Color(0xFFFFEBEE), Color(0xFFFFEBEE)))
            } else {
                Brush.linearGradient(listOf(Color.LightGray.copy(alpha = 0.2f), Color.LightGray.copy(alpha = 0.2f)))
            }

        val borderColor = when {
            isSelected -> Color(0xFFFF9800)
            isCandidate -> Color(0xFF00E676).copy(alpha = pulseAlpha)
            lineup == null -> Color.Red.copy(alpha = 0.6f)
            else -> Color.LightGray.copy(alpha = 0.4f)
        }
        val borderWidth = when {
            isSelected || isCandidate || lineup == null -> 2.dp
            else -> 1.dp
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 2.dp)
                .border(width = borderWidth, color = borderColor, shape = RoundedCornerShape(8.dp))
                .clickable {
                    if (player != null) {
                        onPlayerTapped(player.id)
                    } else {
                        onEmptySlotTapped(0)
                    }
                },
            shape = RoundedCornerShape(8.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (reorderEnabled) {
                            Box(
                                modifier = Modifier
                                    .width(44.dp)
                                    .padding(end = 2.dp)
                            )
                        }

                        Text(
                            text = "投",
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            color = Color.Gray,
                            modifier = Modifier.width(22.dp)
                        )

                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isAttendanceAbsent) MaterialTheme.colorScheme.error else Color.LightGray.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 6.dp)
                                .alpha(if (isAttendanceAbsent) 0.55f else 1.0f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .background(brush = brush)
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            ) {
                                Column {
                                    if (player != null) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (isAttendanceAbsent) {
                                                Surface(
                                                    color = MaterialTheme.colorScheme.errorContainer,
                                                    shape = RoundedCornerShape(4.dp),
                                                    modifier = Modifier.padding(end = 4.dp)
                                                ) {
                                                    Text(
                                                        text = "欠席",
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                                                shape = RoundedCornerShape(4.dp),
                                                modifier = Modifier.padding(end = 6.dp)
                                            ) {
                                                Text(
                                                    text = player.uniformNumberDisplay,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                )
                                            }
                                            Text(
                                                text = player.name,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.Black,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = "(タップして投手を選択)",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.Red
                                        )
                                    }
                                    if (isSelected && player != null) {
                                        Text(
                                            text = "◀ 選択中 / 交代相手をタップ",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFE65100)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.padding(end = 4.dp)
                    ) {
                        Text(
                            text = "投",
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BenchPlayerList(
    benchPlayers: List<Player>,
    selectedPlayerId: Long?,
    pulseAlpha: Float,
    onPlayerTapped: (Long) -> Unit,
    isSwapCandidate: (Long) -> Boolean,
    onToggleRest: (Long) -> Unit,
    simulatorLineups: List<GameLineup>,
    absentPlayerIds: Set<Long> = emptySet(),
    hasExternalSelection: Boolean = false
) {
    if (benchPlayers.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("控え選手はいません", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
        }
    } else {
        ClampFontScale(maxFontScale = 1.1f) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val columns = ResponsiveGridPolicy.resolveBenchColumns(maxWidth.value.toInt())
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
            items(benchPlayers, key = { it.id }) { player ->
                val isSelected = selectedPlayerId != null && selectedPlayerId == player.id
                val isCandidate = (selectedPlayerId != null || hasExternalSelection) && isSwapCandidate(player.id)
                val brush = player.getMultiColorBrush()

                val lineup = simulatorLineups.find { it.playerId == player.id }
                val isResting = lineup?.position == "休み"
                val isAttendanceAbsent = player.id in absentPlayerIds
                val isDimmed = isResting || isAttendanceAbsent

                val borderColor = when {
                    isSelected -> Color(0xFFFF9800)
                    isCandidate -> Color(0xFF00E676).copy(alpha = pulseAlpha)
                    isResting -> Color.Gray.copy(alpha = 0.4f)
                    else -> Color.LightGray.copy(alpha = 0.5f)
                }
                val borderWidth = when {
                    isSelected -> 3.dp
                    isCandidate -> 2.dp
                    else -> 1.dp
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 42.dp)
                        .alpha(if (isDimmed) 0.45f else 1.0f)
                        .border(width = borderWidth, color = borderColor, shape = RoundedCornerShape(8.dp))
                        .clickable { onPlayerTapped(player.id) },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize().background(brush = brush),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isAttendanceAbsent) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(4.dp),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(2.dp)
                            ) {
                                Text(
                                    text = "欠席",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 3.dp, vertical = 0.5.dp)
                                )
                            }
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(start = 4.dp, end = 16.dp, top = 2.dp, bottom = 2.dp)
                        ) {
                            Text(
                                text = if (player.hasUniformNumber) "${player.name} ${player.uniformNumberTag}" else player.name,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = player.defaultPosition.toPositionShortMulti(),
                                fontSize = 8.sp,
                                color = Color.Black.copy(alpha = 0.75f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isSelected) {
                                Text(
                                    text = "◀ 選択中",
                                    fontSize = 7.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFE65100)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(2.dp)
                                .clickable { onToggleRest(player.id) }
                                .background(
                                    color = if (isResting) Color(0xFFD32F2F) else Color.Gray.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(4.dp)
                                )
                                .padding(horizontal = 3.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "休",
                                color = Color.White,
                                fontSize = 7.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
            }
            }
        }
    }
}

@Composable
fun PositionCard(
    positionName: String,
    player: Player?,
    isSelected: Boolean,
    isSwapCandidate: Boolean = false,
    pulseAlpha: Float = 1f,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    battingOrder: Int? = null,
    isChangedInInning: Boolean = false
) {
    val posColor = PositionUtils.getPositionColor(positionName)

    val borderColor = when {
        isSelected -> Color(0xFFFF9800)
        isSwapCandidate -> Color(0xFF00E676).copy(alpha = pulseAlpha)
        isChangedInInning -> Color(0xFF2563EB)
        else -> Color(0xFFCBD5E1)
    }
    val borderWidth = when {
        isSelected -> 2.5.dp
        isSwapCandidate -> 2.5.dp
        isChangedInInning -> 2.dp
        else -> 1.dp
    }
    val cardContainerColor = if (isSelected) Color(0xFFFFF7ED) else Color.White

    Surface(
        modifier = modifier
            .border(width = borderWidth, color = borderColor, shape = RoundedCornerShape(8.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(8.dp),
        color = cardContainerColor,
        contentColor = Color(0xFF0F172A),
        shadowElevation = 3.dp
    ) {
        CompositionLocalProvider(LocalContentColor provides Color(0xFF0F172A)) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // ポジションヘッダーバッジ（左に打順バッジ、右に変更ドット）
                Surface(
                    color = posColor,
                    shape = RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 3.dp, bottomEnd = 3.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 3.dp, vertical = 1.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (player != null && battingOrder != null && battingOrder > 0) {
                            val orderLabel = "$battingOrder"
                            Canvas(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .size(14.dp)
                            ) {
                                drawCircle(
                                    color = Color(0xFF0F172A).copy(alpha = 0.85f),
                                    radius = size.minDimension / 2f,
                                    center = center
                                )
                                drawIntoCanvas { canvas ->
                                    val paint = android.graphics.Paint().apply {
                                        isAntiAlias = true
                                        color = Color.White.toArgb()
                                        textSize = size.minDimension * 0.62f
                                        typeface = android.graphics.Typeface.DEFAULT_BOLD
                                        textAlign = android.graphics.Paint.Align.CENTER
                                    }
                                    val bounds = android.graphics.Rect()
                                    paint.getTextBounds(orderLabel, 0, orderLabel.length, bounds)
                                    val textY = center.y - bounds.exactCenterY()
                                    canvas.nativeCanvas.drawText(orderLabel, center.x, textY, paint)
                                }
                            }
                        }

                        Text(
                            text = positionName.toPositionShort(),
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.Black,
                            textAlign = TextAlign.Center,
                            style = TextStyle(
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                                lineHeightStyle = LineHeightStyle(
                                    alignment = LineHeightStyle.Alignment.Center,
                                    trim = LineHeightStyle.Trim.Both
                                )
                            )
                        )

                        if (isChangedInInning) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF2563EB))
                                    .border(1.dp, Color.White, CircleShape)
                            )
                        }
                    }
                }

                // 選手名エリア
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 3.dp, vertical = 0.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (player != null) {
                        Text(
                            text = player.name,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFF0F172A),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = "未設定",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFFDC2626)
                        )
                    }
                }
            }
        }
    }
}
