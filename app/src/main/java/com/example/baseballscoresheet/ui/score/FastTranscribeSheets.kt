package com.example.baseballscoresheet.ui.score

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.DirectionsRun
import com.example.baseballscoresheet.ui.icons.outlined.SportsBaseball
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.PositionUtils
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.components.NumberStepperRow
import com.example.baseballscoresheet.ui.toPositionShort
import java.util.Locale

/**
 * 交代挿入ボトムシート（YouthQuickPlaySheet と統一されたアイコン・カード配色）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FastTranscribeSubstitutionSheet(
    state: FastTranscribeUiState,
    onDismiss: () -> Unit,
    onApply: (
        subType: FastTranscribeSubstitutionType,
        teamId: Long,
        outPlayerId: Long,
        inPlayerId: Long,
        newPosition: String?,
        subBase: Int?
    ) -> Unit
) {
    var selectedTypeName by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedType = selectedTypeName?.let { name ->
        FastTranscribeSubstitutionType.entries.find { it.name == name }
    }
    var selectedOutPlayerId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedInPlayerId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedPosition by rememberSaveable { mutableStateOf("ピッチャー") }

    val targetTeamId = when (selectedType) {
        FastTranscribeSubstitutionType.PITCHER,
        FastTranscribeSubstitutionType.DEFENSE -> state.defenseTeamId
        FastTranscribeSubstitutionType.PINCH_HITTER,
        FastTranscribeSubstitutionType.PINCH_RUNNER -> state.activeTeamId
        null -> state.activeTeamId
    }

    val teamLineups = remember(state.lineups, targetTeamId) {
        state.lineups.filter { it.teamId == targetTeamId }
    }
    val activePlayers = remember(teamLineups, state.allPlayers, selectedType, state.liveState) {
        resolveFastTranscribeActivePlayers(teamLineups, state.allPlayers, selectedType, state.liveState)
    }
    val benchPlayers = remember(teamLineups, state.allPlayers, targetTeamId, selectedType, selectedOutPlayerId) {
        resolveFastTranscribeBenchPlayers(teamLineups, state.allPlayers, targetTeamId, selectedType, selectedOutPlayerId)
    }

    AppFormBottomSheet(
        title = "交代挿入",
        subtitle = "以降の打席の投手ID・守備位置・打順を切り替えます",
        onDismiss = onDismiss,
        confirmText = if (selectedType != null && selectedOutPlayerId != null && selectedInPlayerId != null) {
            "交代を適用"
        } else null,
        onConfirm = {
            val type = selectedType ?: return@AppFormBottomSheet
            val outId = selectedOutPlayerId ?: return@AppFormBottomSheet
            val inId = selectedInPlayerId ?: return@AppFormBottomSheet
            val resolvedSubBase = if (type == FastTranscribeSubstitutionType.PINCH_RUNNER) {
                when (outId) {
                    state.liveState.runner1 -> 1
                    state.liveState.runner2 -> 2
                    state.liveState.runner3 -> 3
                    else -> null
                }
            } else {
                null
            }
            onApply(
                type,
                targetTeamId,
                outId,
                inId,
                if (type == FastTranscribeSubstitutionType.DEFENSE) selectedPosition else null,
                resolvedSubBase
            )
            onDismiss()
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            if (selectedType == null) {
                SubActionRow(
                    icon = Icons.Outlined.SportsBaseball,
                    title = "投手交代",
                    description = "以降の打席の投手（pitcherId）を新投手へ切替",
                    badge = "守備側",
                    onClick = {
                        selectedTypeName = FastTranscribeSubstitutionType.PITCHER.name
                        selectedOutPlayerId = state.currentPitcher?.id
                        selectedInPlayerId = null
                    }
                )
                SubActionRow(
                    icon = BaseballBatIcon,
                    title = "代打（PH）",
                    description = "現在の打順の選手を控え選手へ交代",
                    badge = "攻撃側",
                    onClick = {
                        selectedTypeName = FastTranscribeSubstitutionType.PINCH_HITTER.name
                        selectedOutPlayerId = state.currentBatter?.id
                        selectedInPlayerId = null
                    }
                )
                SubActionRow(
                    icon = Icons.AutoMirrored.Outlined.DirectionsRun,
                    title = "代走（PR）",
                    description = "塁上の走者を控え選手へ交代",
                    badge = "攻撃側",
                    onClick = {
                        selectedTypeName = FastTranscribeSubstitutionType.PINCH_RUNNER.name
                        selectedOutPlayerId = state.liveState.runner1
                            ?: state.liveState.runner2
                            ?: state.liveState.runner3
                        selectedInPlayerId = null
                    }
                )
                SubActionRow(
                    icon = BaseballGloveIcon,
                    title = "守備交代・守備変更",
                    description = "守備側の選手・守備位置を切替（スタメン間入替可）",
                    badge = "守備側",
                    onClick = {
                        selectedTypeName = FastTranscribeSubstitutionType.DEFENSE.name
                        selectedOutPlayerId = activePlayers.firstOrNull()?.second?.id
                        selectedInPlayerId = null
                    }
                )
            } else {
                Text(
                    text = "交代種別: ${selectedType?.label.orEmpty()}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                Text(
                    text = "1. 交代元の選手",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    activePlayers.forEach { (lineup, player) ->
                        FilterChip(
                            selected = selectedOutPlayerId == player.id,
                            onClick = { selectedOutPlayerId = player.id },
                            label = {
                                Text(
                                    text = "${lineup.battingOrder}.${player.name}(${lineup.position.toPositionShort()})",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }

                Text(
                    text = "2. 出場する選手（控え）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                if (benchPlayers.isEmpty()) {
                    Text(
                        text = "控え選手が登録されていません（チーム管理から選手を追加してください）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        benchPlayers.forEach { player ->
                            val numPrefix = if (player.hasUniformNumber) "#${player.defaultUniformNumber} " else ""
                            FilterChip(
                                selected = selectedInPlayerId == player.id,
                                onClick = { selectedInPlayerId = player.id },
                                label = {
                                    Text(
                                        text = "$numPrefix${player.name}",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }

                if (selectedType == FastTranscribeSubstitutionType.DEFENSE || selectedType == FastTranscribeSubstitutionType.PITCHER) {
                    Text(
                        text = "3. 交代後の守備位置",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        PositionUtils.standardPositions.forEach { pos ->
                            FilterChip(
                                selected = selectedPosition == pos,
                                onClick = { selectedPosition = pos },
                                label = { Text(pos.toPositionShort(), maxLines = 1) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.xs))
                FilterChip(
                    selected = false,
                    onClick = { selectedTypeName = null },
                    label = { Text("種別選択に戻る") }
                )
            }
        }
    }
}

/**
 * YouthQuickPlaySheet.QuickPlayRow と統一されたアイコン・カード配色。
 */
