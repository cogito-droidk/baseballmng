package com.example.baseballscoresheet.ui.stats

import com.example.baseballscoresheet.data.CsvImportMode
import com.example.baseballscoresheet.data.CsvParseResult
import com.example.baseballscoresheet.data.CsvStatsImporter
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.ManualBatterLine
import com.example.baseballscoresheet.data.ManualGameStats
import com.example.baseballscoresheet.data.ManualPitcherLine
import com.example.baseballscoresheet.data.ParsedBatterCsvRow
import com.example.baseballscoresheet.data.ParsedGameResultCsvRow
import com.example.baseballscoresheet.data.ParsedPitcherCsvRow
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.data.StatsGameTypeFilter
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamDivision
import kotlinx.coroutines.flow.first

/**
 * CSV取り込み（試合結果・個人打撃・個人投球）の保存・重複マージロジック。
 * `TeamStatsViewModel` と軽量画面 `StatsImportScreen` の両方から単一ソースとして利用する。
 */
internal object CsvStatsImportSaver {

    private class ImportSession(
        val repository: DataRepository,
        val myTeam: Team,
        val myDivisions: List<TeamDivision>,
        val existingTeams: MutableList<Team>,
        val existingGames: MutableList<Game>,
        val fallbackDivisionId: Long?,
        val duplicatePolicy: CsvDuplicateMergePolicy,
        var seqId: Long
    ) {
        suspend fun resolveOpponentId(rawName: String): Long {
            val name = rawName.trim().ifEmpty { "対戦相手" }
            existingTeams.firstOrNull { !it.isMyTeam && it.name == name }?.let { return it.id }
            val newTeam = Team(
                id = ++seqId,
                name = name,
                abbreviation = name.take(3),
                isMyTeam = false
            )
            repository.insertTeam(newTeam)
            existingTeams.add(newTeam)
            return newTeam.id
        }

        fun findMatchingManualGames(
            date: String,
            opponentId: Long,
            targetDivisionId: Long?,
            excludeGameIds: Set<Long> = emptySet()
        ): List<Game> =
            existingGames
                .filter { g ->
                    val matchesHome = g.homeTeamId == myTeam.id && g.visitorTeamId == opponentId
                    val matchesAway = g.visitorTeamId == myTeam.id && g.homeTeamId == opponentId
                    val matchesMeta = !g.isScoreSheetGame && g.date == date && g.divisionId == targetDivisionId
                    g.id !in excludeGameIds && matchesMeta && (matchesHome || matchesAway)
                }
                .sortedBy { it.id }

        fun findMatchingScoreSheetGame(
            date: String,
            opponentId: Long,
            targetDivisionId: Long?,
            excludeGameIds: Set<Long>
        ): Game? =
            existingGames.firstOrNull { g ->
                val matchesHome = g.homeTeamId == myTeam.id && g.visitorTeamId == opponentId
                val matchesAway = g.visitorTeamId == myTeam.id && g.homeTeamId == opponentId
                val matchesMeta = g.isScoreSheetGame && g.date == date && g.divisionId == targetDivisionId
                g.id !in excludeGameIds && matchesMeta && (matchesHome || matchesAway)
            }

        suspend fun saveGame(updatedGame: Game) {
            repository.insertGame(updatedGame)
            existingGames.removeAll { it.id == updatedGame.id }
            existingGames.add(updatedGame)
        }
    }

