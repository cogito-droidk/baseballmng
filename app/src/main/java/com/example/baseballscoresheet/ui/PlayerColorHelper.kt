package com.example.baseballscoresheet.ui

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.example.baseballscoresheet.data.Player

fun Player.getMultiColorBrush(): Brush {
    val rawPositions = this.defaultPosition.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    val positions = PositionUtils.sortPositions(rawPositions)
    val colors = positions.map { pos ->
        val category = PositionUtils.getPositionCategory(pos)
        if (category == PositionCategory.OTHER) Color.White else category.lightBgColor
    }.distinct()

    if (colors.isEmpty()) return Brush.horizontalGradient(listOf(Color.White, Color.White))
    if (colors.size == 1) return Brush.horizontalGradient(listOf(colors[0], colors[0]))

    // 境界をぼかさず、等分割でパキッと色が切り替わるように colorStops を設定する
    val stops = mutableListOf<Pair<Float, Color>>()
    val n = colors.size

    for (i in 0 until n) {
        val start = i.toFloat() / n
        val end = (i + 1).toFloat() / n

        stops.add(start to colors[i])
        stops.add(end to colors[i])
    }

    return Brush.horizontalGradient(colorStops = stops.toTypedArray())
}

fun Player.getSinglePrimaryColor(): Color {
    val rawPositions = this.defaultPosition.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    val positions = PositionUtils.sortPositions(rawPositions)
    if (positions.isEmpty()) return Color.White
    val category = PositionUtils.getPositionCategory(positions.first())
    return if (category == PositionCategory.OTHER) Color.White else category.lightBgColor
}
