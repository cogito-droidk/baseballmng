package com.example.baseballscoresheet.ui.practice

import android.content.Context
import android.graphics.Bitmap
import com.example.baseballscoresheet.ui.components.AppToast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticeItem
import com.example.baseballscoresheet.data.PracticeItemType
import com.example.baseballscoresheet.data.PracticePlan
import com.example.baseballscoresheet.ui.share.ShareFileHelper
import com.example.baseballscoresheet.ui.share.ShareFormatUtils
import com.example.baseballscoresheet.ui.share.ShareFullScreenDialogScaffold
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PracticeShareDialog(
    plan: PracticePlan,
    teamName: String,
    allPlayers: List<Player>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val graphicsLayer = rememberGraphicsLayer()
    var isSharing by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var includeBreaks by remember { mutableStateOf(false) }
    var qualityScale by remember { mutableFloatStateOf(PracticePreferences.getShareQualityScale(context)) }
    var shareFontScale by remember { mutableFloatStateOf(PracticePreferences.getShareFontScale(context)) }
    var isWideLayout by remember(plan) { mutableStateOf(shouldDefaultToWideShareLayout(plan)) }

    ShareFullScreenDialogScaffold(
        title = "練習メニュー画像共有",
        subtitle = "タイムテーブルとグループ練習表の画像",
        onDismiss = onDismiss,
        actions = {
            Box {
                IconButton(onClick = { showMoreMenu = true }) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "その他の共有方法")
                }
                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("テキストで共有") },
                        onClick = {
                            showMoreMenu = false
                            PracticePdfExporter.sharePlainText(context, plan, teamName, allPlayers, includeBreaks)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("テキストをコピー") },
                        onClick = {
                            showMoreMenu = false
                            PracticePdfExporter.copyTextToClipboard(context, plan, teamName, allPlayers, includeBreaks)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("PDFで共有") },
                        onClick = {
                            showMoreMenu = false
                            if (!isSharing) {
                                isSharing = true
                                coroutineScope.launch {
                                    try {
                                        PracticePdfExporter.sharePdfFile(context, plan, teamName, allPlayers, includeBreaks)
                                    } finally {
                                        isSharing = false
                                    }
                                }
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("A4 PDF印刷 / 保存") },
                        onClick = {
                            showMoreMenu = false
                            PracticePdfExporter.printOrSavePdf(context, plan, teamName, allPlayers, includeBreaks)
                        }
                    )
                }
            }
        },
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
                                    fileName = "${teamName}_${plan.date}_practice.png"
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
                            val title = "${teamName}_${plan.date}_練習メニュー"
                            sharePracticeBitmap(context, bitmap, title)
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
                        modifier = Modifier.padding(bottom = 6.dp)
                    )

                    Surface(
                        modifier = Modifier
                            .widthIn(max = 440.dp)
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "連携・共有時に休憩を表示",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Switch(
                                    checked = includeBreaks,
                                    onCheckedChange = { includeBreaks = it }
                                )
                            }

                            // 画質（解像度倍率）選択
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "画像の画質",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf(
                                        1.0f to "標準",
                                        2.0f to "高画質(推奨)",
                                        3.0f to "超高画質"
                                    ).forEach { (scaleVal, lbl) ->
                                        val isSelected = kotlin.math.abs(qualityScale - scaleVal) < 0.1f
                                        CompactSelectChip(
                                            selected = isSelected,
                                            onClick = {
                                                qualityScale = scaleVal
                                                PracticePreferences.setShareQualityScale(context, scaleVal)
                                            }
                                        ) {
                                            Text(lbl, fontSize = 10.5.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                                        }
                                    }
                                }
                            }

                            // 共有カードの文字サイズ選択
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "文字サイズ",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf(
                                        1.0f to "標準",
                                        1.18f to "大きめ",
                                        1.35f to "特大"
                                    ).forEach { (fScale, lbl) ->
                                        val isSelected = kotlin.math.abs(shareFontScale - fScale) < 0.05f
                                        CompactSelectChip(
                                            selected = isSelected,
                                            onClick = {
                                                shareFontScale = fScale
                                                PracticePreferences.setShareFontScale(context, fScale)
                                            }
                                        ) {
                                            Text(lbl, fontSize = 10.5.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                                        }
                                    }
                                }
                            }

                            // 1枚画像のレイアウト選択（縦1枚 / ワイド2列1枚）
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "1枚レイアウト",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf(
                                        false to "縦1枚",
                                        true to "ワイド2列(縦短縮)"
                                    ).forEach { (wideVal, lbl) ->
                                        val isSelected = isWideLayout == wideVal
                                        CompactSelectChip(
                                            selected = isSelected,
                                            onClick = {
                                                isWideLayout = wideVal
                                                PracticePreferences.setShareWideLayout(context, wideVal)
                                            }
                                        ) {
                                            Text(lbl, fontSize = 10.5.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val baseDensity = LocalDensity.current
                    val previewWrapperModifier = if (isWideLayout) {
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    } else {
                        Modifier.fillMaxWidth()
                    }
                    Box(
                        modifier = previewWrapperModifier,
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Card(
                            modifier = Modifier
                                .then(
                                    if (isWideLayout) {
                                        Modifier.width(920.dp)
                                    } else {
                                        Modifier
                                            .widthIn(max = 440.dp)
                                            .fillMaxWidth()
                                    }
                                )
                                .drawWithContent {
                                    // 共有用レイヤーへ指定倍率（最大6144px・総ピクセル上限1600万px）で高解像度ベクター描画
                                    val effectiveScale = computeShareBitmapScale(
                                        widthPx = size.width,
                                        heightPx = size.height,
                                        qualityScale = qualityScale
                                    )
                                    val targetSize = IntSize(
                                        (size.width * effectiveScale).roundToInt().coerceAtLeast(1),
                                        (size.height * effectiveScale).roundToInt().coerceAtLeast(1)
                                    )
                                    graphicsLayer.record(size = targetSize) {
                                        scale(scaleX = effectiveScale, scaleY = effectiveScale, pivot = Offset.Zero) {
                                            this@drawWithContent.drawContent()
                                        }
                                    }
                                    drawContent()
                                },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
                        ) {
                            CompositionLocalProvider(
                                LocalDensity provides Density(
                                    density = baseDensity.density,
                                    fontScale = baseDensity.fontScale * shareFontScale
                                )
                            ) {
                                PracticeShareCardContent(
                                    plan = plan,
                                    teamName = teamName,
                                    allPlayers = allPlayers,
                                    includeBreaks = includeBreaks,
                                    isWideLayout = isWideLayout
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Button(
                        onClick = {
                            if (isSharing) return@Button
                            isSharing = true
                            coroutineScope.launch {
                                try {
                                    delay(100)
                                    val imageBitmap = graphicsLayer.toImageBitmap()
                                    val bitmap = imageBitmap.asAndroidBitmap()
                                    val title = "${teamName}_${plan.date}_練習メニュー"
                                    sharePracticeBitmap(context, bitmap, title)
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    AppToast.show("画像の生成に失敗しました: ${e.message}")
                                } finally {
                                    isSharing = false
                                }
                            }
                        },
                        enabled = !isSharing,
                        modifier = Modifier
                            .widthIn(max = 440.dp)
                            .fillMaxWidth()
                            .heightIn(min = 50.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isSharing) "画像を生成しています..." else "この練習メニュー画像を共有する",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

/**
 * 共有用の練習メニューカードコンテンツ
 */
@Composable
fun PracticeShareCardContent(
    plan: PracticePlan,
    teamName: String,
    allPlayers: List<Player>,
    includeBreaks: Boolean = true,
    isWideLayout: Boolean = false
) {
    // タイムテーブル計算
    val calculatedItems = remember(plan.startTime, plan.items) {
        calculatePracticeItemSchedule(plan.startTime, plan.items)
    }

    val totalMinutes = calculatedItems.sumOf { it.third }
    val endTimeStr = remember(plan.startTime, totalMinutes) {
        val cal = parsePracticeTime(plan.startTime)
        cal.add(Calendar.MINUTE, totalMinutes)
        formatPracticeCalTime(cal)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White)
            .padding(10.dp)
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
                    fontSize = 18.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF0F172A)
                )
                val metaParts = listOfNotNull(
                    listOf(plan.date, plan.title).filter { it.isNotBlank() }.joinToString(" ").takeIf { it.isNotBlank() },
                    plan.location.takeIf { it.isNotBlank() }?.let { "📍$it" }
                )
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString("  "),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF475569)
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            Surface(
                color = Color(0xFF1E40AF),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = "⏰ ${plan.startTime}〜$endTimeStr",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }

        // --- 2. 参加コーチ・選手・メモサマリー ---
        if (plan.participatingCoachNames.isNotEmpty() || plan.participatingPlayerIds.isNotEmpty() || plan.guestPlayerNames.isNotEmpty() || plan.notes.isNotBlank()) {
            Spacer(modifier = Modifier.height(5.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFFF8FAFC),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (plan.participatingCoachNames.isNotEmpty()) {
                        val coachText = plan.participatingCoachNames.joinToString("・") { name ->
                            val att = plan.coachAttendances[name]
                            if (!att.isNullOrBlank()) "$name($att)" else name
                        }
                        Text(
                            text = "🧢 コーチ (${plan.participatingCoachNames.size}名): $coachText",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF1E293B),
                            lineHeight = 15.sp
                        )
                    }

                    val regularPlayerIds = filterRegularParticipatingPlayerIds(plan.participatingPlayerIds, allPlayers)
                    if (regularPlayerIds.isNotEmpty()) {
                        val regularIdSet = regularPlayerIds.toSet()
                        val attNotes = plan.playerAttendances.entries.mapNotNull { (pid, note) ->
                            if (note.isBlank() || pid !in regularIdSet) return@mapNotNull null
                            val pName = allPlayers.find { it.id == pid }?.name ?: return@mapNotNull null
                            "$pName($note)"
                        }
                        val attSuffix = if (attNotes.isNotEmpty()) ": ${attNotes.joinToString("・")}" else ""
                        Text(
                            text = "⚾ 選手 (${regularPlayerIds.size}名)$attSuffix",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF1E293B),
                            lineHeight = 15.sp
                        )
                    }

                    val trialSummary = buildTrialAndPreEnrolledSummary(
                        participatingPlayerIds = plan.participatingPlayerIds,
                        allPlayers = allPlayers,
                        guestPlayerNames = plan.guestPlayerNames,
                        playerAttendances = plan.playerAttendances
                    )
                    if (trialSummary != null) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            color = Color(0xFFFEF3C7),
                            shape = RoundedCornerShape(4.dp),
                            border = BorderStroke(1.dp, Color(0xFFF59E0B))
                        ) {
                            Text(
                                text = trialSummary.toBannerText(includeEmoji = true),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF92400E),
                                lineHeight = 15.sp,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    if (plan.notes.isNotBlank()) {
                        Text(
                            text = "📝 ${plan.notes}",
                            fontSize = 11.sp,
                            color = Color(0xFF475569),
                            lineHeight = 14.5.sp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(5.dp))

        val periods = classifyPracticePeriods(
            items = plan.items,
            startTimes = calculatedItems.map { it.second.substringBefore("〜").trim() }
        )
        val pairedItems = calculatedItems.mapIndexed { idx, triple ->
            triple to periods.getOrElse(idx) { PracticeSessionPeriod.MORNING }
        }
        val displayItems = if (includeBreaks) pairedItems else pairedItems.filter { it.first.first.category != "休憩" }

        // --- 3. タイムテーブル見出し ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = Color(0xFF0F172A),
                shape = RoundedCornerShape(3.dp),
                modifier = Modifier.size(width = 3.dp, height = 13.dp)
            ) {}
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = "タイムテーブル",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A)
            )
        }

        // --- 4. タイムテーブル本体 ---
        if (displayItems.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFFF8FAFC),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0))
            ) {
                Text(
                    text = "練習メニューが登録されていません",
                    fontSize = 12.5.sp,
                    color = Color(0xFF64748B),
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else if (isWideLayout && displayItems.size >= 2) {
            // ワイド2列（1枚画像で縦の長さを約半分に抑える）
            val hasBothPeriods = displayItems.any { it.second == PracticeSessionPeriod.MORNING } &&
                displayItems.any { it.second == PracticeSessionPeriod.AFTERNOON }
            val (leftItems, rightItems) = if (hasBothPeriods) {
                displayItems.filter { it.second != PracticeSessionPeriod.AFTERNOON } to
                    displayItems.filter { it.second == PracticeSessionPeriod.AFTERNOON }
            } else {
                val mid = (displayItems.size + 1) / 2
                displayItems.take(mid) to displayItems.drop(mid)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                ShareScheduleColumn(
                    items = leftItems,
                    allPlayers = allPlayers,
                    coachAttendances = plan.coachAttendances,
                    modifier = Modifier.weight(1f)
                )
                ShareScheduleColumn(
                    items = rightItems,
                    allPlayers = allPlayers,
                    coachAttendances = plan.coachAttendances,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            ShareScheduleColumn(
                items = displayItems,
                allPlayers = allPlayers,
                coachAttendances = plan.coachAttendances,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // --- 5. フッター ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ベボマネ",
                fontSize = 8.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF94A3B8)
            )
            val currentDate = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.JAPAN).format(Date())
            Text(
                text = "出力: $currentDate",
                fontSize = 8.5.sp,
                color = Color(0xFF94A3B8)
            )
        }
    }
}

