package com.example.baseballscoresheet.data

import java.util.Locale

enum class CsvImportMode(val label: String) {
    GAME_RESULTS("試合結果"),
    BATTING("個人打撃"),
    PITCHING("個人投球")
}

data class CsvFormatGuide(
    val summary: String,
    val requiredColumns: List<String>,
    val optionalColumns: List<String>,
    val sampleCsv: String,
    val templateFileName: String
)

data class ParsedGameResultCsvRow(
    val rowIndex: Int,
    val date: String,
    val opponentName: String,
    val myTeamScore: Int,
    val opponentScore: Int,
    val tournamentName: String = "",
    val location: String = "",
    val isHome: Boolean = true,
    val gameType: StatsGameTypeFilter = StatsGameTypeFilter.REGULAR,
    val memo: String = "",
    val divisionName: String = "",
    val errorReason: String? = null
) {
    val isValid: Boolean
        get() = errorReason == null
}

data class ParsedBatterCsvRow(
    val rowIndex: Int,
    val rawLabel: String,
    val matchedPlayer: Player?,
    val line: ManualBatterLine,
    val date: String = "",
    val opponentName: String = "",
    val tournamentName: String = "",
    val divisionName: String = "",
    val errorReason: String? = null
)

data class ParsedPitcherCsvRow(
    val rowIndex: Int,
    val rawLabel: String,
    val matchedPlayer: Player?,
    val line: ManualPitcherLine,
    val date: String = "",
    val opponentName: String = "",
    val tournamentName: String = "",
    val divisionName: String = "",
    val errorReason: String? = null
)

data class CsvParseResult(
    val mode: CsvImportMode,
    val gameResultRows: List<ParsedGameResultCsvRow> = emptyList(),
    val batterRows: List<ParsedBatterCsvRow> = emptyList(),
    val pitcherRows: List<ParsedPitcherCsvRow> = emptyList(),
    val recognizedColumns: List<String> = emptyList(),
    val hasDateColumn: Boolean = false,
    val hasOpponentColumn: Boolean = false,
    val hasDivisionColumn: Boolean = false,
    val hasGameTypeColumn: Boolean = false,
    val warnings: List<String> = emptyList()
) {
    val totalCount: Int
        get() = when (mode) {
            CsvImportMode.GAME_RESULTS -> gameResultRows.size
            CsvImportMode.BATTING -> batterRows.size
            CsvImportMode.PITCHING -> pitcherRows.size
        }

    val matchedCount: Int
        get() = when (mode) {
            CsvImportMode.GAME_RESULTS -> gameResultRows.count { it.isValid }
            CsvImportMode.BATTING -> batterRows.count { it.matchedPlayer != null && it.errorReason == null }
            CsvImportMode.PITCHING -> pitcherRows.count { it.matchedPlayer != null && it.errorReason == null }
        }

    /** 複数試合まとめ取り込み時のユニーク試合数 */
    fun distinctGameCount(fallbackDate: String, fallbackOpponent: String): Int = when (mode) {
        CsvImportMode.GAME_RESULTS -> gameResultRows.count { it.isValid }
        CsvImportMode.BATTING -> batterRows
            .filter { it.matchedPlayer != null && it.errorReason == null }
            .map {
                Triple(
                    it.date.ifBlank { fallbackDate },
                    it.opponentName.ifBlank { fallbackOpponent },
                    it.divisionName.trim().lowercase()
                )
            }
            .distinct()
            .size
        CsvImportMode.PITCHING -> pitcherRows
            .filter { it.matchedPlayer != null && it.errorReason == null }
            .map {
                Triple(
                    it.date.ifBlank { fallbackDate },
                    it.opponentName.ifBlank { fallbackOpponent },
                    it.divisionName.trim().lowercase()
                )
            }
            .distinct()
            .size
    }
}

object CsvStatsImporter {

    fun formatGuide(mode: CsvImportMode): CsvFormatGuide = when (mode) {
        CsvImportMode.GAME_RESULTS -> CsvFormatGuide(
            summary = "1行＝1試合として、複数試合の試合結果（勝敗・得失点・大会名・球場・ホーム/アウェイ）をまとめて取り込みます。",
            requiredColumns = listOf("日付（試合日）", "対戦相手（相手）", "得点（自チーム得点）", "失点（相手得点）"),
            optionalColumns = listOf("部門", "大会名（試合名）", "球場", "ホーム/アウェイ", "試合カテゴリ", "試合形式", "試合動画", "メモ"),
            sampleCsv = """
                日付,大会名,対戦相手,ホーム/アウェイ,球場,得点,失点,試合形式,メモ
                2026-04-12,春季大会,東小ベアーズ,ホーム,中央小学校,6,3,通常,1回戦
                2026-04-19,春季大会,南ファイターズ,アウェイ,市民球場,4,4,通常,引き分け
                2026-04-26,練習試合,西イーグルス,ホーム,中央小学校,8,2,通常,午前試合
            """.trimIndent(),
            templateFileName = "template_game_results.csv"
        )
        CsvImportMode.BATTING -> CsvFormatGuide(
            summary = "1行＝1試合の1選手として打撃成績を取り込みます。「日付」「対戦相手」列を入れると複数試合まとめて取り込みでき、同じ試合結果に自動で紐づきます。",
            requiredColumns = listOf("背番号 または 選手名", "打席"),
            optionalColumns = listOf("部門", "日付", "対戦相手", "大会名", "安打", "二塁打", "三塁打", "本塁打", "四球", "死球", "三振", "得点", "打点", "盗塁", "犠打", "犠飛"),
            sampleCsv = """
                日付,対戦相手,大会名,背番号,選手名,打席,安打,二塁打,三塁打,本塁打,四球,死球,三振,得点,打点,盗塁
                2026-04-12,東小ベアーズ,春季大会,4,山田 太郎,4,2,1,0,0,1,0,0,2,1,2
                2026-04-12,東小ベアーズ,春季大会,10,佐藤 次郎,3,1,0,0,0,0,0,1,1,0,1
                2026-04-19,南ファイターズ,春季大会,4,山田 太郎,3,1,0,0,0,1,0,0,1,0,1
            """.trimIndent(),
            templateFileName = "template_batting_stats.csv"
        )
        CsvImportMode.PITCHING -> CsvFormatGuide(
            summary = "1行＝1試合の1投手として投球成績を取り込みます。「日付」「対戦相手」列を入れると複数試合まとめて取り込みでき、同じ試合結果に自動で紐づきます。",
            requiredColumns = listOf("背番号 または 選手名", "投球回"),
            optionalColumns = listOf("部門", "日付", "対戦相手", "大会名", "投球数", "被安打", "失点", "自責点", "奪三振", "与四球", "与死球"),
            sampleCsv = """
                日付,対戦相手,大会名,背番号,選手名,投球回,投球数,被安打,失点,自責点,奪三振,与四球,与死球
                2026-04-12,東小ベアーズ,春季大会,10,佐藤 次郎,3.2,58,2,1,1,5,2,0
                2026-04-19,南ファイターズ,春季大会,10,佐藤 次郎,4.0,64,4,2,2,4,1,1
            """.trimIndent(),
            templateFileName = "template_pitching_stats.csv"
        )
    }

