package com.example.baseballscoresheet.data

import java.util.Calendar
import java.util.Locale

/**
 * 年度（シーズン）管理と背番号スナップショット解決のための純粋ロジック群。
 * minSdk=24 対応のため java.time は使用せず Calendar を用いる。
 */
object SeasonLogic {

    /** 日本の年度（4月〜翌3月）を算出する */
    fun currentFiscalYear(calendar: Calendar = Calendar.getInstance()): Int {
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH) + 1 // 1..12
        return if (month <= 3) year - 1 else year
    }

    /** "YYYY-MM-DD" / "YYYY/MM/DD" 形式の日付文字列から日本年度を算出する */
    fun fiscalYearFromDateString(date: String): Int? {
        val parts = date.trim().split('-', '/')
        if (parts.size < 2) return null
        val year = parts[0].toIntOrNull() ?: return null
        val month = parts[1].toIntOrNull() ?: return null
        if (month !in 1..12) return null
        return if (month <= 3) year - 1 else year
    }

    fun defaultSeasonName(fiscalYear: Int): String = "${fiscalYear}年度"

    private val yearMonthInputRegex = Regex("""^(\d{4})[-/](\d{1,2})$""")
    private val dateInputRegex = Regex("""^(\d{4})[-/](\d{1,2})[-/](\d{1,2})$""")

    /**
     * "YYYY-MM" または "YYYY/MM"（1〜2桁月）を (year, month) にパースする。不正時は null。
     */
    fun parseYearMonthOrNull(raw: String?): Pair<Int, Int>? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val match = yearMonthInputRegex.matchEntire(trimmed) ?: return null
        val year = match.groupValues[1].toIntOrNull() ?: return null
        val month = match.groupValues[2].toIntOrNull() ?: return null
        if (year !in 1900..2999 || month !in 1..12) return null
        return year to month
    }

    /** "YYYY-MM" 形式へ正規化する（未入力・不正形式は null） */
    fun normalizeYearMonthOrNull(raw: String?): String? {
        val (year, month) = parseYearMonthOrNull(raw) ?: return null
        return String.format(Locale.US, "%04d-%02d", year, month)
    }

    /** 日付文字列（"YYYY-MM-DD" / "YYYY-MM" / "YYYY/MM/DD" 等）から正規化済み "YYYY-MM" を抽出する */
    fun extractYearMonthOrNull(dateString: String): String? {
        val parts = dateString.trim().split('-', '/')
        if (parts.size < 2) return null
        val year = parts[0].toIntOrNull() ?: return null
        val month = parts[1].toIntOrNull() ?: return null
        if (year !in 1900..2999 || month !in 1..12) return null
        return String.format(Locale.US, "%04d-%02d", year, month)
    }

    /**
     * 年度の開始年月・終了年月の入力を検証し、不正な場合はエラーメッセージを返す（正常時は null）。
     * どちらも未設定（null / 空白）や片側のみの指定を許容する。
     */
    fun validateSeasonPeriod(startYearMonth: String?, endYearMonth: String?): String? {
        val rawStart = startYearMonth?.trim().orEmpty()
        val rawEnd = endYearMonth?.trim().orEmpty()
        val normStart = if (rawStart.isNotEmpty()) {
            normalizeYearMonthOrNull(rawStart)
                ?: return "開始年月は YYYY-MM 形式で入力してください（例: 2026-04）"
        } else null
        val normEnd = if (rawEnd.isNotEmpty()) {
            normalizeYearMonthOrNull(rawEnd)
                ?: return "終了年月は YYYY-MM 形式で入力してください（例: 2027-03）"
        } else null
        if (normStart != null && normEnd != null && normStart > normEnd) {
            return "開始年月は終了年月以前を指定してください"
        }
        return null
    }

    /**
     * 年度の期間表示用ラベルを返す。開始・終了ともに未設定なら null。
     * 例: "2026/04〜2027/03", "2026/04〜", "〜2027/03"
     */
    fun formatPeriodLabel(season: TeamSeason): String? {
        val s = normalizeYearMonthOrNull(season.startYearMonth)?.replace('-', '/')
        val e = normalizeYearMonthOrNull(season.endYearMonth)?.replace('-', '/')
        return when {
            s != null && e != null -> "${s}〜${e}"
            s != null -> "${s}〜"
            e != null -> "〜${e}"
            else -> null
        }
    }

    /** シーズン別選手リストを playerId をキーとしたマップへ変換する（同一選手重複時は後勝ち）。 */
    fun mapByPlayerId(seasonPlayers: List<SeasonPlayer>): Map<Long, SeasonPlayer> =
        seasonPlayers.associateBy { it.playerId }

    /** 実在するカレンダー日付（うるう年考慮）かどうかを判定する */
    fun isValidCalendarDate(year: Int, month: Int, day: Int): Boolean {
        if (month !in 1..12 || day < 1) return false
        val maxDay = when (month) {
            2 -> if ((year % 4 == 0 && year % 100 != 0) || year % 400 == 0) 29 else 28
            4, 6, 9, 11 -> 30
            else -> 31
        }
        return day <= maxDay
    }

    /** 日付文字列（"YYYY-MM-DD" / "YYYY/MM/DD" / 1桁月日）を "YYYY-MM-DD" 形式へ正規化する（不正時は null） */
    fun normalizeDateOrNull(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val match = dateInputRegex.matchEntire(trimmed) ?: return null
        val year = match.groupValues[1].toIntOrNull() ?: return null
        val month = match.groupValues[2].toIntOrNull() ?: return null
        val day = match.groupValues[3].toIntOrNull() ?: return null
        if (year !in 1900..2999 || !isValidCalendarDate(year, month, day)) return null
        return String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
    }

    /** 年度に開始年月・終了年月のいずれかが明示設定されているか */
    fun hasExplicitPeriod(season: TeamSeason?): Boolean {
        if (season == null) return false
        return normalizeYearMonthOrNull(season.startYearMonth) != null ||
            normalizeYearMonthOrNull(season.endYearMonth) != null
    }

    /**
     * 年度の開始年月・終了年月（明示設定分のみ）から "YYYY-MM-DD" 形式の (startDate, endDate) を返す。
     * 両方未設定の場合は (null, null) を返す（fiscalYear フォールバックなし）。
     */
    fun resolveExplicitDateBounds(season: TeamSeason): Pair<String?, String?> {
        val normStart = normalizeYearMonthOrNull(season.startYearMonth)
        val normEnd = normalizeYearMonthOrNull(season.endYearMonth)
        val startDate = normStart?.let { "$it-01" }
        val endDate = normEnd?.let { endOfMonthDateString(it) }
        return startDate to endDate
    }

    /**
     * 年度管理中（seasonId != null）に該当年度レコードが未登録の選手は非アクティブ扱いに統一する。
     */
    fun resolvePlayerForSeason(player: Player, seasonId: Long?, seasonPlayer: SeasonPlayer?): Player = when {
        seasonId == null -> player
        seasonPlayer != null -> player.withSeason(seasonPlayer)
        else -> player.copy(isActive = false, excludeFromDefaultPractice = true)
    }

    /**
     * 年度管理中（seasonId != null）に該当年度レコードが未登録の指導者は非アクティブ扱いに統一する。
     */
    fun resolveCoachForSeason(coach: Coach, seasonId: Long?, seasonCoach: SeasonCoach?): Coach = when {
        seasonId == null -> coach
        seasonCoach != null -> coach.withSeason(seasonCoach)
        else -> coach.copy(isActive = false, excludeFromDefaultPractice = true)
    }

    /**
     * 自チームの現在年度を統一ルールで解決する（isCurrent 優先、無ければ fiscalYear 降順の先頭）。
     */
    fun resolveCurrentSeason(seasons: List<TeamSeason>, teamId: Long?): TeamSeason? {
        if (teamId == null) return null
        val teamSeasons = seasons
            .filter { it.teamId == teamId }
            .sortedByDescending { it.fiscalYear ?: Int.MIN_VALUE }
        return teamSeasons.firstOrNull { it.isCurrent } ?: teamSeasons.firstOrNull()
    }

    /**
     * 「今年度」フィルタ用の (startDate, endDate)（"YYYY-MM-DD"）を解決する。
     * 現在年度に開始年月・終了年月のいずれかが設定されていればそれを最優先で使用し、
     * 未設定時のみ referenceDate 基準の日本年度（4月1日〜翌3月31日）にフォールバックする。
     */
    fun resolveFiscalYearDateBounds(
        currentSeason: TeamSeason?,
        referenceDate: Calendar = Calendar.getInstance()
    ): Pair<String?, String?> {
        val explicit = currentSeason
            ?.takeIf { hasExplicitPeriod(it) }
            ?.let { resolveExplicitDateBounds(it) }
        if (explicit != null) return explicit
        val fyStartYear = currentFiscalYear(referenceDate)
        return String.format(Locale.US, "%04d-04-01", fyStartYear) to
            String.format(Locale.US, "%04d-03-31", fyStartYear + 1)
    }

    /**
     * 年度の開始日・終了日境界（"YYYY-MM-DD"）を解決する。
     * 開始年月または終了年月が設定されていればそれを優先し、両方未設定の場合は fiscalYear（4月〜翌3月）へフォールバックする。
     */
    fun resolveDateBounds(season: TeamSeason): Pair<String?, String?> {
        if (hasExplicitPeriod(season)) {
            return resolveExplicitDateBounds(season)
        }
        val fy = season.fiscalYear ?: return null to null
        return String.format(Locale.US, "%04d-04-01", fy) to
            String.format(Locale.US, "%04d-03-31", fy + 1)
    }

    /**
     * 日付文字列（"YYYY-MM-DD" / "YYYY/MM/DD" 等）が startDate..endDate の範囲内かを安全に判定する。
     * 境界が "YYYY-MM" 形式で渡された場合も開始は "-01"、終了は実月末日へ正規化してから比較する。
     */
    fun isDateInBounds(
        dateString: String?,
        startDate: String?,
        endDate: String?
    ): Boolean {
        val rawStart = startDate?.trim().orEmpty()
        val rawEnd = endDate?.trim().orEmpty()
        val normStart = if (rawStart.isEmpty()) {
            null
        } else {
            normalizeDateOrNull(rawStart) ?: normalizeYearMonthOrNull(rawStart)?.let { ym -> "$ym-01" }
                ?: return false
        }
        val normEnd = if (rawEnd.isEmpty()) {
            null
        } else {
            normalizeDateOrNull(rawEnd) ?: normalizeYearMonthOrNull(rawEnd)?.let { ym -> endOfMonthDateString(ym) }
                ?: return false
        }
        if (normStart == null && normEnd == null) return true
        val normDate = normalizeDateOrNull(dateString) ?: return false
        if (normStart != null && normDate < normStart) return false
        if (normEnd != null && normDate > normEnd) return false
        return true
    }

    /**
     * 日付文字列（"YYYY-MM-DD" / "YYYY/MM/DD" 等）が指定年度の期間に該当するかを判定する。
     * 開始・終了年月のいずれかが設定されていればその期間で判定し、両方未設定なら従来の fiscalYear（4月〜翌3月）へフォールバックする。
     */
    fun matchesDate(season: TeamSeason, dateString: String): Boolean {
        val (startDate, endDate) = resolveDateBounds(season)
        if (startDate == null && endDate == null) return true
        return isDateInBounds(dateString, startDate, endDate)
    }

    private fun endOfMonthDateString(yearMonth: String): String? {
        val (year, month) = parseYearMonthOrNull(yearMonth) ?: return null
        val cal = Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", year, month, maxDay)
    }

    /**
     * 学年を1つ繰り上げる。
     * 6年は卒団扱いとして null を返す。一般・未設定等はそのまま維持する。
     */
    fun advanceGrade(grade: String): String? {
        return when (grade.trim()) {
            Player.GRADE_PRE_ENROLLED -> "1年"
            "1年" -> "2年"
            "2年" -> "3年"
            "3年" -> "4年"
            "4年" -> "5年"
            "5年" -> "6年"
            "6年" -> null
            else -> grade
        }
    }

    /**
     * コーチのラベルに含まれる学年表記を1つ繰り上げる。
     * 例: "3年父" -> "4年父", "3年の父" -> "4年父", "5年" -> "6年"
     * "6年" を含む場合は卒団扱いとして "OB" に変換する（元のラベルにOBが含まれる場合は維持）。
     */
    fun advanceCoachLabel(label: String): String {
        val trimmed = label.trim()
        if (trimmed.isEmpty()) return ""
        val normalized = normalizeCoachLabel(trimmed)
        val gradeTokenRegex = Regex("(?<!\\d)(${Regex.escape(Player.GRADE_PRE_ENROLLED)}|[1-6]年)(?!目)")
        val matches = gradeTokenRegex.findAll(normalized).map { it.value }.toList()
        if (matches.isEmpty()) return normalized

        val hasSixth = matches.any { it == "6年" }
        val hasOtherGrade = matches.any { it != "6年" }
        if (hasSixth && !hasOtherGrade) return "OB"

        val roleMatchesCount = Regex("[父母]").findAll(normalized).count()
        val withoutSixth = if (hasSixth) {
            if (roleMatchesCount >= 2) {
                normalized.replace(Regex("(?<!\\d)6年(?!目)(?:の?[父母])?"), "")
            } else {
                normalized.replace(Regex("(?<!\\d)6年(?!目)"), "")
            }
        } else {
            normalized
        }
        val replaced = gradeTokenRegex.replace(withoutSixth) { m ->
            when (m.value) {
                "5年" -> "6年"
                "4年" -> "5年"
                "3年" -> "4年"
                "2年" -> "3年"
                "1年" -> "2年"
                Player.GRADE_PRE_ENROLLED -> "1年"
                else -> m.value
            }
        }
        return replaced
            .replace(Regex("([・/／、,+＋&＆])[・/／、,+＋&＆\\s]+"), "$1")
            .replace(Regex("^[・/／、,+＋&＆\\s]+"), "")
            .replace(Regex("[・/／、,+＋&＆\\s]+$"), "")
            .replace(Regex("([1-6]年)[・/／、,+＋&＆\\s]+([父母])"), "$1$2")
            .trim()
    }

    /** "4年の父" -> "4年父"、"4年の母" -> "4年母" のように不要な「の」を取り除く */
    fun normalizeCoachLabel(label: String): String {
        return label
            .replace("６", "6")
            .replace("５", "5")
            .replace("４", "4")
            .replace("３", "3")
            .replace("２", "2")
            .replace("１", "1")
            .replace(Regex("([1-6]年)の([父母])"), "$1$2")
    }

    /** コーチのラベルが指定学年（例: "4年"）に該当するか判定する */
    fun coachMatchesGrade(coachLabel: String, targetGrade: String): Boolean {
        val g = targetGrade.trim()
        if (g.isEmpty()) return false
        val normalized = normalizeCoachLabel(coachLabel.trim())
        val regex = if (g.firstOrNull()?.isDigit() == true) {
            Regex("(?<!\\d)${Regex.escape(g)}(?!目)")
        } else {
            Regex(Regex.escape(g))
        }
        return regex.containsMatchIn(normalized)
    }

    /** 6年のみ（他の在籍学年を持たない）のコーチかどうか */
    fun isGraduatingCoachLabel(coachLabel: String): Boolean {
        val normalized = normalizeCoachLabel(coachLabel.trim())
        if (!coachMatchesGrade(normalized, "6年")) return false
        val hasOtherActiveGrade = listOf("5年", "4年", "3年", "2年", "1年", Player.GRADE_PRE_ENROLLED)
            .any { coachMatchesGrade(normalized, it) }
        return !hasOtherActiveGrade
    }

    /**
     * 前年度の選手所属一覧から新年度の選手所属一覧を生成する。
     */
    fun buildCopiedSeasonPlayers(
        newSeasonId: Long,
        sourcePlayers: List<SeasonPlayer>,
        advanceGrades: Boolean = true,
        deactivateGraduated: Boolean = true,
        resetUniformNumbers: Boolean = false,
        includeInactiveFromSource: Boolean = false
    ): List<SeasonPlayer> {
        return sourcePlayers
            .filter { includeInactiveFromSource || it.isActive }
            .map { sp ->
                val nextGrade = if (advanceGrades) advanceGrade(sp.grade) else sp.grade
                val isGraduated = advanceGrades && sp.grade.trim() == "6年"
                val nextActive = when {
                    !sp.isActive -> false
                    isGraduated && deactivateGraduated -> false
                    else -> true
                }
                SeasonPlayer(
                    seasonId = newSeasonId,
                    playerId = sp.playerId,
                    uniformNumber = if (resetUniformNumbers) Player.UNIFORM_NUMBER_NONE else sp.uniformNumber,
                    grade = nextGrade ?: sp.grade,
                    defaultPosition = sp.defaultPosition,
                    isActive = nextActive,
                    excludeFromDefaultPractice = if (!nextActive) true else sp.excludeFromDefaultPractice,
                    divisionIds = sp.divisionIds
                )
            }
    }

    /**
     * 前年度のコーチ所属一覧から新年度のコーチ所属一覧を生成する。
     */
    fun buildCopiedSeasonCoaches(
        newSeasonId: Long,
        sourceCoaches: List<SeasonCoach>,
        advanceGrades: Boolean = true,
        deactivateGraduated: Boolean = true,
        includeInactiveFromSource: Boolean = false
    ): List<SeasonCoach> {
        return sourceCoaches
            .filter { includeInactiveFromSource || it.isActive }
            .map { sc ->
                val isGraduated = advanceGrades && isGraduatingCoachLabel(sc.label)
                val nextLabel = if (advanceGrades) advanceCoachLabel(sc.label) else normalizeCoachLabel(sc.label)
                val nextActive = when {
                    !sc.isActive -> false
                    isGraduated && deactivateGraduated -> false
                    else -> true
                }
                SeasonCoach(
                    seasonId = newSeasonId,
                    coachId = sc.coachId,
                    role = sc.role,
                    label = nextLabel,
                    isActive = nextActive,
                    excludeFromDefaultPractice = if (!nextActive) true else sc.excludeFromDefaultPractice
                )
            }
    }

    /**
     * 前年度の車両所属一覧から新年度の車両所属一覧を生成する。
     * deactivateGraduated == true のとき、familyPlayerIds が空でなく、かつ紐づく子ども全員が
     * 新年度の SeasonPlayer で非アクティブ（卒団）になった場合は isActive = false とする。
     * 兄弟など1人でも在籍が残る場合、または子ども未紐づけ車両は isActive = true を維持する。
     */
    fun buildCopiedSeasonVehicles(
        newSeasonId: Long,
        sourceVehicles: List<SeasonVehicle>,
        vehiclesById: Map<Long, TeamVehicle>,
        newSeasonPlayers: List<SeasonPlayer>,
        deactivateGraduated: Boolean = true,
        includeInactiveFromSource: Boolean = false
    ): List<SeasonVehicle> {
        val newPlayerActiveMap = newSeasonPlayers.associate { it.playerId to it.isActive }
        return sourceVehicles
            .filter { includeInactiveFromSource || it.isActive }
            .map { sv ->
                val vehicle = vehiclesById[sv.vehicleId]
                val familyIds = vehicle?.familyPlayerIds.orEmpty()
                val allFamilyGraduated = deactivateGraduated &&
                    familyIds.isNotEmpty() &&
                    familyIds.all { pid -> newPlayerActiveMap[pid] != true }
                val nextActive = when {
                    !sv.isActive -> false
                    allFamilyGraduated -> false
                    else -> true
                }
                SeasonVehicle(
                    seasonId = newSeasonId,
                    vehicleId = sv.vehicleId,
                    isActive = nextActive,
                    divisionIds = sv.divisionIds
                )
            }
    }

    /**
     * 試合スタメン表示用の背番号を優先順位に従って解決する。
     * 優先順: GameLineup.uniformNumber -> SeasonPlayer.uniformNumber -> Player.defaultUniformNumber -> UNIFORM_NUMBER_NONE
     */
    fun resolveLineupUniformNumber(
        lineup: GameLineup?,
        player: Player?,
        seasonPlayer: SeasonPlayer? = null
    ): Int {
        return lineup?.uniformNumber
            ?: seasonPlayer?.uniformNumber
            ?: player?.defaultUniformNumber
            ?: Player.UNIFORM_NUMBER_NONE
    }

    fun formatUniformNumber(number: Int, fallback: String = "-"): String =
        if (number >= 0) number.toString() else fallback

    fun formatUniformTag(number: Int): String =
        if (number >= 0) "#$number" else ""

    /** 部門の定番プリセットセット */
    val PRESET_DIVISION_SETS: List<Pair<String, List<Pair<String, String>>>> = listOf(
        "Aチーム / Bチーム" to listOf("Aチーム" to "A", "Bチーム" to "B"),
        "高学年 / 低学年" to listOf("高学年" to "高学年", "低学年" to "低学年"),
        "A / B / Cチーム" to listOf("Aチーム" to "A", "Bチーム" to "B", "Cチーム" to "C")
    )

    /** 選手が指定部門に所属しているか（divisionId == null の場合は常に true） */
    fun playerBelongsToDivision(
        player: Player,
        divisionId: Long?,
        seasonPlayer: SeasonPlayer? = null
    ): Boolean {
        if (divisionId == null) return true
        val ids = seasonPlayer?.divisionIds ?: player.divisionIds
        return divisionId in ids
    }

    /** 選手一覧を部門IDで絞り込む（divisionId == null なら全件） */
    fun filterPlayersByDivision(
        players: List<Player>,
        divisionId: Long?,
        seasonPlayerMap: Map<Long, SeasonPlayer> = emptyMap()
    ): List<Player> {
        if (divisionId == null) return players
        return players.filter { p -> playerBelongsToDivision(p, divisionId, seasonPlayerMap[p.id]) }
    }

    /** 試合一覧を部門IDで絞り込む（divisionId == null なら全件） */
    fun filterGamesByDivision(
        games: List<Game>,
        divisionId: Long?
    ): List<Game> {
        if (divisionId == null) return games
        return games.filter { it.divisionId == divisionId }
    }

    /** オーダー案一覧を部門IDで絞り込む（divisionId == null なら全件） */
    fun filterLineupPlansByDivision(
        plans: List<LineupPlan>,
        divisionId: Long?
    ): List<LineupPlan> {
        if (divisionId == null) return plans
        return plans.filter { it.divisionId == divisionId }
    }

    /** 練習計画一覧を部門IDで絞り込む（divisionId == null なら全件） */
    fun filterPracticePlansByDivision(
        plans: List<PracticePlan>,
        divisionId: Long?
    ): List<PracticePlan> {
        if (divisionId == null) return plans
        return plans.filter { divisionId in it.divisionIds }
    }

    /** 出欠レコード一覧を部門IDで絞り込む（divisionId == null なら全件） */
    fun filterAttendanceRecordsByDivision(
        records: List<AttendanceRecord>,
        divisionId: Long?,
        includeTeamWide: Boolean = false
    ): List<AttendanceRecord> {
        if (divisionId == null) return records
        return records.filter { record ->
            divisionId in record.divisionIds || (includeTeamWide && record.divisionIds.isEmpty())
        }
    }

    /** 配車計画一覧を部門IDで絞り込む（divisionId == null なら全件） */
    fun filterDispatchPlansByDivision(
        plans: List<DispatchPlan>,
        divisionId: Long?
    ): List<DispatchPlan> {
        if (divisionId == null) return plans
        return plans.filter { it.divisionId == divisionId }
    }

    /** 部門IDリストから表示名（短縮名優先オプション付き）を解決する */
    fun resolveDivisionNames(
        divisionIds: List<Long>,
        divisions: List<TeamDivision>,
        useShortName: Boolean = false
    ): List<String> {
        if (divisionIds.isEmpty()) return emptyList()
        val map = divisions.associateBy { it.id }
        return divisionIds.mapNotNull { id ->
            val div = map[id] ?: return@mapNotNull null
            if (useShortName) div.displayShortName else div.name
        }
    }

    fun resolveDivisionName(
        divisionId: Long?,
        divisions: List<TeamDivision>,
        useShortName: Boolean = false
    ): String? {
        if (divisionId == null) return null
        val div = divisions.find { it.id == divisionId } ?: return null
        return if (useShortName) div.displayShortName else div.name
    }

    /**
     * 選手の所属部門IDリストに対して一括設定を適用した新しいリストを返す。
     */
    fun applyBulkDivisions(
        currentDivisionIds: List<Long>,
        targetDivisionIds: List<Long>,
        mode: BulkDivisionMode
    ): List<Long> {
        val normalizedTargets = targetDivisionIds.distinct()
        return when (mode) {
            BulkDivisionMode.ADD -> (currentDivisionIds + normalizedTargets).distinct()
            BulkDivisionMode.REPLACE -> normalizedTargets
            BulkDivisionMode.REMOVE -> {
                val removeSet = normalizedTargets.toSet()
                currentDivisionIds.filterNot { it in removeSet }.distinct()
            }
        }
    }

    /**
     * 選手一覧から学年別の人数分布を集計する（6年→1年→未入団→一般→その他→未設定の順）。
     * 人数が 0 の学年は含めない。
     */
    fun summarizeGradeCounts(players: List<Player>): List<GradeCountItem> {
        if (players.isEmpty()) return emptyList()
        return players
            .groupBy { it.grade.trim() }
            .map { (key, list) ->
                val sampleRank = list.first().gradeSortRank()
                GradeCountItem(
                    gradeKey = key,
                    label = key.ifEmpty { "未設定" },
                    count = list.size,
                    sortRank = if (key.isEmpty()) Int.MAX_VALUE else sampleRank
                )
            }
            .sortedWith(compareBy<GradeCountItem> { it.sortRank }.thenBy { it.label })
    }

    /** 選手一覧を学年キーで絞り込む（gradeKey == null なら全件） */
    fun filterPlayersByGrade(
        players: List<Player>,
        gradeKey: String?
    ): List<Player> {
        if (gradeKey == null) return players
        return players.filter { it.grade.trim() == gradeKey }
    }

    /** 試合種別フィルタに該当するかを判定する */
    fun matchesGameType(game: Game, filter: StatsGameTypeFilter): Boolean = when (filter) {
        StatsGameTypeFilter.ALL -> true
        StatsGameTypeFilter.REGULAR -> !game.isTeeBall && !game.isTossBall
        StatsGameTypeFilter.TEE_BALL -> game.isTeeBall
        StatsGameTypeFilter.TOSS_BALL -> game.isTossBall
    }

    /** 統計・能力値・クエスト共通の期間フィルタから (startDate, endDate) を解決する */
    fun resolveStatsDateBounds(
        filter: StatsFilterConfig,
        ref: Calendar,
        currentSeason: TeamSeason? = null
    ): Pair<String?, String?> {
        val year = ref.get(Calendar.YEAR)
        val month = ref.get(Calendar.MONTH) + 1 // 1..12
        return when (filter.period) {
            StatsPeriodFilter.THIS_FISCAL_YEAR -> resolveFiscalYearDateBounds(currentSeason, ref)
            StatsPeriodFilter.ALL -> null to null
            StatsPeriodFilter.THIS_YEAR -> {
                String.format(Locale.US, "%04d-01-01", year) to
                    String.format(Locale.US, "%04d-12-31", year)
            }
            StatsPeriodFilter.THIS_MONTH -> {
                val cal = (ref.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
                val lastDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                String.format(Locale.US, "%04d-%02d-01", year, month) to
                    String.format(Locale.US, "%04d-%02d-%02d", year, month, lastDay)
            }
            StatsPeriodFilter.LAST_MONTH -> {
                val cal = (ref.clone() as Calendar).apply {
                    set(Calendar.DAY_OF_MONTH, 1)
                    add(Calendar.MONTH, -1)
                }
                val ly = cal.get(Calendar.YEAR)
                val lm = cal.get(Calendar.MONTH) + 1
                val lastDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                String.format(Locale.US, "%04d-%02d-01", ly, lm) to
                    String.format(Locale.US, "%04d-%02d-%02d", ly, lm, lastDay)
            }
            StatsPeriodFilter.CUSTOM -> {
                filter.customStartDate.takeIf { it.isNotBlank() } to
                    filter.customEndDate.takeIf { it.isNotBlank() }
            }
        }
    }

    /** Calendar を "YYYY-MM-DD" 形式へフォーマットする */
    fun formatCalendarDate(cal: Calendar): String = String.format(
        Locale.US,
        "%04d-%02d-%02d",
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH) + 1,
        cal.get(Calendar.DAY_OF_MONTH)
    )
}

