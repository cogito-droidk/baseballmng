package com.example.baseballscoresheet.data

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/**
 * 試合の「流れグラフ」＆影のMVP（ターニングポイント自動抽出）（#118）。
 *
 * RE24（24状態: アウト数×走者状況の期待得点マトリクス）と
 * 残りイニングで分散スケーリングしたロジスティック関数で勝率（WP）を算出する:
 *
 *   WP = 1 / (1 + exp(-k * (D + E_cur) / sqrt(max(N_rem, 0.5))))
 *
 * 試合終了・サヨナラ・コールド成立時は確定値（100% / 0% / 50%）へ固定する。
 */
data class GameFlowPoint(
    val index: Int,
    val recordId: Long,
    val inning: Int,
    val isTop: Boolean,
    val label: String,
    val myScore: Int,
    val oppScore: Int,
    val winProbability: Double, // 0.0..1.0（自チーム視点）
    val wpaDelta: Double,       // 前プレーからの変化幅（自チーム視点）
    val playerName: String = "" // 対象選手名（攻撃時は打者・守備時は投手）
)

data class GameFlowSummary(
    val points: List<GameFlowPoint>,
    val shadowMvpPlay: GameFlowPoint?,
    val topTurningPoints: List<GameFlowPoint>
)

object GameFlowAnalyzer {
    // 少年野球はプロよりやや高得点傾向のため、やや緩やかな傾き係数を使用
    private const val DEFAULT_LOGISTIC_K = 0.72

    // RE24 期待得点マトリクス [outs 0..2][baseState 0..7]
    // baseState bitmask: 1=一塁, 2=二塁, 4=三塁
    private val RE24: Array<DoubleArray> = arrayOf(
        // 0 outs: ---, 1--, -2-, 12-, --3, 1-3, -23, 123
        doubleArrayOf(0.55, 0.95, 1.20, 1.55, 1.45, 1.85, 2.05, 2.40),
        // 1 out
        doubleArrayOf(0.28, 0.55, 0.72, 1.00, 0.98, 1.25, 1.45, 1.70),
        // 2 outs
        doubleArrayOf(0.11, 0.24, 0.35, 0.48, 0.40, 0.55, 0.65, 0.85)
    )

    fun runnerExpectancy(outs: Int, runnerStatus: String): Double {
        if (outs >= 3) return 0.0
        val safeOuts = outs.coerceIn(0, 2)
        val mask = encodeRunnerStatus(runnerStatus)
        return RE24[safeOuts][mask]
    }

    private fun encodeRunnerStatus(status: String): Int {
        if (status.length < 3) return 0
        var mask = 0
        if (status[0] == '1') mask = mask or 1
        if (status[1] == '1') mask = mask or 2
        if (status[2] == '1') mask = mask or 4
        return mask
    }

    /**
     * 指定局面での自チーム勝率（0.0..1.0）を算出する。
     */
    fun calculateWinProbability(
        inning: Int,
        isTop: Boolean,
        outs: Int,
        runnerStatus: String,
        myScore: Int,
        oppScore: Int,
        myTeamIsHome: Boolean,
        maxInnings: Int,
        logisticK: Double = DEFAULT_LOGISTIC_K
    ): Double {
        val runDiff = (myScore - oppScore).toDouble()
        val re = runnerExpectancy(outs, runnerStatus)
        val isMyOffense = (myTeamIsHome && !isTop) || (!myTeamIsHome && isTop)
        val signedExpectancy = if (isMyOffense) re else -re

        // 残り攻撃回数（表裏を考慮して0.5回単位で計算）
        val safeInning = max(inning, 1)
        val completedHalves = (safeInning - 1) * 2 + (if (isTop) 0 else 1)
        val totalHalves = max(maxInnings, 1) * 2
        val remainingInnings = max((totalHalves - completedHalves) / 2.0, 0.5)

        val effectiveDiff = runDiff + signedExpectancy
        val z = logisticK * (effectiveDiff / sqrt(remainingInnings))
        return (1.0 / (1.0 + exp(-z))).coerceIn(0.01, 0.99)
    }