@Composable
private fun ShareScheduleColumn(
    items: List<Pair<Triple<PracticeItem, String, Int>, PracticeSessionPeriod>>,
    allPlayers: List<Player>,
    coachAttendances: Map<String, String>,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(8.dp))
    ) {
        var lastPeriod: PracticeSessionPeriod? = null
        items.forEachIndexed { index, (triple, period) ->
            val (item, timeRange, duration) = triple
            if (period != PracticeSessionPeriod.LUNCH && period != lastPeriod) {
                if (index > 0) {
                    HorizontalDivider(color = Color(0xFFE2E8F0), thickness = 1.dp)
                }
                SharePeriodBanner(period = period)
                HorizontalDivider(color = Color(0xFFE2E8F0), thickness = 1.dp)
            }
            lastPeriod = period
            SharePracticeItemRow(
                item = item,
                timeRange = timeRange,
                totalDuration = duration,
                isEven = index % 2 == 1,
                allPlayers = allPlayers,
                coachAttendances = coachAttendances
            )
            if (index < items.lastIndex) {
                HorizontalDivider(color = Color(0xFFE2E8F0), thickness = 1.dp)
            }
        }
    }
}

@Composable
private fun SharePracticeItemRow(
    item: PracticeItem,
    timeRange: String,
    totalDuration: Int,
    isEven: Boolean,
    allPlayers: List<Player>,
    coachAttendances: Map<String, String>
) {
    val isRotation = item.type == PracticeItemType.ROTATION
    val bgColor = if (isRotation) Color(0xFFF5F3FF) else if (isEven) Color(0xFFF8FAFC) else Color.White

    val (catBg, catFg, accentColor) = when (item.category) {
        "守備" -> Triple(Color(0xFFE0F2FE), Color(0xFF0369A1), Color(0xFF0284C7))
        "攻撃" -> Triple(Color(0xFFFFE4E6), Color(0xFFBE123C), Color(0xFFE11D48))
        "走塁" -> Triple(Color(0xFFDCFCE7), Color(0xFF15803D), Color(0xFF16A34A))
        "守備走塁" -> Triple(Color(0xFFEDE9FE), Color(0xFF6D28D9), Color(0xFF7C3AED))
        "試合" -> Triple(Color(0xFFFEF3C7), Color(0xFFB45309), Color(0xFFD97706))
        "休憩" -> Triple(Color(0xFFF3F4F6), Color(0xFF4B5563), Color(0xFF94A3B8))
        else -> Triple(Color(0xFFE2E8F0), Color(0xFF334155), Color(0xFF475569))
    }

    val barColor = if (isRotation) Color(0xFF7C3AED) else accentColor
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor)
            .drawBehind {
                drawRect(
                    color = barColor,
                    topLeft = Offset.Zero,
                    size = Size(4.dp.toPx(), size.height)
                )
            }
            .padding(start = 12.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
            // 1行目: 時間・カテゴリ・所要時間
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = timeRange,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFF1E40AF)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Surface(
                        color = catBg,
                        shape = RoundedCornerShape(3.dp)
                    ) {
                        Text(
                            text = item.category.ifBlank { if (isRotation) "ローテ" else "全体" },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = catFg,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))
                val durationLabel = if (isRotation) {
                    val restStr = if (item.restBetweenRoundsMinutes > 0) "+${item.restBetweenRoundsMinutes}" else ""
                    "${item.durationMinutes}分$restStr×${item.rounds}"
                } else {
                    "${totalDuration}分"
                }
                Text(
                    text = durationLabel,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF64748B)
                )
            }

            // メニュータイトル（文字拡大時も見切れず全幅で自然折り返し）
            val isTwoTeam = item.type == PracticeItemType.TWO_TEAM
            Text(
                text = when {
                    isRotation -> "🔄${item.title}"
                    isTwoTeam -> "👥${item.title}"
                    else -> item.title
                },
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A),
                modifier = Modifier.fillMaxWidth()
            )

            // 2行目: 通常メニューのコーチ・場所・メモ / グループ練習の選手とコーチ表
            if (isRotation) {
                if (item.notes.isNotBlank()) {
                    Text(
                        text = item.notes,
                        fontSize = 11.sp,
                        color = Color(0xFF475569),
                        lineHeight = 14.sp
                    )
                }
                RotationGroupTable(
                    item = item,
                    allPlayers = allPlayers,
                    coachAttendances = coachAttendances,
                    playerAttendances = emptyMap()
                )
            } else if (item.type == PracticeItemType.TWO_TEAM) {
                val details = listOfNotNull(
                    if (item.location.isNotBlank()) "📍${item.location}" else null,
                    if (item.notes.isNotBlank()) item.notes else null
                )
                if (details.isNotEmpty()) {
                    Text(
                        text = details.joinToString(" | "),
                        fontSize = 11.sp,
                        color = Color(0xFF475569),
                        lineHeight = 14.sp
                    )
                }
                TwoTeamGroupSummary(
                    item = item,
                    allPlayers = allPlayers,
                    coachAttendances = coachAttendances,
                    playerAttendances = emptyMap()
                )
            } else {
                val details = listOfNotNull(
                    if (item.coachName.isNotBlank()) "🧢${item.coachName}" else null,
                    if (item.location.isNotBlank()) "📍${item.location}" else null,
                    if (item.notes.isNotBlank()) item.notes else null
                )
                if (details.isNotEmpty()) {
                    Text(
                        text = details.joinToString(" | "),
                        fontSize = 11.sp,
                        color = Color(0xFF475569),
                        lineHeight = 14.sp
                    )
                }
            }
        }
}

