package com.example.baseballscoresheet.data

import kotlinx.serialization.Serializable

@Serializable
enum class MessageAudience(val label: String) {
    OPPONENT("相手チーム向け"),
    PARENTS("保護者向け")
}

@Serializable
enum class PracticeMatchTemplateType(
    val id: String,
    val audience: MessageAudience,
    val label: String,
    val shortLabel: String
) {
    OPPONENT_REQUEST(
        id = "opponent_request",
        audience = MessageAudience.OPPONENT,
        label = "練習試合の申し込み",
        shortLabel = "申し込み"
    ),
    OPPONENT_SCHEDULE(
        id = "opponent_schedule",
        audience = MessageAudience.OPPONENT,
        label = "日程・条件すり合わせ",
        shortLabel = "日程調整"
    ),
    OPPONENT_FINAL_CHECK(
        id = "opponent_final_check",
        audience = MessageAudience.OPPONENT,
        label = "直前最終確認",
        shortLabel = "最終確認"
    ),
    OPPONENT_THANKS(
        id = "opponent_thanks",
        audience = MessageAudience.OPPONENT,
        label = "お礼メッセージ",
        shortLabel = "お礼"
    ),
    PARENTS_GUIDE(
        id = "parents_guide",
        audience = MessageAudience.PARENTS,
        label = "練習試合の案内（保護者）",
        shortLabel = "保護者案内"
    )
}

@Serializable
data class PracticeMatchMessageTemplate(
    val id: String,
    val name: String,
    val audience: MessageAudience = MessageAudience.OPPONENT,
    val bodyTemplate: String,
    val isBuiltInOverride: Boolean = false
)

@Serializable
data class PracticeMatchContactSettings(
    val defaultGreeting: String = "",
    val defaultSignature: String = "",
    val defaultBallRule: String = DEFAULT_BALL_RULE,
    val defaultUmpireRule: String = DEFAULT_UMPIRE_RULE,
    val defaultUniformNote: String = DEFAULT_UNIFORM_NOTE,
    val defaultBelongingsNote: String = DEFAULT_BELONGINGS_NOTE,
    val venueNotes: Map<String, String> = emptyMap(),
    val customTemplates: List<PracticeMatchMessageTemplate> = emptyList()
) {
    fun normalized(): PracticeMatchContactSettings {
        val cleanedVenueNotes = venueNotes.entries
            .mapNotNull { (k, v) ->
                val key = k.trim()
                val value = v.trim()
                if (key.isNotEmpty() && value.isNotEmpty()) key to value else null
            }
            .toMap()
        val cleanedTemplates = customTemplates
            .mapNotNull { tpl ->
                val id = tpl.id.trim()
                val name = tpl.name.trim()
                val body = tpl.bodyTemplate.trim()
                if (id.isNotEmpty() && name.isNotEmpty() && body.isNotEmpty()) {
                    tpl.copy(id = id, name = name, bodyTemplate = body)
                } else {
                    null
                }
            }
            .distinctBy { it.id }
        return copy(
            defaultGreeting = defaultGreeting.trim(),
            defaultSignature = defaultSignature.trim(),
            defaultBallRule = defaultBallRule.trim(),
            defaultUmpireRule = defaultUmpireRule.trim(),
            defaultUniformNote = defaultUniformNote.trim(),
            defaultBelongingsNote = defaultBelongingsNote.trim(),
            venueNotes = cleanedVenueNotes,
            customTemplates = cleanedTemplates
        )
    }

    companion object {
        const val DEFAULT_BALL_RULE = "J号球 2球出し（新球または美品）"
        const val DEFAULT_UMPIRE_RULE = "審判相互（主審：ホーム側／塁審：各チーム）"
        const val DEFAULT_UNIFORM_NOTE = "試合用ユニフォーム（帽子・ストッキング忘れずに）"
        const val DEFAULT_BELONGINGS_NOTE = "グローブ・バット・水筒（多め）・タオル・着替え・軽食"
    }
}

data class PracticeMatchMessageInput(
    val myTeamName: String = "",
    val opponentTeamName: String = "",
    val date: String = "",
    val candidateDatesText: String = "",
    val startTime: String = "",
    val arrivalTime: String = "",
    val meetingTime: String = "",
    val meetingPlace: String = "",
    val venueName: String = "",
    val venueMemo: String = "",
    val gameCount: String = "2試合",
    val ballRule: String = "",
    val umpireRule: String = "",
    val uniformNote: String = "",
    val belongingsNote: String = "",
    val attendanceSummary: String = "",
    val dispatchSummary: String = "",
    val greeting: String = "",
    val signature: String = "",
    val extraNote: String = ""
)
