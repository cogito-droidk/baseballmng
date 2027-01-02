package com.example.baseballscoresheet.ui.stats

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameDataStore
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.GameSubstitution
import com.example.baseballscoresheet.data.JsonFileStore
import com.example.baseballscoresheet.data.ManualBatterLine
import com.example.baseballscoresheet.data.ManualGameStats
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.StatsCalculator
import com.example.baseballscoresheet.data.StatsFilterConfig
import com.example.baseballscoresheet.data.StatsPeriodFilter
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamGrowthQuestCalculator
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * 横断シナリオ統合テスト:
 * 1. 通常スコア試合 × 手入力試合（ManualGameEntry）× 通算 CSV 取込（CsvStatsImport）混在時の集計・大会ボード整合性
 * 2. 試合完了後の再編集・試合削除時の孤児 GameLineup / PitchRecord / GameSubstitution 不残留
 */
class GameAndTournamentWalkthroughTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun refCalendar(year: Int, month1Based: Int, day: Int): Calendar =
        Calendar.getInstance().apply {
            clear()
            set(year, month1Based - 1, day, 12, 0, 0)
        }

    @Test
    fun mixedScoredManualAndCsvGames_aggregateConsistentlyWithoutDoubleCountOrLeak() {
        val myTeam = Team(1L, "桜ヶ丘", "桜", isMyTeam = true)
        val oppA = Team(2L, "東小クラブ", "東")
        val oppB = Team(3L, "西小ベアーズ", "西")
        val teams = listOf(myTeam, oppA, oppB)
        val p1 = Player(10L, 1L, "佐藤", "さとう", 1, "右投右打", "投手", "6年")
        val players = listOf(p1)

        // 1) 通常スコア試合: 自チーム 5 - 3 東小クラブ（勝ち）
        val scoredGame = Game(
            id = 1L,
            date = "2026-05-01",
            homeTeamId = myTeam.id,
            visitorTeamId = oppA.id,
            location = "市民球場",
            memo = "",
            tournamentName = "春季リーグ",
            isFinished = true
        )
        val scoredRecords = listOf(
            PitchRecord(
                id = 1L,
                gameId = 1L,
                inning = 1,
                isTop = true,
                batterId = 999L,
                pitcherId = p1.id,
                pitchNumberInAtBat = 1,
                pitchResult = "インプレイ",
                playResultType = "安打",
                playResultDetail = "本塁打",
                runnerStatusBefore = "000",
                runnerStatusAfter = "000",
                runsScored = 3
            ),
            PitchRecord(
                id = 2L,
                gameId = 1L,
                inning = 1,
                isTop = false,
                batterId = p1.id,
                pitcherId = 888L,
                pitchNumberInAtBat = 1,
                pitchResult = "インプレイ",
                playResultType = "安打",
                playResultDetail = "単打",
                runnerStatusBefore = "000",
                runnerStatusAfter = "100",
                runsScored = 5
            )
        )

        // 2) 手入力単一試合: 自チーム 2 - 4 西小ベアーズ（負け）
        val manualGame = Game(
            id = 2L,
            date = "2026-05-08",
            homeTeamId = oppB.id,
            visitorTeamId = myTeam.id,
            location = "西小グラウンド",
            memo = "",
            tournamentName = "春季リーグ",
            isFinished = true,
            manualStats = ManualGameStats(
                myTeamScore = 2,
                opponentScore = 4,
                sourceLabel = "manual",
                gameCountOverride = 1,
                batterLines = listOf(ManualBatterLine(playerId = p1.id, gamesPlayed = 1, pa = 3, doubles = 1))
            )
        )

        // 3) CSV 通算取込: 3試合分（2勝1敗）、単一試合ではないため大会ボード同期候補からは除外される
        val csvCumulativeGame = Game(
            id = 3L,
            date = "2026-05-15",
            homeTeamId = myTeam.id,
            visitorTeamId = oppA.id,
            location = "取込",
            memo = "",
            tournamentName = "春季リーグ",
            isFinished = true,
            manualStats = ManualGameStats(
                myTeamScore = 10,
                opponentScore = 6,
                sourceLabel = "csv_import",
                gameCountOverride = 3,
                winsOverride = 2,
                lossesOverride = 1,
                drawsOverride = 0,
                batterLines = listOf(ManualBatterLine(playerId = p1.id, gamesPlayed = 3, pa = 9, singles = 3))
            )
        )

        val games = listOf(scoredGame, manualGame, csvCumulativeGame)
        val filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)

        // StatsCalculator: 1 + 1 + 3 = 5試合、勝敗 3勝2敗、佐藤は計 5安打（単打1+二塁打1+単打3）
        val stats = StatsCalculator.calculate(
            teams = teams,
            players = players,
            games = games,
            pitchRecords = scoredRecords,
            filter = filter,
            referenceDate = refCalendar(2026, 6, 1)
        )
        assertEquals(5, stats.record.games)
        assertEquals(3, stats.record.wins)
        assertEquals(2, stats.record.losses)
        assertEquals(0, stats.record.draws)
        val p1Stats = stats.batters.firstOrNull { it.playerId == p1.id }
        assertNotNull(p1Stats)
        assertEquals(5, p1Stats?.hits)

        // TeamGrowthQuestCalculator: クラッシュせず5試合分の成長サマリーを算出
        val growth = TeamGrowthQuestCalculator.calculate(
            teams = teams,
            players = players,
            games = games,
            pitchRecords = scoredRecords,
            filter = filter,
            snapshot = stats,
            referenceDate = refCalendar(2026, 6, 1)
        )
        assertTrue(growth.quests.isNotEmpty())
        assertTrue(growth.growthTimeline.isNotEmpty())

        // TournamentBoardHelpers.buildGameCandidates: 通算 CSV 試合（gameCountOverride != 1）を除外し、通常・手入力単一試合のみ候補化
        val candidates = TournamentBoardHelpers.buildGameCandidates(
            games = games,
            teams = teams,
            pitchRecords = scoredRecords,
            myTeamId = myTeam.id
        )
        assertEquals(setOf(1L, 2L), candidates.map { it.gameId }.toSet())

        // LeagueStandingCalculator: 1タップ自動同期で二重計上・勝敗ズレがないこと
        val myBoardTeam = BoardTeam(id = "my", name = myTeam.name, shortName = myTeam.abbreviation, isMyTeam = true, linkedTeamId = myTeam.id)
        val boardTeams = buildAssembledBoardTeams(
            myBoardTeam = myBoardTeam,
            opponentTeams = listOf(oppA, oppB),
            selectedMasterOpponentIds = listOf(oppA.id, oppB.id),
            manualTeams = emptyList(),
            shortNameOverrides = emptyMap(),
            teamOrderIds = listOf("my", "opp_${oppA.id}", "opp_${oppB.id}")
        )
        val leagueBoard = buildBoardToSave(
            initialBoard = null,
            tournamentName = "春季リーグ",
            title = "春季リーグ",
            boardType = TournamentBoardType.LEAGUE,
            pointRule = PointRule.WIN3_DRAW1_LOSS0,
            bracketSize = 4,
            assembledTeams = boardTeams,
            shortNameOverrides = emptyMap(),
            seedTeamIds = emptyList(),
            selectedSeasonId = null
        )
        val (syncedLeague, syncedCount) = LeagueStandingCalculator.syncAllMatchingGames(leagueBoard, candidates)
        assertEquals(2, syncedCount)
        val myRow = LeagueStandingCalculator.calculateStandings(syncedLeague).first { it.team.isMyTeam }
        assertEquals(2, myRow.played)
        assertEquals(1, myRow.wins)
        assertEquals(1, myRow.losses)
        assertEquals(7, myRow.runsFor)
        assertEquals(7, myRow.runsAgainst)

        // 再同期しても二重計上されない（変更0件）
        val (_, reSyncCount) = LeagueStandingCalculator.syncAllMatchingGames(syncedLeague, candidates)
        assertEquals(0, reSyncCount)
    }

    @Test
    fun deleteGame_removesLineupsPitchRecordsAndSubstitutionsWithoutOrphans() = runBlocking {
        val dir = tempFolder.newFolder("delete_game_cascade")
        val jsonStore = JsonFileStore(dir)
        val gameStore = GameDataStore(jsonStore, Dispatchers.Unconfined)
        val p1 = Player(10L, 1L, "佐藤", "さとう", 1, "右投右打", "投手", "6年")

        val game1 = Game(1L, "2026-05-01", 1L, 2L, "球場A", "", isFinished = true)
        val game2 = Game(2L, "2026-05-08", 1L, 3L, "球場B", "", isFinished = true)
        gameStore.insertGame(game1) { null }
        gameStore.insertGame(game2) { null }

        gameStore.insertLineups(
            lineups = listOf(GameLineup(game1.id, p1.id, 1L, 1, "ピッチャー", true, uniformNumber = 1)),
            players = { listOf(p1) },
            seasonPlayers = { emptyList() }
        )
        gameStore.insertLineups(
            lineups = listOf(GameLineup(game2.id, p1.id, 1L, 2, "キャッチャー", true, uniformNumber = 1)),
            players = { listOf(p1) },
            seasonPlayers = { emptyList() }
        )
        gameStore.insertPitchRecord(
            PitchRecord(
                id = 101L,
                gameId = game1.id,
                inning = 1,
                isTop = false,
                batterId = p1.id,
                pitcherId = 99L,
                pitchNumberInAtBat = 1,
                pitchResult = "インプレイ",
                playResultType = "安打",
                playResultDetail = "単打",
                runnerStatusBefore = "000",
                runnerStatusAfter = "100",
                runsScored = 1
            )
        )
        gameStore.insertSubstitution(
            GameSubstitution(
                id = 201L,
                gameId = game1.id,
                inning = 2,
                isTop = false,
                teamId = 1L,
                battingOrder = 1,
                outPlayerId = p1.id,
                inPlayerId = 11L,
                type = "代打"
            )
        )

        gameStore.deleteGame(game1.id)

        assertFalse(gameStore.games.value.any { it.id == game1.id })
        assertTrue(gameStore.gameLineups.value.none { it.gameId == game1.id })
        assertTrue(gameStore.pitchRecords.value.none { it.gameId == game1.id })
        assertTrue(gameStore.substitutions.value.none { it.gameId == game1.id })

        // 他試合のデータは維持される
        assertTrue(gameStore.games.value.any { it.id == game2.id })
        assertEquals(1, gameStore.gameLineups.value.count { it.gameId == game2.id })
    }
}
