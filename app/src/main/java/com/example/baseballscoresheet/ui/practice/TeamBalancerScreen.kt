package com.example.baseballscoresheet.ui.practice

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.AttendanceStatus
import com.example.baseballscoresheet.data.BalancedPlayerEntry
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.PlayerAbilityCalculator
import com.example.baseballscoresheet.data.StatsCalculator
import com.example.baseballscoresheet.data.StatsFilterConfig
import com.example.baseballscoresheet.data.TeamBalanceResult
import com.example.baseballscoresheet.data.TeamBalancerLogic
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.AppToast
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TeamBalancerScreen(
    repository: DataRepository,
    initialAttendanceId: Long = 0L,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val teams by repository.teams.collectAsState()
    val players by repository.players.collectAsState()
    val games by repository.games.collectAsState()
    val pitchRecords by repository.pitchRecords.collectAsState()
    val lineups by repository.lineups.collectAsState()
    val substitutions by repository.substitutions.collectAsState()
    val attendanceRecords by repository.attendanceRecords.collectAsState()

    val myTeam = remember(teams) { teams.find { it.isMyTeam } ?: teams.firstOrNull() }
    val myTeamId = myTeam?.id
    val myPlayers = remember(players, myTeamId) {
        if (myTeamId != null) {
            players.filter { it.teamId == myTeamId && !it.isTemporary && it.isActive }
        } else {
            emptyList()
        }
    }

    val allEntries = remember(
        teams, players, myPlayers, games, pitchRecords, lineups, substitutions, attendanceRecords
    ) {
        if (myPlayers.isEmpty()) {
            emptyList()
        } else {
            val filter = StatsFilterConfig()
            val snapshot = StatsCalculator.calculate(
                teams = teams,
                players = players,
                games = games,
                pitchRecords = pitchRecords,
                filter = filter
            )
            val profiles = PlayerAbilityCalculator.calculateAll(
                teams = teams,
                players = players,
                games = games,
                pitchRecords = pitchRecords,
                lineups = lineups,
                substitutions = substitutions,
                attendanceRecords = attendanceRecords,
                filter = filter,
                snapshot = snapshot
            )
            TeamBalancerLogic.buildEntries(myPlayers, profiles)
        }
    }

    var selectedAttendanceId by rememberSaveable { mutableLongStateOf(initialAttendanceId) }
    var selectedIds by remember(allEntries) {
        mutableStateOf(allEntries.map { it.playerId }.toSet())
    }
    var balanceBattery by rememberSaveable { mutableStateOf(true) }
    var seed by rememberSaveable { mutableLongStateOf(1L) }
    var attendanceExpanded by remember { mutableStateOf(false) }

    val sortedAttendance = remember(attendanceRecords, myTeamId) {
        attendanceRecords
            .filter { myTeamId == null || it.teamId == myTeamId }
            .sortedWith(compareByDescending { "${it.date}_${it.id}" })
            .take(15)
    }

    LaunchedEffect(selectedAttendanceId, sortedAttendance, allEntries) {
        if (selectedAttendanceId > 0L) {
            val rec = sortedAttendance.find { it.id == selectedAttendanceId }
            if (rec != null) {
                val present = rec.playerStatuses
                    .filterValues { it == AttendanceStatus.PRESENT }
                    .keys
                val validPresent = allEntries.map { it.playerId }.toSet().intersect(present)
                if (validPresent.isNotEmpty()) {
                    selectedIds = validPresent
                }
            }
        }
    }

    val targetEntries = remember(allEntries, selectedIds) {
        allEntries.filter { it.playerId in selectedIds }
    }
    val result = remember(targetEntries, seed, balanceBattery) {
        TeamBalancerLogic.balanceTeams(
            players = targetEntries,
            seed = seed,
            balanceBattery = balanceBattery
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "紅白戦 チーム分けガチャ",
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "戻る"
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
                    if (sortedAttendance.isNotEmpty()) {
                        val attLabel = sortedAttendance.find { it.id == selectedAttendanceId }?.let { rec ->
                            "${rec.date} ${rec.title.ifBlank { "出欠記録" }}"
                        } ?: "全メンバーから手動選択"
                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = attLabel,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("出欠から参加メンバーを読み込み") },
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.ArrowDropDown,
                                        contentDescription = "出欠記録を選択"
                                    )
                                },
                                shape = AppInputFieldShape,
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .clickable { attendanceExpanded = true }
                            )
                            DropdownMenu(
                                expanded = attendanceExpanded,
                                onDismissRequest = { attendanceExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("全メンバーから手動選択") },
                                    onClick = {
                                        selectedAttendanceId = 0L
                                        selectedIds = allEntries.map { it.playerId }.toSet()
                                        attendanceExpanded = false
                                    }
                                )
                                sortedAttendance.forEach { rec ->
                                    val presentCount = rec.playerStatuses.count { it.value == AttendanceStatus.PRESENT }
                                    DropdownMenuItem(
                                        text = {
                                            Text("${rec.date} ${rec.title.ifBlank { "出欠" }}（参加${presentCount}名）")
                                        },
                                        onClick = {
                                            selectedAttendanceId = rec.id
                                            attendanceExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "参加対象: ${selectedIds.size}名",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row {
                            TextButton(onClick = { selectedIds = allEntries.map { it.playerId }.toSet() }) {
                                Text("全選択")
                            }
                            TextButton(onClick = { selectedIds = emptySet() }) {
                                Text("解除")
                            }
                        }
                    }

                    FilterChip(
                        selected = balanceBattery,
                        onClick = { balanceBattery = !balanceBattery },
                        label = { Text("バッテリー（投・捕）の偏りを抑える") }
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        allEntries.forEach { entry ->
                            val checked = entry.playerId in selectedIds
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
                                    selectedIds = if (checked) {
                                        selectedIds - entry.playerId
                                    } else {
                                        selectedIds + entry.playerId
                                    }
                                }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(end = 8.dp)
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { isChecked ->
                                            selectedIds = if (isChecked) {
                                                selectedIds + entry.playerId
                                            } else {
                                                selectedIds - entry.playerId
                                            }
                                        }
                                    )
                                    Text(
                                        text = entry.name,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (result.isBalanced) {
                TeamComparisonCards(result = result)
            } else {
                FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "2名以上の参加メンバーを選択すると紅組・白組に自動チーム分けします。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(AppSpacing.md)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Button(
                    onClick = { seed = System.nanoTime() },
                    enabled = targetEntries.size >= 2,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("もう一回分ける")
                }
                OutlinedButton(
                    onClick = {
                        val text = TeamBalancerLogic.formatShareText(result)
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("チーム分け", text))
                        AppToast.show("チーム分けテキストをコピーしました")
                    },
                    enabled = result.isBalanced,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("テキストコピー")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun TeamComparisonCards(result: TeamBalanceResult) {
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            verticalAlignment = Alignment.Top
        ) {
            BalancedTeamCard(
                teamLabel = "紅組",
                members = result.redTeam,
                avgPower = result.redAvgPower,
                modifier = Modifier.weight(1f),
                highlightBorder = true
            )
            BalancedTeamCard(
                teamLabel = "白組",
                members = result.whiteTeam,
                avgPower = result.whiteAvgPower,
                modifier = Modifier.weight(1f),
                highlightBorder = false
            )
        }
        FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "戦力差（平均総合力）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = String.format(Locale.US, "±%.1f", result.powerDiff),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun BalancedTeamCard(
    teamLabel: String,
    members: List<BalancedPlayerEntry>,
    avgPower: Double,
    highlightBorder: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = 1.dp,
            color = if (highlightBorder) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$teamLabel（${members.size}名）",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = String.format(Locale.US, "%.1f", avgPower),
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            members.forEach { member ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = member.name,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = member.gradeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
