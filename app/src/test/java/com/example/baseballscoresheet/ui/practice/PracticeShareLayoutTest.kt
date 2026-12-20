package com.example.baseballscoresheet.ui.practice

import com.example.baseballscoresheet.data.PracticeItem
import com.example.baseballscoresheet.data.PracticeItemType
import com.example.baseballscoresheet.data.PracticePlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticeShareLayoutTest {

    private fun planWithItems(
        startTime: String = "09:00",
        items: List<PracticeItem>
    ) = PracticePlan(
        id = 1L,
        teamId = 1L,
        date = "2026-05-03",
        title = "練習計画",
        startTime = startTime,
        items = items
    )

    @Test
    fun fullDayWithLunch_defaultsToWideLayout() {
        val plan = planWithItems(
            startTime = "09:00",
            items = listOf(
                PracticeItem(id = "1", title = "アップ", durationMinutes = 60),
                PracticeItem(id = "2", title = "昼食", category = "休憩", durationMinutes = 45),
                PracticeItem(id = "3", title = "紅白戦", type = PracticeItemType.TWO_TEAM, category = "試合", durationMinutes = 90)
            )
        )
        assertTrue(shouldDefaultToWideShareLayout(plan))
    }

    @Test
    fun fullDayWithoutLunchItem_crossingNoon_defaultsToWideLayout() {
        val plan = planWithItems(
            startTime = "09:00",
            items = listOf(
                PracticeItem(id = "1", title = "午前ノック", durationMinutes = 180), // 09:00-12:00
                PracticeItem(id = "2", title = "午後バッティング", durationMinutes = 120) // 12:00-14:00
            )
        )
        assertTrue(shouldDefaultToWideShareLayout(plan))
    }

    @Test
    fun halfDayMorningOnly_defaultsToPortraitLayout() {
        val plan = planWithItems(
            startTime = "09:00",
            items = listOf(
                PracticeItem(id = "1", title = "アップ", durationMinutes = 30),
                PracticeItem(id = "2", title = "キャッチボール", durationMinutes = 30),
                PracticeItem(id = "3", title = "ノック", durationMinutes = 60)
            )
        )
        assertFalse(shouldDefaultToWideShareLayout(plan))
    }

    @Test
    fun halfDayAfternoonOnly_defaultsToPortraitLayout() {
        val plan = planWithItems(
            startTime = "13:00",
            items = listOf(
                PracticeItem(id = "1", title = "アップ", durationMinutes = 30),
                PracticeItem(id = "2", title = "紅白戦", type = PracticeItemType.TWO_TEAM, category = "試合", durationMinutes = 90)
            )
        )
        assertFalse(shouldDefaultToWideShareLayout(plan))
    }

    @Test
    fun singleItemOrEmpty_defaultsToPortraitLayout() {
        assertFalse(shouldDefaultToWideShareLayout(planWithItems(items = emptyList())))
        assertFalse(
            shouldDefaultToWideShareLayout(
                planWithItems(
                    items = listOf(PracticeItem(id = "1", title = "紅白戦", durationMinutes = 180))
                )
            )
        )
    }

    @Test
    fun calculatePracticeItemSchedule_handlesRotationAndGeneral() {
        val items = listOf(
            PracticeItem(id = "1", title = "アップ", durationMinutes = 20),
            PracticeItem(
                id = "2",
                title = "ローテ",
                type = PracticeItemType.ROTATION,
                durationMinutes = 15,
                rounds = 3,
                restBetweenRoundsMinutes = 5
            )
        )
        val schedule = calculatePracticeItemSchedule("09:00", items)
        assertEquals(2, schedule.size)
        assertEquals("09:00〜09:20", schedule[0].second)
        assertEquals(20, schedule[0].third)
        assertEquals("09:20〜10:20", schedule[1].second)
        assertEquals(60, schedule[1].third)
    }
}
