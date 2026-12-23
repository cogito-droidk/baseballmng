package com.example.baseballscoresheet.ui.setup

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import com.example.baseballscoresheet.theme.LocalIsDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.outlined.Add
import com.example.baseballscoresheet.ui.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.LineupPlan
import com.example.baseballscoresheet.theme.BallGreen
import com.example.baseballscoresheet.theme.TBallBadgeBg
import com.example.baseballscoresheet.theme.TBallBadgeFg
import com.example.baseballscoresheet.theme.TossBallBadgeBg
import com.example.baseballscoresheet.theme.TossBallBadgeFg
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.EmptyStateView
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.components.ResponsiveContentContainer
import com.example.baseballscoresheet.ui.components.ResponsiveMaxWidth
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.data.TeamDivision
import com.example.baseballscoresheet.ui.components.CalendarDatePickerDialog
import com.example.baseballscoresheet.ui.components.DivisionFilterBar
import com.example.baseballscoresheet.ui.components.DivisionSingleSelectRow
import com.example.baseballscoresheet.ui.components.DivisionTagBadge
import com.example.baseballscoresheet.ui.components.SeasonFilterBar
import com.example.baseballscoresheet.ui.components.YearMonthSectionHeader
import com.example.baseballscoresheet.ui.components.filterBySeason
import com.example.baseballscoresheet.ui.components.groupByYearMonthDesc
import com.example.baseballscoresheet.ui.components.sortedForFilter
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.*
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext

