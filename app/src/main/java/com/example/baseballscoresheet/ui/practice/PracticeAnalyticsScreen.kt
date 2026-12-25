package com.example.baseballscoresheet.ui.practice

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import com.example.baseballscoresheet.ui.icons.outlined.BarChart
import com.example.baseballscoresheet.ui.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Close
import com.example.baseballscoresheet.ui.icons.outlined.ExpandLess
import com.example.baseballscoresheet.ui.icons.outlined.ExpandMore
import com.example.baseballscoresheet.ui.icons.outlined.Groups
import com.example.baseballscoresheet.ui.icons.outlined.Tune
import com.example.baseballscoresheet.ui.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.AppSettings
import com.example.baseballscoresheet.data.CoachRotationMenuStat
import com.example.baseballscoresheet.data.CoachRotationStat
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.MenuCoachAssignmentStat
import com.example.baseballscoresheet.data.MenuCoachRotationStat
import com.example.baseballscoresheet.data.PracticeAnalyticsCalculator
import com.example.baseballscoresheet.data.PracticeAnalyticsPeriod
import com.example.baseballscoresheet.data.PracticeAnalyticsScope
import com.example.baseballscoresheet.data.PracticeAnalyticsSnapshot
import com.example.baseballscoresheet.data.PracticeCategories
import com.example.baseballscoresheet.data.PracticeCategoryDistribution
import com.example.baseballscoresheet.data.PracticeMenuStat
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.data.TeamDivision
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.CalendarDatePickerDialog
import com.example.baseballscoresheet.ui.components.DivisionFilterBar
import com.example.baseballscoresheet.ui.components.EmptyStateView
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.components.ResponsiveContentContainer
import com.example.baseballscoresheet.ui.components.ResponsiveMaxWidth
import com.example.baseballscoresheet.ui.components.SectionLabel
import kotlinx.coroutines.launch
import java.util.Locale

private enum class MenuSortOrder(val label: String) {
    BY_COUNT("回数順"),
    BY_AVG_MINUTES("平均時間順")
}

private enum class AnalyticsTab(val label: String) {
    OVERVIEW("概要・分布"),
    MENUS("メニューグラフ"),
    COACH_ROTATION("コーチ担当")
}

private enum class CoachRotationViewMode(val label: String) {
    BY_MENU("メニュー別"),
    BY_COACH("コーチ別"),
    MATRIX("一覧表")
}

