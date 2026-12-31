package com.example.baseballscoresheet.ui.score

import java.util.Locale
import com.example.baseballscoresheet.data.GameSubstitution
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PitchingResponsibilityTracker
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.ScorebookSymbols
import com.example.baseballscoresheet.data.StatsFormatter
import com.example.baseballscoresheet.data.TournamentRuleLogic
import com.example.baseballscoresheet.ui.toPositionShort

enum class AtBatBadgeCategory {
    HIT,
    WALK,
    OUT,
    OTHER
}

data class AtBatBadge(
    val label: String,
    val category: AtBatBadgeCategory,
    val rbi: Int = 0
)

data class QuickBatterStats(
    val pa: Int,
    val ab: Int,
    val hits: Int,
    val rbi: Int,
    val walks: Int,
    val strikeouts: Int,
    val badges: List<AtBatBadge>,
    val sacFlies: Int = 0
) {
    val avgDisplay: String
        get() = StatsFormatter.rate3(if (ab > 0) hits.toDouble() / ab else null)

    val obpDisplay: String
        get() {
            val obpDenom = ab + walks + sacFlies
            return StatsFormatter.rate3(if (obpDenom > 0) (hits + walks).toDouble() / obpDenom else null)
        }
}

data class QuickPitcherStats(
    val totalPitches: Int,
    val strikes: Int,
    val balls: Int,
    val hitsAllowed: Int,
    val walksAllowed: Int,
    val strikeouts: Int,
    val runsAllowed: Int,
    val outsRecorded: Int,
    val hbpAllowed: Int = 0,
    val earnedRuns: Int = 0
) {
    val walksAndHbpAllowed: Int
        get() = walksAllowed + hbpAllowed

    val inningsPitchedDisplay: String
        get() {
            val safeOuts = outsRecorded.coerceAtLeast(0)
            return "${safeOuts / 3}.${safeOuts % 3}"
        }
}

object ScoreStatsUtils {

    fun fielderShortLabel(fielderNumber: Int?): String = when (fielderNumber) {
        1 -> "投"
        2 -> "捕"
        3 -> "一"
        4 -> "二"
        5 -> "三"
        6 -> "遊"
        7 -> "左"
        8 -> "中"
        9 -> "右"
        else -> ""
    }

    fun isPlateAppearanceRecord(record: PitchRecord): Boolean =
        PlayClassification.isPlateAppearance(record)

    fun isCountedPitch(record: PitchRecord): Boolean =
        PlayClassification.isCountedPitch(record)

    fun calculateOutsAdded(record: PitchRecord): Int =
        PlayClassification.computeOutsRecorded(record)

    fun isPlayDetailEnabled(
        detail: String,
        outs: Int,
        hasRunners: Boolean,
        hasRunner1: Boolean = hasRunners,
        hasRunner2: Boolean = hasRunners,
        hasRunner3: Boolean = hasRunners
    ): Boolean {
        return when (detail) {
            "三重殺" -> outs == 0 && listOf(hasRunner1, hasRunner2, hasRunner3).count { it } >= 2
            "併殺打", "犠打" -> hasRunners && outs < 2
            "犠飛" -> outs < 2 && (hasRunner2 || hasRunner3)
            "インフィールドフライ" -> outs < 2 && hasRunner1 && hasRunner2
            "野選" -> hasRunners
            "振り逃げ(セーフ)", "振り逃げ(アウト)" -> outs == 2 || !hasRunner1
            else -> true
        }
    }

    fun formatRbiCircled(rbi: Int): String = when {
        rbi <= 0 -> ""
        rbi == 1 -> "①"
        rbi == 2 -> "②"
        rbi == 3 -> "③"
        rbi == 4 -> "④"
        else -> "($rbi)"
    }

