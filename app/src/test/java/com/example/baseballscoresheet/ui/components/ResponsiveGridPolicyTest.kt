package com.example.baseballscoresheet.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResponsiveGridPolicyTest {

    @Test
    fun resolveBenchColumns_phonePortrait_returnsThreeColumns() {
        assertEquals(3, ResponsiveGridPolicy.resolveBenchColumns(328))
        assertEquals(3, ResponsiveGridPolicy.resolveBenchColumns(380))
        assertEquals(3, ResponsiveGridPolicy.resolveBenchColumns(519))
    }

    @Test
    fun resolveBenchColumns_landscapeAndCompactTablet_returnsFourColumns() {
        assertEquals(4, ResponsiveGridPolicy.resolveBenchColumns(520))
        assertEquals(4, ResponsiveGridPolicy.resolveBenchColumns(600))
    }

    @Test
    fun resolveBenchColumns_mediumTablet_returnsFiveColumns() {
        assertEquals(5, ResponsiveGridPolicy.resolveBenchColumns(640))
        assertEquals(5, ResponsiveGridPolicy.resolveBenchColumns(767))
    }

    @Test
    fun resolveBenchColumns_largeTablet_returnsSixColumns() {
        assertEquals(6, ResponsiveGridPolicy.resolveBenchColumns(768))
        assertEquals(6, ResponsiveGridPolicy.resolveBenchColumns(1024))
        assertEquals(6, ResponsiveGridPolicy.resolveBenchColumns(1280))
    }

    @Test
    fun resolveWindowWidthClass_matchesBreakpoints() {
        assertEquals(AppWindowWidthClass.COMPACT, ResponsiveWindowPolicy.resolveWindowWidthClass(360))
        assertEquals(AppWindowWidthClass.COMPACT, ResponsiveWindowPolicy.resolveWindowWidthClass(599))
        assertEquals(AppWindowWidthClass.MEDIUM, ResponsiveWindowPolicy.resolveWindowWidthClass(600))
        assertEquals(AppWindowWidthClass.MEDIUM, ResponsiveWindowPolicy.resolveWindowWidthClass(839))
        assertEquals(AppWindowWidthClass.EXPANDED, ResponsiveWindowPolicy.resolveWindowWidthClass(840))
        assertEquals(AppWindowWidthClass.EXPANDED, ResponsiveWindowPolicy.resolveWindowWidthClass(1024))
    }

    @Test
    fun shouldUseTwoPane_returnsTrueOnlyForLandscapeOrExpanded() {
        assertFalse(ResponsiveWindowPolicy.shouldUseTwoPane(widthDp = 360, heightDp = 800))
        assertFalse(ResponsiveWindowPolicy.shouldUseTwoPane(widthDp = 600, heightDp = 600))
        assertFalse(ResponsiveWindowPolicy.shouldUseTwoPane(widthDp = 800, heightDp = 1200))

        assertTrue(ResponsiveWindowPolicy.shouldUseTwoPane(widthDp = 640, heightDp = 360))
        assertTrue(ResponsiveWindowPolicy.shouldUseTwoPane(widthDp = 840, heightDp = 1100))
        assertTrue(ResponsiveWindowPolicy.shouldUseTwoPane(widthDp = 1024, heightDp = 768))
    }
}