/**
 * グループ練習（ローテーション）用の「選手とコーチの表」
 * 画像共有カードと編集画面の両方で利用可能
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RotationGroupTable(
    item: PracticeItem,
    allPlayers: List<Player>,
    coachAttendances: Map<String, String> = emptyMap(),
    playerAttendances: Map<Long, String> = emptyMap(),
    modifier: Modifier = Modifier
) {
    val pairCount = maxOf(item.stations.size, item.groups.size)
    if (pairCount == 0) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(6.dp))
    ) {
        // テーブルヘッダー
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF1E293B))
                .padding(vertical = 3.dp, horizontal = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "班",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.width(40.dp)
            )
            Text(
                text = "メニュー",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.weight(1.30f).padding(horizontal = 4.dp)
            )
            Text(
                text = "コーチ",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.weight(0.55f).padding(horizontal = 4.dp)
            )
            Text(
                text = "選手",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.weight(1.65f).padding(start = 4.dp)
            )
        }

        // テーブルデータ行
        for (pIdx in 0 until pairCount) {
            val st = item.stations.getOrNull(pIdx)
            val grp = item.groups.getOrNull(pIdx)
            val gName = grp?.groupName?.ifBlank { "${('A'.code + pIdx).toChar()}班" }
                ?: "${('A'.code + pIdx).toChar()}班"
            val stTitle = st?.title?.ifBlank { "ST${pIdx + 1}" } ?: "ST${pIdx + 1}"
            val stLocation = st?.location.orEmpty()
            val stDescription = st?.description.orEmpty()

            val cNames = st?.getEffectiveCoachNames() ?: emptyList()
            val coachText = if (cNames.isEmpty()) {
                "-"
            } else {
                cNames.joinToString("\n")
            }

            val groupPlayers = (grp?.playerIds?.mapNotNull { pId ->
                allPlayers.find { it.id == pId }
            } ?: emptyList()).sortedByGradeAndNumber()
            val customNames = grp?.customPlayerNames?.filter { it.isNotBlank() } ?: emptyList()

            val rowBg = if (pIdx % 2 == 1) Color(0xFFF8FAFC) else Color.White

            HorizontalDivider(color = Color(0xFFE2E8F0), thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(rowBg)
                    .padding(vertical = 4.dp, horizontal = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 班名 + ST番号
                Column(
                    modifier = Modifier.width(40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        color = Color(0xFFEDE9FE),
                        shape = RoundedCornerShape(3.dp)
                    ) {
                        Text(
                            text = gName,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFF5B21B6),
                            modifier = Modifier.padding(horizontal = 3.dp, vertical = 0.5.dp)
                        )
                    }
                    Text(
                        text = "ST${pIdx + 1}",
                        fontSize = 9.sp,
                        color = Color(0xFF64748B),
                        lineHeight = 11.sp
                    )
                }

                // 練習メニュー
                Column(
                    modifier = Modifier
                        .weight(1.30f)
                        .padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = stTitle,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A),
                        lineHeight = 14.sp
                    )
                    if (stLocation.isNotBlank()) {
                        Text(
                            text = "📍$stLocation",
                            fontSize = 9.5.sp,
                            color = Color(0xFF64748B),
                            lineHeight = 12.sp
                        )
                    }
                    if (stDescription.isNotBlank()) {
                        Text(
                            text = stDescription,
                            fontSize = 9.5.sp,
                            color = Color(0xFF475569),
                            lineHeight = 12.sp
                        )
                    }
                }

                // 担当コーチ
                Text(
                    text = coachText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (cNames.isEmpty()) Color(0xFF94A3B8) else Color(0xFF1E293B),
                    lineHeight = 14.sp,
                    modifier = Modifier
                        .weight(0.55f)
                        .padding(horizontal = 4.dp)
                )

                // 選手一覧（体験生がいる場合は別行で強調表示）
                if (groupPlayers.isEmpty() && customNames.isEmpty()) {
                    Text(
                        text = "未設定",
                        fontSize = 10.5.sp,
                        color = Color(0xFF94A3B8),
                        modifier = Modifier
                            .weight(1.65f)
                            .padding(start = 4.dp)
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1.65f)
                            .padding(start = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (groupPlayers.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                groupPlayers.forEach { p ->
                                    val attStr = playerAttendances[p.id]?.takeIf { it.isNotBlank() }?.let { "[$it]" } ?: ""
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (p.grade.isNotBlank()) {
                                            GradeIconBadge(grade = p.grade, sizeDp = 15)
                                            Spacer(modifier = Modifier.width(2.dp))
                                        }
                                        Text(
                                            text = "${p.name}$attStr",
                                            fontSize = 11.sp,
                                            color = Color(0xFF334155),
                                            lineHeight = 14.sp
                                        )
                                    }
                                }
                            }
                        }
                        if (customNames.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                customNames.forEach { cName ->
                                    Surface(
                                        color = Color(0xFFFEF3C7),
                                        shape = RoundedCornerShape(4.dp),
                                        border = BorderStroke(0.8.dp, Color(0xFFF59E0B))
                                    ) {
                                        Text(
                                            text = "🌟体験: $cName",
                                            fontSize = 10.5.sp,
                                            color = Color(0xFF92400E),
                                            fontWeight = FontWeight.ExtraBold,
                                            lineHeight = 13.sp,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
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
}

/**
 * 2班(チーム)分けメニュー用の「チーム別 選手・コーチ表示」
 * 画像共有カードと編集画面の両方で利用可能
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TwoTeamGroupSummary(
    item: PracticeItem,
    allPlayers: List<Player>,
    coachAttendances: Map<String, String> = emptyMap(),
    playerAttendances: Map<Long, String> = emptyMap(),
    useDarkTheme: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .border(
                1.dp,
                if (useDarkTheme) Color(0xFF9A3412) else Color(0xFFFDBA74),
                RoundedCornerShape(6.dp)
            )
    ) {
        for (tIdx in 0..1) {
            val st = item.stations.getOrNull(tIdx)
            val grp = item.groups.getOrNull(tIdx)
            val teamName = grp?.groupName?.ifBlank { if (tIdx == 0) "Aチーム" else "Bチーム" }
                ?: if (tIdx == 0) "Aチーム" else "Bチーム"
            val cNames = st?.getEffectiveCoachNames() ?: emptyList()
            val coachText = if (cNames.isEmpty()) "-" else cNames.joinToString("・")
            val groupPlayers = (grp?.playerIds?.mapNotNull { pId ->
                allPlayers.find { it.id == pId }
            } ?: emptyList()).sortedByGradeAndNumber()
            val customNames = grp?.customPlayerNames?.filter { it.isNotBlank() } ?: emptyList()
            val totalMemberCount = groupPlayers.size + customNames.size
            val bgColor = if (useDarkTheme) {
                if (tIdx == 0) Color(0xFF450A0A).copy(alpha = 0.45f) else Color(0xFF172554).copy(alpha = 0.45f)
            } else {
                if (tIdx == 0) Color(0xFFFEF2F2) else Color(0xFFEFF6FF)
            }
            val badgeBg = if (useDarkTheme) {
                if (tIdx == 0) Color(0xFF7F1D1D) else Color(0xFF1E3A8A)
            } else {
                if (tIdx == 0) Color(0xFFFEE2E2) else Color(0xFFDBEAFE)
            }
            val badgeFg = if (useDarkTheme) {
                if (tIdx == 0) Color(0xFFFECACA) else Color(0xFFBFDBFE)
            } else {
                if (tIdx == 0) Color(0xFFB91C1C) else Color(0xFF1D4ED8)
            }

            if (tIdx == 1) {
                HorizontalDivider(
                    color = if (useDarkTheme) Color(0xFF9A3412).copy(alpha = 0.5f) else Color(0xFFFED7AA),
                    thickness = 1.dp
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(bgColor)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(color = badgeBg, shape = RoundedCornerShape(4.dp)) {
                        Text(
                            text = "$teamName (${totalMemberCount}名)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Text(
                        text = "🧢 $coachText",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (useDarkTheme) Color(0xFFE2E8F0) else Color(0xFF334155)
                    )
                }
                val desc = st?.description.orEmpty()
                if (desc.isNotBlank()) {
                    Text(
                        text = desc,
                        fontSize = 9.5.sp,
                        color = if (useDarkTheme) Color(0xFFCBD5E1) else Color(0xFF64748B)
                    )
                }
                if (totalMemberCount == 0) {
                    Text(
                        text = "未設定",
                        fontSize = 10.5.sp,
                        color = Color(0xFF94A3B8)
                    )
                } else {
                    if (groupPlayers.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            groupPlayers.forEach { p ->
                                val attStr = playerAttendances[p.id]?.takeIf { it.isNotBlank() }?.let { "[$it]" } ?: ""
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (p.grade.isNotBlank()) {
                                        GradeIconBadge(grade = p.grade, sizeDp = 15)
                                        Spacer(modifier = Modifier.width(2.dp))
                                    }
                                    Text(
                                        text = "${p.name}$attStr",
                                        fontSize = 11.sp,
                                        color = if (useDarkTheme) Color(0xFFF1F5F9) else Color(0xFF1E293B),
                                        lineHeight = 14.sp
                                    )
                                }
                            }
                        }
                    }
                    if (customNames.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier.padding(top = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            customNames.forEach { cName ->
                                Surface(
                                    color = if (useDarkTheme) Color(0xFF78350F) else Color(0xFFFEF3C7),
                                    shape = RoundedCornerShape(4.dp),
                                    border = BorderStroke(0.8.dp, Color(0xFFF59E0B))
                                ) {
                                    Text(
                                        text = "🌟体験: $cName",
                                        fontSize = 10.5.sp,
                                        color = if (useDarkTheme) Color(0xFFFEF3C7) else Color(0xFF92400E),
                                        fontWeight = FontWeight.ExtraBold,
                                        lineHeight = 13.5.sp,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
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

private fun parsePracticeTime(timeStr: String): Calendar {
    val cal = Calendar.getInstance()
    val parts = timeStr.split(":")
    val hour = parts.getOrNull(0)?.toIntOrNull() ?: 9
    val min = parts.getOrNull(1)?.toIntOrNull() ?: 0
    cal.set(Calendar.HOUR_OF_DAY, hour)
    cal.set(Calendar.MINUTE, min)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal
}

private fun formatPracticeCalTime(cal: Calendar): String {
    return String.format(Locale.JAPAN, "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
}

private suspend fun sharePracticeBitmap(context: Context, bitmap: Bitmap, title: String) {
    val fileName = ShareFormatUtils.buildExportFileName(
        prefix = "practice",
        timestamp = System.currentTimeMillis().toString(),
        extension = "png"
    )
    val cachedFile = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        ShareFileHelper.saveBitmapToCache(
            context = context,
            bitmap = bitmap,
            fileName = fileName,
            cacheSubDir = "shared_images"
        )
    }
    val ok = cachedFile != null && ShareFileHelper.shareFile(
        context = context,
        file = cachedFile,
        mimeType = "image/png",
        chooserTitle = "練習メニュー画像を共有",
        subject = title,
        text = ShareFormatUtils.buildShareTextWithTag(title = title, hashtag = "ベボマネ")
    )
    if (!ok) {
        AppToast.show("画像の共有に失敗しました")
    }
}

enum class PracticeSessionPeriod {
    MORNING,
    LUNCH,
    AFTERNOON
}

fun classifyPracticePeriods(
    items: List<PracticeItem>,
    startTimes: List<String>
): List<PracticeSessionPeriod> {
    val lunchIndex = items.indexOfFirst {
        it.title.contains("昼食") || it.title.contains("ランチ")
    }
    if (lunchIndex >= 0) {
        return items.indices.map { idx ->
            when {
                idx < lunchIndex -> PracticeSessionPeriod.MORNING
                idx == lunchIndex -> PracticeSessionPeriod.LUNCH
                else -> PracticeSessionPeriod.AFTERNOON
            }
        }
    }
    return items.indices.map { idx ->
        val startStr = startTimes.getOrNull(idx).orEmpty()
        val hour = startStr.split(":").firstOrNull()?.toIntOrNull() ?: 9
        if (hour < 12) PracticeSessionPeriod.MORNING else PracticeSessionPeriod.AFTERNOON
    }
}

/**
 * 練習計画の各項目の開始〜終了時刻と所要時間(分)を計算する。
 */
