package com.example.baseballscoresheet.ui.stats

import com.example.baseballscoresheet.data.BatterStats
import com.example.baseballscoresheet.data.PitcherStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QualificationFilterTest {

    private fun batter(games: Int, pa: Int) = BatterStats(
        playerId = 1L,
        playerName = "山田 太郎",
        uniformNumber = 10,
        games = games,
        pa = pa,
        ab = pa,
        hits = 1
    )

    private fun pitcher(games: Int, outsRecorded: Int) = PitcherStats(
        playerId = 1L,
        playerName = "佐藤 健",
        uniformNumber = 1,
        games = games,
        outsRecorded = outsRecorded
    )

    @Test
    fun batterQualification_qualifiedMinPa_boundaryValues() {
        // デフォルト係数 1.0
        assertEquals(0, BatterQualificationFilter.qualifiedMinPa(0))
        assertEquals(0, BatterQualificationFilter.qualifiedMinPa(-2))
        assertEquals(1, BatterQualificationFilter.qualifiedMinPa(1))
        assertEquals(5, BatterQualificationFilter.qualifiedMinPa(5))
    }

    @Test
    fun batterQualification_qualifiedMinPa_factors() {
        // 0試合時はどの係数でも 0
        listOf(0.5, 1.0, 1.5, 2.0, 3.1).forEach { factor ->
            assertEquals(0, BatterQualificationFilter.qualifiedMinPa(0, factor))
        }
        // 係数 0.5（切り上げ・下限1）
        assertEquals(1, BatterQualificationFilter.qualifiedMinPa(1, 0.5))
        assertEquals(3, BatterQualificationFilter.qualifiedMinPa(5, 0.5))
        assertEquals(4, BatterQualificationFilter.qualifiedMinPa(8, 0.5))
        // 係数 1.0
        assertEquals(1, BatterQualificationFilter.qualifiedMinPa(1, 1.0))
        assertEquals(8, BatterQualificationFilter.qualifiedMinPa(8, 1.0))
        // 係数 1.5
        assertEquals(2, BatterQualificationFilter.qualifiedMinPa(1, 1.5))
        assertEquals(8, BatterQualificationFilter.qualifiedMinPa(5, 1.5))
        assertEquals(12, BatterQualificationFilter.qualifiedMinPa(8, 1.5))
        // 係数 2.0
        assertEquals(2, BatterQualificationFilter.qualifiedMinPa(1, 2.0))
        assertEquals(10, BatterQualificationFilter.qualifiedMinPa(5, 2.0))
        // 係数 3.1（NPB基準）
        assertEquals(4, BatterQualificationFilter.qualifiedMinPa(1, 3.1))
        assertEquals(16, BatterQualificationFilter.qualifiedMinPa(5, 3.1))
        assertEquals(25, BatterQualificationFilter.qualifiedMinPa(8, 3.1))
    }

    @Test
    fun batterQualification_allAndQualifiedModes() {
        val allFilter = BatterQualificationFilter(mode = BatterQualificationFilter.Mode.ALL)
        assertFalse(allFilter.isActive)
        assertNull(allFilter.activeLabel(5))
        assertTrue(allFilter.matches(batter(games = 0, pa = 0), teamGames = 5))

        val qualifiedFilter = BatterQualificationFilter(mode = BatterQualificationFilter.Mode.QUALIFIED)
        assertTrue(qualifiedFilter.isActive)
        // デフォルト係数 1.0 -> 5試合時は5打席〜
        assertEquals("規定(5打席〜)", qualifiedFilter.activeLabel(5))
        // 係数 2.0 -> 5試合時は10打席〜
        assertEquals("規定(10打席〜)", qualifiedFilter.activeLabel(5, factor = 2.0))
        // 0試合時は0打席でも通過
        assertTrue(qualifiedFilter.matches(batter(games = 0, pa = 0), teamGames = 0))
        // 5試合・係数1.0時は5打席ちょうどで通過、4打席は除外
        assertTrue(qualifiedFilter.matches(batter(games = 3, pa = 5), teamGames = 5))
        assertFalse(qualifiedFilter.matches(batter(games = 5, pa = 4), teamGames = 5))
        // 5試合・係数2.0時は10打席ちょうどで通過、9打席は除外
        assertTrue(qualifiedFilter.matches(batter(games = 3, pa = 10), teamGames = 5, factor = 2.0))
        assertFalse(qualifiedFilter.matches(batter(games = 5, pa = 9), teamGames = 5, factor = 2.0))
    }

    @Test
    fun batterQualification_customModeCombinedConditions() {
        val custom = BatterQualificationFilter(
            mode = BatterQualificationFilter.Mode.CUSTOM,
            minGames = 3,
            minPa = 10
        )
        assertTrue(custom.isActive)
        assertEquals("3試合・10打席〜", custom.activeLabel(5))
        // 両方ちょうどで通過
        assertTrue(custom.matches(batter(games = 3, pa = 10), teamGames = 5))
        // 試合数不足で除外
        assertFalse(custom.matches(batter(games = 2, pa = 12), teamGames = 5))
        // 打席数不足で除外
        assertFalse(custom.matches(batter(games = 4, pa = 9), teamGames = 5))

        // 片方のみ指定
        val paOnly = BatterQualificationFilter(
            mode = BatterQualificationFilter.Mode.CUSTOM,
            minGames = 0,
            minPa = 5
        )
        assertEquals("5打席〜", paOnly.activeLabel(5))
        assertTrue(paOnly.matches(batter(games = 1, pa = 5), teamGames = 5))
        assertFalse(paOnly.matches(batter(games = 5, pa = 4), teamGames = 5))
    }

    @Test
    fun pitcherQualification_qualifiedMinOuts_boundaryValues() {
        // デフォルト係数 1.0
        assertEquals(0, PitcherQualificationFilter.qualifiedMinOuts(0))
        assertEquals(0, PitcherQualificationFilter.qualifiedMinOuts(-1))
        assertEquals(3, PitcherQualificationFilter.qualifiedMinOuts(1))
        assertEquals(15, PitcherQualificationFilter.qualifiedMinOuts(5))
    }

    @Test
    fun pitcherQualification_qualifiedMinOuts_factors() {
        // 0試合時はどの係数でも 0
        listOf(0.5, 1.0, 1.5, 2.0).forEach { factor ->
            assertEquals(0, PitcherQualificationFilter.qualifiedMinOuts(0, factor))
        }
        // 係数 0.5（四捨五入・下限1アウト）
        assertEquals(2, PitcherQualificationFilter.qualifiedMinOuts(1, 0.5)) // 1 * 0.5 * 3 = 1.5 -> 2アウト(0.2回)
        assertEquals(8, PitcherQualificationFilter.qualifiedMinOuts(5, 0.5)) // 5 * 0.5 * 3 = 7.5 -> 8アウト(2.2回)
        assertEquals(12, PitcherQualificationFilter.qualifiedMinOuts(8, 0.5)) // 4回
        // 係数 1.0
        assertEquals(3, PitcherQualificationFilter.qualifiedMinOuts(1, 1.0))
        assertEquals(24, PitcherQualificationFilter.qualifiedMinOuts(8, 1.0))
        // 係数 1.5（kotlin.math.round は偶数丸め）
        assertEquals(4, PitcherQualificationFilter.qualifiedMinOuts(1, 1.5)) // 4.5 -> 4アウト(1.1回)
        assertEquals(22, PitcherQualificationFilter.qualifiedMinOuts(5, 1.5)) // 22.5 -> 22アウト(7.1回)
        assertEquals(36, PitcherQualificationFilter.qualifiedMinOuts(8, 1.5)) // 12回
        // 係数 2.0
        assertEquals(6, PitcherQualificationFilter.qualifiedMinOuts(1, 2.0))
        assertEquals(30, PitcherQualificationFilter.qualifiedMinOuts(5, 2.0))
    }

    @Test
    fun pitcherQualification_allAndQualifiedModes() {
        val allFilter = PitcherQualificationFilter(mode = PitcherQualificationFilter.Mode.ALL)
        assertFalse(allFilter.isActive)
        assertNull(allFilter.activeLabel(5))
        assertTrue(allFilter.matches(pitcher(games = 0, outsRecorded = 0), teamGames = 5))

        val qualifiedFilter = PitcherQualificationFilter(mode = PitcherQualificationFilter.Mode.QUALIFIED)
        assertTrue(qualifiedFilter.isActive)
        assertEquals("規定(5回〜)", qualifiedFilter.activeLabel(5))
        assertEquals("規定(2.2回〜)", qualifiedFilter.activeLabel(5, factor = 0.5))
        assertEquals("規定(10回〜)", qualifiedFilter.activeLabel(5, factor = 2.0))
        // 0試合時は0アウトでも通過
        assertTrue(qualifiedFilter.matches(pitcher(games = 0, outsRecorded = 0), teamGames = 0))
        // 5試合・係数1.0時は5回(15アウト)ちょうどで通過、4回2/3(14アウト)は除外
        assertTrue(qualifiedFilter.matches(pitcher(games = 2, outsRecorded = 15), teamGames = 5))
        assertFalse(qualifiedFilter.matches(pitcher(games = 5, outsRecorded = 14), teamGames = 5))
        // 5試合・係数0.5時は8アウト(2.2回)ちょうどで通過、7アウトは除外
        assertTrue(qualifiedFilter.matches(pitcher(games = 2, outsRecorded = 8), teamGames = 5, factor = 0.5))
        assertFalse(qualifiedFilter.matches(pitcher(games = 2, outsRecorded = 7), teamGames = 5, factor = 0.5))
    }

    @Test
    fun pitcherQualification_customModeCombinedConditions() {
        val custom = PitcherQualificationFilter(
            mode = PitcherQualificationFilter.Mode.CUSTOM,
            minGames = 2,
            minInnings = 3
        )
        assertTrue(custom.isActive)
        assertEquals("2登板・3回〜", custom.activeLabel(5))
        // 2登板・3回(9アウト)ちょうどで通過
        assertTrue(custom.matches(pitcher(games = 2, outsRecorded = 9), teamGames = 5))
        // 登板数不足で除外
        assertFalse(custom.matches(pitcher(games = 1, outsRecorded = 12), teamGames = 5))
        // 投球回不足(2回2/3 = 8アウト)で除外
        assertFalse(custom.matches(pitcher(games = 3, outsRecorded = 8), teamGames = 5))
    }
}
