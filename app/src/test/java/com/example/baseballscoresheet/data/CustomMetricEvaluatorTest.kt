package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
        assertEquals(0.25, CustomMetricEvaluator.evaluateBatter(iso, batter)!!, 0.0001)
    }
}
