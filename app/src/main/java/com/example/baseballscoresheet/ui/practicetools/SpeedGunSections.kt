package com.example.baseballscoresheet.ui.practicetools

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.PitchDistancePreset
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticeToolsLogic
import com.example.baseballscoresheet.data.SpeedGunSummary
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.Undo
import java.util.Locale
import kotlin.math.abs

private const val SPEED_SESSION_TARGET = 3
private const val SPEED_TIMEOUT_NANOS = 2_500_000_000L
private const val OUTLIER_DIFF_THRESHOLD_KMH = 25.0

internal enum class SpeedMeasureMode(val label: String) {
    TWO_TAP("2タップ計測（推奨）"),
    HOLD("長押し計測")
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun SpeedGunOptionsCard(
    players: List<Player>,
    selectedPlayerId: Long?,
    selectedPreset: PitchDistancePreset,
    customDistanceText: String,
    isDistanceValid: Boolean,
    measureMode: SpeedMeasureMode,
    isRubberBall: Boolean,
    beepEnabled: Boolean,
    ttsEnabled: Boolean,
    volumeKeyEnabled: Boolean,
    soundStopEnabled: Boolean,
    soundSensitivity: SpeedGunSoundSensitivity,
    isPitcherSide: Boolean,
    onSelectPlayer: (Long?) -> Unit,
    onSelectPreset: (PitchDistancePreset) -> Unit,
    onCustomDistanceChange: (String) -> Unit,
    onSelectMeasureMode: (SpeedMeasureMode) -> Unit,
    onSelectRubberBall: (Boolean) -> Unit,
    onToggleBeep: () -> Unit,
    onToggleTts: () -> Unit,
    onToggleVolumeKey: () -> Unit,
    onToggleSoundStop: () -> Unit,
    onSelectSensitivity: (SpeedGunSoundSensitivity) -> Unit,
    onSelectPitcherSide: (Boolean) -> Unit
) {
    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            OptionalPlayerSelector(
                players = players,
                selectedPlayerId = selectedPlayerId,
                onSelectPlayer = onSelectPlayer
            )
            Text(
                text = "投球距離",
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
                        onClick = { onSelectPreset(preset) },
                        label = { Text(preset.shortLabel) }
                    )
                }
            }
            if (selectedPreset == PitchDistancePreset.CUSTOM) {
                OutlinedTextField(
                    value = customDistanceText,
                    onValueChange = onCustomDistanceChange,
                    label = { Text("任意距離 (m)") },
                    supportingText = {
                        Text(
                            if (isDistanceValid) "1.0〜50.0m で入力" else "1.0〜50.0 の数値を入力してください",
                            color = if (isDistanceValid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                        )
                    },
                    isError = !isDistanceValid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = AppInputFieldShape,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SpeedMeasureMode.entries.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = measureMode == mode,
                        onClick = { onSelectMeasureMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(idx, SpeedMeasureMode.entries.size),
                        label = { Text(mode.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                FilterChip(selected = isRubberBall, onClick = { onSelectRubberBall(true) }, label = { Text("軟式") })
                FilterChip(selected = !isRubberBall, onClick = { onSelectRubberBall(false) }, label = { Text("硬式") })
                FilterChip(selected = beepEnabled, onClick = onToggleBeep, label = { Text("ビープ音") })
                FilterChip(selected = ttsEnabled, onClick = onToggleTts, label = { Text("音声読上") })
                FilterChip(selected = volumeKeyEnabled, onClick = onToggleVolumeKey, label = { Text("音量キー") })
            }
            if (measureMode == SpeedMeasureMode.TWO_TAP) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                FilterChip(
                    selected = soundStopEnabled,
                    onClick = onToggleSoundStop,
                    label = { Text("グラブ音で停止") }
                )
                    if (soundStopEnabled) {
                        SpeedGunSoundSensitivity.entries.forEach { sens ->
                            FilterChip(
                                selected = soundSensitivity == sens,
                                onClick = { onSelectSensitivity(sens) },
                                label = { Text("感度:${sens.label}") }
                            )
                        }
                        FilterChip(
                            selected = isPitcherSide,
                            onClick = { onSelectPitcherSide(true) },
                            label = { Text("投手横(音速補正)") }
                        )
                        FilterChip(
                            selected = !isPitcherSide,
                            onClick = { onSelectPitcherSide(false) },
                            label = { Text("捕手横(補正なし)", maxLines = 1, softWrap = false) }
                        )
                    }
                }
                if (soundStopEnabled) {
                    Text(
                        text = "リリースで手動タップ → 捕球音で自動停止（手動2回目タップでも停止可）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
internal fun SpeedGunSummaryCards(
    sessionMedian: Double?,
    sessionMax: Double?,
    sampleCount: Int,
    estInitialAvg: Double?,
    estInitialMax: Double?,
    savedSummary: SpeedGunSummary?
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        FlatSectionCard(modifier = Modifier.weight(1f)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(AppSpacing.md),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text("中央値（安定値）", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = sessionMedian?.let { String.format(Locale.US, "%.1f", it) } ?: "--.-",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "km/h ・ $sampleCount / $SPEED_SESSION_TARGET 球",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                estInitialAvg?.let {
                    Text(
                        text = String.format(Locale.US, "初速(参考) 約%.1f", it),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        FlatSectionCard(modifier = Modifier.weight(1f)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(AppSpacing.md),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text("最速（MAX）", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Text(
                    text = sessionMax?.let { String.format(Locale.US, "%.1f", it) } ?: "--.-",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = savedSummary?.takeIf { it.pbMaxKmh > 0.0 }?.let {
                        String.format(Locale.US, "自己ベスト %.1f", it.pbMaxKmh)
                    } ?: "km/h",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                estInitialMax?.let {
                    Text(
                        text = String.format(Locale.US, "初速(参考) 約%.1f", it),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SpeedGunSessionChipsCard(
    sessionSpeeds: List<Double>,
    onUpdateSpeeds: (List<Double>) -> Unit
) {
    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "計測結果（タップで削除）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = { onUpdateSpeeds(sessionSpeeds.dropLast(1)) }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Undo,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text("直前を取消", style = MaterialTheme.typography.labelSmall)
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                sessionSpeeds.forEachIndexed { idx, kmh ->
                    val others = sessionSpeeds.filterIndexed { i, _ -> i != idx }
                    val otherMedian = PracticeToolsLogic.calculateSessionMedian(others)
                    val isOutlier = otherMedian != null && abs(kmh - otherMedian) >= OUTLIER_DIFF_THRESHOLD_KMH
                    InputChip(
                        selected = false,
                        onClick = { onUpdateSpeeds(others) },
                        border = if (isOutlier) {
                            FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = false,
                                borderColor = MaterialTheme.colorScheme.error,
                                borderWidth = 1.5.dp
                            )
                        } else {
                            FilterChipDefaults.filterChipBorder(enabled = true, selected = false)
                        },
                        label = {
                            Text(
                                text = if (isOutlier) {
                                    String.format(Locale.US, "%d球: %.1f 外れ値?", idx + 1, kmh)
                                } else {
                                    String.format(Locale.US, "%d球: %.1f", idx + 1, kmh)
                                },
                                fontFamily = FontFamily.Monospace,
                                color = if (isOutlier) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "この計測を削除",
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun SpeedGunMeasurePad(
    measureMode: SpeedMeasureMode,
    isMeasuring: Boolean,
    isDistanceValid: Boolean,
    distanceMeters: Double,
    liveElapsedNanos: Long,
    selectedPlayerName: String?,
    onStart: () -> Unit,
    onStop: (Long) -> Unit,
    onCancel: () -> Unit
) {
    val elapsedSec = PracticeToolsLogic.elapsedNanosToSeconds(liveElapsedNanos)
    val timeoutProgress = (liveElapsedNanos.toFloat() / SPEED_TIMEOUT_NANOS.toFloat()).coerceIn(0f, 1f)
    val padModifier = if (measureMode == SpeedMeasureMode.TWO_TAP) {
        Modifier.pointerInput(isDistanceValid, distanceMeters, isMeasuring) {
            detectTapGestures(
                onTap = {
                    if (isMeasuring) onStop(SystemClock.elapsedRealtimeNanos()) else onStart()
                }
            )
        }
    } else {
        Modifier.pointerInput(isDistanceValid, distanceMeters) {
            detectTapGestures(
                onPress = {
                    if (!isDistanceValid) {
                        onStart()
                        return@detectTapGestures
                    }
                    onStart()
                    try {
                        val released = tryAwaitRelease()
                        if (released) onStop(SystemClock.elapsedRealtimeNanos()) else onCancel()
                    } catch (_: Throwable) {
                        onCancel()
                    }
                }
            )
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth().height(160.dp).then(padModifier),
        shape = RoundedCornerShape(16.dp),
        color = if (isMeasuring) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (isMeasuring) 1.5.dp else 1.dp,
            color = if (isMeasuring) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Box(modifier = Modifier.padding(AppSpacing.md), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                Text(
                    text = when {
                        isMeasuring && measureMode == SpeedMeasureMode.TWO_TAP -> "計測中… 捕球でタップ"
                        isMeasuring -> "計測中… 捕球で離す"
                        measureMode == SpeedMeasureMode.TWO_TAP -> "リリースでタップ → 捕球でタップ"
                        else -> "リリースで押し、捕球で離す"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isMeasuring) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = String.format(Locale.US, "%.2f s", elapsedSec),
                    style = MaterialTheme.typography.headlineSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = if (isMeasuring) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                )
                if (isMeasuring) {
                    LinearProgressIndicator(
                        progress = { timeoutProgress },
                        modifier = Modifier.fillMaxWidth(0.7f),
                        color = MaterialTheme.colorScheme.onPrimary,
                        trackColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f)
                    )
                } else {
                    Text(
                        text = if (selectedPlayerName == null) {
                            "お試しモード（保存するには選手を選択）"
                        } else {
                            "対象: $selectedPlayerName ・ まとめ保存で上書き"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
internal fun SpeedGunSavedSummaryCard(
    summary: SpeedGunSummary,
    onEditPb: () -> Unit,
    onDelete: () -> Unit
) {
    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = AppSpacing.md, top = AppSpacing.sm, bottom = AppSpacing.sm, end = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val ballLabel = if (summary.isRubberBall) "軟式" else "硬式"
                val estNote = if (summary.pbInitialEstKmh > 0.0) {
                    String.format(Locale.US, " ・ 初速約%.1f", summary.pbInitialEstKmh)
                } else {
                    ""
                }
                Text(
                    text = String.format(Locale.US, "前回の保存記録（%.2fm・%s）", summary.distanceMeters, ballLabel),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = String.format(
                        Locale.US,
                        "中央値 %.1f km/h ・ 最速 %.1f km/h（%d球）%s",
                        summary.latestAvgKmh,
                        summary.latestMaxKmh,
                        summary.sampleCount,
                        estNote
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NeutralTag(
                        text = String.format(Locale.US, "自己ベスト %.1f km/h", summary.pbMaxKmh),
                        accent = summary.pbMaxKmh > 0.0
                    )
                    if (summary.previousPbMaxKmh > 0.0) {
                        Text(
                            text = String.format(Locale.US, "（前回PB %.1f）", summary.previousPbMaxKmh),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            IconButton(onClick = onEditPb) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = "MAXを修正",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "球速記録を削除",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
