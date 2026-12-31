package com.example.baseballscoresheet.data

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt

/**
 * 練習ツール（#123 簡易スピードガン・#124 走塁ストップウォッチ・#125 声出しデシベル計）の純粋ロジック。
 */
object PracticeToolsLogic {
    private const val NANOS_PER_SECOND = 1_000_000_000.0
    private const val MILLIS_PER_SECOND = 1_000.0
    private const val MPS_TO_KMH = 3.6
    private const val MIN_VALID_PITCH_SECONDS = 0.05
    const val MAX_VALID_PITCH_SECONDS = 2.5
    const val MIN_VALID_PITCH_SPEED_KMH = 25.0
    const val MAX_VALID_PITCH_SPEED_KMH = 170.0
    private const val SPEED_OF_SOUND_MPS = 340.0
    private const val MIN_VALID_RUN_SECONDS = 0.1
    private const val PCM16_MAX = 32767.0
    private const val CLIPPING_THRESHOLD = 31500
    private const val MIN_DB = 30
    private const val MAX_DB = 105
    private const val DB_CALIBRATION_OFFSET = 96.0
    private const val BASE_LENGTH_MATCH_EPSILON = 0.01
    private const val RUBBER_BALL_DRAG_K = 0.0075
    private const val HARD_BALL_DRAG_K = 0.006

    const val DECIBEL_SUSTAIN_THRESHOLD_DB = 55
    const val DECIBEL_MIN_SUSTAIN_MILLIS = 500L
    const val DECIBEL_GRACE_MILLIS = 300L
    const val MAX_RECENT_SESSIONS = 3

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

    /** 距離(m)と経過ナノ秒から目安球速(km/h)を算出する。無効値・現実レンジ外は null。 */
    fun calculatePitchSpeedKmh(distanceMeters: Double, elapsedNanos: Long): Double? {
        if (!distanceMeters.isFinite() || distanceMeters <= 0.0 || elapsedNanos <= 0L) return null
        val seconds = elapsedNanosToSeconds(elapsedNanos)
        if (seconds < MIN_VALID_PITCH_SECONDS || seconds > MAX_VALID_PITCH_SECONDS) return null
        val kmh = (distanceMeters / seconds) * MPS_TO_KMH
        return kmh.takeIf { it.isFinite() && it in MIN_VALID_PITCH_SPEED_KMH..MAX_VALID_PITCH_SPEED_KMH }
    }

    /**
     * 捕球音オートストップ時の音速遅延補正。
     * 投手横で計測している場合は捕球音が届くまでの時間（distanceMeters / 340.0 秒）を差し引く。
     */
    fun compensateSoundTravelNanos(
        elapsedNanos: Long,
        distanceMeters: Double,
        isPitcherSide: Boolean
    ): Long {
        if (elapsedNanos <= 0L) return 0L
        if (!isPitcherSide || !distanceMeters.isFinite() || distanceMeters <= 0.0) return elapsedNanos
        val travelNanos = ((distanceMeters / SPEED_OF_SOUND_MPS) * NANOS_PER_SECOND).roundToLong()
        return (elapsedNanos - travelNanos).coerceAtLeast(0L)
    }

    /**
     * 平均球速(km/h)から空気抵抗モデル（dv/dt = -k*v^2）で推定初速(km/h)を算出する。
     * v0 = v_avg * (exp(k * d) - 1) / (k * d)。無効値は null。
     */
    fun estimateInitialPitchSpeedKmh(
        avgSpeedKmh: Double,
        distanceMeters: Double,
        isRubberBall: Boolean = true
    ): Double? {
        if (!avgSpeedKmh.isFinite() || avgSpeedKmh <= 0.0) return null
        if (!distanceMeters.isFinite() || distanceMeters <= 0.0) return null
        val k = if (isRubberBall) RUBBER_BALL_DRAG_K else HARD_BALL_DRAG_K
        val kd = k * distanceMeters
        val factor = (kotlin.math.exp(kd) - 1.0) / kd
        val initialKmh = avgSpeedKmh * factor
        return initialKmh.takeIf { it.isFinite() && it > 0.0 }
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

    /** 1球のタイミングズレを吸収するための中央値を算出する。 */
    fun calculateSessionMedian(values: List<Double>): Double? {
        val sorted = values.filter { it.isFinite() && it > 0.0 }.sorted()
        if (sorted.isEmpty()) return null
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[mid]
        } else {
            (sorted[mid - 1] + sorted[mid]) / 2.0
        }
    }