    fun parse(
        rawText: String,
        mode: CsvImportMode,
        myPlayers: List<Player>
    ): CsvParseResult {
        val indexedLines = splitRecordsWithLineNumbers(rawText.replace("\uFEFF", "")) // BOM除去・元行番号保持

        if (indexedLines.size < 2) {
            return CsvParseResult(
                mode = mode,
                warnings = listOf("ヘッダー行とデータ行（2行以上）が必要です。")
            )
        }

        val headerLine = indexedLines.first().second
        val delimiter = detectDelimiter(headerLine)
        val rawHeaders = splitLine(headerLine, delimiter)
        val headers = rawHeaders.map { normalizeHeader(it) }
        val warnings = mutableListOf<String>()
        val dataLines = indexedLines.drop(1)

        return when (mode) {
            CsvImportMode.GAME_RESULTS -> parseGameResults(dataLines, headers, delimiter, warnings)
            CsvImportMode.BATTING -> parseBatting(dataLines, headers, delimiter, myPlayers, warnings)
            CsvImportMode.PITCHING -> parsePitching(dataLines, headers, delimiter, myPlayers, warnings)
        }
    }

    private fun parseGameResults(
        dataLines: List<Pair<Int, String>>,
        headers: List<String>,
        delimiter: Char,
        warnings: MutableList<String>
    ): CsvParseResult {
        val idxDate = findColumn(headers, listOf("日付", "試合日", "date"))
        val idxOpponent = findColumn(headers, listOf("対戦相手", "相手チーム", "相手", "opponent", "vs"))
        val idxMyScore = findColumn(headers, listOf("自チーム得点", "自得点", "得点", "スコア自", "myscore", "runs"))
        val idxOppScore = findColumn(headers, listOf("相手得点", "失点", "スコア相手", "oppscore", "runsallowed"))
        val idxTournament = findColumn(headers, listOf("大会名", "大会", "試合名", "tournament", "gamename"))
        val idxCategory = findColumn(headers, listOf("試合カテゴリ", "カテゴリ", "category"))
        val idxLocation = findColumn(headers, listOf("球場", "場所", "グラウンド", "location", "venue", "stadium"))
        val idxHomeAway = findColumn(headers, listOf("ホーム/アウェイ", "ホームアウェイ", "先攻後攻", "攻守", "homeaway", "side"))
        val idxGameType = findColumn(headers, listOf("試合形式", "形式", "種別", "type"))
        val idxVideoUrl = findColumn(headers, listOf("試合動画", "動画", "動画url", "video", "videourl", "youtube"))
        val idxMemo = findColumn(headers, listOf("メモ", "備考", "memo", "note"))
        val idxDivision = findColumn(headers, DIVISION_COLUMN_CANDIDATES)

        val recognized = buildList {
            if (idxDate >= 0) add("日付")
            if (idxOpponent >= 0) add("対戦相手")
            if (idxMyScore >= 0) add("得点")
            if (idxOppScore >= 0) add("失点")
            if (idxDivision >= 0) add("部門")
            if (idxTournament >= 0) add("大会名")
            if (idxCategory >= 0) add("試合カテゴリ")
            if (idxLocation >= 0) add("球場")
            if (idxHomeAway >= 0) add("ホーム/アウェイ")
            if (idxGameType >= 0) add("試合形式")
            if (idxVideoUrl >= 0) add("試合動画")
            if (idxMemo >= 0) add("メモ")
        }

        if (idxDate < 0) warnings.add("「日付」列が見つかりません。")
        if (idxOpponent < 0) warnings.add("「対戦相手」列が見つかりません。")
        if (idxMyScore < 0 || idxOppScore < 0) warnings.add("「得点」「失点」列が見つかりません。")

        val rows = dataLines.mapNotNull { (lineNumber, raw) ->
            val cols = splitLine(raw, delimiter)
            if (cols.all { it.isBlank() }) return@mapNotNull null

            val rawDate = cols.getOrNull(idxDate)?.trim().orEmpty()
            val normalizedDate = normalizeDate(rawDate)
            val opponent = cols.getOrNull(idxOpponent)?.trim().orEmpty()
            val myScoreRaw = cols.getOrNull(idxMyScore)?.trim().orEmpty()
            val oppScoreRaw = cols.getOrNull(idxOppScore)?.trim().orEmpty()
            val myScore = parseOptionalScoreInt(myScoreRaw)
            val oppScore = parseOptionalScoreInt(oppScoreRaw)
            val rawTournament = cols.getOrNull(idxTournament)?.trim().orEmpty()
            val rawCategory = cols.getOrNull(idxCategory)?.trim().orEmpty()
            val tournament = normalizeTournamentName(rawTournament, rawCategory)
            val location = cols.getOrNull(idxLocation)?.trim().orEmpty()
            val rawHomeAway = cols.getOrNull(idxHomeAway)
            val parsedIsHome = parseIsHomeOrNull(rawHomeAway)
            val gameType = parseGameType(cols.getOrNull(idxGameType))
            val rawMemo = cols.getOrNull(idxMemo)?.trim().orEmpty()
            val videoUrl = cols.getOrNull(idxVideoUrl)?.trim().orEmpty()
            val divisionName = cols.getOrNull(idxDivision)?.trim().orEmpty()
            val memo = buildGameResultMemo(
                rawMemo = rawMemo,
                category = rawCategory,
                tournamentName = tournament,
                videoUrl = videoUrl
            )

            val error = when {
                normalizedDate == null -> "日付形式が不正です（例: 2026-04-12）"
                opponent.isBlank() -> "対戦相手が空です"
                myScore == null || oppScore == null -> "得点・失点は数値で入力してください"
                myScore < 0 || oppScore < 0 -> "得点・失点は0以上の数値で入力してください"
                parsedIsHome == null -> "ホーム/アウェイの値が不正です: ${rawHomeAway?.trim().orEmpty()}"
                else -> null
            }

            ParsedGameResultCsvRow(
                rowIndex = lineNumber,
                date = normalizedDate ?: rawDate,
                opponentName = opponent,
                myTeamScore = (myScore ?: 0).coerceAtLeast(0),
                opponentScore = (oppScore ?: 0).coerceAtLeast(0),
                tournamentName = tournament,
                location = location,
                isHome = parsedIsHome ?: true,
                gameType = gameType,
                memo = memo,
                divisionName = divisionName,
                errorReason = error
            )
        }

        val invalidCount = rows.count { !it.isValid }
        if (invalidCount > 0) {
            warnings.add("エラーのある行が ${invalidCount} 件あります（正常な行のみ取り込まれます）。")
        }

        return CsvParseResult(
            mode = CsvImportMode.GAME_RESULTS,
            gameResultRows = rows,
            recognizedColumns = recognized,
            hasDateColumn = idxDate >= 0,
            hasOpponentColumn = idxOpponent >= 0,
            hasDivisionColumn = idxDivision >= 0,
            hasGameTypeColumn = idxGameType >= 0,
            warnings = warnings
        )
    }