    fun analyze(
        game: Game,
        pitchRecords: List<PitchRecord>,
        myTeamId: Long,
        playerNameResolver: (Long) -> String = { "" }
    ): GameFlowSummary {
        val myTeamIsHome = game.homeTeamId == myTeamId
        val plays = pitchRecords
            .filter {
                val isNonPlay = it.eventType == PitchRecord.EVENT_SUBSTITUTION ||
                    it.eventType == PitchRecord.EVENT_INNING_CHANGE ||
                    it.pitchResult == "選手交代" ||
                    it.pitchResult == "チェンジ" ||
                    (it.pitchResult == "牽制" && it.runsScored == 0 && PlayClassification.computeOutsRecorded(it) == 0) ||
                    PlayClassification.isPitchSupplementRecord(it)
                val isNonPaPitch = (it.pitchResult == "ボール" || it.pitchResult == "ストライク" || it.pitchResult == "ファウル") &&
                    !PlayClassification.isPlateAppearance(it)
                it.gameId == game.id && !isNonPlay && !isNonPaPitch
            }
            .sortedBy { it.id }

        if (plays.isEmpty()) {
            return GameFlowSummary(
                points = emptyList(),
                shadowMvpPlay = null,
                topTurningPoints = emptyList()
            )
        }

        val points = mutableListOf<GameFlowPoint>()
        var visitorScore = 0
        var homeScore = 0
        var prevWp = 0.5

        plays.forEachIndexed { idx, rec ->
            if (rec.isTop) visitorScore += rec.runsScored else homeScore += rec.runsScored
            val myScore = if (myTeamIsHome) homeScore else visitorScore
            val oppScore = if (myTeamIsHome) visitorScore else homeScore
            val outsAfter = (rec.outsBefore + PlayClassification.computeOutsRecorded(rec)).coerceIn(0, 3)
            val isLastPlay = idx == plays.lastIndex

            val wp = if (isLastPlay && game.isFinished) {
                when {
                    myScore > oppScore -> 1.0
                    myScore < oppScore -> 0.0
                    else -> 0.5
                }
            } else {
                calculateWinProbability(
                    inning = rec.inning,
                    isTop = rec.isTop,
                    outs = outsAfter,
                    runnerStatus = rec.runnerStatusAfter,
                    myScore = myScore,
                    oppScore = oppScore,
                    myTeamIsHome = myTeamIsHome,
                    maxInnings = game.maxInnings
                )
            }

            val delta = wp - prevWp
            prevWp = wp
            val half = if (rec.isTop) "表" else "裏"
            val detail = rec.playResultDetail ?: rec.playResultType ?: rec.pitchResult
            val isMyOffense = (myTeamIsHome && !rec.isTop) || (!myTeamIsHome && rec.isTop)
            val keyPlayerId = if (isMyOffense) {
                rec.batterId
            } else {
                if (rec.pitcherId > 0L) rec.pitcherId else rec.batterId
            }
            val resolvedName = if (keyPlayerId > 0L) playerNameResolver(keyPlayerId) else ""
            points.add(
                GameFlowPoint(
                    index = idx,
                    recordId = rec.id,
                    inning = rec.inning,
                    isTop = rec.isTop,
                    label = "${rec.inning}回$half $detail",
                    myScore = myScore,
                    oppScore = oppScore,
                    winProbability = wp,
                    wpaDelta = delta,
                    playerName = resolvedName
                )
            )
        }

        val turning = points
            .sortedByDescending { abs(it.wpaDelta) }
            .take(5)
        val shadowMvp = points.maxByOrNull { it.wpaDelta }?.takeIf { it.wpaDelta > 0.0 }

        return GameFlowSummary(
            points = points,
            shadowMvpPlay = shadowMvp,
            topTurningPoints = turning
        )
    }
}
