package com.example.baseballscoresheet.data

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 練習ツール（#123 簡易スピードガン・#124 走塁ストップウォッチ・#125 声出しデシベル計）の純粋ロジック。
 */
object PracticeToolsLogic {
    private const val NANOS_PER_SECOND = 1_000_000_000.0
    private const val MILLIS_PER_SECOND = 1_000.0
    private const val MPS_TO_KMH = 3.6
    private const val MIN_VALID_PITCH_SECONDS = 0.05
    private const val MAX_VALID_PITCH_SECONDS = 10.0
    private const val MIN_VALID_RUN_SECONDS = 0.1
    private const val PCM16_MAX = 32767.0
    private const val CLIPPING_THRESHOLD = 31500
    private const val MIN_DB = 30
    private const val MAX_DB = 105
    private const val DB_CALIBRATION_OFFSET = 96.0
    private const val BASE_LENGTH_MATCH_EPSILON = 0.01

    /** Issue #125 準拠の8段階の身近な音量たとえ区分。 */
    val decibelLevels: List<DecibelLevel> = listOf(
        DecibelLevel(0, 49, "〜49dB", "図書館・ささやき声"),
        DecibelLevel(50, 59, "50〜59dB", "ふつうのおしゃべり"),
        DecibelLevel(60, 69, "60〜69dB", "休み時間の教室・掃除機"),
        DecibelLevel(70, 74, "70〜74dB", "セミの声・元気なあいさつ"),
        DecibelLevel(75, 79, "75〜79dB", "目覚まし時計・応援席"),
        DecibelLevel(80, 84, "80〜84dB", "走る電車の横・ナイスプレー歓声"),
        DecibelLevel(85, 89, "85〜89dB", "応援団の太鼓・消防車並み"),
        DecibelLevel(90, 200, "90dB〜", "甲子園アルプス満員レベル！")
    )

    fun elapsedNanosToSeconds(elapsedNanos: Long): Double {
        if (elapsedNanos <= 0L) return 0.0
        return elapsedNanos / NANOS_PER_SECOND
    }

    /** 距離(m)と経過ナノ秒から目安球速(km/h)を算出する。無効値は null。 */
    fun calculatePitchSpeedKmh(distanceMeters: Double, elapsedNanos: Long): Double? {
        if (!distanceMeters.isFinite() || distanceMeters <= 0.0 || elapsedNanos <= 0L) return null
        val seconds = elapsedNanosToSeconds(elapsedNanos)
        if (seconds < MIN_VALID_PITCH_SECONDS || seconds > MAX_VALID_PITCH_SECONDS) return null
        val kmh = (distanceMeters / seconds) * MPS_TO_KMH
        return kmh.takeIf { it.isFinite() && it > 0.0 }
    }

    /** 塁間距離・塁数・経過ミリ秒から距離・推定走速(m/s, km/h)を算出する。 */
    fun calculateBaseRunningMetrics(
        baseLengthMeters: Double,
        baseCount: Int,
        elapsedMillis: Long
    ): BaseRunningMetrics? {
        val invalidDistance = !baseLengthMeters.isFinite() || baseLengthMeters <= 0.0
        if (invalidDistance || baseCount <= 0 || elapsedMillis <= 0L) {
            return null
        }
        val distance = baseLengthMeters * baseCount
        val seconds = elapsedMillis / MILLIS_PER_SECOND
        if (seconds < MIN_VALID_RUN_SECONDS) return null
        val mps = distance / seconds
        val kmh = mps * MPS_TO_KMH
        if (!mps.isFinite() || !kmh.isFinite()) return null
        return BaseRunningMetrics(
            distanceMeters = distance,
            speedMps = mps,
            speedKmh = kmh
        )
    }

    fun findSpeedGunPersonalBest(
        records: List<SpeedGunRecord>,
        playerId: Long
    ): SpeedGunRecord? = records
        .asSequence()
        .filter { it.playerId == playerId && it.speedKmh > 0.0 }
        .maxByOrNull { it.speedKmh }

    fun findBaseRunningPersonalBest(
        records: List<BaseRunningRecord>,
        playerId: Long,
        baseLengthMeters: Double,
        baseCount: Int
    ): BaseRunningRecord? = records
        .asSequence()
        .filter {
            it.playerId == playerId &&
                it.baseCount == baseCount &&
                abs(it.baseLengthMeters - baseLengthMeters) < BASE_LENGTH_MATCH_EPSILON &&
                it.elapsedMillis > 0L
        }
        .minByOrNull { it.elapsedMillis }

    /**
     * 走塁計測の自己ベスト（m/s）から能力レーダー「走力」への補助値を算出（0..10）。
     * 有効化されていない選手・記録なしの場合は 0。
     */
    fun computeRunningAbilityBonus(
        records: List<BaseRunningRecord>,
        enabledPlayerIds: Set<Long>,
        playerId: Long
    ): Int {
        if (playerId !in enabledPlayerIds) return 0
        val bestMps = records
            .asSequence()
            .filter { it.playerId == playerId && it.speedMps > 0.0 }
            .maxOfOrNull { it.speedMps } ?: return 0
        // 学童〜一般の目安: 4.5 m/s 未満は +0、6.5 m/s 以上は +10 で線形補間
        val normalized = ((bestMps - 4.5) / 2.0).coerceIn(0.0, 1.0)
        return (normalized * 10.0).roundToInt()
    }

    fun resolveDecibelLevel(db: Int): DecibelLevel =
        decibelLevels.firstOrNull { db in it.minDb..it.maxDb }
            ?: if (db < 50) decibelLevels.first() else decibelLevels.last()

    /**
     * AudioRecord の瞬間PCMサンプルから目安dBと音割れ有無を算出する。
     * 音声データは一切保存・保持しない。
     */
    fun calculateApproxDecibel(samples: ShortArray, readCount: Int): DecibelReading {
        val count = readCount.coerceIn(0, samples.size)
        if (count == 0) {
            return DecibelReading(db = MIN_DB, isClipping = false, level = resolveDecibelLevel(MIN_DB))
        }
        var sumSquares = 0.0
        var maxAbs = 0
        for (i in 0 until count) {
            val sample = samples[i].toInt()
            val absSample = abs(sample)
            if (absSample > maxAbs) maxAbs = absSample
            val normalized = sample / PCM16_MAX
            sumSquares += normalized * normalized
        }
        val rms = sqrt(sumSquares / count)
        val rawDb = if (rms > 1e-6) {
            (20.0 * log10(rms) + DB_CALIBRATION_OFFSET).roundToInt()
        } else {
            MIN_DB
        }
        val clamped = rawDb.coerceIn(MIN_DB, MAX_DB)
        val isClipping = maxAbs >= CLIPPING_THRESHOLD
        return DecibelReading(
            db = clamped,
            isClipping = isClipping,
            level = resolveDecibelLevel(clamped)
        )
    }

    /** 任意距離テキストを安全な Double(m) に変換（1.0〜50.0m）。 */
    fun parseCustomDistanceMeters(input: String): Double? {
        val parsed = input.trim().toDoubleOrNull() ?: return null
        return parsed.takeIf { it.isFinite() && it in 1.0..50.0 }
    }
}
