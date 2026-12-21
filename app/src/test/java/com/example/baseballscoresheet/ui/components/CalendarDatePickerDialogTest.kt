package com.example.baseballscoresheet.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CalendarDatePickerDialogTest {

    @Test
    fun parseAndFormatIsoDate_roundTripsWithoutTimezoneShift() {
        val original = "2026-04-01"
        val millis = parseIsoDateToUtcMillis(original)
        assertNotNull(millis)
        assertEquals(original, formatUtcMillisToIsoDate(millis!!))
    }

    @Test
    fun parseIsoDate_returnsNullForInvalidInputs() {
        assertNull(parseIsoDateToUtcMillis(""))
        assertNull(parseIsoDateToUtcMillis("2026/04/01"))
        assertNull(parseIsoDateToUtcMillis("2026-13-01"))
        assertNull(parseIsoDateToUtcMillis("2026-02-29"))
        assertNull(parseIsoDateToUtcMillis("2026-04-31"))
        assertNull(parseIsoDateToUtcMillis("invalid"))
        assertNotNull(parseIsoDateToUtcMillis("2024-02-29"))
    }
}
