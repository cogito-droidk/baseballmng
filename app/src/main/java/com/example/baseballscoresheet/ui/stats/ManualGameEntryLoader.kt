package com.example.baseballscoresheet.ui.stats

import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.ManualBatterLine
import com.example.baseballscoresheet.data.ManualGameStats
import com.example.baseballscoresheet.data.ManualPitcherLine
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.data.StatsGameTypeFilter
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamDivision
import kotlinx.coroutines.flow.first

/**
 * 簡易試合登録・編集画面に必要な最小限のデータスナップショット。
 * 全試合の成績集計・トレンド・能力・成長クエスト計算を走らせないための軽量モデル。
 */
internal data class ManualGameEntryData(
    val isLoading: Boolean = true,
    val myTeam: Team? = null,
    val myPlayers: List<Player> = emptyList(),
    val myTeamDivisions: List<TeamDivision> = emptyList(),
    val opponentTeams: List<Team> = emptyList(),
    val allTeams: List<Team> = emptyList(),
    val availableTournaments: List<String> = emptyList(),
    val availableLocations: List<String> = emptyList(),
    val editingGame: Game? = null
)

/**
 * [ManualGameEntryScreen] 専用の軽量ローダー／保存ヘルパー。
 * 編集・登録に必要な最小限のレコードだけを [DataRepository] から取得する。
 */
internal class ManualGameEntryLoader(
    private val repository: DataRepository
) {
    suspend fun load(editGameId: Long): ManualGameEntryData {
        val teams = repository.teams.first()
        val players = repository.players.first()
        val games = repository.games.first()
        val divisions = repository.teamDivisions.first()
        val settings = repository.appSettings.first()

        val myTeam = teams.firstOrNull { it.isMyTeam }
        val myTeamId = myTeam?.id
        val myPlayers = if (myTeamId != null) {
            players
                .filter { it.teamId == myTeamId && !it.isTemporary }
                .sortedWith(
                    compareBy<Player> {
                        if (it.hasUniformNumber) it.defaultUniformNumber else Int.MAX_VALUE
                    }.thenBy { it.name }
                )
        } else {
            emptyList()
        }
        val myTeamDivisions = if (myTeamId != null) {
            divisions
                .filter { it.teamId == myTeamId && it.isActive }
                .sortedWith(compareBy<TeamDivision> { it.sortOrder }.thenBy { it.id })
        } else {
            emptyList()
        }
        val opponentTeams = teams.filter { it.isSelectableOpponent }.sortedBy { it.name }
        val availableTournaments = (settings.savedTournaments.map { it.trim() } + games.map { it.tournamentName.trim() })
            .filter { it.isNotBlank() }
            .distinct()
        val availableLocations = (settings.savedLocations.map { it.trim() } + games.map { it.location.trim() })
            .filter { it.isNotBlank() }
            .distinct()
        val editingGame = if (editGameId > 0L) {
            games.firstOrNull { it.id == editGameId && !it.isScoreSheetGame }
        } else {
            null
        }

        return ManualGameEntryData(
            isLoading = false,
            myTeam = myTeam,
            myPlayers = myPlayers,
            myTeamDivisions = myTeamDivisions,
            opponentTeams = opponentTeams,
            allTeams = teams,
            availableTournaments = availableTournaments,
            availableLocations = availableLocations,
            editingGame = editingGame
        )
    }

    suspend fun save(
        myTeam: Team?,
        date: String,
        opponentTeamId: Long?,
        newOpponentName: String,
        myTeamScore: Int,
        opponentScore: Int,
        gameType: StatsGameTypeFilter,
        tournamentName: String = "",
        location: String = "",
        memo: String,
        batterLines: List<ManualBatterLine>,
        pitcherLines: List<ManualPitcherLine>,
        divisionId: Long? = null,
        newOpponentAbbr: String = "",
        endReason: String = "",
        editGameId: Long? = null
    ): Boolean = saveManualGameToRepository(
        repository = repository,
        myTeam = myTeam,
        date = date,
        opponentTeamId = opponentTeamId,
        newOpponentName = newOpponentName,
        myTeamScore = myTeamScore,
        opponentScore = opponentScore,
        gameType = gameType,
        tournamentName = tournamentName,
        location = location,
        memo = memo,
        batterLines = batterLines,
        pitcherLines = pitcherLines,
        divisionId = divisionId,
        newOpponentAbbr = newOpponentAbbr,
        endReason = endReason,
        editGameId = editGameId
    )
}

