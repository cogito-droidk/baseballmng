package com.example.baseballscoresheet.ui.practice

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import com.example.baseballscoresheet.ui.icons.filled.EventBusy
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import com.example.baseballscoresheet.ui.icons.outlined.BarChart
import com.example.baseballscoresheet.ui.icons.outlined.CalendarToday
import com.example.baseballscoresheet.ui.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import com.example.baseballscoresheet.ui.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Share
import com.example.baseballscoresheet.ui.icons.outlined.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.PracticePlan
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.EmptyStateView
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.components.ResponsiveContentContainer
import com.example.baseballscoresheet.ui.components.ResponsiveMaxWidth
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.data.TeamDivision
import com.example.baseballscoresheet.ui.components.DivisionFilterBar
import com.example.baseballscoresheet.ui.components.DivisionTagBadge
import com.example.baseballscoresheet.ui.components.SeasonFilterBar
import com.example.baseballscoresheet.ui.components.YearMonthSectionHeader
import com.example.baseballscoresheet.ui.components.filterBySeason
import com.example.baseballscoresheet.ui.components.groupByYearMonthDesc
import com.example.baseballscoresheet.ui.components.rememberExpandedYearMonths
import com.example.baseballscoresheet.ui.components.sortedForFilter
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PracticePlanListScreen(
    repository: DataRepository,
    onNavigateToEdit: (planId: Long, teamId: Long, isCopy: Boolean) -> Unit,
    onNavigateToView: (planId: Long, teamId: Long) -> Unit = { planId, teamId ->
        onNavigateToEdit(planId, teamId, false)
    },
    onNavigateToAnalytics: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val teams by repository.teams.collectAsState()
    val myTeam = teams.find { it.isMyTeam } ?: teams.firstOrNull()
    val teamId = myTeam?.id ?: 1L
    val teamName = myTeam?.name ?: "自チーム"

    val practicePlans by repository.practicePlans.collectAsState()
    val teamSeasons by repository.teamSeasons.collectAsState()
    val allDivisions by repository.teamDivisions.collectAsState()
    val allPlayers by repository.players.collectAsState()

    val myTeamDivisions = remember(allDivisions, teamId) {
        allDivisions
            .filter { it.teamId == teamId && it.isActive }
            .sortedWith(compareBy<TeamDivision> { it.sortOrder }.thenBy { it.id })
    }
    var selectedDivisionId by rememberSaveable { mutableStateOf<Long?>(null) }

    val myTeamSeasons = remember(teamSeasons, teamId) {
        teamSeasons.filter { it.teamId == teamId }.sortedForFilter()
    }
    val currentSeason = remember(myTeamSeasons) {
        myTeamSeasons.firstOrNull { it.isCurrent } ?: myTeamSeasons.firstOrNull()
    }
    val seasonNameMap = remember(myTeamSeasons) {
        myTeamSeasons.associate { it.id to it.name }
    }
    var selectedSeasonId by rememberSaveable { mutableStateOf(currentSeason?.id) }
    var seasonFilterInitialized by rememberSaveable { mutableStateOf(currentSeason != null) }
    LaunchedEffect(currentSeason?.id) {
        if (!seasonFilterInitialized && currentSeason != null) {
            selectedSeasonId = currentSeason.id
            seasonFilterInitialized = true
        }
    }

    var showCancelledPlans by rememberSaveable { mutableStateOf(false) }

    val allTeamPlans = remember(practicePlans, teamId) {
        practicePlans.filter { it.teamId == teamId }.sortedByDescending { it.date }
    }
    val seasonAndDivisionPlans = remember(allTeamPlans, myTeamSeasons, selectedSeasonId, currentSeason, selectedDivisionId) {
        val selectedSeason = myTeamSeasons.firstOrNull { it.id == selectedSeasonId }
        val bySeason = allTeamPlans.filterBySeason(
            selectedSeasonId = selectedSeasonId,
            currentSeasonId = currentSeason?.id,
            selectedSeason = selectedSeason,
            dateSelector = { it.date },
            seasonIdSelector = { it.seasonId }
        )
        SeasonLogic.filterPracticePlansByDivision(bySeason, selectedDivisionId)
    }
    val cancelledCount = remember(seasonAndDivisionPlans) {
        seasonAndDivisionPlans.count { it.isCancelled }
    }
    val teamPlans = remember(seasonAndDivisionPlans, showCancelledPlans) {
        if (showCancelledPlans) seasonAndDivisionPlans else seasonAndDivisionPlans.filter { !it.isCancelled }
    }
    val groupedPlans = remember(teamPlans) {
        teamPlans.groupByYearMonthDesc { it.date }
    }
    val expandedMonths = rememberExpandedYearMonths(groupedPlans, selectedSeasonId)

    var planToDelete by remember { mutableStateOf<PracticePlan?>(null) }
    var planToShare by remember { mutableStateOf<PracticePlan?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("練習メニュー") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "戻る")
                    }
                },
                actions = {
                    IconButton(onClick = onNavigateToAnalytics) {
                        Icon(
                            imageVector = Icons.Outlined.BarChart,
                            contentDescription = "練習メニュー分布・振り返り"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    onNavigateToEdit(0L, teamId, false)
                },
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text("新規作成") }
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
            SeasonFilterBar(
                seasons = myTeamSeasons,
                selectedSeasonId = selectedSeasonId,
                onSeasonSelected = { selectedSeasonId = it }
            )
            DivisionFilterBar(
                divisions = myTeamDivisions,
                selectedDivisionId = selectedDivisionId,
                onDivisionSelected = { selectedDivisionId = it }
            )
            if (cancelledCount > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.lg, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = showCancelledPlans,
                        onClick = { showCancelledPlans = !showCancelledPlans },
                        label = {
                            Text(
                                text = "中止を表示 ($cancelledCount)",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        },
                        leadingIcon = if (showCancelledPlans) {
                            {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        } else null,
                        modifier = Modifier.height(30.dp)
                    )
                }
            }
            if (teamPlans.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    val hasOnlyCancelledPlans = cancelledCount > 0 && !showCancelledPlans
                    val hasOtherSeasonPlans = allTeamPlans.isNotEmpty() && selectedSeasonId != null
                    EmptyStateView(
                        icon = Icons.Outlined.CalendarToday,
                        title = when {
                            hasOnlyCancelledPlans -> "中止以外の練習計画がありません"
                            hasOtherSeasonPlans -> "選択中の年度の練習計画がありません"
                            else -> "練習計画がまだありません"
                        },
                        description = when {
                            hasOnlyCancelledPlans -> "中止にした練習が${cancelledCount}件あります。上部の「中止を表示」から確認できます"
                            hasOtherSeasonPlans -> "右下の「新規作成」から作成するか、上部のフィルタで過去の年度・全年度を表示できます"
                            else -> "右下の「新規作成」から練習計画を作成できます"
                        }
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentPadding = PaddingValues(start = 8.dp, top = 4.dp, end = 8.dp, bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    groupedPlans.forEach { section ->
                        val isExpanded = expandedMonths[section.key] == true
                        item(key = "header_${section.key}") {
                            YearMonthSectionHeader(
                                label = section.label,
                                count = section.items.size,
                                expanded = isExpanded,
                                onToggle = { expandedMonths[section.key] = !isExpanded },
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                        if (isExpanded) {
                            items(section.items, key = { it.id }) { plan ->
                        FlatSectionCard(
                            onClick = { onNavigateToEdit(plan.id, teamId, false) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (selectedSeasonId == null) {
                                            val seasonLabel = plan.seasonId?.let { seasonNameMap[it] }
                                            if (!seasonLabel.isNullOrBlank()) {
                                                NeutralTag(text = seasonLabel)
                                            }
                                        }
                                        NeutralTag(
                                            text = plan.date,
                                            accent = !plan.isCancelled
                                        )
                                        SeasonLogic.resolveDivisionNames(plan.divisionIds, myTeamDivisions, useShortName = true).forEach { divLabel ->
                                            DivisionTagBadge(label = divLabel)
                                        }
                                        if (plan.isCancelled) {
                                            NeutralTag(text = "中止")
                                        }
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        // 閲覧モード表示ボタン
                                        IconButton(
                                            onClick = {
                                                onNavigateToView(plan.id, teamId)
                                            },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Visibility,
                                                contentDescription = "閲覧モードで表示",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }

                                        // 共有・出力メニューボタン
                                        IconButton(
                                            onClick = { planToShare = plan },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.Share,
                                                contentDescription = "共有メニュー",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }

                                        // その他の操作（中止・コピー・削除）をオーバーフローメニューへ集約
                                        var showCardMenu by remember { mutableStateOf(false) }
                                        Box {
                                            IconButton(
                                                onClick = { showCardMenu = true },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(
                                                    Icons.Outlined.MoreVert,
                                                    contentDescription = "その他の操作",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = showCardMenu,
                                                onDismissRequest = { showCardMenu = false }
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("コピーして新規作成") },
                                                    leadingIcon = {
                                                        Icon(Icons.Outlined.ContentCopy, contentDescription = null)
                                                    },
                                                    onClick = {
                                                        showCardMenu = false
                                                        onNavigateToEdit(plan.id, teamId, true)
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(if (plan.isCancelled) "中止マークを解除" else "中止（雨天等）にする")
                                                    },
                                                    leadingIcon = {
                                                        Icon(
                                                            imageVector = if (plan.isCancelled) Icons.Filled.EventBusy else Icons.Outlined.EventBusy,
                                                            contentDescription = null
                                                        )
                                                    },
                                                    onClick = {
                                                        showCardMenu = false
                                                        scope.launch {
                                                            val next = !plan.isCancelled
                                                            repository.insertPracticePlan(plan.copy(isCancelled = next))
                                                            Toast.makeText(
                                                                context,
                                                                if (next) "中止にしました（既定では一覧から非表示・集計除外）" else "中止マークを解除しました",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                        }
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = {
                                                        Text("削除", color = MaterialTheme.colorScheme.error)
                                                    },
                                                    leadingIcon = {
                                                        Icon(
                                                            Icons.Outlined.Delete,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.error
                                                        )
                                                    },
                                                    onClick = {
                                                        showCardMenu = false
                                                        planToDelete = plan
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    text = plan.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                Spacer(modifier = Modifier.height(4.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${plan.startTime} 〜 ${plan.endTime}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "メニュー ${plan.items.size}件",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (plan.participatingCoachNames.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "指導者: ${plan.participatingCoachNames.joinToString(", ")}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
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

        // 削除確認ダイアログ
        planToDelete?.let { plan ->
            AlertDialog(
                onDismissRequest = { planToDelete = null },
                title = { Text("練習計画の削除") },
                text = { Text("「${plan.date} ${plan.title}」を削除しますか？\n（削除したデータは復元できません）") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            scope.launch {
                                repository.deletePracticePlan(plan.id)
                                planToDelete = null
                                Toast.makeText(context, "練習計画を削除しました", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("削除")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { planToDelete = null }) {
                        Text("キャンセル")
                    }
                }
            )
        }

        // 練習メニュー画像共有ダイアログ
        planToShare?.let { plan ->
            PracticeShareDialog(
                plan = plan,
                teamName = teamName,
                allPlayers = allPlayers,
                onDismiss = { planToShare = null }
            )
        }
    }
}
