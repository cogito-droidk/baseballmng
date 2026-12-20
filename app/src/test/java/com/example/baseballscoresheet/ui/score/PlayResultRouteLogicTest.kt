package com.example.baseballscoresheet.ui.score

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayResultRouteLogicTest {

    @Test
    fun applyFielderTapToRoute_autoCompleteGroundOut_blocksSameFielderAfterFirstCatcher() {
        // 6 をタップすると 6-3 が自動補完される
        val (route1, auto1) = applyFielderTapToRoute(
            current = emptyList(),
            tappedFielder = 6,
            allowChaining = true,
            isHit = false,
            autoCompleteGroundOut = true,
            autoAppendedFirstBase = false
        )
        assertEquals(listOf(6, 3), route1)
        assertTrue(auto1)

        // 直後に同じ 6 をタップしても 6-6 にはならず 6-3 のまま維持される
        val (route2, auto2) = applyFielderTapToRoute(
            current = route1,
            tappedFielder = 6,
            allowChaining = true,
            isHit = false,
            autoCompleteGroundOut = true,
            autoAppendedFirstBase = auto1
        )
        assertEquals(listOf(6, 3), route2)
        assertTrue(auto2)

        // 別の守備位置 4 をタップすると 6-4 に置き換わる
        val (route3, auto3) = applyFielderTapToRoute(
            current = route2,
            tappedFielder = 4,
            allowChaining = true,
            isHit = false,
            autoCompleteGroundOut = true,
            autoAppendedFirstBase = auto2
        )
        assertEquals(listOf(6, 4), route3)
        assertFalse(auto3)

        // 続けて同じ 4 をタップしても重複しない
        val (route4, _) = applyFielderTapToRoute(
            current = route3,
            tappedFielder = 4,
            allowChaining = true,
            isHit = false,
            autoCompleteGroundOut = true,
            autoAppendedFirstBase = auto3
        )
        assertEquals(listOf(6, 4), route4)

        // 3 をタップすると 6-4-3 になる
        val (route5, _) = applyFielderTapToRoute(
            current = route4,
            tappedFielder = 3,
            allowChaining = true,
            isHit = false,
            autoCompleteGroundOut = true,
            autoAppendedFirstBase = auto3
        )
        assertEquals(listOf(6, 4, 3), route5)
    }

    @Test
    fun applyFielderTapToRoute_allowsNonConsecutiveSameFielderForRundown() {
        // 1-3-6-3 のような挟殺プレー（非連続での同一野手再登場）は許可する
        val (route, _) = applyFielderTapToRoute(
            current = listOf(1, 3, 6),
            tappedFielder = 3,
            allowChaining = true,
            isHit = false,
            autoCompleteGroundOut = false,
            autoAppendedFirstBase = false
        )
        assertEquals(listOf(1, 3, 6, 3), route)
    }

    @Test
    fun filterValidThrowSuggestions_removesConsecutiveDuplicateFielders() {
        val raw = listOf(
            "6-3 (一塁)" to listOf(6, 3),
            "6-4 (二塁)" to listOf(6, 4),
            "6-6-3" to listOf(6, 6, 3),
            "4-4 (二塁)" to listOf(4, 4)
        )
        val filtered = filterValidThrowSuggestions(raw)
        assertEquals(
            listOf(
                "6-3 (一塁)" to listOf(6, 3),
                "6-4 (二塁)" to listOf(6, 4)
            ),
            filtered
        )
    }
}