internal fun calculatePracticeItemSchedule(
    startTime: String,
    items: List<PracticeItem>
): List<Triple<PracticeItem, String, Int>> {
    var currentCal = parsePracticeTime(startTime)
    return items.map { item ->
        val startStr = formatPracticeCalTime(currentCal)
        val duration = calculatePracticeItemDurationMinutes(item)
        val endCal = (currentCal.clone() as Calendar).apply { add(Calendar.MINUTE, duration) }
        val endStr = formatPracticeCalTime(endCal)
        currentCal = endCal
        Triple(item, "$startStr〜$endStr", duration)
    }
}

/**
 * 練習計画が1日（午前・午後の両方がある）ならワイド2列、半日なら縦1枚をデフォルト選択とする。
 */
internal fun shouldDefaultToWideShareLayout(plan: PracticePlan): Boolean {
    if (plan.items.isEmpty()) return false
    val scheduled = calculatePracticeItemSchedule(plan.startTime, plan.items)
    val startTimes = scheduled.map { it.second.substringBefore("〜").trim() }
    val periods = classifyPracticePeriods(items = plan.items, startTimes = startTimes)

    val nonBreakPeriods = plan.items.indices
        .filter { idx -> plan.items[idx].category != "休憩" }
        .map { idx -> periods.getOrElse(idx) { PracticeSessionPeriod.MORNING } }

    if (nonBreakPeriods.size < 2) return false

    val hasMorning = nonBreakPeriods.any { it == PracticeSessionPeriod.MORNING }
    val hasAfternoon = nonBreakPeriods.any { it == PracticeSessionPeriod.AFTERNOON }
    return hasMorning && hasAfternoon
}

