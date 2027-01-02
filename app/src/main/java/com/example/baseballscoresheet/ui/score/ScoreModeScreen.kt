package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.ui.components.AppToast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import com.example.baseballscoresheet.ui.icons.outlined.EditNote
import com.example.baseballscoresheet.ui.icons.outlined.Group
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import com.example.baseballscoresheet.GameDetail
import com.example.baseballscoresheet.GameSetup
import com.example.baseballscoresheet.ScoreEntry
import com.example.baseballscoresheet.ScoreTraining
import com.example.baseballscoresheet.FastTranscribe
import com.example.baseballscoresheet.TeamManager
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.data.TeamDivision
import com.example.baseballscoresheet.data.insertPlayerWithCurrentSeason
import com.example.baseballscoresheet.ui.components.DeleteConfirmDialog
import com.example.baseballscoresheet.ui.components.DeleteConfirmFormatter
import com.example.baseballscoresheet.ui.components.DivisionFilterBar
import com.example.baseballscoresheet.ui.components.DivisionTagBadge
import com.example.baseballscoresheet.ui.components.EmptyStateView
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.theme.LocalRefinedUi
import com.example.baseballscoresheet.ui.components.GameOutcomeBadge
import com.example.baseballscoresheet.ui.components.GameOutcomeBadgeLogic
import com.example.baseballscoresheet.ui.components.ResponsiveContentContainer
import com.example.baseballscoresheet.ui.components.ResponsiveMaxWidth
import com.example.baseballscoresheet.ui.components.SeasonFilterBar
import com.example.baseballscoresheet.ui.components.YearMonthSectionHeader
import com.example.baseballscoresheet.ui.components.filterBySeason
import com.example.baseballscoresheet.ui.components.groupByYearMonthDesc
import com.example.baseballscoresheet.ui.components.rememberExpandedYearMonths
import com.example.baseballscoresheet.ui.components.sortedForFilter
import com.example.baseballscoresheet.theme.AppSpacing
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScoreModeScreen(
    repository: DataRepository,
    onItemClick: (NavKey) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val games by repository.games.collectAsState()
    val teams by repository.teams.collectAsState()
    val allPlayers by repository.players.collectAsState()
    val allLineups by repository.lineups.collectAsState()
    val allPitchRecords by repository.pitchRecords.collectAsState()
    val allDivisions by repository.teamDivisions.collectAsState()
    val allSeasons by repository.teamSeasons.collectAsState()
    val myTeamId = remember(teams) { teams.find { it.isMyTeam }?.id }
    val myTeamDivisions = remember(allDivisions, myTeamId) {
        if (myTeamId == null) emptyList()
        else allDivisions
            .filter { it.teamId == myTeamId && it.isActive }
            .sortedWith(compareBy<TeamDivision> { it.sortOrder }.thenBy { it.id })
    }
    var selectedDivisionId by rememberSaveable { mutableStateOf<Long?>(null) }

    val myTeamSeasons = remember(allSeasons, myTeamId) {
        allSeasons
            .filter { myTeamId == null || it.teamId == myTeamId }
            .sortedForFilter()
    }
    val currentSeason = remember(myTeamSeasons) {
        myTeamSeasons.firstOrNull { it.isCurrent } ?: myTeamSeasons.firstOrNull()
    }
    var selectedSeasonId by rememberSaveable { mutableStateOf(currentSeason?.id) }
    var seasonFilterInitialized by rememberSaveable { mutableStateOf(currentSeason != null) }
    LaunchedEffect(currentSeason?.id) {
        if (!seasonFilterInitialized && currentSeason != null) {
            selectedSeasonId = currentSeason.id
            seasonFilterInitialized = true
        }
    }

    val allScoreGames = remember(games) {
        games.filter { it.isScoreSheetGame }
    }
    val scoreGames = remember(allScoreGames, myTeamSeasons, selectedSeasonId, currentSeason, selectedDivisionId) {
        val selectedSeason = myTeamSeasons.firstOrNull { it.id == selectedSeasonId }
        val bySeason = allScoreGames.filterBySeason(
            selectedSeasonId = selectedSeasonId,
            currentSeasonId = currentSeason?.id,
            selectedSeason = selectedSeason,
            dateSelector = { it.date },
            seasonIdSelector = { it.seasonId }
        )
        SeasonLogic.filterGamesByDivision(bySeason, selectedDivisionId)
    }
    val groupedGames = remember(scoreGames) {
        scoreGames.groupByYearMonthDesc { it.date }
    }
    val scoreSummaries = remember(scoreGames, allPitchRecords, myTeamId) {
        GameOutcomeBadgeLogic.buildGameScoreSummaries(
            games = scoreGames,
            pitchRecords = allPitchRecords,
            myTeamId = myTeamId
        )
    }
    val pendingCountsByGame = remember(allPitchRecords) {
        countPendingPlaysByGame(allPitchRecords)
    }
    val expandedMonths = rememberExpandedYearMonths(groupedGames, selectedSeasonId)

    var gameToDelete by remember { mutableStateOf<Game?>(null) }
    var gameToEditRoster by remember { mutableStateOf<Game?>(null) }
    var showTrainingSelectSheet by remember { mutableStateOf(false) }

    if (showTrainingSelectSheet) {
        ScoreTrainingSelectSheet(
            completedScenarioIds = remember(showTrainingSelectSheet) {
                ScoreTrainingProgressStore.loadCompletedIds(context)
            },
            onSelectScenario = { scenarioId ->
                showTrainingSelectSheet = false
                onItemClick(ScoreTraining(scenarioId))
            },
            onDismiss = { showTrainingSelectSheet = false }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("スコア記録") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "戻る")
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = { showTrainingSelectSheet = true },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .height(34.dp)
                    ) {
                        Text(
                            text = "練習",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    IconButton(onClick = { onItemClick(TeamManager) }) {
                        Icon(Icons.AutoMirrored.Outlined.List, contentDescription = "チーム・メンバー管理")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onItemClick(GameSetup) },
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text("新規試合記録") }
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

            Text(
                "試合履歴",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.primary
            )

            if (scoreGames.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    val hasOtherSeasonGames = allScoreGames.isNotEmpty() && selectedSeasonId != null
                    EmptyStateView(
                        icon = Icons.Outlined.EditNote,
                        title = if (hasOtherSeasonGames) "選択中の年度の試合履歴がありません" else "試合履歴がありません",
                        description = if (hasOtherSeasonGames) {
                            "右下の「新規試合記録」から開始するか、上部のフィルタで過去の年度・全年度を表示できます"
                        } else {
                            "右下の「新規試合記録」から記録を開始できます"
                        }
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentPadding = PaddingValues(start = 8.dp, top = 8.dp, end = 8.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(if (LocalRefinedUi.current) 6.dp else 8.dp)
                ) {
                    groupedGames.forEach { section ->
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
                            items(section.items, key = { it.id }) { game ->
                        val refined = LocalRefinedUi.current
                        val homeTeam = teams.find { it.id == game.homeTeamId }
                        val visitorTeam = teams.find { it.id == game.visitorTeamId }
                        val scoreSummary = scoreSummaries[game.id]
                            ?: GameOutcomeBadgeLogic.resolveForGame(game, emptyList(), myTeamId)

                        FlatSectionCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = if (refined) 1.dp else 2.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = AppSpacing.lg,
                                        top = if (refined) 8.dp else AppSpacing.md,
                                        end = AppSpacing.xs,
                                        bottom = if (refined) 8.dp else AppSpacing.md
                                    ),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            if (game.isFinished) {
                                                onItemClick(GameDetail(game.id))
                                            } else {
                                                onItemClick(ScoreEntry(game.id))
                                            }
                                        }
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                        ) {
                                            Text(
                                                text = game.date,
                                                style = if (refined) {
                                                    MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                                                } else {
                                                    MaterialTheme.typography.labelMedium
                                                },
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                            SeasonLogic.resolveDivisionName(game.divisionId, myTeamDivisions, useShortName = true)?.let { divLabel ->
                                                DivisionTagBadge(label = divLabel)
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                                        val pendingCount = pendingCountsByGame[game.id] ?: 0
                                        if (pendingCount > 0) {
                                            PendingPlayBadge(count = pendingCount)
                                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                                        }
                                        GameOutcomeBadge(
                                            badgeType = scoreSummary.badgeType,
                                            compact = true
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(if (refined) 4.dp else AppSpacing.sm))
                                    val matchupText = buildAnnotatedString {
                                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                                            append(visitorTeam?.name ?: "ビジター")
                                        }
                                        withStyle(
                                            SpanStyle(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontWeight = FontWeight.Normal
                                            )
                                        ) {
                                            append(" vs ")
                                        }
                                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                                            append(homeTeam?.name ?: "ホーム")
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = matchupText,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                                        Text(
                                            text = GameOutcomeBadgeLogic.formatScoreText(scoreSummary),
                                            style = if (refined) {
                                                MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum")
                                            } else {
                                                MaterialTheme.typography.titleMedium
                                            },
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                    if (game.location.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Outlined.Info,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                                            Text(
                                                text = game.location,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.width(4.dp))
                                var showCardMenu by remember(game.id) { mutableStateOf(false) }
                                Box {
                                    IconButton(
                                        onClick = { showCardMenu = true }
                                    ) {
                                        Icon(
                                            Icons.Outlined.MoreVert,
                                            contentDescription = "試合メニュー",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showCardMenu,
                                        onDismissRequest = { showCardMenu = false }
                                    ) {
                                        if (!game.isFinished) {
                                            DropdownMenuItem(
                                                text = { Text("高速転記で再開") },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.Outlined.EditNote,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                },
                                                onClick = {
                                                    showCardMenu = false
                                                    onItemClick(FastTranscribe(game.id))
                                                }
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text("登録選手を編集") },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Outlined.Group,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            },
                                            onClick = {
                                                showCardMenu = false
                                                gameToEditRoster = game
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    "試合履歴を削除",
                                                    color = MaterialTheme.colorScheme.error
                                                )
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
                                                gameToDelete = game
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
            }
            }
        }

        // 登録選手編集ダイアログ（試合開始後でも相手チーム・自チームの選手を一覧から修正可能）
        gameToEditRoster?.let { targetGame ->
            val targetLineups = allLineups.filter { it.gameId == targetGame.id }
            val visitorTeam = teams.find { it.id == targetGame.visitorTeamId }
            val homeTeam = teams.find { it.id == targetGame.homeTeamId }
            val visitorLineupIds = targetLineups.filter { it.teamId == targetGame.visitorTeamId }.map { it.playerId }.toSet()
            val homeLineupIds = targetLineups.filter { it.teamId == targetGame.homeTeamId }.map { it.playerId }.toSet()
            val visitorRoster = allPlayers.filter {
                it.teamId == targetGame.visitorTeamId && (!it.isTemporary || it.id in visitorLineupIds)
            }
            val homeRoster = allPlayers.filter {
                it.teamId == targetGame.homeTeamId && (!it.isTemporary || it.id in homeLineupIds)
            }
            val defaultSelectVisitor = visitorTeam?.isMyTeam != true

            GameRosterEditDialog(
                visitorTeam = visitorTeam,
                homeTeam = homeTeam,
                visitorPlayers = visitorRoster,
                homePlayers = homeRoster,
                lineups = targetLineups,
                initialSelectVisitor = defaultSelectVisitor,
                onUpdatePlayer = { player, newName, newNum ->
                    scope.launch {
                        repository.insertPlayerWithCurrentSeason(
                            player.copy(
                                name = newName.trim().ifBlank { player.name },
                                defaultUniformNumber = newNum
                            )
                        )
                        val updatedLineups = targetLineups.map { l ->
                            if (l.playerId == player.id && l.uniformNumber != newNum) {
                                l.copy(uniformNumber = newNum)
                            } else {
                                l
                            }
                        }
                        if (updatedLineups != targetLineups) {
                            repository.insertLineups(updatedLineups)
                        }
                        AppToast.show("選手情報を更新しました")
                    }
                },
                onAddBenchPlayer = { teamId, name, num, isTemp ->
                    scope.launch {
                        val existingCount = allPlayers.count { it.teamId == teamId }
                        val newId = System.currentTimeMillis()
                        val resolvedName = name.trim().ifBlank { "控え#${existingCount + 1}" }
                        repository.insertPlayerWithCurrentSeason(
                            Player(
                                id = newId,
                                teamId = teamId,
                                name = resolvedName,
                                kana = "",
                                defaultUniformNumber = num,
                                throwBat = "右投右打",
                                defaultPosition = "控え",
                                isTemporary = isTemp
                            )
                        )
                        repository.insertLineups(
                            targetLineups + GameLineup(
                                gameId = targetGame.id,
                                playerId = newId,
                                teamId = teamId,
                                battingOrder = 0,
                                position = "控え",
                                isStarter = false
                            )
                        )
                        AppToast.show("控え選手「$resolvedName」を追加しました")
                    }
                },
                onDismiss = { gameToEditRoster = null }
            )
        }

        // 削除確認ダイアログ
        gameToDelete?.let { targetGame ->
            val home = teams.find { it.id == targetGame.homeTeamId }
            val visitor = teams.find { it.id == targetGame.visitorTeamId }
            DeleteConfirmDialog(
                content = DeleteConfirmFormatter.forGame(
                    date = targetGame.date,
                    visitorTeamName = visitor?.name,
                    homeTeamName = home?.name
                ),
                onConfirm = {
                    scope.launch {
                        repository.deleteGame(targetGame.id)
                        gameToDelete = null
                        AppToast.show("試合履歴を削除しました")
                    }
                },
                onDismiss = { gameToDelete = null }
            )
        }
    }
}
