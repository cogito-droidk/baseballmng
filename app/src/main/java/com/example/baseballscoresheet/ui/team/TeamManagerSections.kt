package com.example.baseballscoresheet.ui.team

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import com.example.baseballscoresheet.ui.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import com.example.baseballscoresheet.ui.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import com.example.baseballscoresheet.ui.icons.outlined.ExpandLess
import com.example.baseballscoresheet.ui.icons.outlined.ExpandMore
import com.example.baseballscoresheet.ui.icons.outlined.Groups
import com.example.baseballscoresheet.ui.icons.outlined.PersonOutline
import com.example.baseballscoresheet.ui.icons.outlined.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.Coach
import com.example.baseballscoresheet.data.GradeCountItem
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamDivision
import com.example.baseballscoresheet.data.TeamSeason
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.theme.gradeDistributionColor
import com.example.baseballscoresheet.ui.components.DivisionFilterBar
import com.example.baseballscoresheet.ui.components.EmptyStateView
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TeamManagerTopBar(
    isDivisionSelectionMode: Boolean,
    selectedPlayerCount: Int,
    hasVisibleSelectablePlayers: Boolean,
    allVisibleSelected: Boolean,
    showBulkDivisionEntry: Boolean,
    onExitSelectionMode: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onEnterSelectionMode: () -> Unit,
    onBack: () -> Unit
) {
    if (isDivisionSelectionMode) {
        TopAppBar(
            title = { Text("${selectedPlayerCount}名を選択中") },
            navigationIcon = {
                IconButton(onClick = onExitSelectionMode) {
                    Icon(Icons.Outlined.Close, contentDescription = "選択モードを終了")
                }
            },
            actions = {
                if (hasVisibleSelectablePlayers) {
                    TextButton(onClick = onToggleSelectAll) {
                        Text(if (allVisibleSelected) "全解除" else "全選択")
                    }
                }
            }
        )
    } else {
        TopAppBar(
            title = {
                Text(
                    text = "チーム管理",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "戻る")
                }
            },
            actions = {
                if (showBulkDivisionEntry) {
                    TextButton(onClick = onEnterSelectionMode) {
                        Icon(
                            imageVector = Icons.Outlined.Checklist,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Text("部門一括")
                    }
                }
            }
        )
    }
}

@Composable
internal fun TeamManagerFab(
    isDivisionSelectionMode: Boolean,
    selectedPlayerCount: Int,
    selectedTab: Int,
    onOpenBulkDivisionDialog: () -> Unit,
    onAddPlayerClick: () -> Unit,
    onAddCoachClick: () -> Unit
) {
    if (isDivisionSelectionMode) {
        if (selectedPlayerCount > 0) {
            ExtendedFloatingActionButton(
                onClick = onOpenBulkDivisionDialog,
                icon = { Icon(Icons.Outlined.Checklist, contentDescription = null) },
                text = { Text("部門を設定 (${selectedPlayerCount}名)") }
            )
        }
    } else {
        ExtendedFloatingActionButton(
            onClick = {
                when (selectedTab) {
                    0 -> onAddPlayerClick()
                    1 -> onAddCoachClick()
                }
            },
            icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
            text = {
                Text(if (selectedTab == 0) "選手登録" else "指導者登録")
            }
        )
    }
}

