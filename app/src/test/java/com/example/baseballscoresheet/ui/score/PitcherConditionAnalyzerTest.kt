package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.StatsCalculator
import com.example.baseballscoresheet.data.StatsFilterConfig
import com.example.baseballscoresheet.data.StatsPeriodFilter
import com.example.baseballscoresheet.data.Team
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PitcherConditionAnalyzerTest {

    private fun pitch(
        id: Long,
        inning: Int = 1,
        isTop: Boolean = true,
        pitcherId: Long = 100L,
        pitchNumber: Int = 1,
        result: String = "ストライク",
        playType: String? = null,
        detail: String? = null,
        isCounted: Boolean = true
    ) = PitchRecord(
        id = id,
        gameId = 1L,
        inning = inning,
        isTop = isTop,
        batterId = 10L,
        pitcherId = pitcherId,
        pitchNumberInAtBat = pitchNumber,
        pitchResult = result,
        playResultType = playType,
        playResultDetail = detail,
        runnerStatusBefore = "000",
        runnerStatusAfter = "000",
        eventType = PitchRecord.EVENT_PITCH,
        isPitchCounted = isCounted
    )

    @Test
    fun zeroPitches_returnsNullRatesAndNullSummary() {
        val snap = analyzePitcherCondition(emptyList(), pitcherId = 100L, pitcherName = "鈴木")
        assertEquals(0, snap.totalPitches)
        assertNull(snap.strikeRatePercent)
        assertNull(snap.firstPitchStrikeRatePercent)
        assertTrue(snap.recentPitches.isEmpty())
        assertFalse(snap.hasConsecutiveWalks)
        assertNull(formatInningChangeSummary(emptyList(), 1, true, 100L, "鈴木"))
    }

    @Test
    fun underAndOverTenPitches_capsRecentListAtTenAndComputesRates() {
        val under = listOf(
            pitch(1, pitchNumber = 1, result = "ストライク"),
            pitch(2, pitchNumber = 2, result = "ボール"),
            pitch(3, pitchNumber = 1, result = "ファウル")
        )
        val snapUnder = analyzePitcherCondition(under, 100L, "鈴木")
        assertEquals(3, snapUnder.totalPitches)
        assertEquals(67, snapUnder.strikeRatePercent)
        assertEquals(100, snapUnder.firstPitchStrikeRatePercent)
        assertEquals(listOf(true, false, true), snapUnder.recentPitches)

        val over = (1L..12L).map { idx ->
            pitch(idx, pitchNumber = if (idx % 3L == 1L) 1 else 2, result = if (idx <= 2L) "ボール" else "ストライク")
        }
        val snapOver = analyzePitcherCondition(over, 100L, "鈴木")
        assertEquals(12, snapOver.totalPitches)
        assertEquals(10, snapOver.recentPitches.size)
        assertTrue(snapOver.recentPitches.all { it })
    }

    @Test
    fun consecutiveWalks_detectedAcrossAdjacentPlateAppearances() {
        val records = listOf(
            pitch(1, pitchNumber = 4, result = "ボール", playType = "四死球", detail = "四球"),
            pitch(2, pitchNumber = 1, result = "ボール"),
            pitch(3, pitchNumber = 4, result = "ボール", playType = "四死球", detail = "死球")
        )
        val snap = analyzePitcherCondition(records, 100L, "鈴木")
        assertEquals(1, snap.walks)
        assertEquals(1, snap.hbp)
        assertTrue(snap.hasConsecutiveWalks)
    }

    @Test
    fun byInning_andSummaryString_matchExpectedFormat() {
        val records = listOf(
            pitch(1, inning = 1, isTop = true, pitchNumber = 1, result = "ストライク"),
            pitch(2, inning = 3, isTop = true, pitchNumber = 1, result = "ボール"),
            pitch(3, inning = 3, isTop = true, pitchNumber = 2, result = "ストライク"),
            pitch(4, inning = 3, isTop = true, pitchNumber = 4, result = "ボール", playType = "四死球", detail = "四球")
        )
        val snap = analyzePitcherCondition(records, 100L, "鈴木")
        assertEquals(2, snap.byInning.size)
        assertEquals("1回表", snap.byInning[0].inningLabel)
        assertEquals(1, snap.byInning[0].pitches)
        assertEquals("3回表", snap.byInning[1].inningLabel)
        assertEquals(3, snap.byInning[1].pitches)
        assertEquals(1, snap.byInning[1].walksOrHbp)

        assertEquals(
            "3回表 鈴木: この回 3球 / S率 33% / 四球 1",
            formatInningChangeSummary(records, inning = 3, isTop = true, pitcherId = 100L, pitcherName = "鈴木")
        )
    }

    @Test
    fun buildInningChangeBanner_handlesMultiplePitchersInOrder() {
        val players = listOf(
            Player(id = 100L, teamId = 1L, name = "鈴木", kana = "すずき", defaultUniformNumber = 1, throwBat = "右投右打"),
            Player(id = 200L, teamId = 1L, name = "佐藤", kana = "さとう", defaultUniformNumber = 2, throwBat = "左投左打")
        )
        val records = listOf(
            pitch(1, inning = 3, isTop = true, pitcherId = 100L, result = "ストライク"),
            pitch(2, inning = 3, isTop = true, pitcherId = 100L, result = "ボール"),
            pitch(3, inning = 3, isTop = true, pitcherId = 200L, result = "ボール", playType = "四死球", detail = "四球"),
            pitch(4, inning = 3, isTop = true, pitcherId = 200L, result = "インプレイ", playType = "安打", detail = "単打").copy(runsScored = 1)
        )
        val banner = buildInningChangeBanner(records, players, inning = 3, isTop = true)
        assertEquals(4, banner?.totalPitches)
        assertEquals(50, banner?.strikeRatePercent)
        assertEquals(1, banner?.walksOrHbp)
        assertEquals(1, banner?.runsAllowed)
        assertEquals(2, banner?.pitcherLines?.size)
        assertEquals("3回表終了：計 4球 / S率 50% / 四死 1 / 失点 1", banner?.headerText)
        assertEquals("・鈴木：2球 / S率 50% / 四死 0", banner?.pitcherLines?.get(0)?.lineText)
        assertEquals("・佐藤：2球 / S率 50% / 四死 1", banner?.pitcherLines?.get(1)?.lineText)
        assertEquals(null, buildInningChangeBanner(emptyList(), players, inning = 3, isTop = true))
    }

    @Test
    fun firstPitchStrikeRate_matchesStatsCalculatorWhenFirstPitchHasStealEvent() {
        val myTeam = Team(id = 1L, name = "自チーム", abbreviation = "自", isMyTeam = true)
        val oppTeam = Team(id = 2L, name = "相手チーム", abbreviation = "相", isMyTeam = false)
        val pitcher = Player(id = 100L, teamId = 1L, name = "鈴木", kana = "すずき", defaultUniformNumber = 1, throwBat = "右投右打")
        val batter = Player(id = 10L, teamId = 2L, name = "相手打者", kana = "あいて", defaultUniformNumber = 2, throwBat = "右投右打")
        val game = Game(id = 1L, date = "2026-05-01", homeTeamId = 1L, visitorTeamId = 2L, location = "市民球場", memo = "", isFinished = true)

        val records = listOf(
            // 1球目の同時盗塁（EVENT_RUNNER）: 初球S率の分母・分子から除外される
            pitch(1, pitchNumber = 1, result = "ボール").copy(
                eventType = PitchRecord.EVENT_RUNNER,
                playResultType = "その他",
                playResultDetail = "盗塁"
            ),
            // 実際の初球ストライク（1球目）
            pitch(2, pitchNumber = 1, result = "ストライク", playType = null, detail = null),
            // 2球目打席完了（インプレイ）
            pitch(3, pitchNumber = 2, result = "インプレイ", playType = "アウト", detail = "ゴロ").copy(outsRecorded = 1)
        )

        val snap = analyzePitcherCondition(records, pitcherId = 100L, pitcherName = "鈴木")
        val stats = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(pitcher, batter),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        ).pitchers.first { it.playerId == 100L }

        val statsFirstPitchRate = ((stats.firstPitchStrikes * 100.0) / stats.trackedBattersFaced).toInt()
        assertEquals(stats.trackedBattersFaced, snap.firstPitchCount)
        assertEquals(stats.firstPitchStrikes, snap.firstPitchStrikeCount)
        assertEquals(statsFirstPitchRate, snap.firstPitchStrikeRatePercent)
    }

    @Test
    fun walkAndHbpCounts_ignoreRunnerAndSubstitutionEvents() {
        val records = listOf(
            pitch(1, pitchNumber = 1, result = "走塁イベント", playType = "走塁", detail = "四球").copy(
                eventType = PitchRecord.EVENT_RUNNER
            ),
            pitch(2, pitchNumber = 0, result = "選手交代", playType = "その他", detail = "死球").copy(
                eventType = PitchRecord.EVENT_SUBSTITUTION
            ),
            pitch(3, pitchNumber = 1, result = "ボール", playType = "四死球", detail = "四球").copy(
                eventType = PitchRecord.EVENT_AT_BAT
            )
        )
        val snap = analyzePitcherCondition(records, pitcherId = 100L, pitcherName = "鈴木")
        assertEquals(1, snap.walks)
        assertEquals(0, snap.hbp)
        assertEquals(1, snap.byInning.sumOf { it.walksOrHbp })

        val banner = buildInningChangeBanner(
            records,
            allPlayers = listOf(Player(100L, 1L, "鈴木", "", 1, "右投右打", "ピッチャー")),
            inning = 1,
            isTop = true
        )
        assertEquals(1, banner?.walksOrHbp)
        assertEquals(1, banner?.pitcherLines?.first()?.walks)
        assertEquals(0, banner?.pitcherLines?.first()?.hbp)

        val summary = formatInningChangeSummary(records, inning = 1, isTop = true, pitcherId = 100L, pitcherName = "鈴木")
        assertTrue(summary?.contains("四球 1") == true)
    }
}
