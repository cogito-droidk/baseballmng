package com.example.baseballscoresheet.ui.stats

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import java.util.Locale
import kotlin.math.roundToInt

data class BattingSplitRow(
    val label: String,
    val pa: Int,
    val ab: Int,
    val hits: Int,
    val walksAndHbp: Int,
    val sacFlies: Int
) {
    val avg: Double?
        get() = if (ab > 0) hits.toDouble() / ab else null

    val obpDenominator: Int
        get() = ab + walksAndHbp + sacFlies

    val obp: Double?
        get() = if (obpDenominator > 0) (hits + walksAndHbp).toDouble() / obpDenominator else null

    val avgText: String
        get() = formatBattingRate(avg)

    val obpText: String
        get() = formatBattingRate(obp)
}

data class BattingSplitSummary(
    val risp: BattingSplitRow,
    val basesEmpty: BattingSplitRow,
    val runnersOn: BattingSplitRow,
    val basesLoaded: BattingSplitRow,
    val zeroOuts: BattingSplitRow,
    val oneOut: BattingSplitRow,
    val twoOuts: BattingSplitRow
) {
    val runnerRows: List<BattingSplitRow>
        get() = listOf(risp, basesEmpty, runnersOn, basesLoaded)

    val outRows: List<BattingSplitRow>
        get() = listOf(zeroOuts, oneOut, twoOuts)
}

data class InningSplitPoint(
    val inning: Int,
    val runsScored: Int,
    val runsAllowed: Int
)

data class TeamTacticalSplit(
    val inningSplits: List<InningSplitPoint>,
    val totalRunsScored: Int,
    val twoOutRuns: Int,
    val twoOutRunRatePercent: Int?,
    val leadoffReachedInnings: Int,
    val leadoffScoredInnings: Int,
    val leadoffScoreRatePercent: Int?,
    val visitorGames: Int,
    val visitorWins: Int,
    val visitorWinRatePercent: Int?,
    val homeGames: Int,
    val homeWins: Int,
    val homeWinRatePercent: Int?
)

private fun formatBattingRate(rate: Double?): String {
    if (rate == null || rate.isNaN() || rate.isInfinite()) return "-"
    val formatted = String.format(Locale.US, "%.3f", rate)
    return if (formatted.startsWith("0.")) formatted.substring(1) else formatted
}

private fun isValidRunnerStatus(status: String): Boolean =
    status.length >= 3 && (0..2).all { status[it] == '0' || status[it] == '1' }

private fun isRunnerOnSecondOrThird(status: String): Boolean =
    isValidRunnerStatus(status) && (status[1] == '1' || status[2] == '1')

private fun isBasesEmpty(status: String): Boolean =
    isValidRunnerStatus(status) && status[0] == '0' && status[1] == '0' && status[2] == '0'

private fun isBasesLoaded(status: String): Boolean =
    isValidRunnerStatus(status) && status[0] == '1' && status[1] == '1' && status[2] == '1'

/**
 * 個人（またはチーム全体）の打撃スプリット成績を算出する純粋関数。
 */
fun calculateBattingSplits(
    records: List<PitchRecord>,
    playerId: Long? = null
): BattingSplitSummary {
    val paRecords = records
        .asSequence()
        .filter { playerId == null || it.batterId == playerId }
        .filter { PlayClassification.isPlateAppearance(it) }
        .toList()

    return BattingSplitSummary(
        risp = buildSplitRow("得点圏", paRecords.filter { isRunnerOnSecondOrThird(it.runnerStatusBefore) }),
        basesEmpty = buildSplitRow("走者なし", paRecords.filter { isBasesEmpty(it.runnerStatusBefore) }),
        runnersOn = buildSplitRow("走者あり", paRecords.filter { isValidRunnerStatus(it.runnerStatusBefore) && !isBasesEmpty(it.runnerStatusBefore) }),
        basesLoaded = buildSplitRow("満塁", paRecords.filter { isBasesLoaded(it.runnerStatusBefore) }),
        zeroOuts = buildSplitRow("0死", paRecords.filter { it.outsBefore == 0 }),
        oneOut = buildSplitRow("1死", paRecords.filter { it.outsBefore == 1 }),
        twoOuts = buildSplitRow("2死", paRecords.filter { it.outsBefore == 2 })
    )
}

