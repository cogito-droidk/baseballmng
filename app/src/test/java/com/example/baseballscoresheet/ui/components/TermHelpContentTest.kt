package com.example.baseballscoresheet.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TermHelpContentTest {
    @Test
    fun allTabsHaveCardsWithAtLeastOneOption() {
        TermHelpTab.entries.forEach { tab ->
            val cards = TermHelpContent.cards(tab)
            assertTrue(tab.label, cards.isNotEmpty())
            cards.forEach { assertTrue(it.title, it.options.isNotEmpty()) }
        }
    }

    @Test
    fun cardCountsMatchSpec() {
        assertEquals(8, TermHelpContent.cards(TermHelpTab.BATTING).size)
        assertEquals(5, TermHelpContent.cards(TermHelpTab.RUNNING).size)
        assertEquals(3, TermHelpContent.cards(TermHelpTab.INTERFERENCE).size)
        assertEquals(6, TermHelpContent.cards(TermHelpTab.SYMBOLS).size)
    }

    @Test
    fun tabOrderAndLabels() {
        assertEquals(
            listOf("打撃・出塁", "走塁", "3つの妨害", "記号の見方"),
            TermHelpTab.entries.map { it.label }
        )
    }
}
