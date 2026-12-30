package com.example.baseballscoresheet.data

import java.util.Calendar
import java.util.Locale

/**
 * 「過去の自分 vs 今の自分」成長ゴースト（2重レーダー比較）（#122）の純粋ロジック。
 */
enum class GrowthGhostPeriod(val label: String) {
    NONE("なし"),
    THREE_MONTHS_AGO("3ヶ月前"),
    SIX_MONTHS_AGO("半年前"),
    YEAR_START("今年初め")
}

data class GrowthGhostComparison(
    val period: GrowthGhostPeriod,
    val cutoffDate: String,
    val pastRadar: PlayerRadarParams?,
    val contactDelta: Int,
    val powerDelta: Int,
    val speedDelta: Int,
    val eyeDelta: Int,
    val defenseDelta: Int,
    val sixthDelta: Int
) {
    val hasData: Boolean get() = pastRadar != null

    fun summaryText(isPitcherAxis: Boolean): String {
        if (pastRadar == null) return "比較時点の試合記録がまだ不足しています"
        val items = listOf(
            "ミート" to contactDelta,
            "パワー" to powerDelta,
            "走力" to speedDelta,
            "選球" to eyeDelta,
            "守備" to defenseDelta,
            (if (isPitcherAxis) "投手" else "貢献") to sixthDelta
        ).filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(3)
        return if (items.isEmpty()) {
            "全項目で堅実に維持・継続中です"
        } else {
            items.joinToString(" / ") { "${it.first} +${it.second}" }
        }
    }
}

object GrowthGhostCalculator {

    fun computeCutoffDate(
        period: GrowthGhostPeriod,
        referenceDate: Calendar = Calendar.getInstance()
    ): String {
        val cal = referenceDate.clone() as Calendar
        when (period) {
            GrowthGhostPeriod.NONE -> Unit
            GrowthGhostPeriod.THREE_MONTHS_AGO -> cal.add(Calendar.MONTH, -3)
            GrowthGhostPeriod.SIX_MONTHS_AGO -> cal.add(Calendar.MONTH, -6)
            GrowthGhostPeriod.YEAR_START -> {
                cal.set(Calendar.MONTH, Calendar.JANUARY)
                cal.set(Calendar.DAY_OF_MONTH, 1)
            }
        }
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun compare(
        period: GrowthGhostPeriod,
        currentRadar: PlayerRadarParams,
        pastRadar: PlayerRadarParams?,
        cutoffDate: String
    ): GrowthGhostComparison {
        if (period == GrowthGhostPeriod.NONE || pastRadar == null) {
            return GrowthGhostComparison(
                period = period,
                cutoffDate = cutoffDate,
                pastRadar = null,
                contactDelta = 0,
                powerDelta = 0,
                speedDelta = 0,
                eyeDelta = 0,
                defenseDelta = 0,
                sixthDelta = 0
            )
        }
        return GrowthGhostComparison(
            period = period,
            cutoffDate = cutoffDate,
            pastRadar = pastRadar,
            contactDelta = currentRadar.contact - pastRadar.contact,
            powerDelta = currentRadar.power - pastRadar.power,
            speedDelta = currentRadar.speed - pastRadar.speed,
            eyeDelta = currentRadar.eye - pastRadar.eye,
            defenseDelta = currentRadar.defense - pastRadar.defense,
            sixthDelta = currentRadar.pitchingOrContribution - pastRadar.pitchingOrContribution
        )
    }

    fun calculatePastRadar(
        playerId: Long,
        period: GrowthGhostPeriod,
        teams: List<Team>,
        players: List<Player>,
        games: List<Game>,
        pitchRecords: List<PitchRecord>,
        lineups: List<GameLineup>,
        substitutions: List<GameSubstitution>,
        attendanceRecords: List<AttendanceRecord>,
        referenceDate: Calendar = Calendar.getInstance(),
        baseFilter: StatsFilterConfig? = null,
        currentSeason: TeamSeason? = null
    ): PlayerRadarParams? {
        if (period == GrowthGhostPeriod.NONE) return null
        val cutoff = computeCutoffDate(period, referenceDate)
        val pastGames = games.filter { g ->
            val norm = SeasonLogic.normalizeDateOrNull(g.date)
            norm != null && norm <= cutoff
        }
        if (pastGames.isEmpty()) return null
        val resolvedStartDate = resolvePastStartDate(baseFilter, currentSeason, referenceDate)
        val pastFilter = (baseFilter ?: StatsFilterConfig()).copy(
            period = StatsPeriodFilter.CUSTOM,
            customStartDate = resolvedStartDate,
            customEndDate = cutoff
        )
        val pastSnapshot = StatsCalculator.calculate(
            teams = teams,
            players = players,
            games = pastGames,
            pitchRecords = pitchRecords,
            filter = pastFilter,
            referenceDate = referenceDate,
            currentSeason = currentSeason
        )
        val pastProfiles = PlayerAbilityCalculator.calculateAll(
            teams = teams,
            players = players,
            games = pastGames,
            pitchRecords = pitchRecords,
            lineups = lineups,
            substitutions = substitutions,
            attendanceRecords = attendanceRecords,
            filter = pastFilter,
            snapshot = pastSnapshot,
            referenceDate = referenceDate,
            currentSeason = currentSeason
        )
        return pastProfiles[playerId]?.radar
    }

    private fun resolvePastStartDate(
        baseFilter: StatsFilterConfig?,
        currentSeason: TeamSeason?,
        referenceDate: Calendar
    ): String {
        val filter = baseFilter ?: return ""
        return when (filter.period) {
            StatsPeriodFilter.CUSTOM -> filter.customStartDate
            StatsPeriodFilter.CURRENT_SEASON -> {
                val bounds = currentSeason?.let { SeasonLogic.seasonDateBounds(it) }
                bounds?.first.orEmpty()
            }
            StatsPeriodFilter.THIS_YEAR -> {
                String.format(java.util.Locale.US, "%04d-01-01", referenceDate.get(Calendar.YEAR))
            }
            StatsPeriodFilter.THIS_MONTH -> {
                val y = referenceDate.get(Calendar.YEAR)
                val m = referenceDate.get(Calendar.MONTH) + 1
                String.format(java.util.Locale.US, "%04d-%02d-01", y, m)
            }
            StatsPeriodFilter.LAST_30_DAYS -> {
                val cal = (referenceDate.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -30) }
                SeasonLogic.formatDateYmd(cal)
            }
            StatsPeriodFilter.ALL -> ""
        }
    }
}