private fun buildSplitRow(label: String, records: List<PitchRecord>): BattingSplitRow {
    var ab = 0
    var hits = 0
    var walksAndHbp = 0
    var sacFlies = 0

    for (rec in records) {
        val detail = rec.playResultDetail.orEmpty()
        val isWalkOrHbp = detail in PlayClassification.WALK_AND_HBP_DETAILS
        val isSacHit = detail in PlayClassification.SAC_HIT_DETAILS
        val isSacFly = detail in PlayClassification.SAC_FLY_DETAILS
        val isInterference = PlayClassification.isInterference(rec)
        val isHit = PlayClassification.isHit(rec)

        when {
            isWalkOrHbp -> walksAndHbp++
            isSacHit || isInterference -> Unit
            isSacFly -> sacFlies++
            else -> {
                ab++
                if (isHit) hits++
            }
        }
    }

    return BattingSplitRow(
        label = label,
        pa = records.size,
        ab = ab,
        hits = hits,
        walksAndHbp = walksAndHbp,
        sacFlies = sacFlies
    )
}

/**
 * チーム戦術スプリット成績（イニング別得失点・2死得点割合・先頭出塁得点率・先攻/後攻別勝率）を算出する純粋関数。
 */
fun calculateTeamTacticalSplits(
    games: List<Game>,
    records: List<PitchRecord>,
    myTeamId: Long?
): TeamTacticalSplit {
    val gameMap = games.associateBy { it.id }
    val scopedRecords = records.filter { it.gameId in gameMap }

    val scoredByInning = mutableMapOf<Int, Int>()
    val allowedByInning = mutableMapOf<Int, Int>()
    var totalRunsScored = 0
    var twoOutRuns = 0

    val runsByGameInning = mutableMapOf<Pair<Long, Int>, Int>()
    val firstPaByGameInning = mutableMapOf<Pair<Long, Int>, PitchRecord>()

    scopedRecords.sortedBy { it.id }.forEach { rec ->
        if (PlayClassification.isNeutralizedAfterThirdOut(rec)) return@forEach
        val game = gameMap[rec.gameId] ?: return@forEach
        if (game.visitorTeamId == game.homeTeamId) return@forEach // 紅白戦は除外
        val isMyAttack = if (myTeamId == null) {
            rec.isTop
        } else {
            if (rec.isTop) game.visitorTeamId == myTeamId else game.homeTeamId == myTeamId
        }
        val inning = rec.inning.coerceAtLeast(1)

        if (isMyAttack) {
            if (rec.runsScored > 0) {
                totalRunsScored += rec.runsScored
                scoredByInning[inning] = (scoredByInning[inning] ?: 0) + rec.runsScored
                if (rec.outsBefore == 2) {
                    twoOutRuns += rec.runsScored
                }
                val giKey = rec.gameId to inning
                runsByGameInning[giKey] = (runsByGameInning[giKey] ?: 0) + rec.runsScored
            }
            if (PlayClassification.isPlateAppearance(rec)) {
                val giKey = rec.gameId to inning
                if (giKey !in firstPaByGameInning) {
                    firstPaByGameInning[giKey] = rec
                }
            }
        } else {
            if (rec.runsScored > 0) {
                allowedByInning[inning] = (allowedByInning[inning] ?: 0) + rec.runsScored
            }
        }
    }

    val maxInning = maxOf(
        scoredByInning.keys.maxOrNull() ?: 0,
        allowedByInning.keys.maxOrNull() ?: 0
    )
    val inningSplits = if (maxInning == 0) {
        emptyList()
    } else {
        (1..maxInning).map { inn ->
            InningSplitPoint(
                inning = inn,
                runsScored = scoredByInning[inn] ?: 0,
                runsAllowed = allowedByInning[inn] ?: 0
            )
        }
    }

    var leadoffReachedInnings = 0
    var leadoffScoredInnings = 0
    firstPaByGameInning.forEach { (giKey, firstPa) ->
        if (didBatterReachBase(firstPa)) {
            leadoffReachedInnings++
            if ((runsByGameInning[giKey] ?: 0) > 0) {
                leadoffScoredInnings++
            }
        }
    }

    var visitorGames = 0
    var visitorWins = 0
    var visitorLosses = 0
    var homeGames = 0
    var homeWins = 0
    var homeLosses = 0
    val runsByGame = scopedRecords.groupBy { it.gameId }
    games.forEach { game ->
        if (game.visitorTeamId == game.homeTeamId) return@forEach // 紅白戦は除外
        val gRecords = runsByGame[game.id] ?: emptyList()
        if (gRecords.isEmpty()) return@forEach
        val visitorRuns = gRecords.filter { it.isTop }.sumOf { it.runsScored }
        val homeRuns = gRecords.filter { !it.isTop }.sumOf { it.runsScored }
        val isVisitor = myTeamId != null && game.visitorTeamId == myTeamId
        val isHome = myTeamId != null && game.homeTeamId == myTeamId
        if (isVisitor) {
            visitorGames++
            val outcome = com.example.baseballscoresheet.ui.components.GameOutcomeBadgeLogic.resolveOutcome(visitorRuns, homeRuns, game.endReason)
            when (outcome) {
                com.example.baseballscoresheet.ui.components.GameResultBadgeType.WIN -> visitorWins++
                com.example.baseballscoresheet.ui.components.GameResultBadgeType.LOSS -> visitorLosses++
                else -> Unit
            }
        } else if (isHome) {
            homeGames++
            val outcome = com.example.baseballscoresheet.ui.components.GameOutcomeBadgeLogic.resolveOutcome(homeRuns, visitorRuns, game.endReason)
            when (outcome) {
                com.example.baseballscoresheet.ui.components.GameResultBadgeType.WIN -> homeWins++
                com.example.baseballscoresheet.ui.components.GameResultBadgeType.LOSS -> homeLosses++
                else -> Unit
            }
        }
    }

    val visitorDecided = visitorWins + visitorLosses
    val homeDecided = homeWins + homeLosses

    return TeamTacticalSplit(
        inningSplits = inningSplits,
        totalRunsScored = totalRunsScored,
        twoOutRuns = twoOutRuns,
        twoOutRunRatePercent = if (totalRunsScored > 0) ((twoOutRuns * 100.0) / totalRunsScored).roundToInt() else null,
        leadoffReachedInnings = leadoffReachedInnings,
        leadoffScoredInnings = leadoffScoredInnings,
        leadoffScoreRatePercent = if (leadoffReachedInnings > 0) {
            ((leadoffScoredInnings * 100.0) / leadoffReachedInnings).roundToInt()
        } else {
            null
        },
        visitorGames = visitorGames,
        visitorWins = visitorWins,
        visitorWinRatePercent = if (visitorDecided > 0) ((visitorWins * 100.0) / visitorDecided).roundToInt() else null,
        homeGames = homeGames,
        homeWins = homeWins,
        homeWinRatePercent = if (homeDecided > 0) ((homeWins * 100.0) / homeDecided).roundToInt() else null
    )
}

