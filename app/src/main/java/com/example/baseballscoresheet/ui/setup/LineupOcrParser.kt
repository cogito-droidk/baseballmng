package com.example.baseballscoresheet.ui.setup

import kotlin.math.abs

/**
 * OCR エンジンから取得した1テキスト断片の座標情報。
 */
data class OcrTextBox(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
    val height: Float get() = (bottom - top).coerceAtLeast(1f)
}

/**
 * スタメン表の列種別。
 */
enum class LineupColumnRole(val displayName: String) {
    ORDER("打順"),
    POSITION("守備"),
    NAME("名前"),
    NUMBER("背番号"),
    IGNORE("補助")
}

/**
 * パースされた1選手分の行データ。
 */
data class ParsedLineupRow(
    val battingOrder: Int? = null,
    val position: String = "",
    val name: String = "",
    val uniformNumber: Int? = null,
    val isReserve: Boolean = false,
    val warnings: List<String> = emptyList()
)

/**
 * OCR パース全体の結果と行数整合性フィードバック。
 */
data class LineupOcrParseResult(
    val rows: List<ParsedLineupRow>,
    val detectedTableRowCount: Int,
    val importedStarterCount: Int,
    val importedReserveCount: Int,
    val detectedHeaderColumns: Map<LineupColumnRole, String>,
    val isCountMatched: Boolean,
    val feedbackMessage: String,
    val detailWarnings: List<String>
)

/**
 * 市販複写式・Excelテンプレート・手書きボードなど様々な格子状スタメン表に対応する OCR パーサー。
 */
object LineupOcrParser {

    private val staffKeywords = listOf("監督", "コーチ", "スコアラー", "記録員", "主将", "部長", "マネージャー", "代表", "責任者")
    private val reserveSectionKeywords = listOf("控え", "控", "ベンチ", "サブ", "リザーブ")
    private val ignoreRowKeywords = listOf("大会名", "日時", "球場", "対戦", "先攻", "後攻", "チーム名", "メンバー表", "オーダー表", "スターティング")

    private val throwBatRegex = Regex("^[右左両][投・/\\s-]*[右左両]打?$")
    private val gradeRegex = Regex("^(小[1-6]年?|[1-6]年|中[1-3]年?|未入団)$")

