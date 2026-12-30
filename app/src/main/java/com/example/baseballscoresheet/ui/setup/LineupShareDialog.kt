package com.example.baseballscoresheet.ui.setup

import android.graphics.Bitmap
import com.example.baseballscoresheet.ui.components.AppToast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import com.example.baseballscoresheet.ui.icons.outlined.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.ui.PositionUtils
import com.example.baseballscoresheet.ui.getMultiColorBrush
import com.example.baseballscoresheet.ui.share.ShareFileHelper
import com.example.baseballscoresheet.ui.share.ShareFormatUtils
import com.example.baseballscoresheet.ui.share.ShareFullScreenDialogScaffold
import com.example.baseballscoresheet.ui.toPositionJapanese
import com.example.baseballscoresheet.ui.toPositionShort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LineupShareDialog(
    teamName: String,
    planTitle: String,
    planDate: String,
    inningLabel: String,
    lineups: List<GameLineup>,
    teamPlayers: List<Player>,
    subSteps: List<SubStep> = emptyList(),
    useDH: Boolean = false,
    isTeeBall: Boolean = false,
    isTossBall: Boolean = false,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val graphicsLayer = rememberGraphicsLayer()
    var isSharing by remember { mutableStateOf(false) }

    ShareFullScreenDialogScaffold(
        title = "スタメン画像共有",
        subtitle = "守備配置図と打順表の画像",
        onDismiss = onDismiss,
        bottomBar = {
            com.example.baseballscoresheet.ui.share.ShareBottomActionBar(
                secondaryLabel = "PNG保存",
                secondaryIcon = Icons.Outlined.Download,
                secondaryEnabled = !isSharing,
                onSecondaryClick = {
                    if (isSharing) return@ShareBottomActionBar
                    isSharing = true
                    coroutineScope.launch {
                        try {
                            delay(100)
                            val bitmap = graphicsLayer.toImageBitmap().asAndroidBitmap()
                            val outcome = com.example.baseballscoresheet.ui.share.ShareFileHelper
                                .saveBitmapToGalleryOrShareFallback(
                                    context = context,
                                    bitmap = bitmap,
                                    fileName = "${teamName}_${inningLabel}_lineup.png"
                                )
                            when (outcome) {
                                com.example.baseballscoresheet.ui.share.ShareFileHelper.GallerySaveOutcome.SavedToGallery ->
                                    AppToast.show("ギャラリーにPNG画像を保存しました")
                                com.example.baseballscoresheet.ui.share.ShareFileHelper.GallerySaveOutcome.SharedFallback -> Unit
                                com.example.baseballscoresheet.ui.share.ShareFileHelper.GallerySaveOutcome.Failed ->
                                    AppToast.show("画像の保存に失敗しました")
                            }
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            AppToast.show("画像の保存に失敗しました: ${e.message}")
                        } finally {
                            isSharing = false
                        }
                    }
                },
                primaryLabel = if (isSharing) "生成中..." else "画像を共有",
                primaryIcon = Icons.Outlined.Share,
                primaryEnabled = !isSharing,
                onPrimaryClick = {
                    if (isSharing) return@ShareBottomActionBar
                    isSharing = true
                    coroutineScope.launch {
                        try {
                            delay(100)
                            val imageBitmap = graphicsLayer.toImageBitmap()
                            val bitmap = imageBitmap.asAndroidBitmap()
                            val title = "${teamName}_${inningLabel}_スタメン"
                            val ok = withContext(Dispatchers.IO) {
                                shareBitmap(context, bitmap, title)
                            }
                            if (!ok) {
                                AppToast.show("画像の共有に失敗しました")
                            }
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            AppToast.show("画像の生成に失敗しました: ${e.message}")
                        } finally {
                            isSharing = false
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
                contentAlignment = Alignment.TopCenter
            ) {
                // スクロール可能なプレビューエリア
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "下記の内容が1枚の画像として保存・共有されます",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    // キャプチャ対象のカードコンテナ
                    Card(
                        modifier = Modifier
                            .widthIn(max = 440.dp)
                            .fillMaxWidth()
                            .drawWithContent {
                                graphicsLayer.record {
                                    this@drawWithContent.drawContent()
                                }
                                drawLayer(graphicsLayer)
                            },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
                    ) {
                        LineupShareCardContent(
                            teamName = teamName,
                            planTitle = planTitle,
                            planDate = planDate,
                            inningLabel = inningLabel,
                            lineups = lineups,
                            teamPlayers = teamPlayers,
                            subSteps = subSteps,
                            useDH = useDH,
                            isTeeBall = isTeeBall,
                            isTossBall = isTossBall
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

/**
 * 共有用のスタメンカードコンテンツ
 */
@Composable
fun LineupShareCardContent(
    teamName: String,
    planTitle: String,
    planDate: String,
    inningLabel: String,
    lineups: List<GameLineup>,
    teamPlayers: List<Player>,
    subSteps: List<SubStep> = emptyList(),
    useDH: Boolean,
    isTeeBall: Boolean,
    isTossBall: Boolean
) {
    val maxBattingOrder = if (isTeeBall || isTossBall) 10 else 9

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White)
            .padding(14.dp)
    ) {
        // --- 1. ヘッダー ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = teamName.ifBlank { "チーム名未設定" },
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF0F172A),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (planTitle.isNotBlank() || planDate.isNotBlank()) {
                    val subtitle = listOf(planDate, planTitle).filter { it.isNotBlank() }.joinToString(" ")
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // イニング＆ルールバッジ
            Column(horizontalAlignment = Alignment.End) {
                Surface(
                    color = Color(0xFF1E40AF),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "⚾ $inningLabel",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                val ruleLabel = when {
                    isTeeBall -> "Tボール (10人制)"
                    isTossBall -> "トスボール (10人制)"
                    useDH -> "通常 (DH制)"
                    else -> "通常野球 (9人制)"
                }
                Text(
                    text = ruleLabel,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF64748B)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // --- 2. 守備配置図（グラウンド表示） ---
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Color(0xFFCBD5E1))
        ) {
            ShareGroundFieldView(
                lineups = lineups,
                teamPlayers = teamPlayers,
                useDH = useDH,
                isTeeBall = isTeeBall,
                isTossBall = isTossBall
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // --- 3. 打順表（打順のところ） ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = Color(0xFF0F172A),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.size(width = 4.dp, height = 16.dp)
                ) {}
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "打順表",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A)
                )
            }
            Text(
                text = "1〜${maxBattingOrder}番",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF64748B)
            )
        }

        // 打順行一覧
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(8.dp))
        ) {
            for (order in 1..maxBattingOrder) {
                val lineup = lineups.find { it.isStarter && it.battingOrder == order }
                val player = teamPlayers.find { it.id == lineup?.playerId }
                ShareBattingOrderRow(
                    order = order,
                    lineup = lineup,
                    player = player,
                    isEven = order % 2 == 0
                )
                if (order < maxBattingOrder) {
                    HorizontalDivider(color = Color(0xFFF1F5F9), thickness = 1.dp)
                }
            }
        }

        // --- 4. 途中交代予定（登録がある場合のみ表示） ---
        if (subSteps.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFFF0FDF4),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, Color(0xFFBBF7D0))
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "🔄 途中交代予定",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF166534)
                        )
                        Text(
                            text = "${subSteps.size}件の交代プラン",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF15803D)
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    val grouped = subSteps.groupBy { it.inning }.toList().sortedBy {
                        it.first.filter { c -> c.isDigit() }.toDoubleOrNull() ?: 0.0
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        grouped.forEach { (inning, steps) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top
                            ) {
                                Surface(
                                    color = Color(0xFF16A34A),
                                    shape = RoundedCornerShape(4.dp),
                                    modifier = Modifier.padding(top = 1.dp)
                                ) {
                                    Text(
                                        text = inning,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    steps.forEach { step ->
                                        Text(
                                            text = step.description,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = Color(0xFF1E293B),
                                            lineHeight = 15.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- 5. 控え選手（ベンチメンバー） ---
        val benchLineups = lineups.filter { !it.isStarter && it.position != "休み" }
        if (benchLineups.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFFF8FAFC),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0))
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "ベンチ控え選手 (${benchLineups.size}名)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF334155)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // 複数行にラップまたはカンマ区切りで表示
                        val benchText = benchLineups.mapNotNull { b ->
                            val p = teamPlayers.find { it.id == b.playerId }
                            if (p != null) {
                                val num = if (p.hasUniformNumber) "${p.uniformNumberTag} " else ""
                                val grade = if (p.grade.isNotBlank()) "(${p.grade})" else ""
                                "$num${p.name}$grade"
                            } else null
                        }.joinToString("  /  ")

                        Text(
                            text = benchText.ifBlank { "なし" },
                            fontSize = 11.sp,
                            color = Color(0xFF475569),
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // --- 5. フッター ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Baseball Score Sheet",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF94A3B8)
            )
            val currentDate = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.JAPAN).format(Date())
            Text(
                text = "出力: $currentDate",
                fontSize = 9.sp,
                color = Color(0xFF94A3B8)
            )
        }
    }
}

