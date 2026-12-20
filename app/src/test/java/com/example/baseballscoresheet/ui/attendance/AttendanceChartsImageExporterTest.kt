package com.example.baseballscoresheet.ui.attendance

import com.example.baseballscoresheet.data.AttendanceStatsLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AttendanceChartsImageExporterTest {

    private fun sampleMember(id: Long, name: String, subLabel: String = ""): AttendanceStatsLogic.MemberAttendanceStat {
        return AttendanceStatsLogic.MemberAttendanceStat(
            id = id,
            name = name,
            subLabel = subLabel,
            presentCount = 4,
            absentCount = 1,
            undecidedCount = 0,
            rate = 0.8f,
            rosterIndex = 0
        )
    }

    @Test
    fun resolveMemberDisplayName_handlesAnonymizationConsistently() {
        val playerWithNumber = sampleMember(1L, "山田 太郎", "#10 6年")
        val playerWithoutNumber = sampleMember(2L, "鈴木 次郎", "5年")
        val coach = sampleMember(3L, "高橋 監督", "監督")

        // 匿名化ON：選手は背番号ありで "#10"、なしで "選手2"（StatsExporter と同一規則）
        assertEquals(
            "#10",
            AttendanceChartsImageExporter.resolveMemberDisplayName(
                stat = playerWithNumber,
                uniformNumber = 10,
                fallbackIndex = 0,
                forCoach = false,
                anonymizeNames = true
            )
        )
        assertEquals(
            "選手2",
            AttendanceChartsImageExporter.resolveMemberDisplayName(
                stat = playerWithoutNumber,
                uniformNumber = -1,
                fallbackIndex = 1,
                forCoach = false,
                anonymizeNames = true
            )
        )
        // 匿名化ON：指導者は "指導者1"
        assertEquals(
            "指導者1",
            AttendanceChartsImageExporter.resolveMemberDisplayName(
                stat = coach,
                uniformNumber = null,
                fallbackIndex = 0,
                forCoach = true,
                anonymizeNames = true
            )
        )

        // 匿名化OFF：氏名そのまま（subLabel側で背番号を出すため重複しない）
        assertEquals(
            "山田 太郎",
            AttendanceChartsImageExporter.resolveMemberDisplayName(
                stat = playerWithNumber,
                uniformNumber = 10,
                fallbackIndex = 0,
                forCoach = false,
                anonymizeNames = false
            )
        )
    }

    @Test
    fun selectTrendPointsForImage_capsToLatestMaxBars() {
        val points = (1..15).map { idx ->
            AttendanceStatsLogic.AttendanceTrendPoint(
                key = "k$idx",
                label = "4/$idx",
                title = "練習$idx",
                presentCount = 10,
                absentCount = 2,
                undecidedCount = 1,
                rate = 10f / 12f
            )
        }
        val selected = AttendanceChartsImageExporter.selectTrendPointsForImage(points, maxBars = 12)
        assertEquals(12, selected.size)
        assertEquals("k4", selected.first().key)
        assertEquals("k15", selected.last().key)

        val small = AttendanceChartsImageExporter.selectTrendPointsForImage(points.take(5), maxBars = 12)
        assertEquals(5, small.size)
    }

    @Test
    fun computeImageHeight_scalesWithMemberListOption() {
        val withoutMembers = AttendanceChartsImageExporter.computeImageHeight(
            trendCount = 6,
            memberCount = 12,
            includeMemberList = false
        )
        val withMembers = AttendanceChartsImageExporter.computeImageHeight(
            trendCount = 6,
            memberCount = 12,
            includeMemberList = true
        )
        assertTrue(withoutMembers >= 640)
        assertTrue(withMembers > withoutMembers)
    }
}
