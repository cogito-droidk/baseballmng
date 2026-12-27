package com.example.baseballscoresheet.ui.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import com.example.baseballscoresheet.data.ManualBatterLine
import com.example.baseballscoresheet.data.ManualPitcherLine
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.icons.outlined.DeleteOutline

internal data class BatterDraft(
    val player: Player,
    val gamesPlayed: Int = 1,
    val pa: String = "",
    val walks: String = "",
    val hbp: String = "",
    val singles: String = "",
    val doubles: String = "",
    val triples: String = "",
    val homeRuns: String = "",
    val strikeouts: String = "",
    val runs: String = "",
    val rbi: String = "",
    val stolenBases: String = "",
    val sacHits: String = "",
    val sacFlies: String = "",
    val showSacFields: Boolean = false
) {
    fun toLine(): ManualBatterLine = ManualBatterLine(
        playerId = player.id,
        gamesPlayed = gamesPlayed.coerceAtLeast(1),
        pa = (pa.toIntOrNull() ?: 0).coerceAtLeast(0),
        walks = (walks.toIntOrNull() ?: 0).coerceAtLeast(0),
        hbp = (hbp.toIntOrNull() ?: 0).coerceAtLeast(0),
        singles = (singles.toIntOrNull() ?: 0).coerceAtLeast(0),
        doubles = (doubles.toIntOrNull() ?: 0).coerceAtLeast(0),
        triples = (triples.toIntOrNull() ?: 0).coerceAtLeast(0),
        homeRuns = (homeRuns.toIntOrNull() ?: 0).coerceAtLeast(0),
        strikeouts = (strikeouts.toIntOrNull() ?: 0).coerceAtLeast(0),
        rbi = (rbi.toIntOrNull() ?: 0).coerceAtLeast(0),
        runs = (runs.toIntOrNull() ?: 0).coerceAtLeast(0),
        stolenBases = (stolenBases.toIntOrNull() ?: 0).coerceAtLeast(0),
        sacHits = (sacHits.toIntOrNull() ?: 0).coerceAtLeast(0),
        sacFlies = (sacFlies.toIntOrNull() ?: 0).coerceAtLeast(0)
    )
}

internal data class PitcherDraft(
    val player: Player,
    val gamesPitched: Int = 1,
    val wholeInnings: String = "",
    val partialOuts: Int = 0, // 0, 1, 2
    val pitchCount: String = "",
    val hitsAllowed: String = "",
    val runsAllowed: String = "",
    val earnedRuns: String = "", // 空欄 = 未設定（失点ベース）
    val strikeouts: String = "",
    val walks: String = "",
    val hbp: String = ""
) {
    fun toLine(): ManualPitcherLine {
        val outs = ((wholeInnings.toIntOrNull() ?: 0) * 3 + partialOuts).coerceAtLeast(0)
        return ManualPitcherLine(
            playerId = player.id,
            gamesPitched = gamesPitched.coerceAtLeast(1),
            outsRecorded = outs,
            pitchCount = (pitchCount.toIntOrNull() ?: 0).coerceAtLeast(0),
            hitsAllowed = (hitsAllowed.toIntOrNull() ?: 0).coerceAtLeast(0),
            runsAllowed = (runsAllowed.toIntOrNull() ?: 0).coerceAtLeast(0),
            earnedRuns = earnedRuns.trim().toIntOrNull()?.coerceAtLeast(0),
            strikeouts = (strikeouts.toIntOrNull() ?: 0).coerceAtLeast(0),
            walks = (walks.toIntOrNull() ?: 0).coerceAtLeast(0),
            hbp = (hbp.toIntOrNull() ?: 0).coerceAtLeast(0)
        )
    }
}