    fun calculateSessionMax(values: List<Double>): Double? =
        values.filter { it.isFinite() && it > 0.0 }.maxOrNull()

    fun calculateSessionAverageMillis(values: List<Long>): Long? {
        val valid = values.filter { it > 0L }
        if (valid.isEmpty()) return null
        return valid.average().roundToLong()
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
        measuredAt: Long,
        isRubberBall: Boolean = true
    ): List<SpeedGunSummary> {
        if (playerId <= 0L || !distanceMeters.isFinite() || distanceMeters <= 0.0) return existing
        val valid = sessionSpeedsKmh.filter { it.isFinite() && it > 0.0 }
        if (valid.isEmpty()) return existing
        val median = calculateSessionMedian(valid) ?: return existing
        val max = valid.max()
        val prev = findSpeedGunSummary(existing, playerId, distanceMeters)
        val prevPb = prev?.pbMaxKmh ?: 0.0
        val newPb = maxOf(prevPb, max)
        val newPreviousPb = if (prevPb > 0.0 && max > prevPb) prevPb else (prev?.previousPbMaxKmh ?: 0.0)
        val latestMedianInitialEst = estimateInitialPitchSpeedKmh(median, distanceMeters, isRubberBall) ?: 0.0
        val latestInitialEst = estimateInitialPitchSpeedKmh(max, distanceMeters, isRubberBall) ?: 0.0
        val pbInitialEst = if (max >= prevPb || (prev?.pbInitialEstKmh ?: 0.0) <= 0.0) {
            estimateInitialPitchSpeedKmh(newPb, distanceMeters, isRubberBall) ?: 0.0
        } else {
            prev?.pbInitialEstKmh ?: 0.0
        }
        val newSession = SpeedGunSessionEntry(
            measuredAt = measuredAt,
            speedsKmh = valid,
            medianKmh = median,
            maxKmh = max,
            medianInitialEstKmh = latestMedianInitialEst,
            maxInitialEstKmh = latestInitialEst,
            isRubberBall = isRubberBall
        )
        val recentSessions = (listOf(newSession) + (prev?.recentSessions ?: emptyList()))
            .take(MAX_RECENT_SESSIONS)
        val updatedEntry = SpeedGunSummary(
            playerId = playerId,
            distanceMeters = distanceMeters,
            latestAvgKmh = median,
            latestMaxKmh = max,
            latestDate = measuredAt,
            pbMaxKmh = newPb,
            sampleCount = valid.size,
            previousPbMaxKmh = newPreviousPb,
            isRubberBall = isRubberBall,
            latestInitialEstKmh = latestInitialEst,
            pbInitialEstKmh = pbInitialEst,
            latestMedianInitialEstKmh = latestMedianInitialEst,
            recentSessions = recentSessions
        )
        val filtered = existing.filterNot {
            it.playerId == playerId && abs(it.distanceMeters - distanceMeters) < BASE_LENGTH_MATCH_EPSILON
        }
        return listOf(updatedEntry) + filtered
    }