    suspend fun saveImportedCsvGames(
        repository: DataRepository,
        fallbackDate: String,
        fallbackOpponentName: String,
        fallbackTournamentName: String,
        parseResult: CsvParseResult,
        fallbackDivisionId: Long? = null,
        duplicatePolicy: CsvDuplicateMergePolicy = CsvDuplicateMergePolicy.SKIP_EXISTING,
        initialMyTeam: Team? = null,
        initialMyDivisions: List<TeamDivision>? = null
    ): Int {
        val teams = repository.teams.first()
        val myTeam = initialMyTeam
            ?: teams.find { it.isMyTeam }
            ?: teams.firstOrNull()
            ?: return 0
        val myDivisions = initialMyDivisions
            ?: repository.teamDivisions.first().filter { it.teamId == myTeam.id }
        val existingGames = repository.games.first().toMutableList()
        val seqId = maxOf(
            teams.maxOfOrNull { it.id } ?: 0L,
            existingGames.maxOfOrNull { it.id } ?: 0L,
            System.currentTimeMillis()
        )
        val session = ImportSession(
            repository = repository,
            myTeam = myTeam,
            myDivisions = myDivisions,
            existingTeams = teams.toMutableList(),
            existingGames = existingGames,
            fallbackDivisionId = fallbackDivisionId,
            duplicatePolicy = duplicatePolicy,
            seqId = seqId
        )
        val normalizedFallbackDate = SeasonLogic.normalizeDateOrNull(fallbackDate) ?: fallbackDate.trim()

        return when (parseResult.mode) {
            CsvImportMode.GAME_RESULTS -> saveGameResults(session, parseResult)
            CsvImportMode.BATTING -> saveBattingRows(
                session = session,
                parseResult = parseResult,
                normalizedFallbackDate = normalizedFallbackDate,
                fallbackOpponentName = fallbackOpponentName,
                fallbackTournamentName = fallbackTournamentName
            )
            CsvImportMode.PITCHING -> savePitchingRows(
                session = session,
                parseResult = parseResult,
                normalizedFallbackDate = normalizedFallbackDate,
                fallbackOpponentName = fallbackOpponentName,
                fallbackTournamentName = fallbackTournamentName
            )
        }
    }

    private suspend fun saveGameResults(
        session: ImportSession,
        parseResult: CsvParseResult
    ): Int {
        val validRows = parseResult.gameResultRows.filter { it.isValid }
        val importedLocations = mutableListOf<String>()
        val importedTournaments = mutableListOf<String>()
        val processedGameIds = mutableSetOf<Long>()
        var savedGamesCount = 0

        for (row in validRows) {
            val oppId = session.resolveOpponentId(row.opponentName)
            val resolvedDivisionId = CsvStatsImporter.resolveDivisionId(
                rawDivisionName = row.divisionName,
                divisions = session.myDivisions,
                fallbackDivisionId = session.fallbackDivisionId
            )
            val existingScoreSheet = if (session.duplicatePolicy == CsvDuplicateMergePolicy.SKIP_EXISTING) {
                session.findMatchingScoreSheetGame(row.date, oppId, resolvedDivisionId, processedGameIds)
            } else {
                null
            }
            val existing = if (existingScoreSheet == null) {
                session.findMatchingManualGames(row.date, oppId, resolvedDivisionId, processedGameIds).firstOrNull()
            } else {
                null
            }
            val skipGame = existingScoreSheet
                ?: existing.takeIf { session.duplicatePolicy == CsvDuplicateMergePolicy.SKIP_EXISTING }
            if (skipGame != null) {
                processedGameIds.add(skipGame.id)
                continue
            }
            val updatedGame = buildGameResultEntity(session, row, oppId, resolvedDivisionId, existing, parseResult.hasGameTypeColumn)
            session.saveGame(updatedGame)
            processedGameIds.add(updatedGame.id)
            if (row.location.isNotBlank()) importedLocations.add(row.location)
            if (row.tournamentName.isNotBlank()) importedTournaments.add(row.tournamentName)
            savedGamesCount++
        }
        persistImportedMasterData(session.repository, importedLocations, importedTournaments)
        return savedGamesCount
    }