    private fun parseBatting(
        dataLines: List<Pair<Int, String>>,
        headers: List<String>,
        delimiter: Char,
        myPlayers: List<Player>,
        warnings: MutableList<String>
    ): CsvParseResult {
        val idxDate = findColumn(headers, listOf("日付", "試合日", "date"))
        val idxOpponent = findColumn(headers, listOf("対戦相手", "相手チーム", "相手", "opponent", "vs"))
        val idxTournament = findColumn(headers, listOf("大会名", "大会", "tournament"))
        val idxDivision = findColumn(headers, DIVISION_COLUMN_CANDIDATES)
        val idxNumber = findColumn(headers, listOf("背番号", "#", "番号", "no", "number"))
        val idxName = findColumn(headers, listOf("名前", "選手名", "選手", "name", "player"))
        val idxGames = findColumn(headers, listOf("試合数", "試合", "g", "games"))
        val idxPa = findColumn(headers, listOf("打席数", "打席", "pa"))
        val idxAb = findColumn(headers, listOf("打数", "ab"))
        val idxHits = findColumn(headers, listOf("安打", "ヒット", "h", "hits"))
        val idxSingles = findColumn(headers, listOf("単打", "1b"))
        val idxDoubles = findColumn(headers, listOf("二塁打", "2塁打", "2b"))
        val idxTriples = findColumn(headers, listOf("三塁打", "3塁打", "3b"))
        val idxHr = findColumn(headers, listOf("本塁打", "ホームラン", "hr"))
        val idxWalks = findColumn(headers, listOf("四球", "bb"))
        val idxHbp = findColumn(headers, listOf("死球", "hbp"))
        val idxBbHbp = findColumn(headers, listOf("四死球"))
        val idxSo = findColumn(headers, listOf("三振", "k", "so"))
        val idxRuns = findColumn(headers, listOf("得点", "r", "runs"))
        val idxRbi = findColumn(headers, listOf("打点", "rbi"))
        val idxSb = findColumn(headers, listOf("盗塁", "sb"))
        val idxSacHit = findColumn(headers, listOf("犠打", "送りバント", "sh"))
        val idxSacFly = findColumn(headers, listOf("犠飛", "sf"))

        val recognized = buildList {
            if (idxDate >= 0) add("日付")
            if (idxOpponent >= 0) add("対戦相手")
            if (idxTournament >= 0) add("大会名")
            if (idxDivision >= 0) add("部門")
            if (idxNumber >= 0) add("背番号")
            if (idxName >= 0) add("選手名")
            if (idxGames >= 0) add("試合数")
            if (idxPa >= 0) add("打席")
            if (idxAb >= 0) add("打数")
            if (idxHits >= 0 || idxSingles >= 0) add("安打")
            if (idxDoubles >= 0) add("二塁打")
            if (idxTriples >= 0) add("三塁打")
            if (idxHr >= 0) add("本塁打")
            if (idxWalks >= 0 || idxBbHbp >= 0) add("四球")
            if (idxHbp >= 0) add("死球")
            if (idxSo >= 0) add("三振")
            if (idxRuns >= 0) add("得点")
            if (idxRbi >= 0) add("打点")
            if (idxSb >= 0) add("盗塁")
            if (idxSacHit >= 0) add("犠打")
            if (idxSacFly >= 0) add("犠飛")
        }

        if (idxNumber < 0 && idxName < 0) {
            warnings.add("「背番号」または「選手名」列が見つかりません。")
        }
        if (idxPa < 0 && idxAb >= 0) {
            warnings.add("「打席」列がないため、「打数」＋四死球・犠打・犠飛から打席数を自動補完します。")
        }
        if (idxHits >= 0 && idxSingles >= 0) {
            warnings.add("「単打」列と「安打」列が両方存在するため、「単打」列を優先して使用します。")
        }

        val rows = dataLines.mapNotNull { (lineNumber, raw) ->
            val cols = splitLine(raw, delimiter)
            if (cols.all { it.isBlank() }) return@mapNotNull null

            val numberStr = cols.getOrNull(idxNumber)?.trim().orEmpty()
            val nameStr = cols.getOrNull(idxName)?.trim().orEmpty()
            val label = buildRowLabel(numberStr, nameStr, lineNumber)
            val matched = matchPlayer(numberStr, nameStr, myPlayers, label, warnings)

            val rawDate = cols.getOrNull(idxDate)?.trim().orEmpty()
            val parsedDate = if (rawDate.isNotEmpty()) normalizeDate(rawDate) else null
            val dateError = if (rawDate.isNotEmpty() && parsedDate == null) {
                "日付形式が不正です: $rawDate"
            } else {
                null
            }
            val rowDate = parsedDate.orEmpty()
            val rowOpponent = cols.getOrNull(idxOpponent)?.trim().orEmpty()
            val rowTournament = cols.getOrNull(idxTournament)?.trim().orEmpty()
            val rowDivision = cols.getOrNull(idxDivision)?.trim().orEmpty()

            val doubles = parseIntOrZero(cols.getOrNull(idxDoubles), warnings, label, "二塁打")
            val triples = parseIntOrZero(cols.getOrNull(idxTriples), warnings, label, "三塁打")
            val hr = parseIntOrZero(cols.getOrNull(idxHr), warnings, label, "本塁打")
            val extraBaseHitsLong = doubles.toLong() + triples.toLong() + hr.toLong()
            val extraBaseHits = extraBaseHitsLong.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            val singlesCell = cols.getOrNull(idxSingles)
            var hitsConsistencyError: String? = null
            if (extraBaseHitsLong > Int.MAX_VALUE.toLong()) {
                hitsConsistencyError = "長打合計が上限を超えています"
                warnings.add("${label}: $hitsConsistencyError")
            }
            val singles = if (idxSingles >= 0 && !singlesCell.isNullOrBlank()) {
                parseIntOrZero(singlesCell, warnings, label, "単打")
            } else {
                val totalHits = parseIntOrZero(cols.getOrNull(idxHits), warnings, label, "安打")
                if (idxHits >= 0 && totalHits.toLong() < extraBaseHitsLong) {
                    hitsConsistencyError = "安打($totalHits)が長打合計($extraBaseHitsLong)を下回っています"
                    warnings.add("${label}: $hitsConsistencyError")
                }
                (totalHits.toLong() - extraBaseHitsLong).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
            }

            val walks: Int
            val hbp: Int
            if (idxWalks >= 0 || idxHbp >= 0) {
                walks = parseIntOrZero(cols.getOrNull(idxWalks), warnings, label, "四球")
                hbp = parseIntOrZero(cols.getOrNull(idxHbp), warnings, label, "死球")
            } else {
                walks = parseIntOrZero(cols.getOrNull(idxBbHbp), warnings, label, "四死球")
                hbp = 0
            }

            val strikeouts = parseIntOrZero(cols.getOrNull(idxSo), warnings, label, "三振")
            val rbi = parseIntOrZero(cols.getOrNull(idxRbi), warnings, label, "打点")
            val runs = parseIntOrZero(cols.getOrNull(idxRuns), warnings, label, "得点")
            val stolenBases = parseIntOrZero(cols.getOrNull(idxSb), warnings, label, "盗塁")
            val sacHits = parseIntOrZero(cols.getOrNull(idxSacHit), warnings, label, "犠打")
            val sacFlies = parseIntOrZero(cols.getOrNull(idxSacFly), warnings, label, "犠飛")

            val rawPaCell = cols.getOrNull(idxPa)
            val rawAbCell = cols.getOrNull(idxAb)
            val pa = when {
                idxPa >= 0 && !rawPaCell.isNullOrBlank() -> parseIntOrZero(rawPaCell, warnings, label, "打席")
                idxAb >= 0 && !rawAbCell.isNullOrBlank() -> {
                    val abVal = parseIntOrZero(rawAbCell, warnings, label, "打数")
                    (abVal.toLong() + walks + hbp + sacHits + sacFlies).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                }
                else -> 0
            }

            val totalHitsComputedLong = singles.toLong() + extraBaseHitsLong
            val requiredPaLong = walks.toLong() + hbp + sacHits + sacFlies + totalHitsComputedLong + strikeouts
            val paConsistencyError = if (pa.toLong() < requiredPaLong) {
                val msg = "打席($pa)が安打・四死球・犠打・犠飛・三振の合計($requiredPaLong)を下回っています"
                warnings.add("${label}: $msg")
                msg
            } else {
                null
            }

            ParsedBatterCsvRow(
                rowIndex = lineNumber,
                rawLabel = label,
                matchedPlayer = matched,
                line = ManualBatterLine(
                    playerId = matched?.id ?: -1L,
                    gamesPlayed = if (idxGames >= 0 && !cols.getOrNull(idxGames).isNullOrBlank()) {
                        parseIntOrZero(cols.getOrNull(idxGames), warnings, label, "試合数")
                    } else {
                        1
                    },
                    pa = pa,
                    walks = walks,
                    hbp = hbp,
                    singles = singles,
                    doubles = doubles,
                    triples = triples,
                    homeRuns = hr,
                    strikeouts = strikeouts,
                    rbi = rbi,
                    runs = runs,
                    stolenBases = stolenBases,
                    sacHits = sacHits,
                    sacFlies = sacFlies
                ),
                date = rowDate,
                opponentName = rowOpponent,
                tournamentName = rowTournament,
                divisionName = rowDivision,
                errorReason = dateError ?: hitsConsistencyError ?: paConsistencyError
            )
        }

        val unmatched = rows.count { it.matchedPlayer == null }
        if (unmatched > 0) {
            warnings.add("自チーム選手と一致しない行が ${unmatched} 件あります（一致した行のみ取り込まれます）。")
        }
        return CsvParseResult(
            mode = CsvImportMode.BATTING,
            batterRows = rows,
            recognizedColumns = recognized,
            hasDateColumn = idxDate >= 0,
            hasOpponentColumn = idxOpponent >= 0,
            hasDivisionColumn = idxDivision >= 0,
            warnings = warnings
        )
    }

