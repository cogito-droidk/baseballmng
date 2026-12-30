package com.example.baseballscoresheet.data

import kotlinx.serialization.Serializable

@Serializable
data class RotationStation(
    val id: String,
    val title: String,
    val coachName: String = "", // 互換用（単一または中黒区切り文字列）
    val location: String = "",
    val description: String = "", // ステーションの説明・ポイント
    val coachNames: List<String> = emptyList() // 複数担当コーチ
) {
    fun getEffectiveCoachNames(): List<String> {
        if (coachNames.isNotEmpty()) return coachNames
        if (coachName.isNotBlank()) {
            return coachName.split("・", "、", ",").map { it.trim() }.filter { it.isNotEmpty() }
        }
        return emptyList()
    }
}

@Serializable
data class RotationGroup(
    val groupName: String, // "A班", "B班", "C班", "D班" 等
    val playerIds: List<Long> = emptyList(),
    val customPlayerNames: List<String> = emptyList()
)

@Serializable
enum class PracticeItemType {
    GENERAL,    // 全体・単一メニュー (アップ, ノック, 昼食, 試合 等)
    ROTATION,   // ローテーション・サーキット練習 (2~6班)
    TWO_TEAM    // 2班(チーム)分けメニュー (紅白戦, 練習試合 等)
}

@Serializable
data class PracticePreset(
    val id: Long,
    val title: String,
    val displayLabel: String = "",
    val durationMinutes: Int = 15,
    val category: String = "全体",
    val type: PracticeItemType = PracticeItemType.GENERAL,
    val rounds: Int = 1,
    val restBetweenRoundsMinutes: Int = 0,
    val notes: String = ""
)

@Serializable
data class PracticeItem(
    val id: String,
    val type: PracticeItemType = PracticeItemType.GENERAL,
    val title: String,
    val category: String = "全体", // "守備", "攻撃", "走塁", "守備走塁", "全体", "試合", "休憩" 等
    val durationMinutes: Int = 15, // GENERALの場合は所要時間、ROTATIONの場合は1セット時間
    val rounds: Int = 1,          // ROTATIONの場合のセット数(周回数)
    val coachName: String = "",    // GENERALの場合の担当コーチ
    val location: String = "",
    val notes: String = "",
    val restBetweenRoundsMinutes: Int = 0, // ROTATIONの場合のセット間休憩・給水時間(分)
    val stations: List<RotationStation> = emptyList(), // ROTATION用
    val groups: List<RotationGroup> = emptyList()       // ROTATION用
)

@Serializable
data class RotationStationTemplate(
    val id: Long,
    val title: String,
    val category: String = "攻撃", // "攻撃", "守備", "走塁", "その他"
    val location: String = "",
    val description: String = ""
)

@Serializable
data class PracticePlan(
    val id: Long,
    val teamId: Long,
    val date: String,             // "YYYY-MM-DD"
    val title: String,            // "8/15 午前練習", "1日練習（午後練習試合）" 等
    val startTime: String = "09:00",
    val endTime: String = "17:00",
    val location: String = "",
    val notes: String = "",
    val items: List<PracticeItem> = emptyList(),
    val participatingCoachNames: List<String> = emptyList(),
    val participatingPlayerIds: List<Long> = emptyList(),
    val coachAttendances: Map<String, String> = emptyMap(), // コーチ名 -> 途中参加/早退/時間メモ (例: "10:00〜", "〜11:30早退")
    val playerAttendances: Map<Long, String> = emptyMap(),  // 選手ID -> 途中参加/早退/時間メモ (例: "10:00〜", "〜11:30早退")
    val guestPlayerNames: List<String> = emptyList(),       // 当日のみ参加の体験生名リスト
    val createdAt: Long = System.currentTimeMillis(),
    val seasonId: Long? = null, // 紐づく自チーム年度ID
    val isCancelled: Boolean = false, // 雨天等で中止・未実施（集計時の既定除外対象）
    val divisionIds: List<Long> = emptyList() // 対象部門IDリスト（空 = チーム全体・合同）
)

@Serializable
data class DrillNote(
    val id: Long,
    val teamId: Long = 0L,
    val title: String,
    val category: String = "守備", // "守備", "打撃", "走塁", "バッテリー", "サイン・戦術", "全体・アップ", "ルール・基礎"
    val description: String = "",  // 練習内容・詳しい説明
    val keyPoints: List<String> = emptyList(), // 指導のポイント・子どもに伝える合言葉
    val imageUris: List<String> = emptyList(), // 画像URIまたはファイルパス、URL
    val videoUrl: String = "",     // YouTubeなどの参考動画リンク
    val targetLevel: String = "全体", // "低学年", "高学年", "全体", "初心者" 等
    val estimatedMinutes: Int = 15, // 練習メニューに組み込む場合の目安時間
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
