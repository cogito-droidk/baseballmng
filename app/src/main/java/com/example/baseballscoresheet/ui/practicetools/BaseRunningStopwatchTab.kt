package com.example.baseballscoresheet.ui.practicetools

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.BaseCourse
import com.example.baseballscoresheet.data.BaseLengthPreset
import com.example.baseballscoresheet.data.BaseRunningRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticeToolsLogic
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import kotlinx.coroutines.delay
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BaseRunningStopwatchTab(
    players: List<Player>,
    records: List<BaseRunningRecord>,
    enabledAbilityPlayerIds: Set<Long>,
    onSaveRecord: (BaseRunningRecord) -> Unit,
    onToggleApplyToAbility: (Long, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedPlayerId by rememberSaveable { mutableStateOf<Long?>(null) }
    var basePresetName by rememberSaveable { mutableStateOf(BaseLengthPreset.ELEMENTARY.name) }
    var courseName by rememberSaveable { mutableStateOf(BaseCourse.TO_FIRST.name) }

    val basePreset = remember(basePresetName) {
        BaseLengthPreset.entries.find { it.name == basePresetName } ?: BaseLengthPreset.ELEMENTARY
    }
    val course = remember(courseName) {
        BaseCourse.entries.find { it.name == courseName } ?: BaseCourse.TO_FIRST
    }
    val totalDistance = basePreset.meters * course.baseCount

    var isRunning by rememberSaveable { mutableStateOf(false) }
    var startRealtimeMs by rememberSaveable { mutableLongStateOf(0L) }
    var elapsedMillis by rememberSaveable { mutableLongStateOf(0L) }
    var isNewPb by remember { mutableStateOf(false) }

    LaunchedEffect(isRunning) {
        if (isRunning) {
            while (true) {
                elapsedMillis = (SystemClock.elapsedRealtime() - startRealtimeMs).coerceAtLeast(0L)
                delay(30L)
            }
        }
    }

    val currentPb = remember(records, selectedPlayerId, basePreset, course) {
        val pid = selectedPlayerId ?: return@remember null
        PracticeToolsLogic.findBaseRunningPersonalBest(
            records = records,
            playerId = pid,
            baseLengthMeters = basePreset.meters,
            baseCount = course.baseCount
        )
    }
    val liveMetrics = remember(basePreset, course, elapsedMillis) {
        PracticeToolsLogic.calculateBaseRunningMetrics(
            baseLengthMeters = basePreset.meters,
            baseCount = course.baseCount,
            elapsedMillis = elapsedMillis
        )
    }
    val applyToAbility = selectedPlayerId != null && selectedPlayerId in enabledAbilityPlayerIds

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.md),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                OptionalPlayerSelector(
                    players = players,
                    selectedPlayerId = selectedPlayerId,
                    onSelectPlayer = { pid ->
                        selectedPlayerId = pid
                        isNewPb = false
                    }
                )

                Text(
                    text = "塁間距離プリセット",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    BaseLengthPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = basePreset == preset,
                            onClick = { if (!isRunning) basePresetName = preset.name },
                            label = { Text(preset.label) }
                        )
                    }
                }

                Text(
                    text = "コース",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    BaseCourse.entries.forEach { c ->
                        FilterChip(
                            selected = course == c,
                            onClick = { if (!isRunning) courseName = c.name },
                            label = { Text(c.label) }
                        )
                    }
                }
            }
        }

        FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                if (isNewPb) {
                    NeutralTag(text = "自己ベスト更新！", accent = true)
                }
                Text(
                    text = String.format(Locale.US, "計測距離 %.1f m（%s）", totalDistance, course.label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = String.format(Locale.US, "%05.2f", elapsedMillis / 1000.0),
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (liveMetrics != null) {
                        String.format(
                            Locale.US,
                            "推定走速: %.1f m/s / %.1f km/h",
                            liveMetrics.speedMps,
                            liveMetrics.speedKmh
                        )
                    } else {
                        "推定走速: -.- m/s / -.- km/h"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                currentPb?.let { pb ->
                    Text(
                        text = String.format(Locale.US, "PB: %.2f 秒（%.1f m/s）", pb.elapsedMillis / 1000.0, pb.speedMps),
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Button(
                onClick = {
                    if (isRunning) {
                        val finalMs = (SystemClock.elapsedRealtime() - startRealtimeMs).coerceAtLeast(0L)
                        isRunning = false
                        elapsedMillis = finalMs
                        val metrics = PracticeToolsLogic.calculateBaseRunningMetrics(
                            baseLengthMeters = basePreset.meters,
                            baseCount = course.baseCount,
                            elapsedMillis = finalMs
                        )
                        if (metrics != null) {
                            val prevPbMs = currentPb?.elapsedMillis
                            isNewPb = selectedPlayerId != null && (prevPbMs == null || finalMs < prevPbMs)
                            onSaveRecord(
                                BaseRunningRecord(
                                    playerId = selectedPlayerId,
                                    baseLengthMeters = basePreset.meters,
                                    baseCount = course.baseCount,
                                    elapsedMillis = finalMs,
                                    speedMps = metrics.speedMps,
                                    speedKmh = metrics.speedKmh,
                                    measuredAt = System.currentTimeMillis()
                                )
                            )
                        }
                    } else {
                        isNewPb = false
                        startRealtimeMs = SystemClock.elapsedRealtime() - elapsedMillis
                        isRunning = true
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text(if (isRunning) "ストップ" else "スタート")
            }
            OutlinedButton(
                onClick = {
                    isRunning = false
                    elapsedMillis = 0L
                    isNewPb = false
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("リセット")
            }
        }

        FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "走力の補助値に反映（任意）",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (selectedPlayerId != null) {
                            "自己ベストから能力レーダー「走力」に最大+10補助反映"
                        } else {
                            "選手を選択すると有効化できます"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = applyToAbility,
                    enabled = selectedPlayerId != null,
                    onCheckedChange = { checked ->
                        selectedPlayerId?.let { pid ->
                            onToggleApplyToAbility(pid, checked)
                        }
                    }
                )
            }
        }
    }
}