@Composable
private fun SubActionRow(
    icon: ImageVector,
    title: String,
    description: String,
    badge: String,
    onClick: () -> Unit
) {
    FlatSectionCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    NeutralTag(text = badge)
                }
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * 投球数あとから補完ボトムシート（省略 / イニング別合計 / 試合合計のみ）。
 * 数値増減は共通 NumberStepperRow を使用。
 */
@Composable
internal fun FastTranscribePitchSupplementSheet(
    state: FastTranscribeUiState,
    onDismiss: () -> Unit,
    onApply: (
        mode: FastTranscribePitchSupplementMode,
        pitcherId: Long,
        inning: Int,
        isTop: Boolean,
        targetPitchCount: Int
    ) -> Unit
) {
    var modeName by rememberSaveable { mutableStateOf(FastTranscribePitchSupplementMode.BY_INNING.name) }
    val mode = FastTranscribePitchSupplementMode.entries.find { it.name == modeName }
        ?: FastTranscribePitchSupplementMode.BY_INNING

    val pitcherCandidates = remember(state.pitchRecords, state.currentPitcher, state.allPlayers) {
        val seenIds = buildSet {
            state.currentPitcher?.id?.let { if (GameStateReducer.isValidPlayerId(it)) add(it) }
            state.pitchRecords.forEach { if (GameStateReducer.isValidPlayerId(it.pitcherId)) add(it.pitcherId) }
        }
        seenIds.mapNotNull { pid -> state.allPlayers.find { it.id == pid } }
    }
    var selectedPitcherId by rememberSaveable { mutableStateOf(state.currentPitcher?.id ?: -1L) }
    val pitcher = pitcherCandidates.find { it.id == selectedPitcherId } ?: state.currentPitcher

    val maxInning = remember(state.liveState.inning, state.pitchRecords) {
        maxOf(1, state.liveState.inning, state.pitchRecords.maxOfOrNull { it.inning } ?: 1)
    }
    var selectedInning by rememberSaveable { mutableIntStateOf(state.liveState.inning.coerceIn(1, maxInning)) }
    var selectedIsTop by rememberSaveable { mutableStateOf(state.liveState.isTop) }

    val existingCount = remember(state.pitchRecords, pitcher?.id, mode, selectedInning, selectedIsTop) {
        val pid = pitcher?.id ?: -1L
        state.pitchRecords.count { rec ->
            rec.pitcherId == pid &&
                PlayClassification.isCountedPitch(rec) &&
                (mode == FastTranscribePitchSupplementMode.GAME_TOTAL || (rec.inning == selectedInning && rec.isTop == selectedIsTop))
        }
    }

    var targetPitches by remember(mode, pitcher?.id, selectedInning, selectedIsTop, existingCount) {
        mutableIntStateOf(existingCount)
    }

    AppFormBottomSheet(
        title = "投球数のあとから補完",
        subtitle = "省略しても投手成績（防御率・WHIP等）は正常に集計されます",
        onDismiss = onDismiss,
        confirmText = if (mode == FastTranscribePitchSupplementMode.OMIT) "閉じる" else "補完を適用",
        onConfirm = {
            if (mode != FastTranscribePitchSupplementMode.OMIT && pitcher != null) {
                onApply(mode, pitcher.id, selectedInning, selectedIsTop, targetPitches)
            }
            onDismiss()
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                FastTranscribePitchSupplementMode.entries.forEach { option ->
                    FilterChip(
                        selected = mode == option,
                        onClick = { modeName = option.name },
                        label = { Text(option.label, maxLines = 1) }
                    )
                }
            }

            if (mode == FastTranscribePitchSupplementMode.OMIT) {
                Text(
                    text = "投球数は未入力（0球）のまま記録を続行します。ゼロ除算や異常値は発生しません。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                if (pitcherCandidates.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        pitcherCandidates.forEach { cand ->
                            FilterChip(
                                selected = pitcher?.id == cand.id,
                                onClick = { selectedPitcherId = cand.id },
                                label = { Text(cand.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }
                if (mode == FastTranscribePitchSupplementMode.BY_INNING) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (inn in 1..maxInning) {
                            FilterChip(
                                selected = selectedInning == inn,
                                onClick = { selectedInning = inn },
                                label = { Text(String.format(Locale.US, "%d回", inn), maxLines = 1) }
                            )
                        }
                        FilterChip(
                            selected = selectedIsTop,
                            onClick = { selectedIsTop = true },
                            label = { Text("表", maxLines = 1) }
                        )
                        FilterChip(
                            selected = !selectedIsTop,
                            onClick = { selectedIsTop = false },
                            label = { Text("裏", maxLines = 1) }
                        )
                    }
                }
                val scopeLabel = if (mode == FastTranscribePitchSupplementMode.BY_INNING) {
                    String.format(Locale.US, "%d回%s", selectedInning, if (selectedIsTop) "表" else "裏")
                } else {
                    "試合合計"
                }
                FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        Text(
                            text = "対象投手: ${pitcher?.name ?: "未設定"}（$scopeLabel）",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = String.format(Locale.US, "現在の記録済み投球数: %d球", existingCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "合計投球数",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            NumberStepperRow(
                                value = targetPitches,
                                onValueChange = { targetPitches = it },
                                min = existingCount,
                                max = 300,
                                step = 1,
                                unit = "球",
                                decrementDescription = "投球数を減らす",
                                incrementDescription = "投球数を増やす"
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun resolveFastTranscribeActivePlayers(
    teamLineups: List<GameLineup>,
    allPlayers: List<Player>,
    selectedType: FastTranscribeSubstitutionType?,
    liveState: LiveGameState
): List<Pair<GameLineup, Player>> {
    val baseList = teamLineups
        .filter { l ->
            val isDefenseSubActive = selectedType == FastTranscribeSubstitutionType.DEFENSE &&
                l.position.isNotBlank() && l.position != "控え"
            val isDhPitcher = selectedType == FastTranscribeSubstitutionType.PITCHER &&
                l.isDefenseOnly && l.position == "ピッチャー"
            l.battingOrder > 0 || isDefenseSubActive || isDhPitcher
        }
        .sortedWith(compareBy({ if (it.battingOrder > 0) it.battingOrder else 99 }, { it.playerId }))
        .mapNotNull { l -> allPlayers.find { it.id == l.playerId }?.let { l to it } }
    if (selectedType != FastTranscribeSubstitutionType.PINCH_RUNNER) return baseList
    val runnerIds = setOfNotNull(liveState.runner1, liveState.runner2, liveState.runner3)
    return baseList.filter { (_, p) -> p.id in runnerIds }
}

internal fun resolveFastTranscribeBenchPlayers(
    teamLineups: List<GameLineup>,
    allPlayers: List<Player>,
    targetTeamId: Long,
    selectedType: FastTranscribeSubstitutionType?,
    selectedOutPlayerId: Long?
): List<Player> {
    val activeIds = teamLineups
        .filter { l -> l.battingOrder > 0 || l.isDefenseOnly || (l.position.isNotBlank() && l.position != "控え") }
        .map { it.playerId }
        .toSet()
    val bench = allPlayers
        .filter { it.teamId == targetTeamId && it.id !in activeIds }
        .sortedBy { it.defaultUniformNumber }
    val allowSwapStarters = selectedType == FastTranscribeSubstitutionType.DEFENSE ||
        selectedType == FastTranscribeSubstitutionType.PITCHER
    if (!allowSwapStarters) return bench
    val swapStarters = allPlayers
        .filter { it.teamId == targetTeamId && it.id in activeIds && it.id != selectedOutPlayerId }
        .sortedBy { it.defaultUniformNumber }
    return bench + swapStarters
}
