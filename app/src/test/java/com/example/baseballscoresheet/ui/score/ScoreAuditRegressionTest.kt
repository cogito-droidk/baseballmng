package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.data.ScorebookSymbols
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.ui.detail.PitchRecordEditHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 文字列分岐の表記揺れ・取りこぼしおよび境界値クラッシュ対策（H1〜H4, M3〜M8）のリグレッションテスト。
 */
class ScoreAuditRegressionTest {

    private val visitorTeam = Team(id = 1L, name = "ビジター", abbreviation = "ビ", isMyTeam = false)
    private val homeTeam = Team(id = 2L, name = "ホーム", abbreviation = "ホ", isMyTeam = true)
    private val game = Game(
        id = 800L,
        date = "2026-08-01",
        homeTeamId = homeTeam.id,
        visitorTeamId = visitorTeam.id,
        location = "市民球場",
        memo = "監査リグレッション",
        isFinished = false
    )

    private fun players(teamId: Long, offset: Long) = (1..9).map { i ->
        Player(id = offset + i, teamId = teamId, name = "選手${teamId}_$i", kana = "", defaultUniformNumber = i, throwBat = "右投右打")
    }

    private fun lineups(teamId: Long, list: List<Player>): List<GameLineup> {
        val pos = listOf("ピッチャー", "キャッチャー", "ファースト", "セカンド", "サード", "ショート", "レフト", "センター", "ライト")
        return list.mapIndexed { idx, p -> GameLineup(game.id, p.id, teamId, idx + 1, pos[idx], isStarter = true) }
    }

    private fun sampleRecord(
        id: Long = 1L,
        pitchResult: String = "インプレイ",
        playResultType: String? = null,
        playResultDetail: String? = null,
        eventType: String? = PitchRecord.EVENT_AT_BAT,
        isPitchCounted: Boolean = true,
        fielderInvolved: Int? = null,
        errorFielder: Int? = null
    ) = PitchRecord(
        id = id,
        gameId = game.id,
        inning = 1,
        isTop = true,
        batterId = 1001L,
        pitcherId = 2001L,
        pitchNumberInAtBat = 1,
        pitchResult = pitchResult,
        playResultType = playResultType,
        playResultDetail = playResultDetail,
        fielderInvolved = fielderInvolved,
        runnerStatusBefore = "000",
        runnerStatusAfter = "000",
        eventType = eventType,
        isPitchCounted = isPitchCounted,
        errorFielder = errorFielder
    )

    // H1: hasRunners は解決済み Player? に基づくため、IDのみ残存（削除済み・未設定選手）では false になる
    @Test
    fun h1_hasRunners_isFalseWhenRunnerPlayersAreUnresolved() {
        val uiState = ScoreEntryUiState(
            liveState = LiveGameState(runner1 = 9999L),
            runner1Player = null,
            runner2Player = null,
            runner3Player = null
        )
        assertFalse(uiState.hasRunners)

        val resolved = uiState.copy(
            runner1Player = Player(9999L, 1L, "走者1", "", 1, "右投右打")
        )
        assertTrue(resolved.hasRunners)
    }

    // H2: 盗塁+送球エラーの原因コード（連続エラー含む）とログバッジ
    @Test
    fun h2_stealPlusError_generatesErrorCauseCodeAndBadge() {
        val code1 = resolveRunnerEventCauseCode(
            eventName = "盗塁+送球エラー",
            errorFielder = 2,
            playSequence = null,
            isOut = false,
            symbols = ScorebookSymbols()
        )
        assertEquals("S+E2", code1)

        val code2 = resolveRunnerEventCauseCode(
            eventName = "盗塁+送球エラー",
            errorFielder = 2,
            playSequence = null,
            isOut = false,
            symbols = ScorebookSymbols(),
            secondaryErrorFielder = 8
        )
        assertEquals("S+E2+E8", code2)

        val rec = sampleRecord(
            pitchResult = "走塁イベント",
            playResultType = "その他",
            playResultDetail = "盗塁+送球エラー",
            eventType = PitchRecord.EVENT_RUNNER,
            errorFielder = 2
        )
        assertEquals(AtBatBadge("盗+失", AtBatBadgeCategory.OTHER), ScoreStatsUtils.formatPlayLogBadge(rec))
    }

