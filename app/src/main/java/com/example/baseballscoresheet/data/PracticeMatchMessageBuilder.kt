package com.example.baseballscoresheet.data

import java.util.Calendar
import java.util.Locale

/**
 * 練習試合の調整・直前確認・保護者案内メッセージを生成する純粋ロジック。
 * Android SDK に依存せず JVM 単体テストで直接検証可能。
 */
object PracticeMatchMessageBuilder {

    data class PlaceholderInfo(
        val key: String,
        val label: String
    ) {
        val token: String get() = "{{$key}}"
    }

    private val PLACEHOLDER_REGEX = Regex("""\{\{([a-z0-9_]+)\}\}""")
    private val WEEKDAYS_JA = arrayOf("日", "月", "火", "水", "木", "金", "土")

    val availablePlaceholders: List<PlaceholderInfo> = listOf(
        PlaceholderInfo("opponent_team", "相手チーム名"),
        PlaceholderInfo("my_team", "自チーム名"),
        PlaceholderInfo("greeting", "挨拶文"),
        PlaceholderInfo("date", "試合日"),
        PlaceholderInfo("candidate_dates", "候補日・時間帯"),
        PlaceholderInfo("start_time", "試合開始時間"),
        PlaceholderInfo("arrival_time", "到着時間"),
        PlaceholderInfo("meeting_time", "集合時間"),
        PlaceholderInfo("meeting_place", "集合場所"),
        PlaceholderInfo("venue", "球場・会場名"),
        PlaceholderInfo("venue_memo", "住所・駐車場メモ"),
        PlaceholderInfo("game_count", "試合数"),
        PlaceholderInfo("ball_rule", "試合球ルール"),
        PlaceholderInfo("umpire_rule", "審判ルール"),
        PlaceholderInfo("uniform_note", "ユニフォーム"),
        PlaceholderInfo("belongings_note", "持ち物"),
        PlaceholderInfo("attendance_summary", "出欠サマリー"),
        PlaceholderInfo("dispatch_summary", "配車メモ"),
        PlaceholderInfo("extra_note", "補足メモ"),
        PlaceholderInfo("signature", "署名")
    )