    fun formatAtBatBadge(record: PitchRecord): AtBatBadge? {
        if (!isPlateAppearanceRecord(record)) return null
        val dir = fielderShortLabel(record.fielderInvolved)
        val errDir = fielderShortLabel(record.errorFielder ?: record.fielderInvolved)
        val detail = record.playResultDetail.orEmpty()
        val badge = when {
            detail == "単打" -> AtBatBadge(if (dir.isNotEmpty()) "${dir}安" else "安打", AtBatBadgeCategory.HIT)
            detail == "二塁打" || detail == "エンタイトル二塁打" -> AtBatBadge(if (dir.isNotEmpty()) "${dir}2" else "二塁", AtBatBadgeCategory.HIT)
            detail == "三塁打" -> AtBatBadge(if (dir.isNotEmpty()) "${dir}3" else "三塁", AtBatBadgeCategory.HIT)
            detail == "本塁打" -> AtBatBadge(if (dir.isNotEmpty()) "${dir}本" else "本塁", AtBatBadgeCategory.HIT)
            detail == "ランニング本塁打" -> AtBatBadge("走本", AtBatBadgeCategory.HIT)
            detail == "四球" -> AtBatBadge("四球", AtBatBadgeCategory.WALK)
            detail == "敬遠" || detail == "申告敬遠" -> AtBatBadge("敬遠", AtBatBadgeCategory.WALK)
            detail == "死球" -> AtBatBadge("死球", AtBatBadgeCategory.WALK)
            detail == "打撃妨害" -> AtBatBadge("打妨", AtBatBadgeCategory.WALK)
            detail == "走塁妨害" -> AtBatBadge("走妨", AtBatBadgeCategory.WALK)
            detail == "守備妨害" -> AtBatBadge("守妨", AtBatBadgeCategory.OUT)
            detail == "見逃し三振" -> AtBatBadge("見三振", AtBatBadgeCategory.OUT)
            detail in setOf("空振り三振", "三振") -> AtBatBadge("三振", AtBatBadgeCategory.OUT)
            detail == "スリーバント失敗" -> AtBatBadge("三バ", AtBatBadgeCategory.OUT)
            detail == "振り逃げ(アウト)" -> AtBatBadge("振逃", AtBatBadgeCategory.OUT)
            detail == "振り逃げ(セーフ)" || detail == "振り逃げ" -> AtBatBadge("振逃", AtBatBadgeCategory.OTHER)
            detail == "ゴロ" -> AtBatBadge(if (dir.isNotEmpty()) "${dir}ゴ" else "ゴロ", AtBatBadgeCategory.OUT)
            detail == "フライ" -> AtBatBadge(if (dir.isNotEmpty()) "${dir}飛" else "飛", AtBatBadgeCategory.OUT)
            detail == "ファウルフライ" -> AtBatBadge(if (dir.isNotEmpty()) "${dir}邪" else "邪飛", AtBatBadgeCategory.OUT)
            detail == "インフィールドフライ" -> AtBatBadge(if (dir.isNotEmpty()) "${dir}飛" else "内飛", AtBatBadgeCategory.OUT)
            detail == "ライナー" -> AtBatBadge(if (dir.isNotEmpty()) "${dir}直" else "直", AtBatBadgeCategory.OUT)
            detail == "反則打球" -> AtBatBadge("反則", AtBatBadgeCategory.OUT)
            detail == "犠打" || detail == "送りバント" -> AtBatBadge(if (dir.isNotEmpty()) "${dir}犠バ" else "犠打", AtBatBadgeCategory.WALK)
            detail == "バント失敗" -> AtBatBadge(if (dir.isNotEmpty()) "${dir}バ失" else "バ失", AtBatBadgeCategory.OUT)
            detail == "犠飛" -> AtBatBadge(if (dir.isNotEmpty()) "${dir}犠飛" else "犠飛", AtBatBadgeCategory.WALK)
            detail == "併殺打" -> AtBatBadge(if (dir.isNotEmpty()) "${dir}併" else "併打", AtBatBadgeCategory.OUT)
            detail == "三重殺" -> AtBatBadge(if (dir.isNotEmpty()) "${dir}三" else "三殺", AtBatBadgeCategory.OUT)
            detail == "エラー" -> AtBatBadge(if (errDir.isNotEmpty()) "${errDir}失" else "失策", AtBatBadgeCategory.OTHER)
            detail == "野選" -> AtBatBadge("野選", AtBatBadgeCategory.OTHER)
            detail == "走塁死" -> AtBatBadge("走死", AtBatBadgeCategory.OUT)
            record.playResultType == "安打" -> AtBatBadge(if (dir.isNotEmpty()) "${dir}安" else "安打", AtBatBadgeCategory.HIT)
            record.playResultType == "アウト" -> AtBatBadge("凡退", AtBatBadgeCategory.OUT)
            else -> AtBatBadge(detail.ifBlank { "打席" }, AtBatBadgeCategory.OTHER)
        }
        return badge.copy(rbi = record.rbi.coerceAtLeast(0))
    }

