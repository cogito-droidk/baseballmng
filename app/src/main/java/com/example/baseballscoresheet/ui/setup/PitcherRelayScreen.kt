package com.example.baseballscoresheet.ui.setup

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.PitcherRelayCandidate
import com.example.baseballscoresheet.data.PitcherRelayPlan
import com.example.baseballscoresheet.data.PitcherRelaySimulator
import com.example.baseballscoresheet.data.StatsCalculator
import com.example.baseballscoresheet.data.StatsFilterConfig
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.ResponsiveContentContainer
import com.example.baseballscoresheet.ui.components.ResponsiveMaxWidth
import java.util.Locale

/**
 * 投手リレー＆球数制限「自動パズル」シミュレーター画面（#120）。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PitcherRelayScreen(
    repository: DataRepository,
    teamId: Long = 0L,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val teams by repository.teams.collectAsState()
    val players by repository.players.collectAsState()
    val games by repository.games.collectAsState()
    val pitchRecords by repository.pitchRecords.collectAsState()
    val settings by repository.appSettings.collectAsState()

    val myTeam = remember(teams, teamId) {
        if (teamId > 0L) teams.find { it.id == teamId }
        else teams.find { it.isMyTeam } ?: teams.firstOrNull()
    }
    val myTeamId = myTeam?.id
    val myPlayers = remember(players, myTeamId) {
        if (myTeamId != null) {
            players.filter { it.teamId == myTeamId && !it.isTemporary && it.isActive }
        } else {
            emptyList()
        }
    }

    val candidates = remember(teams, players, myPlayers, games, pitchRecords) {
        if (myPlayers.isEmpty()) {
            emptyList()
        } else {
            val snap = StatsCalculator.calculate(
                teams = teams,
                players = players,
                games = games,
                pitchRecords = pitchRecords,
                filter = StatsFilterConfig()
            )
            val pitcherMap = snap.pitchers.associateBy { it.playerId }
            myPlayers.map { p ->
                val st = pitcherMap[p.id]
                val avg = if (st != null && st.outsRecorded >= 3) {
                    (st.pitchCount.toDouble() / (st.outsRecorded / 3.0))
                        .coerceIn(10.0, 35.0)
                } else {
                    PitcherRelaySimulator.DEFAULT_AVG_PITCHES_PER_INNING
                }
                PitcherRelayCandidate(
                    playerId = p.id,
                    name = p.name,
                    avgPitchesPerInning = avg,
                    isAssignedCatcher = p.defaultPosition == "捕手"
                )
            }
        }
    }

    var savedCandidateIds by rememberSaveable { mutableStateOf(LongArray(0)) }
    var candidateSelectionInitialized by rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(candidates) {
        if (!candidateSelectionInitialized && candidates.isNotEmpty()) {
            savedCandidateIds = candidates
                .filter { !it.isAssignedCatcher }
                .take(4)
                .map { it.playerId }
                .toLongArray()
            candidateSelectionInitialized = true
        }
    }
    val selectedCandidateIds: Set<Long> = savedCandidateIds.toSet()
    val setSelectedCandidateIds: (Set<Long>) -> Unit = { updated ->
        savedCandidateIds = updated.toLongArray()
        candidateSelectionInitialized = true
    }
    var selectedInnings by rememberSaveable { mutableIntStateOf(6) }
    var dailyLimit by rememberSaveable { mutableIntStateOf(60) }
    var forbidCatcher by rememberSaveable { mutableStateOf(true) }
    var planTab by rememberSaveable { mutableIntStateOf(0) }

    val selectedCandidates = remember(candidates, savedCandidateIds) {
        val idSet = savedCandidateIds.toSet()
        candidates.filter { it.playerId in idSet }
    }
    val simulation = remember(selectedCandidates, selectedInnings, dailyLimit, forbidCatcher) {
        PitcherRelaySimulator.simulate(
            candidates = selectedCandidates,
            totalInnings = selectedInnings,
            dailyLimit = dailyLimit,
            weeklyLimit = 180,
            forbidPitcherCatcherSameGame = forbidCatcher
        )
    }
    val activePlan = if (planTab == 0) simulation.planA else simulation.planB

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "投手リレー自動パズル",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "戻る"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        ResponsiveContentContainer(
            maxWidth = ResponsiveMaxWidth.Form,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    Text(
                        text = "大会ルール目安（登録大会 ${settings.tournamentRules.size}件）",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        listOf(5, 6, 7).forEach { inn ->
                            FilterChip(
                                selected = selectedInnings == inn,
                                onClick = { selectedInnings = inn },
                                label = { Text("${inn}回") }
                            )
                        }
                        listOf(50, 60, 70).forEach { limit ->
                            FilterChip(
                                selected = dailyLimit == limit,
                                onClick = { dailyLimit = limit },
                                label = { Text("1日${limit}球") }
                            )
                        }
                    }
                    FilterChip(
                        selected = forbidCatcher,
                        onClick = { forbidCatcher = !forbidCatcher },
                        label = { Text("同一試合の投手・捕手兼任NG") }
                    )
                }
            }

            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    Text(
                        text = "今日の登板候補（${selectedCandidateIds.size}名）",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        candidates.forEach { c ->
                            val checked = c.playerId in selectedCandidateIds
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (checked) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier.clickable {
                                    setSelectedCandidateIds(
                                        if (checked) {
                                            selectedCandidateIds - c.playerId
                                        } else {
                                            selectedCandidateIds + c.playerId
                                        }
                                    )
                                }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(end = 8.dp)
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { isChecked ->
                                            setSelectedCandidateIds(
                                                if (isChecked) {
                                                    selectedCandidateIds + c.playerId
                                                } else {
                                                    selectedCandidateIds - c.playerId
                                                }
                                            )
                                        }
                                    )
                                    Text(
                                        text = if (c.isAssignedCatcher) "${c.name}(捕)" else c.name,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf("プランA（標準）", "プランB（初回25球超）").forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = planTab == idx,
                        onClick = { planTab = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                        label = { Text(label) }
                    )
                }
            }

            RelayPlanCard(plan = activePlan)
            Spacer(modifier = Modifier.height(16.dp))
        }
        }
    }
}

@Composable
private fun RelayPlanCard(plan: PitcherRelayPlan) {
    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Text(
                text = plan.label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            plan.warnings.forEach { warn ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "⚠ $warn",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
            if (plan.segments.isEmpty()) {
                Text(
                    text = "登板候補を選択すると継投案を自動生成します。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                plan.segments.forEach { seg ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.sm),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "${seg.inningLabel}：${seg.playerName}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = String.format(Locale.US, "残球数余裕: %d球", seg.remainingDailyPitches),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "約${seg.estimatedPitches}球",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}