    fun builtInTemplates(): List<PracticeMatchMessageTemplate> = listOf(
        PracticeMatchMessageTemplate(
            id = PracticeMatchTemplateType.OPPONENT_REQUEST.id,
            name = PracticeMatchTemplateType.OPPONENT_REQUEST.label,
            audience = MessageAudience.OPPONENT,
            bodyTemplate = """
{{opponent_team}} 関係者様

{{greeting}}
{{my_team}}です。
ぜひ貴チームと練習試合をお願いしたく、ご連絡いたしました。

【希望日時・条件】
・日程：{{date}}
・候補日/時間帯：{{candidate_dates}}
・会場：{{venue}}
・会場/駐車場メモ：{{venue_memo}}
・試合数：{{game_count}}
・試合球：{{ball_rule}}
・審判：{{umpire_rule}}
・補足：{{extra_note}}

ご都合をご確認のうえ、ご返信いただけますと幸いです。
よろしくお願いいたします。

{{signature}}
            """.trimIndent()
        ),
        PracticeMatchMessageTemplate(
            id = PracticeMatchTemplateType.OPPONENT_SCHEDULE.id,
            name = PracticeMatchTemplateType.OPPONENT_SCHEDULE.label,
            audience = MessageAudience.OPPONENT,
            bodyTemplate = """
{{opponent_team}} 関係者様

{{greeting}}
{{my_team}}です。
練習試合の日程・条件について、以下の内容ですり合わせをお願いいたします。

【調整内容】
・試合日：{{date}}
・候補日/時間帯：{{candidate_dates}}
・試合開始予定：{{start_time}}
・会場：{{venue}}
・住所/駐車場：{{venue_memo}}
・試合数：{{game_count}}
・試合球：{{ball_rule}}
・審判：{{umpire_rule}}
・補足：{{extra_note}}

変更やご希望がありましたらお知らせください。
よろしくお願いいたします。

{{signature}}
            """.trimIndent()
        ),
        PracticeMatchMessageTemplate(
            id = PracticeMatchTemplateType.OPPONENT_FINAL_CHECK.id,
            name = PracticeMatchTemplateType.OPPONENT_FINAL_CHECK.label,
            audience = MessageAudience.OPPONENT,
            bodyTemplate = """
{{opponent_team}} 関係者様

{{greeting}}
{{my_team}}です。
練習試合の直前確認のご連絡をいたします。

【当日の詳細】
・日時：{{date}}
・到着予定：{{arrival_time}}
・試合開始予定：{{start_time}}
・会場：{{venue}}
・住所/駐車場：{{venue_memo}}
・試合数：{{game_count}}
・試合球：{{ball_rule}}
・審判：{{umpire_rule}}
・参加予定：{{attendance_summary}}
・補足：{{extra_note}}

当日はどうぞよろしくお願いいたします。
お気をつけてお越しください。

{{signature}}
            """.trimIndent()
        ),
        PracticeMatchMessageTemplate(
            id = PracticeMatchTemplateType.OPPONENT_THANKS.id,
            name = PracticeMatchTemplateType.OPPONENT_THANKS.label,
            audience = MessageAudience.OPPONENT,
            bodyTemplate = """
{{opponent_team}} 関係者様

{{greeting}}
{{my_team}}です。
本日は練習試合をしていただき、誠にありがとうございました。

・試合日：{{date}}
・会場：{{venue}}
・補足：{{extra_note}}

選手たちにとっても大変良い経験となりました。
また機会がありましたら、ぜひよろしくお願いいたします。

{{signature}}
            """.trimIndent()
        ),
        PracticeMatchMessageTemplate(
            id = PracticeMatchTemplateType.PARENTS_GUIDE.id,
            name = PracticeMatchTemplateType.PARENTS_GUIDE.label,
            audience = MessageAudience.PARENTS,
            bodyTemplate = """
【練習試合のご案内】
{{greeting}}
以下の通り練習試合を行います。ご確認よろしくお願いいたします。

■ 日程：{{date}}
■ 対戦相手：{{opponent_team}}
■ 試合開始：{{start_time}}
■ 試合数：{{game_count}}
■ 集合時間：{{meeting_time}}
■ 集合場所：{{meeting_place}}
■ 会場：{{venue}}
■ 住所・駐車場：{{venue_memo}}
■ ユニフォーム：{{uniform_note}}
■ 持ち物：{{belongings_note}}
■ 出欠状況：{{attendance_summary}}
■ 配車メモ：
{{dispatch_summary}}
■ 連絡事項：{{extra_note}}

よろしくお願いいたします。
{{signature}}
            """.trimIndent()
        )
    )

    fun builtInTemplateById(id: String): PracticeMatchMessageTemplate? =
        builtInTemplates().firstOrNull { it.id == id }

    /**
     * ビルトインテンプレートにユーザーカスタマイズ（上書き・新規追加）を統合して返す。
     */
    fun resolveTemplates(
        settings: PracticeMatchContactSettings,
        audience: MessageAudience? = null
    ): List<PracticeMatchMessageTemplate> {
        val builtIns = builtInTemplates()
        val builtInIds = builtIns.map { it.id }.toSet()
        val overridesById = settings.customTemplates.associateBy { it.id }

        val mergedBuiltIns = builtIns.map { base ->
            overridesById[base.id]?.copy(isBuiltInOverride = true) ?: base
        }
        val extraCustoms = settings.customTemplates
            .filter { it.id !in builtInIds }
            .map { it.copy(isBuiltInOverride = false) }

        val all = mergedBuiltIns + extraCustoms
        return if (audience == null) all else all.filter { it.audience == audience }
    }

    /**
     * "YYYY-MM-DD" を "YYYY年M月D日(曜)" に変換する。
     * 不正な形式の場合はトリムした元文字列をそのまま返す。
     */
    fun formatDateWithWeekday(isoDate: String): String {
        val trimmed = isoDate.trim()
        if (trimmed.isEmpty()) return ""
        val parts = trimmed.split("-")
        if (parts.size != 3) return trimmed
        val year = parts[0].toIntOrNull() ?: return trimmed
        val month = parts[1].toIntOrNull() ?: return trimmed
        val day = parts[2].toIntOrNull() ?: return trimmed
        if (year !in 1900..2100 || month !in 1..12 || day !in 1..31) return trimmed

        val cal = Calendar.getInstance(Locale.JAPAN).apply {
            clear()
            isLenient = false
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
        }
        return try {
            val dowIndex = cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY
            val weekday = WEEKDAYS_JA.getOrNull(dowIndex) ?: ""
            if (weekday.isNotEmpty()) {
                String.format(Locale.US, "%d年%d月%d日(%s)", year, month, day, weekday)
            } else {
                String.format(Locale.US, "%d年%d月%d日", year, month, day)
            }
        } catch (_: Exception) {
            trimmed
        }
    }

