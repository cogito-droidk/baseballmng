package com.example.baseballscoresheet.data

import kotlin.math.hypot

/** 長尺動画の2段階スキャンで算出された本番動作区間。 */
data class AutoTrimWindow(
    val startMs: Long,
    val endMs: Long,
    val peakMs: Long?,
    val isTrimmed: Boolean
)

/** 手首軌道トレース描画用の1サンプル点（ageFraction: 0f=最古 .. 1f=最新）。 */
data class TrailSample(
    val x: Float,
    val y: Float,
    val ageFraction: Float
)

/**
 * 長尺動画の自動切り出し区間判定と、手首の軌道トレース（残像ライン）生成の純粋ロジック。
 */
object FormCheckTrailLogic {
    const val AUTO_TRIM_THRESHOLD_MS = 6_000L
    const val COARSE_SCAN_MAX_DURATION_MS = 60_000L
    const val COARSE_SCAN_INTERVAL_MS = 280L

    private const val PITCHING_BEFORE_PEAK_MS = 2_500L
    private const val BATTING_BEFORE_PEAK_MS = 2_000L
    private const val AFTER_PEAK_MS = 1_500L
    private const val MIN_VISIBILITY = 0.25f

    /** レコードの有効再生開始時刻（ms）。 */
    fun effectiveClipStartMs(record: FormCheckRecord): Long =
        record.clipStartMs.coerceIn(0L, record.durationMs.coerceAtLeast(0L))

    /** レコードの有効再生終了時刻（ms）。`clipEndMs == 0L` は動画末尾まで扱い。 */
    fun effectiveClipEndMs(record: FormCheckRecord): Long {
        val dur = record.durationMs.coerceAtLeast(1L)
        val start = effectiveClipStartMs(record)
        return if (record.clipEndMs > start) record.clipEndMs.coerceAtMost(dur) else dur
    }

    /** 自動切り出しが行われた記録かどうか。 */
    fun isAutoTrimmed(record: FormCheckRecord): Boolean =
        record.clipStartMs > 0L || (record.clipEndMs in 1L until record.durationMs)

    /**
     * 粗いスキャン結果（`coarseFrames`）から手首移動速度ピーク時刻を探し、
     * 本番動作区間（投球 4.0秒 / 打撃 3.5秒）を返す。
     * 6秒以下の動画は切り出し無しで全体を返す。
     */
    fun computeAutoTrimWindow(
        coarseFrames: List<PoseFrame>,
        totalDurationMs: Long,
        mode: FormCheckMode
    ): AutoTrimWindow {
        val safeTotal = totalDurationMs.coerceAtLeast(0L)
        if (safeTotal <= AUTO_TRIM_THRESHOLD_MS) {
            return AutoTrimWindow(startMs = 0L, endMs = safeTotal, peakMs = null, isTrimmed = false)
        }
        val beforePeakMs = when (mode) {
            FormCheckMode.PITCHING -> PITCHING_BEFORE_PEAK_MS
            FormCheckMode.BATTING -> BATTING_BEFORE_PEAK_MS
        }
        val targetLengthMs = beforePeakMs + AFTER_PEAK_MS

        val peakMs = findPeakWristSpeedMs(coarseFrames)
        if (peakMs == null) {
            return AutoTrimWindow(
                startMs = 0L,
                endMs = targetLengthMs.coerceAtMost(safeTotal),
                peakMs = null,
                isTrimmed = true
            )
        }

        val rawStart = peakMs - beforePeakMs
        val rawEnd = peakMs + AFTER_PEAK_MS
        val (clampedStart, clampedEnd) = clampWindow(rawStart, rawEnd, safeTotal)
        return AutoTrimWindow(
            startMs = clampedStart,
            endMs = clampedEnd,
            peakMs = peakMs,
            isTrimmed = true
        )
    }

    /**
     * `frames` 全体で総移動距離が大きい側の手首を利き手として選び、
     * `(currentTimeMs - windowMs)..currentTimeMs` 範囲の軌道サンプルを返す。
     */
    fun buildWristTrailPoints(
        frames: List<PoseFrame>,
        currentTimeMs: Long,
        windowMs: Long = 600L
    ): List<TrailSample> {
        if (frames.isEmpty() || windowMs <= 0L) return emptyList()
        val sorted = frames.sortedBy { it.timeMs }
        val dominantWristIdx = detectDominantWristIndex(sorted)
        val minTimeMs = currentTimeMs - windowMs
        return sorted
            .filter { it.timeMs in minTimeMs..currentTimeMs }
            .mapNotNull { frame ->
                val pt = frame.point(dominantWristIdx) ?: return@mapNotNull null
                val age = ((frame.timeMs - minTimeMs).toFloat() / windowMs.toFloat()).coerceIn(0f, 1f)
                TrailSample(x = pt.x, y = pt.y, ageFraction = age)
            }
    }

    private fun findPeakWristSpeedMs(coarseFrames: List<PoseFrame>): Long? {
        if (coarseFrames.size < 2) return null
        val sorted = coarseFrames.sortedBy { it.timeMs }
        var maxSpeed = 0f
        var peakMs: Long? = null

        for (i in 1 until sorted.size) {
            val prev = sorted[i - 1]
            val curr = sorted[i]
            val dtMs = (curr.timeMs - prev.timeMs).coerceAtLeast(1L).toFloat()
            val leftSpeed = displacement(prev, curr, FormCheckLandmarks.LEFT_WRIST) / dtMs
            val rightSpeed = displacement(prev, curr, FormCheckLandmarks.RIGHT_WRIST) / dtMs
            val bestSpeed = maxOf(leftSpeed, rightSpeed)
            if (bestSpeed > maxSpeed) {
                maxSpeed = bestSpeed
                peakMs = curr.timeMs
            }
        }
        return if (maxSpeed > 0f) peakMs else null
    }

    private fun detectDominantWristIndex(sortedFrames: List<PoseFrame>): Int {
        var leftTotal = 0f
        var rightTotal = 0f
        for (i in 1 until sortedFrames.size) {
            val prev = sortedFrames[i - 1]
            val curr = sortedFrames[i]
            leftTotal += displacement(prev, curr, FormCheckLandmarks.LEFT_WRIST)
            rightTotal += displacement(prev, curr, FormCheckLandmarks.RIGHT_WRIST)
        }
        return if (rightTotal >= leftTotal) FormCheckLandmarks.RIGHT_WRIST else FormCheckLandmarks.LEFT_WRIST
    }

    private fun displacement(a: PoseFrame, b: PoseFrame, landmarkIdx: Int): Float {
        val pa = a.point(landmarkIdx)
        val pb = b.point(landmarkIdx)
        if (pa == null || pb == null) return 0f
        return hypot((pb.x - pa.x).toDouble(), (pb.y - pa.y).toDouble()).toFloat()
    }

    private fun clampWindow(rawStart: Long, rawEnd: Long, totalDurationMs: Long): Pair<Long, Long> {
        val start = rawStart.coerceIn(0L, totalDurationMs)
        val end = rawEnd.coerceIn(start, totalDurationMs)
        return start to end
    }

    private fun PoseFrame.point(index: Int): PosePoint? =
        landmarks[index]?.takeIf { it.visibility >= MIN_VISIBILITY }
}