    fun parse(
        boxes: List<OcrTextBox>,
        expectedStarterCount: Int = 9
    ): LineupOcrParseResult {
        val cleaned = boxes
            .map { it.copy(text = cleanCellText(it.text)) }
            .filter { it.text.isNotBlank() && !isPunctuationNoise(it.text) }

        if (cleaned.isEmpty()) {
            return LineupOcrParseResult(
                rows = emptyList(),
                detectedTableRowCount = 0,
                importedStarterCount = 0,
                importedReserveCount = 0,
                detectedHeaderColumns = emptyMap(),
                isCountMatched = false,
                feedbackMessage = "文字を検出できませんでした。明るい場所で表全体が写るように撮影してください。",
                detailWarnings = listOf("OCRテキストが空です")
            )
        }

        // 1. Y座標クラスタリングで行を復元
        val clusteredRows = clusterIntoRows(cleaned)

        // 2. ヘッダ行を探索（先頭〜中盤で列キーワードが2つ以上含まれる行）
        var headerRowIndex = -1
        var columnAnchors = mutableListOf<Pair<Float, LineupColumnRole>>()
        val detectedHeaderNames = linkedMapOf<LineupColumnRole, String>()

        for (idx in clusteredRows.indices) {
            val row = clusteredRows[idx]
            val matches = row.mapNotNull { box ->
                val role = detectHeaderRole(box.text)
                if (role != null) Triple(box.centerX, role, box.text) else null
            }
            val meaningfulRoles = matches.map { it.second }.filter { it != LineupColumnRole.IGNORE }.distinct()
            if (meaningfulRoles.size >= 2) {
                headerRowIndex = idx
                columnAnchors = matches
                    .sortedBy { it.first }
                    .map { it.first to it.second }
                    .toMutableList()
                matches.forEach { (_, role, rawText) ->
                    if (role != LineupColumnRole.IGNORE && role !in detectedHeaderNames) {
                        detectedHeaderNames[role] = rawText
                    }
                }
                break
            }
        }

        val dataRowsStart = if (headerRowIndex >= 0) headerRowIndex + 1 else 0
        val parsedRows = mutableListOf<ParsedLineupRow>()
        var detectedTableRows = 0
        var inReserveSection = false

        for (i in dataRowsStart until clusteredRows.size) {
            val row = clusteredRows[i].sortedBy { it.left }
            val joined = row.joinToString(" ") { it.text }

            // 監督・コーチ行は除外（ただし打順が付いている選手行、または控えセクション内の名前＋背番号付き選手行は除外しない）
            val startsWithOrder = row.firstOrNull()?.let { parseBattingOrder(it.text) } != null
            val isReservePlayerLike = inReserveSection &&
                row.any { parseUniformNumber(it.text) != null } &&
                row.any { box -> isLikelyPlayerName(box.text) && staffKeywords.none { kw -> box.text == kw } }
            if (!startsWithOrder && !isReservePlayerLike && staffKeywords.any { joined.contains(it) }) {
                continue
            }
            // 控えセクション開始の検出（「交代」単独トークンは打順途中にある場合に誤認しないよう除外）
            val isReserveHeader = reserveSectionKeywords.any { kw ->
                row.any { it.text == kw || it.text.contains("控え選手") || it.text.contains("ベンチ入り") }
            } || (row.size == 1 && row.first().text == "交代")
            if (isReserveHeader) {
                inReserveSection = true
                // ヘッダのみの行ならスキップ
                val hasPlayerLikeData = row.any { parseUniformNumber(it.text) != null } && row.any { isLikelyPlayerName(it.text) }
                if (!hasPlayerLikeData) continue
            }
            // 試合概要メタ行はスキップ
            if (ignoreRowKeywords.any { joined.contains(it) }) {
                continue
            }
            // 2つ目のヘッダ行（控え表のヘッダ等）はスキップ
            val headerRoleCount = row.count { detectHeaderRole(it.text) != null }
            if (headerRoleCount >= 2 && row.none { parseBattingOrder(it.text) != null }) {
                continue
            }

            val parsed = if (columnAnchors.isNotEmpty() && !inReserveSection) {
                parseRowWithHeaders(row, columnAnchors)
            } else {
                parseRowHeuristically(row, isReserve = inReserveSection)
            }

            if (parsed != null) {
                if (!parsed.isReserve) {
                    detectedTableRows++
                }
                parsedRows.add(parsed)
            }
        }

        // 打順が欠落しているスタメン行に連番を補完しつつ警告を付与
        val starters = parsedRows.filter { !it.isReserve }
        val reserves = parsedRows.filter { it.isReserve }

        val finalStarters = starters.mapIndexed { idx, r ->
            val order = r.battingOrder ?: (idx + 1)
            val warns = r.warnings.toMutableList()
            if (r.name.isBlank()) warns.add("${order}番: 名前が未検出")
            if (r.position.isBlank()) warns.add("${order}番: 守備位置が未検出")
            r.copy(battingOrder = order, warnings = warns)
        }
        val duplicateOrders = finalStarters
            .mapNotNull { it.battingOrder }
            .groupingBy { it }
            .eachCount()
            .filter { it.value > 1 }
            .keys
            .sorted()
        val duplicatePositions = finalStarters
            .map { it.position }
            .filter { it.isNotBlank() }
            .groupingBy { it }
            .eachCount()
            .filter { it.value > 1 }
            .keys
            .sorted()
        val finalRows = finalStarters + reserves

        val validStarterCount = finalStarters.count { it.name.isNotBlank() }
        val allWarnings = finalRows.flatMap { it.warnings }.toMutableList()
        if (duplicateOrders.isNotEmpty()) {
            allWarnings.add("打順が重複しています: ${duplicateOrders.joinToString(", ") { "${it}番" }}")
        }
        if (duplicatePositions.isNotEmpty()) {
            allWarnings.add("守備位置が重複しています: ${duplicatePositions.joinToString(", ")}")
        }

        val isMatched = detectedTableRows > 0 &&
            validStarterCount == detectedTableRows &&
            duplicateOrders.isEmpty() &&
            duplicatePositions.isEmpty() &&
            allWarnings.isEmpty()

        val feedback = buildString {
            when {
                detectedTableRows == 0 -> append("スタメン行を検出できませんでした。写真を撮り直すか手動で追加してください。")
                validStarterCount != detectedTableRows -> append("${detectedTableRows}行検出 / 有効データ${validStarterCount}名（欠損・要確認あり）")
                duplicateOrders.isNotEmpty() || duplicatePositions.isNotEmpty() -> append("${detectedTableRows}行検出 / ${validStarterCount}名取込（打順・守備位置の重複あり・要確認）")
                detectedTableRows != expectedStarterCount -> append("${detectedTableRows}行検出 / ${validStarterCount}名取込（想定${expectedStarterCount}名と件数差あり・要確認）")
                allWarnings.isNotEmpty() -> append("${detectedTableRows}行検出 / ${validStarterCount}名取込（一部項目が未検出・要確認）")
                else -> append("${detectedTableRows}行検出 / ${validStarterCount}名取込（行数・データ数一致OK）")
            }
            if (reserves.isNotEmpty()) {
                append(" ＋ 控え${reserves.size}名")
            }
        }

        return LineupOcrParseResult(
            rows = finalRows,
            detectedTableRowCount = detectedTableRows,
            importedStarterCount = validStarterCount,
            importedReserveCount = reserves.size,
            detectedHeaderColumns = detectedHeaderNames,
            isCountMatched = isMatched && detectedTableRows == expectedStarterCount,
            feedbackMessage = feedback,
            detailWarnings = allWarnings
        )
    }

