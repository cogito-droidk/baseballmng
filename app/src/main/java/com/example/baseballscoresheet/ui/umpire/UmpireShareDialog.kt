package com.example.baseballscoresheet.ui.umpire

import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import android.content.Context
import android.graphics.Bitmap
import com.example.baseballscoresheet.ui.components.AppToast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import com.example.baseballscoresheet.ui.icons.outlined.ContentCopy
import com.example.baseballscoresheet.ui.icons.outlined.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.PitcherStateSerializable
import com.example.baseballscoresheet.data.UmpireGameHistory
import com.example.baseballscoresheet.ui.share.ShareFileHelper
import com.example.baseballscoresheet.ui.share.ShareFormatUtils
import com.example.baseballscoresheet.ui.share.ShareFullScreenDialogScaffold
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 試合カウントモードの現在のスコア・カウント・球数を画像として保存／共有するダイアログ
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UmpireShareDialog(
    viewModel: UmpireViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val graphicsLayer = rememberGraphicsLayer()

    var titleInput by rememberSaveable { mutableStateOf("") }
    var memoInput by rememberSaveable { mutableStateOf("") }
    var includeQuickMemosInText by rememberSaveable { mutableStateOf(true) }
    var isProcessing by remember { mutableStateOf(false) }

    val snapshot = remember(
        titleInput,
        memoInput,
        viewModel.inning,
        viewModel.isTopInning,
        viewModel.isHomeBattingFirst,
        viewModel.balls,
        viewModel.strikes,
        viewModel.outs,
        viewModel.homeTeamName,
        viewModel.visitorTeamName,
        viewModel.visitorInningScores,
        viewModel.homeInningScores,
        viewModel.visitorPitchers,
        viewModel.homePitchers,
        viewModel.maxInnings,
        viewModel.maxInningReached,
        viewModel.maxIsTopReached,
        viewModel.changeRuleText,
        viewModel.quickMemos
    ) {
        viewModel.exportGameHistory(
            title = titleInput.trim(),
            memo = memoInput.trim()
        )
    }

    ShareFullScreenDialogScaffold(
        title = "試合カウント画像保存・共有",
        subtitle = "スコア・カウント・球数を1枚の画像に保存",
        onDismiss = onDismiss,
        bottomBar = {
            com.example.baseballscoresheet.ui.share.ShareBottomActionBar(
                secondaryLabel = "PNG保存",
                secondaryIcon = Icons.Outlined.Download,
                secondaryEnabled = !isProcessing,
                onSecondaryClick = {
                    if (isProcessing) return@ShareBottomActionBar
                    isProcessing = true
                    coroutineScope.launch {
                        try {
                            delay(100)
                            val bitmap = graphicsLayer.toImageBitmap().asAndroidBitmap()
                            saveUmpireBitmapToGallery(context, bitmap)
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            AppToast.show("画像の保存に失敗しました: ${e.message}")
                        } finally {
                            isProcessing = false
                        }
                    }
                },
                primaryLabel = if (isProcessing) "処理中..." else "画像を共有",
                primaryIcon = Icons.Outlined.Share,
                primaryEnabled = !isProcessing,
                onPrimaryClick = {
                    if (isProcessing) return@ShareBottomActionBar
                    isProcessing = true
                    coroutineScope.launch {
                        try {
                            delay(100)
                            val bitmap = graphicsLayer.toImageBitmap().asAndroidBitmap()
                            shareUmpireBitmap(context, bitmap, snapshot)
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            AppToast.show("画像の共有に失敗しました: ${e.message}")
                        } finally {
                            isProcessing = false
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
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 任意のタイトル・メモ入力（画像に反映）
                    Surface(
                        modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                shape = AppInputFieldShape,
                                value = titleInput,
                                onValueChange = { titleInput = it },
                                label = { Text("タイトル (任意 / 例: ○○大会 1回戦)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                shape = AppInputFieldShape,
                                value = memoInput,
                                onValueChange = { memoInput = it },
                                label = { Text("メモ (任意 / 試合の振り返りなど)") },
                                minLines = 1,
                                maxLines = 3,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (snapshot.quickMemos.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "画像・テキストに振り返りメモを含める（${snapshot.quickMemos.size}件）",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Switch(
                                        checked = includeQuickMemosInText,
                                        onCheckedChange = { includeQuickMemosInText = it }
                                    )
                                }
                            }
                        }
                    }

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
                        UmpireShareCardContent(
                            history = snapshot,
                            balls = viewModel.balls,
                            strikes = viewModel.strikes,
                            outs = viewModel.outs,
                            homeShortLabel = viewModel.effectiveHomeShortLabel(),
                            visitorShortLabel = viewModel.effectiveVisitorShortLabel(),
                            includeQuickMemos = includeQuickMemosInText
                        )
                    }

                    Row(
                        modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (isProcessing) return@OutlinedButton
                                isProcessing = true
                                coroutineScope.launch {
                                    try {
                                        delay(100)
                                        val bitmap = graphicsLayer.toImageBitmap().asAndroidBitmap()
                                        saveUmpireBitmapToGallery(context, bitmap)
                                    } catch (e: kotlinx.coroutines.CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        AppToast.show("画像の保存に失敗しました: ${e.message}")
                                    } finally {
                                        isProcessing = false
                                    }
                                }
                            },
                            enabled = !isProcessing,
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("画像を保存", fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = {
                                if (isProcessing) return@Button
                                isProcessing = true
                                coroutineScope.launch {
                                    try {
                                        delay(100)
                                        val bitmap = graphicsLayer.toImageBitmap().asAndroidBitmap()
                                        shareUmpireBitmap(context, bitmap, snapshot)
                                    } catch (e: kotlinx.coroutines.CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        AppToast.show("画像の共有に失敗しました: ${e.message}")
                                    } finally {
                                        isProcessing = false
                                    }
                                }
                            },
                            enabled = !isProcessing,
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("画像を共有", fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val text = buildUmpireShareText(snapshot, includeQuickMemos = includeQuickMemosInText)
                                ShareFileHelper.copyTextToClipboard(
                                    context = context,
                                    label = "試合カウント結果",
                                    text = text,
                                    toastMessage = "共有テキストをコピーしました"
                                )
                            },
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("テキストをコピー", fontWeight = FontWeight.SemiBold)
                        }

                        OutlinedButton(
                            onClick = {
                                val text = buildUmpireShareText(snapshot, includeQuickMemos = includeQuickMemosInText)
                                ShareFileHelper.sharePlainText(
                                    context = context,
                                    text = text,
                                    chooserTitle = "試合結果をテキスト共有"
                                )
                            },
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("テキスト共有", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }

@Composable
private fun UmpireShareCardContent(
    history: UmpireGameHistory,
    balls: Int,
    strikes: Int,
    outs: Int,
    homeShortLabel: String = "",
    visitorShortLabel: String = "",
    includeQuickMemos: Boolean = true
) {
    val homeName = history.homeTeamName.ifBlank { "自チーム" }
    val visitorName = history.visitorTeamName.ifBlank { "相手チーム" }
    val topName = if (history.isHomeBattingFirst) homeName else visitorName
    val bottomName = if (history.isHomeBattingFirst) visitorName else homeName
    val topScores = if (history.isHomeBattingFirst) history.homeInningScores else history.visitorInningScores
    val bottomScores = if (history.isHomeBattingFirst) history.visitorInningScores else history.homeInningScores
    val displayInningCount = maxOf(history.maxInnings, history.maxInningReached, 1).coerceAtMost(15)
    val dateStr = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.JAPAN).format(Date(history.recordedAt))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ヘッダー
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0F172A))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = history.title.ifBlank { "試合カウント記録" },
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
            Text(
                text = "$topName vs $bottomName",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF93C5FD)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = "📅 $dateStr", fontSize = 10.sp, color = Color(0xFFCBD5E1))
                if (history.startTimeHour != null && history.startTimeMinute != null) {
                    Text(
                        text = String.format(Locale.JAPAN, "⏱️ %02d:%02d〜 (%d分)", history.startTimeHour, history.startTimeMinute, history.durationMinutes),
                        fontSize = 10.sp,
                        color = Color(0xFFCBD5E1)
                    )
                }
            }
        }

        // 現在のイニング ＆ BSOカウント
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFFF8FAFC))
                .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${history.inning}回${if (history.isTopInning) "表" else "裏"}",
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF0F172A)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                CountDotGroup("B", balls, 3, Color(0xFF16A34A))
                CountDotGroup("S", strikes, 2, Color(0xFFEAB308))
                CountDotGroup("O", outs, 2, Color(0xFFDC2626))
            }
        }

        // スコアボード
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(8.dp))
        ) {
            // ヘッダー行
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E293B))
                    .padding(vertical = 5.dp, horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "チーム",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.width(64.dp)
                )
                for (inn in 1..displayInningCount) {
                    Text(
                        text = "$inn",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "計",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFFFDE047),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(28.dp)
                )
            }

            val resolvedHomeShort = homeShortLabel.ifBlank { homeName.take(3) }
            val resolvedVisitorShort = visitorShortLabel.ifBlank { visitorName.take(3) }
            val topShort = if (history.isHomeBattingFirst) resolvedHomeShort else resolvedVisitorShort
            val bottomShort = if (history.isHomeBattingFirst) resolvedVisitorShort else resolvedHomeShort

            // 先攻行
            ScoreBoardTeamRow(
                label = "${topShort}(先)",
                scores = topScores,
                displayInningCount = displayInningCount,
                maxInningReached = history.maxInningReached,
                isTopRow = true,
                maxIsTopReached = history.maxIsTopReached,
                bgColor = Color.White
            )
            HorizontalDivider(color = Color(0xFFE2E8F0))
            // 後攻行
            ScoreBoardTeamRow(
                label = "${bottomShort}(後)",
                scores = bottomScores,
                displayInningCount = displayInningCount,
                maxInningReached = history.maxInningReached,
                isTopRow = false,
                maxIsTopReached = history.maxIsTopReached,
                bgColor = Color(0xFFF8FAFC)
            )
        }

        // 投手球数サマリー
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFFF8FAFC))
                .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(8.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "⚾ 投手球数",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A)
            )
            PitcherSummaryLine(teamLabel = homeName, pitchers = history.homePitchers)
            PitcherSummaryLine(teamLabel = visitorName, pitchers = history.visitorPitchers)
        }

        if (history.changeRuleText.isNotBlank() || history.memo.isNotBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFFFFBEB))
                    .border(1.dp, Color(0xFFFDE68A), RoundedCornerShape(8.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (history.changeRuleText.isNotBlank()) {
                    Text(
                        text = "交代ルール: ${history.changeRuleText}",
                        fontSize = 10.5.sp,
                        color = Color(0xFF92400E),
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (history.memo.isNotBlank()) {
                    Text(
                        text = history.memo,
                        fontSize = 11.sp,
                        color = Color(0xFF1E293B)
                    )
                }
            }
        }

        if (includeQuickMemos && history.quickMemos.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFF0FDF4))
                    .border(1.dp, Color(0xFFBBF7D0), RoundedCornerShape(8.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "📌 振り返りメモ（${history.quickMemos.size}件）",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF166534)
                )
                history.quickMemos.forEach { m ->
                    val playerPart = m.playerName.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()
                    val notePart = m.note.takeIf { it.isNotBlank() }?.let { "：$it" }.orEmpty()
                    Text(
                        text = "・[${m.inningLabel()}][${m.tag}]$playerPart$notePart",
                        fontSize = 11.sp,
                        color = Color(0xFF1E293B),
                        lineHeight = 15.sp
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Baseball Score Sheet", fontSize = 8.5.sp, color = Color(0xFF94A3B8), fontWeight = FontWeight.SemiBold)
            Text("試合カウント記録", fontSize = 8.5.sp, color = Color(0xFF94A3B8))
        }
    }
}

