package com.example.baseballscoresheet.ui.practicetools

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.PitchDistancePreset
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticeToolsLogic
import com.example.baseballscoresheet.data.SpeedGunRecord
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SpeedGunTab(
    players: List<Player>,
    records: List<SpeedGunRecord>,
    onSaveRecord: (SpeedGunRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedPlayerId by rememberSaveable { mutableStateOf<Long?>(null) }
    var presetName by rememberSaveable { mutableStateOf(PitchDistancePreset.ELEMENTARY.name) }
    var customDistanceText by rememberSaveable { mutableStateOf("16.0") }

    val selectedPreset = remember(presetName) {
        PitchDistancePreset.entries.find { it.name == presetName } ?: PitchDistancePreset.ELEMENTARY
    }
    val distanceMeters = remember(selectedPreset, customDistanceText) {
        selectedPreset.meters ?: (PracticeToolsLogic.parseCustomDistanceMeters(customDistanceText) ?: 16.0)
    }

    var isHolding by remember { mutableStateOf(false) }
    var pressStartNanos by remember { mutableLongStateOf(0L) }
    var lastSpeedKmh by rememberSaveable { mutableDoubleStateOf(0.0) }
    var lastSeconds by rememberSaveable { mutableDoubleStateOf(0.0) }
    var isNewPb by rememberSaveable { mutableStateOf(false) }
    var invalidHint by remember { mutableStateOf<String?>(null) }

    val currentPb = remember(records, selectedPlayerId) {
        val pid = selectedPlayerId ?: return@remember null
        PracticeToolsLogic.findSpeedGunPersonalBest(records, pid)
    }
    val recentRecords = remember(records, selectedPlayerId) {
        val filtered = if (selectedPlayerId == null) {
            records.filter { it.playerId == null }
        } else {
            records.filter { it.playerId == selectedPlayerId }
        }
        filtered.take(5)
    }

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
                    text = "距離プリセット",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    PitchDistancePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = selectedPreset == preset,
                            onClick = { presetName = preset.name },
                            label = { Text(preset.label) }
                        )
                    }
                }

                if (selectedPreset == PitchDistancePreset.CUSTOM) {
                    OutlinedTextField(
                        value = customDistanceText,
                        onValueChange = { customDistanceText = it },
                        label = { Text("任意距離 (m)") },
                        placeholder = { Text("例: 15.0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = AppInputFieldShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text(
                    text = "計測モード: 長押し計測（リリースで押し続け、捕球で離す）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (lastSpeedKmh > 0.0) {
                            String.format(Locale.US, "%.1f", lastSpeedKmh)
                        } else {
                            "--.-"
                        },
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "km/h",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                Text(
                    text = if (lastSeconds > 0.0) {
                        String.format(
                            Locale.US,
                            "到達時間: %.3f 秒（距離 %.2f m）",
                            lastSeconds,
                            distanceMeters
                        )
                    } else {
                        String.format(Locale.US, "到達時間: -.--- 秒（距離 %.2f m）", distanceMeters)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                invalidHint?.let { hint ->
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Text(
                    text = "※目安計測（押す・離すタイミングで誤差が出ます）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 112.dp)
                .pointerInput(distanceMeters, selectedPlayerId, currentPb?.speedKmh) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        isHolding = true
                        invalidHint = null
                        isNewPb = false
                        pressStartNanos = SystemClock.elapsedRealtimeNanos()
                        val up = waitForUpOrCancellation()
                        val endNanos = SystemClock.elapsedRealtimeNanos()
                        isHolding = false
                        if (up != null) {
                            val elapsedNanos = endNanos - pressStartNanos
                            val speed = PracticeToolsLogic.calculatePitchSpeedKmh(distanceMeters, elapsedNanos)
                            if (speed == null) {
                                invalidHint = "長押し時間が短すぎるか長すぎます。もう一度お試しください"
                            } else {
                                lastSpeedKmh = speed
                                lastSeconds = PracticeToolsLogic.elapsedNanosToSeconds(elapsedNanos)
                                val prevPb = currentPb?.speedKmh ?: 0.0
                                isNewPb = selectedPlayerId != null && speed > prevPb
                                onSaveRecord(
                                    SpeedGunRecord(
                                        playerId = selectedPlayerId,
                                        distanceMeters = distanceMeters,
                                        elapsedNanos = elapsedNanos,
                                        speedKmh = speed,
                                        measuredAt = System.currentTimeMillis()
                                    )
                                )
                            }
                        }
                    }
                },
            shape = RoundedCornerShape(16.dp),
            color = if (isHolding) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.primaryContainer
            },
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.lg),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (isHolding) "計測中… 捕球したら離してください" else "リリースで押し続けて、捕球で離す",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isHolding) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "権限不要（elapsedRealtimeNanos 使用）",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isHolding) {
                            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        }
                    )
                }
            }
        }

        FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.md),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "直近の計測",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = currentPb?.let {
                            String.format(Locale.US, "PB: %.1f km/h", it.speedKmh)
                        } ?: "PB: --",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (recentRecords.isEmpty()) {
                    Text(
                        text = "まだ計測履歴がありません",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    recentRecords.forEach { rec ->
                        val sec = PracticeToolsLogic.elapsedNanosToSeconds(rec.elapsedNanos)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.1f km/h", rec.speedKmh),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = String.format(Locale.US, "%.3f秒 / %.2fm", sec, rec.distanceMeters),
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