@Composable
private fun SharePeriodBanner(period: PracticeSessionPeriod) {
    val (label, bgColor, fgColor) = when (period) {
        PracticeSessionPeriod.MORNING -> Triple("☀️ 午前の部", Color(0xFFE0F2FE), Color(0xFF0369A1))
        PracticeSessionPeriod.AFTERNOON -> Triple("🌤️ 午後の部", Color(0xFFFFEDD5), Color(0xFFC2410C))
        PracticeSessionPeriod.LUNCH -> Triple("🍱 昼食", Color(0xFFDCFCE7), Color(0xFF15803D))
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = fgColor
        )
    }
}

fun extractGradeBadgeText(grade: String): String {
    val digits = Regex("\\d+").find(grade)?.value
    if (!digits.isNullOrEmpty()) return digits
    return grade.trim().take(1)
}

fun gradeBadgeColor(grade: String): Color {
    return when (extractGradeBadgeText(grade)) {
        "6" -> Color(0xFF7C3AED) // 紫
        "5" -> Color(0xFFEA580C) // オレンジ
        "4" -> Color(0xFF16A34A) // 緑
        "3" -> Color(0xFF2563EB) // 青
        "2" -> Color(0xFF0891B2) // 水色
        "1" -> Color(0xFFDB2777) // ピンク
        else -> Color(0xFF475569) // スレート
    }
}

fun formatGradeCircled(grade: String): String {
    val num = Regex("\\d+").find(grade)?.value?.toIntOrNull()
    return when (num) {
        1 -> "①"
        2 -> "②"
        3 -> "③"
        4 -> "④"
        5 -> "⑤"
        6 -> "⑥"
        7 -> "⑦"
        8 -> "⑧"
        9 -> "⑨"
        else -> if (grade.isNotBlank()) "(${grade.take(1)})" else ""
    }
}

@Composable
fun GradeIconBadge(
    grade: String,
    sizeDp: Int = 15,
    alpha: Float = 1f
) {
    val short = extractGradeBadgeText(grade)
    if (short.isEmpty()) return
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(gradeBadgeColor(grade).copy(alpha = alpha)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = short,
            fontSize = (sizeDp * 0.62f).sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White.copy(alpha = alpha),
            lineHeight = (sizeDp * 0.7f).sp
        )
    }
}