    /**
     * イニング実況ログ行の先頭に表示する結果バッジを返す（単発のボール/ストライク/ファウルは null）。
     */
    fun formatPlayLogBadge(record: PitchRecord): AtBatBadge? {
        formatAtBatBadge(record)?.let { return it }
        if (record.eventType == PitchRecord.EVENT_SUBSTITUTION || record.pitchResult == "選手交代") {
            val label = when (record.playResultDetail) {
                "代打" -> "代打"
                "代走" -> "代走"
                "投手交代" -> "投交"
                "守備変更", "守備交代" -> "守変"
                else -> "交代"
            }
            return AtBatBadge(label, AtBatBadgeCategory.OTHER)
        }
        if (record.eventType == PitchRecord.EVENT_RUNNER || record.pitchResult == "走塁イベント" || record.pitchResult == "牽制") {
            if (record.pitchResult == "牽制") return AtBatBadge("牽制", AtBatBadgeCategory.OTHER)
            val detail = record.playResultDetail.orEmpty()
            return when (detail) {
                "盗塁" -> AtBatBadge("盗塁", AtBatBadgeCategory.WALK)
                "ディレードスチール" -> AtBatBadge("DS", AtBatBadgeCategory.WALK)
                "重盗" -> AtBatBadge("重盗", AtBatBadgeCategory.WALK)
                "盗塁+送球エラー" -> AtBatBadge("盗+失", AtBatBadgeCategory.OTHER)
                "暴投" -> AtBatBadge("暴投", AtBatBadgeCategory.OTHER)
                "捕逸" -> AtBatBadge("捕逸", AtBatBadgeCategory.OTHER)
                "ボーク" -> AtBatBadge("ボーク", AtBatBadgeCategory.OTHER)
                "ボールデッド" -> AtBatBadge("BD", AtBatBadgeCategory.OTHER)
                "盗塁死" -> AtBatBadge("盗死", AtBatBadgeCategory.OUT)
                "牽制死" -> AtBatBadge("牽死", AtBatBadgeCategory.OUT)
                "走塁死", "挟殺(アウト)", "挟殺死", "オーバーラン死" -> AtBatBadge("走死", AtBatBadgeCategory.OUT)
                "離塁アウト" -> AtBatBadge("離塁", AtBatBadgeCategory.OUT)
                "守備妨害" -> AtBatBadge("守妨", AtBatBadgeCategory.OUT)
                "けん制悪送球" -> AtBatBadge("牽失", AtBatBadgeCategory.OTHER)
                "送球エラー進塁" -> AtBatBadge("送失", AtBatBadgeCategory.OTHER)
                "挟殺エラー" -> AtBatBadge("挟失", AtBatBadgeCategory.OTHER)
                "走塁妨害" -> AtBatBadge("走妨", AtBatBadgeCategory.OTHER)
                else -> AtBatBadge("進塁", AtBatBadgeCategory.OTHER)
            }
        }
        return null
    }

    /**
     * メタ欠落の4球目ボール／3球目ストライクを四球／空振り三振として補完したレコード一覧を返す。
     */
    internal fun normalizeRecordsWithInferredFinishes(records: List<PitchRecord>): List<PitchRecord> {
        val sorted = records.sortedBy { it.id }
        var currentKey: Triple<Int, Boolean, Long>? = null
        var balls = 0
        var strikes = 0
        return sorted.map { rec ->
            if (rec.eventType == PitchRecord.EVENT_INNING_CHANGE || rec.pitchResult == "チェンジ") {
                currentKey = null
                balls = 0
                strikes = 0
                return@map rec
            }
            if (rec.eventType == PitchRecord.EVENT_SUBSTITUTION || rec.pitchResult == "選手交代") {
                val active = currentKey
                val newBatterId = rec.subNewPlayerId
                val hasValidNewBatter = newBatterId != null && GameStateReducer.isValidPlayerId(newBatterId)
                val isPinchHitterSub = rec.playResultDetail == "代打" ||
                    (rec.playResultDetail !in PlayClassification.NON_PINCH_HITTER_SUB_DETAILS && active?.third == rec.batterId)
                val isBatterSub = rec.subBase == null && hasValidNewBatter
                if (isBatterSub && active != null && isPinchHitterSub) {
                    currentKey = Triple(active.first, active.second, newBatterId)
                }
                return@map rec
            }
            val isRunnerEvent = rec.eventType == PitchRecord.EVENT_RUNNER ||
                rec.pitchResult == "走塁イベント" ||
                rec.pitchResult == "牽制"
            val key = Triple(rec.inning, rec.isTop, rec.batterId)
            if (!isRunnerEvent && (rec.pitchNumberInAtBat == 1 || currentKey != key)) {
                currentKey = key
                balls = 0
                strikes = 0
            }
            val inferred = PlayClassification.inferCountFinishDetail(rec, balls, strikes)
            val normalized = if (inferred != null) {
                rec.copy(
                    playResultDetail = inferred,
                    playResultType = if (inferred == "四球") "四死球" else "アウト"
                )
            } else {
                rec
            }
            if (PlayClassification.isPlateAppearance(normalized)) {
                currentKey = null
                balls = 0
                strikes = 0
            } else if (!isRunnerEvent) {
                when (rec.pitchResult) {
                    "ボール" -> balls = (balls + 1).coerceAtMost(3)
                    "ストライク" -> strikes = (strikes + 1).coerceAtMost(2)
                    "ファウル" -> if (strikes < 2) strikes++
                }
            }
            normalized
        }
    }