    // H3: 申告敬遠が ScoreStatsUtils の strikes / balls に誤加算されないこと
    @Test
    fun h3_intentionalWalk_doesNotIncrementStrikesOrBallsInScoreStatsUtils() {
        val ibb = sampleRecord(
            id = 1L,
            pitchResult = "ボール",
            playResultType = "四死球",
            playResultDetail = "申告敬遠",
            eventType = PitchRecord.EVENT_AT_BAT,
            isPitchCounted = true
        )
        val ibbLegacyInPlay = sampleRecord(
            id = 2L,
            pitchResult = "インプレイ",
            playResultType = "四死球",
            playResultDetail = "申告敬遠",
            eventType = PitchRecord.EVENT_AT_BAT,
            isPitchCounted = false
        )
        val hbp = sampleRecord(
            id = 3L,
            pitchResult = "ボール",
            playResultType = "四死球",
            playResultDetail = "死球",
            eventType = PitchRecord.EVENT_AT_BAT,
            isPitchCounted = true
        )

        val stats = ScoreStatsUtils.calculatePitcherStats(listOf(ibb, ibbLegacyInPlay, hbp), pitcherId = 2001L)
        assertEquals(1, stats.totalPitches)
        assertEquals(0, stats.strikes)
        assertEquals(1, stats.balls)
        assertEquals(2, stats.walksAllowed)
        assertEquals(1, stats.hbpAllowed)
        assertEquals(3, stats.walksAndHbpAllowed)
    }

    // H4: 事後編集選択肢から括弧なし「振り逃げ」が排除され、かつ既存データの後方互換が保たれること
    @Test
    fun h4_uncaughtThirdStrikeLegacyWording_removedFromEditOptionsAndSupportedForCompatibility() {
        assertFalse(PitchRecordEditHelper.editableResultDetails.any { it.first == "振り逃げ" })
        assertTrue(PitchRecordEditHelper.editableResultDetails.any { it.first == "振り逃げ(セーフ)" })
        assertTrue(PitchRecordEditHelper.editableResultDetails.any { it.first == "振り逃げ(アウト)" })

        val legacyRec = sampleRecord(
            id = 10L,
            pitchResult = "ストライク",
            playResultType = "その他",
            playResultDetail = "振り逃げ",
            eventType = PitchRecord.EVENT_AT_BAT
        ).copy(
            battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(1001L, 0, 1))
        )
        assertTrue(PlayClassification.isStrikeout(legacyRec))
        assertEquals(AtBatBadge("振逃", AtBatBadgeCategory.OTHER), ScoreStatsUtils.formatAtBatBadge(legacyRec))

