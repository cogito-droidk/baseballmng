package com.example.baseballscoresheet.ui.practice

import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticeItem
import com.example.baseballscoresheet.data.PracticeItemType
import com.example.baseballscoresheet.data.PracticePreset
import com.example.baseballscoresheet.data.RotationGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PracticeUtilsTest {

    private fun player(
        id: Long,
        name: String,
        number: Int,
        grade: String,
        kana: String = name
    ) = Player(
        id = id,
        teamId = 1L,
        name = name,
        kana = kana,
        defaultUniformNumber = number,
        throwBat = "右投右打",
        grade = grade
    )

    @Test
    fun sortedByGradeAndNumber_ordersByGradeDescThenUniformNumberAsc() {
        val players = listOf(
            player(1L, "三年10番", 10, "3年"),
            player(2L, "六年5番", 5, "6年"),
            player(3L, "六年1番", 1, "6年"),
            player(4L, "学年なし2番", 2, ""),
            player(5L, "五年0番", 0, "5年"),
            player(6L, "五年3番", 3, "5年")
        )

        val sorted = players.sortedByGradeAndNumber()
        assertEquals(
            listOf(3L, 2L, 6L, 5L, 1L, 4L),
            sorted.map { it.id }
        )
    }

    @Test
    fun sortedByGradeAndNumber_placesPreEnrolledAfterFirstGradeAndBeforeUnset() {
        val players = listOf(
            player(1L, "未設定", 1, ""),
            player(2L, "未入団くん", Player.UNIFORM_NUMBER_NONE, Player.GRADE_PRE_ENROLLED),
            player(3L, "一年くん", 12, "1年")
        )

        val sorted = players.sortedByGradeAndNumber()
        assertEquals(listOf(3L, 2L, 1L), sorted.map { it.id })
        assertEquals("未入団くん", players[1].practiceDisplayName())
        assertEquals("#12 一年くん", players[2].practiceDisplayName())
    }

    @Test
    fun resolveCoachOptions_includesAbsentAssignedCoachSoItCanBeRemoved() {
        val options = resolveCoachOptions(
            availableCoaches = listOf("山田監督", "佐藤コーチ"),
            selectedCoaches = listOf("佐藤コーチ", "田中コーチ")
        )

        assertEquals(3, options.size)
        assertEquals(CoachOptionState("山田監督", isParticipating = true, isSelected = false), options[0])
        assertEquals(CoachOptionState("佐藤コーチ", isParticipating = true, isSelected = true), options[1])
        assertEquals(CoachOptionState("田中コーチ", isParticipating = false, isSelected = true), options[2])
        assertFalse(options[2].isParticipating)
        assertTrue(options[2].isSelected)
    }

    @Test
    fun copyRotationGroups_preservesPlayersAndGuests() {
        val source = listOf(
            RotationGroup("A班", listOf(1L, 2L), listOf("体験たろう")),
            RotationGroup("B班", listOf(3L), listOf("体験じろう"))
        )

        val copied = copyRotationGroups(source)
        assertEquals(2, copied.size)
        assertEquals(listOf(1L, 2L), copied[0].playerIds)
        assertEquals(listOf("体験たろう"), copied[0].customPlayerNames)
        assertEquals(listOf(3L), copied[1].playerIds)
        assertEquals(listOf("体験じろう"), copied[1].customPlayerNames)
    }

    @Test
    fun distributePlayersAndGuestsToGroups_distributesAllMembersEvenly() {
        val players = listOf(
            player(1L, "A", 1, "6年"),
            player(2L, "B", 2, "6年"),
            player(3L, "C", 3, "5年"),
            player(4L, "D", 4, "5年"),
            player(5L, "E", 5, "4年")
        )
        val guests = listOf("体験1", "体験2")

        val groups = distributePlayersAndGuestsToGroups(
            players = players,
            guestNames = guests,
            groupCount = 3,
            byGrade = true,
            random = Random(42)
        )

        assertEquals(3, groups.size)
        val allAssignedIds = groups.flatMap { it.playerIds }.toSet()
        val allAssignedGuests = groups.flatMap { it.customPlayerNames }.toSet()
        assertEquals(players.map { it.id }.toSet(), allAssignedIds)
        assertEquals(guests.toSet(), allAssignedGuests)

        // 総人数7名を3班に配分するので各班2〜3名
        val sizes = groups.map { it.playerIds.size + it.customPlayerNames.size }
        assertTrue(sizes.all { it in 2..3 })
    }

    @Test
    fun parseAndTogglePracticeCategories_supportsMultiSelectAndLegacyDefenseRunning() {
        assertEquals(listOf("守備", "走塁"), parsePracticeCategories("守備走塁"))
        assertEquals(listOf("守備", "攻撃", "走塁"), parsePracticeCategories("守備・攻撃・走塁"))

        // 複数選択の追加・標準順整形（攻撃 → 守備）
        val added = togglePracticeCategory("攻撃", "守備")
        assertEquals("攻撃・守備", added)

        // 複数選択からの解除
        val removed = togglePracticeCategory(added, "攻撃")
        assertEquals("守備", removed)

        // 最後の1件は解除されない
        val kept = togglePracticeCategory(removed, "守備")
        assertEquals("守備", kept)
    }

    @Test
    fun matchesPracticePresetFilter_handlesAllRotationAndMultiCategories() {
        val mixPreset = PracticePreset(
            id = 1L,
            title = "3ヶ所MIX",
            durationMinutes = 10,
            category = "守備・攻撃",
            type = PracticeItemType.ROTATION,
            rounds = 3
        )
        val breakPreset = PracticePreset(
            id = 2L,
            title = "給水",
            durationMinutes = 5,
            category = "休憩",
            type = PracticeItemType.GENERAL
        )

        assertTrue(matchesPracticePresetFilter(mixPreset, "すべて"))
        assertTrue(matchesPracticePresetFilter(mixPreset, "ローテ"))
        assertTrue(matchesPracticePresetFilter(mixPreset, "守備"))
        assertTrue(matchesPracticePresetFilter(mixPreset, "攻撃"))
        assertFalse(matchesPracticePresetFilter(mixPreset, "走塁"))
        assertFalse(matchesPracticePresetFilter(breakPreset, "ローテ"))
        assertTrue(matchesPracticePresetFilter(breakPreset, "休憩"))
    }

    @Test
    fun assignCoachesEvenlyRandom_distributesCoachesEvenlyAcrossStations() {
        val coaches = listOf("Aコーチ", "Bコーチ", "Cコーチ", "Dコーチ", "Eコーチ")
        val assigned = assignCoachesEvenlyRandom(coaches, stationCount = 3, random = Random(7))

        assertEquals(3, assigned.size)
        assertEquals(coaches.toSet(), assigned.flatten().toSet())
        assertEquals(coaches.size, assigned.flatten().size)
        val counts = assigned.map { it.size }.sorted()
        assertEquals(listOf(1, 2, 2), counts)

        // コーチ数がステーション数より少ない場合は重複なく1名ずつ
        val fewer = assignCoachesEvenlyRandom(listOf("Aコーチ", "Bコーチ"), stationCount = 4, random = Random(7))
        assertEquals(4, fewer.size)
        assertEquals(setOf("Aコーチ", "Bコーチ"), fewer.flatten().toSet())
        assertEquals(listOf(0, 0, 1, 1), fewer.map { it.size }.sorted())
    }

    @Test
    fun resolveInsertIndexForPeriodTab_insertsAtEndOfActivePeriodTab() {
        val periods = listOf(
            PracticeSessionPeriod.MORNING,
            PracticeSessionPeriod.MORNING,
            PracticeSessionPeriod.LUNCH,
            PracticeSessionPeriod.AFTERNOON
        )
        // 午前の部タブ表示中は昼食の直前（午前の部の末尾）へ挿入
        assertEquals(2, resolveInsertIndexForPeriodTab(periods, effectivePeriodFilter = 1))
        // 午後の部タブ・すべて表示中は全体の末尾へ挿入
        assertEquals(4, resolveInsertIndexForPeriodTab(periods, effectivePeriodFilter = 2))
        assertEquals(4, resolveInsertIndexForPeriodTab(periods, effectivePeriodFilter = 0))
    }

    @Test
    fun findActivePracticeItem_detectsActiveItemAndRemainingMinutesAccurately() {
        val items = listOf(
            PracticeItem(
                id = "1",
                type = PracticeItemType.GENERAL,
                title = "アップ",
                category = "全体",
                durationMinutes = 20
            ),
            PracticeItem(
                id = "2",
                type = PracticeItemType.ROTATION,
                title = "ローテ",
                category = "攻撃",
                durationMinutes = 10,
                rounds = 2,
                restBetweenRoundsMinutes = 5 // 10 * 2 + 5 * (2 - 1) = 25分 -> 09:20〜09:45
            ),
            PracticeItem(
                id = "3",
                type = PracticeItemType.TWO_TEAM,
                title = "実戦形式",
                category = "試合",
                durationMinutes = 40 // 09:45〜10:25
            )
        )

        // 08:59 (開始前) -> null
        assertNull(findActivePracticeItem("2026-12-13", "09:00", items, "2026-12-13", 8 * 60 + 59))
        // 09:00ちょうど (1つ目の開始) -> index 0, 残り20分
        assertEquals(
            ActivePracticeItemStatus(itemIndex = 0, remainingMinutes = 20),
            findActivePracticeItem("2026-12-13", "09:00", items, "2026-12-13", 9 * 60)
        )
        // 09:19 -> index 0, 残り1分
        assertEquals(
            ActivePracticeItemStatus(itemIndex = 0, remainingMinutes = 1),
            findActivePracticeItem("2026-12-13", "09:00", items, "2026-12-13", 9 * 60 + 19)
        )
        // 09:20ちょうど (1つ目終了・2つ目のローテ開始) -> index 1, 残り25分
        assertEquals(
            ActivePracticeItemStatus(itemIndex = 1, remainingMinutes = 25),
            findActivePracticeItem("2026-12-13", "09:00", items, "2026-12-13", 9 * 60 + 20)
        )
        // 09:35 (ローテ途中) -> index 1, 残り10分
        assertEquals(
            ActivePracticeItemStatus(itemIndex = 1, remainingMinutes = 10),
            findActivePracticeItem("2026-12-13", "09:00", items, "2026-12-13", 9 * 60 + 35)
        )
        // 09:45 (3つ目開始) -> index 2, 残り40分
        assertEquals(
            ActivePracticeItemStatus(itemIndex = 2, remainingMinutes = 40),
            findActivePracticeItem("2026-12-13", "09:00", items, "2026-12-13", 9 * 60 + 45)
        )
        // 10:25 (全終了ちょうど) -> null
        assertNull(findActivePracticeItem("2026-12-13", "09:00", items, "2026-12-13", 10 * 60 + 25))
        // 別の日付 -> null
        assertNull(findActivePracticeItem("2026-12-13", "09:00", items, "2026-12-14", 9 * 60 + 10))
        // 不正な時刻文字列 -> null
        assertNull(findActivePracticeItem("2026-12-13", "invalid", items, "2026-12-13", 9 * 60 + 10))
    }

    @Test
    fun calculatePracticeItemDurationMinutes_doesNotOffsetDurationWithNegativeRest() {
        val item = PracticeItem(
            id = "rot-neg-rest",
            title = "打撃ローテ",
            type = PracticeItemType.ROTATION,
            durationMinutes = 10,
            restBetweenRoundsMinutes = -5,
            rounds = 3
        )
        assertEquals(30, calculatePracticeItemDurationMinutes(item))
    }

    @Test
    fun groupLabelForIndex_handles27OrMoreGroupsWithoutSymbols() {
        assertEquals("A班", groupLabelForIndex(0))
        assertEquals("Z班", groupLabelForIndex(25))
        assertEquals("第27班", groupLabelForIndex(26))
        assertEquals("第28班", groupLabelForIndex(27))

        val groups = distributePlayersAndGuestsToGroups(
            players = emptyList(),
            guestNames = emptyList(),
            groupCount = 28,
            byGrade = false
        )
        assertEquals("Z班", groups[25].groupName)
        assertEquals("第27班", groups[26].groupName)
        assertEquals("第28班", groups[27].groupName)
    }

    @Test
    fun calculateRotationTotalMinutes_countsRestRoundsMinusOneAndClamps() {
        assertEquals(25, calculateRotationTotalMinutes(durationMinutes = 10, restBetweenRoundsMinutes = 5, rounds = 2))
        assertEquals(10, calculateRotationTotalMinutes(durationMinutes = 10, restBetweenRoundsMinutes = 5, rounds = 1))
        assertEquals(10, calculateRotationTotalMinutes(durationMinutes = 10, restBetweenRoundsMinutes = 5, rounds = 0))
        assertEquals(0, calculateRotationTotalMinutes(durationMinutes = -5, restBetweenRoundsMinutes = -3, rounds = 3))
    }

    @Test
    fun findActivePracticeItem_handlesOvernightWrapPastMidnight() {
        val items = listOf(PracticeItem(id = "1", title = "夜間整理", durationMinutes = 90))
        // 当日 00:30 は誤ヒットしないこと
        assertNull(
            findActivePracticeItem(
                planDate = "2026-06-01",
                startTime = "23:30",
                items = items,
                currentDateStr = "2026-06-01",
                currentMinuteOfDay = 30
            )
        )
        // 翌日（planDate + 1日）の 00:30 にヒットすること
        val status = findActivePracticeItem(
            planDate = "2026-06-01",
            startTime = "23:30",
            items = items,
            currentDateStr = "2026-06-02",
            currentMinuteOfDay = 30
        )
        assertEquals(0, status?.itemIndex)
        assertEquals(30, status?.remainingMinutes)
    }

    @Test
    fun extractGradeNumber_offsetsJuniorHighAboveElementary() {
        val elem6 = Player(id = 1L, teamId = 1L, name = "小6", kana = "", defaultUniformNumber = 1, throwBat = "右投右打", grade = "小6")
        val jh1 = Player(id = 2L, teamId = 1L, name = "中1", kana = "", defaultUniformNumber = 2, throwBat = "右投右打", grade = "中1")
        val jh3 = Player(id = 3L, teamId = 1L, name = "中3", kana = "", defaultUniformNumber = 3, throwBat = "右投右打", grade = "中3")
        assertTrue(jh1.extractGradeNumber() > elem6.extractGradeNumber())
        assertEquals(7, jh1.extractGradeNumber())
        assertEquals(9, jh3.extractGradeNumber())
    }
}
