package com.example.baseballscoresheet.ui.score

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
    var selectedType by remember { mutableStateOf<FastTranscribeSubstitutionType?>(null) }
    var selectedOutPlayerId by remember { mutableStateOf<Long?>(null) }
    var selectedInPlayerId by remember { mutableStateOf<Long?>(null) }
    var selectedPosition by remember { mutableStateOf("ピッチャー") }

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
        val baseList = teamLineups
            .filter { it.battingOrder > 0 }
            .sortedBy { it.battingOrder }
            .mapNotNull { l -> state.allPlayers.find { it.id == l.playerId }?.let { l to it } }
        if (selectedType == FastTranscribeSubstitutionType.PINCH_RUNNER) {
            val runnerIds = setOfNotNull(
                state.liveState.runner1,
                state.liveState.runner2,
                state.liveState.runner3
            )
            baseList.filter { (_, p) -> p.id in runnerIds }
        } else {
            baseList
        }
    }
    val benchPlayers = remember(teamLineups, state.allPlayers, targetTeamId) {
        val activeIds = teamLineups.filter { it.battingOrder > 0 }.map { it.playerId }.toSet()
        state.allPlayers
            .filter { it.teamId == targetTeamId && it.id !in activeIds }
            .sortedBy { it.defaultUniformNumber }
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
                        selectedType = FastTranscribeSubstitutionType.PITCHER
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
                        selectedType = FastTranscribeSubstitutionType.PINCH_HITTER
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
                        selectedType = FastTranscribeSubstitutionType.PINCH_RUNNER
                        selectedOutPlayerId = state.liveState.runner1
                            ?: state.liveState.runner2
                            ?: state.liveState.runner3
                        selectedInPlayerId = null
                    }
                )
                SubActionRow(
                    icon = BaseballGloveIcon,
                    title = "守備交代・守備変更",
                    description = "守備側の選手・守備位置を切替",
                    badge = "守備側",
                    onClick = {
                        selectedType = FastTranscribeSubstitutionType.DEFENSE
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        benchPlayers.forEach { player ->
                            FilterChip(
                                selected = selectedInPlayerId == player.id,
                                onClick = { selectedInPlayerId = player.id },
                                label = {
                                    Text(
                                        text = player.name,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }

                if (selectedType == FastTranscribeSubstitutionType.DEFENSE) {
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
                    onClick = { selectedType = null },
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
    var mode by remember { mutableStateOf(FastTranscribePitchSupplementMode.BY_INNING) }
    val pitcher = state.currentPitcher
    val currentInning = state.liveState.inning
    val currentIsTop = state.liveState.isTop

    val existingCount = remember(state.pitchRecords, pitcher?.id, mode, currentInning, currentIsTop) {
        val pid = pitcher?.id ?: -1L
        state.pitchRecords.count { rec ->
            rec.pitcherId == pid &&
                PlayClassification.isCountedPitch(rec) &&
                (mode == FastTranscribePitchSupplementMode.GAME_TOTAL || (rec.inning == currentInning && rec.isTop == currentIsTop))
        }
    }

    var targetPitches by remember(mode, existingCount) {
        mutableIntStateOf(existingCount)
    }

    AppFormBottomSheet(
        title = "投球数のあとから補完",
        subtitle = "省略しても投手成績（防御率・WHIP等）は正常に集計されます",
        onDismiss = onDismiss,
        confirmText = if (mode == FastTranscribePitchSupplementMode.OMIT) "閉じる" else "補完を適用",
        onConfirm = {
            if (mode != FastTranscribePitchSupplementMode.OMIT && pitcher != null) {
                onApply(mode, pitcher.id, currentInning, currentIsTop, targetPitches)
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
                        onClick = { mode = option },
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
                val scopeLabel = if (mode == FastTranscribePitchSupplementMode.BY_INNING) {
                    String.format(Locale.US, "%d回%s", currentInning, if (currentIsTop) "表" else "裏")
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
