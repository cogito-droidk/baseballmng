package com.example.baseballscoresheet.ui.umpire

import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import com.example.baseballscoresheet.ui.icons.outlined.EditNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.GameQuickMemo
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.UmpireGameHistory
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.EmptyStateView
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.components.SectionLabel

val UMPIRE_QUICK_MEMO_TAGS = listOf(
    "好プレー",
    "課題",
    "走塁",
    "守備",
    "打撃",
    "声出し",
    "その他"
)

private val QUICK_MEMO_FILTERS = listOf("すべて", "好プレー", "課題")

/** 回の表記（例: "3回表"） */
fun GameQuickMemo.inningLabel(): String =
    "${inning}回${if (isTopInning) "表" else "裏"}"

/**
 * 試合カウント／審判モードの共有テキストを生成する。
 * includeQuickMemos == true かつメモが存在する場合、「振り返りメモ」セクションを含める。
 */
fun buildUmpireShareText(
    history: UmpireGameHistory,
    includeQuickMemos: Boolean = true
): String {
    val sb = StringBuilder()
    val titleText = history.title.ifBlank { "試合結果・経過" }
    sb.appendLine("⚾ $titleText")

    val homeName = history.homeTeamName.ifBlank { "自チーム" }
    val visitorName = history.visitorTeamName.ifBlank { "相手チーム" }
    val homeTotal = history.homeInningScores.sum()
    val visitorTotal = history.visitorInningScores.sum()
    val inningStr = "${history.inning}回${if (history.isTopInning) "表" else "裏"}"

    if (history.isHomeBattingFirst) {
        sb.appendLine("$homeName $homeTotal - $visitorTotal $visitorName（$inningStr）")
    } else {
        sb.appendLine("$visitorName $visitorTotal - $homeTotal $homeName（$inningStr）")
    }

    val homePitchTotal = history.homePitchers.sumOf { it.pitchCount }
    val visitorPitchTotal = history.visitorPitchers.sumOf { it.pitchCount }
    if (homePitchTotal > 0 || visitorPitchTotal > 0) {
        sb.appendLine("投球数: $homeName ${homePitchTotal}球 / $visitorName ${visitorPitchTotal}球")
    }

    if (history.memo.isNotBlank()) {
        sb.appendLine()
        sb.appendLine("📝 メモ")
        sb.appendLine(history.memo.trim())
    }

    if (includeQuickMemos && history.quickMemos.isNotEmpty()) {
        sb.appendLine()
        sb.appendLine("📌 振り返りメモ（${history.quickMemos.size}件）")
        history.quickMemos.forEach { m ->
            val playerPart = m.playerName.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()
            val notePart = m.note.takeIf { it.isNotBlank() }?.let { "：$it" }.orEmpty()
            sb.appendLine("・[${m.inningLabel()}][${m.tag}]$playerPart$notePart")
        }
    }

    return sb.toString().trimEnd()
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UmpireQuickMemoSheet(
    currentInning: Int,
    currentIsTop: Boolean,
    memos: List<GameQuickMemo>,
    activePlayers: List<Player>,
    onAddMemo: (tag: String, playerId: Long?, playerName: String, note: String) -> Unit,
    onUpdateMemo: (GameQuickMemo) -> Unit,
    onDeleteMemo: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var editingMemoId by rememberSaveable { mutableStateOf<Long?>(null) }
    val editingMemo = remember(memos, editingMemoId) {
        editingMemoId?.let { id -> memos.find { it.id == id } }
    }
    var selectedTag by rememberSaveable { mutableStateOf(UMPIRE_QUICK_MEMO_TAGS.first()) }
    var selectedPlayerId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedPlayerName by rememberSaveable { mutableStateOf("") }
    var noteInput by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf("すべて") }

    val dynamicFilters = remember(memos) {
        (QUICK_MEMO_FILTERS + memos.map { it.tag }).distinct()
    }
    androidx.compose.runtime.LaunchedEffect(dynamicFilters) {
        if (selectedFilter !in dynamicFilters) {
            selectedFilter = "すべて"
        }
    }

    val filteredMemos = remember(memos, selectedFilter) {
        if (selectedFilter == "すべて") memos else memos.filter { it.tag == selectedFilter }
    }

    fun resetInput() {
        editingMemoId = null
        selectedTag = UMPIRE_QUICK_MEMO_TAGS.first()
        selectedPlayerId = null
        selectedPlayerName = ""
        noteInput = ""
    }

    val refined = com.example.baseballscoresheet.theme.LocalRefinedUi.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = if (refined) RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp) else BottomSheetDefaults.ExpandedShape,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            // ヘッダー
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    if (refined) {
                        Icon(
                            imageVector = Icons.Outlined.EditNote,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = "クイック振り返りメモ",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    NeutralTag(
                        text = editingMemo?.inningLabel() ?: "${currentInning}回${if (currentIsTop) "表" else "裏"}",
                        accent = true
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "閉じる")
                }
            }

            // 記録・編集フォームカード
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    if (editingMemo != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NeutralTag(
                                text = "メモを編集中（${editingMemo?.inningLabel()}）",
                                dotColor = MaterialTheme.colorScheme.primary
                            )
                            TextButton(onClick = ::resetInput) {
                                Text("編集をやめる", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    Text(
                        text = "タグを選択（タグのみでも保存可能）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        val chipShape = RoundedCornerShape(if (refined) 8.dp else 8.dp)
                        UMPIRE_QUICK_MEMO_TAGS.forEach { tag ->
                            FilterChip(
                                selected = selectedTag == tag,
                                onClick = { selectedTag = tag },
                                shape = chipShape,
                                label = { Text(tag, style = MaterialTheme.typography.labelMedium, maxLines = 1) }
                            )
                        }
                    }

                    if (activePlayers.isNotEmpty()) {
                        Text(
                            text = "対象選手（任意）",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            val playerChipShape = RoundedCornerShape(if (refined) 6.dp else 8.dp)
                            FilterChip(
                                selected = selectedPlayerId == null && selectedPlayerName.isBlank(),
                                onClick = {
                                    selectedPlayerId = null
                                    selectedPlayerName = ""
                                },
                                shape = playerChipShape,
                                label = { Text("指定なし", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                            )
                            activePlayers.forEach { player ->
                                val selected = selectedPlayerId == player.id
                                val label = if (player.hasUniformNumber) {
                                    "#${player.defaultUniformNumber} ${player.name}"
                                } else {
                                    player.name
                                }
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        if (selected) {
                                            selectedPlayerId = null
                                            selectedPlayerName = ""
                                        } else {
                                            selectedPlayerId = player.id
                                            selectedPlayerName = player.name
                                        }
                                    },
                                    shape = playerChipShape,
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        label = { Text("一言メモ（任意）") },
                        placeholder = { Text("例: 2死からの好走塁 / 初球見逃し") },
                        singleLine = true,
                        shape = AppInputFieldShape,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            val target = editingMemo
                            if (target != null) {
                                onUpdateMemo(
                                    target.copy(
                                        tag = selectedTag,
                                        playerId = selectedPlayerId,
                                        playerName = selectedPlayerName,
                                        note = noteInput.trim()
                                    )
                                )
                            } else {
                                onAddMemo(selectedTag, selectedPlayerId, selectedPlayerName, noteInput.trim())
                            }
                            resetInput()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(if (refined) 10.dp else 12.dp)
                    ) {
                        Text(
                            text = if (editingMemo != null) "メモを更新" else "この内容で記録",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }

            // 記録済みメモ一覧
            SectionLabel(title = "記録済みメモ（${memos.size}件）")

            if (memos.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    dynamicFilters.forEach { filter ->
                        val count = if (filter == "すべて") memos.size else memos.count { it.tag == filter }
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text("$filter ($count)", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            if (filteredMemos.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Outlined.EditNote,
                    title = if (memos.isEmpty()) "まだメモがありません" else "該当するメモがありません",
                    description = if (memos.isEmpty()) {
                        "上のフォームからタグを選んで、気になったプレーを1タップで残せます。"
                    } else {
                        "絞り込み条件を変更してください。"
                    }
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    filteredMemos.forEach { memo ->
                        FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                ) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                    ) {
                                        NeutralTag(text = memo.inningLabel())
                                        NeutralTag(
                                            text = memo.tag,
                                            dotColor = when (memo.tag) {
                                                "好プレー" -> MaterialTheme.colorScheme.primary
                                                "課題" -> MaterialTheme.colorScheme.error
                                                else -> MaterialTheme.colorScheme.outline
                                            }
                                        )
                                        if (memo.playerName.isNotBlank()) {
                                            NeutralTag(text = memo.playerName)
                                        }
                                    }
                                    if (memo.note.isNotBlank()) {
                                        Text(
                                            text = memo.note,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        editingMemoId = memo.id
                                        selectedTag = memo.tag
                                        selectedPlayerId = memo.playerId
                                        selectedPlayerName = memo.playerName
                                        noteInput = memo.note
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "編集",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (editingMemo?.id == memo.id) resetInput()
                                        onDeleteMemo(memo.id)
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = "削除",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.lg))
        }
    }
}