    private fun buildGameResultEntity(
        session: ImportSession,
        row: ParsedGameResultCsvRow,
        oppId: Long,
        resolvedDivisionId: Long?,
        existing: Game?,
        hasGameTypeColumn: Boolean
    ): Game {
        val resolvedHomeId = if (row.isHome) session.myTeam.id else oppId
        val resolvedVisitorId = if (row.isHome) oppId else session.myTeam.id
        return if (existing != null) {
            val prevStats = existing.manualStats ?: ManualGameStats()
            existing.copy(
                homeTeamId = resolvedHomeId,
                visitorTeamId = resolvedVisitorId,
                location = row.location.ifBlank { existing.location },
                tournamentName = row.tournamentName.ifBlank { existing.tournamentName },
                memo = row.memo.ifBlank { existing.memo },
                isTeeBall = if (hasGameTypeColumn) row.gameType == StatsGameTypeFilter.TEE_BALL else existing.isTeeBall,
                isTossBall = if (hasGameTypeColumn) row.gameType == StatsGameTypeFilter.TOSS_BALL else existing.isTossBall,
                divisionId = resolvedDivisionId ?: existing.divisionId,
                manualStats = prevStats.copy(
                    myTeamScore = row.myTeamScore,
                    opponentScore = row.opponentScore,
                    gameCountOverride = 1,
                    winsOverride = null,
                    lossesOverride = null,
                    drawsOverride = null
                )
            )
        } else {
            Game(
                id = ++session.seqId,
                date = row.date,
                homeTeamId = resolvedHomeId,
                visitorTeamId = resolvedVisitorId,
                location = row.location,
                memo = row.memo,
                tournamentName = row.tournamentName,
                isFinished = true,
                isTeeBall = row.gameType == StatsGameTypeFilter.TEE_BALL,
                isTossBall = row.gameType == StatsGameTypeFilter.TOSS_BALL,
                divisionId = resolvedDivisionId,
                manualStats = ManualGameStats(
                    myTeamScore = row.myTeamScore,
                    opponentScore = row.opponentScore,
                    sourceLabel = "csv_import",
                    gameCountOverride = 1
                )
            )
        }
    }

    private suspend fun persistImportedMasterData(
        repository: DataRepository,
        importedLocations: List<String>,
        importedTournaments: List<String>
    ) {
        if (importedLocations.isEmpty() && importedTournaments.isEmpty()) return
        val currentSettings = repository.appSettings.first()
        if (importedLocations.isNotEmpty()) {
            val mergedLocations = (currentSettings.savedLocations + importedLocations).distinct()
            if (mergedLocations.size != currentSettings.savedLocations.size) {
                repository.updateSavedLocations(mergedLocations)
            }
        }
        if (importedTournaments.isNotEmpty()) {
            val mergedTournaments = (currentSettings.savedTournaments + importedTournaments).distinct()
            if (mergedTournaments.size != currentSettings.savedTournaments.size) {
                repository.updateSavedTournaments(mergedTournaments)
            }
        }
    }

    private suspend fun saveBattingRows(
        session: ImportSession,
        parseResult: CsvParseResult,
        normalizedFallbackDate: String,
        fallbackOpponentName: String,
        fallbackTournamentName: String
    ): Int {
        val matched = parseResult.batterRows.filter { it.matchedPlayer != null && it.errorReason == null }
        val grouped = matched.groupBy { row ->
            val rawDate = row.date.ifBlank { normalizedFallbackDate }
            val d = SeasonLogic.normalizeDateOrNull(rawDate) ?: rawDate
            val o = row.opponentName.ifBlank { fallbackOpponentName.trim().ifEmpty { "対戦相手" } }
            val divId = CsvStatsImporter.resolveDivisionId(
                rawDivisionName = row.divisionName,
                divisions = session.myDivisions,
                fallbackDivisionId = session.fallbackDivisionId
            )
            Triple(d, o, divId)
        }
        var savedGamesCount = 0
        for ((key, rows) in grouped) {
            val (gameDate, oppName, resolvedDivisionId) = key
            val validDate = SeasonLogic.normalizeDateOrNull(gameDate) ?: continue
            val tournament = rows.firstOrNull { it.tournamentName.isNotBlank() }?.tournamentName
                ?: fallbackTournamentName.trim()
            val oppId = session.resolveOpponentId(oppName)
            val matchingGames = session.findMatchingManualGames(validDate, oppId, resolvedDivisionId)
            savedGamesCount += upsertBattingGroup(session, validDate, oppId, tournament, resolvedDivisionId, rows, matchingGames)
        }
        return savedGamesCount
    }

