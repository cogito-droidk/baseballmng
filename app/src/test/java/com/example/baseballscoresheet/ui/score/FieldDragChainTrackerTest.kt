package com.example.baseballscoresheet.ui.score

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FieldDragChainTrackerTest {

    @Test
    fun thirdToFirstFastDrag_ignoresPitcherInBetween() {
        val tracker = FieldDragChainTracker(dwellMs = 170L)
        tracker.start(5, 0L)

        // 三塁→一塁をドラッグ中、投手(1)の上を80msだけ通過しても中継点にならない
        assertNull(tracker.onMove(1, 50L))
        assertNull(tracker.onMove(1, 130L))
        assertNull(tracker.onMove(null, 160L))

        // 一塁(3)で指を離すと 5 -> 3 が確定する
        assertEquals(3, tracker.finish(3))
        assertEquals(listOf(5, 3), tracker.currentChain())
    }

    @Test
    fun doublePlayDrag_includesMiddleFielderWhenDwelling() {
        val tracker = FieldDragChainTracker(dwellMs = 170L)
        tracker.start(6, 0L)

        // 二塁(4)に200ms滞在すると中継点として確定する
        assertNull(tracker.onMove(4, 100L))
        assertEquals(4, tracker.onMove(4, 300L))

        // 一塁(3)で指を離すと 6 -> 4 -> 3 が確定する
        assertEquals(3, tracker.finish(3))
        assertEquals(listOf(6, 4, 3), tracker.currentChain())
    }

    @Test
    fun singleTapReleaseOnSameFielder_doesNotDuplicate() {
        val tracker = FieldDragChainTracker(dwellMs = 170L)
        tracker.start(5, 0L)
        assertNull(tracker.finish(5))
        assertEquals(listOf(5), tracker.currentChain())
    }
}
