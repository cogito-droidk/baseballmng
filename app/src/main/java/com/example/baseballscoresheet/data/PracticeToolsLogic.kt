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

    fun buildBaseRunningDrillType(baseLengthMeters: Double, baseCount: Int): String =
        String.format(java.util.Locale.US, "%.2fm_x%d", baseLengthMeters, baseCount)

    fun calculateSessionAverage(values: List<Double>): Double? {
        val valid = values.filter { it.isFinite() && it > 0.0 }
        if (valid.isEmpty()) return null
        return valid.average()
    }

    fun calculateSessionMax(values: List<Double>): Double? =
        values.filter { it.isFinite() && it > 0.0 }.maxOrNull()

    fun calculateSessionAverageMillis(values: List<Long>): Long? {
        val valid = values.filter { it > 0L }
        if (valid.isEmpty()) return null
        return valid.average().roundToInt().toLong()
    }

    fun calculateSessionBestMillis(values: List<Long>): Long? =
        values.filter { it > 0L }.minOrNull()

    fun findSpeedGunSummary(
        summaries: List<SpeedGunSummary>,
        playerId: Long,
        distanceMeters: Double
    ): SpeedGunSummary? = summaries.firstOrNull {
        it.playerId == playerId && abs(it.distanceMeters - distanceMeters) < BASE_LENGTH_MATCH_EPSILON
    }

    fun findBaseRunningSummary(
        summaries: List<BaseRunningSummary>,
        playerId: Long,
        baseLengthMeters: Double,
        baseCount: Int
    ): BaseRunningSummary? {
        val drillType = buildBaseRunningDrillType(baseLengthMeters, baseCount)
        return summaries.firstOrNull {
            it.playerId == playerId && (
                it.drillType == drillType || (
                    it.baseCount == baseCount &&
                        abs(it.baseLengthMeters - baseLengthMeters) < BASE_LENGTH_MATCH_EPSILON
                    )
                )
        }
    }

    /**
     * 球速セッション（複数球）を 1選手×距離 の1レコードとして upsert する。
     * 選手未設定（playerId <= 0）または有効値なしの場合は変更せずそのまま返す。
     */
    fun upsertSpeedGunSummary(
        existing: List<SpeedGunSummary>,
        playerId: Long,
        distanceMeters: Double,
        sessionSpeedsKmh: List<Double>,
        measuredAt: Long
    ): List<SpeedGunSummary> {
        if (playerId <= 0L || !distanceMeters.isFinite() || distanceMeters <= 0.0) return existing
        val valid = sessionSpeedsKmh.filter { it.isFinite() && it > 0.0 }
        if (valid.isEmpty()) return existing
        val avg = valid.average()
        val max = valid.max()
        val prev = findSpeedGunSummary(existing, playerId, distanceMeters)
        val updatedEntry = SpeedGunSummary(
            playerId = playerId,
            distanceMeters = distanceMeters,
            latestAvgKmh = avg,
            latestMaxKmh = max,
            latestDate = measuredAt,
            pbMaxKmh = maxOf(prev?.pbMaxKmh ?: 0.0, max),
            sampleCount = valid.size
        )
        val filtered = existing.filterNot {
            it.playerId == playerId && abs(it.distanceMeters - distanceMeters) < BASE_LENGTH_MATCH_EPSILON
        }
        return listOf(updatedEntry) + filtered
    }

    /**
     * 走塁セッション（複数本）を 1選手×条件（drillType）の1レコードとして upsert する。
     * 選手未設定（playerId <= 0）または有効値なしの場合は変更せずそのまま返す。
     */
    fun upsertBaseRunningSummary(
        existing: List<BaseRunningSummary>,
        playerId: Long,
        baseLengthMeters: Double,
        baseCount: Int,
        sessionMillis: List<Long>,
        measuredAt: Long
    ): List<BaseRunningSummary> {
        val invalidLength = !baseLengthMeters.isFinite() || baseLengthMeters <= 0.0
        if (playerId <= 0L || invalidLength || baseCount <= 0) {
            return existing
        }
        val valid = sessionMillis.filter { it > 0L }
        if (valid.isEmpty()) return existing
        val avgMillis = valid.average().roundToInt().toLong()
        val bestMillis = valid.min()
        val bestMetrics = calculateBaseRunningMetrics(baseLengthMeters, baseCount, bestMillis)
        val bestMps = bestMetrics?.speedMps ?: 0.0
        val drillType = buildBaseRunningDrillType(baseLengthMeters, baseCount)
        val prev = findBaseRunningSummary(existing, playerId, baseLengthMeters, baseCount)
        val prevPbMillis = prev?.pbBestMillis ?: 0L
        val isNewPb = prevPbMillis <= 0L || bestMillis < prevPbMillis
        val updatedEntry = BaseRunningSummary(
            playerId = playerId,
            drillType = drillType,
            baseLengthMeters = baseLengthMeters,
            baseCount = baseCount,
            latestAvgMillis = avgMillis,
            latestBestMillis = bestMillis,
            latestBestMps = bestMps,
            latestDate = measuredAt,
            pbBestMillis = if (isNewPb) bestMillis else prevPbMillis,
            pbBestMps = if (isNewPb) bestMps else (prev?.pbBestMps ?: bestMps),
            sampleCount = valid.size
        )
        val filtered = existing.filterNot {
            it.playerId == playerId && (
                it.drillType == drillType || (
                    it.baseCount == baseCount &&
                        abs(it.baseLengthMeters - baseLengthMeters) < BASE_LENGTH_MATCH_EPSILON
                    )
                )
        }
        return listOf(updatedEntry) + filtered
    }

    /**
     * 旧 JSON（speedGunRecords / baseRunningRecords）を読み込んだ際にサマリー形式へ安全に集約移行する。
     */
    fun migrateLegacyRecordsIfNeeded(data: PracticeToolsData): PracticeToolsData {
        var speedSummaries = data.speedGunSummaries
        if (speedSummaries.isEmpty() && data.speedGunRecords.isNotEmpty()) {
            data.speedGunRecords
                .filter { it.playerId != null && it.playerId > 0L && it.speedKmh > 0.0 }
                .groupBy { (it.playerId ?: 0L) to it.distanceMeters }
                .forEach { (key, recs) ->
                    val (pid, dist) = key
                    val latest = recs.maxByOrNull { it.measuredAt }
                    val pbMax = recs.maxOfOrNull { it.speedKmh } ?: 0.0
                    speedSummaries = upsertSpeedGunSummary(
                        existing = speedSummaries,
                        playerId = pid,
                        distanceMeters = dist,
                        sessionSpeedsKmh = listOfNotNull(latest?.speedKmh),
                        measuredAt = latest?.measuredAt ?: 0L
                    ).map { s ->
                        if (s.playerId == pid && abs(s.distanceMeters - dist) < BASE_LENGTH_MATCH_EPSILON) {
                            s.copy(pbMaxKmh = maxOf(s.pbMaxKmh, pbMax))
                        } else {
                            s
                        }
                    }
                }
        }
        var runSummaries = data.baseRunningSummaries
        if (runSummaries.isEmpty() && data.baseRunningRecords.isNotEmpty()) {
            data.baseRunningRecords
                .filter { it.playerId != null && it.playerId > 0L && it.elapsedMillis > 0L }
                .groupBy { Triple(it.playerId ?: 0L, it.baseLengthMeters, it.baseCount) }
                .forEach { (key, recs) ->
                    val (pid, len, count) = key
                    val latest = recs.maxByOrNull { it.measuredAt }
                    val bestRec = recs.minByOrNull { it.elapsedMillis }
                    runSummaries = upsertBaseRunningSummary(
                        existing = runSummaries,
                        playerId = pid,
                        baseLengthMeters = len,
                        baseCount = count,
                        sessionMillis = listOfNotNull(latest?.elapsedMillis),
                        measuredAt = latest?.measuredAt ?: 0L
                    ).map { s ->
                        if (s.playerId == pid && s.drillType == buildBaseRunningDrillType(len, count) && bestRec != null) {
                            val pbMs = if (s.pbBestMillis <= 0L) bestRec.elapsedMillis else minOf(s.pbBestMillis, bestRec.elapsedMillis)
                            s.copy(pbBestMillis = pbMs, pbBestMps = maxOf(s.pbBestMps, bestRec.speedMps))
                        } else {
                            s
                        }
                    }
                }
        }
        return data.copy(
            speedGunSummaries = speedSummaries,
            baseRunningSummaries = runSummaries
        )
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