    private fun clusterIntoRows(boxes: List<OcrTextBox>): List<List<OcrTextBox>> {
        val sortedByY = boxes.sortedBy { it.centerY }
        val heights = sortedByY.map { it.height }.sorted()
        val medianHeight = heights[heights.size / 2].coerceAtLeast(10f)
        val yTolerance = (medianHeight * 0.85f).coerceAtLeast(12f)

        val rows = mutableListOf<MutableList<OcrTextBox>>()
        val rowCenters = mutableListOf<Float>()

        for (box in sortedByY) {
            var matchedRowIdx = -1
            var bestDiff = Float.MAX_VALUE
            for (rIdx in rowCenters.indices) {
                val diff = abs(box.centerY - rowCenters[rIdx])
                if (diff <= yTolerance && diff < bestDiff) {
                    bestDiff = diff
                    matchedRowIdx = rIdx
                }
            }
            if (matchedRowIdx >= 0) {
                rows[matchedRowIdx].add(box)
                // 行の代表Yを平均で更新
                rowCenters[matchedRowIdx] = rows[matchedRowIdx].map { it.centerY }.average().toFloat()
            } else {
                rows.add(mutableListOf(box))
                rowCenters.add(box.centerY)
            }
        }
        return rows.map { it.sortedBy { b -> b.left } }
    }

