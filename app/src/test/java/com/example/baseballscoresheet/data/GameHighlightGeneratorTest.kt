package com.example.baseballscoresheet.data

import com.example.baseballscoresheet.ui.score.BatterGameStats
import com.example.baseballscoresheet.ui.score.LiveGameState
import com.example.baseballscoresheet.ui.score.PitcherGameStats
import com.example.baseballscoresheet.ui.score.TeamBoxStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameHighlightGeneratorTest {

    private val myTeam = Team(
        id = 1L,
        name = "青葉サンダース",
        abbreviation = "青葉",
        isMyTeam = true
    )

    private val opponentTeam = Team(
        id = 2L,
        name = "緑ヶ丘ファイターズ",
        abbreviation = "緑丘",
        isMyTeam = false
    )

    private val batter1 = Player(
        id = 101L,
        teamId = 1L,
        name = "山田 太郎",
        kana = "やまだ たろう",
        defaultUniformNumber = 10,
        throwBat = "右投右打"
    )

    private val batter2 = Player(
        id = 102L,
        teamId = 1L,
        name = "佐藤　健",
        kana = "サトウ ケン",
        defaultUniformNumber = 7,
        throwBat = "右投左打"
    )

    private val pitcherStarter = Player(
        id = 103L,
        teamId = 1L,
        name = "鈴木一郎",
        kana = "すずき いちろう",
        defaultUniformNumber = 1,
        throwBat = "右投右打"
    )

    private val pitcherRelief = Player(
        id = 104L,
        teamId = 1L,
        name = "高橋 蓮",
        kana = "",
        defaultUniformNumber = 18,
        throwBat = "左投左打"
    )

    private val oppBatter = Player(
        id = 201L,
        teamId = 2L,
        name = "田中 翼",
        kana = "たなか つばさ",
        defaultUniformNumber = 5,
        throwBat = "右投右打"
    )

    private val oppPitcher = Player(
        id = 202L,
        teamId = 2L,
        name = "中村 翔",
        kana = "なかむら しょう",
        defaultUniformNumber = Player.UNIFORM_NUMBER_NONE,
        throwBat = "右投右打"
    )

    private fun baseGame(
        isFinished: Boolean = true,
        endReason: String = "",
        startTime: String = "09:00",
        endTime: String = "10:35"
    ) = Game(
        id = 10L,
        date = "2026-04-12",
        homeTeamId = opponentTeam.id,
        visitorTeamId = myTeam.id,
        location = "中央グラウンド",
        memo = "",
        isFinished = isFinished,
        startTime = startTime,
        endTime = endTime,
        tournamentName = "春季市民大会 2回戦",
        endReason = endReason,
        maxInnings = 7
    )

    private fun makeRecord(
        id: Long,
        inning: Int,
        isTop: Boolean,
        batterId: Long,
        pitcherId: Long,
        pitchResult: String = "インプレイ",
        playResultType: String? = "安打",
        playResultDetail: String? = "単打",
        runsScored: Int = 0,
        rbi: Int = runsScored,
        eventType: String? = PitchRecord.EVENT_AT_BAT,
        runnerMovements: List<RunnerMovement> = emptyList()
    ) = PitchRecord(
        id = id,
        gameId = 10L,
        inning = inning,
        isTop = isTop,
        batterId = batterId,
        pitcherId = pitcherId,
        pitchNumberInAtBat = 1,
        pitchResult = pitchResult,
        playResultType = playResultType,
        playResultDetail = playResultDetail,
        rbi = rbi,
        runsScored = runsScored,
        runnerStatusBefore = "000",
        runnerStatusAfter = "000",
        eventType = eventType,
        runnerMovements = runnerMovements
    )

    @Test
    fun formatPlayerName_twoPrivacyModes_andEdgeCases() {
        // FULL_NAME（登録名）
        assertEquals("山田 太郎", GameHighlightGenerator.formatPlayerName(batter1, PlayerNamePrivacyMode.FULL_NAME))
        val blankNamePlayer = batter1.copy(name = "   ")
        assertEquals("選手", GameHighlightGenerator.formatPlayerName(blankNamePlayer, PlayerNamePrivacyMode.FULL_NAME))

        // UNIFORM_NUMBER_ONLY（背番号のみ）: 背番号あり / 背番号なし
        assertEquals("#10", GameHighlightGenerator.formatPlayerName(batter1, PlayerNamePrivacyMode.UNIFORM_NUMBER_ONLY))
        assertEquals("選手", GameHighlightGenerator.formatPlayerName(oppPitcher, PlayerNamePrivacyMode.UNIFORM_NUMBER_ONLY))
        assertEquals("選手", GameHighlightGenerator.formatPlayerName(null, PlayerNamePrivacyMode.FULL_NAME))
    }

    @Test
    fun formatGameDuration_handlesHoursMinutesAndInvalid() {
        assertEquals("1時間35分", GameHighlightGenerator.formatGameDuration("09:00", "10:35"))
        assertEquals("45分", GameHighlightGenerator.formatGameDuration("09:15", "10:00"))
        assertEquals("2時間", GameHighlightGenerator.formatGameDuration("10:00", "12:00"))
        assertNull(GameHighlightGenerator.formatGameDuration("10:00", "09:00"))
        assertNull(GameHighlightGenerator.formatGameDuration("", "10:00"))
        assertNull(GameHighlightGenerator.formatGameDuration("invalid", "10:00"))
    }

    @Test
    fun generate_summaryAndScoreboard_includesMatchInfoTimeAndPitchCounts() {
        val liveState = LiveGameState(
            inning = 5,
            isTop = false,
            visitorInningScores = listOf(2, 0, 1, 0, 2),
            homeInningScores = listOf(0, 2, 0, 1, 0),
            visitorBattedInnings = setOf(1, 2, 3, 4, 5),
            homeBattedInnings = setOf(1, 2, 3, 4, 5),
            visitorTeamStats = TeamBoxStats(runs = 5, hits = 8, errors = 1),
            homeTeamStats = TeamBoxStats(runs = 3, hits = 5, errors = 2)
        )
        val result = GameHighlightGenerator.generate(
            game = baseGame(isFinished = true, endReason = "時間切れ"),
            visitorTeam = myTeam,
            homeTeam = opponentTeam,
            liveState = liveState,
            pitchRecords = emptyList(),
            allPlayers = listOf(batter1, pitcherStarter, oppPitcher),
            visitorPitchers = listOf(
                pitcherStarter to PitcherGameStats(playerId = pitcherStarter.id, pitchCount = 52, outsRecorded = 9, runsAllowed = 3, strikeouts = 4),
                pitcherRelief to PitcherGameStats(playerId = pitcherRelief.id, pitchCount = 24, outsRecorded = 6, runsAllowed = 0, strikeouts = 2)
            ),
            homePitchers = listOf(
                oppPitcher to PitcherGameStats(playerId = oppPitcher.id, pitchCount = 81, outsRecorded = 15, runsAllowed = 5, strikeouts = 3)
            )
        )

        val text = result.fullText
        assertTrue(text.contains("🏆 春季市民大会 2回戦"))
        assertTrue(text.contains("📅 2026-04-12 09:00〜10:35（1時間35分）"))
        assertTrue(text.contains("🏟 中央グラウンド"))
        assertTrue(text.contains("青葉サンダース 5 - 3 緑ヶ丘ファイターズ（時間切れ）"))
        assertTrue(text.contains("✨ 青葉サンダース 勝利！"))
        assertTrue(text.contains("総投球数: 青葉 76球 / 緑丘 81球"))
        assertTrue(text.contains("【スコア】"))
        assertTrue(text.contains("青葉: 2 0 1 0 2 | 5 8 1"))
        assertTrue(text.contains("緑丘: 0 2 0 1 0 | 3 5 2"))
    }

    @Test
    fun generate_keyMoments_detectsFirstScoreTieGoAheadComebackAndSteal() {
        val records = listOf(
            // 1回表: 先攻が先制二塁打 (1-0)
            makeRecord(
                id = 1L, inning = 1, isTop = true, batterId = batter1.id, pitcherId = oppPitcher.id,
                playResultType = "安打", playResultDetail = "二塁打", runsScored = 1
            ),
            // 2回裏: 後攻が同点タイムリー (1-1)
            makeRecord(
                id = 2L, inning = 2, isTop = false, batterId = oppBatter.id, pitcherId = pitcherStarter.id,
                playResultType = "安打", playResultDetail = "単打", runsScored = 1
            ),
            // 3回裏: 後攻が勝ち越し犠飛 (1-2)
            makeRecord(
                id = 3L, inning = 3, isTop = false, batterId = oppBatter.id, pitcherId = pitcherStarter.id,
                playResultType = "アウト", playResultDetail = "犠飛", runsScored = 1
            ),
            // 4回表: 重盗成功
            makeRecord(
                id = 4L, inning = 4, isTop = true, batterId = batter1.id, pitcherId = oppPitcher.id,
                pitchResult = "走塁イベント", playResultType = null, playResultDetail = "重盗", runsScored = 0,
                eventType = PitchRecord.EVENT_RUNNER,
                runnerMovements = listOf(RunnerMovement(playerId = batter1.id, fromBase = 2, toBase = 3, cause = "DS"))
            ),
            // 5回表: 先攻が逆転2ラン本塁打 (3-2)
            makeRecord(
                id = 5L, inning = 5, isTop = true, batterId = batter2.id, pitcherId = oppPitcher.id,
                playResultType = "安打", playResultDetail = "本塁打", runsScored = 2
            )
        )

        val liveState = LiveGameState(
            inning = 5,
            isTop = false,
            visitorInningScores = listOf(1, 0, 0, 0, 2),
            homeInningScores = listOf(0, 1, 1, 0, 0),
            visitorBattedInnings = setOf(1, 2, 3, 4, 5),
            homeBattedInnings = setOf(1, 2, 3, 4, 5),
            visitorTeamStats = TeamBoxStats(runs = 3, hits = 4),
            homeTeamStats = TeamBoxStats(runs = 2, hits = 3)
        )

        val result = GameHighlightGenerator.generate(
            game = baseGame(isFinished = true),
            visitorTeam = myTeam,
            homeTeam = opponentTeam,
            liveState = liveState,
            pitchRecords = records,
            allPlayers = listOf(batter1, batter2, pitcherStarter, oppBatter, oppPitcher),
            visitorPitchers = emptyList(),
            homePitchers = emptyList(),
            options = GameHighlightOptions(teamScope = HighlightTeamScope.ALL_TEAMS)
        )

        val tags = result.keyMoments.map { it.tag }
        assertTrue("先制が含まれるべき: $tags", "先制" in tags)
        assertTrue("同点が含まれるべき: $tags", "同点" in tags)
        assertTrue("勝ち越しが含まれるべき: $tags", "勝ち越し" in tags)
        assertTrue("逆転が含まれるべき: $tags", "逆転" in tags)
        assertTrue("好走塁が含まれるべき: $tags", "好走塁" in tags)
        // 時系列順になっていること
        assertEquals(result.keyMoments.sortedBy { it.sequenceOrder }, result.keyMoments)
    }

    @Test
    fun generate_playerHighlights_extractsMultiHitRbiStealsAndScorelessRelief() {
        val liveState = LiveGameState(
            inning = 5,
            isTop = false,
            visitorTeamStats = TeamBoxStats(runs = 5, hits = 7),
            homeTeamStats = TeamBoxStats(runs = 2, hits = 4),
            batterStatsMap = mapOf(
                batter1.id to BatterGameStats(
                    playerId = batter1.id,
                    atBats = 3,
                    hits = 2,
                    doubles = 1,
                    rbi = 2,
                    stolenBases = 2
                ),
                batter2.id to BatterGameStats(
                    playerId = batter2.id,
                    atBats = 3,
                    hits = 1,
                    homeRuns = 1,
                    rbi = 2
                ),
                oppBatter.id to BatterGameStats(
                    playerId = oppBatter.id,
                    atBats = 3,
                    hits = 2,
                    rbi = 1
                )
            )
        )

        val result = GameHighlightGenerator.generate(
            game = baseGame(isFinished = true),
            visitorTeam = myTeam,
            homeTeam = opponentTeam,
            liveState = liveState,
            pitchRecords = emptyList(),
            allPlayers = listOf(batter1, batter2, pitcherStarter, pitcherRelief, oppBatter, oppPitcher),
            visitorPitchers = listOf(
                pitcherStarter to PitcherGameStats(playerId = pitcherStarter.id, pitchCount = 45, outsRecorded = 9, runsAllowed = 2, strikeouts = 4),
                pitcherRelief to PitcherGameStats(playerId = pitcherRelief.id, pitchCount = 22, outsRecorded = 6, runsAllowed = 0, strikeouts = 2)
            ),
            homePitchers = listOf(
                oppPitcher to PitcherGameStats(playerId = oppPitcher.id, pitchCount = 70, outsRecorded = 15, runsAllowed = 5, strikeouts = 1)
            )
        )

        assertTrue(result.battingHighlights.any { it.contains("山田 太郎") && it.contains("3打数2安打（二塁打1）") && it.contains("2打点") && it.contains("2盗塁") })
        assertTrue(result.battingHighlights.any { it.contains("佐藤　健") && it.contains("本塁打1") })
        assertTrue(result.pitchingHighlights.any { it.contains("高橋 蓮【無失点リリーフ】") && it.contains("2.0回 無失点") })
        assertTrue(result.pitchingHighlights.any { it.contains("鈴木一郎【好投】") && it.contains("4奪三振") })
    }

    @Test
    fun generate_privacyMode_hidesFullNamesAcrossAllSections() {
        val records = listOf(
            makeRecord(
                id = 1L, inning = 1, isTop = true, batterId = batter1.id, pitcherId = oppPitcher.id,
                playResultType = "安打", playResultDetail = "本塁打", runsScored = 2
            )
        )
        val liveState = LiveGameState(
            inning = 3,
            isTop = false,
            visitorInningScores = listOf(2, 0, 0),
            homeInningScores = listOf(0, 0, 0),
            visitorBattedInnings = setOf(1, 2, 3),
            homeBattedInnings = setOf(1, 2, 3),
            visitorTeamStats = TeamBoxStats(runs = 2, hits = 2),
            homeTeamStats = TeamBoxStats(runs = 0, hits = 1),
            batterStatsMap = mapOf(
                batter1.id to BatterGameStats(playerId = batter1.id, atBats = 2, hits = 2, homeRuns = 1, rbi = 2)
            )
        )
        val allPlayers = listOf(batter1, pitcherStarter, oppPitcher)
        val visitorPitchers = listOf(
            pitcherStarter to PitcherGameStats(playerId = pitcherStarter.id, pitchCount = 35, outsRecorded = 9, runsAllowed = 0, strikeouts = 3)
        )

        // 登録名表記
        val fullNameResult = GameHighlightGenerator.generate(
            game = baseGame(),
            visitorTeam = myTeam,
            homeTeam = opponentTeam,
            liveState = liveState,
            pitchRecords = records,
            allPlayers = allPlayers,
            visitorPitchers = visitorPitchers,
            homePitchers = emptyList(),
            options = GameHighlightOptions(privacyMode = PlayerNamePrivacyMode.FULL_NAME)
        )
        assertTrue(fullNameResult.fullText.contains("山田 太郎"))
        assertTrue(fullNameResult.fullText.contains("鈴木一郎"))

        // 背番号のみ表記
        val uniformResult = GameHighlightGenerator.generate(
            game = baseGame(),
            visitorTeam = myTeam,
            homeTeam = opponentTeam,
            liveState = liveState,
            pitchRecords = records,
            allPlayers = allPlayers,
            visitorPitchers = visitorPitchers,
            homePitchers = emptyList(),
            options = GameHighlightOptions(privacyMode = PlayerNamePrivacyMode.UNIFORM_NUMBER_ONLY)
        )
        assertFalse(uniformResult.fullText.contains("山田"))
        assertFalse(uniformResult.fullText.contains("鈴木"))
        assertTrue(uniformResult.fullText.contains("#10"))
        assertTrue(uniformResult.fullText.contains("#1"))
    }

    @Test
    fun generate_myTeamScopeDefaultAndSectionToggles_workAsExpected() {
        assertEquals(HighlightTeamScope.MY_TEAM_ONLY, GameHighlightOptions().teamScope)

        val liveState = LiveGameState(
            inning = 3,
            isTop = false,
            visitorTeamStats = TeamBoxStats(runs = 2, hits = 3),
            homeTeamStats = TeamBoxStats(runs = 1, hits = 2),
            batterStatsMap = mapOf(
                batter1.id to BatterGameStats(playerId = batter1.id, atBats = 2, hits = 2, rbi = 1),
                oppBatter.id to BatterGameStats(playerId = oppBatter.id, atBats = 2, hits = 2, rbi = 1)
            )
        )
        val result = GameHighlightGenerator.generate(
            game = baseGame(),
            visitorTeam = myTeam,
            homeTeam = opponentTeam,
            liveState = liveState,
            pitchRecords = emptyList(),
            allPlayers = listOf(batter1, oppBatter, pitcherStarter, oppPitcher),
            visitorPitchers = listOf(
                pitcherStarter to PitcherGameStats(playerId = pitcherStarter.id, pitchCount = 30, outsRecorded = 6, runsAllowed = 1)
            ),
            homePitchers = listOf(
                oppPitcher to PitcherGameStats(playerId = oppPitcher.id, pitchCount = 40, outsRecorded = 9, runsAllowed = 2)
            ),
            options = GameHighlightOptions(
                includeScoreboard = false,
                includeKeyMoments = false,
                includePlayerHighlights = true,
                includePitchingSummary = true
            )
        )

        assertFalse(result.fullText.contains("【スコア】"))
        assertFalse(result.fullText.contains("田中 翼"))
        assertFalse(result.fullText.contains("中村 翔"))
        assertTrue(result.fullText.contains("山田 太郎"))
        assertTrue(result.fullText.contains("鈴木一郎"))
    }

    @Test
    fun generate_nonTieGameWithLotteryReason_usesScoreOutcome() {
        val liveState = LiveGameState(
            inning = 5,
            isTop = false,
            visitorTeamStats = TeamBoxStats(runs = 4, hits = 6),
            homeTeamStats = TeamBoxStats(runs = 2, hits = 4)
        )
        val result = GameHighlightGenerator.generate(
            game = baseGame(isFinished = true).copy(endReason = "抽選負け"),
            visitorTeam = myTeam,
            homeTeam = opponentTeam,
            liveState = liveState,
            pitchRecords = emptyList(),
            allPlayers = emptyList(),
            visitorPitchers = emptyList(),
            homePitchers = emptyList()
        )
        assertTrue(result.fullText.contains("勝利！"))
        assertFalse(result.fullText.contains("試合終了（抽選負け）"))
    }

    @Test
    fun generate_intrasquadGame_usesNeutralResultLabel() {
        val liveState = LiveGameState(
            inning = 5,
            isTop = false,
            visitorTeamStats = TeamBoxStats(runs = 3, hits = 5),
            homeTeamStats = TeamBoxStats(runs = 1, hits = 3)
        )
        val result = GameHighlightGenerator.generate(
            game = baseGame(isFinished = true),
            visitorTeam = myTeam,
            homeTeam = myTeam,
            liveState = liveState,
            pitchRecords = emptyList(),
            allPlayers = emptyList(),
            visitorPitchers = emptyList(),
            homePitchers = emptyList()
        )
        assertTrue(result.fullText.contains("試合終了（先攻 3 - 1 後攻）"))
        assertFalse(result.fullText.contains("敗戦"))
    }
}