    fun calculateBatterStats(
        records: List<PitchRecord>,
        batterId: Long,
        isTop: Boolean? = null
    ): QuickBatterStats {
        val normalized = normalizeRecordsWithInferredFinishes(records)
        val paRecords = normalized
            .filter {
                it.batterId == batterId &&
                    (isTop == null || it.isTop == isTop) &&
                    isPlateAppearanceRecord(it)
            }

        val pa = paRecords.size
        val walks = paRecords.count { PlayClassification.isWalkOrHbp(it) }
        val sacFlies = paRecords.count { PlayClassification.isSacFly(it) }
        val sacs = paRecords.count { PlayClassification.isSacrifice(it) }
        val interferences = paRecords.count { PlayClassification.isInterference(it) }
        val ab = (pa - walks - sacs - interferences).coerceAtLeast(0)
        val hits = paRecords.count { PlayClassification.isHit(it) }
        val rbi = paRecords.sumOf { it.rbi }
        val strikeouts = paRecords.count { PlayClassification.isStrikeout(it) }
        val badges = paRecords.mapNotNull { formatAtBatBadge(it) }

        return QuickBatterStats(
            pa = pa,
            ab = ab,
            hits = hits,
            rbi = rbi,
            walks = walks,
            strikeouts = strikeouts,
            badges = badges,
            sacFlies = sacFlies
        )
    }