@Composable
internal fun TeamHeaderCard(
    myTeam: Team?,
    teamSeasons: List<TeamSeason>,
    selectedSeason: TeamSeason?,
    selectedTab: Int,
    onEditTeamClick: () -> Unit,
    onSelectSeason: (Long) -> Unit,
    onBulkGradeClick: () -> Unit,
    onDivisionManageClick: () -> Unit,
    onSeasonManageClick: () -> Unit,
    onMessageBuilderClick: () -> Unit = {}
) {
    var showSeasonMenu by remember { mutableStateOf(false) }

    FlatSectionCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    Text(
                        text = myTeam?.name ?: "マイチーム",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!myTeam?.abbreviation.isNullOrBlank()) {
                        Text(
                            text = "(${myTeam.abbreviation})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }

                IconButton(
                    onClick = onEditTeamClick,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "チーム名変更",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                // 1段目：年度セレクタ専用行（年度名・タグのすぐ隣にプルダウン矢印を配置）
                Box {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = teamSeasons.isNotEmpty()) { showSeasonMenu = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = selectedSeason?.name ?: "${SeasonLogic.currentFiscalYear()}年度",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (selectedSeason?.isCurrent == true) {
                                NeutralTag(
                                    text = "現在",
                                    dotColor = MaterialTheme.colorScheme.primary
                                )
                            } else if (selectedSeason != null) {
                                NeutralTag(text = "閲覧中")
                            }
                            Icon(
                                imageVector = Icons.Outlined.ArrowDropDown,
                                contentDescription = "年度切替",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showSeasonMenu,
                        onDismissRequest = { showSeasonMenu = false }
                    ) {
                        teamSeasons.forEach { season ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                                        ) {
                                            Text(
                                                text = season.name,
                                                fontWeight = if (season.id == selectedSeason?.id) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                            if (season.isCurrent) {
                                                NeutralTag(text = "現在", dotColor = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                        SeasonLogic.formatPeriodLabel(season)?.let { periodLabel ->
                                            Text(
                                                text = periodLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                },
                                trailingIcon = if (season.id == selectedSeason?.id) {
                                    { Icon(Icons.Outlined.Check, contentDescription = null) }
                                } else null,
                                onClick = {
                                    onSelectSeason(season.id)
                                    showSeasonMenu = false
                                }
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                // 2段目：管理アクション行（通常フォント時はコンパクト、大フォント時は自然に伸縮）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selectedTab == 0 || selectedTab == 1) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onBulkGradeClick)
                                .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "学年一括",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onDivisionManageClick)
                            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "部門管理",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onSeasonManageClick)
                            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "年度管理",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onMessageBuilderClick)
                            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "試合連絡",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun TeamManagerTabRow(
    selectedTab: Int,
    activePlayerCount: Int,
    totalPlayerCount: Int,
    activeCoachCount: Int,
    totalCoachCount: Int,
    onSelectTab: (Int) -> Unit
) {
    TabRow(
        selectedTabIndex = selectedTab.coerceIn(0, 1),
        modifier = Modifier.padding(horizontal = AppSpacing.md),
        containerColor = Color.Transparent
    ) {
        Tab(
            selected = selectedTab == 0,
            onClick = { onSelectTab(0) },
            modifier = Modifier.heightIn(min = 40.dp),
            text = {
                val label = if (activePlayerCount == totalPlayerCount) {
                    "選手 ($totalPlayerCount)"
                } else {
                    "選手 ($activePlayerCount/$totalPlayerCount)"
                }
                Text(label, maxLines = 1, fontWeight = if (selectedTab == 0) FontWeight.SemiBold else FontWeight.Normal)
            }
        )
        Tab(
            selected = selectedTab == 1,
            onClick = { onSelectTab(1) },
            modifier = Modifier.heightIn(min = 40.dp),
            text = {
                val label = if (activeCoachCount == totalCoachCount) {
                    "指導者 ($totalCoachCount)"
                } else {
                    "指導者 ($activeCoachCount/$totalCoachCount)"
                }
                Text(label, maxLines = 1, fontWeight = if (selectedTab == 1) FontWeight.SemiBold else FontWeight.Normal)
            }
        )
    }
}

@Composable
internal fun PlayersTabContent(
    players: List<Player>,
    activePlayers: List<Player>,
    inactivePlayers: List<Player>,
    gradeCounts: List<GradeCountItem>,
    selectedGradeFilter: String?,
    teamDivisions: List<TeamDivision>,
    selectedDivisionFilterId: Long?,
    isDark: Boolean,
    isDivisionSelectionMode: Boolean,
    bulkSelectedPlayerIds: Set<Long>,
    showInactivePlayers: Boolean,
    isGameRosterMode: Boolean = false,
    onToggleGameRosterMode: (Boolean) -> Unit = {},
    gameRosterContent: (@Composable () -> Unit)? = null,
    onDivisionSelected: (Long?) -> Unit,
    onGradeSelected: (String?) -> Unit,
    onToggleInactivePlayers: () -> Unit,
    onPlayerClick: (Player) -> Unit,
    onPlayerLongClick: ((Player) -> Unit)?,
    onPlayerDeleteClick: (Player) -> Unit
) {
    DivisionFilterBar(
        divisions = teamDivisions,
        selectedDivisionId = selectedDivisionFilterId,
        onDivisionSelected = onDivisionSelected
    )
    if (!isDivisionSelectionMode && players.isNotEmpty() && gameRosterContent != null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            androidx.compose.material3.FilterChip(
                selected = !isGameRosterMode,
                onClick = { onToggleGameRosterMode(false) },
                label = { Text("リスト表示", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) },
                modifier = Modifier.heightIn(min = 32.dp)
            )
            androidx.compose.material3.FilterChip(
                selected = isGameRosterMode,
                onClick = { onToggleGameRosterMode(true) },
                label = { Text("ロスターカード", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) },
                modifier = Modifier.heightIn(min = 32.dp)
            )
        }
    }
    if (isDivisionSelectionMode) {
        Text(
            text = if (bulkSelectedPlayerIds.isEmpty()) {
                "部門バッジを一括設定する選手をタップして選択してください"
            } else {
                "${bulkSelectedPlayerIds.size}名を選択中・右下のボタンから部門を一括設定できます"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs)
        )
    }
    if (players.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            EmptyStateView(
                icon = Icons.Outlined.Groups,
                title = "選手が登録されていません",
                description = "右下の「選手登録」ボタンから追加してください"
            )
        }
    } else if (isGameRosterMode && !isDivisionSelectionMode && gameRosterContent != null) {
        gameRosterContent()
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = AppSpacing.sm, top = AppSpacing.xs, end = AppSpacing.sm, bottom = 84.dp)
        ) {
            if (gradeCounts.isNotEmpty()) {
                item(key = "grade_distribution", contentType = "grade_distribution") {
                    GradeDistributionCard(
                        gradeCounts = gradeCounts,
                        selectedGradeKey = selectedGradeFilter,
                        isDark = isDark,
                        onGradeClick = onGradeSelected,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs)
                    )
                }
            }
            if (activePlayers.isEmpty()) {
                item(key = "no_active_players", contentType = "empty_hint") {
                    Text(
                        text = if (selectedGradeFilter != null) {
                            "該当する学年の在籍選手はいません"
                        } else {
                            "この年度で在籍中の選手はいません"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.lg)
                    )
                }
            } else {
                items(
                    items = activePlayers,
                    key = { it.id },
                    contentType = { "active_player" }
                ) { player ->
                    PlayerRosterRow(
                        player = player,
                        isDark = isDark,
                        divisionLabels = SeasonLogic.resolveDivisionNames(player.divisionIds, teamDivisions, useShortName = true),
                        isSelectionMode = isDivisionSelectionMode,
                        isSelected = player.id in bulkSelectedPlayerIds,
                        onClick = { onPlayerClick(player) },
                        onLongClick = onPlayerLongClick?.let { handler -> { handler(player) } },
                        onDeleteClick = { onPlayerDeleteClick(player) }
                    )
                }
            }

            if (inactivePlayers.isNotEmpty()) {
                item(key = "inactive_players_toggle", contentType = "section_toggle") {
                    FlatSectionCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.sm)
                            .clickable(onClick = onToggleInactivePlayers)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "移行済・この年度外の選手 (${inactivePlayers.size}名)",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = if (showInactivePlayers) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = if (showInactivePlayers) "閉じる" else "開く",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (showInactivePlayers) {
                    items(
                        items = inactivePlayers,
                        key = { it.id },
                        contentType = { "inactive_player" }
                    ) { player ->
                        PlayerRosterRow(
                            player = player,
                            isDark = isDark,
                            divisionLabels = SeasonLogic.resolveDivisionNames(player.divisionIds, teamDivisions, useShortName = true),
                            isSelectionMode = isDivisionSelectionMode,
                            isSelected = player.id in bulkSelectedPlayerIds,
                            onClick = { onPlayerClick(player) },
                            onLongClick = onPlayerLongClick?.let { handler -> { handler(player) } },
                            onDeleteClick = { onPlayerDeleteClick(player) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CoachesTabContent(
    coaches: List<Coach>,
    activeCoaches: List<Coach>,
    inactiveCoaches: List<Coach>,
    showInactiveCoaches: Boolean,
    onToggleInactiveCoaches: () -> Unit,
    onCoachClick: (Coach) -> Unit,
    onCoachDeleteClick: (Coach) -> Unit
) {
    if (coaches.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            EmptyStateView(
                icon = Icons.Outlined.PersonOutline,
                title = "指導者・コーチが登録されていません",
                description = "右下の「指導者登録」ボタンから追加してください"
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = AppSpacing.sm, top = AppSpacing.xs, end = AppSpacing.sm, bottom = 84.dp)
        ) {
            if (activeCoaches.isEmpty()) {
                item(key = "no_active_coaches", contentType = "empty_hint") {
                    Text(
                        text = "この年度で在籍中の指導者はいません",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.lg)
                    )
                }
            } else {
                items(
                    items = activeCoaches,
                    key = { it.id },
                    contentType = { "active_coach" }
                ) { coach ->
                    CoachRosterRow(
                        coach = coach,
                        onClick = { onCoachClick(coach) },
                        onDeleteClick = { onCoachDeleteClick(coach) }
                    )
                }
            }

            if (inactiveCoaches.isNotEmpty()) {
                item(key = "inactive_coaches_toggle", contentType = "section_toggle") {
                    FlatSectionCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.sm)
                            .clickable(onClick = onToggleInactiveCoaches)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "移行済・不在の指導者 (${inactiveCoaches.size}名)",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = if (showInactiveCoaches) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = if (showInactiveCoaches) "閉じる" else "開く",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (showInactiveCoaches) {
                    items(
                        items = inactiveCoaches,
                        key = { it.id },
                        contentType = { "inactive_coach" }
                    ) { coach ->
                        CoachRosterRow(
                            coach = coach,
                            onClick = { onCoachClick(coach) },
                            onDeleteClick = { onCoachDeleteClick(coach) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun OpponentTeamsTabContent(
    opponentTeams: List<Team>,
    allPlayers: List<Player>,
    onOpponentClick: (Team) -> Unit,
    onOpponentDeleteClick: (Team) -> Unit
) {
    if (opponentTeams.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            EmptyStateView(
                icon = Icons.Outlined.Groups,
                title = "相手チームが登録されていません",
                description = "右下の「相手チーム登録」または試合設定から追加できます"
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = AppSpacing.lg, top = AppSpacing.sm, end = AppSpacing.lg, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            items(opponentTeams, key = { it.id }) { opponent ->
                val opponentPlayerCount = remember(allPlayers, opponent.id) {
                    allPlayers.count { it.teamId == opponent.id }
                }
                FlatSectionCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpponentClick(opponent) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = opponent.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.xs))
                            val metaText = buildString {
                                if (opponent.abbreviation.isNotBlank()) {
                                    append("略称: ${opponent.abbreviation}")
                                }
                                if (opponentPlayerCount > 0) {
                                    if (isNotEmpty()) append(" ・ ")
                                    append("登録選手 ${opponentPlayerCount}名")
                                }
                            }
                            if (metaText.isNotEmpty()) {
                                Text(
                                    text = metaText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { onOpponentClick(opponent) }) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = "編集",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onOpponentDeleteClick(opponent) }) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = "削除",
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GradeDistributionCard(
    gradeCounts: List<GradeCountItem>,
    selectedGradeKey: String?,
    isDark: Boolean,
    onGradeClick: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val total = gradeCounts.sumOf { it.count }
    if (total <= 0) return

    FlatSectionCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "学年構成（在籍 ${total}名）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (selectedGradeKey != null) {
                    val selectedLabel = gradeCounts.find { it.gradeKey == selectedGradeKey }?.label ?: selectedGradeKey
                    Text(
                        text = "${selectedLabel}で絞り込み中・解除",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { onGradeClick(null) }
                            .padding(horizontal = AppSpacing.xs, vertical = 2.dp)
                    )
                } else {
                    Text(
                        text = "タップで絞り込み",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 1本の角丸横長スタックバー
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                horizontalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                gradeCounts.forEach { item ->
                    val baseColor = gradeDistributionColor(item.gradeKey, isDark)
                    val isDimmed = selectedGradeKey != null && selectedGradeKey != item.gradeKey
                    Box(
                        modifier = Modifier
                            .weight(item.count.toFloat())
                            .fillMaxHeight()
                            .background(if (isDimmed) baseColor.copy(alpha = 0.25f) else baseColor)
                            .clickable { onGradeClick(item.gradeKey) }
                    )
                }
            }

            // 凡例（色ドット＋学年＋人数）
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                gradeCounts.forEach { item ->
                    val dotColor = gradeDistributionColor(item.gradeKey, isDark)
                    val isSelected = selectedGradeKey == item.gradeKey
                    val isDimmed = selectedGradeKey != null && !isSelected
                    val borderColor = if (isSelected) dotColor else MaterialTheme.colorScheme.outlineVariant
                    val bgColor = if (isSelected) dotColor.copy(alpha = 0.14f) else Color.Transparent

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(bgColor)
                            .border(1.dp, borderColor, RoundedCornerShape(999.dp))
                            .clickable { onGradeClick(item.gradeKey) }
                            .padding(horizontal = AppSpacing.sm, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isDimmed) dotColor.copy(alpha = 0.35f) else dotColor)
                        )
                        Text(
                            text = "${item.label} ${item.count}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isDimmed) {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            } else {
                                MaterialTheme.colorScheme.onSurface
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
private fun GradeDistributionCardPreview() {
    BaseballScoreSheetTheme {
        GradeDistributionCard(
            gradeCounts = listOf(
                GradeCountItem("6年", "6年", 4, 0),
                GradeCountItem("5年", "5年", 6, 1),
                GradeCountItem("4年", "4年", 5, 2),
                GradeCountItem("3年", "3年", 3, 3),
                GradeCountItem("2年", "2年", 2, 4),
                GradeCountItem("1年", "1年", 1, 5)
            ),
            selectedGradeKey = "5年",
            isDark = false,
            onGradeClick = {},
            modifier = Modifier.padding(AppSpacing.md)
        )
    }
}