    private suspend fun upsertBattingGroup(
        session: ImportSession,
        validDate: String,
        oppId: Long,
        tournament: String,
        resolvedDivisionId: Long?,
        rows: List<ParsedBatterCsvRow>,
        matchingGames: List<Game>
    ): Int {
        var saved = 0
        val maxOccurrences = rows.groupingBy { it.line.playerId }.eachCount().values.maxOrNull() ?: 1
        if (matchingGames.size >= 2 && maxOccurrences >= 2) {
            val perGameRows = MutableList(matchingGames.size) { mutableListOf<ManualBatterLine>() }
            val seenCounts = mutableMapOf<Long, Int>()
            for (row in rows) {
                val idx = (seenCounts[row.line.playerId] ?: 0).coerceAtMost(matchingGames.lastIndex)
                seenCounts[row.line.playerId] = idx + 1
                perGameRows[idx].add(row.line)
            }
            for (i in matchingGames.indices) {
                if (perGameRows[i].isEmpty()) continue
                val targetGame = matchingGames[i]
                val lines = aggregateDuplicateBatterLines(perGameRows[i])
                val prevStats = targetGame.manualStats ?: ManualGameStats()
                val mergedBatters = mergeBatterLines(prevStats.batterLines, lines, session.duplicatePolicy)
                val updatedGame = targetGame.copy(
                    tournamentName = tournament.ifBlank { targetGame.tournamentName },
                    divisionId = resolvedDivisionId ?: targetGame.divisionId,
                    manualStats = prevStats.copy(batterLines = mergedBatters)
                )
                if (updatedGame != targetGame) {
                    session.saveGame(updatedGame)
                    saved++
                }
            }
            return saved
        }
        val lines = aggregateDuplicateBatterLines(rows.map { it.line })
        val existing = matchingGames.firstOrNull()
        val updatedGame = if (existing != null) {
            val prevStats = existing.manualStats ?: ManualGameStats()
            val mergedBatters = mergeBatterLines(prevStats.batterLines, lines, session.duplicatePolicy)
            existing.copy(
                tournamentName = tournament.ifBlank { existing.tournamentName },
                divisionId = resolvedDivisionId ?: existing.divisionId,
                manualStats = prevStats.copy(batterLines = mergedBatters)
            )
        } else {
            Game(
                id = ++session.seqId,
                date = validDate,
                homeTeamId = session.myTeam.id,
                visitorTeamId = oppId,
                location = "",
                memo = "CSV取り込み (個人打撃)",
                tournamentName = tournament,
                isFinished = true,
                divisionId = resolvedDivisionId,
                manualStats = ManualGameStats(
                    batterLines = lines,
                    sourceLabel = "csv_import",
                    gameCountOverride = 0
                )
            )
        }
        if (existing == null || updatedGame != existing) {
            session.saveGame(updatedGame)
            saved++
        }
        return saved
    }