    private fun parsePitching(
        dataLines: List<Pair<Int, String>>,
        headers: List<String>,
        delimiter: Char,
        myPlayers: List<Player>,
        warnings: MutableList<String>
    ): CsvParseResult {
        val idxDate = findColumn(headers, listOf("日付", "試合日", "date"))
        val idxOpponent = findColumn(headers, listOf("対戦相手", "相手チーム", "相手", "opponent", "vs"))
        val idxTournament = findColumn(headers, listOf("大会名", "大会", "tournament"))
        val idxDivision = findColumn(headers, DIVISION_COLUMN_CANDIDATES)
        val idxNumber = findColumn(headers, listOf("背番号", "#", "番号", "no", "number"))
        val idxName = findColumn(headers, listOf("名前", "選手名", "選手", "name", "player"))
        val idxGames = findColumn(headers, listOf("登板", "登板数", "試合数", "試合", "g", "games"))
        val idxIp = findColumn(headers, listOf("投球回", "イニング", "ip"))
        val idxPitches = findColumn(headers, listOf("投球数", "球数", "pitches", "np"))
        val idxHits = findColumn(headers, listOf("被安打", "h", "hits"))
        val idxRuns = findColumn(headers, listOf("失点", "r", "runs"))
        val idxEr = findColumn(headers, listOf("自責点", "er"))
        val idxSo = findColumn(headers, listOf("奪三振", "三振", "k", "so"))
        val idxWalks = findColumn(headers, listOf("与四球", "四球", "bb"))
        val idxHbp = findColumn(headers, listOf("与死球", "死球", "hbp"))

        val recognized = buildList {
            if (idxDate >= 0) add("日付")
            if (idxOpponent >= 0) add("対戦相手")
            if (idxTournament >= 0) add("大会名")
            if (idxDivision >= 0) add("部門")
            if (idxNumber >= 0) add("背番号")
            if (idxName >= 0) add("選手名")
            if (idxGames >= 0) add("登板")
            if (idxIp >= 0) add("投球回")
            if (idxPitches >= 0) add("投球数")
            if (idxHits >= 0) add("被安打")
            if (idxRuns >= 0) add("失点")
            if (idxEr >= 0) add("自責点")
            if (idxSo >= 0) add("奪三振")
            if (idxWalks >= 0) add("与四球")
            if (idxHbp >= 0) add("与死球")
        }

        if (idxNumber < 0 && idxName < 0) {
            warnings.add("「背番号」または「選手名」列が見つかりません。")
        }

        val rows = dataLines.mapNotNull { (lineNumber, raw) ->
            val cols = splitLine(raw, delimiter)
            if (cols.all { it.isBlank() }) return@mapNotNull null

            val numberStr = cols.getOrNull(idxNumber)?.trim().orEmpty()
            val nameStr = cols.getOrNull(idxName)?.trim().orEmpty()
            val label = buildRowLabel(numberStr, nameStr, lineNumber)
            val matched = matchPlayer(numberStr, nameStr, myPlayers, label, warnings)

            val rawDate = cols.getOrNull(idxDate)?.trim().orEmpty()
            val parsedDate = if (rawDate.isNotEmpty()) normalizeDate(rawDate) else null
            val dateError = if (rawDate.isNotEmpty() && parsedDate == null) {
                "日付形式が不正です: $rawDate"
            } else {
                null
            }
            val rowDate = parsedDate.orEmpty()
            val rowOpponent = cols.getOrNull(idxOpponent)?.trim().orEmpty()
            val rowTournament = cols.getOrNull(idxTournament)?.trim().orEmpty()
            val rowDivision = cols.getOrNull(idxDivision)?.trim().orEmpty()

            val rawIp = cols.getOrNull(idxIp)
            val parsedOuts = parseInningsToOutsOrNull(rawIp)
            val ipError = if (!rawIp.isNullOrBlank() && parsedOuts == null) {
                warnings.add("${label}: 投球回の形式が不正です (${rawIp.trim()})")
                "投球回の形式が不正です: ${rawIp.trim()}"
            } else {
                null
            }
            val outs = parsedOuts ?: 0
            val runs = parseIntOrZero(cols.getOrNull(idxRuns), warnings, label, "失点")
            val er = if (idxEr >= 0 && !cols.getOrNull(idxEr).isNullOrBlank()) {
                parseIntOrZero(cols.getOrNull(idxEr), warnings, label, "自責点")
            } else {
                null
            }
            val erError = if (er != null && er > runs) {
                val msg = "自責点($er)が失点($runs)を上回っています"
                warnings.add("${label}: $msg")
                msg
            } else {
                null
            }

            ParsedPitcherCsvRow(
                rowIndex = lineNumber,
                rawLabel = label,
                matchedPlayer = matched,
                line = ManualPitcherLine(
                    playerId = matched?.id ?: -1L,
                    gamesPitched = if (idxGames >= 0 && !cols.getOrNull(idxGames).isNullOrBlank()) {
                        parseIntOrZero(cols.getOrNull(idxGames), warnings, label, "登板")
                    } else {
                        1
                    },
                    outsRecorded = outs,
                    pitchCount = parseIntOrZero(cols.getOrNull(idxPitches), warnings, label, "投球数"),
                    hitsAllowed = parseIntOrZero(cols.getOrNull(idxHits), warnings, label, "被安打"),
                    runsAllowed = runs,
                    earnedRuns = er,
                    strikeouts = parseIntOrZero(cols.getOrNull(idxSo), warnings, label, "奪三振"),
                    walks = parseIntOrZero(cols.getOrNull(idxWalks), warnings, label, "与四球"),
                    hbp = parseIntOrZero(cols.getOrNull(idxHbp), warnings, label, "与死球")
                ),
                date = rowDate,
                opponentName = rowOpponent,
                tournamentName = rowTournament,
                divisionName = rowDivision,
                errorReason = dateError ?: ipError ?: erError
            )
        }

        val unmatched = rows.count { it.matchedPlayer == null }
        if (unmatched > 0) {
            warnings.add("自チーム選手と一致しない行が ${unmatched} 件あります（一致した行のみ取り込まれます）。")
        }
        return CsvParseResult(
            mode = CsvImportMode.PITCHING,
            pitcherRows = rows,
            recognizedColumns = recognized,
            hasDateColumn = idxDate >= 0,
            hasOpponentColumn = idxOpponent >= 0,
            hasDivisionColumn = idxDivision >= 0,
            warnings = warnings
        )
    }

