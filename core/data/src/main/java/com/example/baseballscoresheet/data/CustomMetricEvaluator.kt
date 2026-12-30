package com.example.baseballscoresheet.data

import kotlin.math.roundToLong

data class MetricVariableSpec(
    val code: String,
    val label: String
)

/**
 * 成績のカスタム指標（四則演算＋括弧＋変数）を安全にパース・評価するエバリュエーター。
 */
object CustomMetricEvaluator {

    const val MAX_FORMULA_LENGTH = 120
    const val MAX_CUSTOM_METRICS = 20
    const val MAX_PARSE_DEPTH = 32

    val batterVariables: List<MetricVariableSpec> = listOf(
        MetricVariableSpec("PA", "打席"),
        MetricVariableSpec("AB", "打数"),
        MetricVariableSpec("H", "安打"),
        MetricVariableSpec("1B", "単打"),
        MetricVariableSpec("2B", "二塁打"),
        MetricVariableSpec("3B", "三塁打"),
        MetricVariableSpec("HR", "本塁打"),
        MetricVariableSpec("TB", "塁打"),
        MetricVariableSpec("BB", "四球"),
        MetricVariableSpec("HBP", "死球"),
        MetricVariableSpec("SO", "三振"),
        MetricVariableSpec("SF", "犠飛"),
        MetricVariableSpec("SH", "犠打"),
        MetricVariableSpec("R", "得点"),
        MetricVariableSpec("RBI", "打点"),
        MetricVariableSpec("SB", "盗塁"),
        MetricVariableSpec("G", "試合"),
        MetricVariableSpec("AVG", "打率"),
        MetricVariableSpec("OBP", "出塁率"),
        MetricVariableSpec("SLG", "長打率"),
        MetricVariableSpec("OPS", "OPS"),
        MetricVariableSpec("ISO", "長打力(ISO)"),
        MetricVariableSpec("BABIP", "BABIP"),
        MetricVariableSpec("K%", "三振率"),
        MetricVariableSpec("BB/K", "BB/K")
    )

    val pitcherVariables: List<MetricVariableSpec> = listOf(
        MetricVariableSpec("IP", "投球回"),
        MetricVariableSpec("OUTS", "アウト数"),
        MetricVariableSpec("H", "被安打"),
        MetricVariableSpec("R", "失点"),
        MetricVariableSpec("ER", "自責点"),
        MetricVariableSpec("SO", "奪三振"),
        MetricVariableSpec("BB", "与四球"),
        MetricVariableSpec("HBP", "与死球"),
        MetricVariableSpec("PITCHES", "投球数"),
        MetricVariableSpec("G", "登板"),
        MetricVariableSpec("ERA", "防御率"),
        MetricVariableSpec("WHIP", "WHIP"),
        MetricVariableSpec("K/BB", "K/BB"),
        MetricVariableSpec("STRIKE_RATE", "ストライク率"),
        MetricVariableSpec("K/7", "奪三振率(7回)"),
        MetricVariableSpec("BB/7", "与四球率(7回)")
    )

    fun variablesFor(target: CustomMetricTarget): List<MetricVariableSpec> = when (target) {
        CustomMetricTarget.BATTER -> batterVariables
        CustomMetricTarget.PITCHER -> pitcherVariables
    }

    /**
     * 計算式の構文・未知変数を検証し、問題があればエラーメッセージ、正常なら null を返す。
     */
    fun validate(formula: String, target: CustomMetricTarget): String? {
        if (formula.isBlank()) return "計算式を入力してください"
        val allowed = variablesFor(target).map { it.code }.toSet()
        return try {
            val tokens = tokenize(formula)
            if (tokens.isEmpty()) return "計算式を入力してください"
            val unknown = tokens.filterIsInstance<Token.Ident>().map { it.name }.filter { it !in allowed }
            if (unknown.isNotEmpty()) {
                return "使用できない項目があります: ${unknown.distinct().joinToString(", ")}"
            }
            val parser = Parser(tokens, syntaxOnly = true) { 1.0 }
            parser.parseExpression()
            if (!parser.isAtEnd()) return "式の末尾に不要な文字があります"
            null
        } catch (e: FormulaParseException) {
            e.message ?: "計算式の形式が正しくありません"
        }
    }

