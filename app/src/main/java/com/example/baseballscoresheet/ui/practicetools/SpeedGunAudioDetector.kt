package com.example.baseballscoresheet.ui.practicetools

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class SpeedGunSoundSensitivity(
    val label: String,
    val spikeRatio: Double,
    val minRms: Double
) {
    LOW("低", spikeRatio = 5.5, minRms = 1800.0),
    MEDIUM("中", spikeRatio = 4.0, minRms = 1100.0),
    HIGH("高", spikeRatio = 2.8, minRms = 650.0)
}

/**
 * 2タップ球速計測の「グラブ音で停止」用軽量音圧スパイク検知器。
 * 開始 0.25秒 はマスクし、ベースライン環境音から急峻な音量スパイクを検知したときにのみ停止通知する。
 */
internal class SpeedGunAudioDetector {
    private var monitorJob: Job? = null

    @SuppressLint("MissingPermission")
    fun start(
        scope: CoroutineScope,
        startNanos: Long,
        sensitivity: SpeedGunSoundSensitivity,
        onImpactDetected: (impactNanos: Long) -> Unit,
        onFallbackError: () -> Unit = {}
    ) {
        val prevJob = monitorJob
        prevJob?.cancel()
        monitorJob = scope.launch(Dispatchers.IO) {
            runCatching { prevJob?.join() }
            val sampleRate = 16000
            val channel = AudioFormat.CHANNEL_IN_MONO
            val encoding = AudioFormat.ENCODING_PCM_16BIT
            val minBuf = AudioRecord.getMinBufferSize(sampleRate, channel, encoding)
            if (minBuf <= 0) {
                withContext(Dispatchers.Main) { onFallbackError() }
                return@launch
            }
            val recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    channel,
                    encoding,
                    (minBuf * 2).coerceAtLeast(2048)
                )
            }.getOrNull()
            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { recorder?.release() }
                withContext(Dispatchers.Main) { onFallbackError() }
                return@launch
            }
            var started = false
            try {
                started = runCatching { recorder.startRecording() }.isSuccess
                if (!started) {
                    withContext(Dispatchers.Main) { onFallbackError() }
                    return@launch
                }
                val buffer = ShortArray(512)
                runImpactMonitorLoop(
                    buffer = buffer,
                    startNanos = startNanos,
                    sensitivity = sensitivity,
                    isStillActive = { isActive },
                    readSamples = { buf -> runCatching { recorder.read(buf, 0, buf.size) }.getOrElse { -1 } },
                    nowNanos = { SystemClock.elapsedRealtimeNanos() },
                    onImpactDetected = { now ->
                        withContext(Dispatchers.Main) { onImpactDetected(now) }
                    },
                    onFallbackError = {
                        withContext(Dispatchers.Main) { onFallbackError() }
                    }
                )
            } finally {
                withContext(NonCancellable) {
                    if (started) {
                        runCatching {
                            if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                                recorder.stop()
                            }
                        }
                    }
                    runCatching { recorder.release() }
                }
            }
        }
    }

    fun stop() {
        monitorJob?.cancel()
        monitorJob = null
    }
}

private const val HPF_ALPHA = 0.944
private const val MASK_NANOS = 250_000_000L
private const val CANDIDATE_PEAK_UPDATE_RATIO = 1.15
private const val CANDIDATE_DECAY_RATIO = 0.55
private const val CANDIDATE_MAX_FRAMES = 3

internal suspend fun runImpactMonitorLoop(
    buffer: ShortArray,
    startNanos: Long,
    sensitivity: SpeedGunSoundSensitivity,
    isStillActive: () -> Boolean,
    readSamples: (ShortArray) -> Int,
    nowNanos: () -> Long,
    onImpactDetected: suspend (Long) -> Unit,
    onFallbackError: suspend () -> Unit
) {
    var baselineRms = 0.0
    var baselineSamples = 0
    var prevRaw = 0.0
    var prevFiltered = 0.0
    var candidateNanos: Long? = null
    var candidatePeakRms = 0.0
    var candidateFrames = 0

    var shouldContinue = true
    while (isStillActive() && shouldContinue) {
        val read = readSamples(buffer)
        if (read <= 0) {
            onFallbackError()
            shouldContinue = false
        } else {
            val now = nowNanos()
            val elapsed = now - startNanos
            var sumSq = 0.0
            for (i in 0 until read) {
                val raw = buffer[i].toDouble()
                val filtered = HPF_ALPHA * (prevFiltered + raw - prevRaw)
                prevRaw = raw
                prevFiltered = filtered
                sumSq += filtered * filtered
            }
            val rms = sqrt(sumSq / read)
            val activeCandidateNanos = candidateNanos
            if (elapsed < MASK_NANOS) {
                baselineRms = if (baselineSamples == 0) rms else (baselineRms * 0.8 + rms * 0.2)
                baselineSamples++
            } else if (activeCandidateNanos != null) {
                candidateFrames++
                if (candidateFrames == 1 && rms > candidatePeakRms * CANDIDATE_PEAK_UPDATE_RATIO) {
                    candidatePeakRms = rms
                }
                if (rms <= candidatePeakRms * CANDIDATE_DECAY_RATIO) {
                    onImpactDetected(activeCandidateNanos)
                    shouldContinue = false
                } else if (candidateFrames >= CANDIDATE_MAX_FRAMES) {
                    candidateNanos = null
                    candidatePeakRms = 0.0
                    candidateFrames = 0
                }
            } else {
                val threshold = maxOf(baselineRms * sensitivity.spikeRatio, sensitivity.minRms)
                if (baselineSamples >= 1 && rms >= threshold) {
                    candidateNanos = now
                    candidatePeakRms = rms
                    candidateFrames = 0
                } else {
                    baselineRms = baselineRms * 0.92 + rms * 0.08
                    baselineSamples++
                }
            }
        }
    }
}
