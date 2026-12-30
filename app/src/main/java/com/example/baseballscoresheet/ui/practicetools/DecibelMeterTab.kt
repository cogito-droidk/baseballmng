package com.example.baseballscoresheet.ui.practicetools

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.baseballscoresheet.data.DecibelGameMode
import com.example.baseballscoresheet.data.DecibelMode
import com.example.baseballscoresheet.data.PracticeToolsLogic
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.safeLaunch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Suppress("CyclomaticComplexMethod", "LongMethod")
@Composable
internal fun DecibelMeterTab(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var modeName by rememberSaveable { mutableStateOf(DecibelMode.SOLO.name) }
    val mode = remember(modeName) {
        DecibelMode.entries.find { it.name == modeName } ?: DecibelMode.SOLO
    }
    var gameModeName by rememberSaveable { mutableStateOf(DecibelGameMode.KEEP_3S.name) }
    val gameMode = remember(gameModeName) {
        DecibelGameMode.entries.find { it.name == gameModeName } ?: DecibelGameMode.KEEP_3S
    }
    var settingsExpanded by rememberSaveable { mutableStateOf(false) }
    var targetDb by rememberSaveable(modeName) { mutableIntStateOf(mode.defaultTargetDb) }

    var isMeasuring by remember { mutableStateOf(false) }
    var isStarting by remember { mutableStateOf(false) }
    var currentDb by remember { mutableIntStateOf(40) }
    var peakDb by remember { mutableIntStateOf(0) }
    var sustainedSeconds by remember { mutableStateOf(0.0) }
    var isInGrace by remember { mutableStateOf(false) }
    var shortNoiseHint by remember { mutableStateOf<String?>(null) }
    var isClipping by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var audioRecordRef by remember { mutableStateOf<AudioRecord?>(null) }
    var captureJob by remember { mutableStateOf<Job?>(null) }
    var releaseJob by remember { mutableStateOf<Job?>(null) }

    fun stopMeasuring(resetSustained: Boolean = true) {
        isMeasuring = false
        isClipping = false
        isInGrace = false
        if (resetSustained) {
            sustainedSeconds = 0.0
        }
        val jobToStop = captureJob
        captureJob = null
        val rec = audioRecordRef
        audioRecordRef = null
        val prevRelease = releaseJob
        if (jobToStop != null || rec != null) {
            releaseJob = kotlinx.coroutines.CoroutineScope(Dispatchers.Default).launch {
                jobToStop?.cancel()
                if (rec != null) {
                    runCatching {
                        if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                            rec.stop()
                        }
                    }
                }
                runCatching { jobToStop?.join() }
                runCatching { prevRelease?.join() }
                if (rec != null) {
                    runCatching { rec.release() }
                }
            }
        }
    }

    fun finishSession() {
        stopMeasuring(resetSustained = false)
        shortNoiseHint = if (peakDb > 0) {
            String.format(java.util.Locale.US, "終了！記録 %ddB（持続 %.1fs）", peakDb, sustainedSeconds)
        } else {
            "有効な持続声が検知されませんでした（0.5秒以上キープしよう）"
        }
    }

    @SuppressLint("MissingPermission")
    fun startMeasuring() {
        if (isStarting || isMeasuring) return
        isStarting = true
        stopMeasuring()
        errorMessage = null
        shortNoiseHint = null
        val pendingRelease = releaseJob
        var myJob: Job? = null
        myJob = scope.launch(Dispatchers.Default) {
            try {
            runCatching { pendingRelease?.join() }
            if (!isActive) return@launch
            val sampleRate = 16000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) {
                withContext(Dispatchers.Main) {
                    errorMessage = "この端末ではマイク計測を開始できませんでした"
                }
                return@launch
            }
            val bufferSize = maxOf(minBuf, 2048)
            val recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
            }.getOrNull()

            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { recorder?.release() }
                withContext(Dispatchers.Main) {
                    errorMessage = "マイクの初期化に失敗しました"
                }
                return@launch
            }

            val started = runCatching { recorder.startRecording() }.isSuccess
            if (!started) {
                runCatching { recorder.release() }
                withContext(Dispatchers.Main) {
                    errorMessage = "マイク入力の開始に失敗しました"
                }
                return@launch
            }

            if (!isActive) {
                runCatching {
                    if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        recorder.stop()
                    }
                }
                runCatching { recorder.release() }
                return@launch
            }
            val registered = try {
                withContext(Dispatchers.Main) {
                    if (!isActive) {
                        false
                    } else {
                        audioRecordRef = recorder
                        isMeasuring = true
                        isStarting = false
                        true
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                runCatching {
                    if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        recorder.stop()
                    }
                }
                runCatching { recorder.release() }
                throw e
            }
            if (!registered) {
                runCatching {
                    if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        recorder.stop()
                    }
                }
                runCatching { recorder.release() }
                return@launch
            }
            val buffer = ShortArray(1024)
            var segStartMs: Long? = null
            var lastAboveMs = 0L
            val segDbs = mutableListOf<Int>()
            val sessionStartMs = android.os.SystemClock.elapsedRealtime()
            val maxDurationMs = gameMode.durationSeconds?.let { it * 1000L }
            try {
                var shouldStop = false
                while (isActive && isMeasuring && !shouldStop) {
                    val nowMs = android.os.SystemClock.elapsedRealtime()
                    if (maxDurationMs != null && nowMs - sessionStartMs >= maxDurationMs) {
                        withContext(Dispatchers.Main) { finishSession() }
                        shouldStop = true
                    } else {
                        val read = runCatching { recorder.read(buffer, 0, buffer.size) }.getOrElse { -1 }
                        if (read < 0) {
                            withContext(Dispatchers.Main) {
                                if (isActive && isMeasuring) {
                                    errorMessage = "マイク入力の読み取りに失敗しました"
                                    stopMeasuring()
                                }
                            }
                            shouldStop = true
                        } else if (read > 0) {
                            val reading = PracticeToolsLogic.calculateApproxDecibel(buffer, read)
                            var updatedSustainSec = 0.0
                            var updatedGrace = false
                            var commitAvgDb: Int? = null
                            var showShortHint = false
                            if (reading.db >= PracticeToolsLogic.DECIBEL_SUSTAIN_THRESHOLD_DB) {
                                if (segStartMs == null) segStartMs = nowMs
                                lastAboveMs = nowMs
                                segDbs.add(reading.db)
                                updatedSustainSec = ((nowMs - (segStartMs ?: nowMs)).coerceAtLeast(0L)) / 1000.0
                                if (nowMs - (segStartMs ?: nowMs) >= PracticeToolsLogic.DECIBEL_MIN_SUSTAIN_MILLIS) {
                                    commitAvgDb = segDbs.average().toInt()
                                }
                            } else if (segStartMs != null) {
                                val gap = nowMs - lastAboveMs
                                if (gap <= PracticeToolsLogic.DECIBEL_GRACE_MILLIS) {
                                    updatedGrace = true
                                    updatedSustainSec = ((lastAboveMs - (segStartMs ?: lastAboveMs)).coerceAtLeast(0L)) / 1000.0
                                } else {
                                    val totalMs = (lastAboveMs - (segStartMs ?: lastAboveMs)).coerceAtLeast(0L)
                                    if (totalMs < PracticeToolsLogic.DECIBEL_MIN_SUSTAIN_MILLIS) {
                                        showShortHint = true
                                    }
                                    segStartMs = null
                                    segDbs.clear()
                                }
                            }
                            withContext(Dispatchers.Main) {
                                if (isActive && isMeasuring) {
                                    currentDb = reading.db
                                    isClipping = reading.isClipping
                                    sustainedSeconds = updatedSustainSec
                                    isInGrace = updatedGrace
                                    if (commitAvgDb != null && commitAvgDb > peakDb) {
                                        peakDb = commitAvgDb
                                        shortNoiseHint = null
                                    } else if (showShortHint) {
                                        shortNoiseHint = "短いため無効（0.5秒以上キープしよう）"
                                    }
                                }
                            }
                        }
                    }
                }
            } finally {
                // Buffer is discarded immediately; no audio data is saved or transmitted.
                buffer.fill(0)
            }
            } finally {
                withContext(Dispatchers.Main + kotlinx.coroutines.NonCancellable) {
                    if (captureJob === myJob || captureJob == null) {
                        isStarting = false
                    }
                }
            }
        }
        captureJob = myJob
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                startMeasuring()
            }
        } else {
            errorMessage = "マイク権限が許可されていないため計測できません"
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                stopMeasuring()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            stopMeasuring()
        }
    }

    val currentLevel = remember(currentDb) { PracticeToolsLogic.resolveDecibelLevel(currentDb) }
    val peakLevel = remember(peakDb) {
        if (peakDb > 0) PracticeToolsLogic.resolveDecibelLevel(peakDb) else null
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            DecibelGameMode.entries.forEachIndexed { idx, gm ->
                SegmentedButton(
                    selected = gameMode == gm,
                    onClick = {
                        if (isMeasuring) stopMeasuring()
                        shortNoiseHint = null
                        errorMessage = null
                        gameModeName = gm.name
                    },
                    shape = SegmentedButtonDefaults.itemShape(idx, DecibelGameMode.entries.size),
                    label = { Text(gm.label, maxLines = 1, softWrap = false) }
                )
            }
        }

        FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${mode.label}・目標 ${targetDb}dB（${mode.distanceGuide}）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { settingsExpanded = !settingsExpanded }) {
                        Text(if (settingsExpanded) "設定を閉じる" else "設定")
                    }
                }
                if (settingsExpanded) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        DecibelMode.entries.forEach { m ->
                            FilterChip(
                                selected = mode == m,
                                onClick = {
                                    modeName = m.name
                                    targetDb = m.defaultTargetDb
                                },
                                label = { Text("${m.label}（${m.defaultTargetDb}dB）") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "目標音量",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${targetDb} dB",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = targetDb.toFloat(),
                            onValueChange = { targetDb = it.toInt() },
                            valueRange = 60f..95f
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
                if (isClipping) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = "ちょっと近すぎるよ！1歩さがろう",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "$currentDb",
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = if (currentDb >= targetDb) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                    Text(
                        text = "dB",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                Text(
                    text = currentLevel.metaphor,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (peakLevel != null) {
                        "今日の最高: ${peakDb}dB（${peakLevel.metaphor}）"
                    } else {
                        "今日の最高: -- dB"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                // 2本バー表示：瞬間音量 ＋ 持続ゲージ
                val instantProgress = ((currentDb - 30) / 75f).coerceIn(0f, 1f)
                val sustainGoalSec = (gameMode.durationSeconds ?: 1).toFloat()
                val sustainProgress = (sustainedSeconds.toFloat() / sustainGoalSec).coerceIn(0f, 1f)
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "瞬間音量 ${currentDb}dB",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LinearProgressIndicator(
                        progress = { instantProgress },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )
                    val graceSuffix = if (isInGrace) "（息継ぎ許容中）" else ""
                    Text(
                        text = String.format(java.util.Locale.US, "持続ゲージ %.1fs%s", sustainedSeconds, graceSuffix),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LinearProgressIndicator(
                        progress = { sustainProgress },
                        modifier = Modifier.fillMaxWidth(),
                        color = if (sustainedSeconds >= 0.5) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )
                }
                shortNoiseHint?.let { hint ->
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
                errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Button(
                enabled = !isStarting || isMeasuring,
                onClick = {
                    if (isMeasuring) {
                        stopMeasuring()
                    } else {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            startMeasuring()
                        } else {
                            permissionLauncher.safeLaunch(Manifest.permission.RECORD_AUDIO, context)
                        }
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text(if (isMeasuring) "計測ストップ" else "計測スタート")
            }
            OutlinedButton(
                onClick = { peakDb = 0 },
                modifier = Modifier.weight(1f)
            ) {
                Text("最高記録クリア")
            }
        }

        FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.md),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "音量レベル図鑑（8段階）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
                PracticeToolsLogic.decibelLevels.forEach { lvl ->
                    val isActive = lvl == currentLevel
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = if (isActive) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = if (isActive) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            null
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = lvl.rangeLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Text(
                                text = lvl.metaphor,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                textAlign = TextAlign.End
                            )
                        }
                    }
                }
            }
        }

        Text(
            text = "※音声の録音・保存・外部送信は一切行いません。瞬間振幅（RMS）から目安dBを算出して即破棄します。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