    fun evaluateBatter(formula: String, b: BatterStats): Double? {
        val slgVal = b.slg
        val avgVal = b.avg
        val iso = if (slgVal != null && avgVal != null) slgVal - avgVal else null
        val babipDenom = b.ab - b.strikeouts - b.homeRuns + b.sacFlies
        val babip = if (babipDenom > 0) (b.hits - b.homeRuns).toDouble() / babipDenom else null
        // StatsFormatter.percent1 は 0..1 スケールを 100倍表示するため 0..1 に統一
        val kRate = if (b.pa > 0) b.strikeouts.toDouble() / b.pa else null
        val bbPerK = if (b.strikeouts > 0) b.walks.toDouble() / b.strikeouts else null
        val env: Map<String, Double?> = mapOf(
            "PA" to b.pa.toDouble(),
            "AB" to b.ab.toDouble(),
            "H" to b.hits.toDouble(),
            "1B" to b.singles.toDouble(),
            "2B" to b.doubles.toDouble(),
            "3B" to b.triples.toDouble(),
            "HR" to b.homeRuns.toDouble(),
            "TB" to b.totalBases.toDouble(),
            "BB" to b.walks.toDouble(),
            "HBP" to b.hbp.toDouble(),
            "SO" to b.strikeouts.toDouble(),
            "SF" to b.sacFlies.toDouble(),
            "SH" to b.sacHits.toDouble(),
            "R" to b.runs.toDouble(),
            "RBI" to b.rbi.toDouble(),
            "SB" to b.stolenBases.toDouble(),
            "G" to b.games.toDouble(),
            "AVG" to b.avg,
            "OBP" to b.obp,
            "SLG" to b.slg,
            "OPS" to b.ops,
            "ISO" to iso,
            "BABIP" to babip,
            "K%" to kRate,
            "BB/K" to bbPerK
        )
        return evaluate(formula, env)
    }

    fun evaluatePitcher(formula: String, p: PitcherStats): Double? {
        val ip = p.outsRecorded / 3.0
        val kPerBb = if (p.walks > 0) p.strikeouts.toDouble() / p.walks else null
        val strikeRate = p.strikeRate
        val kPer7 = if (ip > 0.0) (p.strikeouts * 7.0) / ip else null
        val bbPer7 = if (ip > 0.0) (p.walks * 7.0) / ip else null
        val env: Map<String, Double?> = mapOf(
            "IP" to ip,
            "OUTS" to p.outsRecorded.toDouble(),
            "H" to p.hitsAllowed.toDouble(),
            "R" to p.runsAllowed.toDouble(),
            "ER" to p.earnedRuns.toDouble(),
            "SO" to p.strikeouts.toDouble(),
            "BB" to p.walks.toDouble(),
            "HBP" to p.hbp.toDouble(),
            "PITCHES" to p.pitchCount.toDouble(),
            "G" to p.games.toDouble(),
            "ERA" to p.era,
            "WHIP" to p.whip,
            "K/BB" to kPerBb,
            "STRIKE_RATE" to strikeRate,
            "K/7" to kPer7,
            "BB/7" to bbPer7
        )
        return evaluate(formula, env)
    }

    fun evaluate(formula: String, variables: Map<String, Double?>): Double? {
        if (formula.isBlank()) return null
        return try {
            val tokens = tokenize(formula)
            if (tokens.isEmpty()) return null
            val parser = Parser(tokens) { name ->
                variables[name] ?: throw FormulaEvalNullException()
            }
            val result = parser.parseExpression()
            if (!parser.isAtEnd()) return null
            if (result.isNaN() || result.isInfinite()) null else result
        } catch (_: FormulaEvalNullException) {
            null
        } catch (_: FormulaParseException) {
            null
        }
    }

