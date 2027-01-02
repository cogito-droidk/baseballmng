package com.example.baseballscoresheet.data

/**
 * 動画2コマ計測の算出結果。
 *
 * @property speedKmh 計測球速（km/h）
 * @property elapsedMs リリース〜捕球の経過時間（ms）
 * @property slowBoundKmh +1コマ（遅め）の球速目安（範囲外は null）
 * @property fastBoundKmh -1コマ（速め）の球速目安（範囲外は null）
 */
data class VideoPitchSpeedResult(
    val speedKmh: Double,
    val elapsedMs: Long,
    val slowBoundKmh: Double?,
    val fastBoundKmh: Double?
)

/**
 * 投球動画の「リリース」「捕球」2コマ時刻から球速・誤差範囲を算出する純粋ロジック。
 */
object SpeedGunVideoLogic {
    private const val NANOS_PER_MILLI = 1_000_000L
    const val DEFAULT_FRAME_STEP_MS = 33L
    const val DEFAULT_CATCH_HINT_OFFSET_MS = 500L

    /**
     * 距離(m)とリリース／捕球時刻(ms)から球速および ±1コマの誤差幅を算出する。
     * 未設定・逆転（catchMs <= releaseMs）・距離不正・現実レンジ外（25〜170km/h外・2.5s超）の場合は null。
     */
    fun calculateVideoPitchSpeed(
        distanceMeters: Double,
        releaseMs: Long?,
        catchMs: Long?,
        frameStepMs: Long = DEFAULT_FRAME_STEP_MS
    ): VideoPitchSpeedResult? {
        if (releaseMs == null || catchMs == null || catchMs <= releaseMs) return null
        val elapsedMs = catchMs - releaseMs
        val speedKmh = PracticeToolsLogic.calculatePitchSpeedKmh(
            distanceMeters = distanceMeters,
            elapsedNanos = elapsedMs * NANOS_PER_MILLI
        ) ?: return null
        val safeStep = frameStepMs.coerceAtLeast(0L)
        val slowBoundKmh = PracticeToolsLogic.calculatePitchSpeedKmh(
            distanceMeters = distanceMeters,
            elapsedNanos = (elapsedMs + safeStep) * NANOS_PER_MILLI
        )
        val fastBoundKmh = PracticeToolsLogic.calculatePitchSpeedKmh(
            distanceMeters = distanceMeters,
            elapsedNanos = (elapsedMs - safeStep).coerceAtLeast(1L) * NANOS_PER_MILLI
        )
        return VideoPitchSpeedResult(
            speedKmh = speedKmh,
            elapsedMs = elapsedMs,
            slowBoundKmh = slowBoundKmh,
            fastBoundKmh = fastBoundKmh
        )
    }

    /**
     * リリース確定後の捕球シーク目安位置(ms)を算出する。
     * `releaseMs + offsetMs` を `0L..durationMs.coerceAtLeast(1L)` にクランプする。
     */
    fun estimateCatchHintMs(
        releaseMs: Long,
        durationMs: Long,
        offsetMs: Long = DEFAULT_CATCH_HINT_OFFSET_MS
    ): Long {
        val safeDuration = durationMs.coerceAtLeast(1L)
        return (releaseMs + offsetMs).coerceIn(0L, safeDuration)
    }
}
