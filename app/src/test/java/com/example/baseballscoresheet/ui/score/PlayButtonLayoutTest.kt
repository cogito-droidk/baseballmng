package com.example.baseballscoresheet.ui.score

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayButtonLayoutTest {

    private fun out(outs: Int, r1: Boolean, r2: Boolean, r3: Boolean) =
        buildPlayButtonSections(PlayCategory.OUT, outs, r1, r2, r3)

    private fun values(sections: List<PlayButtonSection>, title: String?) =
        sections.firstOrNull { it.title == title }?.buttons?.map { it.value }.orEmpty()

    @Test
    fun topRowIsFixedRegardlessOfSituation() {
        val situations = listOf(
            listOf(0, false, false, false), listOf(0, true, false, false),
            listOf(0, true, true, false), listOf(2, true, true, true)
        )
        situations.forEach { (o, a, b, c) ->
            val s = out(o as Int, a as Boolean, b as Boolean, c as Boolean)
            assertEquals(listOf("ゴロ", "フライ", "ライナー", "ファウルフライ"), values(s, null))
            val hit = buildPlayButtonSections(PlayCategory.HIT, o, a, b, c)
            assertEquals(listOf("単打", "二塁打", "三塁打", "本塁打"), values(hit, null))
        }
    }

    @Test
    fun noRunnersHidesRunnerSection() {
        val s = out(0, false, false, false)
        assertTrue(s.none { it.title == SECTION_RUNNER_ON })
        assertFalse("インフィールドフライ" in values(s, SECTION_SPECIAL))
    }

    @Test
    fun firstBaseOnly() {
        val s = out(0, true, false, false)
        val runner = values(s, SECTION_RUNNER_ON)
        assertEquals(listOf("犠打", "併殺打", "バント失敗"), runner)
        assertFalse("インフィールドフライ" in values(s, SECTION_SPECIAL))
    }

    @Test
    fun firstSecondNoOut() {
        val s = out(0, true, true, false)
        assertEquals(listOf("犠打", "犠飛", "併殺打", "三重殺", "バント失敗"), values(s, SECTION_RUNNER_ON))
        assertTrue("インフィールドフライ" in values(s, SECTION_SPECIAL))
    }

    @Test
    fun twoOutBasesLoaded() {
        val s = out(2, true, true, true)
        assertEquals(listOf("バント失敗"), values(s, SECTION_RUNNER_ON))
        assertFalse("インフィールドフライ" in values(s, SECTION_SPECIAL))
    }

    @Test
    fun strikeoutDropThirdVisibility() {
        val noRunner = buildPlayButtonSections(PlayCategory.WALK_OTHER, 0, false, false, false)
        assertEquals(listOf("四球", "死球", "エラー"), values(noRunner, null))
        assertTrue("振り逃げ(セーフ)" in values(noRunner, SECTION_SPECIAL))
        val first = buildPlayButtonSections(PlayCategory.WALK_OTHER, 1, true, false, false)
        assertEquals(listOf("四球", "死球", "エラー", "野選"), values(first, null))
        assertFalse("振り逃げ(セーフ)" in values(first, SECTION_SPECIAL))
        val twoOut = buildPlayButtonSections(PlayCategory.WALK_OTHER, 2, true, true, true)
        assertTrue("振り逃げ(セーフ)" in values(twoOut, SECTION_SPECIAL))
    }

    @Test
    fun runnerEventDoubleStealOnlyWithTwoRunners() {
        val one = buildRunnerEventSections(RunnerEventContext.GENERAL, 1)
        val two = buildRunnerEventSections(RunnerEventContext.GENERAL, 2)
        assertEquals(listOf("盗塁", "暴投", "捕逸", "盗塁死", "牽制死"), values(one, null))
        assertEquals(values(one, null), values(two, null))
        assertFalse("重盗" in values(one, SECTION_ADVANCE))
        assertTrue("重盗" in values(two, SECTION_ADVANCE))
    }

    @Test
    fun displayLabelsKeepInternalValues() {
        val two = buildRunnerEventSections(RunnerEventContext.GENERAL, 2)
        val all = two.flatMap { it.buttons }.associate { it.value to it.label }
        assertEquals("ダブルスチール", all["重盗"])
        assertEquals("暴投（WP）", all["暴投"])
        assertEquals("捕逸（PB）", all["捕逸"])
    }
}
