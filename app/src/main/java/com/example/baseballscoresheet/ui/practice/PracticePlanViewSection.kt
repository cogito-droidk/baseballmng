package com.example.baseballscoresheet.ui.practice

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticeItem
import com.example.baseballscoresheet.data.PracticeItemType
import com.example.baseballscoresheet.data.RotationGroup
import com.example.baseballscoresheet.data.RotationStation
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.data.TeamDivision
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.ui.components.DivisionTagBadge
import com.example.baseballscoresheet.ui.components.EmptyStateView
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.icons.outlined.Schedule

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PracticePlanViewTopBar(
    practiceFontScale: Float,
    showFontSizeMenu: Boolean,
    onShowFontSizeMenuChange: (Boolean) -> Unit,
    onSelectFontScale: (Float) -> Unit,
    onBackClick: () -> Unit,
    onShareClick: () -> Unit,
    onSwitchToEditClick: () -> Unit
) {
    TopAppBar(
        title = { Text("練習計画") },
        navigationIcon = {
            IconButton(onClick = onBackClick) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "戻る")
            }
        },
        actions = {
            Box {
                TextButton(
                    onClick = { onShowFontSizeMenuChange(true) },
                    contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = AppSpacing.xs)
                ) {
                    Text(
                        text = when {
                            practiceFontScale >= 1.25f -> "Aa大"
                            practiceFontScale >= 1.1f -> "Aa中"
                            else -> "Aa"
                        },
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                DropdownMenu(
                    expanded = showFontSizeMenu,
                    onDismissRequest = { onShowFontSizeMenuChange(false) }
                ) {
                    listOf(
                        1.0f to "文字サイズ: 標準 (100%)",
                        1.15f to "文字サイズ: やや大 (115%)",
                        1.3f to "文字サイズ: 大 (130%)"
                    ).forEach { (scale, label) ->
                        val selected = kotlin.math.abs(practiceFontScale - scale) < 0.05f
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (selected) "選択中: $label" else label,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            onClick = { onSelectFontScale(scale) }
                        )
                    }
                }
            }
            IconButton(onClick = onShareClick) {
                Icon(Icons.Outlined.Share, contentDescription = "練習メニュー画像を共有")
            }
            IconButton(onClick = onSwitchToEditClick) {
                Icon(Icons.Outlined.Edit, contentDescription = "編集モードに切り替え")
            }
        }
    )
}

