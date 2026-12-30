package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomMetricEvaluatorTest {

    @Test
    fun evaluateBatter_handlesArithmeticParenthesesAndBaseHitTokens() {
        val batter = BatterStats(
            playerId = 1L,
            playerName = "山田",
            uniformNumber = 10,
            games = 4,
            pa = 20,
            ab = 16,
            hits = 6,
            singles = 3,
            doubles = 2,
            triples = 0,
            homeRuns = 1,
            walks = 3,
            hbp = 1,
            strikeouts = 4,
            runs = 5,
            rbi = 6,
            stolenBases = 2
        )

        // 四死球率 = (BB + HBP) / PA = 4 / 20 = 0.20
        val bbRate = CustomMetricEvaluator.evaluateBatter("(BB + HBP) / PA", batter)
        assertNotNull(bbRate)
        assertEquals(0.20, bbRate!!, 0.0001)

        // 長打割合 = (2B + 3B + HR) / H = 3 / 6 = 0.50
        val xbhRatio = CustomMetricEvaluator.evaluateBatter("(2B + 3B + HR) / H", batter)
        assertNotNull(xbhRatio)
        assertEquals(0.50, xbhRatio!!, 0.0001)

        assertEquals("20.0%", CustomMetricEvaluator.formatValue(bbRate, CustomMetricFormat.PERCENT1))
        assertEquals(".500", CustomMetricEvaluator.formatValue(xbhRatio, CustomMetricFormat.RATE3))
    }

    @Test
    fun evaluate_returnsNullOnDivisionByZero() {
        val batter = BatterStats(playerId = 1L, playerName = "山田", uniformNumber = 10, pa = 0, ab = 0)
        assertNull(CustomMetricEvaluator.evaluateBatter("H / AB", batter))
    }

    @Test
    fun validate_detectsUnknownVariablesAndSyntaxErrors() {
        assertNull(CustomMetricEvaluator.validate("(H + BB) / PA", CustomMetricTarget.BATTER))
        assertNotNull(CustomMetricEvaluator.validate("UNKNOWN / PA", CustomMetricTarget.BATTER))
        assertNotNull(CustomMetricEvaluator.validate("(H + BB / PA", CustomMetricTarget.BATTER))
        assertNull(CustomMetricEvaluator.validate("SO / IP", CustomMetricTarget.PITCHER))
    }

    @Test
    fun validate_handlesZeroDenominatorExpressionsAndTrailingSyntaxErrors() {
        // 検証時 resolver が 1.0 を返すため (AB - SO) == 0 や (AB - 1) == 0 でも構文チェックが完走する
        assertNull(CustomMetricEvaluator.validate("(H - HR) / (AB - SO)", CustomMetricTarget.BATTER))
        assertNull(CustomMetricEvaluator.validate("H / (AB - 1)", CustomMetricTarget.BATTER))

        // 末尾構文エラーは引き続き検知される
        assertNotNull(CustomMetricEvaluator.validate("(H - HR) / (AB - SO) +", CustomMetricTarget.BATTER))
        assertNotNull(CustomMetricEvaluator.validate("(H - HR) / (AB - SO) H", CustomMetricTarget.BATTER))
    }

    @Test
    fun tokenize_normalizesFullWidthDigitsParensAndOperators() {
        val batter = BatterStats(
            playerId = 1L,
            playerName = "山田",
            uniformNumber = 10,
            pa = 10,
            ab = 8,
            hits = 4,
            walks = 2
        )
        // （H＋BB）÷（PA＊０．５） = (4+2) / (10*0.5) = 6 / 5 = 1.2
        val formula = "（H＋BB）／（PA＊０．５）"
        assertNull(CustomMetricEvaluator.validate(formula, CustomMetricTarget.BATTER))
        val result = CustomMetricEvaluator.evaluateBatter(formula, batter)
        assertNotNull(result)
        assertEquals(1.2, result!!, 0.0001)

        // 全角マイナス
        val sub = CustomMetricEvaluator.evaluateBatter("PA－AB", batter)
        assertNotNull(sub)
        assertEquals(2.0, sub!!, 0.0001)
    }

    @Test
    fun tokenize_normalizesFullWidthLettersAndUnicodeMinus() {
        val batter = BatterStats(
            playerId = 2L,
            playerName = "佐藤",
            uniformNumber = 7,
            pa = 10,
            ab = 8,
            hits = 4,
            singles = 2,
            doubles = 2,
            walks = 2
        )
        // （Ｈ＋ＢＢ）／ＰＡ = (4+2)/10 = 0.6
        val obpLike = "（Ｈ＋ＢＢ）／ＰＡ"
        assertNull(CustomMetricEvaluator.validate(obpLike, CustomMetricTarget.BATTER))
        assertEquals(0.6, CustomMetricEvaluator.evaluateBatter(obpLike, batter)!!, 0.0001)

        // ＳＬＧ−ＡＶＧ (U+2212) = (6/8) - (4/8) = 0.25
        val iso = "ＳＬＧ\u2212ＡＶＧ"
        assertNull(CustomMetricEvaluator.validate(iso, CustomMetricTarget.BATTER))
        assertEquals(0.25, requireNotNull(CustomMetricEvaluator.evaluateBatter(iso, batter)), 0.0001)
    }

    @Test
    fun evaluatePitcher_handlesAllVariablesAndNullRates() {
        val pitcher = PitcherStats(
            playerId = 10L,
            playerName = "エース",
            uniformNumber = 1,
            games = 2,
            outsRecorded = 15, // IP = 5.0
            pitchCount = 75,
            hitsAllowed = 4,
            runsAllowed = 2,
            earnedRuns = 1,
            strikeouts = 6,
            walks = 2,
            hbp = 1,
            baseInnings = 7
        )
        // PITCHES / IP = 75 / 5.0 = 15.0
        val pPerIp = requireNotNull(CustomMetricEvaluator.evaluatePitcher("PITCHES / IP", pitcher))
        assertEquals(15.0, pPerIp, 0.0001)
        // (SO - BB - HBP) / OUTS = (6 - 2 - 1) / 15 = 0.2
        val netPerOut = requireNotNull(CustomMetricEvaluator.evaluatePitcher("(SO - BB - HBP) / OUTS", pitcher))
        assertEquals(0.2, netPerOut, 0.0001)
        // ERA + WHIP が評価可能
        assertNotNull(CustomMetricEvaluator.evaluatePitcher("ERA + WHIP", pitcher))

        // outsRecorded = 0 のときは ERA / WHIP が null なので評価結果も null
        val zeroOutPitcher = PitcherStats(playerId = 11L, playerName = "新人", uniformNumber = 18, outsRecorded = 0)
        assertNull(CustomMetricEvaluator.evaluatePitcher("ERA + 1", zeroOutPitcher))
        assertNull(CustomMetricEvaluator.evaluatePitcher("SO / IP", zeroOutPitcher))
    }

    @Test
    fun validateAndEvaluate_handlesUnaryOperatorsUnicodeSymbolsAndErrors() {
        val env = mapOf("H" to 4.0, "BB" to 2.0, "PA" to 10.0)
        // 単項マイナス・プラスと乗除記号 (×, ÷) および優先順位
        assertEquals(-4.0, requireNotNull(CustomMetricEvaluator.evaluate("-H", env)), 0.0001)
        assertEquals(4.0, requireNotNull(CustomMetricEvaluator.evaluate("+H", env)), 0.0001)
        assertEquals(4.0, requireNotNull(CustomMetricEvaluator.evaluate("--H", env)), 0.0001)
        assertEquals(24.0, requireNotNull(CustomMetricEvaluator.evaluate("H + BB × PA", env)), 0.0001)
        assertEquals(0.6, requireNotNull(CustomMetricEvaluator.evaluate("(H + BB) ÷ PA", env)), 0.0001)

        // リテラル 0 除算や構文エラー・空文字・不正文字・不正数値
        assertNotNull(CustomMetricEvaluator.validate("", CustomMetricTarget.BATTER))
        assertNotNull(CustomMetricEvaluator.validate("   ", CustomMetricTarget.BATTER))
        assertNotNull(CustomMetricEvaluator.validate("H / 0", CustomMetricTarget.BATTER))
        assertNotNull(CustomMetricEvaluator.validate("H / 0.0", CustomMetricTarget.BATTER))
        assertNotNull(CustomMetricEvaluator.validate("H $ BB", CustomMetricTarget.BATTER))
        assertNotNull(CustomMetricEvaluator.validate(". + H", CustomMetricTarget.BATTER))
        assertNotNull(CustomMetricEvaluator.validate("()", CustomMetricTarget.BATTER))
        assertNull(CustomMetricEvaluator.evaluate("", env))
        assertNull(CustomMetricEvaluator.evaluate("   ", env))
        // オーバーフローによる Infinity は null
        assertNull(CustomMetricEvaluator.evaluate("1e308 * 10", emptyMap()))
    }

    @Test
    fun formatValue_coversAllFormatsAndNonFiniteValues() {
        assertEquals(".333", CustomMetricEvaluator.formatValue(0.3334, CustomMetricFormat.RATE3))
        assertEquals("1.25", CustomMetricEvaluator.formatValue(1.254, CustomMetricFormat.DECIMAL2))
        assertEquals("12.3", CustomMetricEvaluator.formatValue(12.34, CustomMetricFormat.DECIMAL1))
        assertEquals("25.5%", CustomMetricEvaluator.formatValue(0.255, CustomMetricFormat.PERCENT1))
        assertEquals("15", CustomMetricEvaluator.formatValue(14.6, CustomMetricFormat.INTEGER))

        for (fmt in CustomMetricFormat.entries) {
            assertEquals("-", CustomMetricEvaluator.formatValue(null, fmt))
            assertEquals("-", CustomMetricEvaluator.formatValue(Double.NaN, fmt))
            assertEquals("-", CustomMetricEvaluator.formatValue(Double.POSITIVE_INFINITY, fmt))
            assertEquals("-", CustomMetricEvaluator.formatValue(Double.NEGATIVE_INFINITY, fmt))
        }
    }

    @Test
    fun validate_rejectsConstantZeroDivisionExpressions() {
        assertNotNull(CustomMetricEvaluator.validate("1 / (0)", CustomMetricTarget.BATTER))
        assertNotNull(CustomMetricEvaluator.validate("1 / -0", CustomMetricTarget.BATTER))
        assertNotNull(CustomMetricEvaluator.validate("1 / (1 - 1)", CustomMetricTarget.BATTER))
    }

    @Test
    fun expandedVariablesAndMaxFormulaLength_workAsExpected() {
        val batter = BatterStats(
            playerId = 1L, playerName = "A", uniformNumber = 1,
            games = 1, pa = 10, ab = 8, hits = 4, singles = 2, doubles = 1, triples = 0, homeRuns = 1,
            walks = 1, hbp = 0, strikeouts = 2, sacHits = 0, sacFlies = 1
        )
        assertNotNull(CustomMetricEvaluator.evaluateBatter("ISO", batter))
        assertNotNull(CustomMetricEvaluator.evaluateBatter("BABIP", batter))
        val kRate = requireNotNull(CustomMetricEvaluator.evaluateBatter("K%", batter))
        assertEquals(0.20, kRate, 0.0001)
        assertEquals("20.0%", CustomMetricEvaluator.formatValue(kRate, CustomMetricFormat.PERCENT1))
        assertEquals(0.5, requireNotNull(CustomMetricEvaluator.evaluateBatter("BB/K", batter)), 0.0001)
        assertEquals(1.0, requireNotNull(CustomMetricEvaluator.evaluateBatter("SF", batter)), 0.0001)
        assertEquals(0.0, requireNotNull(CustomMetricEvaluator.evaluateBatter("SH", batter)), 0.0001)

        val pitcher = PitcherStats(
            playerId = 2L, playerName = "P", uniformNumber = 10,
            games = 1, outsRecorded = 21, pitchCount = 100,
            trackedPitches = 100, strikePitches = 60,
            strikeouts = 7, walks = 2, hitsAllowed = 3, runsAllowed = 1, earnedRuns = 1
        )
        assertEquals(3.5, requireNotNull(CustomMetricEvaluator.evaluatePitcher("K/BB", pitcher)), 0.0001)
        val strikeRate = requireNotNull(CustomMetricEvaluator.evaluatePitcher("STRIKE_RATE", pitcher))
        assertEquals(0.60, strikeRate, 0.0001)
        assertEquals("60.0%", CustomMetricEvaluator.formatValue(strikeRate, CustomMetricFormat.PERCENT1))
        assertEquals(7.0, requireNotNull(CustomMetricEvaluator.evaluatePitcher("K/7", pitcher)), 0.0001)
        assertEquals(2.0, requireNotNull(CustomMetricEvaluator.evaluatePitcher("BB/7", pitcher)), 0.0001)

        val tooLong = "H + ".repeat(40) + "H"
        assertTrue(tooLong.length > CustomMetricEvaluator.MAX_FORMULA_LENGTH)
        assertNotNull(CustomMetricEvaluator.validate(tooLong, CustomMetricTarget.BATTER))

        // 末尾境界チェック: BB/70 や K/7.5 は特殊トークン BB/7・K/7 として誤分割せず通常除算として扱われる
        assertNull(CustomMetricEvaluator.validate("BB/70", CustomMetricTarget.PITCHER))
        assertEquals(2.0 / 70.0, requireNotNull(CustomMetricEvaluator.evaluatePitcher("BB/70", pitcher)), 0.0001)
        val kErr = CustomMetricEvaluator.validate("K/7.5", CustomMetricTarget.PITCHER)
        assertNotNull(kErr)
        assertTrue(kErr.orEmpty().contains("K"))
    }
}
