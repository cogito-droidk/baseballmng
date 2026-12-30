package com.example.baseballscoresheet.data

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.util.Calendar
import java.util.Locale

/**
 * 調整さん CSV から出欠データ（AttendanceRecord）をインポートするためのパーサ＆名寄せロジック。
 * JVM 単体テスト可能・minSdk 24 準拠（java.time 不使用）。
 */
object ChouseisanCsvImporter {

    /** 外部 CSV 読み込み上限サイズ（5MB） */
    const val MAX_CSV_BYTES: Long = 5L * 1024L * 1024L

    /** メンバーの紐づけ先 */
    sealed class MemberMapping {
        data class PlayerTarget(val playerId: Long) : MemberMapping()
        data class CoachTarget(val coachId: Long) : MemberMapping()
        data class GuestTarget(val guestName: String) : MemberMapping()
        data object Skip : MemberMapping()
    }

    /** 名寄せマッチの根拠 */
    enum class MatchConfidence(val label: String) {
        SAVED_ALIAS("記憶済み"),
        EXACT_PLAYER("選手一致"),
        EXACT_COACH("コーチ一致"),
        SURNAME_MATCH("苗字一致"),
        UNMATCHED("未一致")
    }

    /** CSV の1日程（または付随項目）候補 */
    data class ParsedEventRow(
        val index: Int,
        val rawLabel: String,
        val date: String,
        val title: String,
        val hasExplicitDate: Boolean,
        val selectedByDefault: Boolean,
        val statusesByColumn: List<AttendanceStatus>,
        val triangleColumnIndices: Set<Int> = emptySet(),
        val matchedExistingRecordId: Long? = null
    )

    /** CSV の1メンバー列（または転置時の行） */
    data class ParsedMemberColumn(
        val index: Int,
        val rawName: String,
        val parsedGradeHint: String?,
        val parsedNamePart: String,
        val defaultMapping: MemberMapping,
        val confidence: MatchConfidence,
        val comment: String = ""
    )

    /** CSV 全体のパース結果 */
    data class ParseResult(
        val detectedEncoding: String,
        val isTransposed: Boolean,
        val eventTitle: String,
        val events: List<ParsedEventRow>,
        val members: List<ParsedMemberColumn>,
        val warnings: List<String> = emptyList()
    )

    private val DUTY_KEYWORDS = listOf(
        "お手伝い",
        "駐車場",
        "スコアラー",
        "配車",
        "当番",
        "審判",
        "送迎",
        "弁当",
        "お茶",
        "グラウンド",
        "準備",
        "片付け"
    )

    private val HEADER_DATE_TOKENS = setOf("日程", "日付", "予定", "日時", "項目")
    private val HEADER_MEMBER_TOKENS = setOf("名前", "氏名", "メンバー", "参加者", "選手")
    private val COMMENT_TOKENS = setOf("コメント", "備考", "メモ", "自由記述")

    private val FULL_DATE_SLASH_REGEX = Regex("""(\d{4})[/-](\d{1,2})[/-](\d{1,2})""")
    private val FULL_DATE_KANJI_REGEX = Regex("""(\d{4})年(\d{1,2})月(\d{1,2})日?""")
    private val SHORT_DATE_SLASH_REGEX = Regex("""(?<!\d)(\d{1,2})/(\d{1,2})(?!\d)""")
    private val SHORT_DATE_KANJI_REGEX = Regex("""(\d{1,2})月(\d{1,2})日?""")
    private val WEEKDAY_PARENS_REGEX = Regex("""^[\s　]*[（(]\s*[月火水木金土日祝・\s]+\s*[)）]""")

    /** バイト配列の文字コード（UTF-8 / Shift_JIS）を自動判別してデコードする */
    fun decodeCsvBytes(bytes: ByteArray): Pair<String, String> {
        if (bytes.isEmpty()) return "" to "UTF-8"

        // UTF-8 BOM (EF BB BF) の検出・除去（BOM 後も厳格な UTF-8 デコードを適用し、不正バイトは MS932/Shift_JIS フォールバック）
        val hasUtf8Bom = bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        val offset = if (hasUtf8Bom) 3 else 0

        val utf8Decoder = StandardCharsets.UTF_8
            .newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)