/**
 * 簡易試合の新規登録・更新をリポジトリへ保存する共通関数。
 * [ManualGameEntryLoader] と [TeamStatsViewModel] で単一ソースとして共有する。
 */
internal suspend fun saveManualGameToRepository(
    repository: DataRepository,
    myTeam: Team?,
    date: String,
    opponentTeamId: Long?,
    newOpponentName: String,
    myTeamScore: Int,
    opponentScore: Int,
    gameType: StatsGameTypeFilter,
    tournamentName: String = "",
    location: String = "",
    memo: String,
    batterLines: List<ManualBatterLine>,
    pitcherLines: List<ManualPitcherLine>,
    divisionId: Long? = null,
    newOpponentAbbr: String = "",
    endReason: String = "",
    editGameId: Long? = null
): Boolean {
    val resolvedMyTeam = myTeam ?: return false
    val normalizedDate = SeasonLogic.normalizeDateOrNull(date) ?: return false
    if (myTeamScore < 0 || opponentScore < 0) return false
    if (pitcherLines.any { !isValidManualPitcherLine(it) }) return false
    if (batterLines.any { !isValidManualBatterLine(it) }) return false
    val existingTeams = repository.teams.first()
    val existingGames = repository.games.first()
    val nextTeamId = maxOf(existingTeams.maxOfOrNull { it.id } ?: 0L, System.currentTimeMillis()) + 1L
    val nextGameId = maxOf(existingGames.maxOfOrNull { it.id } ?: 0L, nextTeamId) + 1L
    val trimmedAbbr = newOpponentAbbr.trim()
    val resolvedOpponentId = if (opponentTeamId != null && opponentTeamId > 0L) {
        if (trimmedAbbr.isNotEmpty()) {
            val existing = repository.teams.first().firstOrNull { it.id == opponentTeamId }
            if (existing != null && existing.abbreviation != trimmedAbbr) {
                repository.insertTeam(existing.copy(abbreviation = trimmedAbbr))
            }
        }
        opponentTeamId
    } else {
        val name = newOpponentName.trim().ifEmpty { "対戦相手" }
        val existing = repository.teams.first().firstOrNull { !it.isMyTeam && it.name == name }
        if (existing != null) {
            if (trimmedAbbr.isNotEmpty() && existing.abbreviation != trimmedAbbr) {
                repository.insertTeam(existing.copy(abbreviation = trimmedAbbr))
            }
            existing.id
        } else {
            val abbr = trimmedAbbr.ifEmpty { name.take(3) }
            val newTeam = Team(
                id = nextTeamId,
                name = name,
                abbreviation = abbr,
                isMyTeam = false,
                isHiddenFromPicker = false
            )
            repository.insertTeam(newTeam)
            newTeam.id
        }
    }

    val existingGame = if (editGameId != null && editGameId > 0L) {
        repository.games.first().firstOrNull { it.id == editGameId && !it.isScoreSheetGame }
    } else {
        null
    }
    val preservedSourceLabel = existingGame?.manualStats?.sourceLabel?.ifBlank { "manual" } ?: "manual"
    val filteredBatters = batterLines.filter {
        it.pa > 0 || it.ab > 0 || it.hits > 0 || it.rbi > 0 || it.runs > 0 ||
            it.stolenBases > 0 || it.walks > 0 || it.hbp > 0 || it.strikeouts > 0 ||
            it.sacHits > 0 || it.sacFlies > 0
    }
    val filteredPitchers = pitcherLines.filter {
        it.outsRecorded > 0 || it.pitchCount > 0 || it.hitsAllowed > 0 || it.runsAllowed > 0 ||
            (it.earnedRuns ?: 0) > 0 || it.walks > 0 || it.hbp > 0 || it.strikeouts > 0
    }
    val baseManualStats = existingGame?.manualStats ?: ManualGameStats(
        myTeamScore = 0,
        opponentScore = 0
    )
    val hasExplicitScore = myTeamScore > 0 || opponentScore > 0
    val promotedGameCount = if (baseManualStats.gameCountOverride == 0 && hasExplicitScore) {
        1
    } else {
        baseManualStats.gameCountOverride
    }
    val clearOutcomeOverrides = promotedGameCount == 1 && baseManualStats.gameCountOverride <= 1
    val updatedManualStats = baseManualStats.copy(
        myTeamScore = myTeamScore.coerceAtLeast(0),
        opponentScore = opponentScore.coerceAtLeast(0),
        gameCountOverride = promotedGameCount,
        batterLines = filteredBatters,
        pitcherLines = filteredPitchers,
        sourceLabel = preservedSourceLabel,
        winsOverride = if (clearOutcomeOverrides) null else baseManualStats.winsOverride,
        lossesOverride = if (clearOutcomeOverrides) null else baseManualStats.lossesOverride,
        drawsOverride = if (clearOutcomeOverrides) null else baseManualStats.drawsOverride
    )

    val isMyTeamVisitor = existingGame != null && existingGame.visitorTeamId == resolvedMyTeam.id
    val finalHomeTeamId = if (isMyTeamVisitor) resolvedOpponentId else resolvedMyTeam.id
    val finalVisitorTeamId = if (isMyTeamVisitor) resolvedMyTeam.id else resolvedOpponentId

    val game = (existingGame ?: Game(
        id = nextGameId,
        date = normalizedDate,
        homeTeamId = finalHomeTeamId,
        visitorTeamId = finalVisitorTeamId,
        location = location.trim(),
        memo = memo.trim(),
        isFinished = true
    )).copy(
        date = normalizedDate,
        homeTeamId = finalHomeTeamId,
        visitorTeamId = finalVisitorTeamId,
        location = location.trim(),
        memo = memo.trim(),
        tournamentName = tournamentName.trim(),
        isFinished = true,
        isTeeBall = gameType == StatsGameTypeFilter.TEE_BALL,
        isTossBall = gameType == StatsGameTypeFilter.TOSS_BALL,
        divisionId = divisionId,
        endReason = endReason.trim(),
        manualStats = updatedManualStats
    )
    repository.insertGame(game)
    return true
}

internal fun isValidManualPitcherLine(line: ManualPitcherLine): Boolean {
    if (line.gamesPitched < 0) return false
    val nonNegative = listOf(line.outsRecorded, line.pitchCount, line.hitsAllowed, line.runsAllowed, line.walks, line.hbp, line.strikeouts)
    if (nonNegative.any { it < 0 }) return false
    val er = line.earnedRuns ?: return true
    return er in 0..line.runsAllowed
}

internal fun isValidManualBatterLine(line: ManualBatterLine): Boolean {
    if (line.gamesPlayed < 0) return false
    val nonNegative = listOf(
        line.pa, line.walks, line.hbp, line.singles, line.doubles, line.triples,
        line.homeRuns, line.strikeouts, line.rbi, line.runs, line.stolenBases,
        line.sacHits, line.sacFlies
    )
    if (nonNegative.any { it < 0 }) return false
    val hits = line.singles.toLong() + line.doubles + line.triples + line.homeRuns
    val requiredPa = line.walks.toLong() + line.hbp + line.sacHits + line.sacFlies + hits + line.strikeouts
    return line.pa.toLong() >= requiredPa
}