    private fun parseRowWithHeaders(
        row: List<OcrTextBox>,
        anchors: List<Pair<Float, LineupColumnRole>>
    ): ParsedLineupRow? {
        val anchorRoles = anchors.map { it.second }.toSet()
        val buckets = mutableMapOf<LineupColumnRole, MutableList<String>>()
        for (box in row) {
            val nearestRole = anchors.minByOrNull { abs(it.first - box.centerX) }?.second ?: continue
            if (nearestRole != LineupColumnRole.IGNORE) {
                buckets.getOrPut(nearestRole) { mutableListOf() }.add(box.text)
            }
        }

        val orderCandidates = buckets[LineupColumnRole.ORDER].orEmpty()
            .mapNotNull { parseBattingOrder(it) }
            .toMutableList()
        val numCandidates = buckets[LineupColumnRole.NUMBER].orEmpty()
            .mapNotNull { parseUniformNumber(it) }
            .toMutableList()

        val posTokens = buckets[LineupColumnRole.POSITION].orEmpty()
        val hasExplicitPos = posTokens.any { normalizePosition(it, allowNumeric = false).isNotBlank() }
        val filteredPosTokens = if (hasExplicitPos) {
            posTokens.filter { parseUniformNumber(it) == null }
        } else {
            posTokens
        }
        val posRaw = filteredPosTokens.joinToString("")

        // 打順・背番号ヘッダが認識できなかった場合、守備列等に吸い込まれた数値トークンを補完する
        if (LineupColumnRole.ORDER !in anchorRoles || LineupColumnRole.NUMBER !in anchorRoles) {
            val leftoverNums = if (hasExplicitPos) {
                posTokens.filter { parseUniformNumber(it) != null }
            } else {
                emptyList()
            }
            for (tok in leftoverNums) {
                if (LineupColumnRole.ORDER !in anchorRoles && orderCandidates.isEmpty()) {
                    val ord = parseBattingOrder(tok)
                    if (ord != null) {
                        orderCandidates.add(ord)
                        continue
                    }
                }
                if (LineupColumnRole.NUMBER !in anchorRoles && numCandidates.isEmpty()) {
                    val num = parseUniformNumber(tok)
                    if (num != null) {
                        numCandidates.add(num)
                    }
                }
            }
        }

        val nameTokens = buckets[LineupColumnRole.NAME].orEmpty()
            .filterNot { isFuriganaNoise(it) || throwBatRegex.matches(it) || gradeRegex.matches(it) }
        val nameRaw = nameTokens.joinToString(" ").trim()

        val order = orderCandidates.firstOrNull()
        val position = normalizePosition(posRaw)
        val uniformNum = numCandidates.firstOrNull()
        val warnings = buildList {
            if (orderCandidates.distinct().size > 1) {
                add("打順候補が複数検出されました: ${orderCandidates.distinct().joinToString("/")}")
            }
            if (numCandidates.distinct().size > 1) {
                add("背番号候補が複数検出されました: ${numCandidates.distinct().joinToString("/")}")
            }
        }

        // 名前も打順も守備も背番号も全部取れなければノイズ行
        if (order == null && position.isBlank() && nameRaw.isBlank() && uniformNum == null) {
            return null
        }
        // 打順のみ・記号のみ等で選手らしさがないノイズ行を除外
        if (nameRaw.isBlank() && position.isBlank() && uniformNum == null) {
            return null
        }

        return ParsedLineupRow(
            battingOrder = order,
            position = position,
            name = nameRaw,
            uniformNumber = uniformNum,
            isReserve = false,
            warnings = warnings
        )
    }

