package com.example.baseballscoresheet.ui.umpire

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import com.example.baseballscoresheet.ui.icons.outlined.Save
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import android.view.WindowManager
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.baseballscoresheet.MainActivity
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale
import androidx.activity.compose.LocalActivity
import com.example.baseballscoresheet.data.AppSettings
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.GamePreset
import com.example.baseballscoresheet.data.AttendanceLogic
import com.example.baseballscoresheet.data.UmpireGameHistory
import com.example.baseballscoresheet.data.UmpireSavedState
import com.example.baseballscoresheet.data.UmpireVoiceStyle
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)

internal fun formatHistoryDate(epochMillis: Long): String {
    return SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.JAPAN).format(Date(epochMillis))
}

@Composable
internal fun UmpireHistoryListDialog(
    histories: List<UmpireGameHistory>,
    canSaveCurrent: Boolean,
    showSaveButton: Boolean = true,
    onSaveCurrent: () -> Unit,
    onSelectHistory: (UmpireGameHistory) -> Unit,
    onDeleteHistory: (UmpireGameHistory) -> Unit,
    onDismiss: () -> Unit
) {
    AppFormBottomSheet(
        title = "試合カウント履歴",
        onDismiss = onDismiss,
        dismissText = "閉じる",
        scrollable = false
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (showSaveButton) {
                Button(
                    onClick = onSaveCurrent,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (canSaveCurrent) "現在のカウント・スコアを履歴に保存" else "現在の状態を履歴に保存",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (histories.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "保存された履歴はまだありません。\n試合後やイニング途中に保存すると、\n後からスコアや球数を振り返れます。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    items(histories, key = { it.id }) { item ->
                        val homeDisp = item.homeTeamName.ifBlank { "自" }
                        val visitorDisp = item.visitorTeamName.ifBlank { "相" }
                        val topLabel = if (item.isHomeBattingFirst) homeDisp.take(6) else visitorDisp.take(6)
                        val bottomLabel = if (item.isHomeBattingFirst) visitorDisp.take(6) else homeDisp.take(6)
                        val topScore = if (item.isHomeBattingFirst) item.homeInningScores.sum() else item.visitorInningScores.sum()
                        val bottomScore = if (item.isHomeBattingFirst) item.visitorInningScores.sum() else item.homeInningScores.sum()
                        val totalHomePitches = item.homePitchers.sumOf { it.pitchCount }
                        val totalVisitorPitches = item.visitorPitchers.sumOf { it.pitchCount }
                        val inningStr = "${item.inning}回${if (item.isTopInning) "表" else "裏"}"

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectHistory(item) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = item.title.ifBlank { formatHistoryDate(item.recordedAt) },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (item.title.isNotBlank()) {
                                        Text(
                                            text = formatHistoryDate(item.recordedAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "$topLabel $topScore - $bottomScore $bottomLabel ($inningStr)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "球数: ${homeDisp.take(6)} ${totalHomePitches}球 / ${visitorDisp.take(6)} ${totalVisitorPitches}球",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (item.memo.isNotBlank()) {
                                        Text(
                                            text = item.memo,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2
                                        )
                                    }
                                    if (item.quickMemos.isNotEmpty()) {
                                        Text(
                                            text = "振り返りメモ ${item.quickMemos.size}件",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                IconButton(onClick = { onDeleteHistory(item) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = "履歴を削除",
                                        tint = MaterialTheme.colorScheme.error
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
internal fun UmpireHistoryDetailDialog(
    history: UmpireGameHistory,
    isRegistering: Boolean = false,
    isRegistered: Boolean = false,
    onEdit: () -> Unit,
    onRestore: (() -> Unit)?,
    onRegisterAsGameHistory: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val homeName = history.homeTeamName.ifBlank { "自チーム" }
    val visitorName = history.visitorTeamName.ifBlank { "相手チーム" }
    val topLabel = if (history.isHomeBattingFirst) "${homeName.take(3)}(先)" else "${visitorName.take(3)}(先)"
    val bottomLabel = if (history.isHomeBattingFirst) "${visitorName.take(3)}(後)" else "${homeName.take(3)}(後)"
    val topScores = if (history.isHomeBattingFirst) history.homeInningScores else history.visitorInningScores
    val bottomScores = if (history.isHomeBattingFirst) history.visitorInningScores else history.homeInningScores
    val topTotal = topScores.sum()
    val bottomTotal = bottomScores.sum()
    val displayInningCount = maxOf(history.maxInnings, history.maxInningReached, 1).coerceAtMost(15)

    AppFormBottomSheet(
        title = history.title.ifBlank { "試合カウント記録" },
        subtitle = formatHistoryDate(history.recordedAt),
        onDismiss = onDismiss,
        confirmText = if (onRestore != null) "この内容で再開" else null,
        onConfirm = onRestore,
        dismissText = "閉じる"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onRegisterAsGameHistory != null) {
                    OutlinedButton(
                        onClick = onRegisterAsGameHistory,
                        enabled = !isRegistering && !isRegistered
                    ) {
                        Text(
                            when {
                                isRegistered -> "試合成績に登録済"
                                isRegistering -> "登録中..."
                                else -> "試合成績へ登録"
                            }
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                TextButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("タイトル・メモを編集")
                }
            }

            // ランニングスコア表
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "スコアボード (${history.inning}回${if (history.isTopInning) "表" else "裏"}時点)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("チーム", modifier = Modifier.width(48.dp), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        for (inn in 1..displayInningCount) {
                            Text("$inn", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        }
                        Text("計", modifier = Modifier.width(30.dp), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(topLabel, modifier = Modifier.width(48.dp), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        for (inn in 1..displayInningCount) {
                            val txt = if (inn <= history.maxInningReached) (topScores.getOrNull(inn - 1)?.toString() ?: "0") else "-"
                            Text(txt, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                        }
                        Text("$topTotal", modifier = Modifier.width(30.dp), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(bottomLabel, modifier = Modifier.width(48.dp), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        for (inn in 1..displayInningCount) {
                            val reachedBottom = inn < history.maxInningReached || (inn == history.maxInningReached && !history.maxIsTopReached)
                            val txt = if (reachedBottom) (bottomScores.getOrNull(inn - 1)?.toString() ?: "0") else "-"
                            Text(txt, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                        }
                        Text("$bottomTotal", modifier = Modifier.width(30.dp), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    }
                }
            }

            // 投手別球数
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "投手球数",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    PitcherHistoryRow(label = homeName, pitchers = history.homePitchers)
                    PitcherHistoryRow(label = visitorName, pitchers = history.visitorPitchers)
                }
            }

            // 試合設定・メモ
            if (history.startTimeHour != null && history.startTimeMinute != null) {
                Text(
                    text = String.format(Locale.JAPAN, "開始時刻: %02d:%02d（試合時間 %d分）", history.startTimeHour, history.startTimeMinute, history.durationMinutes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (history.changeRuleText.isNotBlank()) {
                Text(
                    text = "攻守交代ルール: ${history.changeRuleText}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (history.memo.isNotBlank()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                        Text(
                            text = "メモ",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = history.memo,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
            if (history.quickMemos.isNotEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "振り返りメモ (${history.quickMemos.size}件)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        history.quickMemos.forEach { m ->
                            val playerPart = m.playerName.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()
                            val notePart = m.note.takeIf { it.isNotBlank() }?.let { "：$it" }.orEmpty()
                            Text(
                                text = "・[${m.inningLabel()}][${m.tag}]$playerPart$notePart",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PitcherHistoryRow(
    label: String,
    pitchers: List<com.example.baseballscoresheet.data.PitcherStateSerializable>
) {
    val total = pitchers.sumOf { it.pitchCount }
    val detail = pitchers.mapIndexed { idx, p ->
        val num = if (p.uniformNumber.isNotBlank()) "#${p.uniformNumber}" else "${idx + 1}番手"
        "$num: ${p.pitchCount}球"
    }.joinToString(" / ")
    Column {
        Text(
            text = "$label (計 ${total}球)",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold
        )
        if (detail.isNotBlank()) {
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
