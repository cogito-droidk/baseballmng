package com.example.baseballscoresheet.ui.score

import org.junit.Assert.assertEquals
import org.junit.Test

class FlickDirectionTest {

    private val allFour = setOf(
        FlickDirection.UP,
        FlickDirection.DOWN,
        FlickDirection.LEFT,
        FlickDirection.RIGHT
    )
    private val verticalOnly = setOf(FlickDirection.UP, FlickDirection.DOWN)

    @Test
    fun withinThreshold_returnsCenter() {
        assertEquals(
            FlickDirection.CENTER,
            resolveFlickDirection(dx = 10f, dy = -10f, thresholdPx = 30f, allowedDirections = allFour)
        )
    }

    @Test
    fun fourWayFlick_resolvesCorrectCardinalDirection() {
        assertEquals(FlickDirection.UP, resolveFlickDirection(5f, -50f, 30f, allFour))
        assertEquals(FlickDirection.DOWN, resolveFlickDirection(-8f, 45f, 30f, allFour))
        assertEquals(FlickDirection.LEFT, resolveFlickDirection(-60f, 12f, 30f, allFour))
        assertEquals(FlickDirection.RIGHT, resolveFlickDirection(55f, -15f, 30f, allFour))
    }

    @Test
    fun verticalOnlyButton_ignoresHorizontalMovement() {
        assertEquals(FlickDirection.CENTER, resolveFlickDirection(80f, 10f, 30f, verticalOnly))
        assertEquals(FlickDirection.UP, resolveFlickDirection(40f, -45f, 30f, verticalOnly))
        assertEquals(FlickDirection.DOWN, resolveFlickDirection(-30f, 35f, 30f, verticalOnly))
    }
}