    /**
     * 出欠記録から連絡メッセージ差し込み用の簡潔なサマリーを生成する。
     */
    fun buildAttendanceSummary(
        record: AttendanceRecord,
        players: List<Player>,
        seasonPlayers: List<SeasonPlayer>,
        coaches: List<Coach>,
        seasonCoaches: List<SeasonCoach>
    ): String {
        val eligiblePlayers = AttendanceLogic.resolveEligiblePlayers(
            players = players,
            seasonPlayers = seasonPlayers,
            teamId = record.teamId,
            seasonId = record.seasonId,
            divisionIds = record.divisionIds
        )
        val eligibleCoaches = AttendanceLogic.resolveEligibleCoaches(
            coaches = coaches,
            seasonCoaches = seasonCoaches,
            teamId = record.teamId,
            seasonId = record.seasonId
        )
        val playerSummary = AttendanceLogic.summarizePlayers(record, eligiblePlayers)
        val coachSummary = AttendanceLogic.summarizeCoaches(record, eligibleCoaches)
        val guestCount = record.guestPlayerNames.count { it.isNotBlank() }

        val parts = mutableListOf<String>()
        parts.add("選手${playerSummary.presentCount}名")
        if (guestCount > 0) {
            parts.add("体験${guestCount}名")
        }
        if (coachSummary.presentCount > 0 || eligibleCoaches.isNotEmpty()) {
            parts.add("指導者${coachSummary.presentCount}名")
        }
        val base = parts.joinToString("・")
        return if (playerSummary.undecidedCount > 0) {
            "$base（未定 選手${playerSummary.undecidedCount}名）"
        } else {
            base
        }
    }

    /**
     * 配車計画から駐車場メモを抽出して1行にまとめる。
     */
    fun extractVenueParkingMemo(plan: DispatchPlan): String {
        val parkingDetails = plan.assignments.mapNotNull { assignment ->
            val typeLabel = if (assignment.parkingType != ParkingType.NONE) {
                assignment.parkingType.label
            } else {
                ""
            }
            val memo = assignment.parkingMemo.trim()
            val combined = listOf(typeLabel, memo).filter { it.isNotEmpty() }.joinToString(" ")
            combined.takeIf { it.isNotEmpty() }
        }.distinct()
        return parkingDetails.joinToString(" / ")
    }

    /**
     * 配車計画から保護者案内向けの簡潔な配車メモを生成する。
     */
    fun buildDispatchSummary(
        plan: DispatchPlan,
        playersById: Map<Long, Player>,
        coachesById: Map<Long, Coach>
    ): String {
        val lines = mutableListOf<String>()
        if (plan.assignments.isNotEmpty()) {
            lines.add("配車 ${plan.assignments.size}台")
            plan.assignments.forEachIndexed { index, assignment ->
                val carLabel = assignment.vehicleName.trim().ifEmpty { "車両${index + 1}" }
                val driver = assignment.driverName.trim()
                val header = if (driver.isNotEmpty()) "$carLabel（運転：$driver）" else carLabel

                val riderNames = buildList {
                    assignment.playerIds.mapNotNull { playersById[it]?.name?.trim()?.takeIf { n -> n.isNotEmpty() } }
                        .forEach { add(it) }
                    assignment.coachIds.mapNotNull { coachesById[it]?.name?.trim()?.takeIf { n -> n.isNotEmpty() } }
                        .forEach { add(it) }
                    assignment.guestRiders.map { it.trim() }.filter { it.isNotEmpty() }.forEach { add(it) }
                }
                val parking = buildList {
                    if (assignment.parkingType != ParkingType.NONE) add(assignment.parkingType.label)
                    if (assignment.parkingMemo.isNotBlank()) add(assignment.parkingMemo.trim())
                }.joinToString(" ")

                val detailParts = buildList {
                    if (riderNames.isNotEmpty()) add("乗車：${riderNames.joinToString("・")}")
                    if (assignment.hasLuggage) add("荷物あり")
                    if (parking.isNotEmpty()) add("駐車：$parking")
                }
                val line = if (detailParts.isNotEmpty()) {
                    "・$header ${detailParts.joinToString(" / ")}"
                } else {
                    "・$header"
                }
                lines.add(line)
            }
        }
        val selfCount = plan.selfArrivalPlayerIds.size + plan.selfArrivalCoachIds.size
        if (selfCount > 0) {
            val selfNames = buildList {
                plan.selfArrivalPlayerIds.mapNotNull { playersById[it]?.name?.trim()?.takeIf { n -> n.isNotEmpty() } }
                    .forEach { add(it) }
                plan.selfArrivalCoachIds.mapNotNull { coachesById[it]?.name?.trim()?.takeIf { n -> n.isNotEmpty() } }
                    .forEach { add(it) }
            }
            if (selfNames.isNotEmpty()) {
                lines.add("・現地集合：${selfNames.joinToString("・")}")
            } else {
                lines.add("・現地集合：${selfCount}名")
            }
        }
        if (plan.note.isNotBlank()) {
            lines.add("・備考：${plan.note.trim()}")
        }
        return lines.joinToString("\n")
    }