    private fun parseRowHeuristically(
        row: List<OcrTextBox>,
        isReserve: Boolean
    ): ParsedLineupRow? {
        val tokens = row.flatMap { box ->
            box.text.split(Regex("[\\s\\u3000]+")).filter { it.isNotBlank() }
        }
        if (tokens.isEmpty()) return null

        var order: Int? = null
        var position = ""
        var uniformNum: Int? = null
        val nameParts = mutableListOf<String>()

        // 行内に明示的な非数字ポジションがあるか先に判定し、背番号(1..9)の守備誤消費を防ぐ
        val hasExplicitPosToken = tokens.any { normalizePosition(it, allowNumeric = false).isNotBlank() }
        val firstNameIdx = tokens.indexOfFirst { isLikelyPlayerName(it) && !throwBatRegex.matches(it) && !gradeRegex.matches(it) && it !in staffKeywords }
        val preNameTokens = if (firstNameIdx >= 0) tokens.subList(0, firstNameIdx) else tokens
        val preNameNumericCount = preNameTokens.count { parseUniformNumber(it) != null || parseBattingOrder(it) != null }
        val allowNumericPos = !hasExplicitPosToken && !isReserve && preNameNumericCount >= 3

        tokens.forEachIndexed { idx, token ->
            if (throwBatRegex.matches(token) || gradeRegex.matches(token) || token in staffKeywords) {
                return@forEachIndexed
            }
            if (!isReserve && idx == 0 && order == null) {
                val parsedOrder = parseBattingOrder(token)
                if (parsedOrder != null) {
                    order = parsedOrder
                    return@forEachIndexed
                }
            }
            if (position.isBlank()) {
                val nextToken = tokens.getOrNull(idx + 1)
                val digitPosCandidate = normalizeWidth(token).toIntOrNull()?.takeIf { it in 1..9 }?.let(::digitToPosition)
                val nextExplicitPos = nextToken?.let { normalizePosition(it, allowNumeric = false) }.orEmpty()
                val isSpaceSeparatedDigitPos = !isReserve &&
                    order != null &&
                    nameParts.isEmpty() &&
                    digitPosCandidate != null &&
                    digitPosCandidate.isNotBlank() &&
                    digitPosCandidate == nextExplicitPos
                if (isSpaceSeparatedDigitPos) {
                    // 「6 遊」のように空白区切りで1桁数字+同一守備名が並ぶ場合、先頭の1桁数字を背番号として誤消費しない
                    return@forEachIndexed
                }
                val normPos = normalizePosition(token, allowNumeric = allowNumericPos && order != null && nameParts.isEmpty())
                if (normPos.isNotBlank()) {
                    position = normPos
                    return@forEachIndexed
                }
            }
            val parsedNum = parseUniformNumber(token)
            if (parsedNum != null && uniformNum == null) {
                uniformNum = parsedNum
                return@forEachIndexed
            }
            if (isLikelyPlayerName(token)) {
                nameParts.add(token)
            }
        }

        val name = nameParts.joinToString(" ").trim()
        if (name.isBlank() && position.isBlank() && uniformNum == null) {
            return null
        }
        if (isReserve && name.isBlank()) {
            return null
        }

        return ParsedLineupRow(
            battingOrder = if (isReserve) null else order,
            position = position,
            name = name,
            uniformNumber = uniformNum,
            isReserve = isReserve
        )
    }

    internal fun detectHeaderRole(raw: String): LineupColumnRole? {
        val t = normalizeWidth(raw).replace(Regex("[\\s\\u3000]+"), "").uppercase()
        if (t.isBlank()) return null

        // ふりがな・投打・学年・備考は補助列として無視
        if (t.contains("ふりがな") || t.contains("フリガナ") || t.contains("カナ") ||
            t.contains("よみ") || t.contains("投打") || t.contains("投/打") ||
            t.contains("学年") || t.contains("備考") || t.contains("身長") || t.contains("区分")
        ) {
            return LineupColumnRole.IGNORE
        }
        if (t == "打順" || t == "打" || t == "順" || t.contains("オーダー") || t == "ORDER") {
            return LineupColumnRole.ORDER
        }
        if (t == "守備" || t == "位置" || t == "守備位置" || t == "ポジション" || t == "ポ" || t == "守" || t == "POS") {
            return LineupColumnRole.POSITION
        }
        if (t == "背番号" || t == "背番" || t == "番号" || t == "NO" || t == "NO." || t == "№" || t == "#" || t == "背") {
            return LineupColumnRole.NUMBER
        }
        if (t == "氏名" || t == "名前" || t == "選手名" || t == "選手" || t == "メンバー" || t == "NAME") {
            return LineupColumnRole.NAME
        }
        return null
    }

