package com.example.baseballscoresheet.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class DeleteConfirmFormatterTest {

    @Test
    fun formatDate_normalizesIsoDateAndHandlesEdgeCases() {
        assertEquals("2026/05/03", DeleteConfirmFormatter.formatDate("2026-05-03"))
        assertEquals("2026/05/03", DeleteConfirmFormatter.formatDate(" 2026-5-3 "))
        assertEquals("2026/05/03", DeleteConfirmFormatter.formatDate("2026/05/03"))
        assertEquals("", DeleteConfirmFormatter.formatDate("   "))
        assertEquals("春季大会", DeleteConfirmFormatter.formatDate("春季大会"))
    }

    @Test
    fun formatEpochDateTime_formatsWithExplicitTimeZone() {
        // 2026-05-03T01:30:00Z -> 2026/05/03 10:30 (Asia/Tokyo)
        val utcMillis = 1777771800000L
        assertEquals(
            "2026/05/03 10:30",
            DeleteConfirmFormatter.formatEpochDateTime(utcMillis, TimeZone.getTimeZone("Asia/Tokyo"))
        )
    }

    @Test
    fun forGame_includesDateAndMatchupWithoutNullLiteral() {
        val full = DeleteConfirmFormatter.forGame(
            date = "2026-05-03",
            visitorTeamName = "青葉サンダース",
            homeTeamName = "桜イーグルス"
        )
        assertEquals("試合履歴の削除", full.title)
        assertEquals("削除", full.confirmLabel)
        assertTrue(full.message.contains("2026/05/03 青葉サンダース vs 桜イーグルス"))
        assertFalse(full.message.contains("null"))

        val singleSide = DeleteConfirmFormatter.forGame(
            date = "2026-05-03",
            visitorTeamName = null,
            homeTeamName = "桜イーグルス"
        )
        assertTrue(singleSide.message.contains("2026/05/03 vs 桜イーグルス"))
        assertFalse(singleSide.message.contains("null"))

        val empty = DeleteConfirmFormatter.forGame(
            date = "",
            visitorTeamName = null,
            homeTeamName = null
        )
        assertTrue(empty.message.contains("この試合履歴を削除しますか？"))
    }

    @Test
    fun forManualGame_usesMemoOrSourceFallback() {
        val withMemo = DeleteConfirmFormatter.forManualGame(
            date = "2026-05-03",
            memo = "練習試合 桜戦",
            sourceLabel = null
        )
        assertEquals("成績データの削除", withMemo.title)
        assertTrue(withMemo.message.contains("「2026/05/03 練習試合 桜戦」"))

        val csv = DeleteConfirmFormatter.forManualGame(
            date = "2026-05-03",
            memo = "",
            sourceLabel = "csv_import"
        )
        assertTrue(csv.message.contains("「2026/05/03 CSV取り込み」"))

        val simple = DeleteConfirmFormatter.forManualGame(
            date = "",
            memo = "  ",
            sourceLabel = null
        )
        assertTrue(simple.message.contains("「簡易試合登録」"))
    }

    @Test
    fun forUmpireHistory_includesDateAndTitleOrMatchup() {
        val withTitle = DeleteConfirmFormatter.forUmpireHistory(
            dateText = "2026/05/03 10:30",
            title = "練習試合 第1試合",
            visitorTeamName = "青葉",
            homeTeamName = "桜"
        )
        assertEquals("試合カウント履歴の削除", withTitle.title)
        assertTrue(withTitle.message.contains("「2026/05/03 10:30 練習試合 第1試合」"))

        val withTeamsOnly = DeleteConfirmFormatter.forUmpireHistory(
            dateText = "2026/05/03 10:30",
            title = "",
            visitorTeamName = "青葉",
            homeTeamName = "桜"
        )
        assertTrue(withTeamsOnly.message.contains("「2026/05/03 10:30 青葉 vs 桜」"))

        val dateOnly = DeleteConfirmFormatter.forUmpireHistory(
            dateText = "2026/05/03 10:30",
            title = "",
            visitorTeamName = "",
            homeTeamName = ""
        )
        assertTrue(dateOnly.message.contains("「2026/05/03 10:30」の試合履歴を削除しますか？"))
    }

    @Test
    fun forAttendanceRecord_includesDateAndTitle() {
        val both = DeleteConfirmFormatter.forAttendanceRecord("2026-05-03", "午前練習")
        assertEquals("出欠レコードの削除", both.title)
        assertTrue(both.message.contains("「2026/05/03 午前練習」"))

        val dateOnly = DeleteConfirmFormatter.forAttendanceRecord("2026-05-03", "")
        assertTrue(dateOnly.message.contains("「2026/05/03」の出欠レコードを削除しますか？"))

        val titleOnly = DeleteConfirmFormatter.forAttendanceRecord("", "体験会")
        assertTrue(titleOnly.message.contains("「体験会」を削除しますか？"))

        val empty = DeleteConfirmFormatter.forAttendanceRecord("", "")
        assertTrue(empty.message.contains("この出欠レコードを削除しますか？"))
    }

    @Test
    fun forDispatchPlan_andVehicle_includeDatePlanDestinationAndVehicleName() {
        val withTitle = DeleteConfirmFormatter.forDispatchPlan(
            date = "2026-05-03",
            title = "市民球場 遠征",
            destination = "市民球場"
        )
        assertEquals("配車プランの削除", withTitle.title)
        assertTrue(withTitle.message.contains("「2026/05/03 市民球場 遠征」"))

        val fallbackDestination = DeleteConfirmFormatter.forDispatchPlan(
            date = "2026-05-03",
            title = "",
            destination = "河川敷グラウンド"
        )
        assertTrue(fallbackDestination.message.contains("「2026/05/03 河川敷グラウンド」"))

        val dateOnly = DeleteConfirmFormatter.forDispatchPlan(
            date = "2026-05-03",
            title = "",
            destination = ""
        )
        assertTrue(dateOnly.message.contains("「2026/05/03」の配車プランを削除しますか？"))

        val vehicle = DeleteConfirmFormatter.forVehicle("田中家 セレナ")
        assertEquals("車両の削除", vehicle.title)
        assertTrue(vehicle.message.contains("「田中家 セレナ」を車両マスタから削除しますか？"))

        val blankVehicle = DeleteConfirmFormatter.forVehicle(" ")
        assertTrue(blankVehicle.message.contains("この車両を車両マスタから削除しますか？"))
    }

    @Test
    fun forPracticePlan_andDrillNote_includeDateAndName() {
        val plan = DeleteConfirmFormatter.forPracticePlan("2026-05-03", "守備強化メニュー")
        assertEquals("練習計画の削除", plan.title)
        assertTrue(plan.message.contains("「2026/05/03 守備強化メニュー」"))

        val planDateOnly = DeleteConfirmFormatter.forPracticePlan("2026-05-03", "")
        assertTrue(planDateOnly.message.contains("「2026/05/03」の練習計画を削除しますか？"))

        val drill = DeleteConfirmFormatter.forDrillNote("ゴロ捕球の基本ステップ")
        assertEquals("練習ドリルノートの削除", drill.title)
        assertTrue(drill.message.contains("「ゴロ捕球の基本ステップ」を削除しますか？"))

        val blankDrill = DeleteConfirmFormatter.forDrillNote("")
        assertTrue(blankDrill.message.contains("この練習ドリルノートを削除しますか？"))
    }

    @Test
    fun forLineupPlan_includesDateAndTitle() {
        val both = DeleteConfirmFormatter.forLineupPlan("2026-05-03", "春季大会 1回戦")
        assertEquals("スタメンプランの削除", both.title)
        assertTrue(both.message.contains("「2026/05/03 春季大会 1回戦」"))

        val dateOnly = DeleteConfirmFormatter.forLineupPlan("2026-05-03", "")
        assertTrue(dateOnly.message.contains("「2026/05/03」のスタメンプランを削除しますか？"))

        val titleOnly = DeleteConfirmFormatter.forLineupPlan("", "基本オーダー")
        assertTrue(titleOnly.message.contains("「基本オーダー」を削除しますか？"))
    }

    @Test
    fun forTeamSeasonDivisionAndCustomMetric_includeTargetName() {
        val opponent = DeleteConfirmFormatter.forOpponentTeam("桜イーグルス")
        assertEquals("相手チームの削除", opponent.title)
        assertTrue(opponent.message.contains("「桜イーグルス」を相手チーム一覧から削除しますか？"))

        val season = DeleteConfirmFormatter.forSeason("2026年度")
        assertEquals("年度別名簿の削除", season.title)
        assertTrue(season.message.contains("「2026年度」の年度別名簿を削除しますか？"))

        val division = DeleteConfirmFormatter.forDivision("Aチーム")
        assertEquals("部門の削除", division.title)
        assertTrue(division.message.contains("「Aチーム」を削除しますか？"))

        val metric = DeleteConfirmFormatter.forCustomMetric("OPS+")
        assertEquals("カスタム指標の削除", metric.title)
        assertTrue(metric.message.contains("「OPS+」を削除しますか？"))
    }

    @Test
    fun forPlayer_includesNameAndUniformNumber() {
        val withUniform = DeleteConfirmFormatter.forPlayer("山田 太郎", 10)
        assertEquals("選手の削除", withUniform.title)
        assertTrue(withUniform.message.contains("「山田 太郎（背番号 10）」"))

        val withoutUniform = DeleteConfirmFormatter.forPlayer("鈴木 花子", -1)
        assertTrue(withoutUniform.message.contains("「鈴木 花子」"))
        assertFalse(withoutUniform.message.contains("背番号"))

        val seasonRemove = DeleteConfirmFormatter.forPlayerSeasonRemove(
            name = "山田 太郎",
            uniformNumber = 10,
            seasonName = "2026年度",
            isActiveInSeason = true
        )
        assertEquals("2026年度から外す", seasonRemove.confirmLabel)
        assertTrue(seasonRemove.message.contains("「山田 太郎（背番号 10）」を「2026年度」から外しますか？"))

        val inactiveRemove = DeleteConfirmFormatter.forPlayerSeasonRemove(
            name = "山田 太郎",
            uniformNumber = 0,
            seasonName = "2026年度",
            isActiveInSeason = false
        )
        assertEquals("完全削除へ", inactiveRemove.confirmLabel)
        assertTrue(inactiveRemove.message.contains("「山田 太郎（背番号 0）」"))

        val permanent = DeleteConfirmFormatter.forPlayerPermanentDelete("山田 太郎", 10)
        assertEquals("選手の完全削除", permanent.title)
        assertEquals("完全に削除", permanent.confirmLabel)
        assertTrue(permanent.message.contains("「山田 太郎（背番号 10）」"))
    }

    @Test
    fun forCoach_includesNameAndRole() {
        val seasonRemove = DeleteConfirmFormatter.forCoachSeasonRemove(
            name = "佐藤 一郎",
            role = "監督",
            seasonName = "2026年度",
            isActiveInSeason = true
        )
        assertEquals("2026年度から外す", seasonRemove.confirmLabel)
        assertTrue(seasonRemove.message.contains("「佐藤 一郎（監督）」を「2026年度」から外しますか？"))

        val withoutRole = DeleteConfirmFormatter.forCoachPermanentDelete("佐藤 一郎", "")
        assertEquals("指導者の完全削除", withoutRole.title)
        assertEquals("完全に削除", withoutRole.confirmLabel)
        assertTrue(withoutRole.message.contains("「佐藤 一郎」"))
        assertFalse(withoutRole.message.contains("（）"))
    }
}