    /**
     * 配車計画のデータを入力モデルへ差し込む。
     */
    fun applyDispatchPlan(
        current: PracticeMatchMessageInput,
        plan: DispatchPlan,
        playersById: Map<Long, Player>,
        coachesById: Map<Long, Coach>,
        settings: PracticeMatchContactSettings
    ): PracticeMatchMessageInput {
        val venue = plan.destination.trim().ifEmpty { current.venueName }
        val savedVenueMemo = settings.venueNotes[venue].orEmpty()
        val dispatchParkingMemo = extractVenueParkingMemo(plan)
        val mergedVenueMemo = when {
            savedVenueMemo.isNotBlank() && dispatchParkingMemo.isNotBlank() &&
                !savedVenueMemo.contains(dispatchParkingMemo) -> "$savedVenueMemo / $dispatchParkingMemo"
            savedVenueMemo.isNotBlank() -> savedVenueMemo
            dispatchParkingMemo.isNotBlank() -> dispatchParkingMemo
            else -> current.venueMemo
        }
        return current.copy(
            date = plan.date.trim().ifEmpty { current.date },
            meetingTime = plan.meetingTime.trim().ifEmpty { current.meetingTime },
            meetingPlace = plan.meetingPlace.trim().ifEmpty { current.meetingPlace },
            venueName = venue,
            venueMemo = mergedVenueMemo,
            dispatchSummary = buildDispatchSummary(plan, playersById, coachesById)
        )
    }

    /**
     * 出欠記録のデータを入力モデルへ差し込む。
     */
    fun applyAttendanceRecord(
        current: PracticeMatchMessageInput,
        record: AttendanceRecord,
        players: List<Player>,
        seasonPlayers: List<SeasonPlayer>,
        coaches: List<Coach>,
        seasonCoaches: List<SeasonCoach>
    ): PracticeMatchMessageInput {
        val summary = buildAttendanceSummary(
            record = record,
            players = players,
            seasonPlayers = seasonPlayers,
            coaches = coaches,
            seasonCoaches = seasonCoaches
        )
        return current.copy(
            date = current.date.ifBlank { record.date.trim() },
            attendanceSummary = summary
        )
    }

    /**
     * 練習計画のデータを入力モデルへ差し込む。
     */
    fun applyPracticePlan(
        current: PracticeMatchMessageInput,
        plan: PracticePlan,
        settings: PracticeMatchContactSettings
    ): PracticeMatchMessageInput {
        val venue = plan.location.trim().ifEmpty { current.venueName }
        val venueMemo = settings.venueNotes[venue]?.takeIf { it.isNotBlank() } ?: current.venueMemo
        return current.copy(
            date = plan.date.trim().ifEmpty { current.date },
            startTime = plan.startTime.trim().ifEmpty { current.startTime },
            venueName = venue,
            venueMemo = venueMemo
        )
    }

