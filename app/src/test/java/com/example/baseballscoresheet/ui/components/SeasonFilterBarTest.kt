package com.example.baseballscoresheet.ui.components

import com.example.baseballscoresheet.data.TeamSeason
import org.junit.Assert.assertEquals
import org.junit.Test

class SeasonFilterBarTest {

    private val s2024 = TeamSeason(id = 1L, teamId = 1L, name = "2024年度", fiscalYear = 2024, isCurrent = false, createdAt = 100L)
    private val s2025 = TeamSeason(id = 2L, teamId = 1L, name = "2025年度", fiscalYear = 2025, isCurrent = false, createdAt = 200L)
    private val s2026 = TeamSeason(id = 3L, teamId = 1L, name = "2026年度", fiscalYear = 2026, isCurrent = true, createdAt = 300L)

    @Test
    fun sortedForFilter_placesCurrentSeasonFirstThenDescendingByYear() {
        val sorted = listOf(s2024, s2026, s2025).sortedForFilter()
        assertEquals(listOf(3L, 2L, 1L), sorted.map { it.id })
    }

    @Test
    fun filterBySeason_returnsAllWhenNullAndIncludesLegacyNullSeasonInCurrent() {
        val items = listOf(
            "a" to 1L,
            "b" to 3L,
            "legacy" to null
        )

        // 全年度（null）
        assertEquals(listOf("a", "b", "legacy"), items.filterBySeason(null, 3L) { it.second }.map { it.first })
        // 今年度（3L）：3L + 未設定legacy
        assertEquals(listOf("b", "legacy"), items.filterBySeason(3L, 3L) { it.second }.map { it.first })
        // 過去年度（1L）：1Lのみ
        assertEquals(listOf("a"), items.filterBySeason(1L, 3L) { it.second }.map { it.first })
    }

    @Test
    fun filterBySeason_includesLegacyAndOldSeasonItemsWithinExplicitDateBounds() {
        data class SampleGame(val name: String, val seasonId: Long?, val date: String)

        val currentWithPeriod = TeamSeason(
            id = 3L,
            teamId = 1L,
            name = "2026年度",
            fiscalYear = 2026,
            isCurrent = true,
            startYearMonth = "2026-01",
            endYearMonth = "2026-12"
        )
        val items = listOf(
            SampleGame("nullSeason_endMonth", null, "2026-12-20"),
            SampleGame("oldSeason_endMonth", 1L, "2026-12-20"),
            SampleGame("oldSeason_slashDate", 2L, "2026/12/15"),
            SampleGame("nullSeason_outOfRangeBefore", null, "2025-12-31"),
            SampleGame("oldSeason_outOfRangeAfter", 1L, "2027-01-01"),
            SampleGame("currentSeason_explicitId", 3L, "2025-11-01")
        )

        val filtered = items.filterBySeason(
            selectedSeasonId = currentWithPeriod.id,
            currentSeasonId = currentWithPeriod.id,
            selectedSeason = currentWithPeriod,
            dateSelector = { it.date },
            seasonIdSelector = { it.seasonId }
        )

        assertEquals(
            listOf(
                "nullSeason_endMonth",
                "oldSeason_endMonth",
                "oldSeason_slashDate",
                "currentSeason_explicitId"
            ),
            filtered.map { it.name }
        )
    }

    @Test
    fun filterBySeason_preservesLegacySeasonIdMatchingWhenPeriodIsUnset() {
        data class SampleGame(val name: String, val seasonId: Long?, val date: String)

        val items = listOf(
            SampleGame("nullSeason", null, "2026-12-20"),
            SampleGame("oldSeason_inDate", 1L, "2026-12-20"),
            SampleGame("currentSeason", 3L, "2026-05-01")
        )

        // s2026 は startYearMonth / endYearMonth 未設定のため、旧年度 seasonId=1L は含めない
        val filtered = items.filterBySeason(
            selectedSeasonId = s2026.id,
            currentSeasonId = s2026.id,
            selectedSeason = s2026,
            dateSelector = { it.date },
            seasonIdSelector = { it.seasonId }
        )

        assertEquals(listOf("nullSeason", "currentSeason"), filtered.map { it.name })
    }
}