    /**
     * 自己ベストのみを修正・復旧・クリアする（最新中央値や球数は維持）。
     */
    fun updateSpeedGunPersonalBest(
        existing: List<SpeedGunSummary>,
        playerId: Long,
        distanceMeters: Double,
        newPbMaxKmh: Double,
        clearPreviousPb: Boolean = false
    ): List<SpeedGunSummary> {
        if (playerId <= 0L || !distanceMeters.isFinite() || distanceMeters <= 0.0) return existing
        val prev = findSpeedGunSummary(existing, playerId, distanceMeters) ?: return existing
        val sanitizedPb = if (newPbMaxKmh.isFinite() && newPbMaxKmh > 0.0) {
            newPbMaxKmh.coerceIn(MIN_VALID_PITCH_SPEED_KMH, MAX_VALID_PITCH_SPEED_KMH)
        } else {
            0.0
        }
        val recalculatedInitialEst = if (sanitizedPb > 0.0) {
            estimateInitialPitchSpeedKmh(sanitizedPb, distanceMeters, prev.isRubberBall) ?: 0.0
        } else {
            0.0
        }
        val updatedEntry = prev.copy(
            pbMaxKmh = sanitizedPb,
            previousPbMaxKmh = if (clearPreviousPb) 0.0 else prev.previousPbMaxKmh,
            pbInitialEstKmh = recalculatedInitialEst
        )
        return existing.map { item ->
            if (item.playerId == playerId && abs(item.distanceMeters - distanceMeters) < BASE_LENGTH_MATCH_EPSILON) {
                updatedEntry
            } else {
                item
            }
        }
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
        val avgMillis = valid.average().roundToLong()
        val bestMillis = valid.min()
        val bestMetrics = calculateBaseRunningMetrics(baseLengthMeters, baseCount, bestMillis)
        val bestMps = bestMetrics?.speedMps ?: 0.0
        val drillType = buildBaseRunningDrillType(baseLengthMeters, baseCount)
        val prev = findBaseRunningSummary(existing, playerId, baseLengthMeters, baseCount)
        val prevPbMillis = prev?.pbBestMillis ?: 0L
        val isNewPb = prevPbMillis <= 0L || bestMillis < prevPbMillis
        val newSession = BaseRunningSessionEntry(
            measuredAt = measuredAt,
            timesMillis = valid,
            avgMillis = avgMillis,
            bestMillis = bestMillis
        )
        val recentSessions = (listOf(newSession) + (prev?.recentSessions ?: emptyList()))
            .take(MAX_RECENT_SESSIONS)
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
            sampleCount = valid.size,
            recentSessions = recentSessions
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

    private fun normalizedDistanceKey(distanceMeters: Double): String =
        String.format(java.util.Locale.US, "%.2f", distanceMeters)

    /**
     * 同一 (playerId, distanceMeters) の球速サマリーをマージする。
     * 最新値は latestDate が新しい方、pbMaxKmh は最大値を採用する。
     */
    fun mergeSpeedGunSummaries(summaries: List<SpeedGunSummary>): List<SpeedGunSummary> =
        summaries
            .filter { it.playerId > 0L && it.distanceMeters.isFinite() && it.distanceMeters > 0.0 }
            .groupBy { it.playerId to normalizedDistanceKey(it.distanceMeters) }
            .values
            .map { group ->
                val newest = group.maxBy { it.latestDate }
                val candidatesDesc = group
                    .flatMap { item ->
                        if (item.pbMaxKmh > 0.0) listOf(item.pbMaxKmh, item.latestMaxKmh) else emptyList()
                    }
                    .filter { it.isFinite() && it > 0.0 }
                    .distinct()
                    .sortedDescending()
                val bestPb = if (newest.pbMaxKmh <= 0.0 && group.size == 1) 0.0 else (candidatesDesc.firstOrNull() ?: 0.0)
                val fallbackPrevPb = candidatesDesc.getOrNull(1) ?: 0.0
                val prevPb = newest.previousPbMaxKmh.takeIf { it > 0.0 && it < bestPb } ?: fallbackPrevPb
                val bestEntry = group.firstOrNull {
                    abs(it.pbMaxKmh - bestPb) < BASE_LENGTH_MATCH_EPSILON && it.pbInitialEstKmh > 0.0
                }
                val pbInitialEst = if (bestPb <= 0.0) {
                    0.0
                } else {
                    bestEntry?.pbInitialEstKmh
                        ?: newest.pbInitialEstKmh.takeIf { it > 0.0 }
                        ?: (estimateInitialPitchSpeedKmh(bestPb, newest.distanceMeters, newest.isRubberBall) ?: 0.0)
                }
                val latestInitialEst = newest.latestInitialEstKmh.takeIf { it > 0.0 }
                    ?: (estimateInitialPitchSpeedKmh(newest.latestMaxKmh, newest.distanceMeters, newest.isRubberBall) ?: 0.0)
                val latestMedianInitialEst = newest.latestMedianInitialEstKmh.takeIf { it > 0.0 }
                    ?: (estimateInitialPitchSpeedKmh(newest.latestAvgKmh, newest.distanceMeters, newest.isRubberBall) ?: 0.0)
                val mergedSessions = group
                    .flatMap { it.recentSessions }
                    .distinctBy { it.measuredAt to it.speedsKmh }
                    .sortedByDescending { it.measuredAt }
                    .take(MAX_RECENT_SESSIONS)
                newest.copy(
                    pbMaxKmh = bestPb,
                    previousPbMaxKmh = prevPb,
                    latestInitialEstKmh = latestInitialEst,
                    pbInitialEstKmh = pbInitialEst,
                    latestMedianInitialEstKmh = latestMedianInitialEst,
                    recentSessions = mergedSessions
                )
            }

    /**
     * 同一 (playerId, drillType) の走塁サマリーをマージする。
     * 最新値は latestDate が新しい方、pbBestMillis は >0L の最小値を採用する。
     */
    fun mergeBaseRunningSummaries(summaries: List<BaseRunningSummary>): List<BaseRunningSummary> =
        summaries
            .filter { it.playerId > 0L && it.baseLengthMeters.isFinite() && it.baseLengthMeters > 0.0 && it.baseCount > 0 }
            .groupBy {
                val drill = it.drillType.ifBlank { buildBaseRunningDrillType(it.baseLengthMeters, it.baseCount) }
                it.playerId to drill
            }
            .values
            .map { group ->
                val newest = group.maxBy { it.latestDate }
                val bestPbMillis = group
                    .flatMap { listOf(it.pbBestMillis, it.latestBestMillis) }
                    .filter { it > 0L }
                    .minOrNull() ?: 0L
                val bestPbMps = group
                    .flatMap { listOf(it.pbBestMps, it.latestBestMps) }
                    .filter { it.isFinite() && it > 0.0 }
                    .maxOrNull() ?: 0.0
                val drill = newest.drillType.ifBlank {
                    buildBaseRunningDrillType(newest.baseLengthMeters, newest.baseCount)
                }
                val mergedSessions = group
                    .flatMap { it.recentSessions }
                    .distinctBy { it.measuredAt to it.timesMillis }
                    .sortedByDescending { it.measuredAt }
                    .take(MAX_RECENT_SESSIONS)
                newest.copy(
                    drillType = drill,
                    pbBestMillis = bestPbMillis,
                    pbBestMps = bestPbMps,
                    recentSessions = mergedSessions
                )
            }

    /**
     * 旧 JSON（speedGunRecords / baseRunningRecords）を読み込んだ際に既存サマリーへマージ移行し、
     * 移行後は旧配列を解放する。
     */
    fun migrateLegacyRecordsIfNeeded(data: PracticeToolsData): PracticeToolsData {
        val hasLegacySpeed = data.speedGunRecords.isNotEmpty()
        val hasLegacyRun = data.baseRunningRecords.isNotEmpty()
        val speedCandidates = mutableListOf<SpeedGunSummary>()
        speedCandidates.addAll(data.speedGunSummaries)
        if (hasLegacySpeed) {
            data.speedGunRecords
                .filter { it.playerId != null && it.playerId > 0L && it.speedKmh > 0.0 && it.distanceMeters > 0.0 }
                .groupBy { (it.playerId ?: 0L) to normalizedDistanceKey(it.distanceMeters) }
                .forEach { (key, recs) ->
                    val latest = recs.maxBy { it.measuredAt }
                    val pbMax = recs.maxOf { it.speedKmh }
                    speedCandidates.add(
                        SpeedGunSummary(
                            playerId = key.first,
                            distanceMeters = latest.distanceMeters,
                            latestAvgKmh = latest.speedKmh,
                            latestMaxKmh = latest.speedKmh,
                            latestDate = latest.measuredAt,
                            pbMaxKmh = pbMax,
                            sampleCount = recs.size
                        )
                    )
                }
        }
        val runCandidates = mutableListOf<BaseRunningSummary>()
        runCandidates.addAll(data.baseRunningSummaries)
        if (hasLegacyRun) {
            data.baseRunningRecords
                .filter { it.playerId != null && it.playerId > 0L && it.elapsedMillis > 0L && it.baseLengthMeters > 0.0 && it.baseCount > 0 }
                .groupBy { (it.playerId ?: 0L) to buildBaseRunningDrillType(it.baseLengthMeters, it.baseCount) }
                .forEach { (key, recs) ->
                    val latest = recs.maxBy { it.measuredAt }
                    val bestRec = recs.minBy { it.elapsedMillis }
                    runCandidates.add(
                        BaseRunningSummary(
                            playerId = key.first,
                            drillType = key.second,
                            baseLengthMeters = latest.baseLengthMeters,
                            baseCount = latest.baseCount,
                            latestAvgMillis = latest.elapsedMillis,
                            latestBestMillis = latest.elapsedMillis,
                            latestBestMps = latest.speedMps,
                            latestDate = latest.measuredAt,
                            pbBestMillis = bestRec.elapsedMillis,
                            pbBestMps = bestRec.speedMps,
                            sampleCount = recs.size
                        )
                    )
                }
        }
        return data.copy(
            speedGunRecords = emptyList(),
            baseRunningRecords = emptyList(),
            speedGunSummaries = mergeSpeedGunSummaries(speedCandidates),
            baseRunningSummaries = mergeBaseRunningSummaries(runCandidates)
        )
    }

    fun resolveDecibelLevel(db: Int): DecibelLevel =
        decibelLevels.firstOrNull { db in it.minDb..it.maxDb }
            ?: if (db < 50) decibelLevels.first() else decibelLevels.last()

    /**
     * 声出しの持続判定（純粋ロジック）。
     * - 有効閾値: 55dB 以上
     * - 最小持続時間: 0.5秒以上継続した区間のみスコア対象（0.5秒未満の単発ピークは無効）
     * - 息継ぎグレース: 0.3秒以内の閾値割れは継続扱い
     * 入力は (timestampMillis, db) の昇順リスト。
     */
    fun evaluateSustainedDecibelSamples(samples: List<Pair<Long, Int>>): DecibelSustainedResult {
        if (samples.isEmpty()) return DecibelSustainedResult()
        val sorted = samples.sortedBy { it.first }
        var segStartMs: Long? = null
        var lastAboveMs = 0L
        var aboveDbs = mutableListOf<Int>()
        var best = DecibelSustainedResult()

        fun flushSegment() {
            val start = segStartMs ?: return
            val durationMs = (lastAboveMs - start).coerceAtLeast(0L)
            if (durationMs >= DECIBEL_MIN_SUSTAIN_MILLIS && aboveDbs.isNotEmpty()) {
                val avgDb = aboveDbs.average().roundToInt()
                val durationSec = durationMs / MILLIS_PER_SECOND
                val better = !best.isValid ||
                    avgDb > best.sustainedAvgDb ||
                    (avgDb == best.sustainedAvgDb && durationSec > best.sustainedSeconds)
                if (better) {
                    best = DecibelSustainedResult(
                        sustainedAvgDb = avgDb,
                        sustainedSeconds = durationSec,
                        isValid = true
                    )
                }
            }
            segStartMs = null
            aboveDbs = mutableListOf()
        }

        for ((ts, db) in sorted) {
            if (db >= DECIBEL_SUSTAIN_THRESHOLD_DB) {
                if (segStartMs == null) {
                    segStartMs = ts
                }
                lastAboveMs = ts
                aboveDbs.add(db)
            } else if (segStartMs != null && ts - lastAboveMs > DECIBEL_GRACE_MILLIS) {
                flushSegment()
            }
        }
        flushSegment()
        return best
    }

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
        val parsed = input.trim().replace(',', '.').toDoubleOrNull() ?: return null
        return parsed.takeIf { it.isFinite() && it in 1.0..50.0 }
    }
}
