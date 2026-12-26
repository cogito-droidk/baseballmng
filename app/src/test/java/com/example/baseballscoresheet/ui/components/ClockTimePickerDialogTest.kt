package com.example.baseballscoresheet.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClockTimePickerDialogTest {

    @Test
    fun parseHourMinuteOrNull_parsesValidTimes() {
        assertEquals(0 to 0, parseHourMinuteOrNull("00:00"))
        assertEquals(9 to 5, parseHourMinuteOrNull("9:5"))
        assertEquals(9 to 30, parseHourMinuteOrNull(" 09:30 "))
        assertEquals(23 to 59, parseHourMinuteOrNull("23:59"))
    }

    @Test
    fun parseHourMinuteOrNull_rejectsInvalidTimes() {
        assertNull(parseHourMinuteOrNull(null))
        assertNull(parseHourMinuteOrNull(""))
        assertNull(parseHourMinuteOrNull("24:00"))
        assertNull(parseHourMinuteOrNull("12:60"))
        assertNull(parseHourMinuteOrNull("-1:10"))
        assertNull(parseHourMinuteOrNull("09-30"))
        assertNull(parseHourMinuteOrNull("invalid"))
    }

    @Test
    fun formatHourMinute_zeroPadsAndClamps() {
        assertEquals("00:00", formatHourMinute(0, 0))
        assertEquals("09:05", formatHourMinute(9, 5))
        assertEquals("23:59", formatHourMinute(23, 59))
        assertEquals("00:00", formatHourMinute(-1, -5))
        assertEquals("23:59", formatHourMinute(29, 99))
    }

    @Test
    fun resolveInitialHourMinute_fallsBackToDefaultWhenInvalid() {
        assertEquals(14 to 15, resolveInitialHourMinute("14:15", defaultHour = 9, defaultMinute = 0))
        assertEquals(9 to 0, resolveInitialHourMinute("", defaultHour = 9, defaultMinute = 0))
        assertEquals(10 to 30, resolveInitialHourMinute("bad", defaultHour = 10, defaultMinute = 30))
    }
}