    fun normalizeDate(raw: String): String? {
        val text = raw.trim().replace('/', '-').replace('.', '-')
        if (text.isEmpty()) return null
        val parts = text.split("-")
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        if (y !in 1900..2100 || !SeasonLogic.isValidCalendarDate(y, m, d)) return null
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
    }

    private fun parseGameType(raw: String?): StatsGameTypeFilter {
        val text = raw?.trim()?.lowercase().orEmpty()
        return when {
            text.contains("tボール") || text.contains("ティー") || text.contains("tee") -> StatsGameTypeFilter.TEE_BALL
            text.contains("トス") || text.contains("toss") -> StatsGameTypeFilter.TOSS_BALL
            else -> StatsGameTypeFilter.REGULAR
        }
    }

    private fun parseOptionalScoreInt(raw: String): Int? {
        val cleaned = raw.trim().replace(",", "")
        if (cleaned.isEmpty()) return null
        return cleaned.toIntOrNull()
    }

    private fun parseIsHomeOrNull(raw: String?): Boolean? {
        val text = raw?.trim()?.lowercase().orEmpty()
        if (text.isEmpty()) return true
        return when {
            text.contains("アウェイ") || text.contains("ビジター") || text.contains("away") ||
                text.contains("visitor") || text.contains("先攻") || text == "表" -> false
            text.contains("ホーム") || text.contains("home") ||
                text.contains("後攻") || text == "裏" -> true
            else -> null
        }
    }