@Composable
internal fun ManualBatterCard(
    draft: BatterDraft,
    onUpdate: (BatterDraft) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val computedLine = draft.toLine()
    FlatSectionCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = draft.player.nameWithUniform,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    NeutralTag(text = "打数 ${computedLine.ab} / 安打 ${computedLine.hits}")
                }
                IconButton(onClick = onRemove) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "削除")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                CompactNumField("打席", draft.pa, Modifier.weight(1f)) {
                    onUpdate(draft.copy(pa = it))
                }
                CompactNumField("四球", draft.walks, Modifier.weight(1f)) {
                    onUpdate(draft.copy(walks = it))
                }
                CompactNumField("死球", draft.hbp, Modifier.weight(1f)) {
                    onUpdate(draft.copy(hbp = it))
                }
                CompactNumField("三振", draft.strikeouts, Modifier.weight(1f)) {
                    onUpdate(draft.copy(strikeouts = it))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                CompactNumField("単打", draft.singles, Modifier.weight(1f)) {
                    onUpdate(draft.copy(singles = it))
                }
                CompactNumField("二塁打", draft.doubles, Modifier.weight(1f)) {
                    onUpdate(draft.copy(doubles = it))
                }
                CompactNumField("三塁打", draft.triples, Modifier.weight(1f)) {
                    onUpdate(draft.copy(triples = it))
                }
                CompactNumField("本塁打", draft.homeRuns, Modifier.weight(1f)) {
                    onUpdate(draft.copy(homeRuns = it))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                CompactNumField("得点", draft.runs, Modifier.weight(1f)) {
                    onUpdate(draft.copy(runs = it))
                }
                CompactNumField("打点", draft.rbi, Modifier.weight(1f)) {
                    onUpdate(draft.copy(rbi = it))
                }
                CompactNumField("盗塁", draft.stolenBases, Modifier.weight(1f)) {
                    onUpdate(draft.copy(stolenBases = it))
                }
            }

            TextButton(
                onClick = { onUpdate(draft.copy(showSacFields = !draft.showSacFields)) }
            ) {
                Text(if (draft.showSacFields) "犠打・犠飛を閉じる" else "犠打・犠飛を入力する（任意）")
            }
            if (draft.showSacFields) {
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    CompactNumField("犠打", draft.sacHits, Modifier.weight(1f)) {
                        onUpdate(draft.copy(sacHits = it))
                    }
                    CompactNumField("犠飛", draft.sacFlies, Modifier.weight(1f)) {
                        onUpdate(draft.copy(sacFlies = it))
                    }
                }
            }
        }
    }
}

@Composable
internal fun ManualPitcherCard(
    draft: PitcherDraft,
    onUpdate: (PitcherDraft) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    FlatSectionCard(modifier = modifier.fillMaxWidth()) {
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
                    text = draft.player.nameWithUniform,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(onClick = onRemove) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "削除")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactNumField("投球回", draft.wholeInnings, Modifier.weight(1f)) {
                    onUpdate(draft.copy(wholeInnings = it))
                }
                listOf(0 to ".0", 1 to ".1", 2 to ".2").forEach { (outs, label) ->
                    FilterChip(
                        selected = draft.partialOuts == outs,
                        onClick = { onUpdate(draft.copy(partialOuts = outs)) },
                        label = { Text(label) }
                    )
                }
                CompactNumField("投球数", draft.pitchCount, Modifier.weight(1f)) {
                    onUpdate(draft.copy(pitchCount = it))
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                CompactNumField("被安打", draft.hitsAllowed, Modifier.weight(1f)) {
                    onUpdate(draft.copy(hitsAllowed = it))
                }
                CompactNumField("失点", draft.runsAllowed, Modifier.weight(1f)) {
                    onUpdate(draft.copy(runsAllowed = it))
                }
                CompactNumField("奪三振", draft.strikeouts, Modifier.weight(1f)) {
                    onUpdate(draft.copy(strikeouts = it))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                CompactNumField("自責点(任意)", draft.earnedRuns, Modifier.weight(1f)) {
                    onUpdate(draft.copy(earnedRuns = it))
                }
                CompactNumField("与四球", draft.walks, Modifier.weight(1f)) {
                    onUpdate(draft.copy(walks = it))
                }
                CompactNumField("与死球", draft.hbp, Modifier.weight(1f)) {
                    onUpdate(draft.copy(hbp = it))
                }
            }
        }
    }
}

@Composable
internal fun CompactNumField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter(Char::isDigit)) },
        label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        shape = AppInputFieldShape,
        modifier = modifier
    )
}