    fun formatValue(value: Double?, format: CustomMetricFormat): String {
        if (value == null || value.isNaN() || value.isInfinite()) return "-"
        return when (format) {
            CustomMetricFormat.RATE3 -> StatsFormatter.rate3(value)
            CustomMetricFormat.DECIMAL2 -> StatsFormatter.decimal2(value)
            CustomMetricFormat.DECIMAL1 -> StatsFormatter.decimal1(value)
            CustomMetricFormat.PERCENT1 -> StatsFormatter.percent1(value)
            CustomMetricFormat.INTEGER -> value.roundToLong().toString()
        }
    }

    private sealed interface Token {
        data class Number(val value: Double) : Token
        data class Ident(val name: String) : Token
        data class Op(val ch: Char) : Token
        data object LParen : Token
        data object RParen : Token
    }

    private class FormulaParseException(message: String) : RuntimeException(message)
    private class FormulaEvalNullException : RuntimeException()

    private fun tokenize(input: String): List<Token> {
        if (input.length > MAX_FORMULA_LENGTH) {
            throw FormulaParseException("計算式は${MAX_FORMULA_LENGTH}文字以内で入力してください")
        }
        val normalized = buildString(input.length) {
            for (ch in input) {
                when (ch) {
                    in '０'..'９' -> append(('0' + (ch - '０')))
                    in 'Ａ'..'Ｚ' -> append(('A' + (ch - 'Ａ')))
                    in 'ａ'..'ｚ' -> append(('a' + (ch - 'ａ')))
                    '（' -> append('(')
                    '）' -> append(')')
                    '＋' -> append('+')
                    '－', '\u2212' -> append('-')
                    '＊' -> append('*')
                    '／' -> append('/')
                    '．' -> append('.')
                    else -> append(ch)
                }
            }
        }
        val tokens = mutableListOf<Token>()
        var i = 0
        while (i < normalized.length) {
            val c = normalized[i]
            when {
                c.isWhitespace() -> i++
                c == '(' -> {
                    tokens.add(Token.LParen)
                    i++
                }
                c == ')' -> {
                    tokens.add(Token.RParen)
                    i++
                }
                c == '+' || c == '-' || c == '*' || c == '/' -> {
                    tokens.add(Token.Op(c))
                    i++
                }
                c == '×' -> {
                    tokens.add(Token.Op('*'))
                    i++
                }
                c == '÷' -> {
                    tokens.add(Token.Op('/'))
                    i++
                }
                c.isDigit() || c == '.' -> {
                    val start = i
                    var hasDot = false
                    while (i < normalized.length && (normalized[i].isDigit() || (normalized[i] == '.' && !hasDot))) {
                        if (normalized[i] == '.') hasDot = true
                        i++
                    }
                    // 1B / 2B / 3B のような数字＋英字の識別子に対応
                    if (!hasDot && i < normalized.length && normalized[i].isLetter()) {
                        while (i < normalized.length && (normalized[i].isLetterOrDigit() || normalized[i] == '_')) {
                            i++
                        }
                        tokens.add(Token.Ident(normalized.substring(start, i).uppercase()))
                    } else {
                        val numStr = normalized.substring(start, i)
                        val num = numStr.toDoubleOrNull()
                            ?: throw FormulaParseException("数値の形式が正しくありません: $numStr")
                        tokens.add(Token.Number(num))
                    }
                }
                c.isLetter() || c == '_' -> {
                    val upperRest = normalized.substring(i).uppercase()
                    val matchedSpecial = SPECIAL_IDENT_TOKENS.firstOrNull { token ->
                        if (!upperRest.startsWith(token)) return@firstOrNull false
                        val nextIdx = token.length
                        if (nextIdx >= upperRest.length) return@firstOrNull true
                        val nextChar = upperRest[nextIdx]
                        nextChar.isWhitespace() || nextChar in "+-*/×÷()"
                    }
                    if (matchedSpecial != null) {
                        tokens.add(Token.Ident(matchedSpecial))
                        i += matchedSpecial.length
                    } else {
                        val start = i
                        while (i < normalized.length && (normalized[i].isLetterOrDigit() || normalized[i] == '_')) {
                            i++
                        }
                        tokens.add(Token.Ident(normalized.substring(start, i).uppercase()))
                    }
                }
                else -> throw FormulaParseException("使用できない文字が含まれています: $c")
            }
        }
        return tokens
    }