    private fun normalizeTournamentName(rawTournament: String, rawCategory: String): String {
        val trimmed = rawTournament.trim()
        if (trimmed.isEmpty()) return rawCategory.trim()
        val hasDatePrefix = LEADING_DATE_PREFIX_REGEX.containsMatchIn(trimmed)
        val withoutDate = trimmed.replaceFirst(LEADING_DATE_PREFIX_REGEX, "").trim()
        val normalized = if (hasDatePrefix) {
            withoutDate.replace(TRAILING_SEQ_SUFFIX_REGEX, "").trim()
        } else {
            withoutDate
        }
        return normalized.ifEmpty { rawCategory.trim() }
    }

    private fun buildGameResultMemo(
        rawMemo: String,
        category: String,
        tournamentName: String,
        videoUrl: String
    ): String {
        val parts = mutableListOf<String>()
        if (category.isNotBlank() && category != tournamentName && !rawMemo.contains(category)) {
            parts.add(category)
        }
        if (rawMemo.isNotBlank()) {
            parts.add(rawMemo)
        }
        if (videoUrl.isNotBlank() && !rawMemo.contains(videoUrl)) {
            parts.add(videoUrl)
        }
        return parts.joinToString(" / ")
    }

    private val LEADING_DATE_PREFIX_REGEX = Regex("^\\d{8}[\\s_\\-・]*")
    private val TRAILING_SEQ_SUFFIX_REGEX = Regex("(?<![A-Za-z0-9])[\\s_\\-#]*\\d{1,2}$")
    private val MIXED_FRACTION_INNINGS_REGEX = Regex("^(\\d+)\\s+(\\d+)\\s*/\\s*(\\d+)$")
    private val FRACTION_ONLY_INNINGS_REGEX = Regex("^(\\d+)\\s*/\\s*(\\d+)$")

    private fun normalizeFullWidthDigits(raw: String): String = buildString(raw.length) {
        for (ch in raw) {
            when (ch) {
                in '０'..'９' -> append('0' + (ch - '０'))
                '．' -> append('.')
                '／' -> append('/')
                '　' -> append(' ')
                else -> append(ch)
            }
        }
    }