    internal fun parseBattingOrder(raw: String): Int? {
        val normalized = normalizeWidth(raw)
            .trim()
            .removeSuffix("番")
            .removeSuffix(".")
            .trim()
        val circledMap = mapOf(
            "①" to 1, "②" to 2, "③" to 3, "④" to 4, "⑤" to 5,
            "⑥" to 6, "⑦" to 7, "⑧" to 8, "⑨" to 9, "⑩" to 10,
            "⑪" to 11, "⑫" to 12, "⑬" to 13, "⑭" to 14, "⑮" to 15,
            "⑯" to 16, "⑰" to 17, "⑱" to 18, "⑲" to 19, "⑳" to 20
        )
        circledMap[normalized]?.let { return it }
        val num = normalized.toIntOrNull() ?: return null
        return if (num in 1..20) num else null
    }

    internal fun parseUniformNumber(raw: String): Int? {
        val normalized = normalizeWidth(raw)
            .trim()
            .replaceFirst(Regex("^(?:#|no\\.?|№)\\s*", RegexOption.IGNORE_CASE), "")
            .trim()
        val num = normalized.toIntOrNull() ?: return null
        return if (num in 0..999) num else null
    }

    /**
     * 様々な表記（数字 1..9、漢字1文字、正式名、カタカナ、英語略称）をアプリの標準守備名へ正規化する。
     */
    internal fun normalizePosition(raw: String, allowNumeric: Boolean = true): String {
        val widthNormalized = normalizeWidth(raw).trim()
        // "DH(指名打者)" / "指(DH)" / "P(投)" / "SS(遊)" のような括弧併記を両側個別に評価し、矛盾時は空文字を返す
        val bracketMatch = Regex("""^([^()（）]+)[(（]([^()（）]+)[)）]$""").matchEntire(widthNormalized)
        if (bracketMatch != null) {
            val outer = normalizePosition(bracketMatch.groupValues[1], allowNumeric = allowNumeric)
            val inner = normalizePosition(bracketMatch.groupValues[2], allowNumeric = allowNumeric)
            return when {
                outer.isNotEmpty() && inner.isNotEmpty() && outer != inner -> ""
                outer.isNotEmpty() -> outer
                else -> inner
            }
        }
        val cleaned = widthNormalized
            .replace("(", "")
            .replace(")", "")
            .replace("（", "")
            .replace("）", "")
            .trim { it.isWhitespace() || it in ".,、。・:;~" }
            .uppercase()
        if (cleaned.isBlank()) return ""

        // 「8（中堅手）」や「6 遊」「1(投)」のように数字と漢字が併記されているケースを先頭から判定
        val firstDigit = cleaned.firstOrNull()?.digitToIntOrNull()
        if (firstDigit != null && firstDigit in 1..9) {
            if (cleaned.length == 1 && allowNumeric) {
                return digitToPosition(firstDigit)
            }
            if (cleaned.length in 2..4 && cleaned.getOrNull(1)?.isDigit() != true) {
                val remainder = cleaned.substring(1).trim()
                val digitPos = digitToPosition(firstDigit)
                if (remainder.isNotEmpty() && digitPos == normalizePosition(remainder, allowNumeric = false)) {
                    return digitPos
                }
            }
        }
        if (cleaned == "DH" || cleaned == "指" || cleaned == "指名打者") {
            return "ＤＨ"
        }
        if (cleaned == "EH" || cleaned == "EP") {
            return "ＥＨ"
        }
        val nonPositionNoise = listOf("打", "側", "ランナー", "走者", "ベンチ")
        if (nonPositionNoise.any { cleaned.contains(it) }) {
            return ""
        }
        // Tボール・トスボール複合守備を通常の部分一致より先に判定する
        return when {
            cleaned.contains("レフトセンター") || cleaned == "左中" -> "レフトセンター"
            cleaned.contains("ライトセンター") || cleaned == "右中" -> "ライトセンター"
            cleaned.contains("中センター") || cleaned.contains("中セン") -> "中セン"
            cleaned.contains("第1遊撃手") || cleaned == "一遊" || cleaned == "遊1" -> "第1遊撃手"
            cleaned.contains("第2遊撃手") || cleaned == "二遊" || cleaned == "遊2" -> "第2遊撃手"
            cleaned == "投" || cleaned.contains("投手") || cleaned.contains("ピッチャー") || cleaned == "P" -> "ピッチャー"
            cleaned == "捕" || cleaned.contains("捕手") || cleaned.contains("キャッチャー") || cleaned == "C" -> "キャッチャー"
            cleaned == "一" || cleaned == "一塁" || cleaned == "一塁手" || cleaned == "1塁" || cleaned == "1塁手" || cleaned.contains("ファースト") || cleaned == "1B" -> "ファースト"
            cleaned == "二" || cleaned == "二塁" || cleaned == "二塁手" || cleaned == "2塁" || cleaned == "2塁手" || cleaned.contains("セカンド") || cleaned == "2B" -> "セカンド"
            cleaned == "三" || cleaned == "三塁" || cleaned == "三塁手" || cleaned == "3塁" || cleaned == "3塁手" || cleaned.contains("サード") || cleaned == "3B" -> "サード"
            cleaned == "遊" || cleaned.contains("遊撃") || cleaned.contains("ショート") || cleaned == "SS" -> "ショート"
            cleaned == "左" || cleaned.contains("左翼") || cleaned.contains("レフト") || cleaned == "LF" -> "レフト"
            cleaned == "中" || cleaned.contains("中堅") || cleaned.contains("センター") || cleaned == "CF" -> "センター"
            cleaned == "右" || cleaned.contains("右翼") || cleaned.contains("ライト") || cleaned == "RF" -> "ライト"
            allowNumeric && Regex("^[1-9]$").matches(cleaned) -> digitToPosition(cleaned.toInt())
            else -> ""
        }
    }