@Composable
fun PracticeAnalyticsScreen(
    repository: DataRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val teams by repository.teams.collectAsState()
    val practicePlans by repository.practicePlans.collectAsState()
    val coaches by repository.coaches.collectAsState()
    val allDivisions by repository.teamDivisions.collectAsState()
    val allSeasons by repository.teamSeasons.collectAsState()
    val appSettings by repository.appSettings.collectAsState()

    val myTeam = teams.find { it.isMyTeam } ?: teams.firstOrNull()
    val teamId = myTeam?.id ?: 1L
    val currentSeason = remember(allSeasons, teamId) {
        SeasonLogic.resolveCurrentSeason(allSeasons, teamId)
    }
    val teamDivisions = remember(allDivisions, teamId) {
        allDivisions
            .filter { it.teamId == teamId && it.isActive }
            .sortedWith(compareBy<TeamDivision> { it.sortOrder }.thenBy { it.id })
    }
    var selectedDivisionId by rememberSaveable { mutableStateOf<Long?>(null) }
    val teamPlans = remember(practicePlans, teamId, selectedDivisionId) {
        SeasonLogic.filterPracticePlansByDivision(
            practicePlans.filter { it.teamId == teamId },
            selectedDivisionId
        )
    }
    val registeredCoachNames = remember(coaches, teamId) {
        coaches.filter { it.teamId == teamId }.map { it.name.trim() }.filter { it.isNotEmpty() }
    }

    var period by rememberSaveable { mutableStateOf(PracticeAnalyticsPeriod.LAST_90_DAYS) }
    var analyticsScope by rememberSaveable { mutableStateOf(PracticeAnalyticsScope.ALL_EXPANDED) }
    var excludeCancelled by rememberSaveable { mutableStateOf(true) }
    var customStart by rememberSaveable { mutableStateOf("") }
    var customEnd by rememberSaveable { mutableStateOf("") }

    val snapshot = remember(
        teamPlans,
        registeredCoachNames,
        currentSeason,
        period,
        analyticsScope,
        excludeCancelled,
        customStart,
        customEnd,
        appSettings.practiceAnalyticsExcludedMenus,
        appSettings.practiceAnalyticsExcludedCategories
    ) {
        PracticeAnalyticsCalculator.calculate(
            plans = teamPlans,
            period = period,
            scope = analyticsScope,
            customStartDate = customStart,
            customEndDate = customEnd,
            excludedMenus = appSettings.practiceAnalyticsExcludedMenus.toSet(),
            excludedCategories = appSettings.practiceAnalyticsExcludedCategories.toSet(),
            excludeCancelled = excludeCancelled,
            registeredCoachNames = registeredCoachNames,
            currentSeason = currentSeason
        )
    }

    PracticeAnalyticsContent(
        snapshot = snapshot,
        divisions = teamDivisions,
        selectedDivisionId = selectedDivisionId,
        onDivisionSelected = { selectedDivisionId = it },
        period = period,
        analyticsScope = analyticsScope,
        excludeCancelled = excludeCancelled,
        customStart = customStart,
        customEnd = customEnd,
        excludedMenus = appSettings.practiceAnalyticsExcludedMenus,
        excludedCategories = appSettings.practiceAnalyticsExcludedCategories,
        onPeriodSelected = { period = it },
        onScopeSelected = { analyticsScope = it },
        onExcludeCancelledChanged = { excludeCancelled = it },
        onCustomDatesApplied = { s, e ->
            customStart = s
            customEnd = e
            period = PracticeAnalyticsPeriod.CUSTOM
        },
        onUpdateExclusions = { menus, cats ->
            scope.launch {
                repository.updatePracticeAnalyticsExclusions(menus, cats)
            }
        },
        onBack = onBack,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PracticeAnalyticsContent(
    snapshot: PracticeAnalyticsSnapshot,
    divisions: List<TeamDivision> = emptyList(),
    selectedDivisionId: Long? = null,
    onDivisionSelected: (Long?) -> Unit = {},
    period: PracticeAnalyticsPeriod,
    analyticsScope: PracticeAnalyticsScope,
    excludeCancelled: Boolean,
    customStart: String,
    customEnd: String,
    excludedMenus: List<String>,
    excludedCategories: List<String>,
    onPeriodSelected: (PracticeAnalyticsPeriod) -> Unit,
    onScopeSelected: (PracticeAnalyticsScope) -> Unit,
    onExcludeCancelledChanged: (Boolean) -> Unit,
    onCustomDatesApplied: (String, String) -> Unit,
    onUpdateExclusions: (List<String>, List<String>) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var isFilterExpanded by rememberSaveable { mutableStateOf(false) }
    var coachViewMode by rememberSaveable { mutableStateOf(CoachRotationViewMode.BY_MENU) }
    var sortOrder by rememberSaveable { mutableStateOf(MenuSortOrder.BY_COUNT) }
    var showExclusionDialog by remember { mutableStateOf(false) }
    var showCustomPeriodDialog by remember { mutableStateOf(false) }

    val visibleTabs = remember(analyticsScope) {
        if (analyticsScope == PracticeAnalyticsScope.GENERAL_ONLY) {
            listOf(AnalyticsTab.OVERVIEW, AnalyticsTab.MENUS)
        } else {
            AnalyticsTab.entries
        }
    }
    val safeTabIndex = selectedTabIndex.coerceIn(0, visibleTabs.lastIndex)

    val sortedMenus = remember(snapshot.menuStats, sortOrder) {
        when (sortOrder) {
            MenuSortOrder.BY_COUNT -> snapshot.menuStats.sortedWith(
                compareByDescending<PracticeMenuStat> { it.count }.thenByDescending { it.averageMinutes }
            )
            MenuSortOrder.BY_AVG_MINUTES -> snapshot.menuStats.sortedWith(
                compareByDescending<PracticeMenuStat> { it.averageMinutes }.thenByDescending { it.count }
            )
        }
    }
    val maxMenuMetric = remember(sortedMenus, sortOrder) {
        when (sortOrder) {
            MenuSortOrder.BY_COUNT -> sortedMenus.maxOfOrNull { it.count.toDouble() } ?: 1.0
            MenuSortOrder.BY_AVG_MINUTES -> sortedMenus.maxOfOrNull { it.averageMinutes } ?: 1.0
        }.coerceAtLeast(1.0)
    }

    val excludedTotalCount = excludedMenus.size + excludedCategories.size

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "練習メニュー分布・振り返り",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        val periodText = if (period == PracticeAnalyticsPeriod.CUSTOM &&
                            (customStart.isNotBlank() || customEnd.isNotBlank())
                        ) {
                            "${customStart.ifBlank { "..." }}〜${customEnd.ifBlank { "..." }}"
                        } else {
                            period.label
                        }
                        Text(
                            text = "$periodText ・ ${snapshot.planCount}回分",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "戻る"
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showExclusionDialog = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = "除外メニュー設定"
                        )
                    }
                }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        ResponsiveContentContainer(
            maxWidth = ResponsiveMaxWidth.List,
            modifier = Modifier.padding(innerPadding)
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
            // コンパクトな条件サマリーバー（タップで絞り込みチップを開閉）
            val activeDivLabel = selectedDivisionId?.let { id ->
                divisions.find { it.id == id }?.name
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isFilterExpanded = !isFilterExpanded }
                    .padding(horizontal = AppSpacing.lg, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (activeDivLabel != null) {
                        NeutralTag(text = activeDivLabel, accent = true)
                    } else if (divisions.isNotEmpty()) {
                        NeutralTag(text = "チーム全体")
                    }
                    NeutralTag(text = period.label)
                    NeutralTag(text = analyticsScope.label)
                    if (excludeCancelled) {
                        NeutralTag(text = "中止除く")
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = AppSpacing.xs)
                ) {
                    Text(
                        text = if (isFilterExpanded) "閉じる" else "絞り込み",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = if (isFilterExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = if (isFilterExpanded) "絞り込みを閉じる" else "絞り込みを開く",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (isFilterExpanded) {
                DivisionFilterBar(
                    divisions = divisions,
                    selectedDivisionId = selectedDivisionId,
                    onDivisionSelected = onDivisionSelected,
                    allLabel = "チーム全体"
                )
                // 期間フィルタチップ行
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = AppSpacing.lg, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PracticeAnalyticsPeriod.entries.forEach { p ->
                        FilterChip(
                            selected = period == p,
                            onClick = {
                                if (p == PracticeAnalyticsPeriod.CUSTOM) {
                                    showCustomPeriodDialog = true
                                } else {
                                    onPeriodSelected(p)
                                }
                            },
                            label = { Text(p.label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                            modifier = Modifier.height(30.dp)
                        )
                    }
                }

                // 対象スコープ切替（すべて / 通常のみ / ローテ内のみ）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = AppSpacing.lg, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PracticeAnalyticsScope.entries.forEach { sc ->
                        FilterChip(
                            selected = analyticsScope == sc,
                            onClick = { onScopeSelected(sc) },
                            label = { Text(sc.label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                            modifier = Modifier.height(30.dp)
                        )
                    }
                    FilterChip(
                        selected = excludeCancelled,
                        onClick = { onExcludeCancelledChanged(!excludeCancelled) },
                        label = {
                            val suffix = if (snapshot.cancelledPlanCount > 0) " (${snapshot.cancelledPlanCount})" else ""
                            Text("中止を除く$suffix", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        },
                        modifier = Modifier.height(30.dp)
                    )
                }
            }

            if (snapshot.totalItemCount == 0) {
                EmptyStateView(
                    icon = Icons.Outlined.BarChart,
                    title = "集計対象の練習メニューがありません",
                    description = "期間を変更するか、右上の設定アイコンから除外条件を見直してください。"
                )
            } else {
                PrimaryTabRow(selectedTabIndex = safeTabIndex) {
                    visibleTabs.forEachIndexed { index, tab ->
                        val title = when (tab) {
                            AnalyticsTab.OVERVIEW -> tab.label
                            AnalyticsTab.MENUS -> "${tab.label}(${sortedMenus.size})"
                            AnalyticsTab.COACH_ROTATION -> "${tab.label}(${snapshot.menuCoachRotationStats.size})"
                        }
                        Tab(
                            selected = safeTabIndex == index,
                            onClick = { selectedTabIndex = index },
                            text = {
                                Text(
                                    text = title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }

                when (visibleTabs[safeTabIndex]) {
                    AnalyticsTab.OVERVIEW -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                horizontal = AppSpacing.lg,
                                vertical = AppSpacing.md
                            ),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                        ) {
                            item(key = "summary") {
                                FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(AppSpacing.lg),
                                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(
                                                    text = "${snapshot.planCount}回の練習",
                                                    style = MaterialTheme.typography.headlineSmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = "延べ ${snapshot.totalItemCount}メニュー ・ ${snapshot.menuStats.size}種目",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (excludedTotalCount > 0) {
                                                NeutralTag(text = "除外中 ${excludedTotalCount}件")
                                            }
                                        }
                                    }
                                }
                            }

                            item(key = "cat_header") {
                                SectionLabel(title = "カテゴリ別の実施バランス")
                            }

                            item(key = "cat_card") {
                                FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(AppSpacing.lg),
                                        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                                    ) {
                                        snapshot.categoryDistributions.forEach { dist ->
                                            CategoryBarRow(dist)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AnalyticsTab.MENUS -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                            ) {
                                MenuSortOrder.entries.forEach { order ->
                                    FilterChip(
                                        selected = sortOrder == order,
                                        onClick = { sortOrder = order },
                                        label = { Text(order.label) }
                                    )
                                }
                            }

                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = AppSpacing.lg,
                                    end = AppSpacing.lg,
                                    bottom = AppSpacing.lg
                                ),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                            ) {
                                items(
                                    items = sortedMenus,
                                    key = { it.title }
                                ) { stat ->
                                    val barFraction = when (sortOrder) {
                                        MenuSortOrder.BY_COUNT -> (stat.count / maxMenuMetric).toFloat().coerceIn(0f, 1f)
                                        MenuSortOrder.BY_AVG_MINUTES -> (stat.averageMinutes / maxMenuMetric).toFloat().coerceIn(0f, 1f)
                                    }
                                    val avgText = String.format(Locale.US, "%.0f分", stat.averageMinutes)
                                    val lastText = if (stat.lastDate.isNotBlank()) " ・ 最終 ${stat.lastDate}" else ""
                                    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                                            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    modifier = Modifier.weight(1f),
                                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    NeutralTag(text = stat.category)
                                                    if (stat.includesRotation) {
                                                        NeutralTag(text = "ローテ", accent = true)
                                                    }
                                                    Text(
                                                        text = stat.title,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Text(
                                                    text = if (sortOrder == MenuSortOrder.BY_COUNT) {
                                                        "${stat.count}回"
                                                    } else {
                                                        "平均 $avgText"
                                                    },
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                IconButton(
                                                    onClick = {
                                                        onUpdateExclusions(
                                                            (excludedMenus + stat.title).distinct(),
                                                            excludedCategories
                                                        )
                                                    },
                                                    modifier = Modifier.size(32.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.VisibilityOff,
                                                        contentDescription = "このメニューを集計から除外",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(8.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(barFraction)
                                                        .height(8.dp)
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(MaterialTheme.colorScheme.primary)
                                                )
                                            }
                                            Text(
                                                text = "${stat.count}回 ・ 平均 $avgText$lastText",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AnalyticsTab.COACH_ROTATION -> {
                        CoachRotationTabContent(
                            menuStats = snapshot.menuCoachRotationStats,
                            coachStats = snapshot.coachRotationStats,
                            allCoachNames = snapshot.allRotationCoachNames,
                            viewMode = coachViewMode,
                            onViewModeSelected = { coachViewMode = it }
                        )
                    }
                }
            }
            }
        }
    }

    if (showExclusionDialog) {
        PracticeExclusionDialog(
            observedCategories = snapshot.allObservedCategories,
            observedMenus = snapshot.allObservedMenus,
            excludedCategories = excludedCategories,
            excludedMenus = excludedMenus,
            excludeCancelled = excludeCancelled,
            onExcludeCancelledChanged = onExcludeCancelledChanged,
            onSave = { newMenus, newCats ->
                onUpdateExclusions(newMenus, newCats)
                showExclusionDialog = false
            },
            onDismiss = { showExclusionDialog = false }
        )
    }

    if (showCustomPeriodDialog) {
        PracticeCustomPeriodDialog(
            initialStart = customStart,
            initialEnd = customEnd,
            onApply = { s, e ->
                onCustomDatesApplied(s, e)
                showCustomPeriodDialog = false
            },
            onDismiss = { showCustomPeriodDialog = false }
        )
    }
}

@Composable
private fun CategoryBarRow(dist: PracticeCategoryDistribution) {
    val pctText = String.format(Locale.US, "%.1f%%", dist.ratio * 100.0)
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = dist.category,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "$pctText（${dist.itemCount}回）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            val fraction = dist.ratio.toFloat().coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}

@Composable
private fun PracticeExclusionDialog(
    observedCategories: List<String>,
    observedMenus: List<String>,
    excludedCategories: List<String>,
    excludedMenus: List<String>,
    excludeCancelled: Boolean,
    onExcludeCancelledChanged: (Boolean) -> Unit,
    onSave: (List<String>, List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedCats by remember { mutableStateOf(excludedCategories.toSet()) }
    var selectedMenus by remember { mutableStateOf(excludedMenus.toSet()) }
    var customMenuInput by remember { mutableStateOf("") }

    val allCats = remember(observedCategories, excludedCategories) {
        (PracticeCategories.ANALYTICS_EXCLUSION_BASE_CATEGORIES + observedCategories + excludedCategories).distinct()
    }
    val allMenus = remember(observedMenus, excludedMenus) {
        (observedMenus + excludedMenus).distinct()
    }

    AppFormBottomSheet(
        title = "集計から除外する項目",
        subtitle = "毎回行うウォーミングアップや休憩など、偏り分析から外したい項目を選択できます。",
        onDismiss = onDismiss,
        confirmText = "適用",
        onConfirm = { onSave(selectedMenus.toList(), selectedCats.toList()) }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("中止（雨天等）の練習を除く", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(
                        "中止マークが付いた計画を集計対象から除外します",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = excludeCancelled,
                    onCheckedChange = onExcludeCancelledChanged
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text("除外するカテゴリ", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                allCats.forEach { cat ->
                    val isExcluded = cat in selectedCats
                    FilterChip(
                        selected = isExcluded,
                        onClick = {
                            selectedCats = if (isExcluded) selectedCats - cat else selectedCats + cat
                        },
                        label = { Text(cat) }
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text("除外するメニュー名", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                OutlinedTextField(
                    value = customMenuInput,
                    onValueChange = { customMenuInput = it },
                    label = { Text("メニュー名を追加（例: アップ）") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        val trimmed = customMenuInput.trim()
                        if (trimmed.isNotEmpty()) {
                            selectedMenus = selectedMenus + trimmed
                            customMenuInput = ""
                        }
                    }
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "追加")
                }
            }

            if (allMenus.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    allMenus.take(20).chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            rowItems.forEach { menu ->
                                val isExcluded = menu in selectedMenus
                                FilterChip(
                                    selected = isExcluded,
                                    onClick = {
                                        selectedMenus = if (isExcluded) selectedMenus - menu else selectedMenus + menu
                                    },
                                    label = {
                                        Text(
                                            text = menu,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowItems.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PracticeCustomPeriodDialog(
    initialStart: String,
    initialEnd: String,
    onApply: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var start by remember { mutableStateOf(initialStart) }
    var end by remember { mutableStateOf(initialEnd) }
    var picking by remember { mutableStateOf<String?>(null) }

    AppFormBottomSheet(
        title = "期間を指定",
        onDismiss = onDismiss,
        confirmText = "適用",
        onConfirm = { onApply(start, end) }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            PracticeDatePickerRow("開始日", start, { picking = "start" }, { start = "" })
            PracticeDatePickerRow("終了日", end, { picking = "end" }, { end = "" })
        }
    }

    when (picking) {
        "start" -> CalendarDatePickerDialog(start, { start = it }, { picking = null })
        "end" -> CalendarDatePickerDialog(end, { end = it }, { picking = null })
    }
}

@Composable
private fun PracticeDatePickerRow(
    label: String,
    value: String,
    onPick: () -> Unit,
    onClear: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
        OutlinedButton(
            onClick = onPick,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Outlined.CalendarToday, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Text(if (value.isNotBlank()) "$label: $value" else "$label を選択")
        }
        if (value.isNotBlank()) {
            IconButton(onClick = onClear) {
                Icon(Icons.Outlined.Close, contentDescription = "${label}をクリア")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoachRotationTabContent(
    menuStats: List<MenuCoachRotationStat>,
    coachStats: List<CoachRotationStat>,
    allCoachNames: List<String>,
    viewMode: CoachRotationViewMode,
    onViewModeSelected: (CoachRotationViewMode) -> Unit
) {
    if (menuStats.isEmpty()) {
        EmptyStateView(
            icon = Icons.Outlined.Groups,
            title = "ローテーション担当の記録がありません",
            description = "ローテーション練習の各ステーションに担当コーチを設定すると、メニュー別の担当回数や未担当コーチがここに集計されます。"
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CoachRotationViewMode.entries.forEach { mode ->
                FilterChip(
                    selected = viewMode == mode,
                    onClick = { onViewModeSelected(mode) },
                    label = { Text(mode.label) }
                )
            }
        }

        when (viewMode) {
            CoachRotationViewMode.BY_MENU -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = AppSpacing.lg,
                        end = AppSpacing.lg,
                        bottom = AppSpacing.lg
                    ),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    items(
                        items = menuStats,
                        key = { it.title }
                    ) { menuStat ->
                        FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(AppSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = menuStat.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "実施 ${menuStat.totalCount}回",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (menuStat.coaches.isEmpty()) {
                                    Text(
                                        text = "担当コーチの記録なし",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                    ) {
                                        val topCount = menuStat.coaches.first().count
                                        menuStat.coaches.forEach { c ->
                                            NeutralTag(
                                                text = "${c.coachName} ${c.count}回",
                                                accent = c.count == topCount && topCount >= 2
                                            )
                                        }
                                    }
                                }

                                if (menuStat.unassignedCoaches.isNotEmpty()) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Text(
                                        text = "未担当（0回）: ${menuStat.unassignedCoaches.joinToString("・")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            CoachRotationViewMode.BY_COACH -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = AppSpacing.lg,
                        end = AppSpacing.lg,
                        bottom = AppSpacing.lg
                    ),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    items(
                        items = coachStats,
                        key = { it.coachName }
                    ) { coachStat ->
                        FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(AppSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = coachStat.coachName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "計 ${coachStat.totalCount}回",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (coachStat.menus.isEmpty()) {
                                    Text(
                                        text = "期間内のローテ担当なし（0回）",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                    ) {
                                        coachStat.menus.forEach { m ->
                                            NeutralTag(
                                                text = "${m.title} ${m.count}回"
                                            )
                                        }
                                    }
                                }

                                if (coachStat.unassignedMenus.isNotEmpty()) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Text(
                                        text = "未担当メニュー: ${coachStat.unassignedMenus.joinToString("・")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            CoachRotationViewMode.MATRIX -> {
                if (allCoachNames.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Outlined.Groups,
                        title = "コーチの記録がありません",
                        description = "ステーションに担当コーチを設定すると一覧表が表示されます。"
                    )
                } else {
                    val horizontalScrollState = rememberScrollState()
                    val menuColWidth = 132.dp
                    val coachColWidth = 68.dp

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = AppSpacing.lg,
                            end = AppSpacing.lg,
                            bottom = AppSpacing.lg
                        ),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        item(key = "matrix_hint") {
                            Text(
                                text = "数値は担当回数、「-」は未担当（0回）です。左右にスクロールできます。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = AppSpacing.xs)
                            )
                        }

                        item(key = "matrix_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        MaterialTheme.colorScheme.surfaceContainerLow,
                                        RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
                                    )
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant,
                                        RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
                                    )
                                    .padding(vertical = AppSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "メニュー",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .width(menuColWidth)
                                        .padding(horizontal = AppSpacing.sm),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .horizontalScroll(horizontalScrollState)
                                ) {
                                    allCoachNames.forEach { coachName ->
                                        Text(
                                            text = coachName,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Medium,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .width(coachColWidth)
                                                .padding(horizontal = AppSpacing.xs)
                                        )
                                    }
                                }
                            }
                        }

                        items(
                            items = menuStats,
                            key = { "matrix_${it.title}" }
                        ) { menuStat ->
                            val countByCoach = remember(menuStat.coaches) {
                                menuStat.coaches.associate { it.coachName to it.count }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    .padding(vertical = AppSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = menuStat.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .width(menuColWidth)
                                        .padding(horizontal = AppSpacing.sm)
                                )
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .horizontalScroll(horizontalScrollState),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    allCoachNames.forEach { coachName ->
                                        val count = countByCoach[coachName] ?: 0
                                        Box(
                                            modifier = Modifier
                                                .width(coachColWidth)
                                                .padding(horizontal = AppSpacing.xs),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (count > 0) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                                        .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "${count}回",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                                    )
                                                }
                                            } else {
                                                Text(
                                                    text = "-",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.outline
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
    }
}

@Preview(showBackground = true)
@Composable
private fun PracticeAnalyticsPreview() {
    BaseballScoreSheetTheme {
        PracticeAnalyticsContent(
            snapshot = PracticeAnalyticsSnapshot(
                planCount = 6,
                totalMinutes = 540,
                totalItemCount = 18,
                categoryDistributions = listOf(
                    PracticeCategoryDistribution("攻撃", 200, 6, 200.0 / 540.0),
                    PracticeCategoryDistribution("守備", 240, 8, 240.0 / 540.0),
                    PracticeCategoryDistribution("走塁", 100, 4, 100.0 / 540.0)
                ),
                menuStats = listOf(
                    PracticeMenuStat("シートノック", "守備", 5, 150, 30.0, "2026-12-01"),
                    PracticeMenuStat("フリーバッティング", "攻撃", 4, 140, 35.0, "2026-12-01")
                ),
                allObservedMenus = listOf("アップ", "シートノック", "フリーバッティング"),
                allObservedCategories = listOf("攻撃", "守備", "走塁", "休憩"),
                coachRotationStats = listOf(
                    CoachRotationStat(
                        coachName = "田中コーチ",
                        totalCount = 3,
                        totalMinutes = 45,
                        menus = listOf(CoachRotationMenuStat("ティー打撃", 2, 30, 15.0, "2026-12-01")),
                        unassignedMenus = listOf("内野ノック")
                    )
                ),
                menuCoachRotationStats = listOf(
                    MenuCoachRotationStat(
                        title = "ティー打撃",
                        totalCount = 2,
                        totalMinutes = 30,
                        coaches = listOf(MenuCoachAssignmentStat("田中コーチ", 2, 30, "2026-12-01")),
                        unassignedCoaches = listOf("佐藤コーチ")
                    )
                ),
                allRotationCoachNames = listOf("田中コーチ", "佐藤コーチ")
            ),
            period = PracticeAnalyticsPeriod.LAST_90_DAYS,
            analyticsScope = PracticeAnalyticsScope.ALL_EXPANDED,
            excludeCancelled = true,
            customStart = "",
            customEnd = "",
            excludedMenus = listOf("アップ"),
            excludedCategories = listOf("休憩"),
            onPeriodSelected = {},
            onScopeSelected = {},
            onExcludeCancelledChanged = {},
            onCustomDatesApplied = { _, _ -> },
            onUpdateExclusions = { _, _ -> },
            onBack = {}
        )
    }
}