@Composable
private fun CountDotGroup(label: String, count: Int, max: Int, activeColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF334155))
        for (i in 1..max) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (i <= count) activeColor else Color(0xFFE2E8F0))
            )
        }
    }
}

@Composable
private fun ScoreBoardTeamRow(
    label: String,
    scores: List<Int>,
    displayInningCount: Int,
    maxInningReached: Int,
    isTopRow: Boolean,
    maxIsTopReached: Boolean,
    bgColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor)
            .padding(vertical = 6.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF0F172A),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(64.dp)
        )
        for (inn in 1..displayInningCount) {
            val reached = if (isTopRow) {
                inn <= maxInningReached
            } else {
                inn < maxInningReached || (inn == maxInningReached && !maxIsTopReached)
            }
            val txt = if (reached) (scores.getOrNull(inn - 1)?.toString() ?: "0") else "-"
            Text(
                text = txt,
                fontSize = 11.sp,
                fontWeight = if (reached) FontWeight.SemiBold else FontWeight.Normal,
                color = if (reached) Color(0xFF0F172A) else Color(0xFF94A3B8),
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            text = "${scores.sum()}",
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFF0F172A),
            textAlign = TextAlign.Center,
            modifier = Modifier.width(28.dp)
        )
    }
}

@Composable
private fun PitcherSummaryLine(
    teamLabel: String,
    pitchers: List<PitcherStateSerializable>
) {
    val total = pitchers.sumOf { it.pitchCount }
    val detail = pitchers.mapIndexed { idx, p ->
        val num = if (p.uniformNumber.isNotBlank()) "#${p.uniformNumber}" else "${idx + 1}番手"
        "$num:${p.pitchCount}球"
    }.joinToString(" / ")
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            text = "$teamLabel (計${total}球)",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF1E293B)
        )
        if (detail.isNotBlank()) {
            Text(
                text = detail,
                fontSize = 10.5.sp,
                color = Color(0xFF475569)
            )
        }
    }
}