    fun parseInningsToOutsOrNull(raw: String?): Int? {
        val text = normalizeFullWidthDigits(raw?.trim().orEmpty())
            .removePrefix("'")
            .removeSuffix("回")
            .trim()
        if (text.isEmpty()) return 0
        if (text.startsWith("-")) return null

        MIXED_FRACTION_INNINGS_REGEX.matchEntire(text)?.let { m ->
            val whole = m.groupValues[1].toIntOrNull() ?: return null
            val num = m.groupValues[2].toIntOrNull() ?: return null
            val den = m.groupValues[3].toIntOrNull() ?: return null
            if (den != 3 || num !in 1..2) return null
            val outs = whole.toLong() * 3L + num.toLong()
            return if (outs <= Int.MAX_VALUE.toLong()) outs.toInt() else null
        }
        FRACTION_ONLY_INNINGS_REGEX.matchEntire(text)?.let { m ->
            val num = m.groupValues[1].toIntOrNull() ?: return null
            val den = m.groupValues[2].toIntOrNull() ?: return null
            if (den != 3 || num !in 1..2) return null
            return num
        }

        val parts = text.split(".")
        if (parts.size > 2) return null
        val whole = parts[0].toIntOrNull() ?: return null
        if (whole < 0) return null
        val fracPart = parts.getOrNull(1).orEmpty()
        val frac = when {
            fracPart.isEmpty() || fracPart == "0" || fracPart == "00" -> 0
            fracPart == "1" || fracPart == "33" || fracPart == "333" -> 1
            fracPart == "2" || fracPart == "66" || fracPart == "67" || fracPart == "666" || fracPart == "667" -> 2
            else -> return null
        }
        val outs = whole.toLong() * 3L + frac.toLong()
        return if (outs <= Int.MAX_VALUE.toLong()) outs.toInt() else null
    }

    fun parseInningsToOuts(raw: String?): Int = parseInningsToOutsOrNull(raw) ?: 0

    private fun matchPlayer(
        numberStr: String,
        nameStr: String,
        myPlayers: List<Player>,
        rowLabel: String,
        warnings: MutableList<String>
    ): Player? {
        val cleanNumber = normalizeFullWidthDigits(numberStr).removePrefix("'").removePrefix("#").trim()
        val cleanName = nameStr.trim().removePrefix("'").trim()
        val anonymMatch = Regex("""^#(\d+)$""").matchEntire(cleanName)
        val num = cleanNumber.toIntOrNull() ?: anonymMatch?.groupValues?.get(1)?.toIntOrNull()
        val isAnonymizedName = anonymMatch != null
        val normalizedName = if (isAnonymizedName) "" else cleanName.replace(" ", "").replace("　", "")
        if (num != null) {
            val byNumList = myPlayers.filter { it.defaultUniformNumber == num }
            if (byNumList.isNotEmpty()) {
                if (normalizedName.isNotEmpty()) {
                    val exactMatches = byNumList
                        .filter { it.name.replace(" ", "").replace("　", "") == normalizedName }
                        .sortedByDescending { it.isActive }
                    if (exactMatches.size > 1) {
                        warnings.add("${rowLabel}: 背番号(#$num)・氏名「$cleanName」に一致する選手が複数います。先頭の選手を割り当てました。")
                    }
                    if (exactMatches.isNotEmpty()) return exactMatches.first()
                    val samplePlayer = byNumList.sortedByDescending { it.isActive }.first()
                    warnings.add("${rowLabel}: 背番号(#$num)の登録選手「${samplePlayer.name}」とCSVの氏名「$cleanName」が一致しないため未紐付けにしました。")
                    return null
                }
                if (byNumList.size > 1) {
                    warnings.add("${rowLabel}: 背番号(#$num)の登録選手が複数いるため、現役優先で先頭選手を割り当てました。")
                }
                return byNumList.sortedByDescending { it.isActive }.first()
            }
        }
        if (normalizedName.isNotEmpty()) {
            myPlayers
                .filter { it.name.replace(" ", "").replace("　", "") == normalizedName }
                .sortedByDescending { it.isActive }
                .firstOrNull()
                ?.let { return it }
        }
        return null
    }

    private fun buildRowLabel(numberStr: String, nameStr: String, rowNum: Int): String = when {
        numberStr.isNotBlank() && nameStr.isNotBlank() -> "#$numberStr $nameStr"
        nameStr.isNotBlank() -> nameStr
        numberStr.isNotBlank() -> "#$numberStr"
        else -> "${rowNum}行目"
    }