/** 学年別人数サマリー1項目 */
data class GradeCountItem(
    val gradeKey: String,
    val label: String,
    val count: Int,
    val sortRank: Int
)

/** 選手の部門バッジ一括設定の適用モード */
enum class BulkDivisionMode {
    /** 既存の所属部門に選択部門を追加 */
    ADD,
    /** 既存の所属部門を選択部門で上書き（空なら全解除） */
    REPLACE,
    /** 既存の所属部門から選択部門を解除 */
    REMOVE
}

/** SeasonPlayer の値で Player 表示用オブジェクトを上書きする */
fun Player.withSeason(sp: SeasonPlayer?): Player {
    if (sp == null) return this
    return copy(
        defaultUniformNumber = sp.uniformNumber,
        grade = sp.grade,
        defaultPosition = sp.defaultPosition,
        isActive = sp.isActive,
        excludeFromDefaultPractice = sp.excludeFromDefaultPractice,
        divisionIds = sp.divisionIds
    )
}

/** SeasonCoach の値で Coach 表示用オブジェクトを上書きする */
fun Coach.withSeason(sc: SeasonCoach?): Coach {
    if (sc == null) return this
    return copy(
        role = sc.role,
        label = sc.label,
        isActive = sc.isActive,
        excludeFromDefaultPractice = sc.excludeFromDefaultPractice
    )
}

/** SeasonVehicle の値で TeamVehicle 表示用オブジェクトを上書きする */
fun TeamVehicle.withSeason(sv: SeasonVehicle?): TeamVehicle {
    if (sv == null) return this
    return copy(
        isActive = sv.isActive,
        divisionIds = sv.divisionIds
    )
}

/** 試合スタメンの背番号スナップショット（未設定時は player にフォールバック）を適用した Player を返す */
fun Player.withLineupUniform(lineup: GameLineup?, seasonPlayer: SeasonPlayer? = null): Player {
    val resolved = SeasonLogic.resolveLineupUniformNumber(lineup, this, seasonPlayer)
    return if (resolved == defaultUniformNumber) this else copy(defaultUniformNumber = resolved)
}
