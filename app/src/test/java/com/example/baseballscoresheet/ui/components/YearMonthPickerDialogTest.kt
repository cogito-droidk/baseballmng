package com.example.baseballscoresheet.ui.components

import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class YearMonthPickerDialogTest {

    @Test
    fun resolveInitialYearMonth_parsesValidAndSlashFormats() {
        assertEquals(2026 to 4, resolveInitialYearMonth("2026-04"))
        assertEquals(2026 to 4, resolveInitialYearMonth("2026/4"))
        assertEquals(2027 to 3, resolveInitialYearMonth(" 2027-03 "))
    }

    @Test
    fun resolveInitialYearMonth_fallsBackToCalendarWhenEmptyOrInvalid() {
        val cal = Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
        }
        assertEquals(2026 to 12, resolveInitialYearMonth("", cal))
        assertEquals(2026 to 12, resolveInitialYearMonth("2026-13", cal))
        assertEquals(2026 to 12, resolveInitialYearMonth("invalid", cal))
    }

    @Test
    fun formatYearMonth_formatsZeroPaddedAndClampsBounds() {
        assertEquals("2026-04", formatYearMonth(2026, 4))
        assertEquals("2026-12", formatYearMonth(2026, 12))
        assertEquals("1900-01", formatYearMonth(1800, 0))
        assertEquals("2999-12", formatYearMonth(3500, 15))
    }

    @Test
    fun normalizeYearMonthForPicker_delegatesToSeasonLogic() {
        assertEquals("2026-04", normalizeYearMonthForPicker("2026/4"))
        assertEquals("2026-11", normalizeYearMonthForPicker("2026-11"))
        assertNull(normalizeYearMonthForPicker(""))
        assertNull(normalizeYearMonthForPicker("2026-00"))
        assertNull(normalizeYearMonthForPicker("2026-13"))
        assertNull(normalizeYearMonthForPicker("abc"))
    }

    @Test
    fun validateDateRangeOrder_detectsReversedRangesOnly() {
        assertNull(validateDateRangeOrder("2026-04-01", "2026-04-01"))
        assertNull(validateDateRangeOrder("2026-04-01", "2026-04-30"))
        assertNull(validateDateRangeOrder("", "2026-04-30"))
        assertNull(validateDateRangeOrder("2026-04-01", ""))
        assertNotNull(validateDateRangeOrder("2026-05-01", "2026-04-30"))
    }
}
