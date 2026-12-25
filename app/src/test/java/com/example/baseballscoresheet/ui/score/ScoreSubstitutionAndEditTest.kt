package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.GameSubstitution
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.ui.detail.PitchRecordEditHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoreSubstitutionAndEditTest {

    private val visitorTeam = Team(id = 1L, name = "先攻チーム", abbreviation = "先攻", isMyTeam = false)
    private val homeTeam = Team(id = 2L, name = "後攻チーム", abbreviation = "後攻", isMyTeam = true)

    private fun createGame(): Game = Game(
        id = 100L,
        date = "2026-12-07",
        location = "テスト球場",
        homeTeamId = homeTeam.id,
        visitorTeamId = visitorTeam.id,
        memo = ""
    )

    private fun createPlayers(teamId: Long, count: Int, idOffset: Long, isTemporary: Boolean = false): List<Player> {
        val positions = listOf("ピッチャー", "キャッチャー", "ファースト", "セカンド", "サード", "ショート", "レフト", "センター", "ライト")
        return (1..count).map { i ->
            Player(
                id = idOffset + i,
                teamId = teamId,
                name = "選手${idOffset + i}",
                kana = "",
                defaultUniformNumber = i,
                throwBat = "右投右打",
                defaultPosition = positions.getOrElse(i - 1) { "控え" },
                isTemporary = isTemporary
            )
        }
    }

    private fun createLineups(gameId: Long, teamId: Long, players: List<Player>): List<GameLineup> {
        val positions = listOf("ピッチャー", "キャッチャー", "ファースト", "セカンド", "サード", "ショート", "レフト", "センター", "ライト")
        return players.mapIndexed { idx, p ->
            if (idx < 9) {
                GameLineup(gameId, p.id, teamId, idx + 1, positions[idx], isStarter = true)
            } else {
                GameLineup(gameId, p.id, teamId, 0, "控え", isStarter = false)
            }
        }
    }

    @Test
    fun pinchHitter_isAppendedBelowStarterInScoreSheet() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 10, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val starter1 = vPlayers[0]
        val pinchHitter = vPlayers[9]
        val pitcher = hPlayers[0]

        // 1番先発が1回に単打、その後代打に交代した後の現在ラインナップ
        val updatedLineups = createLineups(game.id, visitorTeam.id, vPlayers).map { l ->
            when (l.playerId) {
                starter1.id -> l.copy(battingOrder = 0, position = "控え", isStarter = false)
                pinchHitter.id -> l.copy(battingOrder = 1, position = "ファースト", isStarter = false)
                else -> l
            }
        } + createLineups(game.id, homeTeam.id, hPlayers)

        val records = listOf(
            PitchRecord(
                id = 1L,
                gameId = game.id,
                inning = 1,
                isTop = true,
                batterId = starter1.id,
                pitcherId = pitcher.id,
                pitchNumberInAtBat = 1,
                pitchResult = "インプレイ",
                playResultType = "安打",
                playResultDetail = "単打",
                outsBefore = 0,
                runnerStatusBefore = "000",
                runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT,
                battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(starter1.id, 0, 1))
            ),
            PitchRecord(
                id = 2L,
                gameId = game.id,
                inning = 3,
                isTop = true,
                batterId = starter1.id,
                pitcherId = pitcher.id,
                pitchNumberInAtBat = 0,
                pitchResult = "選手交代",
                playResultType = "その他",
                playResultDetail = "代打",
                outsBefore = 0,
                runnerStatusBefore = "000",
                runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_SUBSTITUTION,
                battingOrder = 1,
                isPitchCounted = false,
                subNewPlayerId = pinchHitter.id
            )
        )

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true,
            game = game,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            lineups = updatedLineups,
            allPlayers = vPlayers + hPlayers,
            pitchRecords = records
        )

        val row1Players = sheet.rows.first { it.battingOrder == 1 }.players
        assertEquals(2, row1Players.size)
        assertEquals(starter1.id, row1Players[0].playerId) // 先発が上
        assertEquals(pinchHitter.id, row1Players[1].playerId) // 代打が下
    }

    @Test
    fun currentInningBatterCount_incrementsAndResetsOnInningChange() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcher = hPlayers[0]

        val r1 = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[0].id, pitcherId = pitcher.id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            outsBefore = 0, runnerStatusBefore = "000", runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 1))
        )
        val r2 = PitchRecord(
            id = 2L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[1].id, pitcherId = pitcher.id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
            outsBefore = 0, runnerStatusBefore = "100", runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
            runnerMovements = listOf(
                RunnerMovement(vPlayers[0].id, 1, 1),
                RunnerMovement(vPlayers[1].id, 0, 0, isOut = true, outCount = 1)
            )
        )
        val change = PitchRecord(
            id = 3L, gameId = game.id, inning = 1, isTop = false,
            batterId = vPlayers[2].id, pitcherId = pitcher.id, pitchNumberInAtBat = 0,
            pitchResult = "チェンジ", playResultType = "その他", playResultDetail = "攻守交代",
            outsBefore = 1, runnerStatusBefore = "000", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_INNING_CHANGE, isPitchCounted = false
        )

        val liveAfter2 = GameStateReducer.reduceGameState(game, lineups, listOf(r1, r2))
        assertEquals(3, liveAfter2.currentInningBatterCount)

        val liveAfterChange = GameStateReducer.reduceGameState(game, lineups, listOf(r1, r2, change))
        assertEquals(1, liveAfterChange.currentInningBatterCount)
    }

    @Test
    fun benchCandidates_excludesActiveAndOtherGameTempPlayers_andMarksReentryEligible() {
        val game = createGame()
        val starters = createPlayers(visitorTeam.id, 9, 1000L, isTemporary = true)
        val benchInGame = Player(id = 1099L, teamId = visitorTeam.id, name = "試合控え", kana = "", defaultUniformNumber = 10, throwBat = "右投右打", isTemporary = true)
        val staleTempFromOtherGame = Player(id = 9999L, teamId = visitorTeam.id, name = "過去試合の仮選手", kana = "", defaultUniformNumber = 99, throwBat = "右投右打", isTemporary = true)

        // 1番先発が交代して控えに下がり、benchInGame が1番へ入った状態
        val lineups = createLineups(game.id, visitorTeam.id, starters).map { l ->
            if (l.playerId == starters[0].id) l.copy(battingOrder = 0, position = "控え", isStarter = false) else l
        } + GameLineup(game.id, benchInGame.id, visitorTeam.id, 1, "ピッチャー", isStarter = false)

        val subs = listOf(
            GameSubstitution(
                id = 1L, gameId = game.id, inning = 2, isTop = true, teamId = visitorTeam.id,
                battingOrder = 1, outPlayerId = starters[0].id, inPlayerId = benchInGame.id,
                type = "代打", oldPosition = "ピッチャー", newPosition = "ピッチャー"
            )
        )

        val state = ScoreEntryUiState(
            isLoading = false,
            game = game,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            allPlayers = starters + benchInGame + staleTempFromOtherGame,
            lineups = lineups,
            substitutions = subs
        )

        val candidates = state.benchCandidatesForTeam(visitorTeam.id)
        // 現在出場中の8人＋benchInGame と 他試合の仮選手は除外され、交代済みの starters[0] のみ「交代済」ラベルで残る
        assertEquals(1, candidates.size)
        assertEquals(starters[0].id, candidates[0].first.id)
        assertEquals("交代済", candidates[0].second)

        // includeReentry = false の場合は交代済みの starters[0] も除外され、控えのみに絞られる
        val withoutReentry = state.benchCandidatesForTeam(visitorTeam.id, includeReentry = false)
        assertEquals(0, withoutReentry.size)
    }

    @Test
    fun pitcherCandidates_excludesSubbedOutBenchWhenReentryDisabled_butKeepsActiveFielders() {
        val game = createGame()
        val starters = createPlayers(visitorTeam.id, 9, 1000L, isTemporary = false)
        val unusedBench = Player(id = 1098L, teamId = visitorTeam.id, name = "未出場控え", kana = "", defaultUniformNumber = 11, throwBat = "右投右打")
        val subbedInBench = Player(id = 1099L, teamId = visitorTeam.id, name = "途中出場", kana = "", defaultUniformNumber = 10, throwBat = "右投右打")

        // starters[0]（先発投手）→ 代わりに subbedInBench が1番ピッチャーに入り、starters[1] は控えへ下がった想定
        val lineups = createLineups(game.id, visitorTeam.id, starters).map { l ->
            when (l.playerId) {
                starters[0].id -> l.copy(battingOrder = 0, position = "控え", isStarter = false)
                starters[1].id -> l.copy(battingOrder = 0, position = "控え", isStarter = false)
                else -> l
            }
        } + GameLineup(game.id, subbedInBench.id, visitorTeam.id, 1, "ピッチャー", isStarter = false) +
            GameLineup(game.id, unusedBench.id, visitorTeam.id, 0, "控え", isStarter = false)

        val subs = listOf(
            GameSubstitution(
                id = 1L, gameId = game.id, inning = 2, isTop = true, teamId = visitorTeam.id,
                battingOrder = 1, outPlayerId = starters[1].id, inPlayerId = subbedInBench.id,
                type = "代打", oldPosition = "キャッチャー", newPosition = "ピッチャー"
            )
        )

        val state = ScoreEntryUiState(
            isLoading = false,
            game = game,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            allPlayers = starters + unusedBench + subbedInBench,
            lineups = lineups,
            substitutions = subs
        )

        val withReentry = state.pitcherCandidatesForTeam(visitorTeam.id, includeReentry = true)
        assertTrue(withReentry.any { it.first.id == starters[1].id && it.second == "交代済" })
        assertTrue(withReentry.any { it.first.id == unusedBench.id && it.second == "控え" })

        val withoutReentry = state.pitcherCandidatesForTeam(visitorTeam.id, includeReentry = false)
        assertFalse(withoutReentry.any { it.first.id == starters[1].id })
        assertTrue(withoutReentry.any { it.first.id == unusedBench.id && it.second == "控え" })
        assertTrue(withoutReentry.any { it.first.id == starters[2].id })
    }

    @Test
    fun applyPlayRecordEdit_canChangeHitToErrorAndBack() {
        val hitRecord = PitchRecord(
            id = 10L, gameId = 100L, inning = 1, isTop = true,
            batterId = 1001L, pitcherId = 2001L, pitchNumberInAtBat = 2,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            fielderInvolved = 6, outsBefore = 0,
            runnerStatusBefore = "000", runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            isEarnedRun = true
        )

        val toError = applyPlayRecordEdit(
            record = hitRecord,
            selectedFielders = listOf(6),
            memo = "記録訂正：遊撃失策",
            isPending = false,
            newPlayResultDetail = "エラー"
        )
        assertEquals("エラー", toError.playResultType)
        assertEquals("エラー", toError.playResultDetail)
        assertEquals(6, toError.errorFielder)
        assertFalse(toError.isEarnedRun)

        val backToHit = applyPlayRecordEdit(
            record = toError,
            selectedFielders = listOf(6),
            memo = "",
            isPending = false,
            newPlayResultDetail = "単打"
        )
        assertEquals("安打", backToHit.playResultType)
        assertEquals("単打", backToHit.playResultDetail)
        assertNull(backToHit.errorFielder)
        assertTrue(backToHit.isEarnedRun)
    }

    @Test
    fun scoreStatsUtils_excludesSubstitutionFromPlateAppearanceAndFormatsBadge() {
        val subRecord = PitchRecord(
            id = 20L, gameId = 100L, inning = 2, isTop = true,
            batterId = 1001L, pitcherId = 2001L, pitchNumberInAtBat = 0,
            pitchResult = "選手交代", playResultType = "その他", playResultDetail = "代打",
            outsBefore = 0, runnerStatusBefore = "000", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_SUBSTITUTION, battingOrder = 1,
            isPitchCounted = false, subNewPlayerId = 1010L
        )
        assertFalse(ScoreStatsUtils.isPlateAppearanceRecord(subRecord))
        assertEquals("代打", ScoreStatsUtils.formatPlayLogBadge(subRecord)?.label)
    }

    @Test
    fun defenseSubstitution_populatesDefenseChangeLabelWithAndWithoutPitcherChange() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 11, 2000L).map { p ->
            when (p.id) {
                2010L -> p.copy(name = "佐藤 健太")
                2008L -> p.copy(name = "鈴木 一郎")
                else -> p
            }
        }
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) +
            createLineups(game.id, homeTeam.id, hPlayers)

        val starterPitcher = hPlayers[0]
        val reliefPitcher = hPlayers[10]
        val newLeftFielder = hPlayers[9] // id=2010L

        val records = listOf(
            // 1番：先発投手に対して単打
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = starterPitcher.id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                outsBefore = 0, runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 1))
            ),
            // 守備交代：レフトへ佐藤（PositionEditScreen経由を想定し isTop=true で記録されたケース）
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = hPlayers[6].id, pitcherId = reliefPitcher.id, pitchNumberInAtBat = 0,
                pitchResult = "選手交代", playResultType = "その他", playResultDetail = "守備交代",
                outsBefore = 0, runnerStatusBefore = "100", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_SUBSTITUTION, battingOrder = 7,
                isPitchCounted = false, subNewPlayerId = newLeftFielder.id, memo = "左→左"
            ),
            // 投手交代
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = true,
                batterId = starterPitcher.id, pitcherId = reliefPitcher.id, pitchNumberInAtBat = 0,
                pitchResult = "選手交代", playResultType = "その他", playResultDetail = "投手交代",
                outsBefore = 0, runnerStatusBefore = "100", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_SUBSTITUTION, battingOrder = 1,
                isPitchCounted = false, subNewPlayerId = reliefPitcher.id
            ),
            // 2番：交代後の打席（守備交代＋投手交代の双方が付く）
            PitchRecord(
                id = 4L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = reliefPitcher.id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
                outsBefore = 0, runnerStatusBefore = "100", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
                runnerMovements = listOf(RunnerMovement(vPlayers[1].id, 0, 0, isOut = true, outCount = 1))
            ),
            // 守備位置変更のみ（守備変更：8→9）
            PitchRecord(
                id = 5L, gameId = game.id, inning = 1, isTop = true,
                batterId = hPlayers[7].id, pitcherId = reliefPitcher.id, pitchNumberInAtBat = 0,
                pitchResult = "選手交代", playResultType = "その他", playResultDetail = "守備変更",
                outsBefore = 1, runnerStatusBefore = "100", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_SUBSTITUTION, battingOrder = 8,
                isPitchCounted = false, subNewPlayerId = hPlayers[7].id, memo = "中→右"
            ),
            // 3番：守備変更のみが付く
            PitchRecord(
                id = 6L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[2].id, pitcherId = reliefPitcher.id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "フライ",
                outsBefore = 1, runnerStatusBefore = "100", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 3,
                runnerMovements = listOf(RunnerMovement(vPlayers[2].id, 0, 0, isOut = true, outCount = 2))
            )
        )

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true,
            game = game,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            lineups = lineups,
            allPlayers = vPlayers + hPlayers,
            pitchRecords = records
        )

        val cell2 = sheet.cells[Pair(0, 2)]!!
        assertEquals("P #11", cell2.pitcherChangeLabel)
        assertEquals("7 佐藤", cell2.defenseChangeLabel)

        val cell3 = sheet.cells[Pair(0, 3)]!!
        assertNull(cell3.pitcherChangeLabel)
        assertEquals("9 鈴木", cell3.defenseChangeLabel)
    }

    @Test
    fun clockTimeHelpers_parseFormatEndAndRemainingMinutes() {
        assertEquals(9 * 60 + 30, ScoreStatsUtils.parseClockTimeToMinutes("09:30"))
        assertNull(ScoreStatsUtils.parseClockTimeToMinutes("25:00"))
        assertNull(ScoreStatsUtils.parseClockTimeToMinutes("invalid"))

        assertEquals("09:30", ScoreStatsUtils.formatClockTime(9 * 60 + 30))
        assertEquals("00:15", ScoreStatsUtils.formatClockTime(24 * 60 + 15))

        assertEquals("11:00", ScoreStatsUtils.calculateEndTime("09:30", 90))
        assertEquals("00:30", ScoreStatsUtils.calculateEndTime("23:30", 60))
        assertNull(ScoreStatsUtils.calculateEndTime("", 90))

        assertEquals(28, ScoreStatsUtils.calculateRemainingMinutes("11:00", 10 * 60 + 32))
        assertEquals(0, ScoreStatsUtils.calculateRemainingMinutes("11:00", 11 * 60 + 15))
    }

    @Test
    fun currentPitcherCounts_returnsBothVisitorAndHomePitcherCounts() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) +
            createLineups(game.id, homeTeam.id, hPlayers)

        val vPitcher = vPlayers[0]
        val hPitcher = hPlayers[0]
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = hPitcher.id, pitchNumberInAtBat = 1,
                pitchResult = "ボール", playResultType = "投球", outsBefore = 0,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_PITCH, isPitchCounted = true
            ),
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = hPitcher.id, pitchNumberInAtBat = 2,
                pitchResult = "ストライク", playResultType = "投球", outsBefore = 0,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_PITCH, isPitchCounted = true
            ),
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = false,
                batterId = hPlayers[0].id, pitcherId = vPitcher.id, pitchNumberInAtBat = 1,
                pitchResult = "ファウル", playResultType = "投球", outsBefore = 0,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_PITCH, isPitchCounted = true
            )
        )

        val live = GameStateReducer.reduceGameState(game, lineups, records)
        val state = ScoreEntryUiState(
            isLoading = false,
            game = game,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            allPlayers = vPlayers + hPlayers,
            lineups = lineups,
            pitchRecords = records,
            liveState = live
        )

        assertEquals(1, state.visitorCurrentPitcherCount)
        assertEquals(2, state.homeCurrentPitcherCount)
    }

    @Test
    fun resolveRunnerEventCauseCode_supportsChainedSecondaryError() {
        val stealPlusDoubleError = resolveRunnerEventCauseCode(
            eventName = "盗塁+送球エラー",
            errorFielder = 4,
            playSequence = null,
            isOut = false,
            secondaryErrorFielder = 8
        )
        assertEquals("S+E4+E8", stealPlusDoubleError)

        val throwErrorChain = resolveRunnerEventCauseCode(
            eventName = "送球エラー進塁",
            errorFielder = 2,
            playSequence = null,
            isOut = false,
            secondaryErrorFielder = 8
        )
        assertEquals("E2+E8", throwErrorChain)
    }

    @Test
    fun applyPlayRecordEdit_singleToGroundoutAndBack_syncsMovementsAndStatus() {
        val hitRecord = PitchRecord(
            id = 30L, gameId = 100L, inning = 2, isTop = true,
            batterId = 1001L, pitcherId = 2001L, pitchNumberInAtBat = 3,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            fielderInvolved = 6, outsBefore = 0,
            runnerStatusBefore = "010", runnerStatusAfter = "101",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            isEarnedRun = true,
            runnerMovements = listOf(
                RunnerMovement(playerId = 1001L, fromBase = 0, toBase = 1, isOut = false),
                RunnerMovement(playerId = 1002L, fromBase = 2, toBase = 3, isOut = false)
            )
        )

        val toGroundout = applyPlayRecordEdit(
            record = hitRecord,
            selectedFielders = listOf(6, 3),
            memo = "",
            isPending = false,
            newPlayResultDetail = "ゴロ"
        )
        assertEquals("アウト", toGroundout.playResultType)
        assertEquals(0, toGroundout.runnerMovements.first { it.fromBase == 0 }.toBase)
        assertTrue(toGroundout.runnerMovements.first { it.fromBase == 0 }.isOut)
        assertEquals("001", toGroundout.runnerStatusAfter)

        val backToSingle = applyPlayRecordEdit(
            record = toGroundout,
            selectedFielders = listOf(8),
            memo = "",
            isPending = false,
            newPlayResultDetail = "単打"
        )
        assertEquals("安打", backToSingle.playResultType)
        assertEquals(1, backToSingle.runnerMovements.first { it.fromBase == 0 }.toBase)
        assertFalse(backToSingle.runnerMovements.first { it.fromBase == 0 }.isOut)
        assertNull(backToSingle.runnerMovements.first { it.fromBase == 0 }.outCount)
        assertEquals("101", backToSingle.runnerStatusAfter)
    }

    @Test
    fun applyPlayRecordEdit_errorToSingle_clearsCauseAndErrorFielder_andPreservesHitPlusError() {
        val errorRecord = PitchRecord(
            id = 31L, gameId = 100L, inning = 3, isTop = true,
            batterId = 1001L, pitcherId = 2001L, pitchNumberInAtBat = 2,
            pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "エラー",
            fielderInvolved = 6, errorFielder = 6, outsBefore = 0,
            runnerStatusBefore = "000", runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            isEarnedRun = false,
            runnerMovements = listOf(
                RunnerMovement(playerId = 1001L, fromBase = 0, toBase = 1, isOut = false, cause = "E")
            )
        )
        val toSingle = applyPlayRecordEdit(
            record = errorRecord,
            selectedFielders = listOf(6),
            memo = "",
            isPending = false,
            newPlayResultDetail = "単打"
        )
        assertNull(toSingle.errorFielder)
        assertEquals("", toSingle.runnerMovements.first { it.fromBase == 0 }.cause)

        val hitPlusError = errorRecord.copy(
            playResultType = "安打",
            playResultDetail = "単打",
            errorFielder = 9,
            isEarnedRun = false,
            runnerMovements = listOf(
                RunnerMovement(playerId = 1001L, fromBase = 0, toBase = 1, isOut = false),
                RunnerMovement(playerId = 1002L, fromBase = 2, toBase = 4, isOut = false, scoredByError = true)
            )
        )
        val keptErrorFielder = applyPlayRecordEdit(
            record = hitPlusError,
            selectedFielders = listOf(8),
            memo = "訂正",
            isPending = false,
            newPlayResultDetail = "単打"
        )
        assertEquals(9, keptErrorFielder.errorFielder)
    }

    @Test
    fun buildPitcherSubstitutions_handlesFieldSwapAndReliefCorrectly() {
        val currentPitcher = GameLineup(gameId = 100L, playerId = 2001L, teamId = 2L, battingOrder = 1, position = "ピッチャー", isStarter = true)
        val shortstop = GameLineup(gameId = 100L, playerId = 2006L, teamId = 2L, battingOrder = 6, position = "ショート", isStarter = true)
        var seq = 1L

        val swapSubs = buildPitcherSubstitutions(
            gameId = 100L,
            inning = 4,
            isTop = true,
            defenseTeamId = 2L,
            currentPitcherLineup = currentPitcher,
            candidatePlayerId = shortstop.playerId,
            candidateLineup = shortstop,
            nextId = { seq++ }
        )
        assertEquals(2, swapSubs.size)
        assertEquals(1, swapSubs[0].battingOrder)
        assertEquals(currentPitcher.playerId, swapSubs[0].outPlayerId)
        assertEquals(currentPitcher.playerId, swapSubs[0].inPlayerId)
        assertEquals("守備交代", swapSubs[0].type)
        assertEquals("ピッチャー", swapSubs[0].oldPosition)
        assertEquals("ショート", swapSubs[0].newPosition)

        assertEquals(6, swapSubs[1].battingOrder)
        assertEquals(shortstop.playerId, swapSubs[1].outPlayerId)
        assertEquals(shortstop.playerId, swapSubs[1].inPlayerId)
        assertEquals("守備交代", swapSubs[1].type)
        assertEquals("ショート", swapSubs[1].oldPosition)
        assertEquals("ピッチャー", swapSubs[1].newPosition)

        val reliefSubs = buildPitcherSubstitutions(
            gameId = 100L,
            inning = 5,
            isTop = true,
            defenseTeamId = 2L,
            currentPitcherLineup = currentPitcher,
            candidatePlayerId = 2011L,
            candidateLineup = null,
            nextId = { seq++ }
        )
        assertEquals(1, reliefSubs.size)
        assertEquals(1, reliefSubs[0].battingOrder)
        assertEquals(currentPitcher.playerId, reliefSubs[0].outPlayerId)
        assertEquals(2011L, reliefSubs[0].inPlayerId)
        assertEquals("投手交代", reliefSubs[0].type)
        assertEquals("ピッチャー", reliefSubs[0].oldPosition)
        assertEquals("ピッチャー", reliefSubs[0].newPosition)
    }

    @Test
    fun applyPlayRecordEdit_walkToStrikeout_updatesPitchResultOutsRunnersAndStats() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) +
            createLineups(game.id, homeTeam.id, hPlayers)

        val walkWithForcedRunners = PitchRecord(
            id = 50L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[0].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 4,
            pitchResult = "ボール", playResultType = "四死球", playResultDetail = "四球",
            outsBefore = 0, outsRecorded = 0, runsScored = 1, rbi = 1,
            runnerStatusBefore = "111", runnerStatusAfter = "111",
            eventType = PitchRecord.EVENT_PITCH, battingOrder = 1,
            isEarnedRun = true,
            runnerMovements = listOf(
                RunnerMovement(playerId = vPlayers[0].id, fromBase = 0, toBase = 1, isOut = false),
                RunnerMovement(playerId = vPlayers[1].id, fromBase = 1, toBase = 2, isOut = false),
                RunnerMovement(playerId = vPlayers[2].id, fromBase = 2, toBase = 3, isOut = false),
                RunnerMovement(playerId = vPlayers[3].id, fromBase = 3, toBase = 4, isOut = false)
            )
        )
        val followUp = PitchRecord(
            id = 51L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[4].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "フライ",
            outsBefore = 0, outsRecorded = 1,
            runnerStatusBefore = "111", runnerStatusAfter = "111",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
            runnerMovements = listOf(
                RunnerMovement(playerId = vPlayers[4].id, fromBase = 0, toBase = 0, isOut = true, outCount = 1)
            )
        )

        val editedSwinging = applyPlayRecordEdit(
            record = walkWithForcedRunners,
            selectedFielders = listOf(2),
            memo = "四球から三振に訂正",
            isPending = false,
            newPlayResultDetail = "空振り三振"
        )
        assertEquals("ストライク", editedSwinging.pitchResult)
        assertEquals(PitchRecord.PITCH_SUB_SWING, editedSwinging.pitchSubType)
        assertEquals(1, editedSwinging.outsRecorded)
        assertEquals(0, editedSwinging.runsScored)
        assertEquals(0, editedSwinging.rbi)
        assertEquals("111", editedSwinging.runnerStatusAfter)
        assertEquals(3, editedSwinging.runnerMovements.first { it.fromBase == 3 }.toBase)

        val editedCalled = applyPlayRecordEdit(
            record = walkWithForcedRunners,
            selectedFielders = listOf(2),
            memo = "",
            isPending = false,
            newPlayResultDetail = "見逃し三振"
        )
        assertEquals("ストライク", editedCalled.pitchResult)
        assertEquals(PitchRecord.PITCH_SUB_CALLED, editedCalled.pitchSubType)

        val normalized = PitchRecordEditHelper.normalizeHalfInningAfterEdit(
            allRecords = listOf(editedSwinging, followUp),
            inning = 1,
            isTop = true,
            editedRecordId = editedSwinging.id
        )
        val updatedFollowUp = normalized.first { it.id == followUp.id }
        assertEquals(1, updatedFollowUp.outsBefore)

        val live = GameStateReducer.reduceGameState(game, lineups, listOf(editedSwinging))
        assertEquals(1, live.outs)
        assertEquals(0, live.visitorTeamStats.walks)
        assertEquals(1, live.visitorTeamStats.strikeouts)
        assertEquals(0, live.batterStatsMap[vPlayers[0].id]?.walks ?: 0)
        assertEquals(1, live.batterStatsMap[vPlayers[0].id]?.strikeouts ?: 0)
        assertEquals(0, live.pitcherStatsMap[hPlayers[0].id]?.walksAllowed ?: 0)
        assertEquals(1, live.pitcherStatsMap[hPlayers[0].id]?.strikeouts ?: 0)

        // レガシーの食い違い（pitchResult="ボール" だが detail="見逃し三振"）も applyCompletedAtBat にフォールバックする
        val mismatchedLegacy = editedCalled.copy(pitchResult = "ボール")
        val legacyLive = GameStateReducer.reduceGameState(game, lineups, listOf(mismatchedLegacy))
        assertEquals(1, legacyLive.outs)
        assertEquals(0, legacyLive.visitorTeamStats.walks)
        assertEquals(1, legacyLive.visitorTeamStats.strikeouts)
    }
}
