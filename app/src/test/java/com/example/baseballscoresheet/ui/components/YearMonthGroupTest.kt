package com.example.baseballscoresheet.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class YearMonthGroupTest {

    private data class DummyRecord(val id: Long, val date: String)

    @Test
    fun extractAndFormatYearMonth_handlesStandardAndInvalidDates() {
        assertEquals("2026-12", extractYearMonthKey("2026-12-03"))
        assertEquals("2026-04", extractYearMonthKey("2026/4/5"))
        assertEquals("0000-00", extractYearMonthKey(""))

        assertEquals("2026年12月", formatYearMonthLabel("2026-12"))
        assertEquals("2026年4月", formatYearMonthLabel("2026-04"))
        assertEquals("日付未設定", formatYearMonthLabel("0000-00"))
    }

    @Test
    fun groupByYearMonthDesc_ordersNewestMonthAndDateFirst() {
        val records = listOf(
            DummyRecord(1L, "2026-11-10"),
            DummyRecord(2L, "2026-12-01"),
            DummyRecord(3L, "2026-12-15"),
            DummyRecord(4L, "2026-11-28"),
            DummyRecord(5L, "")
        )

        val grouped = records.groupByYearMonthDesc { it.date }
        assertEquals(listOf("2026-12", "2026-11", "0000-00"), grouped.map { it.key })
        assertEquals(listOf("2026年12月", "2026年11月", "日付未設定"), grouped.map { it.label })
        assertEquals(listOf(3L, 2L), grouped[0].items.map { it.id })
        assertEquals(listOf(4L, 1L), grouped[1].items.map { it.id })
        assertEquals(listOf(5L), grouped[2].items.map { it.id })
    }

    @Test
    fun extractAndGroup_supportsDotAndKanjiDatesRejectsInvalidMonthsAndSortsDaysNumerically() {
        assertEquals("2026-04", extractYearMonthKey("2026.04.15"))
        assertEquals("2026-04", extractYearMonthKey("2026年4月15日"))
        assertEquals("0000-00", extractYearMonthKey("2025-00-01"))
        assertEquals("0000-00", extractYearMonthKey("2025-13-01"))

        val records = listOf(
            DummyRecord(1L, "2026-04-5"),
            DummyRecord(2L, "2026-04-24"),
            DummyRecord(3L, "2026年4月15日")
        )
        val grouped = records.groupByYearMonthDesc { it.date }
        assertEquals(listOf("2026-04"), grouped.map { it.key })
        assertEquals(listOf(2L, 3L, 1L), grouped[0].items.map { it.id })
    }

    @Test
    fun extractYearMonthKey_enforcesBoundariesAndYearRange() {
        assertEquals("0000-00", extractYearMonthKey("12026-04-01"))
        assertEquals("0000-00", extractYearMonthKey("2026-041"))
        assertEquals("0000-00", extractYearMonthKey("1899-12-31"))
        assertEquals("0000-00", extractYearMonthKey("3000-01-01"))
        assertEquals("2026-04", extractYearMonthKey("2026-04-01"))
    }
}