    private suspend fun savePitchingRows(
        session: ImportSession,
        parseResult: CsvParseResult,
        normalizedFallbackDate: String,
        fallbackOpponentName: String,
        fallbackTournamentName: String
    ): Int {
        val matched = parseResult.pitcherRows.filter { it.matchedPlayer != null && it.errorReason == null }
        val grouped = matched.groupBy { row ->
            val rawDate = row.date.ifBlank { normalizedFallbackDate }
            val d = SeasonLogic.normalizeDateOrNull(rawDate) ?: rawDate
            val o = row.opponentName.ifBlank { fallbackOpponentName.trim().ifEmpty { "対戦相手" } }
            val divId = CsvStatsImporter.resolveDivisionId(
                rawDivisionName = row.divisionName,
                divisions = session.myDivisions,
                fallbackDivisionId = session.fallbackDivisionId
            )
            Triple(d, o, divId)
        }
        var savedGamesCount = 0
        for ((key, rows) in grouped) {
            val (gameDate, oppName, resolvedDivisionId) = key
            val validDate = SeasonLogic.normalizeDateOrNull(gameDate) ?: continue
            val tournament = rows.firstOrNull { it.tournamentName.isNotBlank() }?.tournamentName
                ?: fallbackTournamentName.trim()
            val oppId = session.resolveOpponentId(oppName)
            val matchingGames = session.findMatchingManualGames(validDate, oppId, resolvedDivisionId)
            savedGamesCount += upsertPitchingGroup(session, validDate, oppId, tournament, resolvedDivisionId, rows, matchingGames)
        }
        return savedGamesCount
    }

    private suspend fun upsertPitchingGroup(
        session: ImportSession,
        validDate: String,
        oppId: Long,
        tournament: String,
        resolvedDivisionId: Long?,
        rows: List<ParsedPitcherCsvRow>,
        matchingGames: List<Game>
    ): Int {
        var saved = 0
        val maxOccurrences = rows.groupingBy { it.line.playerId }.eachCount().values.maxOrNull() ?: 1
        if (matchingGames.size >= 2 && maxOccurrences >= 2) {
            val perGameRows = MutableList(matchingGames.size) { mutableListOf<ManualPitcherLine>() }
            val seenCounts = mutableMapOf<Long, Int>()
            for (row in rows) {
                val idx = (seenCounts[row.line.playerId] ?: 0).coerceAtMost(matchingGames.lastIndex)
                seenCounts[row.line.playerId] = idx + 1
                perGameRows[idx].add(row.line)
            }
            for (i in matchingGames.indices) {
                if (perGameRows[i].isEmpty()) continue
                val targetGame = matchingGames[i]
                val lines = aggregateDuplicatePitcherLines(perGameRows[i])
                val prevStats = targetGame.manualStats ?: ManualGameStats()
                val mergedPitchers = mergePitcherLines(prevStats.pitcherLines, lines, session.duplicatePolicy)
                val updatedGame = targetGame.copy(
                    tournamentName = tournament.ifBlank { targetGame.tournamentName },
                    divisionId = resolvedDivisionId ?: targetGame.divisionId,
                    manualStats = prevStats.copy(pitcherLines = mergedPitchers)
                )
                if (updatedGame != targetGame) {
                    session.saveGame(updatedGame)
                    saved++
                }
            }
            return saved
        }
        val lines = aggregateDuplicatePitcherLines(rows.map { it.line })
        val existing = matchingGames.firstOrNull()
        val updatedGame = if (existing != null) {
            val prevStats = existing.manualStats ?: ManualGameStats()
            val mergedPitchers = mergePitcherLines(prevStats.pitcherLines, lines, session.duplicatePolicy)
            existing.copy(
                tournamentName = tournament.ifBlank { existing.tournamentName },
                divisionId = resolvedDivisionId ?: existing.divisionId,
                manualStats = prevStats.copy(pitcherLines = mergedPitchers)
            )
        } else {
            Game(
                id = ++session.seqId,
                date = validDate,
                homeTeamId = session.myTeam.id,
                visitorTeamId = oppId,
                location = "",
                memo = "CSV取り込み (個人投球)",
                tournamentName = tournament,
                isFinished = true,
                divisionId = resolvedDivisionId,
                manualStats = ManualGameStats(
                    pitcherLines = lines,
                    sourceLabel = "csv_import",
                    gameCountOverride = 0
                )
            )
        }
        if (existing == null || updatedGame != existing) {
            session.saveGame(updatedGame)
            saved++
        }
        return saved
    }

