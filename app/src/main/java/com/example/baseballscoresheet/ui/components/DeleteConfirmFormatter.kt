package com.example.baseballscoresheet.ui.components

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * 削除確認ダイアログの表示内容（タイトル・本文・確定ボタンラベル）。
 */
data class DeleteConfirmContent(
    val title: String,
    val message: String,
    val confirmLabel: String = "削除"
)

/**
 * 各画面の削除確認ダイアログに表示する具体的な対象名・日付入り文言を生成する純粋フォーマッタ。
 * 誤削除防止のため、削除対象の日付・名称・背番号などを統一書式で明記する。
 */
object DeleteConfirmFormatter {

    private val isoDatePattern = Regex("""^(\d{4})-(\d{1,2})-(\d{1,2})$""")

    /**
     * YYYY-MM-DD 形式の日付を YYYY/MM/DD 形式へ整形する。
     * 既にスラッシュ区切りや任意文字列の場合はトリムしてそのまま返す。
     */
    fun formatDate(rawDate: String): String {
        val trimmed = rawDate.trim()
        if (trimmed.isEmpty()) return ""
        val match = isoDatePattern.matchEntire(trimmed) ?: return trimmed
        val year = match.groupValues[1]
        val month = match.groupValues[2].padStart(2, '0')
        val day = match.groupValues[3].padStart(2, '0')
        return "$year/$month/$day"
    }