        val v = players(visitorTeam.id, 1000L)
        val h = players(homeTeam.id, 2000L)
        val l = lineups(visitorTeam.id, v) + lineups(homeTeam.id, h)
        val live = GameStateReducer.reduceGameState(game, l, listOf(legacyRec))
        assertEquals(1, live.batterStatsMap[1001L]?.strikeouts)
        assertEquals(1, live.pitcherStatsMap[2001L]?.strikeouts)

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = l, allPlayers = v + h, pitchRecords = listOf(legacyRec)
        )
        val cell = sheet.cells[0 to 1]!!
        assertEquals("${ScorebookSymbols().droppedThirdStrike}'", cell.dest1Cause)
    }

    // M3: formatPlayLogBadge で走塁イベント7種が「進塁」に落ちず正しいカテゴリ・ラベルを返すこと
    @Test
    fun m3_formatPlayLogBadge_classifiesAllRunnerOutAndErrorEventsAccurately() {
        fun runnerBadge(detail: String) = ScoreStatsUtils.formatPlayLogBadge(
            sampleRecord(
                pitchResult = "走塁イベント",
                playResultType = "その他",
                playResultDetail = detail,
                eventType = PitchRecord.EVENT_RUNNER
            )
        )

        assertEquals(AtBatBadge("走死", AtBatBadgeCategory.OUT), runnerBadge("オーバーラン死"))
        assertEquals(AtBatBadge("離塁", AtBatBadgeCategory.OUT), runnerBadge("離塁アウト"))
        assertEquals(AtBatBadge("守妨", AtBatBadgeCategory.OUT), runnerBadge("守備妨害"))
        assertEquals(AtBatBadge("牽失", AtBatBadgeCategory.OTHER), runnerBadge("けん制悪送球"))
        assertEquals(AtBatBadge("送失", AtBatBadgeCategory.OTHER), runnerBadge("送球エラー進塁"))
        assertEquals(AtBatBadge("挟失", AtBatBadgeCategory.OTHER), runnerBadge("挟殺エラー"))
        assertEquals(AtBatBadge("走妨", AtBatBadgeCategory.OTHER), runnerBadge("走塁妨害"))
    }

    // M4: formatAtBatBadge / resolveMatrixCellCategory の 守備妨害・走塁妨害・送りバント対応
    @Test
    fun m4_atBatBadgeAndMatrixCategory_handleInterferenceAndLegacySacBunt() {
        val defInt = sampleRecord(playResultType = "アウト", playResultDetail = "守備妨害")
        val runObs = sampleRecord(playResultType = "その他", playResultDetail = "走塁妨害")
        val sacBunt = sampleRecord(playResultType = "アウト", playResultDetail = "送りバント", fielderInvolved = 1)

        assertEquals(AtBatBadge("守妨", AtBatBadgeCategory.OUT), ScoreStatsUtils.formatAtBatBadge(defInt))
        assertEquals(AtBatBadge("走妨", AtBatBadgeCategory.WALK), ScoreStatsUtils.formatAtBatBadge(runObs))
        assertEquals(AtBatBadge("投犠バ", AtBatBadgeCategory.WALK), ScoreStatsUtils.formatAtBatBadge(sacBunt))

        assertEquals(AtBatBadgeCategory.OUT, resolveMatrixCellCategory(defInt))
        assertEquals(AtBatBadgeCategory.WALK, resolveMatrixCellCategory(runObs))
        assertEquals(AtBatBadgeCategory.WALK, resolveMatrixCellCategory(sacBunt))
    }

    // M6: 離塁アウトの原因コードが AP で統一されること
    @Test
    fun m6_leftBaseEarlyOut_usesApCauseCode() {
        assertEquals("AP", resolveRunnerEventCauseCode("離塁アウト", null, null, isOut = true))
        assertEquals("AP 1-3", resolveRunnerEventCauseCode("離塁アウト", null, "1-3", isOut = true))
    }

    // M7: レガシー走塁イベントで未定義系が盗塁 "S" に誤フォールバックしないこと
    @Test
    fun m7_legacyRunnerEvents_doNotFallbackToStolenBase() {
        val v = players(visitorTeam.id, 1000L)
        val h = players(homeTeam.id, 2000L)
        val l = lineups(visitorTeam.id, v) + lineups(homeTeam.id, h)

        val hit = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = v[0].id, pitcherId = h[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            fielderInvolved = 8, runnerStatusBefore = "000", runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(v[0].id, 0, 1))
        )
        val throwErrAdvance = PitchRecord(
            id = 2L, gameId = game.id, inning = 1, isTop = true,
            batterId = v[1].id, pitcherId = h[0].id, pitchNumberInAtBat = 0,
            pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "送球エラー進塁",
            runnerStatusBefore = "100", runnerStatusAfter = "010",
            eventType = PitchRecord.EVENT_RUNNER, battingOrder = 2,
            runnerMovements = emptyList(), isPitchCounted = false, errorFielder = 6
        )

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = l, allPlayers = v + h, pitchRecords = listOf(hit, throwErrAdvance)
        )
        val cell = sheet.cells[0 to 1]!!
        assertNotEquals("(2)S", cell.dest2Cause)
        assertEquals("(2)E", cell.dest2Cause)
    }

    // M8: 野手→投手への守備変更時に defenseChangeLabel と pitcherChangeLabel が二重表示されないこと
    @Test
    fun m8_fielderToPitcherChange_doesNotDuplicateDefenseChangeLabel() {
        val v = players(visitorTeam.id, 1000L)
        val h = players(homeTeam.id, 2000L)
        val l = lineups(visitorTeam.id, v) + lineups(homeTeam.id, h)

        val atBat1 = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = v[0].id, pitcherId = h[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
            fielderInvolved = 6, runnerStatusBefore = "000", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(v[0].id, 0, 0, isOut = true, outCount = 1))
        )
        // 旧形式（守備変更 + memo="遊→投"）で野手h[5]が投手へ変更
        val posChangeToPitcher = PitchRecord(
            id = 2L, gameId = game.id, inning = 1, isTop = true,
            batterId = h[5].id, pitcherId = h[0].id, pitchNumberInAtBat = 0,
            pitchResult = "選手交代", playResultType = "その他", playResultDetail = "守備変更",
            runnerStatusBefore = "000", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_SUBSTITUTION, isPitchCounted = false,
            subNewPlayerId = h[5].id, memo = "遊→投"
        )
        val atBat2 = PitchRecord(
            id = 3L, gameId = game.id, inning = 1, isTop = true,
            batterId = v[1].id, pitcherId = h[5].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "フライ",
            fielderInvolved = 8, runnerStatusBefore = "000", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
            runnerMovements = listOf(RunnerMovement(v[1].id, 0, 0, isOut = true, outCount = 2))
        )

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = l, allPlayers = v + h, pitchRecords = listOf(atBat1, posChangeToPitcher, atBat2)
        )
        val cell2 = sheet.cells[0 to 2]!!
        assertNull("投手への守備変更は defenseChangeLabel に二重表示しない", cell2.defenseChangeLabel)
        assertTrue("pitcherChangeLabel 側のみ表示される", !cell2.pitcherChangeLabel.isNullOrBlank())
    }

    // L1: レガシー経路（runnerMovements空）でのランニング本塁打が本塁生還・得点計上されること
    @Test
    fun l1_legacyRunningHomeRun_scoresBatterAndAdvancesToHome() {
        val v = players(visitorTeam.id, 1000L)
        val h = players(homeTeam.id, 2000L)
        val l = lineups(visitorTeam.id, v) + lineups(homeTeam.id, h)

        val runningHr = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = v[0].id, pitcherId = h[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "ランニング本塁打",
            fielderInvolved = 8, rbi = 1, runsScored = 1,
            runnerStatusBefore = "000", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = emptyList()
        )

        val live = GameStateReducer.reduceGameState(game, l, listOf(runningHr))
        assertEquals(1, live.batterStatsMap[v[0].id]?.runs)

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = l, allPlayers = v + h, pitchRecords = listOf(runningHr)
        )
        val cell = sheet.cells[0 to 1]!!
        assertTrue(cell.scored)
        assertTrue(cell.isRunningHomeRun)
    }

    // L2: 事後編集に「走塁死」が含まれ、GENERAL の走塁イベント一覧に不足7種が含まれること
    @Test
    fun l2_editOptionsAndGeneralRunnerEvents_includeAllSupportedDetails() {
        assertTrue(PitchRecordEditHelper.editableResultDetails.any { it.first == "走塁死" && it.second == "アウト" })
        val generalEvents = availableRunnerEvents(RunnerEventContext.GENERAL, runnerCount = 2)
        listOf("牽制死", "盗塁+送球エラー", "送球エラー進塁", "けん制悪送球", "挟殺エラー", "挟殺死").forEach { ev ->
            assertTrue("GENERAL に $ev が含まれること", ev in generalEvents)
        }
    }

    // L3: 停止系3種で連続走塁が抑止され、現行レコードの打点付き生還で丸数字が描画されること
    @Test
    fun l3_stopPlayDetailsBlockFollowUp_andRbiScoreDrawsCircledOrderNumber() {
        listOf("スリーバント失敗", "反則打球", "守備妨害").forEach { detail ->
            assertFalse(
                "$detail では連続走塁を許可しない",
                shouldAllowFollowUpRunnerEvent(
                    outsBefore = 0,
                    batterDest = 0,
                    hasRunner1 = true,
                    runner1Dest = 1,
                    hasRunner2 = false,
                    runner2Dest = null,
                    hasRunner3 = false,
                    runner3Dest = null,
                    playDetail = detail
                )
            )
        }

        val v = players(visitorTeam.id, 1000L)
        val h = players(homeTeam.id, 2000L)
        val l = lineups(visitorTeam.id, v) + lineups(homeTeam.id, h)

        val r1 = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = v[0].id, pitcherId = h[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "二塁打",
            fielderInvolved = 7, runnerStatusBefore = "000", runnerStatusAfter = "010",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(v[0].id, 0, 2, cause = "二塁打"))
        )
        // 現行レコード形式（mv.cause = "2"）でのタイムリー安打
        val r2 = PitchRecord(
            id = 2L, gameId = game.id, inning = 1, isTop = true,
            batterId = v[1].id, pitcherId = h[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            fielderInvolved = 8, rbi = 1, runsScored = 1,
            runnerStatusBefore = "010", runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
            runnerMovements = listOf(
                RunnerMovement(v[0].id, 2, 4, cause = "2"),
                RunnerMovement(v[1].id, 0, 1, cause = "単打")
            )
        )

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = l, allPlayers = v + h, pitchRecords = listOf(r1, r2)
        )
        assertEquals("②", sheet.cells[0 to 1]?.destHCause)
    }

    // 修正1: 既存走者の進塁・非打点生還で打順の括弧 (order) が保持され、適時打生還は丸数字になること
    @Test
    fun scoreSheet_existingRunnerAdvanceAndScore_distinguishesParenthesizedAndCircledOrder() {
        val v = players(visitorTeam.id, 1000L)
        val h = players(homeTeam.id, 2000L)
        val l = lineups(visitorTeam.id, v) + lineups(homeTeam.id, h)

        // 1番打者: 三塁打で3塁へ
        val r1 = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = v[0].id, pitcherId = h[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "三塁打",
            fielderInvolved = 9, runnerStatusBefore = "000", runnerStatusAfter = "001",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(v[0].id, 0, 3, cause = "三塁打"))
        )
        // 2番打者: 単打で1塁へ（3塁走者はそのまま）
        val r2 = PitchRecord(
            id = 2L, gameId = game.id, inning = 1, isTop = true,
            batterId = v[1].id, pitcherId = h[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            fielderInvolved = 7, runnerStatusBefore = "001", runnerStatusAfter = "101",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
            runnerMovements = listOf(
                RunnerMovement(v[0].id, 3, 3),
                RunnerMovement(v[1].id, 0, 1, cause = "単打")
            )
        )
        // 3番打者: 適時単打で3塁走者生還(③)、1塁走者は2塁進塁((3)) ※mv.cause = "3" 形式
        val r3Hit = PitchRecord(
            id = 3L, gameId = game.id, inning = 1, isTop = true,
            batterId = v[2].id, pitcherId = h[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            fielderInvolved = 8, rbi = 1, runsScored = 1,
            runnerStatusBefore = "101", runnerStatusAfter = "110",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 3,
            runnerMovements = listOf(
                RunnerMovement(v[0].id, 3, 4, cause = "3"),
                RunnerMovement(v[1].id, 1, 2, cause = "3"),
                RunnerMovement(v[2].id, 0, 1, cause = "単打")
            )
        )

        val hitSheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = l, allPlayers = v + h, pitchRecords = listOf(r1, r2, r3Hit)
        )
        assertEquals("③", hitSheet.cells[0 to 1]?.destHCause)
        assertEquals("(3)", hitSheet.cells[0 to 2]?.dest2Cause)

        // 3番打者がエラーで出塁し3塁走者が生還したケースは非打点のため "(3)"
        val r3Err = PitchRecord(
            id = 3L, gameId = game.id, inning = 1, isTop = true,
            batterId = v[2].id, pitcherId = h[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "エラー",
            fielderInvolved = 6, errorFielder = 6, rbi = 0, runsScored = 1, isEarnedRun = false,
            runnerStatusBefore = "101", runnerStatusAfter = "110",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 3,
            runnerMovements = listOf(
                RunnerMovement(v[0].id, 3, 4, cause = "3", scoredByError = true),
                RunnerMovement(v[1].id, 1, 2, cause = "3"),
                RunnerMovement(v[2].id, 0, 1, cause = "6E")
            )
        )
        val errSheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = l, allPlayers = v + h, pitchRecords = listOf(r1, r2, r3Err)
        )
        assertEquals("(3)", errSheet.cells[0 to 1]?.destHCause)
        assertEquals("(3)", errSheet.cells[0 to 2]?.dest2Cause)
    }

    // 修正2: ボーク・重盗などで打順前置き (2)BK / (3)DS が付与され、旧表記「挟殺(アウト)」もアウト集合に含まれること
    @Test
    fun scoreSheet_runnerEvents_prefixBatterOrderForBalkAndDoubleSteal() {
        val v = players(visitorTeam.id, 1000L)
        val h = players(homeTeam.id, 2000L)
        val l = lineups(visitorTeam.id, v) + lineups(homeTeam.id, h)

        val r1 = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = v[0].id, pitcherId = h[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            fielderInvolved = 8, runnerStatusBefore = "000", runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(v[0].id, 0, 1, cause = "単打"))
        )
        // 2番打者の打席中にボークで1塁走者が2塁へ
        val balk = PitchRecord(
            id = 2L, gameId = game.id, inning = 1, isTop = true,
            batterId = v[1].id, pitcherId = h[0].id, pitchNumberInAtBat = 0,
            pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "ボーク",
            runnerStatusBefore = "100", runnerStatusAfter = "010",
            eventType = PitchRecord.EVENT_RUNNER, battingOrder = 2, isPitchCounted = false,
            runnerMovements = listOf(RunnerMovement(v[0].id, 1, 2, cause = "BK"))
        )
        // 2番打者が四球で1塁へ（1・2塁）
        val r2Walk = PitchRecord(
            id = 3L, gameId = game.id, inning = 1, isTop = true,
            batterId = v[1].id, pitcherId = h[0].id, pitchNumberInAtBat = 4,
            pitchResult = "ボール", playResultType = "四死球", playResultDetail = "四球",
            runnerStatusBefore = "010", runnerStatusAfter = "110",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
            runnerMovements = listOf(
                RunnerMovement(v[0].id, 2, 2),
                RunnerMovement(v[1].id, 0, 1, cause = "B")
            )
        )
        // 3番打者の打席中に重盗で2塁→3塁、1塁→2塁
        val doubleSteal = PitchRecord(
            id = 4L, gameId = game.id, inning = 1, isTop = true,
            batterId = v[2].id, pitcherId = h[0].id, pitchNumberInAtBat = 0,
            pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "重盗",
            runnerStatusBefore = "110", runnerStatusAfter = "011",
            eventType = PitchRecord.EVENT_RUNNER, battingOrder = 3, isPitchCounted = false,
            runnerMovements = listOf(
                RunnerMovement(v[0].id, 2, 3, cause = "DS"),
                RunnerMovement(v[1].id, 1, 2, cause = "DS")
            )
        )

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = l, allPlayers = v + h, pitchRecords = listOf(r1, balk, r2Walk, doubleSteal)
        )
        assertEquals("BK", sheet.cells[0 to 1]?.dest2Cause)
        assertEquals("DS", sheet.cells[0 to 1]?.dest3Cause)
        assertEquals("DS", sheet.cells[0 to 2]?.dest2Cause)
        assertTrue("挟殺(アウト)" in GameStateReducer.RUNNER_OUT_DETAILS)
    }

    // 修正3: レガシーデータ（runnerMovements空）の打点あり生還に丸数字が付与されること
    @Test
    fun scoreSheet_legacyRunnerScoreWithRbi_usesCircledOrderNumber() {
        val v = players(visitorTeam.id, 1000L)
        val h = players(homeTeam.id, 2000L)
        val l = lineups(visitorTeam.id, v) + lineups(homeTeam.id, h)

        val r1 = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = v[0].id, pitcherId = h[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "三塁打",
            fielderInvolved = 9, runnerStatusBefore = "000", runnerStatusAfter = "001",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = emptyList()
        )
        val r2 = PitchRecord(
            id = 2L, gameId = game.id, inning = 1, isTop = true,
            batterId = v[1].id, pitcherId = h[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            fielderInvolved = 8, rbi = 1, runsScored = 1,
            runnerStatusBefore = "001", runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
            runnerMovements = emptyList()
        )

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = l, allPlayers = v + h, pitchRecords = listOf(r1, r2)
        )
        assertEquals("②", sheet.cells[0 to 1]?.destHCause)
    }

    // 修正4: 打撃エラー（遊撃手6）で打者が2塁まで進んだとき dest2Cause が E6 になること
    @Test
    fun scoreSheet_battingErrorAdvancingToSecond_setsErrorFielderNumberInDest2Cause() {
        val v = players(visitorTeam.id, 1000L)
        val h = players(homeTeam.id, 2000L)
        val l = lineups(visitorTeam.id, v) + lineups(homeTeam.id, h)

        val errToSecond = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = v[0].id, pitcherId = h[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "エラー",
            fielderInvolved = 6, errorFielder = 6, isEarnedRun = false,
            runnerStatusBefore = "000", runnerStatusAfter = "010",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(v[0].id, 0, 2, cause = "6E"))
        )

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = l, allPlayers = v + h, pitchRecords = listOf(errToSecond)
        )
        // 1塁小部屋と同一 E6 の重複を避ける新仕様（第2失策がない場合は「進」）
        assertEquals("進", sheet.cells[0 to 1]?.dest2Cause)
    }

    @Test
    fun hasInvalidThirdOutRun_blocksAirAndSacrificeOutsOnThirdOutButAllowsValidCases() {
        val blockedDetails = listOf("フライ", "ファウルフライ", "ライナー", "インフィールドフライ", "犠打", "犠飛")
        blockedDetails.forEach { detail ->
            assertTrue(
                "detail=$detail should block run on 3rd out when batterDest==0",
                hasInvalidThirdOutRun(
                    outsBefore = 2,
                    batterDest = 0,
                    hasRunner1 = false,
                    runner1Dest = null,
                    hasRunner2 = false,
                    runner2Dest = null,
                    hasRunner3 = true,
                    runner3Dest = 4,
                    isForceOut = false,
                    detail = detail
                )
            )
        }
        // 2アウト未満の犠飛は得点有効（ブロックしない）
        assertFalse(
            hasInvalidThirdOutRun(
                outsBefore = 1,
                batterDest = 0,
                hasRunner1 = false,
                runner1Dest = null,
                hasRunner2 = false,
                runner2Dest = null,
                hasRunner3 = true,
                runner3Dest = 4,
                isForceOut = false,
                detail = "犠飛"
            )
        )
        // 単打後に打者が二塁を狙って暴走アウト（一塁到達後のアウト）はブロックしない
        assertFalse(
            hasInvalidThirdOutRun(
                outsBefore = 2,
                batterDest = 0,
                hasRunner1 = false,
                runner1Dest = null,
                hasRunner2 = false,
                runner2Dest = null,
                hasRunner3 = true,
                runner3Dest = 4,
                isForceOut = false,
                detail = "単打"
            )
        )
        // 1死での犠飛／フライ併殺（第3アウトが走者タッグアウトでフォースでない）のタイムプレー生還はブロックしない
        assertFalse(
            hasInvalidThirdOutRun(
                outsBefore = 1,
                batterDest = 0,
                hasRunner1 = true,
                runner1Dest = 0,
                hasRunner2 = false,
                runner2Dest = null,
                hasRunner3 = true,
                runner3Dest = 4,
                isForceOut = false,
                detail = "犠飛"
            )
        )
    }

    @Test
    fun computeFieldingByOrder_hitWithBatterOutPrioritizesRunnerOutSequence() {
        val v = players(visitorTeam.id, 1000L)
        val h = players(homeTeam.id, 2000L)
        val hLineups = lineups(homeTeam.id, h)

        val hitAndOut = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = v[0].id, pitcherId = h[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            fielderInvolved = 9, playSequence = "9", runnerOutSequence = "9-6",
            runnerStatusBefore = "000", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(v[0].id, 0, 0, isOut = true, outCount = 1))
        )

        val fielding = ScoreSheetModelBuilder.computeFieldingByOrder(listOf(hitAndOut), hLineups)
        assertEquals(1, fielding[9]?.assists)
        assertEquals(0, fielding[9]?.putOuts)
        assertEquals(1, fielding[6]?.putOuts)
        assertEquals(0, fielding[6]?.assists)
    }

    @Test
    fun computeFieldingByOrder_tracksPitcherFielderSwapChronologically() {
        val v = players(visitorTeam.id, 1000L)
        val h = players(homeTeam.id, 2000L)
        // 最終ラインナップでは 1番(元投手)がショート、6番(元ショート)がピッチャーに入れ替わっている
        val finalHomeLineups = lineups(homeTeam.id, h).map { l ->
            when (l.battingOrder) {
                1 -> l.copy(position = "ショート")
                6 -> l.copy(position = "ピッチャー")
                else -> l
            }
        }

        val records = listOf(
            // 入替前（1回）：ピッチャー(打順1)→ファースト(打順3) のゴロアウト
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = v[0].id, pitcherId = h[0].id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
                fielderInvolved = 1, playSequence = "1-3",
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(v[0].id, 0, 0, isOut = true, outCount = 1))
            ),
            // 投手⇔ショート入替イベント
            PitchRecord(
                id = 2L, gameId = game.id, inning = 2, isTop = true,
                batterId = h[0].id, pitcherId = h[5].id, pitchNumberInAtBat = 0,
                pitchResult = "選手交代", playResultType = "その他", playResultDetail = "投手交代",
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_SUBSTITUTION, battingOrder = 1,
                isPitchCounted = false, subNewPlayerId = h[5].id, memo = "遊→投"
            ),
            // 入替後（2回）：ショート(打順1)→ファースト(打順3) のゴロアウト、およびピッチャー(打順6)のフライ捕球
            PitchRecord(
                id = 3L, gameId = game.id, inning = 2, isTop = true,
                batterId = v[1].id, pitcherId = h[5].id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
                fielderInvolved = 6, playSequence = "6-3",
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
                runnerMovements = listOf(RunnerMovement(v[1].id, 0, 0, isOut = true, outCount = 1))
            ),
            PitchRecord(
                id = 4L, gameId = game.id, inning = 2, isTop = true,
                batterId = v[2].id, pitcherId = h[5].id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "フライ",
                fielderInvolved = 1, playSequence = "1",
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 3,
                runnerMovements = listOf(RunnerMovement(v[2].id, 0, 0, isOut = true, outCount = 2))
            )
        )

        val fielding = ScoreSheetModelBuilder.computeFieldingByOrder(records, finalHomeLineups)
        // 打順1：入替前に投手として補殺1、入替後にショートとして補殺1 → 計補殺2・刺殺0
        assertEquals(2, fielding[1]?.assists)
        assertEquals(0, fielding[1]?.putOuts)
        // 打順6：入替後に投手として刺殺1 → 計刺殺1・補殺0
        assertEquals(1, fielding[6]?.putOuts)
        assertEquals(0, fielding[6]?.assists)
        // 打順3（ファースト）：刺殺2
        assertEquals(2, fielding[3]?.putOuts)
    }
}
