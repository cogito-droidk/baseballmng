package com.example.baseballscoresheet.ui.practicetools

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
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
import com.example.baseballscoresheet.data.PracticeToolsLogic
import com.example.baseballscoresheet.data.SpeedGunSummary
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.Undo
import java.util.Locale
import kotlin.math.abs

private const val SPEED_TIMEOUT_NANOS = 2_500_000_000L
private const val OUTLIER_DIFF_THRESHOLD_KMH = 25.0

internal enum class SpeedMeasureMode(val label: String) {
    TWO_TAP("2タップ"),
    HOLD("長押し"),
    VIDEO("動画")
}

@Composable
internal fun SpeedGunSettingsSummaryStrip(
    distanceMeters: Double,
    isDistanceValid: Boolean,
    isRubberBall: Boolean,
    volumeKeyEnabled: Boolean,
    vibrationEnabled: Boolean,
    ttsEnabled: Boolean,
    soundStopEnabled: Boolean,
    measureMode: SpeedMeasureMode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val distLabel = if (isDistanceValid) String.format(Locale.US, "%.1fm", distanceMeters) else "距離未設定"
    val ballLabel = if (isRubberBall) "軟式" else "硬式"
    val extras = buildList {
        if (volumeKeyEnabled) add("音量キーON")
        if (vibrationEnabled) add("バイブ")
        if (ttsEnabled) add("読上")
        if (measureMode == SpeedMeasureMode.TWO_TAP && soundStopEnabled) add("グラブ音")
    }.joinToString(" / ").ifBlank { "補助OFF" }

    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 36.dp),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.sm, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Text(
                text = "$distLabel ・ $ballLabel ・ $extras",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun SpeedGunSettingsSheet(
    selectedPreset: PitchDistancePreset,
    customDistanceText: String,
    isDistanceValid: Boolean,
    measureMode: SpeedMeasureMode,
    isRubberBall: Boolean,
    vibrationEnabled: Boolean,
    ttsEnabled: Boolean,
    volumeKeyEnabled: Boolean,
    soundStopEnabled: Boolean,
    soundSensitivity: SpeedGunSoundSensitivity,
    isPitcherSide: Boolean,
    savedSummary: SpeedGunSummary?,
    onSelectPreset: (PitchDistancePreset) -> Unit,
    onCustomDistanceChange: (String) -> Unit,
    onSelectRubberBall: (Boolean) -> Unit,
    onToggleVibration: () -> Unit,
    onToggleTts: () -> Unit,
    onToggleVolumeKey: () -> Unit,
    onToggleSoundStop: () -> Unit,
    onSelectSensitivity: (SpeedGunSoundSensitivity) -> Unit,
    onSelectPitcherSide: (Boolean) -> Unit,
    onEditPb: () -> Unit,
    onDeleteSummary: () -> Unit,
    onDismiss: () -> Unit
) {
    AppFormBottomSheet(
        title = "球速測定の設定",
        dismissText = "閉じる",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            // 1. 投球距離
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Text(
                    text = "投球距離",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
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
            }

            HorizontalDivider()

            // 2. ボール種別（初速推定用）
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Text(
                    text = "ボール種別（初速推定用）",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = isRubberBall,
                        onClick = { onSelectRubberBall(true) },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        label = { Text("軟式") }
                    )
                    SegmentedButton(
                        selected = !isRubberBall,
                        onClick = { onSelectRubberBall(false) },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        label = { Text("硬式") }
                    )
                }
            }

            HorizontalDivider()

            // 3. 補助機能（ON/OFF）
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Text(
                    text = "補助機能（ON/OFF）",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    FilterChip(selected = volumeKeyEnabled, onClick = onToggleVolumeKey, label = { Text("音量キー計測") })
                    FilterChip(selected = vibrationEnabled, onClick = onToggleVibration, label = { Text("バイブ") })
                    FilterChip(selected = ttsEnabled, onClick = onToggleTts, label = { Text("音声読上") })
                }
                Text(
                    text = when (measureMode) {
                        SpeedMeasureMode.HOLD -> "音量キー動作：長押し開始 → 離して停止"
                        SpeedMeasureMode.TWO_TAP -> "音量キー動作：押して開始 → 押して停止"
                        SpeedMeasureMode.VIDEO -> "動画計測モードでは音量キー計測は無効です"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (measureMode == SpeedMeasureMode.TWO_TAP) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        FilterChip(
                            selected = soundStopEnabled,
                            onClick = onToggleSoundStop,
                            label = { Text("グラブ音で自動停止") }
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

            if (savedSummary != null) {
                HorizontalDivider()
                SpeedGunSavedSummaryActions(
                    summary = savedSummary,
                    onEditPb = {
                        onDismiss()
                        onEditPb()
                    },
                    onDelete = {
                        onDismiss()
                        onDeleteSummary()
                    }
                )
            }
        }
    }
}

@Composable
private fun SpeedGunSavedSummaryActions(
    summary: SpeedGunSummary,
    onEditPb: () -> Unit,
    onDelete: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        val ballLabel = if (summary.isRubberBall) "軟式" else "硬式"
        Text(
            text = String.format(Locale.US, "前回の保存記録（%.2fm・%s）", summary.distanceMeters, ballLabel),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        val medianInit = summary.latestMedianInitialEstKmh.takeIf { it > 0.0 }
            ?: PracticeToolsLogic.estimateInitialPitchSpeedKmh(summary.latestAvgKmh, summary.distanceMeters, summary.isRubberBall)
        val maxInit = summary.latestInitialEstKmh.takeIf { it > 0.0 }
            ?: PracticeToolsLogic.estimateInitialPitchSpeedKmh(summary.latestMaxKmh, summary.distanceMeters, summary.isRubberBall)
        val medianInitText = medianInit?.let { String.format(Locale.US, "（初速約%.1f）", it) }.orEmpty()
        val maxInitText = maxInit?.let { String.format(Locale.US, "（初速約%.1f）", it) }.orEmpty()
        Text(
            text = String.format(
                Locale.US,
                "中央値 %.1f%s ・ 最速 %.1f%s（%d球）",
                summary.latestAvgKmh,
                medianInitText,
                summary.latestMaxKmh,
                maxInitText,
                summary.sampleCount
            ),
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant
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
        if (summary.recentSessions.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "直近の計測履歴（最新${summary.recentSessions.size}回）",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                summary.recentSessions.forEach { entry ->
                    val dateLabel = formatPracticeSessionDate(entry.measuredAt).ifBlank { "-" }
                    val valuesLabel = entry.speedsKmh.joinToString(", ") { String.format(Locale.US, "%.1f", it) }
                    val entryMedInit = entry.medianInitialEstKmh.takeIf { it > 0.0 }
                        ?: PracticeToolsLogic.estimateInitialPitchSpeedKmh(entry.medianKmh, summary.distanceMeters, entry.isRubberBall)
                    val entryMaxInit = entry.maxInitialEstKmh.takeIf { it > 0.0 }
                        ?: PracticeToolsLogic.estimateInitialPitchSpeedKmh(entry.maxKmh, summary.distanceMeters, entry.isRubberBall)
                    val initSuffix = buildList {
                        if (entryMedInit != null) add(String.format(Locale.US, "中初%.1f", entryMedInit))
                        if (entryMaxInit != null) add(String.format(Locale.US, "最初%.1f", entryMaxInit))
                    }.joinToString(" ").let { if (it.isNotEmpty()) " [$it]" else "" }
                    Text(
                        text = "$dateLabel: $valuesLabel$initSuffix",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            OutlinedButton(
                onClick = onEditPb,
                modifier = Modifier.weight(1f)
            ) {
                Icon(imageVector = Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                Text("PBを編集", modifier = Modifier.padding(start = 4.dp), maxLines = 1)
            }
            OutlinedButton(
                onClick = onDelete,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "記録を削除",
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(start = 4.dp),
                    maxLines = 1
                )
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
                modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.sm, vertical = AppSpacing.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "中央値（安定値）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = sessionMedian?.let { String.format(Locale.US, "%.1f", it) } ?: "--.-",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1
                )
                Text(
                    text = "km/h ・ ${sampleCount}球",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = estInitialAvg?.let {
                        String.format(Locale.US, "初速(参考) 約%.1f", it)
                    } ?: "初速(参考) --.-",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
        FlatSectionCard(modifier = Modifier.weight(1f)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.sm, vertical = AppSpacing.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "最速（MAX）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
                Text(
                    text = sessionMax?.let { String.format(Locale.US, "%.1f", it) } ?: "--.-",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
                Text(
                    text = savedSummary?.takeIf { it.pbMaxKmh > 0.0 }?.let {
                        String.format(Locale.US, "自己ベスト %.1f", it.pbMaxKmh)
                    } ?: "km/h",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = estInitialMax?.let {
                        String.format(Locale.US, "初速(参考) 約%.1f", it)
                    } ?: "初速(参考) --.-",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
internal fun SpeedGunSessionHistoryStrip(
    sessionSpeeds: List<Double>,
    onUpdateSpeeds: (List<Double>) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth().heightIn(min = 44.dp),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = AppSpacing.xs, end = 2.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            if (sessionSpeeds.isEmpty()) {
                Box(
                    modifier = Modifier.weight(1f).padding(horizontal = AppSpacing.xs),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = "計測結果がここに並びます（タップで削除）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    itemsIndexed(
                        items = sessionSpeeds,
                        key = { idx, kmh -> "$idx-$kmh" }
                    ) { idx, kmh ->
                        val others = sessionSpeeds.filterIndexed { i, _ -> i != idx }
                        val otherMedian = PracticeToolsLogic.calculateSessionMedian(others)
                        val isOutlier = otherMedian != null && abs(kmh - otherMedian) >= OUTLIER_DIFF_THRESHOLD_KMH
                        InputChip(
                            selected = false,
                            onClick = { onUpdateSpeeds(others) },
                            modifier = Modifier.heightIn(min = 32.dp),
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
                                        String.format(Locale.US, "%d:%.1f!", idx + 1, kmh)
                                    } else {
                                        String.format(Locale.US, "%d:%.1f", idx + 1, kmh)
                                    },
                                    fontFamily = FontFamily.Monospace,
                                    color = if (isOutlier) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "この計測を削除",
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        )
                    }
                }
            }
            TextButton(
                onClick = { onUpdateSpeeds(sessionSpeeds.dropLast(1)) },
                enabled = sessionSpeeds.isNotEmpty(),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.heightIn(min = 36.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Undo,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
                Text("取消", style = MaterialTheme.typography.labelSmall, maxLines = 1)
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
    volumeKeyEnabled: Boolean,
    statusMessage: String?,
    invalidHint: String?,
    onStart: () -> Unit,
    onStop: (Long) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentIsMeasuring by rememberUpdatedState(isMeasuring)
    val currentIsDistanceValid by rememberUpdatedState(isDistanceValid)
    val currentOnStart by rememberUpdatedState(onStart)
    val currentOnStop by rememberUpdatedState(onStop)
    val currentOnCancel by rememberUpdatedState(onCancel)
    val elapsedSec = PracticeToolsLogic.elapsedNanosToSeconds(liveElapsedNanos)
    val timeoutProgress = (liveElapsedNanos.toFloat() / SPEED_TIMEOUT_NANOS.toFloat()).coerceIn(0f, 1f)
    val padModifier = if (measureMode == SpeedMeasureMode.TWO_TAP) {
        Modifier.pointerInput(measureMode) {
            detectTapGestures(
                onTap = {
                    if (currentIsMeasuring) currentOnStop(SystemClock.elapsedRealtimeNanos()) else currentOnStart()
                }
            )
        }
    } else {
        Modifier.pointerInput(measureMode) {
            detectTapGestures(
                onPress = {
                    if (currentIsMeasuring) return@detectTapGestures
                    if (!currentIsDistanceValid) {
                        currentOnStart()
                        return@detectTapGestures
                    }
                    val pressStartNanos = SystemClock.elapsedRealtimeNanos()
                    currentOnStart()
                    var startedByThisPress = true
                    val released = try {
                        tryAwaitRelease()
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        if (currentIsMeasuring || startedByThisPress) currentOnCancel()
                        throw e
                    }
                    val elapsedNanos = SystemClock.elapsedRealtimeNanos() - pressStartNanos
                    val isLikelyUltraShortPress = !currentIsMeasuring && startedByThisPress && elapsedNanos < SPEED_TIMEOUT_NANOS
                    if (currentIsMeasuring) {
                        if (released) currentOnStop(SystemClock.elapsedRealtimeNanos()) else currentOnCancel()
                    } else if (isLikelyUltraShortPress) {
                        currentOnCancel()
                    }
                    startedByThisPress = false
                }
            )
        }
    }

    val volumeGuide = if (volumeKeyEnabled) {
        if (measureMode == SpeedMeasureMode.HOLD) {
            "音量キー：長押し開始 → 離して停止"
        } else {
            "音量キー：押して開始 → 押して停止"
        }
    } else {
        null
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 132.dp)
            .then(padModifier),
        shape = RoundedCornerShape(16.dp),
        color = if (isMeasuring) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (isMeasuring) 1.5.dp else 1.dp,
            color = if (isMeasuring) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Box(
            modifier = Modifier.fillMaxSize().padding(AppSpacing.md),
            contentAlignment = Alignment.Center
        ) {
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
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = String.format(Locale.US, "%.2f s", elapsedSec),
                    style = MaterialTheme.typography.displaySmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = if (isMeasuring) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Box(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isMeasuring) {
                        LinearProgressIndicator(
                            progress = { timeoutProgress },
                            modifier = Modifier.fillMaxWidth(0.7f),
                            color = MaterialTheme.colorScheme.onPrimary,
                            trackColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f)
                        )
                    } else {
                        val subText = volumeGuide
                            ?: if (selectedPlayerName == null) {
                                "お試しモード（選手を選ぶと保存可）"
                            } else {
                                "対象: $selectedPlayerName ・ まとめ保存で上書き"
                            }
                        Text(
                            text = subText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Box(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        !invalidHint.isNullOrBlank() -> Text(
                            text = invalidHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isMeasuring) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        !statusMessage.isNullOrBlank() -> Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isMeasuring) {
                                MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