    /**
     * RFC4180 準拠でレコード分割する。ダブルクォート内の改行は保持し、空レコードを除外しつつ元 CSV の開始行番号（1始まり）を保持する。
     */
    private fun splitRecordsWithLineNumbers(text: String): List<Pair<Int, String>> {
        val records = mutableListOf<Pair<Int, String>>()
        val sb = StringBuilder()
        var inQuotes = false
        var atFieldStart = true
        var currentLineNo = 1
        var recordStartLineNo = 1
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                c == '"' -> {
                    sb.append(c)
                    if (inQuotes) {
                        if (i + 1 < text.length && text[i + 1] == '"') {
                            sb.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else if (atFieldStart) {
                        inQuotes = true
                        atFieldStart = false
                    }
                }
                (c == ',' || c == '\t') && !inQuotes -> {
                    sb.append(c)
                    atFieldStart = true
                }
                (c == '\n' || c == '\r') && !inQuotes -> {
                    if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') {
                        i++
                    }
                    val rec = sb.toString()
                    if (rec.isNotBlank()) {
                        records.add(recordStartLineNo to rec)
                    }
                    sb.clear()
                    currentLineNo++
                    recordStartLineNo = currentLineNo
                    atFieldStart = true
                }
                else -> {
                    sb.append(c)
                    if (inQuotes && (c == '\n' || c == '\r')) {
                        if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') {
                            i++
                            sb.append('\n')
                        }
                        currentLineNo++
                    } else if (!inQuotes && !c.isWhitespace()) {
                        atFieldStart = false
                    }
                }
            }
            i++
        }
        val tail = sb.toString()
        if (tail.isNotBlank()) {
            records.add(recordStartLineNo to tail)
        }
        return records
    }

    private fun detectDelimiter(headerLine: String): Char {
        var tabs = 0
        var commas = 0
        var inQuotes = false
        var i = 0
        while (i < headerLine.length) {
            val c = headerLine[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < headerLine.length && headerLine[i + 1] == '"') {
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                !inQuotes && c == '\t' -> tabs++
                !inQuotes && c == ',' -> commas++
            }
            i++
        }
        return if (tabs > commas) '\t' else ','
    }

    private fun splitLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes) {
                        if (i + 1 < line.length && line[i + 1] == '"') {
                            sb.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else if (sb.all { it.isWhitespace() }) {
                        sb.clear()
                        inQuotes = true
                    } else {
                        sb.append(c)
                    }
                }
                c == delimiter && !inQuotes -> {
                    result.add(sb.toString().trim())
                    sb.clear()
                }
                else -> sb.append(c)
            }
            i++
        }
        result.add(sb.toString().trim())
        return result
    }

    private fun normalizeHeader(raw: String): String {
        val trimmed = raw.trim().removePrefix("Σ").trim()
        val withoutJapaneseQPrefix = if (trimmed.length >= 2 && trimmed[0] == 'Q' && trimmed[1].code >= 128) {
            trimmed.substring(1)
        } else {
            trimmed
        }
        return withoutJapaneseQPrefix.trim().lowercase()
    }

    private val RATE_HEADER_CHARS = charArrayOf('率', '/', '%', '圏')

    private fun findColumn(headers: List<String>, candidates: List<String>): Int {
        for (cand in candidates) {
            val exact = headers.indexOfFirst { it == cand }
            if (exact >= 0) return exact
        }
        for (cand in candidates) {
            if (cand.length < 2) continue
            // 2〜3文字の短い ASCII エイリアス（er, bb, pa, ip 等）は完全一致のみ許可
            if (cand.length <= 3 && cand.all { it.code < 128 }) continue
            val candHasRateChar = cand.any { it in RATE_HEADER_CHARS }
            val partial = headers.indexOfFirst { header ->
                if (!candHasRateChar && header.any { it in RATE_HEADER_CHARS }) {
                    false
                } else {
                    header.contains(cand)
                }
            }
            if (partial >= 0) return partial
        }
        return -1
    }

    private val DIVISION_COLUMN_CANDIDATES = listOf("部門", "チーム部門", "division", "teamdivision")

    /**
     * CSV の部門名文字列から登録済み TeamDivision の ID を解決する。
     * 正式名・短縮名の完全一致（前後空白・大文字小文字無視）を優先し、未指定または一致しない場合は fallbackDivisionId を返す。
     */
    fun resolveDivisionId(
        rawDivisionName: String,
        divisions: List<TeamDivision>,
        fallbackDivisionId: Long? = null
    ): Long? {
        val normalized = rawDivisionName.trim().lowercase()
        if (normalized.isNotEmpty()) {
            val matched = divisions.firstOrNull { div ->
                div.name.trim().lowercase() == normalized ||
                    (div.shortName.isNotBlank() && div.shortName.trim().lowercase() == normalized)
            }
            if (matched != null) return matched.id
        }
        return fallbackDivisionId
    }

    /**
     * 指定年度に対応する SeasonPlayer スナップショットを選手一覧へ適用する。
     * 年度スナップショットが存在する選手はその年度の背番号・属性を使い、存在しない選手は元の値を維持する。
     */
    fun applySeasonSnapshot(
        players: List<Player>,
        seasons: List<TeamSeason>,
        seasonPlayers: List<SeasonPlayer>,
        fiscalYear: Int?
    ): List<Player> {
        if (fiscalYear == null) return players
        val targetSeason = seasons.firstOrNull { it.fiscalYear == fiscalYear } ?: return players
        val spMap = seasonPlayers
            .filter { it.seasonId == targetSeason.id }
            .associateBy { it.playerId }
        if (spMap.isEmpty()) return players
        return players.map { p -> p.withSeason(spMap[p.id]) }
    }

    /**
     * 指定年度に対応するデフォルトの試合日文字列（YYYY-MM-DD）を返す。
     * 対象年度に任意期間が設定されている場合はその期間（開始年月の1日）を優先参照し、
     * 未設定時は今年度なら todayDate、別年度なら YYYY-04-01 を返す。
     */
    fun defaultDateForFiscalYear(
        fiscalYear: Int,
        currentFiscalYear: Int,
        todayDate: String,
        season: TeamSeason? = null
    ): String {
        if (season != null && (season.startYearMonth != null || season.endYearMonth != null)) {
            if (fiscalYear == currentFiscalYear && SeasonLogic.matchesDate(season, todayDate)) {
                return todayDate
            }
            val (startDate, _) = SeasonLogic.resolveDateBounds(season)
            if (startDate != null) return startDate
        }
        return if (fiscalYear == currentFiscalYear) {
            todayDate
        } else {
            String.format(Locale.US, "%04d-04-01", fiscalYear)
        }
    }

    private fun parseIntOrZero(
        raw: String?,
        warnings: MutableList<String>? = null,
        rowLabel: String? = null,
        fieldLabel: String? = null
    ): Int {
        val normalized = raw?.trim().orEmpty().removePrefix("'").map { ch ->
            if (ch in '０'..'９') (ch - '０' + '0'.code).toChar() else ch
        }.joinToString("")
        val cleaned = normalized.replace(",", "")
        if (cleaned.isEmpty()) return 0
        val value = cleaned.toIntOrNull()
        if (value == null) {
            if (warnings != null && rowLabel != null && fieldLabel != null) {
                warnings.add("${rowLabel}: ${fieldLabel}に非数値($cleaned)が指定されたため0として処理しました。")
            }
            return 0
        }
        if (value < 0) {
            if (warnings != null && rowLabel != null && fieldLabel != null) {
                warnings.add("${rowLabel}: ${fieldLabel}に負数($value)が指定されたため0として処理しました。")
            }
            return 0
        }
        return value
    }
}