    /**
     * テンプレートと入力データ・定番設定から最終メッセージを組み立てる。
     * - 未入力のプレースホルダのみを含む箇条書き・ラベル行は自動で省略する。
     * - 複数行プレースホルダ（配車メモなど）の直前の見出し行も、中身が空なら自動省略する。
     */
    fun render(
        template: PracticeMatchMessageTemplate,
        input: PracticeMatchMessageInput,
        settings: PracticeMatchContactSettings = PracticeMatchContactSettings()
    ): String {
        val myTeam = input.myTeamName.trim().ifEmpty { "自チーム" }
        val opponentTeam = input.opponentTeamName.trim().ifEmpty { "相手チーム" }
        val defaultGreeting = when (template.audience) {
            MessageAudience.OPPONENT -> "いつも大変お世話になっております。"
            MessageAudience.PARENTS -> "お疲れ様です。"
        }
        val greeting = input.greeting.trim()
            .ifEmpty { settings.defaultGreeting.trim() }
            .ifEmpty { defaultGreeting }
        val signature = input.signature.trim()
            .ifEmpty { settings.defaultSignature.trim() }
            .ifEmpty { myTeam }
        val ballRule = input.ballRule.trim().ifEmpty { settings.defaultBallRule.trim() }
        val umpireRule = input.umpireRule.trim().ifEmpty { settings.defaultUmpireRule.trim() }
        val uniformNote = input.uniformNote.trim().ifEmpty { settings.defaultUniformNote.trim() }
        val belongingsNote = input.belongingsNote.trim().ifEmpty { settings.defaultBelongingsNote.trim() }

        val values = mapOf(
            "my_team" to myTeam,
            "opponent_team" to opponentTeam,
            "greeting" to greeting,
            "date" to formatDateWithWeekday(input.date),
            "candidate_dates" to input.candidateDatesText.trim(),
            "start_time" to input.startTime.trim(),
            "arrival_time" to input.arrivalTime.trim(),
            "meeting_time" to input.meetingTime.trim(),
            "meeting_place" to input.meetingPlace.trim(),
            "venue" to input.venueName.trim(),
            "venue_memo" to input.venueMemo.trim(),
            "game_count" to input.gameCount.trim(),
            "ball_rule" to ballRule,
            "umpire_rule" to umpireRule,
            "uniform_note" to uniformNote,
            "belongings_note" to belongingsNote,
            "attendance_summary" to input.attendanceSummary.trim(),
            "dispatch_summary" to input.dispatchSummary.trim(),
            "extra_note" to input.extraNote.trim(),
            "signature" to signature
        )

        val rawLines = template.bodyTemplate.replace("\r\n", "\n").split("\n")
        val renderedLines = mutableListOf<String>()

        var index = 0
        while (index < rawLines.size) {
            val line = rawLines[index]
            val matches = PLACEHOLDER_REGEX.findAll(line).toList()
            if (matches.isEmpty()) {
                // 次の行が単独プレースホルダ行で空になる場合、直前の見出し行（例: "■ 配車メモ："）も省略する
                if (shouldSkipHeadingLine(line, rawLines.getOrNull(index + 1), values)) {
                    index += 2
                } else {
                    renderedLines.add(line)
                    index++
                }
            } else {
                val allEmpty = matches.all { match ->
                    val key = match.groupValues[1]
                    values[key].orEmpty().isBlank()
                }
                if (!allEmpty) {
                    val replaced = PLACEHOLDER_REGEX.replace(line) { match ->
                        val key = match.groupValues[1]
                        values[key].orEmpty()
                    }
                    renderedLines.add(replaced)
                }
                index++
            }
        }

        // 連続空行を最大1行に正規化
        val normalized = mutableListOf<String>()
        var previousBlank = false
        for (line in renderedLines) {
            val isBlank = line.isBlank()
            if (isBlank) {
                if (!previousBlank && normalized.isNotEmpty()) {
                    normalized.add("")
                }
            } else {
                normalized.add(line.trimEnd())
            }
            previousBlank = isBlank
        }
        while (normalized.isNotEmpty() && normalized.last().isBlank()) {
            normalized.removeAt(normalized.lastIndex)
        }
        return normalized.joinToString("\n")
    }

    private fun shouldSkipHeadingLine(
        line: String,
        nextLine: String?,
        values: Map<String, String>
    ): Boolean = nextLine != null &&
        isHeadingLine(line) &&
        isStandaloneEmptyPlaceholderLine(nextLine, values)

    private fun isHeadingLine(line: String): Boolean {
        val trimmed = line.trimEnd()
        return trimmed.endsWith("：") || trimmed.endsWith(":")
    }

    private fun isStandaloneEmptyPlaceholderLine(
        line: String,
        values: Map<String, String>
    ): Boolean {
        val trimmed = line.trim()
        val match = PLACEHOLDER_REGEX.matchEntire(trimmed) ?: return false
        val key = match.groupValues[1]
        return values[key].orEmpty().isBlank()
    }
}