private suspend fun saveUmpireBitmapToGallery(
    context: Context,
    bitmap: Bitmap
) {
    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.JAPAN).format(Date())
    val fileName = ShareFormatUtils.buildExportFileName(
        prefix = "count",
        timestamp = timestamp,
        extension = "png"
    )
    when (
        ShareFileHelper.saveBitmapToGalleryOrShareFallback(
            context = context,
            bitmap = bitmap,
            fileName = fileName,
            chooserTitle = "試合カウント画像を保存・共有"
        )
    ) {
        ShareFileHelper.GallerySaveOutcome.SavedToGallery ->
            AppToast.show("試合カウント画像を端末に保存しました")
        ShareFileHelper.GallerySaveOutcome.SharedFallback -> Unit
        ShareFileHelper.GallerySaveOutcome.Failed ->
            AppToast.show("画像の保存に失敗しました")
    }
}

private suspend fun shareUmpireBitmap(
    context: Context,
    bitmap: Bitmap,
    history: UmpireGameHistory
) {
    val fileName = ShareFormatUtils.buildExportFileName(
        prefix = "umpire_count",
        timestamp = System.currentTimeMillis().toString(),
        extension = "png"
    )
    val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        ShareFileHelper.shareBitmap(
            context = context,
            bitmap = bitmap,
            fileName = fileName,
            chooserTitle = "試合カウント画像を共有",
            subject = history.title.ifBlank { "試合カウント記録" },
            cacheSubDir = "images"
        )
    }
    if (!ok) {
        AppToast.show("画像の共有に失敗しました")
    }
}