private fun didBatterReachBase(record: PitchRecord): Boolean {
    val detail = record.playResultDetail.orEmpty()
    val effType = PlayClassification.effectivePlayResultType(record)
    return PlayClassification.isHit(record) ||
        detail in PlayClassification.WALK_AND_HBP_DETAILS ||
        PlayClassification.isInterference(record) ||
        effType == "エラー" ||
        effType == "野選" ||
        PlayClassification.isDroppedThirdStrikeSafe(record)
}

/**
 * 状況別スプリット成績を PNG 共有用 Bitmap として描画する。
 */
fun renderSplitStatsBitmap(
    title: String,
    subtitle: String,
    battingSplits: BattingSplitSummary,
    tactical: TeamTacticalSplit,
    isTeamMode: Boolean
): Bitmap? {
    val width = 1080
    val height = if (isTeamMode) maxOf(980, 560 + tactical.inningSplits.size * 66) else 980
    val bitmap = com.example.baseballscoresheet.ui.components.safeCreateBitmap(width, height) ?: return null
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.WHITE)

    val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1B5E20") }
    canvas.drawRect(0f, 0f, width.toFloat(), 150f, headerPaint)

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 42f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    canvas.drawText(title, 48f, 68f, titlePaint)

    val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D8E8D8")
        textSize = 26f
    }
    canvas.drawText(subtitle, 48f, 116f, subPaint)

    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1A1C1A")
        textSize = 30f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#455A64")
        textSize = 28f
    }
    val barBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E8ECE9") }
    val barFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2E7D32") }

    var y = 220f
    if (!isTeamMode) {
        val rows = battingSplits.runnerRows + battingSplits.outRows
        rows.forEach { row ->
            canvas.drawText(row.label, 56f, y, labelPaint)
            canvas.drawText("打率 ${row.avgText}  出塁率 ${row.obpText} (${row.hits}/${row.ab})", 260f, y, valuePaint)
            val barTop = y + 16f
            canvas.drawRoundRect(56f, barTop, width - 56f, barTop + 20f, 10f, 10f, barBgPaint)
            val fillRatio = (row.avg ?: 0.0).coerceIn(0.0, 1.0).toFloat()
            if (fillRatio > 0f) {
                val fillEnd = 56f + (width - 112f) * fillRatio
                canvas.drawRoundRect(56f, barTop, fillEnd, barTop + 20f, 10f, 10f, barFillPaint)
            }
            y += 96f
        }
    } else {
        val lines = listOf(
            "2死からの得点割合" to "${tactical.twoOutRunRatePercent?.let { "$it%" } ?: "-"} (${tactical.twoOutRuns}/${tactical.totalRunsScored})",
            "先頭出塁時の得点率" to "${tactical.leadoffScoreRatePercent?.let { "$it%" } ?: "-"} (${tactical.leadoffScoredInnings}/${tactical.leadoffReachedInnings})",
            "先攻（ビジター）勝率" to "${tactical.visitorWinRatePercent?.let { "$it%" } ?: "-"} (${tactical.visitorWins}/${tactical.visitorGames})",
            "後攻（ホーム）勝率" to "${tactical.homeWinRatePercent?.let { "$it%" } ?: "-"} (${tactical.homeWins}/${tactical.homeGames})"
        )
        lines.forEach { (k, v) ->
            canvas.drawText(k, 56f, y, labelPaint)
            canvas.drawText(v, 520f, y, valuePaint)
            y += 72f
        }
        y += 30f
        val maxRuns = tactical.inningSplits.maxOfOrNull { maxOf(it.runsScored, it.runsAllowed) }?.coerceAtLeast(1) ?: 1
        val allowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#C62828") }
        val maxBarWidth = (width - 380f).coerceAtLeast(120f)
        tactical.inningSplits.forEach { pt ->
            canvas.drawText("${pt.inning}回", 56f, y, labelPaint)
            val w1 = (maxBarWidth * pt.runsScored / maxRuns)
            val w2 = (maxBarWidth * pt.runsAllowed / maxRuns)
            canvas.drawRoundRect(160f, y - 24f, 160f + w1, y - 6f, 6f, 6f, barFillPaint)
            canvas.drawRoundRect(160f, y - 2f, 160f + w2, y + 16f, 6f, 6f, allowPaint)
            canvas.drawText("得${pt.runsScored}/失${pt.runsAllowed}", width - 190f, y, valuePaint)
            y += 66f
        }
    }

    StatsImageExporter.drawExportFooter(
        canvas = canvas,
        width = width,
        height = height,
        summaryText = subtitle
    )

    return bitmap
}
