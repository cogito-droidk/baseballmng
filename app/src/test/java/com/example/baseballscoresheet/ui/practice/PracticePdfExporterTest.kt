package com.example.baseballscoresheet.ui.practice

import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticeItem
import com.example.baseballscoresheet.data.PracticeItemType
import com.example.baseballscoresheet.data.PracticePlan
import com.example.baseballscoresheet.data.RotationGroup
import com.example.baseballscoresheet.data.RotationStation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticePdfExporterTest {

    private fun samplePlayers(): List<Player> = listOf(
        Player(1L, 1L, "高学年 太郎", "こうがくねん", 1, "右投右打", grade = "6年"),
        Player(2L, 1L, "低学年 次郎", "ていがくねん", 12, "右投右打", grade = "3年"),
        Player(3L, 1L, "体験 三郎", "たいけん", 0, "右投右打", grade = Player.GRADE_PRE_ENROLLED)
    )

    private fun samplePlan(): PracticePlan = PracticePlan(
        id = 10L,
        teamId = 1L,
        date = "2026-06-14",
        title = "日曜通常練習",
        startTime = "09:00",
        endTime = "15:00",
        location = "",
        notes = "水分多めに持参",
        participatingCoachNames = listOf("山田監督", "佐藤コーチ"),
        participatingPlayerIds = listOf(1L, 2L, 3L),
        guestPlayerNames = listOf("ゲスト花子"),
        coachAttendances = mapOf("佐藤コーチ" to "午前のみ"),
        playerAttendances = mapOf(1L to "13時早退"),
        items = listOf(
            PracticeItem(
                id = "i1",
                type = PracticeItemType.GENERAL,
                title = "ウォーミングアップ",
                category = "全体",
                durationMinutes = 30,
                coachName = "山田監督",
                location = "外野",
                notes = "動的ストレッチ"
            ),
            PracticeItem(
                id = "i2",
                type = PracticeItemType.GENERAL,
                title = "給水休憩",
                category = "休憩",
                durationMinutes = 10
            ),
            PracticeItem(
                id = "i3",
                type = PracticeItemType.ROTATION,
                title = "基礎ローテ",
                category = "守備, 攻撃",
                durationMinutes = 15,
                rounds = 2,
                restBetweenRoundsMinutes = 5,
                stations = listOf(
                    RotationStation(id = "s1", title = "ノック", location = "内野", description = "捕球姿勢", coachNames = listOf("佐藤コーチ")),
                    RotationStation(id = "s2", title = "ティー打撃", location = "ネット前", description = "", coachNames = listOf("山田監督"))
                ),
                groups = listOf(
                    RotationGroup("A班", listOf(2L, 1L), listOf("体験君")),
                    RotationGroup("", listOf(2L))
                )
            ),
            PracticeItem(
                id = "i4",
                type = PracticeItemType.GENERAL,
                title = "昼食休憩",
                category = "休憩",
                durationMinutes = 60
            ),
            PracticeItem(
                id = "i5",
                type = PracticeItemType.TWO_TEAM,
                title = "紅白戦",
                category = "試合",
                durationMinutes = 90,
                stations = listOf(
                    RotationStation(id = "t1", title = "A側", coachNames = listOf("山田監督")),
                    RotationStation(id = "t2", title = "B側", coachNames = listOf("佐藤コーチ"))
                ),
                groups = listOf(
                    RotationGroup("紅組", listOf(1L)),
                    RotationGroup("", listOf(2L), listOf("助っ人"))
                )
            )
        )
    )

    @Test
    fun resolveGroupLabel_handlesExplicitBlankAndMultiLetterIndexes() {
        assertEquals("高学年班", PracticePdfExporter.resolveGroupLabel(0, "  高学年班  "))
        assertEquals("A班", PracticePdfExporter.resolveGroupLabel(0, "   "))
        assertEquals("A班", PracticePdfExporter.resolveGroupLabel(0, null))
        assertEquals("B班", PracticePdfExporter.resolveGroupLabel(1))
        assertEquals("Z班", PracticePdfExporter.resolveGroupLabel(25))
        assertEquals("AA班", PracticePdfExporter.resolveGroupLabel(26))
        assertEquals("AB班", PracticePdfExporter.resolveGroupLabel(27))
    }

    @Test
    fun generatePlainText_formatsMetadataTimelineRotationTwoTeamAndBreaks() {
        val text = PracticePdfExporter.generatePlainText(
            plan = samplePlan(),
            teamName = "グリーンズ",
            allPlayers = samplePlayers(),
            includeBreaks = true
        )

        assertTrue(text.contains("【グリーンズ 練習計画】"))
        assertTrue(text.contains("📍 場所: グラウンド"))
        assertTrue(text.contains("👤 指導者: 山田監督, 佐藤コーチ[午前のみ]"))
        assertTrue(text.contains("👥 参加選手: 2名 (時間指定: 高学年 太郎[13時早退])"))
        assertTrue(text.contains("📝 連絡: 水分多めに持参"))
        assertTrue(text.contains("【☀️ 午前の部】"))
        assertTrue(text.contains("【🌤️ 午後の部】"))
        assertTrue(text.contains("☕ [休憩] 給水休憩 (10分)"))
        // ローテ: 15*2 + 5*(2-1) = 35分
        assertTrue(text.contains("🔄 [守備, 攻撃] 基礎ローテ (各15分+給水5分×2周) ＝ 計35分"))
        assertTrue(text.contains("ST1(ノック 📍内野 (捕球姿勢) / 担当: 佐藤コーチ [午前のみ]) 【A班】"))
        // 6年が3年より先に並ぶ
        val idx6 = text.indexOf("高学年 太郎[13時早退]")
        val idx3 = text.indexOf("低学年 次郎", startIndex = idx6)
        assertTrue(idx6 > 0 && idx3 > idx6)
        assertTrue(text.contains("🌟体験君(体験)"))
        assertTrue(text.contains("【B班】"))
        // 2チーム
        assertTrue(text.contains("👥 [試合] 紅白戦 (90分)"))
        assertTrue(text.contains("【紅組 / 担当: 山田監督】: 高学年 太郎[13時早退]"))
        assertTrue(text.contains("【Bチーム / 担当: 佐藤コーチ [午前のみ]】: 低学年 次郎, 🌟助っ人(体験)"))
    }

    @Test
    fun generatePlainText_excludesBreaksWhenIncludeBreaksIsFalseWhileKeepingTimes() {
        val text = PracticePdfExporter.generatePlainText(
            plan = samplePlan(),
            teamName = "グリーンズ",
            allPlayers = samplePlayers(),
            includeBreaks = false
        )

        assertFalse(text.contains("給水休憩"))
        assertFalse(text.contains("昼食休憩"))
        // 給水休憩(09:30~09:40)を飛ばしても基礎ローテは09:40開始を維持
        assertTrue(text.contains("09:40~10:15 🔄"))
        assertTrue(text.contains("紅白戦"))
    }

    @Test
    fun generateHtml_escapesSpecialCharactersAndRespectsIncludeBreaks() {
        val xssPlan = samplePlan().copy(
            title = "<script>alert('x')</script>",
            location = "A&B \"球場\"",
            notes = "1 < 2 & 3 > 0"
        )
        val html = PracticePdfExporter.generateHtml(
            plan = xssPlan,
            teamName = "<b>チーム</b>",
            allPlayers = samplePlayers(),
            includeBreaks = false
        )

        assertFalse(html.contains("<script>alert('x')</script>"))
        assertTrue(html.contains("&lt;script&gt;alert(&#39;x&#39;)&lt;/script&gt;"))
        assertTrue(html.contains("&lt;b&gt;チーム&lt;/b&gt;"))
        assertTrue(html.contains("A&amp;B &quot;球場&quot;"))
        assertFalse(html.contains("給水休憩"))
        assertTrue(html.contains("午前の部"))
        assertTrue(html.contains("午後の部"))
        assertTrue(html.contains("基礎ローテ"))
        assertTrue(html.contains("紅白戦"))
    }
}