    /**
     * エポックミリ秒を yyyy/MM/dd HH:mm 形式に整形する（Locale.US 明示）。
     */
    fun formatEpochDateTime(
        epochMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val sdf = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US)
        sdf.timeZone = timeZone
        return sdf.format(Date(epochMillis))
    }

    /**
     * 選手の表示ラベル（氏名＋背番号）を生成する。
     */
    fun formatPlayerLabel(name: String, uniformNumber: Int): String {
        val cleanName = name.trim().ifEmpty { "名称未設定の選手" }
        return if (uniformNumber >= 0) "$cleanName（背番号 $uniformNumber）" else cleanName
    }

    /**
     * 指導者の表示ラベル（氏名＋役職）を生成する。
     */
    fun formatCoachLabel(name: String, role: String): String {
        val cleanName = name.trim().ifEmpty { "名称未設定の指導者" }
        val cleanRole = role.trim()
        return if (cleanRole.isNotEmpty()) "$cleanName（$cleanRole）" else cleanName
    }

    /**
     * 試合履歴の削除確認文言を生成する（日付＋対戦カード）。
     */
    fun forGame(
        date: String,
        visitorTeamName: String?,
        homeTeamName: String?
    ): DeleteConfirmContent {
        val formattedDate = formatDate(date)
        val visitor = visitorTeamName?.trim().orEmpty()
        val home = homeTeamName?.trim().orEmpty()
        val matchup = when {
            visitor.isNotEmpty() && home.isNotEmpty() -> "$visitor vs $home"
            visitor.isNotEmpty() -> "vs $visitor"
            home.isNotEmpty() -> "vs $home"
            else -> ""
        }
        val subject = listOf(formattedDate, matchup)
            .filter { it.isNotEmpty() }
            .joinToString(" ")
        val question = if (subject.isNotEmpty()) {
            "「$subject」の試合履歴を削除しますか？"
        } else {
            "この試合履歴を削除しますか？"
        }
        return DeleteConfirmContent(
            title = "試合履歴の削除",
            message = "$question\n削除したデータは復元できません。"
        )
    }

    /**
     * 簡易試合登録・CSV取り込み成績データの削除確認文言を生成する。
     */
    fun forManualGame(
        date: String,
        memo: String,
        sourceLabel: String?
    ): DeleteConfirmContent {
        val formattedDate = formatDate(date)
        val label = memo.trim().ifEmpty {
            if (sourceLabel == "csv_import") "CSV取り込み" else "簡易試合登録"
        }
        val subject = listOf(formattedDate, label)
            .filter { it.isNotEmpty() }
            .joinToString(" ")
        return DeleteConfirmContent(
            title = "成績データの削除",
            message = "「$subject」を削除しますか？\n削除すると成績集計から除外されます。"
        )
    }

    /**
     * 審判モードの試合カウント履歴の削除確認文言を生成する。
     */
    fun forUmpireHistory(
        dateText: String,
        title: String,
        visitorTeamName: String,
        homeTeamName: String
    ): DeleteConfirmContent {
        val formattedDate = formatDate(dateText)
        val cleanTitle = title.trim()
        val visitor = visitorTeamName.trim()
        val home = homeTeamName.trim()
        val label = when {
            cleanTitle.isNotEmpty() -> cleanTitle
            visitor.isNotEmpty() && home.isNotEmpty() -> "$visitor vs $home"
            visitor.isNotEmpty() -> visitor
            home.isNotEmpty() -> home
            else -> ""
        }
        val question = when {
            formattedDate.isNotEmpty() && label.isNotEmpty() ->
                "「$formattedDate $label」を削除しますか？"
            formattedDate.isNotEmpty() ->
                "「$formattedDate」の試合履歴を削除しますか？"
            label.isNotEmpty() ->
                "「$label」を削除しますか？"
            else ->
                "この試合履歴を削除しますか？"
        }
        return DeleteConfirmContent(
            title = "試合カウント履歴の削除",
            message = "$question\n削除したデータは復元できません。"
        )
    }

    /**
     * 出欠レコードの削除確認文言を生成する（日付＋タイトル/イベント名）。
     */
    fun forAttendanceRecord(
        date: String,
        title: String
    ): DeleteConfirmContent {
        val formattedDate = formatDate(date)
        val cleanTitle = title.trim()
        val question = when {
            formattedDate.isNotEmpty() && cleanTitle.isNotEmpty() ->
                "「$formattedDate $cleanTitle」を削除しますか？"
            formattedDate.isNotEmpty() ->
                "「$formattedDate」の出欠レコードを削除しますか？"
            cleanTitle.isNotEmpty() ->
                "「$cleanTitle」を削除しますか？"
            else ->
                "この出欠レコードを削除しますか？"
        }
        return DeleteConfirmContent(
            title = "出欠レコードの削除",
            message = "$question\nこの操作は取り消せません。"
        )
    }

    /**
     * 配車プランの削除確認文言を生成する（日付＋プラン名/行き先）。
     */
    fun forDispatchPlan(
        date: String,
        title: String,
        destination: String = ""
    ): DeleteConfirmContent {
        val formattedDate = formatDate(date)
        val cleanName = title.trim().ifEmpty { destination.trim() }
        val question = when {
            formattedDate.isNotEmpty() && cleanName.isNotEmpty() ->
                "「$formattedDate $cleanName」を削除しますか？"
            formattedDate.isNotEmpty() ->
                "「$formattedDate」の配車プランを削除しますか？"
            cleanName.isNotEmpty() ->
                "「$cleanName」を削除しますか？"
            else ->
                "この配車プランを削除しますか？"
        }
        return DeleteConfirmContent(
            title = "配車プランの削除",
            message = "$question\nこの操作は取り消せません。"
        )
    }

    /**
     * 車両マスタの削除確認文言を生成する（車両名）。
     */
    fun forVehicle(vehicleName: String): DeleteConfirmContent {
        val cleanName = vehicleName.trim()
        val question = if (cleanName.isNotEmpty()) {
            "「$cleanName」を車両マスタから削除しますか？"
        } else {
            "この車両を車両マスタから削除しますか？"
        }
        return DeleteConfirmContent(
            title = "車両の削除",
            message = "$question\n作成済みの配車プランの記録は残ります。"
        )
    }

    /**
     * 練習計画の削除確認文言を生成する（日付＋計画名）。
     */
    fun forPracticePlan(
        date: String,
        title: String
    ): DeleteConfirmContent {
        val formattedDate = formatDate(date)
        val cleanTitle = title.trim()
        val question = when {
            formattedDate.isNotEmpty() && cleanTitle.isNotEmpty() ->
                "「$formattedDate $cleanTitle」を削除しますか？"
            formattedDate.isNotEmpty() ->
                "「$formattedDate」の練習計画を削除しますか？"
            cleanTitle.isNotEmpty() ->
                "「$cleanTitle」を削除しますか？"
            else ->
                "この練習計画を削除しますか？"
        }
        return DeleteConfirmContent(
            title = "練習計画の削除",
            message = "$question\n削除したデータは復元できません。"
        )
    }

    /**
     * 練習ドリルノートの削除確認文言を生成する（ドリル名）。
     */
    fun forDrillNote(title: String): DeleteConfirmContent {
        val cleanTitle = title.trim()
        val question = if (cleanTitle.isNotEmpty()) {
            "「$cleanTitle」を削除しますか？"
        } else {
            "この練習ドリルノートを削除しますか？"
        }
        return DeleteConfirmContent(
            title = "練習ドリルノートの削除",
            message = "$question\nこの操作は取り消せません。"
        )
    }

    /**
     * スタメンプランの削除確認文言を生成する（日付＋プラン名）。
     */
    fun forLineupPlan(
        date: String,
        title: String
    ): DeleteConfirmContent {
        val formattedDate = formatDate(date)
        val cleanTitle = title.trim()
        val question = when {
            formattedDate.isNotEmpty() && cleanTitle.isNotEmpty() ->
                "「$formattedDate $cleanTitle」を削除しますか？"
            formattedDate.isNotEmpty() ->
                "「$formattedDate」のスタメンプランを削除しますか？"
            cleanTitle.isNotEmpty() ->
                "「$cleanTitle」を削除しますか？"
            else ->
                "このスタメンプランを削除しますか？"
        }
        return DeleteConfirmContent(
            title = "スタメンプランの削除",
            message = "$question\nスタメンデータも一緒に削除されます。"
        )
    }

    /**
     * 相手チームの削除確認文言を生成する（チーム名）。
     */
    fun forOpponentTeam(teamName: String): DeleteConfirmContent {
        val cleanName = teamName.trim()
        val question = if (cleanName.isNotEmpty()) {
            "「$cleanName」を相手チーム一覧から削除しますか？"
        } else {
            "この相手チームを一覧から削除しますか？"
        }
        return DeleteConfirmContent(
            title = "相手チームの削除",
            message = "$question\n過去の試合記録のチーム表示に影響する場合があります。"
        )
    }

    /**
     * 年度別名簿の削除確認文言を生成する（年度名）。
     */
    fun forSeason(seasonName: String): DeleteConfirmContent {
        val cleanName = seasonName.trim()
        val question = if (cleanName.isNotEmpty()) {
            "「$cleanName」の年度別名簿を削除しますか？"
        } else {
            "この年度別名簿を削除しますか？"
        }
        return DeleteConfirmContent(
            title = "年度別名簿の削除",
            message = "$question\n選手・指導者本体や過去の試合記録は残ります。"
        )
    }

    /**
     * 部門の削除確認文言を生成する（部門名）。
     */
    fun forDivision(divisionName: String): DeleteConfirmContent {
        val cleanName = divisionName.trim()
        val question = if (cleanName.isNotEmpty()) {
            "「$cleanName」を削除しますか？"
        } else {
            "この部門を削除しますか？"
        }
        return DeleteConfirmContent(
            title = "部門の削除",
            message = "$question\n選手・試合・練習データ自体は消えず、この部門タグのみ解除されます。"
        )
    }

    /**
     * 選手管理画面での通常削除確認文言を生成する（氏名＋背番号）。
     */
    fun forPlayer(
        name: String,
        uniformNumber: Int
    ): DeleteConfirmContent {
        val label = formatPlayerLabel(name, uniformNumber)
        return DeleteConfirmContent(
            title = "選手の削除",
            message = "「$label」を削除しますか？\nこの操作は取り消せません。"
        )
    }

    /**
     * チーム管理画面での選手除外・削除確認文言を生成する（氏名＋背番号＋年度）。
     */
    fun forPlayerSeasonRemove(
        name: String,
        uniformNumber: Int,
        seasonName: String?,
        isActiveInSeason: Boolean
    ): DeleteConfirmContent {
        val label = formatPlayerLabel(name, uniformNumber)
        val cleanSeason = seasonName?.trim().orEmpty()
        return if (cleanSeason.isNotEmpty() && isActiveInSeason) {
            DeleteConfirmContent(
                title = "選手の除外・削除",
                message = "「$label」を「$cleanSeason」から外しますか？\nこの年度の名簿では移行済扱いになり、他年度の名簿や過去の試合成績はそのまま残ります。",
                confirmLabel = "${cleanSeason}から外す"
            )
        } else {
            DeleteConfirmContent(
                title = "選手の除外・削除",
                message = "「$label」の選手データを完全に削除すると、すべての年度の名簿から消去されます。",
                confirmLabel = "完全削除へ"
            )
        }
    }

    /**
     * チーム管理画面での選手完全削除確認文言を生成する（氏名＋背番号）。
     */
    fun forPlayerPermanentDelete(
        name: String,
        uniformNumber: Int
    ): DeleteConfirmContent {
        val label = formatPlayerLabel(name, uniformNumber)
        return DeleteConfirmContent(
            title = "選手の完全削除",
            message = "「$label」の選手データ本体を削除しますか？\nすべての年度の名簿から消去され、過去試合の表示にも影響します。",
            confirmLabel = "完全に削除"
        )
    }

    /**
     * チーム管理画面での指導者除外・削除確認文言を生成する（氏名＋役職＋年度）。
     */
    fun forCoachSeasonRemove(
        name: String,
        role: String,
        seasonName: String?,
        isActiveInSeason: Boolean
    ): DeleteConfirmContent {
        val label = formatCoachLabel(name, role)
        val cleanSeason = seasonName?.trim().orEmpty()
        return if (cleanSeason.isNotEmpty() && isActiveInSeason) {
            DeleteConfirmContent(
                title = "指導者の除外・削除",
                message = "「$label」を「$cleanSeason」から外しますか？\nこの年度では移行済・不在扱いになり、他年度の名簿はそのまま残ります。",
                confirmLabel = "${cleanSeason}から外す"
            )
        } else {
            DeleteConfirmContent(
                title = "指導者の除外・削除",
                message = "「$label」の指導者データを完全に削除すると、すべての年度の名簿から消去されます。",
                confirmLabel = "完全削除へ"
            )
        }
    }

    /**
     * チーム管理画面での指導者完全削除確認文言を生成する（氏名＋役職）。
     */
    fun forCoachPermanentDelete(
        name: String,
        role: String
    ): DeleteConfirmContent {
        val label = formatCoachLabel(name, role)
        return DeleteConfirmContent(
            title = "指導者の完全削除",
            message = "「$label」の指導者データ本体を削除しますか？\nすべての年度の名簿から消去されます。",
            confirmLabel = "完全に削除"
        )
    }

    /**
     * カスタム指標の削除確認文言を生成する（指標名）。
     */
    fun forCustomMetric(metricName: String): DeleteConfirmContent {
        val cleanName = metricName.trim()
        val question = if (cleanName.isNotEmpty()) {
            "「$cleanName」を削除しますか？"
        } else {
            "このカスタム指標を削除しますか？"
        }
        return DeleteConfirmContent(
            title = "カスタム指標の削除",
            message = "$question\nこの操作は取り消せません。"
        )
    }
}