    private fun digitToPosition(d: Int): String = when (d) {
        1 -> "ピッチャー"
        2 -> "キャッチャー"
        3 -> "ファースト"
        4 -> "セカンド"
        5 -> "サード"
        6 -> "ショート"
        7 -> "レフト"
        8 -> "センター"
        9 -> "ライト"
        else -> ""
    }

    private fun cleanCellText(raw: String): String {
        return raw
            .replace(Regex("[|｜┃│─━―＿_\\[\\]【】]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun isPunctuationNoise(text: String): Boolean {
        return text.isNotBlank() && text.all { it in "-—–=/\\.,、。・:;~`'\"" }
    }

    private fun isLikelyPlayerName(token: String): Boolean {
        if (token.isBlank()) return false
        if (token.all { it.isDigit() || it in '\u2460'..'\u2473' || it in "#№.-/" }) return false
        if (detectHeaderRole(token) != null) return false
        if (reserveSectionKeywords.contains(token)) return false
        return token.length >= 2 || token.any { Character.UnicodeBlock.of(it) == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS }
    }

    private fun isFuriganaNoise(text: String): Boolean {
        val compact = text.replace(" ", "").replace("　", "")
        if (compact.length < 3) return false
        // 括弧付きのふりがな例: (すずき たろう)
        return (compact.startsWith("(") && compact.endsWith(")")) ||
            (compact.startsWith("（") && compact.endsWith("）"))
    }

    private fun normalizeWidth(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '０'..'９' -> sb.append('0' + (ch - '０'))
                in 'Ａ'..'Ｚ' -> sb.append('A' + (ch - 'Ａ'))
                in 'ａ'..'ｚ' -> sb.append('a' + (ch - 'ａ'))
                '＃' -> sb.append('#')
                '．' -> sb.append('.')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