@Composable
internal fun PracticePlanViewBody(
    planId: Long,
    date: String,
    title: String,
    startTime: String,
    endTime: String,
    location: String,
    notes: String,
    isCancelled: Boolean,
    teamDivisions: List<TeamDivision>,
    selectedDivisionIds: List<Long>,
    participatingCoaches: List<String>,
    participatingPlayerIds: List<Long>,
    guestPlayerNames: List<String>,
    coachAttendances: Map<String, String>,
    playerAttendances: Map<Long, String>,
    allPlayers: List<Player>,
    items: List<PracticeItem>,
    itemTimes: List<Pair<String, String>>,
    itemPeriods: List<PracticeSessionPeriod>,
    morningCount: Int,
    afternoonCount: Int,
    hasBothPeriods: Boolean,
    effectivePeriodFilter: Int,
    onSelectPeriodFilter: (Int) -> Unit,
    onShareClick: () -> Unit,
    activeStatus: ActivePracticeItemStatus?,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    var hasAutoScrolled by rememberSaveable(planId) { mutableStateOf(false) }

    val displayedItems = items.mapIndexed { idx, item -> idx to item }.filter { (idx, _) ->
        val p = itemPeriods.getOrElse(idx) { PracticeSessionPeriod.MORNING }
        when (effectivePeriodFilter) {
            1 -> p == PracticeSessionPeriod.MORNING || p == PracticeSessionPeriod.LUNCH
            2 -> p == PracticeSessionPeriod.AFTERNOON
            else -> true
        }
    }

    // 閲覧モード初期表示時に、現在実施中の項目が含まれていれば自動スクロールする
    LaunchedEffect(activeStatus?.itemIndex, displayedItems.size, effectivePeriodFilter) {
        if (!hasAutoScrolled && activeStatus != null) {
            val targetPos = displayedItems.indexOfFirst { (origIdx, _) -> origIdx == activeStatus.itemIndex }
            if (targetPos >= 0) {
                // LazyColumn 先頭の固定アイテム数（基本情報サマリ + タイムテーブルヘッダー = 2）
                val headerItemCount = 2
                listState.animateScrollToItem(index = headerItemCount + targetPos)
                hasAutoScrolled = true
            } else if (hasBothPeriods && effectivePeriodFilter != 0) {
                // 実施中項目が別時間帯タブにある場合は「すべて」に切り替えてスクロールできるようにする
                onSelectPeriodFilter(0)
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = AppSpacing.md,
            end = AppSpacing.md,
            top = AppSpacing.sm,
            bottom = AppSpacing.xxl
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        item(key = "view_basic_summary") {
            PracticePlanViewBasicSummaryCard(
                date = date,
                title = title,
                startTime = startTime,
                endTime = endTime,
                location = location,
                notes = notes,
                isCancelled = isCancelled,
                teamDivisions = teamDivisions,
                selectedDivisionIds = selectedDivisionIds,
                participatingCoaches = participatingCoaches,
                participatingPlayerIds = participatingPlayerIds,
                guestPlayerNames = guestPlayerNames,
                playerAttendances = playerAttendances,
                allPlayers = allPlayers,
                activeStatus = activeStatus,
                activeItemTitle = activeStatus?.itemIndex?.let { items.getOrNull(it)?.title }
            )
        }

        item(key = "view_timetable_header") {
            PracticeTimetableHeader(
                totalCount = items.size,
                morningCount = morningCount,
                afternoonCount = afternoonCount,
                hasBothPeriods = hasBothPeriods,
                effectivePeriodFilter = effectivePeriodFilter,
                onSelectPeriodFilter = onSelectPeriodFilter,
                onShareClick = onShareClick
            )
        }

        if (displayedItems.isEmpty()) {
            item(key = "view_empty") {
                FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                    EmptyStateView(
                        icon = Icons.Outlined.Schedule,
                        title = "メニューが登録されていません",
                        description = "右上の編集ボタンから練習メニューを追加できます。"
                    )
                }
            }
        } else {
            itemsIndexed(
                items = displayedItems,
                key = { _, (origIdx, item) -> "${origIdx}_${item.id}" }
            ) { _, (origIndex, item) ->
                val (itemStart, itemEnd) = itemTimes.getOrElse(origIndex) { "" to "" }
                val period = itemPeriods.getOrElse(origIndex) { PracticeSessionPeriod.MORNING }
                val prevPeriod = if (origIndex > 0) itemPeriods.getOrNull(origIndex - 1) else null
                val showPeriodHeader =
                    effectivePeriodFilter == 0 && period != PracticeSessionPeriod.LUNCH && period != prevPeriod
                val isActive = activeStatus?.itemIndex == origIndex

                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    if (showPeriodHeader) {
                        PracticePeriodSectionBanner(period = period, isDark = isDark)
                    }
                    PracticePlanViewItemCard(
                        item = item,
                        itemStart = itemStart,
                        itemEnd = itemEnd,
                        isActive = isActive,
                        remainingMinutes = if (isActive) activeStatus.remainingMinutes else null,
                        isDark = isDark,
                        allPlayers = allPlayers,
                        coachAttendances = coachAttendances,
                        playerAttendances = playerAttendances
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PracticePlanViewBasicSummaryCard(
    date: String,
    title: String,
    startTime: String,
    endTime: String,
    location: String,
    notes: String,
    isCancelled: Boolean,
    teamDivisions: List<TeamDivision>,
    selectedDivisionIds: List<Long>,
    participatingCoaches: List<String>,
    participatingPlayerIds: List<Long>,
    guestPlayerNames: List<String>,
    playerAttendances: Map<Long, String>,
    allPlayers: List<Player>,
    activeStatus: ActivePracticeItemStatus?,
    activeItemTitle: String?
) {
    val regularPlayerCount = filterRegularParticipatingPlayerIds(participatingPlayerIds, allPlayers).size
    val trialSummary = buildTrialAndPreEnrolledSummary(
        participatingPlayerIds = participatingPlayerIds,
        allPlayers = allPlayers,
        guestPlayerNames = guestPlayerNames,
        playerAttendances = playerAttendances
    )
    val divisionLabels = SeasonLogic.resolveDivisionNames(selectedDivisionIds, teamDivisions, useShortName = true)

    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                NeutralTag(text = date, accent = !isCancelled)
                NeutralTag(text = "$startTime 〜 $endTime")
                divisionLabels.forEach { label ->
                    DivisionTagBadge(label = label)
                }
                if (isCancelled) {
                    NeutralTag(text = "中止")
                }
            }

            Text(
                text = title.ifBlank { "無題の練習計画" },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (activeStatus != null && !activeItemTitle.isNullOrBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "現在実施中: $activeItemTitle",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Text(
                            text = "残り ${activeStatus.remainingMinutes}分",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                if (location.isNotBlank()) {
                    Text(
                        text = "場所: $location",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val participantParts = buildList {
                    add("選手 ${regularPlayerCount}名")
                    if (participatingCoaches.isNotEmpty()) {
                        add("指導者 ${participatingCoaches.size}名（${participatingCoaches.joinToString("・")}）")
                    }
                }
                Text(
                    text = participantParts.joinToString(" / "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (trialSummary != null) {
                    Text(
                        text = "${trialSummary.label} (${trialSummary.count}名): ${trialSummary.names.joinToString("・")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (notes.isNotBlank()) {
                    Text(
                        text = notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PracticePlanViewItemCard(
    item: PracticeItem,
    itemStart: String,
    itemEnd: String,
    isActive: Boolean,
    remainingMinutes: Int?,
    isDark: Boolean,
    allPlayers: List<Player>,
    coachAttendances: Map<String, String>,
    playerAttendances: Map<Long, String>
) {
    val isRotation = item.type == PracticeItemType.ROTATION
    val isTwoTeam = item.type == PracticeItemType.TWO_TEAM
    val isBreak = isBreakCategory(item.category) && item.type == PracticeItemType.GENERAL

    val containerColor = when {
        isActive -> MaterialTheme.colorScheme.primaryContainer
        isBreak -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val borderStroke = if (isActive) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }
    val primaryTextColor = if (isActive) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val secondaryTextColor = if (isActive) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = borderStroke,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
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
                    NeutralTag(
                        text = "$itemStart 〜 $itemEnd",
                        accent = isActive
                    )
                    parsePracticeCategories(item.category).forEach { cat ->
                        NeutralTag(text = cat)
                    }
                    val restStr = if (isRotation && item.restBetweenRoundsMinutes > 0) {
                        " (+給水${item.restBetweenRoundsMinutes}分)"
                    } else {
                        ""
                    }
                    val durationLabel = if (isRotation) {
                        "${item.durationMinutes}分$restStr × ${item.rounds}セット"
                    } else {
                        "${item.durationMinutes}分"
                    }
                    Text(
                        text = durationLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryTextColor,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }

                if (isActive && remainingMinutes != null) {
                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = "実施中・残り ${remainingMinutes}分",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs)
                        )
                    }
                }
            }

            Text(
                text = when {
                    isRotation -> "[ローテ] ${item.title}"
                    isTwoTeam -> "[2班分け] ${item.title}"
                    else -> item.title
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = primaryTextColor
            )

            if (isRotation) {
                Spacer(modifier = Modifier.height(AppSpacing.xs))
                RotationCompactSummary(
                    item = item,
                    allPlayers = allPlayers
                )
            } else if (isTwoTeam) {
                Spacer(modifier = Modifier.height(AppSpacing.xs))
                TwoTeamGroupSummary(
                    item = item,
                    allPlayers = allPlayers,
                    coachAttendances = coachAttendances,
                    playerAttendances = playerAttendances,
                    useDarkTheme = isDark
                )
            } else {
                val details = listOfNotNull(
                    if (item.coachName.isNotBlank()) "担当: ${item.coachName}" else null,
                    if (item.location.isNotBlank()) "場所: ${item.location}" else null,
                    if (item.notes.isNotBlank()) item.notes else null
                )
                if (details.isNotEmpty()) {
                    Text(
                        text = details.joinToString("  |  "),
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryTextColor
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PracticePlanViewSectionPreview() {
    val samplePlayers = listOf(
        Player(id = 1L, teamId = 1L, name = "山田", kana = "やまだ", defaultUniformNumber = 1, throwBat = "右投右打", grade = "6年"),
        Player(id = 2L, teamId = 1L, name = "佐藤", kana = "さとう", defaultUniformNumber = 2, throwBat = "右投左打", grade = "5年")
    )
    val sampleItems = listOf(
        PracticeItem(
            id = "1",
            type = PracticeItemType.GENERAL,
            title = "ウォーミングアップ・体操",
            category = "全体",
            durationMinutes = 20,
            coachName = "田中コーチ",
            location = "グラウンド全体",
            notes = "ランニングと動的ストレッチ"
        ),
        PracticeItem(
            id = "2",
            type = PracticeItemType.ROTATION,
            title = "打撃・走塁ローテーション",
            category = "攻撃・走塁",
            durationMinutes = 10,
            rounds = 2,
            restBetweenRoundsMinutes = 2,
            stations = listOf(
                RotationStation("s1", "トス打撃", "田中コーチ", "一塁側"),
                RotationStation("s2", "走塁練習", "鈴木コーチ", "塁間")
            ),
            groups = listOf(
                RotationGroup("A班", listOf(1L)),
                RotationGroup("B班", listOf(2L))
            )
        )
    )
    BaseballScoreSheetTheme {
        Column(
            modifier = Modifier.padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            PracticePlanViewBasicSummaryCard(
                date = "2026-12-13",
                title = "日曜午前練習",
                startTime = "09:00",
                endTime = "12:00",
                location = "第一グラウンド",
                notes = "水分補給をこまめに行う",
                isCancelled = false,
                teamDivisions = emptyList(),
                selectedDivisionIds = emptyList(),
                participatingCoaches = listOf("田中コーチ", "鈴木コーチ"),
                participatingPlayerIds = listOf(1L, 2L),
                guestPlayerNames = emptyList(),
                playerAttendances = emptyMap(),
                allPlayers = samplePlayers,
                activeStatus = ActivePracticeItemStatus(itemIndex = 1, remainingMinutes = 14),
                activeItemTitle = "打撃・走塁ローテーション"
            )
            PracticePlanViewItemCard(
                item = sampleItems[0],
                itemStart = "09:00",
                itemEnd = "09:20",
                isActive = false,
                remainingMinutes = null,
                isDark = false,
                allPlayers = samplePlayers,
                coachAttendances = emptyMap(),
                playerAttendances = emptyMap()
            )
            PracticePlanViewItemCard(
                item = sampleItems[1],
                itemStart = "09:20",
                itemEnd = "09:44",
                isActive = true,
                remainingMinutes = 14,
                isDark = false,
                allPlayers = samplePlayers,
                coachAttendances = emptyMap(),
                playerAttendances = emptyMap()
            )
        }
    }
}