private val lineupPlanJson = Json { ignoreUnknownKeys = true }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LineupPlanListScreen(
    repository: DataRepository,
    onNavigateToSimulator: (planId: Long, teamId: Long) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val isDark = LocalIsDarkTheme.current
    val context = LocalContext.current

    val teams by repository.teams.collectAsState()
    val lineupPlans by repository.lineupPlans.collectAsState()
    val teamSeasons by repository.teamSeasons.collectAsState()
    val allDivisions by repository.teamDivisions.collectAsState()
    // スタメン検討は自チーム専用（敵チームのプランは除外）
    val myTeam = teams.find { it.isMyTeam }
    val myTeamIds = remember(teams) { teams.filter { it.isMyTeam }.map { it.id }.toSet() }
    val myTeamDivisions = remember(allDivisions, myTeamIds) {
        allDivisions
            .filter { (myTeamIds.isEmpty() || it.teamId in myTeamIds) && it.isActive }
            .sortedWith(compareBy<TeamDivision> { it.sortOrder }.thenBy { it.id })
    }
    var selectedDivisionId by rememberSaveable { mutableStateOf<Long?>(null) }
    val myTeamSeasons = remember(teamSeasons, myTeamIds) {
        teamSeasons
            .filter { myTeamIds.isEmpty() || it.teamId in myTeamIds }
            .sortedForFilter()
    }
    val currentSeason = remember(myTeamSeasons) {
        myTeamSeasons.firstOrNull { it.isCurrent } ?: myTeamSeasons.firstOrNull()
    }
    val seasonNameMap = remember(myTeamSeasons) {
        myTeamSeasons.associate { it.id to it.name }
    }
    // null = 全年度, 非null = 特定年度ID（初期表示は今年度＝現在年度を1フレーム目から確定）
    var selectedSeasonId by rememberSaveable { mutableStateOf(currentSeason?.id) }
    var seasonFilterInitialized by rememberSaveable { mutableStateOf(currentSeason != null) }
    LaunchedEffect(currentSeason?.id) {
        if (!seasonFilterInitialized && currentSeason != null) {
            selectedSeasonId = currentSeason.id
            seasonFilterInitialized = true
        }
    }

    val allMyTeamPlans = remember(lineupPlans, myTeamIds) {
        if (myTeamIds.isEmpty()) lineupPlans else lineupPlans.filter { it.teamId in myTeamIds }
    }
    val myTeamPlans = remember(allMyTeamPlans, myTeamSeasons, selectedSeasonId, currentSeason, selectedDivisionId) {
        val selectedSeason = myTeamSeasons.firstOrNull { it.id == selectedSeasonId }
        val bySeason = allMyTeamPlans.filterBySeason(
            selectedSeasonId = selectedSeasonId,
            currentSeasonId = currentSeason?.id,
            selectedSeason = selectedSeason,
            dateSelector = { it.date },
            seasonIdSelector = { it.seasonId }
        )
        SeasonLogic.filterLineupPlansByDivision(bySeason, selectedDivisionId)
    }
    val groupedPlans = remember(myTeamPlans) {
        myTeamPlans.groupByYearMonthDesc { it.date }
    }
    val expandedMonths = remember {
        mutableStateMapOf<String, Boolean>().apply {
            groupedPlans.firstOrNull()?.key?.let { put(it, true) }
        }
    }
    LaunchedEffect(groupedPlans, selectedSeasonId) {
        val latestKey = groupedPlans.firstOrNull()?.key
        if (latestKey != null && groupedPlans.none { expandedMonths[it.key] == true }) {
            expandedMonths[latestKey] = true
        }
    }
    val lineups by repository.lineups.collectAsState()
    val allPlayers by repository.players.collectAsState()
    val lineupsByPlanId = remember(lineups) { lineups.groupBy { it.gameId } }
    val playerCountByTeamId = remember(allPlayers) { allPlayers.groupingBy { it.teamId }.eachCount() }

    // 新規・コピー作成ダイアログの状態
    var showCreateDialog by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var copySourcePlan by remember { mutableStateOf<LineupPlan?>(null) }
    var newDate by remember { mutableStateOf(SimpleDateFormat("yyyy-MM-dd", Locale.JAPAN).format(Date())) }
    var newTitle by remember { mutableStateOf("") }
    var newTeamId by remember { mutableStateOf<Long?>(myTeam?.id) }
    var newIsTeeBall by remember { mutableStateOf(false) }
    var newIsTossBall by remember { mutableStateOf(false) }
    var newDivisionId by remember { mutableStateOf<Long?>(null) }

    // myTeamが後から確定した場合に導入
    LaunchedEffect(myTeam) {
        if (newTeamId == null && myTeam != null) newTeamId = myTeam.id
    }

    // 削除確認・共有ダイアログ
    var planToDelete by remember { mutableStateOf<LineupPlan?>(null) }
    var planToShare by remember { mutableStateOf<LineupPlan?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("スタメン検討") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "戻る")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    copySourcePlan = null
                    newDate = SimpleDateFormat("yyyy-MM-dd", Locale.JAPAN).format(Date())
                    newTitle = ""
                    newTeamId = myTeam?.id ?: teams.firstOrNull()?.id
                    newIsTeeBall = false
                    newIsTossBall = false
                    newDivisionId = selectedDivisionId
                    showCreateDialog = true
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
            // 年度フィルタチップ行（デフォルトは今年度／過去年度や全年度も切替可能）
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

            if (myTeamPlans.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    val hasOtherSeasonPlans = allMyTeamPlans.isNotEmpty() && selectedSeasonId != null
                    EmptyStateView(
                        icon = Icons.AutoMirrored.Outlined.Assignment,
                        title = if (hasOtherSeasonPlans) "選択中の年度のスタメンプランがありません" else "スタメンプランがありません",
                        description = if (hasOtherSeasonPlans) {
                            "右下の「新規作成」から作成するか、上部のフィルタで過去の年度・全年度を表示できます"
                        } else {
                            "右下の「新規作成」ボタンから作成してください"
                        }
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, top = 8.dp, end = 12.dp, bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                groupedPlans.forEach { section ->
                    val isExpanded = expandedMonths[section.key] == true
                    item(key = "header_${section.key}") {
                        YearMonthSectionHeader(
                            label = section.label,
                            count = section.items.size,
                            expanded = isExpanded,
                            onToggle = { expandedMonths[section.key] = !isExpanded }
                        )
                    }
                    if (isExpanded) {
                        items(section.items, key = { plan -> plan.id }) { plan ->
                    val planLineups = lineupsByPlanId[plan.id].orEmpty()
                    val attendanceCount = if (planLineups.isEmpty()) {
                        playerCountByTeamId[plan.teamId] ?: 0
                    } else {
                        planLineups.count { it.position != "休み" }
                    }

                    // プランカード（装飾グラデーションを廃しフラットな線区切りカードに統一）
                    FlatSectionCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onNavigateToSimulator(plan.id, plan.teamId) }
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        if (selectedSeasonId == null) {
                                            val seasonLabel = plan.seasonId?.let { seasonNameMap[it] }
                                            if (!seasonLabel.isNullOrBlank()) {
                                                NeutralTag(text = seasonLabel)
                                                Spacer(modifier = Modifier.width(8.dp))
                                            }
                                        }
                                        SeasonLogic.resolveDivisionName(plan.divisionId, myTeamDivisions, useShortName = true)?.let { divLabel ->
                                            DivisionTagBadge(label = divLabel)
                                            Spacer(modifier = Modifier.width(8.dp))
                                        }
                                        if (plan.isTeeBall) {
                                            NeutralTag(text = "Tボール", dotColor = BallGreen)
                                            Spacer(modifier = Modifier.width(8.dp))
                                        } else if (plan.isTossBall) {
                                            NeutralTag(text = "トスボール", dotColor = TossBallBadgeFg)
                                            Spacer(modifier = Modifier.width(8.dp))
                                        }
                                        Text(
                                            text = plan.date,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "出席 $attendanceCount 名",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        // コピー作成ボタン（練習メニュー一覧と統一）
                                        IconButton(
                                            onClick = {
                                                copySourcePlan = plan
                                                newDate = SimpleDateFormat("yyyy-MM-dd", Locale.JAPAN).format(Date())
                                                newTitle = if (plan.title.isNotBlank()) "${plan.title} (コピー)" else "コピー"
                                                newTeamId = plan.teamId
                                                newIsTeeBall = plan.isTeeBall
                                                newIsTossBall = plan.isTossBall
                                                newDivisionId = plan.divisionId
                                                showCreateDialog = true
                                            },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.ContentCopy,
                                                contentDescription = "このプランをコピーして新規作成",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }

                                        // 共有ボタン
                                        IconButton(
                                            onClick = { planToShare = plan },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.Share,
                                                contentDescription = "スタメン画像・テキストを共有",
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }

                                        // 削除ボタン
                                        IconButton(
                                            onClick = { planToDelete = plan },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.Delete,
                                                contentDescription = "削除",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(2.dp))

                                Text(
                                    text = plan.title.ifBlank { "（タイトルなし）" },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                val displayNotes = remember(plan.subNotes) {
                                    val trimmed = plan.subNotes.trim()
                                    if (trimmed.startsWith("[{")) {
                                        val count = trimmed.split("\"id\"").size - 1
                                        if (count > 0) "途中交代・作戦: ${count}件登録あり" else ""
                                    } else if (trimmed == "{}" || trimmed == "[]" || trimmed == "null" || trimmed.isBlank()) {
                                        ""
                                    } else {
                                        trimmed
                                    }
                                }

                                if (displayNotes.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Surface(
                                        color = if (isDark) Color(0xFF1B5E20).copy(alpha = 0.25f) else Color(0xFFE8F5E9),
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(0.5.dp, if (isDark) Color(0xFF81C784).copy(alpha = 0.3f) else Color(0xFF81C784).copy(alpha = 0.4f))
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = displayNotes,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isDark) Color(0xFF81C784) else Color(0xFF2E7D32),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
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
        }

        // 新規・コピー作成ダイアログ
        if (showCreateDialog) {
            val sourcePlan = copySourcePlan
            AppFormBottomSheet(
                title = if (sourcePlan != null) "スタメンプランをコピー作成" else "新規スタメンプラン作成",
                onDismiss = {
                    showCreateDialog = false
                    copySourcePlan = null
                },
                confirmText = if (sourcePlan != null) "コピーして開く" else "作成して開く",
                confirmEnabled = newTeamId != null && newDate.isNotBlank(),
                onConfirm = {
                    val tid = newTeamId ?: return@AppFormBottomSheet
                    if (newDate.isBlank()) return@AppFormBottomSheet
                    scope.launch {
                        val planId = System.currentTimeMillis()
                        val plan = LineupPlan(
                            id = planId,
                            teamId = tid,
                            date = newDate,
                            title = newTitle,
                            createdAt = planId,
                            subNotes = sourcePlan?.subNotes ?: "",
                            isTeeBall = newIsTeeBall,
                            isTossBall = newIsTossBall,
                            seasonId = currentSeason?.id,
                            divisionId = newDivisionId
                        )
                        repository.insertLineupPlan(plan)
                        if (sourcePlan != null) {
                            val copiedLineups = lineups
                                .filter { it.gameId == sourcePlan.id }
                                .map { it.copy(gameId = planId) }
                            if (copiedLineups.isNotEmpty()) {
                                repository.insertPlanLineups(planId, copiedLineups)
                            }
                            Toast.makeText(context, "スタメンプランをコピーしました", Toast.LENGTH_SHORT).show()
                        }
                        showCreateDialog = false
                        copySourcePlan = null
                        // 作成後すぐにシミュレータへ遷移
                        onNavigateToSimulator(planId, tid)
                    }
                }
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 日付入力
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDatePicker = true }
                    ) {
                        OutlinedTextField(
                            value = newDate,
                            onValueChange = {},
                            readOnly = true,
                            enabled = false,
                            label = { Text("日付 (YYYY-MM-DD)") },
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                disabledTextColor = MaterialTheme.colorScheme.onSurface,
                                disabledBorderColor = MaterialTheme.colorScheme.outline,
                                disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    // タイトル・メモ
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        label = { Text("タイトル・メモ (例: 練習試合用・1番変更案)") },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        maxLines = 3
                    )
                    // 試合ルール形式
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text("試合形式:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = !newIsTeeBall && !newIsTossBall,
                                onClick = {
                                    newIsTeeBall = false
                                    newIsTossBall = false
                                },
                                label = { Text("通常(9人)") }
                            )
                            FilterChip(
                                selected = newIsTeeBall,
                                onClick = {
                                    newIsTeeBall = true
                                    newIsTossBall = false
                                },
                                label = { Text("Tボール(10人)") }
                            )
                            FilterChip(
                                selected = newIsTossBall,
                                onClick = {
                                    newIsTeeBall = false
                                    newIsTossBall = true
                                },
                                label = { Text("トスボール(10人)") }
                            )
                        }

                        if (myTeamDivisions.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "部門・クラス",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            DivisionSingleSelectRow(
                                divisions = myTeamDivisions,
                                selectedDivisionId = newDivisionId,
                                onSelect = { newDivisionId = it }
                            )
                        }
                    }
                }
            }
        }

        // 共有ダイアログ
        planToShare?.let { plan ->
            val shareTeam = teams.find { it.id == plan.teamId }
            val shareTeamPlayers = allPlayers.filter { it.teamId == plan.teamId }
            val shareLineups = lineups.filter { it.gameId == plan.id }
            val shareSubSteps = remember(plan.subNotes) {
                try {
                    val trimmed = plan.subNotes.trim()
                    if (trimmed.startsWith("[")) {
                        lineupPlanJson.decodeFromString<List<SubStep>>(trimmed)
                    } else {
                        emptyList()
                    }
                } catch (_: Exception) {
                    emptyList()
                }
            }
            val useDh = remember(shareLineups) {
                shareLineups.any { it.isStarter && it.position == "ＤＨ" }
            }
            LineupShareDialog(
                teamName = shareTeam?.name ?: "自チーム",
                planTitle = plan.title.ifBlank { "スタメンプラン" },
                planDate = plan.date,
                inningLabel = "スタメン",
                lineups = shareLineups,
                teamPlayers = shareTeamPlayers,
                subSteps = shareSubSteps,
                useDH = useDh,
                isTeeBall = plan.isTeeBall,
                isTossBall = plan.isTossBall,
                onDismiss = { planToShare = null }
            )
        }

        // 削除確認ダイアログ
        planToDelete?.let { plan ->
            AlertDialog(
                onDismissRequest = { planToDelete = null },
                title = { Text("プランの削除") },
                text = {
                    Text("「${plan.date} ${plan.title.ifBlank { "（タイトルなし）" }}」を削除しますか？\nスタメンデータも一緒に削除されます。")
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            scope.launch {
                                repository.deleteLineupPlan(plan.id)
                                planToDelete = null
                            }
                        }
                    ) {
                        Text("削除", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { planToDelete = null }) {
                        Text("キャンセル")
                    }
                }
            )
        }

        if (showDatePicker) {
            CalendarDatePickerDialog(
                initialDate = newDate,
                onDateSelected = { newDate = it },
                onDismiss = { showDatePicker = false }
            )
        }
    }
}