    fun calculatePitcherStats(
        records: List<PitchRecord>,
        pitcherId: Long,
        isTop: Boolean? = null
    ): QuickPitcherStats {
        val normalized = normalizeRecordsWithInferredFinishes(records)
        var totalPitches = 0
        var strikes = 0
        var balls = 0
        var hitsAllowed = 0
        var walksAllowed = 0
        var hbpAllowed = 0
        var strikeouts = 0
        var runsAllowed = 0
        var earnedRuns = 0
        var outsRecorded = 0

        val tracker = PitchingResponsibilityTracker()
        var currentHalfKey: Pair<Int, Boolean>? = null
        var currentBatterId = -1L
        var countBalls = 0
        var countStrikes = 0

        for (rec in normalized) {
            if (PlayClassification.isNeutralizedAfterThirdOut(rec)) continue
            if (rec.eventType == PitchRecord.EVENT_INNING_CHANGE || rec.pitchResult == "チェンジ") {
                currentHalfKey = null
                currentBatterId = -1L
                countBalls = 0
                countStrikes = 0
                tracker.reset()
                continue
            }
            if (isTop != null && rec.isTop != isTop) continue

            val halfKey = Pair(rec.inning, rec.isTop)
            if (currentHalfKey != halfKey) {
                currentHalfKey = halfKey
                currentBatterId = -1L
                countBalls = 0
                countStrikes = 0
                tracker.reset()
            }

            if (rec.eventType == PitchRecord.EVENT_SUBSTITUTION || rec.pitchResult == "選手交代") {
                val newId = rec.subNewPlayerId
                val subBase = rec.subBase
                val hasValidNew = newId != null && GameStateReducer.isValidPlayerId(newId)
                val isPinchHitter = rec.playResultDetail == "代打" ||
                    rec.playResultDetail !in PlayClassification.NON_PINCH_HITTER_SUB_DETAILS
                if (subBase != null && hasValidNew) {
                    tracker.onPinchRunner(subBase, newId, rec.batterId.takeIf { GameStateReducer.isValidPlayerId(it) })
                } else if (subBase == null && hasValidNew && isPinchHitter) {
                    tracker.onPinchHitter(rec.batterId, newId)
                    currentBatterId = newId
                }
                continue
            }

            val isRunnerEvent = rec.eventType == PitchRecord.EVENT_RUNNER ||
                rec.pitchResult == "走塁イベント" ||
                rec.pitchResult == "牽制"
            if (!isRunnerEvent && rec.batterId != currentBatterId) {
                currentBatterId = rec.batterId
                countBalls = 0
                countStrikes = 0
            }
            val inferredFinishDetail = PlayClassification.inferCountFinishDetail(rec, countBalls, countStrikes)
            val effectiveRec = applyInferredCountFinish(rec, inferredFinishDetail)

            // 対象投手の登板前・降板後も含めてイニング先頭から責任走者・自責点を追跡
            val responsibility = tracker.processPlay(
                record = effectiveRec,
                legacyScoredIds = if (effectiveRec.runnerMovements.isEmpty() && effectiveRec.runsScored > 0) {
                    listOfNotNull(effectiveRec.batterId.takeIf { GameStateReducer.isValidPlayerId(it) })
                } else {
                    emptyList()
                }
            )
            for (attr in responsibility.runAttributions) {
                if (attr.pitcherId == pitcherId) {
                    runsAllowed += attr.runsAllowed
                    earnedRuns += attr.earnedRuns
                }
            }

            if (effectiveRec.pitcherId == pitcherId) {
                if (PlayClassification.isCountedPitch(effectiveRec)) {
                    totalPitches++
                    val isStrikePitch = PlayClassification.isStrikePitchResult(effectiveRec)
                    if (isStrikePitch) {
                        strikes++
                    } else if (effectiveRec.pitchResult == "ボール" && !PlayClassification.isPitchSupplementRecord(effectiveRec)) {
                        balls++
                    }
                }
                if (PlayClassification.isPlateAppearance(effectiveRec)) {
                    if (PlayClassification.isHit(effectiveRec)) hitsAllowed++
                    if (PlayClassification.isWalk(effectiveRec)) walksAllowed++
                    if (PlayClassification.isHbp(effectiveRec)) hbpAllowed++
                    if (PlayClassification.isStrikeout(effectiveRec)) strikeouts++
                }
                outsRecorded += responsibility.outsAdded
            }

            if (PlayClassification.isPlateAppearance(effectiveRec)) {
                currentBatterId = -1L
                countBalls = 0
                countStrikes = 0
            } else {
                val (nextBalls, nextStrikes) = advanceCountAfterPitch(effectiveRec, countBalls, countStrikes)
                countBalls = nextBalls
                countStrikes = nextStrikes
            }
        }

        return QuickPitcherStats(
            totalPitches = totalPitches,
            strikes = strikes,
            balls = balls,
            hitsAllowed = hitsAllowed,
            walksAllowed = walksAllowed,
            strikeouts = strikeouts,
            runsAllowed = runsAllowed,
            outsRecorded = outsRecorded,
            hbpAllowed = hbpAllowed,
            earnedRuns = earnedRuns
        )
    }

    fun formatPositionHistory(
        initialPosition: String?,
        substitutions: List<GameSubstitution>,
        playerId: Long
    ): String {
        val ordered = mutableListOf<String>()
        fun addPos(pos: String?) {
            val short = pos?.takeIf { it.isNotBlank() && it != "控え" && it != "未設定" }?.toPositionShort() ?: return
            if (ordered.lastOrNull() != short) {
                ordered.add(short)
            }
        }

        val playerSubs = substitutions
            .filter { it.inPlayerId == playerId || it.outPlayerId == playerId }
            .sortedBy { it.id }

        if (playerSubs.isEmpty()) {
            addPos(initialPosition)
            return ordered.firstOrNull() ?: "-"
        }

        val firstSub = playerSubs.first()
        if (firstSub.outPlayerId == playerId && firstSub.oldPosition.isNotBlank()) {
            addPos(firstSub.oldPosition)
        } else if (firstSub.inPlayerId == playerId) {
            when (firstSub.type) {
                "代打" -> ordered.add("PH")
                "代走" -> ordered.add("PR")
            }
            addPos(firstSub.newPosition)
        } else {
            addPos(initialPosition)
        }

        playerSubs.forEach { sub ->
            if (sub.inPlayerId == playerId) {
                addPos(sub.newPosition)
            } else if (sub.outPlayerId == playerId && sub.type == "守備交代" && sub.newPosition.isNotBlank() && sub.newPosition != "控え") {
                addPos(sub.newPosition)
            }
        }

        if (ordered.isEmpty()) {
            addPos(initialPosition)
        }

        return ordered.joinToString("→").ifBlank { "-" }
    }

