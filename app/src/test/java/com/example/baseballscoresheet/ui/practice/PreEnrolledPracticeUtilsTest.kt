package com.example.baseballscoresheet.ui.practice

import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.RotationGroup
import org.junit.Assert.assertEquals
import org.junit.Test

class PreEnrolledPracticeUtilsTest {

    private fun player(id: Long, name: String, grade: String): Player {
        return Player(
            id = id,
            teamId = 1L,
            name = name,
            kana = name,
            defaultUniformNumber = id.toInt(),
            throwBat = "右投右打",
            grade = grade
        )
    }

    @Test
    fun filterRegularParticipatingPlayerIds_excludesPreEnrolled() {
        val p1 = player(1L, "太郎", "6年")
        val p2 = player(2L, "次郎", "5年")
        val pre = player(3L, "未入団くん", Player.GRADE_PRE_ENROLLED)

        val result = filterRegularParticipatingPlayerIds(
            participatingPlayerIds = listOf(1L, 2L, 3L),
            allPlayers = listOf(p1, p2, pre)
        )
        assertEquals(listOf(1L, 2L), result)
    }

    @Test
    fun calculateRotationUnassignedCount_ignoresUnassignedPreEnrolled() {
        val p1 = player(1L, "太郎", "6年")
        val p2 = player(2L, "次郎", "5年")
        val pre = player(3L, "未入団くん", Player.GRADE_PRE_ENROLLED)

        val groups = listOf(
            RotationGroup(groupName = "A班", playerIds = listOf(1L)),
            RotationGroup(groupName = "B班", playerIds = listOf(2L))
        )

        // 未入団メンバー(id=3)がどの班にも入っていなくても未割当は0名
        val unassigned = calculateRotationUnassignedCount(
            targetPlayers = listOf(p1, p2, pre),
            guestPlayerNames = emptyList(),
            groups = groups
        )
        assertEquals(0, unassigned)
    }

    @Test
    fun calculateRotationUnassignedCount_countsRegularAndGuestOnly() {
        val p1 = player(1L, "太郎", "6年")
        val p2 = player(2L, "次郎", "5年")
        val pre = player(3L, "未入団くん", Player.GRADE_PRE_ENROLLED)

        val groups = listOf(
            RotationGroup(groupName = "A班", playerIds = listOf(1L))
        )

        // p2(通常選手) + 体験生1名 = 2名が未割当（preは含めない）
        val unassigned = calculateRotationUnassignedCount(
            targetPlayers = listOf(p1, p2, pre),
            guestPlayerNames = listOf("体験花子"),
            groups = groups
        )
        assertEquals(2, unassigned)
    }

    @Test
    fun buildTrialAndPreEnrolledSummary_handlesPreEnrolledAndGuests() {
        val regular = player(1L, "太郎", "6年")
        val pre = player(3L, "未入団くん", Player.GRADE_PRE_ENROLLED)

        // 未入団のみ（出欠メモ付き）
        val preOnly = buildTrialAndPreEnrolledSummary(
            participatingPlayerIds = listOf(1L, 3L),
            allPlayers = listOf(regular, pre),
            guestPlayerNames = emptyList(),
            playerAttendances = mapOf(3L to "午前のみ")
        )
        assertEquals("未入団参加 (1名): 未入団くん(午前のみ)", preOnly?.toBannerText())
        assertEquals("🌟 未入団参加 (1名): 未入団くん(午前のみ)", preOnly?.toBannerText(includeEmoji = true))

        // 体験生＋未入団の両方
        val both = buildTrialAndPreEnrolledSummary(
            participatingPlayerIds = listOf(1L, 3L),
            allPlayers = listOf(regular, pre),
            guestPlayerNames = listOf("体験花子")
        )
        assertEquals("体験・未入団 (2名): 体験花子・未入団くん", both?.toBannerText())
        assertEquals("🌟 体験・未入団 (2名): 体験花子・未入団くん", both?.toBannerText(includeEmoji = true))

        // 体験生のみ
        val guestOnly = buildTrialAndPreEnrolledSummary(
            participatingPlayerIds = listOf(1L),
            allPlayers = listOf(regular, pre),
            guestPlayerNames = listOf("体験花子")
        )
        assertEquals("体験生 (1名): 体験花子", guestOnly?.toBannerText())
        assertEquals("🌟 体験生 (1名): 体験花子", guestOnly?.toBannerText(includeEmoji = true))
    }

    @Test
    fun filterRegularParticipatingPlayerIds_excludesDeletedOrphanIds() {
        val regular = Player(id = 1L, teamId = 10L, name = "正規", kana = "", defaultUniformNumber = 1, throwBat = "右投右打", defaultPosition = "投手", isActive = true)
        val result = filterRegularParticipatingPlayerIds(
            participatingPlayerIds = listOf(1L, 999L),
            allPlayers = listOf(regular)
        )
        assertEquals(listOf(1L), result)
    }
}
