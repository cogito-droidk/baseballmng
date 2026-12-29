package com.example.baseballscoresheet.ui.practice

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.example.baseballscoresheet.ui.icons.outlined.ExpandLess
import com.example.baseballscoresheet.ui.icons.outlined.ExpandMore
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticeItem
import com.example.baseballscoresheet.data.PracticeItemType
import com.example.baseballscoresheet.data.RotationGroup
import com.example.baseballscoresheet.data.RotationStation
import com.example.baseballscoresheet.data.RotationStationTemplate
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import java.util.UUID

/**
 * ローテーションメニューの作成・編集用フルスクリーンダイアログ。
 * 「基本・時間」「メニュー・コーチ」「班分け」の3タブに分離して視認性と操作性を高めている。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RotationEditDialog(
    initialItem: PracticeItem?,
    availableCoaches: List<String>,
    availablePlayers: List<Player>,
    allTeamPlayers: List<Player>,
    guestPlayerNames: List<String> = emptyList(),
    otherGroupSources: List<PracticeItem> = emptyList(),
    stationTemplates: List<RotationStationTemplate> = emptyList(),
    onSaveStationTemplate: (RotationStationTemplate) -> Unit = {},
    onDeleteStationTemplate: (Long) -> Unit = {},
    onResetStationTemplates: () -> Unit = {},
    onDismiss: () -> Unit,
    onConfirm: (PracticeItem) -> Unit
) {
    val context = LocalContext.current
    val targetPlayers = remember(availablePlayers, allTeamPlayers) {
        (if (availablePlayers.isNotEmpty()) availablePlayers else allTeamPlayers).sortedByGradeAndNumber()
    }
    val latestRotationSource = remember(otherGroupSources) {
        otherGroupSources.lastOrNull { it.type == PracticeItemType.ROTATION }
    }

    var title by remember { mutableStateOf(initialItem?.title ?: "打撃・走塁ローテーション") }
    var category by remember { mutableStateOf(initialItem?.category ?: "攻撃") }
    var durationMinutes by remember { mutableStateOf(initialItem?.durationMinutes?.toString() ?: "5") }
    var restBetweenRoundsMinutes by remember { mutableIntStateOf(initialItem?.restBetweenRoundsMinutes ?: 2) }
    var groupCount by remember {
        mutableIntStateOf(
            initialItem?.groups?.size?.coerceIn(1, 8)
                ?: latestRotationSource?.groups?.size?.coerceIn(1, 8)
                ?: 4
        )
    }
    var rounds by remember { mutableIntStateOf((initialItem?.rounds ?: groupCount).coerceIn(1, 8)) }
    var linkRoundsToGroups by remember { mutableStateOf(initialItem == null || initialItem.rounds == groupCount) }

    // 0: 基本・時間, 1: メニュー・コーチ, 2: 班分け
    var activeTabIndex by remember { mutableIntStateOf(0) }

    // テンプレート選択ダイアログ対象ステーションindex
    var templatePickerTargetIndex by remember { mutableStateOf<Int?>(null) }
    // 他ローテーションからの班分けコピー元選択ダイアログ
    var showCopyGroupDialog by remember { mutableStateOf(false) }
    // ステーションタブ / 班タブの選択index
    var selectedStationIndex by remember { mutableIntStateOf(0) }
    var selectedGroupIndex by remember { mutableIntStateOf(0) }
    // 班分けタブでの「他班に割当済みの選手を隠す」フィルタ（デフォルトON）
    var hideOtherGroupPlayers by remember { mutableStateOf(true) }
    // STごとの「説明・ポイント」折りたたみ状態
    val expandedDescriptionStationIds = remember { mutableStateMapOf<String, Boolean>() }

    // ステーションステート
    val stations = remember {
        mutableStateListOf<RotationStation>().apply {
            if (initialItem != null && initialItem.stations.isNotEmpty()) {
                addAll(initialItem.stations)
            } else {
                val attackDefaults = stationTemplates.filter { it.category == "攻撃" }
                (0 until groupCount).forEach { idx ->
                    val tpl = attackDefaults.getOrNull(idx)
                    val coach = availableCoaches.getOrNull(idx) ?: ""
                    add(
                        RotationStation(
                            id = UUID.randomUUID().toString(),
                            title = tpl?.title ?: when (idx + 1) {
                                1 -> "トスバッティング"
                                2 -> "ティースタンド打撃"
                                3 -> "バント・走塁練習"
                                4 -> "体幹・素振り"
                                5 -> "守備基本"
                                6 -> "ピッチング・捕手"
                                else -> "メニュー${idx + 1}"
                            },
                            coachName = coach,
                            coachNames = listOfNotNull(coach.ifBlank { null }),
                            location = tpl?.location ?: "",
                            description = tpl?.description ?: ""
                        )
                    )
                }
            }
        }
    }

    // 班分けステート（新規作成時は直前のローテーションの班分けを引き継ぎ可能）
    val groups = remember {
        mutableStateListOf<RotationGroup>().apply {
            if (initialItem != null && initialItem.groups.isNotEmpty()) {
                addAll(initialItem.groups)
            } else if (latestRotationSource != null && latestRotationSource.groups.size == groupCount) {
                addAll(copyRotationGroups(latestRotationSource.groups))
            } else {
                addAll(
                    distributePlayersAndGuestsToGroups(
                        players = targetPlayers.filterNot { it.isPreEnrolled() },
                        guestNames = guestPlayerNames,
                        groupCount = groupCount,
                        byGrade = true
                    )
                )
            }
        }
    }

    var refreshKey by remember { mutableIntStateOf(0) }

    // グループ数変更時の同期
    fun updateGroupCount(newCount: Int) {
        val targetCount = newCount.coerceIn(1, 8)
        groupCount = targetCount
        if (linkRoundsToGroups) {
            rounds = targetCount
        }
        while (stations.size < targetCount) {
            val idx = stations.size + 1
            val defaultCoach = availableCoaches.getOrNull(idx - 1) ?: ""
            stations.add(
                RotationStation(
                    id = UUID.randomUUID().toString(),
                    title = when (idx) {
                        1 -> "トス打撃"
                        2 -> "ティー打撃"
                        3 -> "バント/走塁"
                        4 -> "体幹・素振り"
                        5 -> "守備基本"
                        6 -> "ピッチング・捕手"
                        else -> "メニュー$idx"
                    },
                    coachName = defaultCoach,
                    coachNames = listOfNotNull(defaultCoach.ifBlank { null })
                )
            )
        }
        while (stations.size > targetCount) {
            stations.removeAt(stations.lastIndex)
        }

        while (groups.size < targetCount) {
            val gName = "${('A'.code + groups.size).toChar()}班"
            groups.add(RotationGroup(groupName = gName))
        }
        while (groups.size > targetCount) {
            groups.removeAt(groups.lastIndex)
        }
        selectedStationIndex = selectedStationIndex.coerceIn(0, (targetCount - 1).coerceAtLeast(0))
        selectedGroupIndex = selectedGroupIndex.coerceIn(0, (targetCount - 1).coerceAtLeast(0))
        refreshKey++
    }

    // 他ローテーションから班分けをコピー適用
    fun applyGroupsFromSource(source: PracticeItem) {
        val copied = copyRotationGroups(source.groups)
        if (copied.isEmpty()) return
        val newCount = copied.size.coerceIn(1, 8)
        if (newCount != groupCount) {
            updateGroupCount(newCount)
        }
        groups.clear()
        groups.addAll(copied.take(newCount))
        while (groups.size < newCount) {
            groups.add(RotationGroup(groupName = groupLabelForIndex(groups.size)))
        }
        refreshKey++
        Toast.makeText(context, "「${source.title}」の班分けを反映しました", Toast.LENGTH_SHORT).show()
    }

    // 攻撃・守備テンプレートを一括適用
    fun applyCategoryTemplates(targetCat: String) {
        val list = stationTemplates.filter { it.category == targetCat }
        if (list.isEmpty()) {
            Toast.makeText(context, "「$targetCat」のテンプレートがありません", Toast.LENGTH_SHORT).show()
            return
        }
        category = targetCat
        if (title.isBlank() || title.contains("ローテーション")) {
            title = if (targetCat == "守備") "守備ローテーション" else "攻撃・打撃ローテーション"
        }
        for (i in stations.indices) {
            val tpl = list.getOrNull(i) ?: continue
            stations[i] = stations[i].copy(
                title = tpl.title,
                location = tpl.location,
                description = tpl.description
            )
        }
        refreshKey++
        Toast.makeText(context, "${targetCat}テンプレートを各ステーションに適用しました", Toast.LENGTH_SHORT).show()
    }

    // 学年均等バランス自動シャッフル（体験生含む・未入団メンバーは自動配分対象外）
    fun shuffleByGrade() {
        val regularPlayers = targetPlayers.filterNot { it.isPreEnrolled() }
        if ((regularPlayers.isEmpty() && guestPlayerNames.isEmpty()) || groups.isEmpty()) {
            Toast.makeText(context, "対象の選手がいません", Toast.LENGTH_SHORT).show()
            return
        }
        val distributed = distributePlayersAndGuestsToGroups(
            players = regularPlayers,
            guestNames = guestPlayerNames,
            groupCount = groups.size,
            byGrade = true
        )
        groups.clear()
        groups.addAll(distributed)
        refreshKey++
        Toast.makeText(context, "学年均等にシャッフルしました", Toast.LENGTH_SHORT).show()
    }

    // 完全ランダムシャッフル（体験生含む・未入団メンバーは自動配分対象外）
    fun shuffleRandomly() {
        val regularPlayers = targetPlayers.filterNot { it.isPreEnrolled() }
        if ((regularPlayers.isEmpty() && guestPlayerNames.isEmpty()) || groups.isEmpty()) {
            Toast.makeText(context, "対象の選手がいません", Toast.LENGTH_SHORT).show()
            return
        }
        val distributed = distributePlayersAndGuestsToGroups(
            players = regularPlayers,
            guestNames = guestPlayerNames,
            groupCount = groups.size,
            byGrade = false
        )
        groups.clear()
        groups.addAll(distributed)
        refreshKey++
        Toast.makeText(context, "ランダムにシャッフルしました", Toast.LENGTH_SHORT).show()
    }

    val dur = (durationMinutes.toIntOrNull() ?: 5).coerceAtLeast(0)
    val safeRounds = rounds.coerceAtLeast(1)
    val totalDuration = calculateRotationTotalMinutes(dur, restBetweenRoundsMinutes, safeRounds)

    val unassignedCount = calculateRotationUnassignedCount(
        targetPlayers = targetPlayers,
        guestPlayerNames = guestPlayerNames,
        groups = groups
    )

    // 担当コーチをランダムかつ均等に各ステーションへ割り当て
    fun assignCoachesRandomly() {
        val validCoaches = availableCoaches.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (validCoaches.isEmpty()) {
            Toast.makeText(context, "参加コーチが設定されていません", Toast.LENGTH_SHORT).show()
            return
        }
        val distributed = assignCoachesEvenlyRandom(validCoaches, stations.size)
        stations.indices.forEach { idx ->
            val assigned = distributed.getOrElse(idx) { emptyList() }
            stations[idx] = stations[idx].copy(
                coachNames = assigned,
                coachName = assigned.joinToString("・")
            )
        }
        Toast.makeText(context, "担当コーチをランダムに均等配分しました", Toast.LENGTH_SHORT).show()
    }

    val categoryOptions = com.example.baseballscoresheet.data.PracticeCategories.ROTATION_CATEGORIES

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = if (initialItem != null) "ローテーション編集" else "ローテーション作成",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append("${groupCount}箇所・計${totalDuration}分")
                                    if (unassignedCount > 0) {
                                        append("・未割当 ${unassignedCount}名")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (unassignedCount > 0) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "戻る"
                            )
                        }
                    },
                    actions = {
                        Button(
                            onClick = {
                                val baseItem = initialItem ?: PracticeItem(
                                    id = UUID.randomUUID().toString(),
                                    title = ""
                                )
                                val finalItem = baseItem.copy(
                                    type = PracticeItemType.ROTATION,
                                    title = title.trim().ifBlank { "ローテーション練習" },
                                    category = category,
                                    durationMinutes = (durationMinutes.toIntOrNull() ?: 5).coerceAtLeast(0),
                                    rounds = rounds.coerceAtLeast(1),
                                    restBetweenRoundsMinutes = restBetweenRoundsMinutes.coerceAtLeast(0),
                                    stations = stations.toList(),
                                    groups = groups.toList()
                                )
                                onConfirm(finalItem)
                            },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Text(
                                text = if (initialItem != null) "更新" else "決定",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // 3タブ切替ヘッダー
                PrimaryTabRow(
                    selectedTabIndex = activeTabIndex,
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    Tab(
                        selected = activeTabIndex == 0,
                        onClick = { activeTabIndex = 0 },
                        text = {
                            Text(
                                text = "1. 基本・時間",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (activeTabIndex == 0) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1
                            )
                        }
                    )
                    Tab(
                        selected = activeTabIndex == 1,
                        onClick = { activeTabIndex = 1 },
                        text = {
                            Text(
                                text = "2. メニュー",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (activeTabIndex == 1) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1
                            )
                        }
                    )
                    Tab(
                        selected = activeTabIndex == 2,
                        onClick = { activeTabIndex = 2 },
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "3. 班分け",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (activeTabIndex == 2) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1
                                )
                                if (unassignedCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .background(MaterialTheme.colorScheme.secondary, CircleShape)
                                    )
                                }
                            }
                        }
                    )
                }

                // タブコンテンツ
                when (activeTabIndex) {
                    0 -> RotationBasicTimeTab(
                        title = title,
                        onTitleChange = { title = it },
                        category = category,
                        categoryOptions = categoryOptions,
                        onCategoryChange = { category = it },
                        groupCount = groupCount,
                        onGroupCountChange = ::updateGroupCount,
                        durationMinutes = durationMinutes,
                        onDurationMinutesChange = { durationMinutes = it.filter(Char::isDigit) },
                        rounds = rounds,
                        onRoundsChange = { rounds = it.coerceIn(1, 8) },
                        linkRoundsToGroups = linkRoundsToGroups,
                        onLinkRoundsToGroupsChange = { checked ->
                            linkRoundsToGroups = checked
                            if (checked) rounds = groupCount
                        },
                        restBetweenRoundsMinutes = restBetweenRoundsMinutes,
                        onRestBetweenRoundsChange = { restBetweenRoundsMinutes = it },
                        onNextTab = { activeTabIndex = 1 }
                    )

                    1 -> RotationStationsTab(
                        stations = stations,
                        selectedStationIndex = selectedStationIndex,
                        onSelectStation = { selectedStationIndex = it },
                        category = category,
                        availableCoaches = availableCoaches,
                        stationTemplates = stationTemplates,
                        expandedDescriptionStationIds = expandedDescriptionStationIds,
                        onApplyCategoryTemplates = ::applyCategoryTemplates,
                        onAssignCoachesRandomly = ::assignCoachesRandomly,
                        onOpenTemplatePicker = { templatePickerTargetIndex = it },
                        onSaveStationTemplate = onSaveStationTemplate,
                        onUpdateStation = { idx, updated -> stations[idx] = updated },
                        onNextTab = { activeTabIndex = 2 }
                    )

                    2 -> RotationGroupsTab(
                        refreshKey = refreshKey,
                        stations = stations,
                        groups = groups,
                        targetPlayers = targetPlayers,
                        guestPlayerNames = guestPlayerNames,
                        selectedGroupIndex = selectedGroupIndex,
                        onSelectGroup = { selectedGroupIndex = it },
                        hideOtherGroupPlayers = hideOtherGroupPlayers,
                        onToggleHideOtherGroupPlayers = { hideOtherGroupPlayers = it },
                        unassignedCount = unassignedCount,
                        otherGroupSources = otherGroupSources,
                        onShuffleByGrade = ::shuffleByGrade,
                        onShuffleRandomly = ::shuffleRandomly,
                        onCopyGroupsClick = {
                            if (otherGroupSources.size == 1) {
                                applyGroupsFromSource(otherGroupSources.first())
                            } else {
                                showCopyGroupDialog = true
                            }
                        },
                        onUpdateGroup = { idx, updated ->
                            groups[idx] = updated
                            refreshKey++
                        }
                    )
                }
            }
        }
    }

    // ステーション練習テンプレート選択・管理ダイアログ
    val pickerIdx = templatePickerTargetIndex
    if (pickerIdx != null && pickerIdx in stations.indices) {
        val parsedCats = parsePracticeCategories(category)
        val initialFilter = when {
            parsedCats.size == 1 && parsedCats.first() in STATION_TEMPLATE_FILTER_OPTIONS -> parsedCats.first()
            else -> "すべて"
        }
        StationTemplatePickerDialog(
            templates = stationTemplates,
            initialCategoryFilter = initialFilter,
            onSelect = { tpl ->
                val cur = stations[pickerIdx]
                stations[pickerIdx] = cur.copy(
                    title = tpl.title,
                    location = tpl.location,
                    description = tpl.description
                )
                templatePickerTargetIndex = null
            },
            onSaveTemplate = onSaveStationTemplate,
            onDeleteTemplate = onDeleteStationTemplate,
            onResetDefault = onResetStationTemplates,
            onDismiss = { templatePickerTargetIndex = null }
        )
    }

    // 他のローテーションから班分けをコピーする際の選択ダイアログ
    if (showCopyGroupDialog) {
        AppFormBottomSheet(
            title = "班分けをコピーする元を選択",
            onDismiss = { showCopyGroupDialog = false },
            dismissText = "閉じる"
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                otherGroupSources.forEach { src ->
                    val totalMembers = src.groups.sumOf { it.playerIds.size + it.customPlayerNames.size }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                applyGroupsFromSource(src)
                                showCopyGroupDialog = false
                            },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        )
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = src.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${src.groups.size}班 / 計${totalMembers}名",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 練習計画編集画面のタイムテーブル上で表示するローテーションのコンパクトサマリー。
 * デフォルトでは各ステーションの「班・メニュー名・担当コーチ・人数」を1行ずつ見やすく表示し、
 * タップで各班のメンバー一覧を展開できる。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RotationCompactSummary(
    item: PracticeItem,
    allPlayers: List<Player>,
    modifier: Modifier = Modifier,
    initialExpanded: Boolean = false
) {
    val pairCount = maxOf(item.stations.size, item.groups.size)
    if (pairCount == 0) return

    var isMembersExpanded by remember(item.id) { mutableStateOf(initialExpanded) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // 給水インターバル表示（設定されている場合）
            if (item.restBetweenRoundsMinutes > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "各セット間: ${item.restBetweenRoundsMinutes}分給水",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // 各ステーション・班のコンパクト行
            for (pIdx in 0 until pairCount) {
                val st = item.stations.getOrNull(pIdx)
                val grp = item.groups.getOrNull(pIdx)
                val gName = grp?.groupName?.ifBlank { "${('A'.code + pIdx).toChar()}班" }
                    ?: "${('A'.code + pIdx).toChar()}班"
                val stTitle = st?.title?.ifBlank { "ST${pIdx + 1}" } ?: "ST${pIdx + 1}"
                val stLocation = st?.location?.trim().orEmpty()
                val coaches = st?.getEffectiveCoachNames() ?: emptyList()

                val groupPlayers = (grp?.playerIds?.mapNotNull { pId ->
                    allPlayers.find { it.id == pId }
                } ?: emptyList()).sortedByGradeAndNumber()
                val customNames = grp?.customPlayerNames?.filter { it.isNotBlank() } ?: emptyList()
                val memberCount = groupPlayers.size + customNames.size

                if (pIdx > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // 班バッジ
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = gName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        // メニュー名・場所・コーチ
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stTitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (stLocation.isNotEmpty()) {
                                    Text(
                                        text = "($stLocation)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (coaches.isNotEmpty()) {
                                Text(
                                    text = "担当: ${coaches.joinToString("・")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // 人数バッジ
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "${memberCount}名",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    // 展開時のメンバー一覧
                    AnimatedVisibility(visible = isMembersExpanded) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 4.dp, top = 2.dp, bottom = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            groupPlayers.forEach { p ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    if (p.grade.isNotBlank()) {
                                        GradeIconBadge(
                                            grade = p.grade,
                                            sizeDp = 12
                                        )
                                    }
                                    Text(
                                        text = p.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            customNames.forEach { gPlayer ->
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        text = "体験:$gPlayer",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            if (memberCount == 0) {
                                Text(
                                    text = "メンバー未設定",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // メンバー展開／折りたたみトグル
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isMembersExpanded = !isMembersExpanded }
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isMembersExpanded) "メンバーを閉じる" else "メンバーを表示",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 11.sp
                )
                Icon(
                    imageVector = if (isMembersExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun RotationCompactSummaryPreview() {
    val samplePlayers = listOf(
        Player(id = 1L, teamId = 1L, name = "山田", kana = "やまだ", defaultUniformNumber = 1, throwBat = "右投右打", grade = "6年"),
        Player(id = 2L, teamId = 1L, name = "佐藤", kana = "さとう", defaultUniformNumber = 2, throwBat = "右投左打", grade = "5年"),
        Player(id = 3L, teamId = 1L, name = "鈴木", kana = "すずき", defaultUniformNumber = 3, throwBat = "左投左打", grade = "6年"),
        Player(id = 4L, teamId = 1L, name = "高橋", kana = "たかはし", defaultUniformNumber = 4, throwBat = "右投右打", grade = "4年")
    )
    val sampleItem = PracticeItem(
        id = "preview-1",
        type = PracticeItemType.ROTATION,
        title = "打撃・走塁ローテーション",
        category = "攻撃",
        durationMinutes = 5,
        rounds = 2,
        restBetweenRoundsMinutes = 2,
        stations = listOf(
            RotationStation(id = "s1", title = "トスバッティング", coachName = "田中コーチ", location = "一塁側", coachNames = listOf("田中コーチ")),
            RotationStation(id = "s2", title = "ティースタンド打撃", coachName = "伊藤コーチ", location = "外野", coachNames = listOf("伊藤コーチ"))
        ),
        groups = listOf(
            RotationGroup("A班", listOf(1L, 2L)),
            RotationGroup("B班", listOf(3L, 4L), listOf("体験たろう"))
        )
    )
    BaseballScoreSheetTheme {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            RotationCompactSummary(item = sampleItem, allPlayers = samplePlayers, initialExpanded = false)
            RotationCompactSummary(item = sampleItem, allPlayers = samplePlayers, initialExpanded = true)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun RotationEditDialogPreview() {
    val samplePlayers = listOf(
        Player(id = 1L, teamId = 1L, name = "山田", kana = "やまだ", defaultUniformNumber = 1, throwBat = "右投右打", grade = "6年"),
        Player(id = 2L, teamId = 1L, name = "佐藤", kana = "さとう", defaultUniformNumber = 2, throwBat = "右投左打", grade = "5年")
    )
    BaseballScoreSheetTheme {
        RotationEditDialog(
            initialItem = null,
            availableCoaches = listOf("田中コーチ", "伊藤コーチ"),
            availablePlayers = samplePlayers,
            allTeamPlayers = samplePlayers,
            onDismiss = {},
            onConfirm = {}
        )
    }
}
