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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.content.ContextCompat
import com.example.baseballscoresheet.MainActivity
import com.example.baseballscoresheet.data.PitchDistancePreset
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticeToolsLogic
import com.example.baseballscoresheet.data.SpeedGunSummary
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppToast
import com.example.baseballscoresheet.ui.components.DeleteConfirmContent
import com.example.baseballscoresheet.ui.components.DeleteConfirmDialog
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SPEED_TIMEOUT_NANOS = 2_500_000_000L
private const val PB_JUMP_CONFIRM_THRESHOLD_KMH = 15.0

@Suppress("CyclomaticComplexMethod", "LongMethod")
@Composable
internal fun SpeedGunTab(
    players: List<Player>,
    summaries: List<SpeedGunSummary>,
    onSaveSession: suspend (
        playerId: Long,
        distanceMeters: Double,
        sessionSpeedsKmh: List<Double>,
        isRubberBall: Boolean
    ) -> Boolean,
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
    var isSaving by remember { mutableStateOf(false) }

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
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val audioDetector = remember { SpeedGunAudioDetector() }
    val toneGenerator = remember {
        runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 65) }.getOrNull()
    }
    var ttsReady by remember { mutableStateOf(false) }
    val isDisposedRef = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    val tts = remember {
        var instance: TextToSpeech? = null
        instance = runCatching {
            TextToSpeech(context.applicationContext) { status ->
                mainHandler.post {
                    if (isDisposedRef.get()) return@post
                    ttsReady = (status == TextToSpeech.SUCCESS)
                    if (ttsReady) runCatching { instance?.setLanguage(Locale.JAPAN) }
                }
            }
        }.getOrNull()
        instance
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE || event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                audioDetector.stop()
                isMeasuring = false
                liveElapsedNanos = 0L
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            isDisposedRef.set(true)
            audioDetector.stop()
            runCatching { toneGenerator?.release() }
            runCatching { tts?.stop() }
            runCatching { tts?.shutdown() }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        soundStopEnabled = granted
        AppToast.show(
            if (granted) "グラブ音で停止を有効にしました" else "マイク権限が未許可のため手動2タップで計測します"
        )
    }

    val playBeep: (Int) -> Unit = { toneType ->
        if (beepEnabled) runCatching { toneGenerator?.startTone(toneType, 70) }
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
                statusMessage = null
                invalidHint = "2.5秒を超えたため自動キャンセルしました"
            }
            fromSound && seconds < 0.05 -> {
                playBeep(ToneGenerator.TONE_PROP_NACK)
                statusMessage = null
                invalidHint = "早すぎる停止（雑音の可能性）のため除外しました"
            }
            speed == null -> {
                playBeep(ToneGenerator.TONE_PROP_NACK)
                statusMessage = null
                invalidHint = "現実的な球速範囲（25〜170 km/h）外のため除外しました"
            }
            else -> {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                playBeep(ToneGenerator.TONE_PROP_BEEP2)
                setSessionSpeeds(sessionSpeeds + speed)
                invalidHint = null
                statusMessage = if (fromSound) {
                    val note = if (isPitcherSide) "音速遅延補正あり" else "補正なし"
                    String.format(Locale.US, "グラブ音で停止（%.1f km/h ・ %s）", speed, note)
                } else null
                if (ttsEnabled && ttsReady) {
                    runCatching { tts?.speak("${speed.roundToInt()}キロ", TextToSpeech.QUEUE_FLUSH, null, "speed_gun_tts") }
                }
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
                context, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (measureMode == SpeedMeasureMode.TWO_TAP && soundStopEnabled && !hasMicPermission) {
                statusMessage = "マイク権限が未許可のため手動2タップで計測中です"
            }
            if (measureMode == SpeedMeasureMode.TWO_TAP && soundStopEnabled && hasMicPermission) {
                audioDetector.start(
                    scope = scope,
                    startNanos = now,
                    sensitivity = soundSensitivity,
                    onImpactDetected = { impactNanos ->
                        if (isMeasuring && pressStartNanos == now) finalizeMeasurement(impactNanos, true)
                    },
                    onFallbackError = {
                        invalidHint = "グラブ音監視を開始できませんでした。手動タップで停止できます"
                    }
                )
            }
        }
    }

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

    val currentVolumeEnabled by rememberUpdatedState(volumeKeyEnabled)
    val currentIsMeasuring by rememberUpdatedState(isMeasuring)
    val currentStartFn by rememberUpdatedState(startMeasurement)
    val currentStopFn by rememberUpdatedState(finalizeMeasurement)
    val activity = context as? MainActivity
    DisposableEffect(activity) {
        val listener: (KeyEvent) -> Boolean = listener@{ event ->
            if (!currentVolumeEnabled) return@listener false
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (event.repeatCount == 0) {
                    if (currentIsMeasuring) currentStopFn(SystemClock.elapsedRealtimeNanos(), false) else currentStartFn()
                }
                return@listener true
            }
            event.action == KeyEvent.ACTION_UP
        }
        val prev = activity?.volumeKeyListener
        activity?.volumeKeyListener = listener
        onDispose { if (activity?.volumeKeyListener === listener) activity.volumeKeyListener = prev }
    }

    val sessionMedian = remember(sessionSpeeds) { PracticeToolsLogic.calculateSessionMedian(sessionSpeeds) }
    val sessionMax = remember(sessionSpeeds) { PracticeToolsLogic.calculateSessionMax(sessionSpeeds) }
    val estInitialAvg = remember(sessionMedian, distanceMeters, isRubberBall) {
        sessionMedian?.let { PracticeToolsLogic.estimateInitialPitchSpeedKmh(it, distanceMeters, isRubberBall) }
    }
    val estInitialMax = remember(sessionMax, distanceMeters, isRubberBall) {
        sessionMax?.let { PracticeToolsLogic.estimateInitialPitchSpeedKmh(it, distanceMeters, isRubberBall) }
    }
    val selectedPlayer = remember(players, selectedPlayerId) { selectedPlayerId?.let { pid -> players.find { it.id == pid } } }
    val savedSummary = remember(summaries, selectedPlayerId, distanceMeters) {
        val pid = selectedPlayerId ?: return@remember null
        if (distanceMeters <= 0.0) return@remember null
        PracticeToolsLogic.findSpeedGunSummary(summaries, pid, distanceMeters)
    }

    val executeSave: (List<Double>) -> Unit = { speedsToSave ->
        val target = selectedPlayer
        val canSave = !isSaving && target != null && isDistanceValid
        if (canSave && speedsToSave.isNotEmpty()) {
            val savedDist = distanceMeters
            val savedBall = isRubberBall
            isSaving = true
            scope.launch {
                try {
                    val ok = onSaveSession(target.id, savedDist, speedsToSave, savedBall)
                    if (ok) {
                        if (selectedPlayerId == target.id &&
                            distanceMeters == savedDist &&
                            sessionSpeeds == speedsToSave
                        ) {
                            setSessionSpeeds(emptyList())
                            invalidHint = null
                        }
                        AppToast.show("${target.name}の球速サマリーを保存しました")
                    } else {
                        AppToast.show("保存に失敗しました。もう一度お試しください")
                    }
                } finally {
                    isSaving = false
                }
            }
        }
    }

    if (showDeleteConfirm && selectedPlayer != null && savedSummary != null) {
        DeleteConfirmDialog(
            content = DeleteConfirmContent(
                title = "球速記録を削除",
                message = String.format(Locale.US, "%sの %.2fm 自己ベスト・最新サマリーを削除しますか？", selectedPlayer.name, savedSummary.distanceMeters)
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
                        savedSummary.pbMaxKmh, newMax, newMax - savedSummary.pbMaxKmh
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = { showPbJumpConfirm = false; executeSave(pendingSaveSpeeds) }) { Text("保存する") }
            },
            dismissButton = { TextButton(onClick = { showPbJumpConfirm = false }) { Text("キャンセル") } }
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
        SpeedGunOptionsCard(
            players = players,
            selectedPlayerId = selectedPlayerId,
            selectedPreset = selectedPreset,
            customDistanceText = customDistanceText,
            isDistanceValid = isDistanceValid,
            measureMode = measureMode,
            isRubberBall = isRubberBall,
            beepEnabled = beepEnabled,
            ttsEnabled = ttsEnabled,
            volumeKeyEnabled = volumeKeyEnabled,
            soundStopEnabled = soundStopEnabled,
            soundSensitivity = soundSensitivity,
            isPitcherSide = isPitcherSide,
            onSelectPlayer = { nextId ->
                if (nextId != selectedPlayerId && sessionSpeeds.isNotEmpty()) {
                    setSessionSpeeds(emptyList())
                    invalidHint = null
                    AppToast.show("選手を切り替えたため未保存計測をクリアしました")
                }
                selectedPlayerId = nextId
            },
            onSelectPreset = { next ->
                if (selectedPreset != next && sessionSpeeds.isNotEmpty()) {
                    setSessionSpeeds(emptyList())
                    AppToast.show("距離を切り替えたため未保存計測をクリアしました")
                }
                presetName = next.name
                invalidHint = null
            },
            onCustomDistanceChange = { nextText ->
                if (customDistanceText != nextText && sessionSpeeds.isNotEmpty()) {
                    setSessionSpeeds(emptyList())
                    AppToast.show("距離を変更したため未保存計測をクリアしました")
                }
                customDistanceText = nextText
            },
            onSelectMeasureMode = { audioDetector.stop(); isMeasuring = false; measureModeName = it.name },
            onSelectRubberBall = { isRubberBall = it },
            onToggleBeep = { beepEnabled = !beepEnabled },
            onToggleTts = { ttsEnabled = !ttsEnabled },
            onToggleVolumeKey = { volumeKeyEnabled = !volumeKeyEnabled },
            onToggleSoundStop = {
                if (soundStopEnabled) {
                    soundStopEnabled = false
                    audioDetector.stop()
                } else {
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    if (granted) soundStopEnabled = true else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            onSelectSensitivity = { soundSensitivityName = it.name },
            onSelectPitcherSide = { isPitcherSide = it }
        )
        SpeedGunSummaryCards(sessionMedian, sessionMax, sessionSpeeds.size, estInitialAvg, estInitialMax, savedSummary)
        if (sessionSpeeds.isNotEmpty()) {
            SpeedGunSessionChipsCard(sessionSpeeds = sessionSpeeds, onUpdateSpeeds = setSessionSpeeds)
        }
        SpeedGunMeasurePad(
            measureMode = measureMode,
            isMeasuring = isMeasuring,
            isDistanceValid = isDistanceValid,
            distanceMeters = distanceMeters,
            liveElapsedNanos = liveElapsedNanos,
            selectedPlayerName = selectedPlayer?.name,
            onStart = startMeasurement,
            onStop = { endNanos -> finalizeMeasurement(endNanos, false) },
            onCancel = { audioDetector.stop(); isMeasuring = false; liveElapsedNanos = 0L }
        )
        statusMessage?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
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
                onClick = { setSessionSpeeds(emptyList()); invalidHint = null },
                enabled = sessionSpeeds.isNotEmpty(),
                modifier = Modifier.weight(1f)
            ) { Text("リセット") }
            Button(
                onClick = {
                    val currentPb = savedSummary?.pbMaxKmh ?: 0.0
                    val newMax = sessionSpeeds.maxOrNull() ?: 0.0
                    if (currentPb > 0.0 && newMax - currentPb >= PB_JUMP_CONFIRM_THRESHOLD_KMH) {
                        pendingSaveSpeeds = sessionSpeeds
                        showPbJumpConfirm = true
                    } else {
                        executeSave(sessionSpeeds)
                    }
                },
                enabled = !isSaving && selectedPlayer != null && sessionSpeeds.isNotEmpty() && isDistanceValid,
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
            SpeedGunSavedSummaryCard(
                summary = sum,
                onEditPb = { showPbEditSheet = true },
                onDelete = { showDeleteConfirm = true }
            )
        }
    }
}
