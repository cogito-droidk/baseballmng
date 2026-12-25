package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase3FeatureLogicTest {

    @Test
    fun attendanceBuildShareText_formatsPlayersGuestsAndCoachesWithNotes() {
        val players = listOf(
            Player(id = 1L, teamId = 10L, name = "山田 太郎", kana = "やまだ", defaultUniformNumber = 1, throwBat = "右投右打"),
            Player(id = 2L, teamId = 10L, name = "佐藤 次郎", kana = "さとう", defaultUniformNumber = 2, throwBat = "右投右打"),
            Player(id = 3L, teamId = 10L, name = "鈴木 三郎", kana = "すずき", defaultUniformNumber = 3, throwBat = "左投左打")
        )
        val coaches = listOf(
            Coach(id = 100L, teamId = 10L, name = "田中監督")
        )
        val text = AttendanceLogic.buildShareText(
            date = "2026-05-10",
            title = "市民大会 1回戦",
            players = players,
            playerStatuses = mapOf(
                1L to AttendanceStatus.PRESENT,
                2L to AttendanceStatus.ABSENT
            ),
            playerNotes = mapOf(1L to "午後から合流"),
            coaches = coaches,
            coachStatuses = mapOf(100L to AttendanceStatus.PRESENT),
            coachNotes = emptyMap(),
            guestPlayerNames = listOf("体験くん")
        )

        assertTrue(text.contains("【出欠状況】2026-05-10 市民大会 1回戦"))
        assertTrue(text.contains("参加 1 / 欠席 1 / 未回答 1"))
        assertTrue(text.contains("参加: 山田 太郎（午後から合流）"))
        assertTrue(text.contains("欠席: 佐藤 次郎"))
        assertTrue(text.contains("未回答: 鈴木 三郎"))
        assertTrue(text.contains("体験・ゲスト（1名）: 体験くん"))
        assertTrue(text.contains("指導者（参加 1 / 欠席 0 / 未回答 0）"))
    }

    @Test
    fun buildDrillNoteShareText_includesKeyPointsAndUrls() {
        val note = DrillNote(
            id = 1L,
            title = "ロングティー",
            category = "打撃",
            targetLevel = "高学年",
            estimatedMinutes = 20,
            keyPoints = listOf("軸足を残す", "  "),
            description = "センター返しを意識して打つ",
            videoUrl = "https://example.com/drill"
        )
        val text = PracticeCategories.buildDrillNoteShareText(note)

        assertTrue(text.contains("【練習ドリル】ロングティー"))
        assertTrue(text.contains("打撃 / 高学年 / 目安 20分"))
        assertTrue(text.contains("・軸足を残す"))
        assertFalse(text.contains("・\n"))
        assertTrue(text.contains("センター返しを意識して打つ"))
        assertTrue(text.contains("https://example.com/drill"))
    }

    @Test
    fun buildManualGameFromUmpireHistory_mapsScoreSidesAndQuickMemos() {
        val history = UmpireGameHistory(
            id = 50L,
            recordedAt = 1778371200000L, // 2026-05-10 UTC
            title = "春季大会",
            memo = "接戦だった",
            isHomeBattingFirst = true,
            maxInnings = 6,
            durationMinutes = 80,
            homeInningScores = listOf(2, 0, 3),
            visitorInningScores = listOf(1, 1, 0),
            homeTeamName = "マイチーム",
            visitorTeamName = "東小ベアーズ",
            startTimeHour = 9,
            startTimeMinute = 30,
            quickMemos = listOf(
                GameQuickMemo(
                    id = 1L,
                    inning = 3,
                    isTopInning = true,
                    tag = "好プレー",
                    playerName = "山田",
                    note = "ナイスキャッチ"
                )
            )
        )
        val game = buildManualGameFromUmpireHistory(
            history = history,
            myTeamId = 1L,
            opponentTeamId = 2L,
            seasonId = 99L,
            gameId = 777L
        )

        assertEquals(777L, game.id)
        assertEquals(1L, game.visitorTeamId) // isHomeBattingFirst=true なので自チームが先攻
        assertEquals(2L, game.homeTeamId)
        assertEquals(99L, game.seasonId)
        assertEquals(6, game.maxInnings)
        assertEquals(80, game.durationMinutes)
        assertEquals("09:30", game.startTime)
        assertEquals("春季大会", game.tournamentName)
        assertTrue(game.isFinished)
        assertFalse(game.isScoreSheetGame)
        assertEquals(5, game.manualStats?.myTeamScore)
        assertEquals(2, game.manualStats?.opponentScore)
        assertEquals("umpire_history", game.manualStats?.sourceLabel)
        assertTrue(game.memo.contains("接戦だった"))
        assertTrue(game.memo.contains("3回表 好プレー [山田] ナイスキャッチ"))
    }
}