    /**
     * 現在進行中の打席における投球履歴を早稲田式記号列（● / ○ / × / △ / ◎ / ◬）で抽出する。
     */
    fun extractCurrentAtBatPitchSymbols(
        records: List<PitchRecord>,
        inning: Int,
        isTop: Boolean,
        symbols: ScorebookSymbols = ScorebookSymbols()
    ): List<String> {
        val result = mutableListOf<String>()
        val halfRecords = records
            .filter { it.inning == inning && it.isTop == isTop }
            .sortedBy { it.id }
        for (i in halfRecords.indices.reversed()) {
            val rec = halfRecords[i]
            if (rec.pitchResult == "チェンジ") break
            if (isPlateAppearanceRecord(rec)) break
            if (rec.eventType == PitchRecord.EVENT_RUNNER || rec.eventType == PitchRecord.EVENT_SUBSTITUTION) continue
            val symbol = when (rec.pitchResult) {
                "ボール" -> symbols.ball
                "ストライク" -> when (rec.pitchSubType) {
                    PitchRecord.PITCH_SUB_SWING -> symbols.swingingStrike
                    PitchRecord.PITCH_SUB_BUNT_SWING -> symbols.buntSwingStrike
                    PitchRecord.PITCH_SUB_BUNT_FOUL -> symbols.buntFoul
                    else -> symbols.calledStrike
                }
                "ファウル" -> if (rec.pitchSubType == PitchRecord.PITCH_SUB_BUNT_FOUL) symbols.buntFoul else symbols.foul
                else -> null
            }
            if (symbol != null) result.add(symbol)
        }
        return result.reversed()
    }

    /**
     * "HH:mm" 形式の時刻文字列を 0..1439 の分数に変換する（不正形式は null）。
     */
    fun parseClockTimeToMinutes(hhmm: String): Int? {
        val parts = hhmm.trim().split(":")
        if (parts.size != 2) return null
        val hour = parts[0].toIntOrNull() ?: return null
        val minute = parts[1].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }

    /**
     * 0時からの経過分数を "HH:mm" 形式にフォーマットする（24時間でラップ）。
     */
    fun formatClockTime(totalMinutes: Int): String {
        val wrapped = ((totalMinutes % 1440) + 1440) % 1440
        val hour = wrapped / 60
        val minute = wrapped % 60
        return String.format(Locale.US, "%02d:%02d", hour, minute)
    }

    /**
     * 開始時刻（"HH:mm"）と制限時間（分）から終了予定時刻（"HH:mm"）を算出する。
     */
    fun calculateEndTime(startTime: String, durationMinutes: Int): String? {
        if (durationMinutes <= 0) return null
        val startMin = parseClockTimeToMinutes(startTime) ?: return null
        return formatClockTime(startMin + durationMinutes)
    }

    /**
     * 終了予定時刻（"HH:mm"）と現在時刻（0時からの分数）から残り分数（最小0）を算出する。
     */
    fun calculateRemainingMinutes(endTime: String, nowMinutes: Int): Int? =
        TournamentRuleLogic.calculateRemainingMinutes(endTime, nowMinutes)

    private fun applyInferredCountFinish(rec: PitchRecord, inferredFinishDetail: String?): PitchRecord =
        if (inferredFinishDetail != null) {
            rec.copy(
                playResultDetail = inferredFinishDetail,
                playResultType = if (inferredFinishDetail == "四球") "四死球" else "アウト"
            )
        } else {
            rec
        }

    private fun advanceCountAfterPitch(
        rec: PitchRecord,
        balls: Int,
        strikes: Int
    ): Pair<Int, Int> {
        if (!PlayClassification.isCountedPitch(rec)) return balls to strikes
        return when (rec.pitchResult) {
            "ボール" -> (balls + 1) to strikes
            "ストライク", "見逃し", "空振り", "見逃しストライク", "空振りストライク" -> balls to (strikes + 1)
            "ファウル" -> balls to if (strikes < 2) strikes + 1 else strikes
            else -> balls to strikes
        }
    }
}
