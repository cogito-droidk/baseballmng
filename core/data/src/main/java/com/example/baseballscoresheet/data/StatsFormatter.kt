package com.example.baseballscoresheet.data

import java.util.Locale

object StatsFormatter {
    fun rate3(value: Double?): String {
        if (value == null || value.isNaN() || value.isInfinite()) return "-"
        val formatted = String.format(Locale.US, "%.3f", value)
        val normalized = if (formatted == "-0.000") "0.000" else formatted
        return if (normalized.startsWith("0.")) normalized.substring(1) else normalized
    }

    fun decimal2(value: Double?): String {
        if (value == null || value.isNaN() || value.isInfinite()) return "-"
        return String.format(Locale.US, "%.2f", value)
    }

    fun decimal1(value: Double?): String {
        if (value == null || value.isNaN() || value.isInfinite()) return "-"
        return String.format(Locale.US, "%.1f", value)
    }

    fun percent1(value: Double?): String {
        if (value == null || value.isNaN() || value.isInfinite()) return "-"
        return String.format(Locale.US, "%.1f%%", value * 100.0)
    }
}
