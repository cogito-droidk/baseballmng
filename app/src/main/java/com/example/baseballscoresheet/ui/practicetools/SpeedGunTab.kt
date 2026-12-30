package com.example.baseballscoresheet.ui.practicetools

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.view.KeyEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.baseballscoresheet.MainActivity
import com.example.baseballscoresheet.data.PitchDistancePreset
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticeToolsLogic
import com.example.baseballscoresheet.data.SpeedGunSummary
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.AppToast
import com.example.baseballscoresheet.ui.components.DeleteConfirmContent
import com.example.baseballscoresheet.ui.components.DeleteConfirmDialog
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.Undo
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SPEED_SESSION_TARGET = 3
private const val SPEED_TIMEOUT_NANOS = 2_500_000_000L
private const val OUTLIER_DIFF_THRESHOLD_KMH = 25.0
private const val PB_JUMP_CONFIRM_THRESHOLD_KMH = 15.0

private enum class SpeedMeasureMode(val label: String) {
    TWO_TAP("2タップ計測（推奨）"),
    HOLD("長押し計測")
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun SpeedGunTab(
    players: List<Player>,
    summaries: List<SpeedGunSummary>,
    onSaveSession: suspend (playerId: Long, distanceMeters: Double, sessionSpeedsKmh: List<Double>) -> Boolean,
    onDeleteSummary: suspend (playerId: Long, distanceMeters: Double) -> Boolean,
    onUpdatePb: suspend (
        playerId: Long,
        distanceMeters: Double,
        newPbMaxKmh: Double,
        clearPreviousPb: Boolean
    ) -> Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var selectedPlayerId by rememberSaveable { mutableStateOf<Long?>(null) }
    var presetName by rememberSaveable { mutableStateOf(PitchDistancePreset.ELEMENTARY.name) }
    var customDistanceText by rememberSaveable { mutableStateOf("16.0") }
    var isRubberBall by rememberSaveable { mutableStateOf(true) }
    var measureModeName by rememberSaveable { mutableStateOf(SpeedMeasureMode.TWO_TAP.name) }
    var soundStopEnabled by rememberSaveable { mutableStateOf(false) }
    var soundSensitivityName by rememberSaveable { mutableStateOf(SpeedGunSoundSensitivity.MEDIUM.name) }
    var isPitcherSide by rememberSaveable { mutableStateOf(true) }
    var beepEnabled by rememberSaveable { mutableStateOf(true) }
    var ttsEnabled by rememberSaveable { mutableStateOf(false) }
    var volumeKeyEnabled by rememberSaveable { mutableStateOf(false) }
    var sessionSpeedsCsv by rememberSaveable { mutableStateOf("") }

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showPbEditSheet by remember { mutableStateOf(false) }
    var showPbJumpConfirm by remember { mutableStateOf(false) }
    var pendingSaveSpeeds by remember { mutableStateOf<List<Double>>(emptyList()) }

    val selectedPreset = remember(presetName) {
        PitchDistancePreset.entries.find { it.name == presetName } ?: PitchDistancePreset.ELEMENTARY
    }
    val measureMode = remember(measureModeName) {
        SpeedMeasureMode.entries.find { it.name == measureModeName } ?: SpeedMeasureMode.TWO_TAP
    }
    val soundSensitivity = remember(soundSensitivityName) {
        SpeedGunSoundSensitivity.entries.find { it.name == soundSensitivityName } ?: SpeedGunSoundSensitivity.MEDIUM
    }
    val customDistanceParsed = remember(selectedPreset, customDistanceText) {
        if (selectedPreset == PitchDistancePreset.CUSTOM) {
            PracticeToolsLogic.parseCustomDistanceMeters(customDistanceText)
        } else {
            selectedPreset.meters
        }
    }
    val isDistanceValid = customDistanceParsed != null && customDistanceParsed > 0.0
    val distanceMeters = customDistanceParsed ?: 0.0

    val sessionSpeeds = remember(sessionSpeedsCsv) {
        if (sessionSpeedsCsv.isBlank()) {
            emptyList()
        } else {
            sessionSpeedsCsv.split(',').mapNotNull { it.toDoubleOrNull()?.takeIf { v -> v.isFinite() && v > 0.0 } }
        }
    }
    val setSessionSpeeds: (List<Double>) -> Unit = { updated ->
        sessionSpeedsCsv = updated.joinToString(",") { String.format(Locale.US, "%.2f", it) }
    }

    var isMeasuring by remember { mutableStateOf(false) }
    var pressStartNanos by remember { mutableLongStateOf(0L) }
    var liveElapsedNanos by remember { mutableLongStateOf(0L) }
    var invalidHint by remember { mutableStateOf<String?>(null) }

    val audioDetector = remember { SpeedGunAudioDetector() }
    val toneGenerator = remember {
        runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 65) }.getOrNull()
    }
    var ttsReady by remember { mutableStateOf(false) }
    val tts = remember {
        var instance: TextToSpeech? = null
        instance = runCatching {
            TextToSpeech(context.applicationContext) { status ->
                ttsReady = (status == TextToSpeech.SUCCESS)
                if (ttsReady) {
                    runCatching { instance?.setLanguage(Locale.JAPAN) }
                }
            }
        }.getOrNull()
        instance
    }

    DisposableEffect(Unit) {
        onDispose {
            audioDetector.stop()
            runCatching { toneGenerator?.release() }
            runCatching { tts?.stop() }
            runCatching { tts?.shutdown() }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            soundStopEnabled = true
            AppToast.show("捕球音オートストップを有効にしました（実験的）")
        } else {
            soundStopEnabled = false
            AppToast.show("マイク権限が未許可のため手動2タップで計測します")
        }
    }

    val playBeep: (Int) -> Unit = { toneType ->
        if (beepEnabled) {
            runCatching { toneGenerator?.startTone(toneType, 70) }
        }
    }
    val speakSpeed: (Double) -> Unit = { kmh ->
        if (ttsEnabled && ttsReady) {
            val rounded = kmh.roundToInt()
            runCatching { tts?.speak("${rounded}キロ", TextToSpeech.QUEUE_FLUSH, null, "speed_gun_tts") }
        }
    }

    val finalizeMeasurement: (Long, Boolean) -> Unit = { endNanos, fromSound ->
        audioDetector.stop()
        val rawElapsed = (endNanos - pressStartNanos).coerceAtLeast(0L)
        isMeasuring = false
        liveElapsedNanos = 0L
        val compensated = if (fromSound) {
            PracticeToolsLogic.compensateSoundTravelNanos(rawElapsed, distanceMeters, isPitcherSide)
        } else {
            rawElapsed
        }
        val seconds = PracticeToolsLogic.elapsedNanosToSeconds(compensated)
        val speed = PracticeToolsLogic.calculatePitchSpeedKmh(distanceMeters, compensated)
        when {
            seconds > PracticeToolsLogic.MAX_VALID_PITCH_SECONDS -> {
                playBeep(ToneGenerator.TONE_PROP_NACK)
                invalidHint = "2.5秒を超えたため自動キャンセルしました"
            }
            speed == null -> {
                playBeep(ToneGenerator.TONE_PROP_NACK)
                invalidHint = "現実的な球速範囲（25〜170 km/h）外のため除外しました"
            }
            else -> {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                playBeep(ToneGenerator.TONE_PROP_BEEP2)
                setSessionSpeeds(sessionSpeeds + speed)
                invalidHint = if (fromSound) {
                    val note = if (isPitcherSide) "音速遅延補正あり" else "補正なし"
                    String.format(Locale.US, "捕球音検知で停止（%.1f km/h ・ %s）", speed, note)
                } else {
                    null
                }
                speakSpeed(speed)
            }
        }
    }

    val startMeasurement: () -> Unit = {
        if (!isDistanceValid) {
            invalidHint = "正しい距離（1.0〜50.0m）を入力してください"
        } else {
            val now = SystemClock.elapsedRealtimeNanos()
            pressStartNanos = now
            liveElapsedNanos = 0L
            invalidHint = null
            isMeasuring = true
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            playBeep(ToneGenerator.TONE_PROP_BEEP)
            val hasMicPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (measureMode == SpeedMeasureMode.TWO_TAP && soundStopEnabled && hasMicPermission) {
                audioDetector.start(
                    scope = scope,
                    startNanos = now,
                    sensitivity = soundSensitivity,
                    onImpactDetected = { impactNanos ->
                        if (isMeasuring && pressStartNanos == now) {
                            finalizeMeasurement(impactNanos, true)
                        }
                    },
                    onFallbackError = {
                        invalidHint = "捕球音監視を開始できませんでした。手動タップで停止できます"
                    }
                )
            }
        }
    }

    // ライブ経過秒更新 & 2.5秒自動タイムアウト
    LaunchedEffect(isMeasuring, pressStartNanos) {
        if (!isMeasuring) return@LaunchedEffect
        val start = pressStartNanos
        while (isMeasuring && pressStartNanos == start) {
            val elapsed = (SystemClock.elapsedRealtimeNanos() - start).coerceAtLeast(0L)
            liveElapsedNanos = elapsed
            if (elapsed >= SPEED_TIMEOUT_NANOS) {
                audioDetector.stop()
                isMeasuring = false
                liveElapsedNanos = 0L
                playBeep(ToneGenerator.TONE_PROP_NACK)
                invalidHint = "2.5秒超過のため自動タイムアウトしました"
                break
            }
            delay(16L)
        }
    }

    // 音量ボタン計測フック（画面表示中のみ有効）
    val currentVolumeEnabled by rememberUpdatedState(volumeKeyEnabled)
    val currentIsMeasuring by rememberUpdatedState(isMeasuring)
    val currentStartFn by rememberUpdatedState(startMeasurement)
    val currentStopFn by rememberUpdatedState(finalizeMeasurement)
    val activity = context as? MainActivity
    DisposableEffect(activity) {
        val listener: (KeyEvent) -> Boolean = listener@{ event ->
            if (!currentVolumeEnabled) return@listener false
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                if (currentIsMeasuring) {
                    currentStopFn(SystemClock.elapsedRealtimeNanos(), false)
                } else {
                    currentStartFn()
                }
                return@listener true
            }
            event.action == KeyEvent.ACTION_UP
        }
        val prev = activity?.volumeKeyListener
        activity?.volumeKeyListener = listener
        onDispose {
            if (activity?.volumeKeyListener === listener) {
                activity.volumeKeyListener = prev
            }
        }
    }

    val sessionMedian = remember(sessionSpeeds) { PracticeToolsLogic.calculateSessionMedian(sessionSpeeds) }
    val sessionMax = remember(sessionSpeeds) { PracticeToolsLogic.calculateSessionMax(sessionSpeeds) }
    val estInitialAvg = remember(sessionMedian, distanceMeters, isRubberBall) {
        sessionMedian?.let { PracticeToolsLogic.estimateInitialPitchSpeedKmh(it, distanceMeters, isRubberBall) }
    }
    val estInitialMax = remember(sessionMax, distanceMeters, isRubberBall) {
        sessionMax?.let { PracticeToolsLogic.estimateInitialPitchSpeedKmh(it, distanceMeters, isRubberBall) }
    }
    val selectedPlayer = remember(players, selectedPlayerId) {
        selectedPlayerId?.let { pid -> players.find { it.id == pid } }
    }
    val savedSummary = remember(summaries, selectedPlayerId, distanceMeters) {
        val pid = selectedPlayerId ?: return@remember null
        if (distanceMeters <= 0.0) return@remember null
        PracticeToolsLogic.findSpeedGunSummary(summaries, pid, distanceMeters)
    }

    val executeSave: (List<Double>) -> Unit = { speedsToSave ->
        val target = selectedPlayer
        if (target != null && isDistanceValid && speedsToSave.isNotEmpty()) {
            scope.launch {
                val ok = onSaveSession(target.id, distanceMeters, speedsToSave)
                if (ok) {
                    setSessionSpeeds(emptyList())
                    invalidHint = null
                    AppToast.show("${target.name}の球速サマリーを保存しました")
                } else {
                    AppToast.show("保存に失敗しました。もう一度お試しください")
                }
            }
        }
    }

    if (showDeleteConfirm && selectedPlayer != null && savedSummary != null) {
        DeleteConfirmDialog(
            content = DeleteConfirmContent(
                title = "球速記録を削除",
                message = String.format(
                    Locale.US,
                    "%sの %.2fm 自己ベスト・最新サマリーを削除しますか？",
                    selectedPlayer.name,
                    savedSummary.distanceMeters
                )
            ),
            onConfirm = {
                showDeleteConfirm = false
                scope.launch {
                    val ok = onDeleteSummary(selectedPlayer.id, savedSummary.distanceMeters)
                    AppToast.show(if (ok) "${selectedPlayer.name}の球速記録を削除しました" else "削除に失敗しました")
                }
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }

    if (showPbJumpConfirm && selectedPlayer != null && savedSummary != null) {
        val newMax = pendingSaveSpeeds.maxOrNull() ?: 0.0
        AlertDialog(
            onDismissRequest = { showPbJumpConfirm = false },
            title = { Text("自己ベスト大幅更新の確認") },
            text = {
                Text(
                    String.format(
                        Locale.US,
                        "現在の自己ベスト %.1f km/h から %.1f km/h（+%.1f km/h）へ大幅更新されます。計測ミスがないか確認して保存してください。",
                        savedSummary.pbMaxKmh,
                        newMax,
                        newMax - savedSummary.pbMaxKmh
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPbJumpConfirm = false
                        executeSave(pendingSaveSpeeds)
                    }
                ) { Text("保存する") }
            },
            dismissButton = {
                TextButton(onClick = { showPbJumpConfirm = false }) { Text("キャンセル") }
            }
        )
    }

    if (showPbEditSheet && selectedPlayer != null && savedSummary != null) {
        SpeedGunPbEditSheet(
            playerName = selectedPlayer.name,
            summary = savedSummary,
            onDismiss = { showPbEditSheet = false },
            onApplyPb = { newPb, clearPrev ->
                showPbEditSheet = false
                scope.launch {
                    val ok = onUpdatePb(selectedPlayer.id, savedSummary.distanceMeters, newPb, clearPrev)
                    AppToast.show(
                        when {
                            !ok -> "自己ベストの更新に失敗しました"
                            newPb <= 0.0 -> "自己ベストをクリアしました"
                            else -> String.format(Locale.US, "自己ベストを %.1f km/h に更新しました", newPb)
                        }
                    )
                }
            }
        )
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
                    onSelectPlayer = { nextId ->
                        if (nextId != selectedPlayerId && sessionSpeeds.isNotEmpty()) {
                            setSessionSpeeds(emptyList())
                            invalidHint = null
                            AppToast.show("選手を切り替えたため未保存計測をクリアしました")
                        }
                        selectedPlayerId = nextId
                    }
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
                            onClick = {
                                presetName = preset.name
                                invalidHint = null
                            },
                            label = { Text(preset.shortLabel) }
                        )
                    }
                }
                if (selectedPreset == PitchDistancePreset.CUSTOM) {
                    OutlinedTextField(
                        value = customDistanceText,
                        onValueChange = { customDistanceText = it },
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
                            onClick = {
                                audioDetector.stop()
                                isMeasuring = false
                                measureModeName = mode.name
                            },
                            shape = SegmentedButtonDefaults.itemShape(idx, SpeedMeasureMode.entries.size),
                            label = { Text(mode.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    FilterChip(
                        selected = isRubberBall,
                        onClick = { isRubberBall = true },
                        label = { Text("軟式") }
                    )
                    FilterChip(
                        selected = !isRubberBall,
                        onClick = { isRubberBall = false },
                        label = { Text("硬式") }
                    )
                    FilterChip(
                        selected = beepEnabled,
                        onClick = { beepEnabled = !beepEnabled },
                        label = { Text("ビープ音") }
                    )
                    FilterChip(
                        selected = ttsEnabled,
                        onClick = { ttsEnabled = !ttsEnabled },
                        label = { Text("音声読上") }
                    )
                    FilterChip(
                        selected = volumeKeyEnabled,
                        onClick = { volumeKeyEnabled = !volumeKeyEnabled },
                        label = { Text("音量キー") }
                    )
                }
                if (measureMode == SpeedMeasureMode.TWO_TAP) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        FilterChip(
                            selected = soundStopEnabled,
                            onClick = {
                                if (soundStopEnabled) {
                                    soundStopEnabled = false
                                    audioDetector.stop()
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        soundStopEnabled = true
                                    } else {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            },
                            label = { Text("捕球音ストップ(実験)") }
                        )
                        if (soundStopEnabled) {
                            SpeedGunSoundSensitivity.entries.forEach { sens ->
                                FilterChip(
                                    selected = soundSensitivity == sens,
                                    onClick = { soundSensitivityName = sens.name },
                                    label = { Text("感度:${sens.label}") }
                                )
                            }
                            FilterChip(
                                selected = isPitcherSide,
                                onClick = { isPitcherSide = true },
                                label = { Text("投手横(音速補正)") }
                            )
                            FilterChip(
                                selected = !isPitcherSide,
                                onClick = { isPitcherSide = false },
                                label = { Text("捕手横(補正なし)") }
                            )
                        }
                    }
                }
            }
        }

        // 中央値（安定値）＋ 最速（MAX） 2枚カード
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
                        text = "km/h ・ ${sessionSpeeds.size} / $SPEED_SESSION_TARGET 球",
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

        // 各球チップ（外れ値強調・個別削除・直前取消）
        if (sessionSpeeds.isNotEmpty()) {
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
                        TextButton(
                            onClick = { setSessionSpeeds(sessionSpeeds.dropLast(1)) }
                        ) {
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
                                onClick = {
                                    setSessionSpeeds(others)
                                },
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

        // 計測パッド（2タップ / 長押し）
        val elapsedSec = PracticeToolsLogic.elapsedNanosToSeconds(liveElapsedNanos)
        val timeoutProgress = (liveElapsedNanos.toFloat() / SPEED_TIMEOUT_NANOS.toFloat()).coerceIn(0f, 1f)
        val padModifier = if (measureMode == SpeedMeasureMode.TWO_TAP) {
            Modifier.pointerInput(isDistanceValid, distanceMeters, sessionSpeeds, isMeasuring, soundStopEnabled, soundSensitivity, isPitcherSide) {
                detectTapGestures(
                    onTap = {
                        if (isMeasuring) {
                            finalizeMeasurement(SystemClock.elapsedRealtimeNanos(), false)
                        } else {
                            startMeasurement()
                        }
                    }
                )
            }
        } else {
            Modifier.pointerInput(isDistanceValid, distanceMeters, sessionSpeeds) {
                detectTapGestures(
                    onPress = {
                        if (!isDistanceValid) {
                            invalidHint = "正しい距離（1.0〜50.0m）を入力してください"
                            return@detectTapGestures
                        }
                        startMeasurement()
                        try {
                            val released = tryAwaitRelease()
                            if (released && isMeasuring) {
                                finalizeMeasurement(SystemClock.elapsedRealtimeNanos(), false)
                            } else {
                                audioDetector.stop()
                                isMeasuring = false
                                liveElapsedNanos = 0L
                            }
                        } catch (_: Throwable) {
                            audioDetector.stop()
                            isMeasuring = false
                            liveElapsedNanos = 0L
                        }
                    }
                )
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .then(padModifier),
            shape = RoundedCornerShape(16.dp),
            color = if (isMeasuring) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        ) {
            Box(
                modifier = Modifier.padding(AppSpacing.md),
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
                        color = if (isMeasuring) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = String.format(Locale.US, "%.2f s", elapsedSec),
                        style = MaterialTheme.typography.headlineSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = if (isMeasuring) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer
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
                            text = if (selectedPlayer == null) {
                                "お試しモード（保存するには選手を選択）"
                            } else {
                                "対象: ${selectedPlayer.name} ・ まとめ保存で上書き"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        invalidHint?.let { hint ->
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            OutlinedButton(
                onClick = {
                    setSessionSpeeds(emptyList())
                    invalidHint = null
                },
                enabled = sessionSpeeds.isNotEmpty(),
                modifier = Modifier.weight(1f)
            ) { Text("リセット") }
            Button(
                onClick = {
                    val speedsToSave = sessionSpeeds
                    val currentPb = savedSummary?.pbMaxKmh ?: 0.0
                    val newMax = speedsToSave.maxOrNull() ?: 0.0
                    if (currentPb > 0.0 && newMax - currentPb >= PB_JUMP_CONFIRM_THRESHOLD_KMH) {
                        pendingSaveSpeeds = speedsToSave
                        showPbJumpConfirm = true
                    } else {
                        executeSave(speedsToSave)
                    }
                },
                enabled = selectedPlayer != null && sessionSpeeds.isNotEmpty() && isDistanceValid,
                modifier = Modifier.weight(1.6f)
            ) {
                Text(
                    text = if (selectedPlayer != null) "${selectedPlayer.name}にまとめて保存" else "選手を選ぶと保存可",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        savedSummary?.let { sum ->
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
                        Text(
                            text = String.format(Locale.US, "前回の保存記録（%.2fm）", sum.distanceMeters),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "中央値 %.1f km/h ・ 最速 %.1f km/h（%d球）",
                                sum.latestAvgKmh,
                                sum.latestMaxKmh,
                                sum.sampleCount
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NeutralTag(
                                text = String.format(Locale.US, "自己ベスト %.1f km/h", sum.pbMaxKmh),
                                accent = sum.pbMaxKmh > 0.0
                            )
                            if (sum.previousPbMaxKmh > 0.0) {
                                Text(
                                    text = String.format(Locale.US, "（前回PB %.1f）", sum.previousPbMaxKmh),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    IconButton(onClick = { showPbEditSheet = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "MAXを修正",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "球速記録を削除",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}