/**
 * 共有用の打順1行
 */
@Composable
fun ShareBattingOrderRow(
    order: Int,
    lineup: GameLineup?,
    player: Player?,
    isEven: Boolean
) {
    val bgColor = if (isEven) Color(0xFFF8FAFC) else Color.White
    val brush = player?.getMultiColorBrush()
        ?: Brush.horizontalGradient(listOf(Color(0xFFE2E8F0), Color(0xFFE2E8F0)))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor)
            .height(38.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 左端アクセントカラーバー
        Box(
            modifier = Modifier
                .width(5.dp)
                .fillMaxHeight()
                .background(brush)
        )

        Spacer(modifier = Modifier.width(8.dp))

        // 打順番号
        Surface(
            color = Color(0xFF1E293B),
            shape = CircleShape,
            modifier = Modifier.size(24.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = order.toString(),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        // 守備位置バッジ
        val posName = lineup?.position ?: "未設定"
        val posColor = PositionUtils.getPositionColor(posName)
        Surface(
            color = posColor,
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier
                .width(42.dp)
                .height(24.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = posName.toPositionShort(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.Black
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        // 背番号
        if (player != null && player.hasUniformNumber) {
            Surface(
                color = Color(0xFFF1F5F9),
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                modifier = Modifier
                    .width(36.dp)
                    .height(24.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = player.uniformNumberTag,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF334155)
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
        }

        // 選手名
        Text(
            text = player?.name ?: if (lineup == null) "（空き）" else "未設定",
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = if (player != null) Color(0xFF0F172A) else Color(0xFFDC2626),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        // 投打・学年
        if (player != null) {
            val details = mutableListOf<String>()
            if (player.throwBat.isNotBlank()) details.add(player.throwBat)
            if (player.grade.isNotBlank()) details.add(player.grade)
            if (details.isNotEmpty()) {
                Text(
                    text = details.joinToString(" / "),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF64748B),
                    modifier = Modifier.padding(end = 12.dp)
                )
            }
        }
    }
}

/**
 * 共有用のグラウンド表示（守備配置図）
 */
@Composable
fun ShareGroundFieldView(
    lineups: List<GameLineup>,
    teamPlayers: List<Player>,
    useDH: Boolean = false,
    isTeeBall: Boolean = false,
    isTossBall: Boolean = false
) {
    val positionsWithCoords = remember(useDH, isTeeBall, isTossBall) {
        if (isTeeBall) {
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
            .height(350.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF143D1A))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // 1. 天然芝ストライプ模様
            val stripeCount = 10
            val stripeWidth = w / stripeCount
            for (i in 0 until stripeCount) {
                val stripeColor = if (i % 2 == 0) Color(0xFF1E5B26) else Color(0xFF174A1E)
                drawRect(
                    color = stripeColor,
                    topLeft = Offset(i * stripeWidth, 0f),
                    size = androidx.compose.ui.geometry.Size(stripeWidth, h)
                )
            }

            // 外野アーク
            drawArc(
                color = Color(0xFF133917),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(-w * 0.2f, -h * 0.1f),
                size = androidx.compose.ui.geometry.Size(w * 1.4f, h * 1.5f)
            )

            // 座標計算
            val home = Offset(w * 0.5f, h * 0.86f)
            val first = Offset(w * 0.77f, h * 0.58f)
            val second = Offset(w * 0.5f, h * 0.30f)
            val third = Offset(w * 0.23f, h * 0.58f)
            val mound = Offset(w * 0.5f, h * 0.58f)

            // 2. 内野土エリア
            val dirtColor = Color(0xFFB57A4B)
            val dirtArcColor = Color(0xFF9E6538)

            val dirtPath = Path().apply {
                moveTo(home.x, home.y)
                lineTo(first.x + 30f, first.y + 10f)
                cubicTo(first.x + 50f, second.y - 20f, third.x - 50f, second.y - 20f, third.x - 30f, third.y + 10f)
                close()
            }
            drawPath(path = dirtPath, color = dirtArcColor)

            drawCircle(color = dirtColor, radius = w * 0.13f, center = mound)
            drawCircle(color = dirtColor, radius = w * 0.09f, center = home)
            drawCircle(color = dirtColor, radius = w * 0.05f, center = first)
            drawCircle(color = dirtColor, radius = w * 0.05f, center = second)
            drawCircle(color = dirtColor, radius = w * 0.05f, center = third)

            // 3. ファウルライン
            val foulLength = 2.5f
            val rightFoulEnd = Offset(home.x + (first.x - home.x) * foulLength, home.y + (first.y - home.y) * foulLength)
            val leftFoulEnd = Offset(home.x + (third.x - home.x) * foulLength, home.y + (third.y - home.y) * foulLength)

            drawLine(color = Color.White.copy(alpha = 0.85f), start = home, end = rightFoulEnd, strokeWidth = 3f)
            drawLine(color = Color.White.copy(alpha = 0.85f), start = home, end = leftFoulEnd, strokeWidth = 3f)

            // 4. ダイヤモンドライン
            val diamondPath = Path().apply {
                moveTo(home.x, home.y)
                lineTo(first.x, first.y)
                lineTo(second.x, second.y)
                lineTo(third.x, third.y)
                close()
            }
            drawPath(path = diamondPath, color = Color.White.copy(alpha = 0.7f), style = Stroke(width = 2f))

            // 5. ベース
            val baseSize = 8f
            listOf(first, second, third).forEach { pos ->
                val baseSquare = Path().apply {
                    moveTo(pos.x, pos.y - baseSize)
                    lineTo(pos.x + baseSize, pos.y)
                    lineTo(pos.x, pos.y + baseSize)
                    lineTo(pos.x - baseSize, pos.y)
                    close()
                }
                drawPath(path = baseSquare, color = Color.White)
            }

            // ホームベース
            val homePlate = Path().apply {
                moveTo(home.x, home.y - 6f)
                lineTo(home.x + 6f, home.y)
                lineTo(home.x + 6f, home.y + 6f)
                lineTo(home.x - 6f, home.y + 6f)
                lineTo(home.x - 6f, home.y)
                close()
            }
            drawPath(path = homePlate, color = Color.White)

            if (isTeeBall) {
                drawCircle(color = Color.White.copy(alpha = 0.7f), radius = w * 0.12f, center = home, style = Stroke(width = 2f))
                val teeCenter = Offset(home.x, home.y + 12f)
                drawCircle(color = Color(0xFFFFD54F), radius = 5f, center = teeCenter)
            } else {
                drawRect(color = Color.White.copy(alpha = 0.6f), topLeft = Offset(home.x - 16f, home.y - 5f), size = androidx.compose.ui.geometry.Size(6f, 12f), style = Stroke(width = 1f))
                drawRect(color = Color.White.copy(alpha = 0.6f), topLeft = Offset(home.x + 10f, home.y - 5f), size = androidx.compose.ui.geometry.Size(6f, 12f), style = Stroke(width = 1f))
                drawRect(color = Color.White, topLeft = Offset(mound.x - 6f, mound.y - 2f), size = androidx.compose.ui.geometry.Size(12f, 4f))
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val w = maxWidth
            val h = maxHeight

            positionsWithCoords.forEach { (posName, pctX, pctY) ->
                val lineupItem = lineups.find { it.position == posName && it.isStarter }
                val player = teamPlayers.find { it.id == lineupItem?.playerId }

                val cardWidth = 84.dp
                val cardHeight = 48.dp
                val offsetX = (w * pctX) - (cardWidth / 2)
                val offsetY = (h * pctY) - (cardHeight / 2)

                SharePositionCard(
                    positionName = posName,
                    lineup = lineupItem,
                    player = player,
                    modifier = Modifier
                        .absoluteOffset(x = offsetX, y = offsetY)
                        .size(width = cardWidth, height = cardHeight)
                )
            }
        }
    }
}

/**
 * 共有用の各守備位置カード（打順・背番号・選手名）
 */
@Composable
fun SharePositionCard(
    positionName: String,
    lineup: GameLineup?,
    player: Player?,
    modifier: Modifier = Modifier
) {
    val posColor = PositionUtils.getPositionColor(positionName)

    Surface(
        modifier = modifier
            .border(width = 1.dp, color = Color(0xFFCBD5E1), shape = RoundedCornerShape(8.dp)),
        shape = RoundedCornerShape(8.dp),
        color = Color.White,
        shadowElevation = 3.dp
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // ヘッダー: ポジション名
            Surface(
                color = posColor,
                shape = RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = positionName.toPositionShort(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.Black
                    )
                    if (positionName == "ピッチャー" && lineup?.battingOrder == 0) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "DH制",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF475569)
                        )
                    }
                }
            }

            // 選手名 & 背番号エリア
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (player != null) {
                    if (player.hasUniformNumber) {
                        Text(
                            text = player.uniformNumberTag,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF64748B),
                            modifier = Modifier.padding(end = 2.dp)
                        )
                    }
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
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFDC2626)
                    )
                }
            }
        }
    }
}

/**
 * Bitmapをキャッシュファイルに書き出してIntent.ACTION_SENDで共有
 */
private fun shareBitmap(context: android.content.Context, bitmap: Bitmap, title: String): Boolean {
    val fileName = ShareFormatUtils.buildExportFileName(
        prefix = "lineup",
        timestamp = System.currentTimeMillis().toString(),
        extension = "png"
    )
    return ShareFileHelper.shareBitmap(
        context = context,
        bitmap = bitmap,
        fileName = fileName,
        chooserTitle = "スタメン画像を共有",
        subject = title,
        text = ShareFormatUtils.buildShareTextWithTag(title = title, hashtag = "BaseballScoreSheet"),
        cacheSubDir = "shared_images"
    )
}
