package com.example.baseballscoresheet.ui.attendance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.AttendanceStatus
import com.example.baseballscoresheet.data.ChouseisanCsvImporter
import com.example.baseballscoresheet.data.Coach
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.TeamDivision
import com.example.baseballscoresheet.data.TeamSeason
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.components.SectionLabel
import com.example.baseballscoresheet.ui.icons.outlined.ExpandLess
import com.example.baseballscoresheet.ui.icons.outlined.ExpandMore
import com.example.baseballscoresheet.ui.icons.outlined.SwapHoriz

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChouseisanImportDialog(
    parseResult: ChouseisanCsvImporter.ParseResult,
    players: List<Player>,
    coaches: List<Coach>,
    seasons: List<TeamSeason>,
    initialSeasonId: Long?,
    divisions: List<TeamDivision>,
    initialDivisionId: Long?,
    onToggleOrientation: () -> Unit,
    onSeasonChanged: (Long?) -> Unit = {},
    onConfirmImport: (
        selectedEventIndices: Set<Int>,
        memberMappings: Map<Int, ChouseisanCsvImporter.MemberMapping>,
        seasonId: Long?,
        divisionIds: List<Long>
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedSeasonId by remember(initialSeasonId) { mutableStateOf(initialSeasonId) }
    var selectedDivisionId by remember(initialDivisionId) { mutableStateOf(initialDivisionId) }
    var showMatchedMembers by remember { mutableStateOf(false) }

    val selectedEventIndices = remember(parseResult) {
        mutableStateMapOf<Int, Boolean>().apply {
            parseResult.events.forEach { ev ->
                put(ev.index, ev.selectedByDefault && ev.date.isNotBlank())
            }
        }
    }

    val memberMappings = remember(parseResult) {
        mutableStateMapOf<Int, ChouseisanCsvImporter.MemberMapping>().apply {
            parseResult.members.forEach { m ->
                put(m.index, m.defaultMapping)
            }
        }
    }

    LaunchedEffect(parseResult) {
        selectedEventIndices.clear()
        parseResult.events.forEach { ev ->
            selectedEventIndices[ev.index] = ev.selectedByDefault && ev.date.isNotBlank()
        }
        memberMappings.clear()
        parseResult.members.forEach { m ->
            memberMappings[m.index] = m.defaultMapping
        }
    }

    val playerMap = remember(players) { players.associateBy { it.id } }
    val coachMap = remember(coaches) { coaches.associateBy { it.id } }

    val selectedCount = selectedEventIndices.count { it.value }
    val unmatchedMembers = parseResult.members.filter {
        val current = memberMappings[it.index] ?: it.defaultMapping
        current is ChouseisanCsvImporter.MemberMapping.Skip
    }
    val matchedCount = parseResult.members.size - unmatchedMembers.size

    AppFormBottomSheet(
        title = "調整さんCSVインポート",
        subtitle = parseResult.eventTitle.takeIf { it.isNotBlank() },
        onDismiss = onDismiss,
        confirmText = "取り込む（${selectedCount}件）",
        confirmEnabled = selectedCount > 0 && parseResult.members.isNotEmpty(),
        onConfirm = {
            val selected = selectedEventIndices.filterValues { it }.keys
            val divs = selectedDivisionId?.let { listOf(it) } ?: emptyList()
            onConfirmImport(selected, memberMappings.toMap(), selectedSeasonId, divs)
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
                    // 解析サマリー＆縦横切替
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FlowRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            NeutralTag(text = parseResult.detectedEncoding)
                            NeutralTag(
                                text = if (parseResult.isTransposed) "行=メンバー / 列=日程" else "行=日程 / 列=メンバー"
                            )
                            NeutralTag(text = "候補 ${parseResult.events.size}件")
                            NeutralTag(text = "○/△=参加")
                            NeutralTag(text = "△はコメント追記")
                        }
                        Spacer(Modifier.width(AppSpacing.xs))
                        OutlinedButton(
                            onClick = onToggleOrientation,
                            modifier = Modifier.heightIn(min = 34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SwapHoriz,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("縦横切替", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    if (parseResult.warnings.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(AppSpacing.sm),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                parseResult.warnings.forEach { warn ->
                                    Text(
                                        text = warn,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }
                    }

                    // 取り込み先シーズン・部門
                    if (seasons.isNotEmpty()) {
                        SectionLabel(title = "取り込み先シーズン")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            seasons.forEach { season ->
                                FilterChip(
                                    selected = selectedSeasonId == season.id,
                                    onClick = {
                                        selectedSeasonId = season.id
                                        onSeasonChanged(season.id)
                                    },
                                    label = { Text(season.name, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.height(30.dp)
                                )
                            }
                        }
                    }

                    if (divisions.isNotEmpty()) {
                        SectionLabel(title = "対象部門（新規作成時）")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            FilterChip(
                                selected = selectedDivisionId == null,
                                onClick = { selectedDivisionId = null },
                                label = { Text("チーム全体", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.height(30.dp)
                            )
                            divisions.forEach { div ->
                                FilterChip(
                                    selected = selectedDivisionId == div.id,
                                    onClick = { selectedDivisionId = div.id },
                                    label = { Text(div.name, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.height(30.dp)
                                )
                            }
                        }
                    }

                    // 日程・項目一覧
                    SectionLabel(
                        title = "取り込む日程（選択 $selectedCount / ${parseResult.events.size}件）",
                        trailing = {
                            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                                TextButton(
                                    onClick = {
                                        parseResult.events.forEach { ev ->
                                            selectedEventIndices[ev.index] = ev.selectedByDefault && ev.date.isNotBlank()
                                        }
                                    }
                                ) {
                                    Text("出欠のみ", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    )

                    if (parseResult.events.isEmpty()) {
                        Text(
                            text = "取り込める日程行が見つかりません。縦横切替をお試しください。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                parseResult.events.forEachIndexed { idx, ev ->
                                    if (idx > 0) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    }
                                    val checked = selectedEventIndices[ev.index] == true
                                    val canSelect = ev.date.isNotBlank()
                                    val presentCount = ev.statusesByColumn.count { it == AttendanceStatus.PRESENT }
                                    val absentCount = ev.statusesByColumn.count { it == AttendanceStatus.ABSENT }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = canSelect) {
                                                selectedEventIndices[ev.index] = !checked
                                            }
                                            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            enabled = canSelect,
                                            onCheckedChange = { selectedEventIndices[ev.index] = it }
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = ev.rawLabel,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (ev.selectedByDefault) FontWeight.Medium else FontWeight.Normal,
                                                color = if (canSelect) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = if (ev.date.isNotBlank()) "${ev.date} ${ev.title}" else "日付不明（対象外）",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                Text(
                                                    text = "○$presentCount ×$absentCount",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(AppSpacing.xs))
                                        if (canSelect) {
                                            NeutralTag(
                                                text = if (ev.matchedExistingRecordId != null) "上書き" else "新規",
                                                accent = ev.matchedExistingRecordId == null
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // メンバー名寄せ確認
                    SectionLabel(
                        title = "メンバー紐づけ（一致 $matchedCount / ${parseResult.members.size}名）",
                        trailing = {
                            if (parseResult.members.isNotEmpty()) {
                                TextButton(onClick = { showMatchedMembers = !showMatchedMembers }) {
                                    Text(
                                        text = if (showMatchedMembers) "未一致のみ" else "全員表示",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                    Icon(
                                        imageVector = if (showMatchedMembers) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    )

                    val visibleMembers = if (showMatchedMembers || unmatchedMembers.isEmpty()) {
                        parseResult.members
                    } else {
                        unmatchedMembers
                    }

                    if (parseResult.members.isEmpty()) {
                        Text(
                            text = "メンバーが検出されませんでした。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        if (!showMatchedMembers && unmatchedMembers.isEmpty()) {
                            Text(
                                text = "全員（${parseResult.members.size}名）が自動一致しました。変更が必要な場合は「全員表示」から調整できます。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    visibleMembers.forEachIndexed { idx, member ->
                                        if (idx > 0) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        }
                                        val currentMapping = memberMappings[member.index] ?: member.defaultMapping
                                        MemberMappingRow(
                                            member = member,
                                            currentMapping = currentMapping,
                                            players = players,
                                            coaches = coaches,
                                            playerMap = playerMap,
                                            coachMap = coachMap,
                                            onSelectMapping = { updated ->
                                                memberMappings[member.index] = updated
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
        }
    }
}

@Composable
private fun MemberMappingRow(
    member: ChouseisanCsvImporter.ParsedMemberColumn,
    currentMapping: ChouseisanCsvImporter.MemberMapping,
    players: List<Player>,
    coaches: List<Coach>,
    playerMap: Map<Long, Player>,
    coachMap: Map<Long, Coach>,
    onSelectMapping: (ChouseisanCsvImporter.MemberMapping) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    val targetLabel = when (currentMapping) {
        is ChouseisanCsvImporter.MemberMapping.PlayerTarget -> {
            val p = playerMap[currentMapping.playerId]
            if (p != null) "選手: ${p.name}" else "選手 (ID:${currentMapping.playerId})"
        }
        is ChouseisanCsvImporter.MemberMapping.CoachTarget -> {
            val c = coachMap[currentMapping.coachId]
            if (c != null) "指導者: ${c.name}" else "指導者 (ID:${currentMapping.coachId})"
        }
        is ChouseisanCsvImporter.MemberMapping.GuestTarget -> "体験: ${currentMapping.guestName}"
        ChouseisanCsvImporter.MemberMapping.Skip -> "スキップ（未一致）"
    }

    val isUnmatched = currentMapping is ChouseisanCsvImporter.MemberMapping.Skip

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = member.rawName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (member.parsedGradeHint != null ||
                (member.confidence == ChouseisanCsvImporter.MatchConfidence.SAVED_ALIAS && currentMapping == member.defaultMapping)
            ) {
                val hintParts = buildList {
                    if (member.confidence == ChouseisanCsvImporter.MatchConfidence.SAVED_ALIAS &&
                        currentMapping == member.defaultMapping
                    ) {
                        add("記憶済み")
                    }
                    if (member.parsedGradeHint != null) {
                        add("学年推定: ${member.parsedGradeHint} / 名前: ${member.parsedNamePart}")
                    }
                }
                Text(
                    text = hintParts.joinToString(" ・ "),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (member.confidence == ChouseisanCsvImporter.MatchConfidence.SAVED_ALIAS &&
                        currentMapping == member.defaultMapping
                    ) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.width(AppSpacing.sm))

        Box {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.height(34.dp)
            ) {
                Text(
                    text = targetLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isUnmatched) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = Icons.Outlined.ExpandMore,
                    contentDescription = "紐づけを変更",
                    modifier = Modifier.size(16.dp)
                )
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.heightIn(max = 320.dp)
            ) {
                DropdownMenuItem(
                    text = { Text("スキップ（取り込まない）") },
                    onClick = {
                        onSelectMapping(ChouseisanCsvImporter.MemberMapping.Skip)
                        expanded = false
                    }
                )
                DropdownMenuItem(
                    text = { Text("体験選手として登録（${member.parsedNamePart}）") },
                    onClick = {
                        onSelectMapping(ChouseisanCsvImporter.MemberMapping.GuestTarget(member.parsedNamePart))
                        expanded = false
                    }
                )
                if (players.isNotEmpty()) {
                    HorizontalDivider()
                    players.forEach { p ->
                        val prefix = if (p.hasUniformNumber) "#${p.defaultUniformNumber} " else ""
                        val suffix = if (p.grade.isNotBlank()) " (${p.grade})" else ""
                        DropdownMenuItem(
                            text = { Text("選手: $prefix${p.name}$suffix") },
                            onClick = {
                                onSelectMapping(ChouseisanCsvImporter.MemberMapping.PlayerTarget(p.id))
                                expanded = false
                            }
                        )
                    }
                }
                if (coaches.isNotEmpty()) {
                    HorizontalDivider()
                    coaches.forEach { c ->
                        val suffix = if (c.role.isNotBlank()) " (${c.role})" else ""
                        DropdownMenuItem(
                            text = { Text("指導者: ${c.name}$suffix") },
                            onClick = {
                                onSelectMapping(ChouseisanCsvImporter.MemberMapping.CoachTarget(c.id))
                                expanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ChouseisanImportDialogPreview() {
    BaseballScoreSheetTheme {
        val samplePlayers = listOf(
            Player(1L, 1L, "山田 太郎", "やまだ たろう", 10, "右投右打", grade = "6年"),
            Player(2L, 1L, "佐藤 次郎", "さとう じろう", 1, "右投左打", grade = "5年")
        )
        val sampleCoaches = listOf(
            Coach(1L, 1L, "高橋 監督", role = "監督")
        )
        val sampleParseResult = ChouseisanCsvImporter.ParseResult(
            detectedEncoding = "Shift_JIS",
            isTransposed = false,
            eventTitle = "11月出欠",
            events = listOf(
                ChouseisanCsvImporter.ParsedEventRow(
                    index = 0,
                    rawLabel = "11/28(土) 出欠",
                    date = "2026-11-28",
                    title = "出欠",
                    hasExplicitDate = true,
                    selectedByDefault = true,
                    statusesByColumn = listOf(AttendanceStatus.PRESENT, AttendanceStatus.ABSENT)
                ),
                ChouseisanCsvImporter.ParsedEventRow(
                    index = 1,
                    rawLabel = "お手伝い(9:00〜11:00)",
                    date = "2026-11-28",
                    title = "お手伝い(9:00〜11:00)",
                    hasExplicitDate = false,
                    selectedByDefault = false,
                    statusesByColumn = listOf(AttendanceStatus.UNDECIDED, AttendanceStatus.PRESENT)
                )
            ),
            members = listOf(
                ChouseisanCsvImporter.ParsedMemberColumn(
                    index = 0,
                    rawName = "6年_山田太郎",
                    parsedGradeHint = "6年",
                    parsedNamePart = "山田太郎",
                    defaultMapping = ChouseisanCsvImporter.MemberMapping.PlayerTarget(1L),
                    confidence = ChouseisanCsvImporter.MatchConfidence.EXACT_PLAYER
                ),
                ChouseisanCsvImporter.ParsedMemberColumn(
                    index = 1,
                    rawName = "5年_田中",
                    parsedGradeHint = "5年",
                    parsedNamePart = "田中",
                    defaultMapping = ChouseisanCsvImporter.MemberMapping.Skip,
                    confidence = ChouseisanCsvImporter.MatchConfidence.UNMATCHED
                )
            )
        )
        ChouseisanImportDialog(
            parseResult = sampleParseResult,
            players = samplePlayers,
            coaches = sampleCoaches,
            seasons = listOf(TeamSeason(1L, 1L, "2026年度", 2026, isCurrent = true)),
            initialSeasonId = 1L,
            divisions = listOf(TeamDivision(10L, 1L, "Aチーム", "A")),
            initialDivisionId = null,
            onToggleOrientation = {},
            onConfirmImport = { _, _, _, _ -> },
            onDismiss = {}
        )
    }
}
