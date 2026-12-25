package com.example.baseballscoresheet.ui.team

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.baseballscoresheet.data.BulkDivisionMode
import com.example.baseballscoresheet.data.Coach
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.SeasonCoach
import com.example.baseballscoresheet.data.SeasonPlayer
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamDivision
import com.example.baseballscoresheet.data.TeamSeason

/**
 * チーム・年度・部門・選手・指導者管理画面のビジネスロジックおよび永続化操作を集約する ViewModel。
 */
class TeamManagerViewModel(
    private val repository: DataRepository
) : ViewModel() {

    val teams = repository.teams
    val players = repository.players
    val coaches = repository.coaches
    val teamSeasons = repository.teamSeasons
    val seasonPlayers = repository.seasonPlayers
    val seasonCoaches = repository.seasonCoaches
    val teamDivisions = repository.teamDivisions
    val games = repository.games
    val pitchRecords = repository.pitchRecords
    val lineups = repository.lineups
    val substitutions = repository.substitutions
    val attendanceRecords = repository.attendanceRecords

    suspend fun insertTeam(team: Team) = repository.insertTeam(team)
    suspend fun saveTeam(team: Team) = repository.insertTeam(team)
    suspend fun deleteTeam(teamId: Long) = repository.deleteTeam(teamId)

    suspend fun insertPlayer(player: Player) = repository.insertPlayer(player)
    suspend fun upsertSeasonPlayer(seasonPlayer: SeasonPlayer) = repository.upsertSeasonPlayer(seasonPlayer)

    suspend fun savePlayer(player: Player, seasonPlayer: SeasonPlayer? = null) {
        repository.insertPlayer(player)
        if (seasonPlayer != null) {
            repository.upsertSeasonPlayer(seasonPlayer)
        }
    }

    suspend fun removePlayerFromSeason(seasonId: Long, playerId: Long) =
        repository.removePlayerFromSeason(seasonId, playerId)

    suspend fun deletePlayer(playerId: Long) = repository.deletePlayer(playerId)

    suspend fun insertCoach(coach: Coach) = repository.insertCoach(coach)
    suspend fun upsertSeasonCoach(seasonCoach: SeasonCoach) = repository.upsertSeasonCoach(seasonCoach)

    suspend fun saveCoach(coach: Coach, seasonCoach: SeasonCoach? = null) {
        repository.insertCoach(coach)
        if (seasonCoach != null) {
            repository.upsertSeasonCoach(seasonCoach)
        }
    }

    suspend fun removeCoachFromSeason(seasonId: Long, coachId: Long) =
        repository.removeCoachFromSeason(seasonId, coachId)

    suspend fun deleteCoach(coachId: Long) = repository.deleteCoach(coachId)

    suspend fun insertTeamDivision(division: TeamDivision): Long =
        repository.insertTeamDivision(division)

    suspend fun updateTeamDivision(division: TeamDivision) =
        repository.updateTeamDivision(division)

    suspend fun deleteTeamDivision(divisionId: Long) =
        repository.deleteTeamDivision(divisionId)

    suspend fun setCurrentSeason(teamId: Long, seasonId: Long) =
        repository.setCurrentSeason(teamId, seasonId)

    suspend fun createSeason(
        teamId: Long,
        name: String,
        fiscalYear: Int?,
        copyFromSeasonId: Long?,
        advanceGrades: Boolean,
        deactivateGraduated: Boolean,
        resetUniformNumbers: Boolean,
        setAsCurrent: Boolean,
        startYearMonth: String? = null,
        endYearMonth: String? = null
    ): TeamSeason = repository.createSeason(
        teamId = teamId,
        name = name,
        fiscalYear = fiscalYear,
        copyFromSeasonId = copyFromSeasonId,
        advanceGrades = advanceGrades,
        deactivateGraduated = deactivateGraduated,
        resetUniformNumbers = resetUniformNumbers,
        setAsCurrent = setAsCurrent,
        startYearMonth = startYearMonth,
        endYearMonth = endYearMonth
    )

    suspend fun updateSeason(season: TeamSeason) = repository.updateSeason(season)

    suspend fun deleteSeason(seasonId: Long) = repository.deleteSeason(seasonId)

    suspend fun bulkUpdateGradeStatus(
        seasonId: Long,
        targetGrade: String,
        includePlayers: Boolean,
        includeCoaches: Boolean,
        setActive: Boolean?,
        setExcludeFromDefaultPractice: Boolean?
    ) = repository.bulkUpdateGradeStatus(
        seasonId = seasonId,
        targetGrade = targetGrade,
        includePlayers = includePlayers,
        includeCoaches = includeCoaches,
        setActive = setActive,
        setExcludeFromDefaultPractice = setExcludeFromDefaultPractice
    )

    suspend fun bulkUpdatePlayerDivisions(
        seasonId: Long?,
        playerIds: Set<Long>,
        divisionIds: List<Long>,
        mode: BulkDivisionMode
    ) = repository.bulkUpdatePlayerDivisions(
        seasonId = seasonId,
        playerIds = playerIds,
        divisionIds = divisionIds,
        mode = mode
    )

    companion object {
        fun provideFactory(repository: DataRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return TeamManagerViewModel(repository) as T
                }
            }
    }
}