    fun aggregateDuplicateBatterLines(lines: List<ManualBatterLine>): List<ManualBatterLine> {
        val grouped = LinkedHashMap<Long, ManualBatterLine>()
        for (line in lines) {
            val prev = grouped[line.playerId]
            grouped[line.playerId] = if (prev == null) {
                line
            } else {
                prev.copy(
                    gamesPlayed = prev.gamesPlayed + line.gamesPlayed,
                    pa = prev.pa + line.pa,
                    walks = prev.walks + line.walks,
                    hbp = prev.hbp + line.hbp,
                    singles = prev.singles + line.singles,
                    doubles = prev.doubles + line.doubles,
                    triples = prev.triples + line.triples,
                    homeRuns = prev.homeRuns + line.homeRuns,
                    strikeouts = prev.strikeouts + line.strikeouts,
                    rbi = prev.rbi + line.rbi,
                    runs = prev.runs + line.runs,
                    stolenBases = prev.stolenBases + line.stolenBases,
                    sacHits = prev.sacHits + line.sacHits,
                    sacFlies = prev.sacFlies + line.sacFlies
                )
            }
        }
        return grouped.values.toList()
    }

    fun aggregateDuplicatePitcherLines(lines: List<ManualPitcherLine>): List<ManualPitcherLine> {
        val grouped = LinkedHashMap<Long, ManualPitcherLine>()
        for (line in lines) {
            val prev = grouped[line.playerId]
            grouped[line.playerId] = if (prev == null) {
                line
            } else {
                val prevEr = prev.earnedRuns
                val lineEr = line.earnedRuns
                val mergedEr = when {
                    prevEr != null && lineEr != null -> prevEr + lineEr
                    prevEr != null -> prevEr + line.runsAllowed
                    lineEr != null -> prev.runsAllowed + lineEr
                    else -> null
                }
                prev.copy(
                    gamesPitched = prev.gamesPitched + line.gamesPitched,
                    outsRecorded = prev.outsRecorded + line.outsRecorded,
                    pitchCount = prev.pitchCount + line.pitchCount,
                    hitsAllowed = prev.hitsAllowed + line.hitsAllowed,
                    runsAllowed = prev.runsAllowed + line.runsAllowed,
                    earnedRuns = mergedEr,
                    strikeouts = prev.strikeouts + line.strikeouts,
                    walks = prev.walks + line.walks,
                    hbp = prev.hbp + line.hbp
                )
            }
        }
        return grouped.values.toList()
    }

    fun mergeBatterLines(
        existing: List<ManualBatterLine>,
        incoming: List<ManualBatterLine>,
        policy: CsvDuplicateMergePolicy = CsvDuplicateMergePolicy.SKIP_EXISTING
    ): List<ManualBatterLine> {
        return when (policy) {
            CsvDuplicateMergePolicy.SKIP_EXISTING -> {
                val existingIds = existing.map { it.playerId }.toSet()
                existing + incoming.filter { it.playerId !in existingIds }
            }
            CsvDuplicateMergePolicy.SUM -> aggregateDuplicateBatterLines(existing + incoming)
            CsvDuplicateMergePolicy.OVERWRITE -> {
                val incomingIds = incoming.map { it.playerId }.toSet()
                existing.filter { it.playerId !in incomingIds } + incoming
            }
        }
    }

    fun mergePitcherLines(
        existing: List<ManualPitcherLine>,
        incoming: List<ManualPitcherLine>,
        policy: CsvDuplicateMergePolicy = CsvDuplicateMergePolicy.SKIP_EXISTING
    ): List<ManualPitcherLine> {
        return when (policy) {
            CsvDuplicateMergePolicy.SKIP_EXISTING -> {
                val existingIds = existing.map { it.playerId }.toSet()
                existing + incoming.filter { it.playerId !in existingIds }
            }
            CsvDuplicateMergePolicy.SUM -> aggregateDuplicatePitcherLines(existing + incoming)
            CsvDuplicateMergePolicy.OVERWRITE -> {
                val incomingIds = incoming.map { it.playerId }.toSet()
                existing.filter { it.playerId !in incomingIds } + incoming
            }
        }
    }
}