    private val SPECIAL_IDENT_TOKENS: List<String> = listOf("BB/K", "K/BB", "BB/7", "K/7", "K%")

    private class Parser(
        private val tokens: List<Token>,
        private val syntaxOnly: Boolean = false,
        private val resolver: (String) -> Double
    ) {
        private var pos = 0
        private var depth = 0

        fun isAtEnd(): Boolean = pos >= tokens.size

        private inline fun <T> withDepthGuard(block: () -> T): T {
            if (++depth > MAX_PARSE_DEPTH) {
                throw FormulaParseException("計算式の入れ子が深すぎます（上限: ${MAX_PARSE_DEPTH}）")
            }
            return try {
                block()
            } finally {
                depth--
            }
        }

        fun parseExpression(): Double = withDepthGuard {
            var left = parseTerm()
            while (pos < tokens.size) {
                val tok = tokens[pos]
                if (tok is Token.Op && (tok.ch == '+' || tok.ch == '-')) {
                    pos++
                    val right = parseTerm()
                    left = if (tok.ch == '+') left + right else left - right
                } else {
                    break
                }
            }
            left
        }

        private fun parseTerm(): Double {
            var left = parseUnary()
            while (pos < tokens.size) {
                    val tok = tokens[pos]
                if (tok is Token.Op && (tok.ch == '*' || tok.ch == '/')) {
                    pos++
                    val rhsStart = pos
                    val right = parseUnary()
                    val rhsTokens = tokens.subList(rhsStart, pos)
                    val isConstantExpr = rhsTokens.isNotEmpty() && rhsTokens.none { it is Token.Ident }
                    left = if (tok.ch == '*') {
                        left * right
                    } else {
                        if (syntaxOnly && isConstantExpr && right == 0.0) {
                            throw FormulaParseException("0で割ることはできません")
                        }
                        if (right == 0.0) {
                            if (syntaxOnly) 1.0 else throw FormulaEvalNullException()
                        } else {
                            left / right
                        }
                    }
                } else {
                    break
                }
            }
            return left
        }

        private fun parseUnary(): Double {
            if (pos < tokens.size) {
                val tok = tokens[pos]
                if (tok is Token.Op && (tok.ch == '+' || tok.ch == '-')) {
                    pos++
                    return withDepthGuard {
                        val v = parseUnary()
                        if (tok.ch == '-') -v else v
                    }
                }
            }
            return parsePrimary()
        }

        private fun parsePrimary(): Double {
            if (pos >= tokens.size) throw FormulaParseException("計算式が途中で終わっています")
            return when (val tok = tokens[pos]) {
                is Token.Number -> {
                    pos++
                    tok.value
                }
                is Token.Ident -> {
                    pos++
                    resolver(tok.name)
                }
                is Token.LParen -> {
                    pos++
                    val inner = parseExpression()
                    if (pos >= tokens.size || tokens[pos] !is Token.RParen) {
                        throw FormulaParseException("閉じ括弧 ')' が不足しています")
                    }
                    pos++
                    inner
                }
                else -> throw FormulaParseException("式の構文が正しくありません")
            }
        }
    }
}