        return try {
            val decoded = utf8Decoder.decode(ByteBuffer.wrap(bytes, offset, bytes.size - offset)).toString()
            decoded to "UTF-8"
        } catch (_: CharacterCodingException) {
            val sjisCharset = runCatching { Charset.forName("MS932") }
                .getOrElse { Charset.forName("Shift_JIS") }
            String(bytes, offset, bytes.size - offset, sjisCharset) to "Shift_JIS"
        }
    }

    /** RFC4180 準拠で CSV テキストを行・セルの2次元リストにパースする */
    fun parseCsvRows(text: String): List<List<String>> = parseCsvRowsWithWarning(text).first

    private fun parseCsvRowsWithWarning(text: String): Pair<List<List<String>>, Boolean> {
        if (text.isEmpty()) return emptyList<List<String>>() to false
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val currentCell = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < text.length) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        currentCell.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    currentCell.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> {
                        if (currentCell.all { it.isWhitespace() }) {
                            currentCell.setLength(0)
                            inQuotes = true
                        } else {
                            currentCell.append(ch)
                        }
                    }
                    ',' -> {
                        currentRow.add(currentCell.toString().trim())
                        currentCell.setLength(0)
                    }
                    '\r' -> {
                        if (i + 1 < text.length && text[i + 1] == '\n') {
                            i++
                        }
                        currentRow.add(currentCell.toString().trim())
                        currentCell.setLength(0)
                        if (currentRow.any { it.isNotEmpty() }) {
                            rows.add(currentRow.toList())
                        }
                        currentRow.clear()
                    }
                    '\n' -> {
                        currentRow.add(currentCell.toString().trim())
                        currentCell.setLength(0)
                        if (currentRow.any { it.isNotEmpty() }) {
                            rows.add(currentRow.toList())
                        }
                        currentRow.clear()
                    }
                    else -> currentCell.append(ch)
                }
            }
            i++
        }

        if (currentCell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentCell.toString().trim())
            if (currentRow.any { it.isNotEmpty() }) {
                rows.add(currentRow.toList())
            }
        }

        return rows to inQuotes
    }

    /**
     * 調整さん CSV バイト列を解析し、日程・メンバー・名寄せ結果のプレビュー情報を返す。
     */
    fun parseCsv(
        bytes: ByteArray,
        defaultYear: Int = Calendar.getInstance().get(Calendar.YEAR),
        eligiblePlayers: List<Player>,
        eligibleCoaches: List<Coach>,
        existingRecords: List<AttendanceRecord> = emptyList(),
        savedAliases: List<AttendanceImportAlias> = emptyList(),
        forceTransposed: Boolean? = null,
        teamId: Long? = null
    ): ParseResult {
        val (text, encoding) = decodeCsvBytes(bytes)
        val (rawRows, hasUnclosedQuote) = parseCsvRowsWithWarning(text)
        val initialWarnings = if (hasUnclosedQuote) {
            listOf("CSV内に閉じられていない引用符（\"）があります。一部のセルが意図せず結合されている可能性があります。")
        } else {
            emptyList()
        }
        if (rawRows.isEmpty()) {
            return ParseResult(
                detectedEncoding = encoding,
                isTransposed = forceTransposed ?: false,
                eventTitle = "",
                events = emptyList(),
                members = emptyList(),
                warnings = initialWarnings + "CSVデータが空です"
            )
        }

        // 先頭行がイベント名（例: "11月出欠表" のように1列目だけ埋まっている行）ならタイトルとして分離
        var eventTitle = ""
        var dataStartIndex = 0
        if (rawRows.size >= 2) {
            val first = rawRows.first()
            val nonEmptyCells = first.count { it.isNotEmpty() }
            val firstCell = first.firstOrNull().orEmpty()
            if (nonEmptyCells == 1 &&
                firstCell !in HEADER_DATE_TOKENS &&
                firstCell !in HEADER_MEMBER_TOKENS &&
                !hasExplicitDateToken(firstCell)
            ) {
                eventTitle = firstCell
                dataStartIndex = 1
            }
        }

        val tableRows = rawRows.drop(dataStartIndex)
        if (tableRows.size < 2) {
            return ParseResult(
                detectedEncoding = encoding,
                isTransposed = forceTransposed ?: false,
                eventTitle = eventTitle,
                events = emptyList(),
                members = emptyList(),
                warnings = initialWarnings + "日程とメンバーの行・列が不足しています"
            )
        }

        val isTransposed = forceTransposed ?: detectTransposed(tableRows)

        val result = if (!isTransposed) {
            parseStandardOrientation(
                rows = tableRows,
                encoding = encoding,
                eventTitle = eventTitle,
                defaultYear = defaultYear,
                eligiblePlayers = eligiblePlayers,
                eligibleCoaches = eligibleCoaches,
                existingRecords = existingRecords,
                savedAliases = savedAliases,
                teamId = teamId
            )
        } else {
            parseTransposedOrientation(
                rows = tableRows,
                encoding = encoding,
                eventTitle = eventTitle,
                defaultYear = defaultYear,
                eligiblePlayers = eligiblePlayers,
                eligibleCoaches = eligibleCoaches,
                existingRecords = existingRecords,
                savedAliases = savedAliases,
                teamId = teamId
            )
        }
        return if (initialWarnings.isNotEmpty()) {
            result.copy(warnings = initialWarnings + result.warnings)
        } else {
            result
        }
    }

    private fun detectTransposed(rows: List<List<String>>): Boolean {
        val headerRow = findHeaderRowIndex(rows)
        val header = rows[headerRow]
        val headerDateCount = header.drop(1).count { hasExplicitDateToken(it) }
        val firstColDateCount = rows.drop(headerRow + 1).count { row ->
            hasExplicitDateToken(row.firstOrNull().orEmpty())
        }
        val firstHeaderCell = header.firstOrNull().orEmpty()

        if (firstHeaderCell in HEADER_DATE_TOKENS && firstColDateCount > 0) {
            return false
        }
        if (firstHeaderCell in HEADER_MEMBER_TOKENS && headerDateCount > 0) {
            return true
        }
        return headerDateCount > firstColDateCount && headerDateCount >= 1
    }

    private fun findHeaderRowIndex(rows: List<List<String>>): Int {
        rows.forEachIndexed { idx, row ->
            val first = row.firstOrNull().orEmpty()
            if (first in HEADER_DATE_TOKENS || first in HEADER_MEMBER_TOKENS) {
                return idx
            }
        }
        return 0
    }

    private fun parseStandardOrientation(
        rows: List<List<String>>,
        encoding: String,
        eventTitle: String,
        defaultYear: Int,
        eligiblePlayers: List<Player>,
        eligibleCoaches: List<Coach>,
        existingRecords: List<AttendanceRecord>,
        savedAliases: List<AttendanceImportAlias>,
        teamId: Long? = null
    ): ParseResult {
        val headerIdx = findHeaderRowIndex(rows)
        val headerRow = rows[headerIdx]
        val memberNames = headerRow.drop(1)
        val validMemberIndices = memberNames.mapIndexedNotNull { offset, name ->
            if (name.isBlank() || name in COMMENT_TOKENS) null else offset + 1
        }

        val bodyRows = rows.drop(headerIdx + 1)
        val commentRows = bodyRows.filter { row ->
            row.firstOrNull().orEmpty().trim() in COMMENT_TOKENS
        }

        val members = validMemberIndices.mapIndexed { memberPos, colIdx ->
            val rawName = headerRow.getOrNull(colIdx).orEmpty()
            val comment = commentRows.mapNotNull { cRow ->
                cRow.getOrNull(colIdx)?.trim()?.takeIf { it.isNotEmpty() }
            }.distinct().joinToString(" / ")
            buildParsedMemberColumn(
                index = memberPos,
                rawName = rawName,
                eligiblePlayers = eligiblePlayers,
                eligibleCoaches = eligibleCoaches,
                savedAliases = savedAliases,
                comment = comment
            )
        }

        var lastDate: String? = null
        val events = mutableListOf<ParsedEventRow>()
        val warnings = mutableListOf<String>()

        bodyRows.forEach { row ->
            val rawLabel = row.firstOrNull().orEmpty().trim()
            if (rawLabel.isEmpty() || rawLabel in COMMENT_TOKENS) {
                return@forEach
            }
            val parsedDateInfo = parseDateAndTitle(
                rawLabel = rawLabel,
                defaultYear = defaultYear,
                fallbackDate = lastDate
            )
            if (parsedDateInfo.invalidDateToken != null) {
                warnings.add("無効な日付を検出しました: ${parsedDateInfo.invalidDateToken}")
            }
            if (parsedDateInfo.hasExplicitDate && parsedDateInfo.date.isNotEmpty()) {
                lastDate = parsedDateInfo.date
            }
            val rawCells = validMemberIndices.map { colIdx ->
                row.getOrNull(colIdx).orEmpty()
            }
            val statuses = rawCells.map { parseStatusSymbol(it) }
            val triangleIndices = rawCells.mapIndexedNotNull { memberPos, cell ->
                if (isTriangleSymbol(cell)) memberPos else null
            }.toSet()
            val matchedExisting = if (parsedDateInfo.date.isNotEmpty()) {
                findMatchingExistingRecord(
                    date = parsedDateInfo.date,
                    title = parsedDateInfo.title,
                    existingRecords = existingRecords,
                    teamId = teamId
                )?.id
            } else {
                null
            }
            events.add(
                ParsedEventRow(
                    index = events.size,
                    rawLabel = rawLabel,
                    date = parsedDateInfo.date,
                    title = parsedDateInfo.title,
                    hasExplicitDate = parsedDateInfo.hasExplicitDate,
                    selectedByDefault = isSelectedByDefault(rawLabel, parsedDateInfo.hasExplicitDate),
                    statusesByColumn = statuses,
                    triangleColumnIndices = triangleIndices,
                    matchedExistingRecordId = matchedExisting
                )
            )
        }

        if (members.isEmpty()) warnings.add("メンバー列を検出できませんでした")
        if (events.isEmpty()) warnings.add("日程行を検出できませんでした")

        return ParseResult(
            detectedEncoding = encoding,
            isTransposed = false,
            eventTitle = eventTitle,
            events = events,
            members = members,
            warnings = warnings
        )
    }

    private fun parseTransposedOrientation(
        rows: List<List<String>>,
        encoding: String,
        eventTitle: String,
        defaultYear: Int,
        eligiblePlayers: List<Player>,
        eligibleCoaches: List<Coach>,
        existingRecords: List<AttendanceRecord>,
        savedAliases: List<AttendanceImportAlias>,
        teamId: Long? = null
    ): ParseResult {
        val headerIdx = findHeaderRowIndex(rows)
        val headerRow = rows[headerIdx]
        val validEventColIndices = headerRow.mapIndexedNotNull { colIdx, label ->
            if (colIdx == 0 || label.isBlank() || label in COMMENT_TOKENS) null else colIdx
        }
        val commentColIndices = headerRow.mapIndexedNotNull { colIdx, label ->
            if (colIdx > 0 && label.trim() in COMMENT_TOKENS) colIdx else null
        }

        val memberRows = rows.drop(headerIdx + 1).filter { row ->
            val name = row.firstOrNull().orEmpty().trim()
            name.isNotEmpty() && name !in COMMENT_TOKENS
        }

        val members = memberRows.mapIndexed { idx, row ->
            val comment = commentColIndices.mapNotNull { colIdx ->
                row.getOrNull(colIdx)?.trim()?.takeIf { it.isNotEmpty() }
            }.distinct().joinToString(" / ")
            buildParsedMemberColumn(
                index = idx,
                rawName = row.first().trim(),
                eligiblePlayers = eligiblePlayers,
                eligibleCoaches = eligibleCoaches,
                savedAliases = savedAliases,
                comment = comment
            )
        }

        var lastDate: String? = null
        val events = mutableListOf<ParsedEventRow>()
        val warnings = mutableListOf<String>()

        validEventColIndices.forEach { colIdx ->
            val rawLabel = headerRow.getOrNull(colIdx).orEmpty().trim()
            val parsedDateInfo = parseDateAndTitle(
                rawLabel = rawLabel,
                defaultYear = defaultYear,
                fallbackDate = lastDate
            )
            if (parsedDateInfo.invalidDateToken != null) {
                warnings.add("無効な日付を検出しました: ${parsedDateInfo.invalidDateToken}")
            }
            if (parsedDateInfo.hasExplicitDate && parsedDateInfo.date.isNotEmpty()) {
                lastDate = parsedDateInfo.date
            }
            val rawCells = memberRows.map { mRow ->
                mRow.getOrNull(colIdx).orEmpty()
            }
            val statuses = rawCells.map { parseStatusSymbol(it) }
            val triangleIndices = rawCells.mapIndexedNotNull { memberIdx, cell ->
                if (isTriangleSymbol(cell)) memberIdx else null
            }.toSet()
            val matchedExisting = if (parsedDateInfo.date.isNotEmpty()) {
                findMatchingExistingRecord(
                    date = parsedDateInfo.date,
                    title = parsedDateInfo.title,
                    existingRecords = existingRecords,
                    teamId = teamId
                )?.id
            } else {
                null
            }
            events.add(
                ParsedEventRow(
                    index = events.size,
                    rawLabel = rawLabel,
                    date = parsedDateInfo.date,
                    title = parsedDateInfo.title,
                    hasExplicitDate = parsedDateInfo.hasExplicitDate,
                    selectedByDefault = isSelectedByDefault(rawLabel, parsedDateInfo.hasExplicitDate),
                    statusesByColumn = statuses,
                    triangleColumnIndices = triangleIndices,
                    matchedExistingRecordId = matchedExisting
                )
            )
        }

        if (members.isEmpty()) warnings.add("メンバー行を検出できませんでした")
        if (events.isEmpty()) warnings.add("日程列を検出できませんでした")

        return ParseResult(
            detectedEncoding = encoding,
            isTransposed = true,
            eventTitle = eventTitle,
            events = events,
            members = members,
            warnings = warnings
        )
    }

    private data class DateTitleInfo(
        val date: String,
        val title: String,
        val hasExplicitDate: Boolean,
        val invalidDateToken: String? = null
    )

    fun hasExplicitDateToken(raw: String): Boolean {
        val norm = normalizeDigitsAndWidth(raw)
        return FULL_DATE_SLASH_REGEX.containsMatchIn(norm) ||
            FULL_DATE_KANJI_REGEX.containsMatchIn(norm) ||
            SHORT_DATE_SLASH_REGEX.containsMatchIn(norm) ||
            SHORT_DATE_KANJI_REGEX.containsMatchIn(norm)
    }

    private fun parseDateAndTitle(
        rawLabel: String,
        defaultYear: Int,
        fallbackDate: String?
    ): DateTitleInfo {
        val norm = normalizeDigitsAndWidth(rawLabel)
        var year = defaultYear
        var month = 0
        var day = 0
        var matchEnd = -1
        var hasExplicitYear = false

        FULL_DATE_SLASH_REGEX.find(norm)?.let { m ->
            year = m.groupValues[1].toIntOrNull() ?: defaultYear
            month = m.groupValues[2].toIntOrNull() ?: 0
            day = m.groupValues[3].toIntOrNull() ?: 0
            matchEnd = m.range.last + 1
            hasExplicitYear = true
        } ?: FULL_DATE_KANJI_REGEX.find(norm)?.let { m ->
            year = m.groupValues[1].toIntOrNull() ?: defaultYear
            month = m.groupValues[2].toIntOrNull() ?: 0
            day = m.groupValues[3].toIntOrNull() ?: 0
            matchEnd = m.range.last + 1
            hasExplicitYear = true
        } ?: SHORT_DATE_SLASH_REGEX.find(norm)?.let { m ->
            month = m.groupValues[1].toIntOrNull() ?: 0
            day = m.groupValues[2].toIntOrNull() ?: 0
            matchEnd = m.range.last + 1
        } ?: SHORT_DATE_KANJI_REGEX.find(norm)?.let { m ->
            month = m.groupValues[1].toIntOrNull() ?: 0
            day = m.groupValues[2].toIntOrNull() ?: 0
            matchEnd = m.range.last + 1
        }

        if (matchEnd >= 0 && month in 1..12 && day in 1..31) {
            if (!hasExplicitYear && !fallbackDate.isNullOrBlank()) {
                val parts = fallbackDate.split("-")
                val prevYear = parts.getOrNull(0)?.toIntOrNull()
                val prevMonth = parts.getOrNull(1)?.toIntOrNull()
                if (prevYear != null && prevMonth != null) {
                    year = when {
                        prevMonth >= 10 && month <= 3 -> prevYear + 1
                        prevMonth <= 3 && month >= 10 -> prevYear - 1
                        else -> prevYear
                    }
                }
            }
            if (SeasonLogic.isValidCalendarDate(year, month, day)) {
                val formattedDate = String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
                val tailRaw = rawLabel.substring(matchEnd.coerceAtMost(rawLabel.length))
                val withoutWeekday = WEEKDAY_PARENS_REGEX.replace(tailRaw, "").trim()
                val title = withoutWeekday.ifEmpty { "出欠" }
                return DateTitleInfo(
                    date = formattedDate,
                    title = title,
                    hasExplicitDate = true
                )
            } else {
                return DateTitleInfo(
                    date = "",
                    title = rawLabel.trim(),
                    hasExplicitDate = false,
                    invalidDateToken = rawLabel.trim()
                )
            }
        } else if (matchEnd >= 0) {
            return DateTitleInfo(
                date = "",
                title = rawLabel.trim(),
                hasExplicitDate = false,
                invalidDateToken = rawLabel.trim()
            )
        }

        return DateTitleInfo(
            date = fallbackDate.orEmpty(),
            title = rawLabel.trim(),
            hasExplicitDate = false
        )
    }

    /**
     * 日付があり、かつ付随当番キーワード（お手伝い・駐車場・スコアラー・配車 等）を含まない行のみ既定 ON にする。
     */
    fun isSelectedByDefault(rawLabel: String, hasExplicitDate: Boolean): Boolean {
        if (!hasExplicitDate) return false
        val normalized = normalizeDigitsAndWidth(rawLabel)
        val hasDutyKeyword = DUTY_KEYWORDS.any { normalized.contains(it) }
        return !hasDutyKeyword
    }

    /** 調整さんの「△」記号かどうかを判定する（注釈付き "△(午前のみ)" 等も対応） */
    fun isTriangleSymbol(raw: String): Boolean {
        val t = raw.trim()
        val head = t.firstOrNull() ?: return false
        return head == '△' || head == '▲'
    }

    /** 調整さんの出欠記号を AttendanceStatus へ変換する（○・△いずれも参加扱い、注釈付きも認識） */
    fun parseStatusSymbol(raw: String): AttendanceStatus {
        val t = raw.trim()
        if (t.isEmpty()) return AttendanceStatus.UNDECIDED
        val head = t.first()
        if (head == '○' || head == '◯' || head == '〇' || isTriangleSymbol(t) || t.equals("o", ignoreCase = true)) {
            return AttendanceStatus.PRESENT
        }
        if (head == '×' || head == '✕' || head == '✖' || t.equals("x", ignoreCase = true) ||
            t.startsWith("欠席") || t.startsWith("不可")
        ) {
            return AttendanceStatus.ABSENT
        }
        if (t.startsWith("参加") || t.startsWith("出席")) {
            val isExplicitAbsentPrefix = listOf(
                "参加不可", "参加NG", "参加ng", "出席不可", "出席NG", "出席ng",
                "参加できません", "出席できません", "参加出来ません", "参加できない", "出席出来ません", "出席できない"
            ).any { t.startsWith(it, ignoreCase = true) }
            if (isExplicitAbsentPrefix) return AttendanceStatus.ABSENT
            val hasUndecided = listOf("未定", "保留", "調整", "？", "?", "△")
                .any { t.contains(it) }
            if (hasUndecided) return AttendanceStatus.UNDECIDED
            val hasPartialAttendance = (t.contains("午前") && t.contains("午後")) ||
                ((t.contains("午前") || t.contains("午後")) && (t.contains("欠席") || t.contains("遅刻") || t.contains("早退")))
            if (hasPartialAttendance) return AttendanceStatus.PRESENT
            val hasNegation = listOf(
                "不可", "できない", "できません", "できぬ", "できず", "できなさそう",
                "出来ません", "出来ない", "出来ず", "しない", "しません", "せず",
                "NG", "ng", "欠席", "×", "✕", "✖", "参加なし", "出席なし", "不参加", "無理", "むり"
            ).any { t.contains(it) }
            if (hasNegation) return AttendanceStatus.ABSENT
            return AttendanceStatus.PRESENT
        }
        val hasPartialKeyword = t.contains("欠席") || t.contains("早退") || t.contains("遅刻")
        val hasAttendKeyword = t.contains("参加") || t.contains("出席")
        if (hasPartialKeyword && hasAttendKeyword) {
            return AttendanceStatus.PRESENT
        }
        return AttendanceStatus.UNDECIDED
    }

    /** 紐づけ記憶用の正規化キーを生成する */
    fun normalizeAliasKey(rawName: String): String = normalizePersonName(rawName)

    private fun resolveSavedAlias(
        rawName: String,
        savedAliases: List<AttendanceImportAlias>,
        eligiblePlayers: List<Player>,
        eligibleCoaches: List<Coach>
    ): Pair<MemberMapping, MatchConfidence>? {
        if (savedAliases.isEmpty()) return null
        val key = normalizeAliasKey(rawName)
        if (key.isEmpty()) return null
        val alias = savedAliases.firstOrNull { it.normalizedSourceName == key } ?: return null
        return when (alias.targetType) {
            AttendanceImportAliasTargetType.PLAYER -> {
                val targetId = alias.targetId ?: return null
                if (eligiblePlayers.any { it.id == targetId }) {
                    MemberMapping.PlayerTarget(targetId) to MatchConfidence.SAVED_ALIAS
                } else {
                    null
                }
            }
            AttendanceImportAliasTargetType.COACH -> {
                val targetId = alias.targetId ?: return null
                if (eligibleCoaches.any { it.id == targetId }) {
                    MemberMapping.CoachTarget(targetId) to MatchConfidence.SAVED_ALIAS
                } else {
                    null
                }
            }
            AttendanceImportAliasTargetType.GUEST -> {
                val gName = alias.guestName.trim()
                if (gName.isNotEmpty()) {
                    MemberMapping.GuestTarget(gName) to MatchConfidence.SAVED_ALIAS
                } else {
                    null
                }
            }
        }
    }

    private fun buildParsedMemberColumn(
        index: Int,
        rawName: String,
        eligiblePlayers: List<Player>,
        eligibleCoaches: List<Coach>,
        savedAliases: List<AttendanceImportAlias>,
        comment: String = ""
    ): ParsedMemberColumn {
        val (gradeHint, namePart, isCoachHint) = splitGradeAndName(rawName)
        val (mapping, confidence) = resolveSavedAlias(
            rawName = rawName,
            savedAliases = savedAliases,
            eligiblePlayers = eligiblePlayers,
            eligibleCoaches = eligibleCoaches
        ) ?: matchMember(
            rawName = rawName,
            gradeHint = gradeHint,
            namePart = namePart,
            isCoachHint = isCoachHint,
            eligiblePlayers = eligiblePlayers,
            eligibleCoaches = eligibleCoaches
        )
        return ParsedMemberColumn(
            index = index,
            rawName = rawName,
            parsedGradeHint = gradeHint,
            parsedNamePart = namePart,
            defaultMapping = mapping,
            confidence = confidence,
            comment = comment
        )
    }

    /**
     * "6年_山田太郎" / "6_山田 太郎" / "コーチ_佐藤" 等を学年ヒントと氏名部分に分解する。
     */
    fun splitGradeAndName(raw: String): Triple<String?, String, Boolean> {
        val normalized = raw.trim()
        val sepIndex = normalized.indexOfAny(charArrayOf('_', '＿'))
        if (sepIndex > 0 && sepIndex < normalized.length - 1) {
            val prefix = normalized.substring(0, sepIndex).trim()
            val suffix = normalized.substring(sepIndex + 1).trim()
            val gradeHint = normalizeGradeHint(prefix)
            val isCoachHint = prefix.contains("コーチ") || prefix.contains("監督") ||
                prefix.contains("代表") || prefix.contains("指導")
            return Triple(gradeHint, suffix, isCoachHint)
        }
        return Triple(null, normalized, false)
    }

    private fun normalizeGradeHint(rawPrefix: String): String? {
        val norm = normalizeDigitsAndWidth(rawPrefix)
        val digitMatch = Regex("""(?<!\d)([1-6])(?!\d)""").find(norm)
        if (digitMatch != null && !norm.contains("父") && !norm.contains("母")) {
            return "${digitMatch.groupValues[1]}年"
        }
        return when {
            norm.contains("未入団") || norm.contains("年長") || norm.contains("年中") || norm.contains("園") ->
                Player.GRADE_PRE_ENROLLED
            norm.contains("一般") -> "一般"
            else -> null
        }
    }

    fun matchMember(
        rawName: String,
        gradeHint: String?,
        namePart: String,
        isCoachHint: Boolean,
        eligiblePlayers: List<Player>,
        eligibleCoaches: List<Coach>
    ): Pair<MemberMapping, MatchConfidence> {
        val candidateNames = buildNameCandidates(namePart)
        val fullCandidates = buildNameCandidates(rawName)

        // 1. コーチヒントがある場合はコーチ優先で照合
        if (isCoachHint) {
            matchCoachFromPool(eligibleCoaches, candidateNames + fullCandidates)?.let { return it }
        }

        // 2. 学年ヒントが一致する選手を最優先で照合
        if (gradeHint != null) {
            val gradePlayers = eligiblePlayers.filter {
                normalizeGradeHint(it.grade) == gradeHint || it.grade == gradeHint
            }
            matchPlayerFromPool(gradePlayers, candidateNames)?.let { return it }
        }

        // 3. 全選手から照合
        if (!isCoachHint) {
            matchPlayerFromPool(eligiblePlayers, candidateNames)?.let { return it }
            if (namePart != rawName) {
                matchPlayerFromPool(eligiblePlayers, fullCandidates)?.let { return it }
            }
        }

        // 4. 全コーチから照合
        matchCoachFromPool(eligibleCoaches, candidateNames)?.let { return it }
        if (namePart != rawName) {
            matchCoachFromPool(eligibleCoaches, fullCandidates)?.let { return it }
        }

        return MemberMapping.Skip to MatchConfidence.UNMATCHED
    }

    private fun matchPlayerFromPool(
        pool: List<Player>,
        candidates: List<String>
    ): Pair<MemberMapping, MatchConfidence>? {
        if (pool.isEmpty()) return null

        // 完全一致 / 空白除去一致
        for (cand in candidates) {
            val exact = pool.filter { normalizePersonName(it.name) == cand }
            if (exact.size == 1) {
                return MemberMapping.PlayerTarget(exact.first().id) to MatchConfidence.EXACT_PLAYER
            }
        }

        // ふりがな一致
        for (cand in candidates) {
            val kanaMatch = pool.filter {
                it.kana.isNotBlank() && normalizePersonName(it.kana) == cand
            }
            if (kanaMatch.size == 1) {
                return MemberMapping.PlayerTarget(kanaMatch.first().id) to MatchConfidence.EXACT_PLAYER
            }
        }

        // 苗字一致（一意な場合のみ）
        for (cand in candidates) {
            if (cand.length < 2) continue
            val surnameMatch = pool.filter { player ->
                val surname = extractSurname(player.name)
                surname.isNotEmpty() && surname == cand
            }
            if (surnameMatch.size == 1) {
                return MemberMapping.PlayerTarget(surnameMatch.first().id) to MatchConfidence.SURNAME_MATCH
            }
        }

        return null
    }

    private fun matchCoachFromPool(
        pool: List<Coach>,
        candidates: List<String>
    ): Pair<MemberMapping, MatchConfidence>? {
        if (pool.isEmpty()) return null

        for (cand in candidates) {
            val exact = pool.filter { normalizePersonName(it.name) == cand }
            if (exact.size == 1) {
                return MemberMapping.CoachTarget(exact.first().id) to MatchConfidence.EXACT_COACH
            }
        }

        for (cand in candidates) {
            if (cand.length < 2) continue
            val surnameMatch = pool.filter { coach ->
                val surname = extractSurname(coach.name)
                surname.isNotEmpty() && surname == cand
            }
            if (surnameMatch.size == 1) {
                return MemberMapping.CoachTarget(surnameMatch.first().id) to MatchConfidence.SURNAME_MATCH
            }
        }

        return null
    }

    private fun buildNameCandidates(raw: String): List<String> {
        val base = raw.trim()
        if (base.isEmpty()) return emptyList()
        val stripped = base
            .replace(Regex("""^[#＃]?\d+[\s.．:：_-]*"""), "")
            .replace(Regex("""[（(].*?[)）]"""), "")
            .replace(Regex("""(監督|コーチ|さん|くん|ちゃん)$"""), "")
            .trim()
        return listOf(
            normalizePersonName(base),
            normalizePersonName(stripped)
        ).filter { it.isNotEmpty() }.distinct()
    }

    private fun normalizePersonName(name: String): String {
        return normalizeDigitsAndWidth(name)
            .replace(" ", "")
            .replace("　", "")
            .trim()
    }

    private fun extractSurname(fullName: String): String {
        val trimmed = fullName.trim()
        val parts = trimmed.split(Regex("""[\s　]+"""))
        return if (parts.size >= 2) {
            normalizePersonName(parts.first())
        } else {
            ""
        }
    }

    private fun normalizeDigitsAndWidth(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val mapped = when (ch) {
                in '０'..'９' -> ('0'.code + (ch.code - '０'.code)).toChar()
                '／' -> '/'
                '－', '―', '−' -> '-'
                '（' -> '('
                '）' -> ')'
                else -> ch
            }
            sb.append(mapped)
        }
        return sb.toString()
    }

    private fun findMatchingExistingRecord(
        date: String,
        title: String,
        existingRecords: List<AttendanceRecord>,
        teamId: Long? = null,
        usedExistingIds: Set<Long> = emptySet(),
        allowSingleDateFallback: Boolean = true
    ): AttendanceRecord? {
        val sameDate = existingRecords.filter {
            it.date == date &&
                (teamId == null || it.teamId == teamId) &&
                it.id !in usedExistingIds
        }
        if (sameDate.isEmpty()) return null
        val normalizedTitle = title.trim()
        sameDate.firstOrNull { it.title.trim() == normalizedTitle }?.let { return it }
        if (allowSingleDateFallback && sameDate.size == 1) return sameDate.first()
        return null
    }

    /**
     * プレビュー画面でのユーザー選択をもとに、保存用の AttendanceRecord リストを生成する。
     */
    fun buildRecordsToSave(
        parseResult: ParseResult,
        selectedEventIndices: Set<Int>,
        memberMappings: Map<Int, MemberMapping>,
        teamId: Long,
        seasonId: Long?,
        divisionIds: List<Long>,
        existingRecords: List<AttendanceRecord>
    ): List<AttendanceRecord> {
        val records = mutableListOf<AttendanceRecord>()
        val selectedEvents = parseResult.events.filter {
            it.index in selectedEventIndices && it.date.isNotBlank()
        }
        val selectedCountByDate = selectedEvents.groupingBy { it.date }.eachCount()
        val usedExistingIds = mutableSetOf<Long>()

        selectedEvents.forEach { event ->
            val existing = findMatchingExistingRecord(
                date = event.date,
                title = event.title,
                existingRecords = existingRecords,
                teamId = teamId,
                usedExistingIds = usedExistingIds,
                allowSingleDateFallback = (selectedCountByDate[event.date] ?: 0) == 1
            )
            if (existing != null) {
                usedExistingIds.add(existing.id)
            }

            val playerStatuses = (existing?.playerStatuses ?: emptyMap()).toMutableMap()
            val playerNotes = (existing?.playerNotes ?: emptyMap()).toMutableMap()
            val coachStatuses = (existing?.coachStatuses ?: emptyMap()).toMutableMap()
            val coachNotes = (existing?.coachNotes ?: emptyMap()).toMutableMap()
            val guestNames = (existing?.guestPlayerNames ?: emptyList()).toMutableList()

            val seenPlayerIds = mutableSetOf<Long>()
            val seenCoachIds = mutableSetOf<Long>()
            parseResult.members.forEach { member ->
                val status = event.statusesByColumn.getOrNull(member.index) ?: return@forEach
                val isTriangleWithComment = member.index in event.triangleColumnIndices && member.comment.isNotBlank()
                when (val mapping = memberMappings[member.index] ?: member.defaultMapping) {
                    is MemberMapping.PlayerTarget -> {
                        seenPlayerIds.add(mapping.playerId)
                        // 重複マッピング時は確定済みを UNDECIDED で上書きしない
                        val current = playerStatuses[mapping.playerId]
                        if (status != AttendanceStatus.UNDECIDED || current == null || current == AttendanceStatus.UNDECIDED) {
                            playerStatuses[mapping.playerId] = status
                        }
                        if (isTriangleWithComment) {
                            appendNoteIfAbsent(playerNotes, mapping.playerId, member.comment)
                        }
                    }
                    is MemberMapping.CoachTarget -> {
                        seenCoachIds.add(mapping.coachId)
                        val current = coachStatuses[mapping.coachId]
                        if (status != AttendanceStatus.UNDECIDED || current == null || current == AttendanceStatus.UNDECIDED) {
                            coachStatuses[mapping.coachId] = status
                        }
                        if (isTriangleWithComment) {
                            appendNoteIfAbsent(coachNotes, mapping.coachId, member.comment)
                        }
                    }
                    is MemberMapping.GuestTarget -> {
                        val gName = mapping.guestName.trim()
                        if (gName.isNotEmpty()) {
                            when (status) {
                                AttendanceStatus.PRESENT -> {
                                    if (gName !in guestNames) {
                                        guestNames.add(gName)
                                    }
                                }
                                AttendanceStatus.ABSENT -> {
                                    guestNames.removeAll { it.trim() == gName }
                                }
                                AttendanceStatus.UNDECIDED -> Unit
                            }
                        }
                    }
                    MemberMapping.Skip -> Unit
                }
            }

            if (existing != null) {
                records.add(
                    existing.copy(
                        playerStatuses = playerStatuses,
                        playerNotes = playerNotes,
                        coachStatuses = coachStatuses,
                        coachNotes = coachNotes,
                        guestPlayerNames = guestNames,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            } else {
                records.add(
                    AttendanceRecord(
                        id = 0L,
                        teamId = teamId,
                        seasonId = seasonId,
                        divisionIds = divisionIds.distinct().sorted(),
                        date = event.date,
                        title = event.title,
                        playerStatuses = playerStatuses,
                        playerNotes = playerNotes,
                        coachStatuses = coachStatuses,
                        coachNotes = coachNotes,
                        guestPlayerNames = guestNames
                    )
                )
            }
        }

        return records
    }

    private fun appendNoteIfAbsent(
        notes: MutableMap<Long, String>,
        id: Long,
        comment: String
    ) {
        val trimmedComment = comment.trim()
        if (trimmedComment.isEmpty()) return
        val current = notes[id]?.trim().orEmpty()
        notes[id] = when {
            current.isEmpty() -> trimmedComment
            current.contains(trimmedComment) -> current
            else -> "$current / $trimmedComment"
        }
    }

    /**
     * プレビュー画面での紐づけ結果から、次回以降のために記憶するエイリアス一覧を生成する。
     * Skip は誤記憶を防ぐため除外する。
     */
    fun buildAliasesToSave(
        parseResult: ParseResult,
        memberMappings: Map<Int, MemberMapping>,
        teamId: Long
    ): List<AttendanceImportAlias> {
        return parseResult.members.mapNotNull { member ->
            val key = normalizeAliasKey(member.rawName)
            if (key.isEmpty()) return@mapNotNull null
            when (val mapping = memberMappings[member.index] ?: member.defaultMapping) {
                is MemberMapping.PlayerTarget -> AttendanceImportAlias(
                    teamId = teamId,
                    normalizedSourceName = key,
                    targetType = AttendanceImportAliasTargetType.PLAYER,
                    targetId = mapping.playerId
                )
                is MemberMapping.CoachTarget -> AttendanceImportAlias(
                    teamId = teamId,
                    normalizedSourceName = key,
                    targetType = AttendanceImportAliasTargetType.COACH,
                    targetId = mapping.coachId
                )
                is MemberMapping.GuestTarget -> {
                    val gName = mapping.guestName.trim()
                    if (gName.isEmpty()) null else AttendanceImportAlias(
                        teamId = teamId,
                        normalizedSourceName = key,
                        targetType = AttendanceImportAliasTargetType.GUEST,
                        guestName = gName
                    )
                }
                MemberMapping.Skip -> null
            }
        }
    }
}
