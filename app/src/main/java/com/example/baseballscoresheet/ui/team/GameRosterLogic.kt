package com.example.baseballscoresheet.ui.team

import com.example.baseballscoresheet.data.AttendanceRecord
import com.example.baseballscoresheet.data.EvaluatedSpecialBadge
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.GameSubstitution
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PlayerAbilityCalculator
import com.example.baseballscoresheet.data.PlayerAbilityInput
import com.example.baseballscoresheet.data.PlayerAbilityProfile
import com.example.baseballscoresheet.data.PositiveConditionState
import com.example.baseballscoresheet.data.StatsCalculator
import com.example.baseballscoresheet.data.StatsFilterConfig
import com.example.baseballscoresheet.data.StatsPeriodFilter
import com.example.baseballscoresheet.data.StatsTrendCalculator
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamDivision
import com.example.baseballscoresheet.data.TeamSeason
import com.example.baseballscoresheet.data.TrendDirection
import java.util.Calendar

/**
 * ゲーム風ロスター画面における成績集計スコープ。
 */
enum class RosterStatsScope(val label: String) {
    SELECTED_SEASON("選択年度"),
    ALL_TIME("通算")
}

/**
 * ゲーム風ロスター画面の選手カード表示モデル。
 */
data class GameRosterCardItem(
    val player: Player,
    val profile: PlayerAbilityProfile,
    val condition: PositiveConditionState,
    val featuredBadges: List<EvaluatedSpecialBadge>,
    val divisionLabels: List<String>
)

/**
 * 選手一覧のゲーム風ロスターカード一覧を構築する純粋ロジック。
 */
object GameRosterLogic {

    const val MAX_FEATURED_BADGES = 3

    fun buildRosterCards(
        players: List<Player>,
        allTeamPlayers: List<Player>,
        teams: List<Team>,
        games: List<Game>,
        pitchRecords: List<PitchRecord>,
        lineups: List<GameLineup>,
        substitutions: List<GameSubstitution>,
        attendanceRecords: List<AttendanceRecord>,
        teamDivisions: List<TeamDivision>,
        selectedSeason: TeamSeason?,
        selectedDivisionId: Long?,
        scope: RosterStatsScope,
        referenceDate: Calendar = Calendar.getInstance()
    ): List<GameRosterCardItem> {
        if (players.isEmpty()) return emptyList()

        val period = when (scope) {
            RosterStatsScope.SELECTED_SEASON -> StatsPeriodFilter.THIS_FISCAL_YEAR
            RosterStatsScope.ALL_TIME -> StatsPeriodFilter.ALL
        }
        val effectiveSeason = if (scope == RosterStatsScope.SELECTED_SEASON) selectedSeason else null
        val filter = StatsFilterConfig(
            period = period,
            divisionId = selectedDivisionId
        )

        val calcPlayers = allTeamPlayers.ifEmpty { players }

        val snapshot = StatsCalculator.calculate(
            teams = teams,
            players = calcPlayers,
            games = games,
            pitchRecords = pitchRecords,
            filter = filter,
            referenceDate = referenceDate,
            currentSeason = effectiveSeason
        )

        val trendSnapshot = StatsTrendCalculator.calculate(
            teams = teams,
            players = calcPlayers,
            games = games,
            pitchRecords = pitchRecords,
            filter = filter,
            referenceDate = referenceDate,
            currentSeason = effectiveSeason
        )

        val risingPlayerIds = buildSet {
            trendSnapshot.batterTrends.forEach { (playerId, summary) ->
                if (summary.primaryTrend?.direction == TrendDirection.UP) add(playerId)
            }
            trendSnapshot.pitcherTrends.forEach { (playerId, summary) ->
                if (summary.primaryTrend?.direction == TrendDirection.UP) add(playerId)
            }
        }

        val profilesById = PlayerAbilityCalculator.calculateAll(
            teams = teams,
            players = calcPlayers,
            games = games,
            pitchRecords = pitchRecords,
            lineups = lineups,
            substitutions = substitutions,
            attendanceRecords = attendanceRecords,
            filter = filter,
            snapshot = snapshot,
            risingPlayerIds = risingPlayerIds,
            referenceDate = referenceDate,
            currentSeason = effectiveSeason
        )

        val sortedDivisions = teamDivisions.sortedWith(
            compareBy<TeamDivision> { it.sortOrder }.thenBy { it.id }
        )

        return players.map { player ->
            val profile = profilesById[player.id]?.copy(player = player)
                ?: buildFallbackProfile(player)
            val condition = StatsTrendCalculator.resolvePositiveCondition(
                batterTrend = trendSnapshot.batterTrends[player.id],
                pitcherTrend = trendSnapshot.pitcherTrends[player.id]
            )
            val featuredBadges = selectFeaturedBadges(profile.unlockedBadges)
            val divisionLabels = resolveDivisionLabels(player.divisionIds, sortedDivisions)

            GameRosterCardItem(
                player = player,
                profile = profile,
                condition = condition,
                featuredBadges = featuredBadges,
                divisionLabels = divisionLabels
            )
        }
    }

    internal fun buildFallbackProfile(player: Player): PlayerAbilityProfile {
        val emptyInput = PlayerAbilityInput(player = player)
        val radar = PlayerAbilityCalculator.computeRadar(emptyInput)
        val evaluated = PlayerAbilityCalculator.evaluateBadges(emptyInput)
        val unlocked = evaluated
            .filter { it.isUnlocked }
            .sortedWith(
                compareByDescending<EvaluatedSpecialBadge> { it.definition.tier.rank }
                    .thenBy { it.definition.category.ordinal }
            )
        val nextGoals = evaluated
            .filter { !it.isUnlocked && it.nextHint != null }
            .sortedWith(
                compareByDescending<EvaluatedSpecialBadge> { it.progressRatio }
                    .thenBy { it.definition.tier.rank }
            )
            .take(5)

        return PlayerAbilityProfile(
            player = player,
            radar = radar,
            badges = evaluated,
            unlockedBadges = unlocked,
            nextGoalHints = nextGoals
        )
    }

    internal fun selectFeaturedBadges(
        unlockedBadges: List<EvaluatedSpecialBadge>,
        limit: Int = MAX_FEATURED_BADGES
    ): List<EvaluatedSpecialBadge> {
        if (limit <= 0) return emptyList()
        return unlockedBadges
            .filter { it.isUnlocked }
            .sortedWith(
                compareByDescending<EvaluatedSpecialBadge> { it.definition.tier.rank }
                    .thenBy { it.definition.category.ordinal }
                    .thenBy { it.definition.name }
            )
            .take(limit)
    }

    private fun resolveDivisionLabels(
        divisionIds: List<Long>,
        sortedDivisions: List<TeamDivision>
    ): List<String> {
        if (divisionIds.isEmpty() || sortedDivisions.isEmpty()) return emptyList()
        val idSet = divisionIds.toSet()
        return sortedDivisions
            .filter { it.id in idSet }
            .map { it.displayShortName }
            .filter { it.isNotBlank() }
            .distinct()
    }
}
