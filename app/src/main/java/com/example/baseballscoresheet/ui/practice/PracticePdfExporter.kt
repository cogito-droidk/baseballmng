package com.example.baseballscoresheet.ui.practice

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.baseballscoresheet.ui.components.AppToast
import androidx.core.content.FileProvider
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticeItem
import com.example.baseballscoresheet.data.PracticeItemType
import com.example.baseballscoresheet.data.PracticePlan
import com.example.baseballscoresheet.ui.share.ShareFileHelper
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object PracticePdfExporter {

    internal fun resolveGroupLabel(groupIdx: Int, explicitName: String? = null): String {
        if (!explicitName.isNullOrBlank()) return explicitName.trim()
        var n = groupIdx
        val sb = StringBuilder()
        while (n >= 0) {
            sb.append(('A'.code + (n % 26)).toChar())
            n = (n / 26) - 1
        }
        return "${sb.reverse()}班"
    }

    /**
     * 美しいHTMLドキュメントを生成
     */
    fun generateHtml(
        plan: PracticePlan,
        teamName: String,
        allPlayers: List<Player>,
        includeBreaks: Boolean = true
    ): String {
        val nowStr = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.JAPAN).format(Calendar.getInstance().time)

        // タイムテーブル計算
        var startCal = parseTimeToCalendar(plan.startTime)
        val rawStartTimes = mutableListOf<String>()
        val rawItems = plan.items.map { item ->
            val duration = calculatePracticeItemDurationMinutes(item)
            val startStr = formatCalTime(startCal)
            rawStartTimes.add(startStr)
            val endCal = (startCal.clone() as Calendar).apply { add(Calendar.MINUTE, duration) }
            val timeRange = "$startStr 〜 ${formatCalTime(endCal)} (${duration}分)"
            startCal = endCal
            Triple(item, timeRange, duration)
        }
        val periods = classifyPracticePeriods(plan.items, rawStartTimes)
        val calculatedItems = rawItems.mapIndexed { idx, triple ->
            triple to periods.getOrElse(idx) { PracticeSessionPeriod.MORNING }
        }.let { list ->
            if (includeBreaks) list else list.filter { !isBreakCategory(it.first.first.category) }
        }

        val rowsHtml = StringBuilder()
        var lastPeriod: PracticeSessionPeriod? = null
        calculatedItems.forEachIndexed { index, (triple, period) ->
            val (item, timeRange, duration) = triple
            if (period != PracticeSessionPeriod.LUNCH && period != lastPeriod) {
                val (pLabel, pBg, pFg) = if (period == PracticeSessionPeriod.MORNING) {
                    Triple("☀️ 午前の部", "#e0f2fe", "#0369a1")
                } else {
                    Triple("🌤️ 午後の部", "#ffedd5", "#c2410c")
                }
                rowsHtml.append("""
                    <tr style="background-color: $pBg;">
                        <td colspan="5" style="padding: 4px 8px; font-weight: bold; color: $pFg; font-size: 11px;">$pLabel</td>
                    </tr>
                """.trimIndent())
            }
            lastPeriod = period
            val isRotation = item.type == PracticeItemType.ROTATION
            val rowClass = if (index % 2 == 1) "even" else "odd"

            val parsedCategories = parsePracticeCategories(item.category).ifEmpty {
                listOf(if (isRotation) "ローテ" else "全体")
            }
            val categoryBadgesHtml = parsedCategories.joinToString("") { cat ->
                val badgeClass = when (cat) {
                    "守備" -> "badge-defense"
                    "攻撃" -> "badge-offense"
                    "走塁" -> "badge-running"
                    "パート" -> "badge-part"
                    "試合" -> "badge-game"
                    "休憩" -> "badge-rest"
                    else -> "badge-general"
                }
                """<span class="badge $badgeClass">${escapeHtml(cat)}</span>"""
            }

            val coachDisplay = if (isRotation) {
                "${item.stations.size}箇所ローテ"
            } else if (item.coachName.isNotBlank()) {
                val coachAtt = plan.coachAttendances[item.coachName]?.let { " [$it]" }.orEmpty()
                "${item.coachName}$coachAtt"
            } else if (item.type == PracticeItemType.TWO_TEAM && item.stations.isNotEmpty()) {
                val subCoaches = item.stations
                    .flatMap { it.getEffectiveCoachNames() }
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                if (subCoaches.isNotEmpty()) {
                    subCoaches.joinToString("・") { name ->
                        val att = plan.coachAttendances[name]?.let { " [$it]" }.orEmpty()
                        "$name$att"
                    }
                } else {
                    "-"
                }
            } else {
                "-"
            }

            rowsHtml.append("""
                <tr class="$rowClass">
                    <td class="time-col"><b>$timeRange</b></td>
                    <td class="title-col">
                        $categoryBadgesHtml
                        ${if (isRotation) "<b>🔄 " else "<b>"}${escapeHtml(item.title)}</b>
                    </td>
                    <td class="coach-col">${escapeHtml(coachDisplay)}</td>
                    <td class="location-col">${escapeHtml(item.location.ifBlank { "-" })}</td>
                    <td class="notes-col">${escapeHtml(item.notes.ifBlank { "-" })}</td>
                </tr>
            """.trimIndent())

            if ((isRotation || item.type == PracticeItemType.TWO_TEAM) && item.stations.isNotEmpty()) {
                val subTableHtml = StringBuilder()
                val restNotice = if (item.restBetweenRoundsMinutes > 0) " + 各回給水${item.restBetweenRoundsMinutes}分" else ""
                val headerTitle = if (item.type == PracticeItemType.TWO_TEAM) {
                    "<b>👥 2班(チーム)分け構成</b> (${item.durationMinutes}分)"
                } else {
                    "<b>🔄 ローテーションステーション ＆ 班配置</b> (1セット ${item.durationMinutes}分$restNotice × ${item.rounds}周 ＝ 計${duration}分)"
                }
                subTableHtml.append("""
                    <div class="rotation-box">
                        <div class="rot-header">
                            $headerTitle
                        </div>
                        <table class="rot-table">
                            <thead>
                                <tr>
                                    <th style="width: 55px; text-align: center;">位置</th>
                                    <th style="width: 75px; text-align: center;">班名</th>
                                    <th style="width: 150px;">練習メニュー</th>
                                    <th style="width: 110px;">担当コーチ</th>
                                    <th>所属メンバー</th>
                                </tr>
                            </thead>
                            <tbody>
                """.trimIndent())

                val pairCount = maxOf(item.stations.size, item.groups.size)
                for (pIdx in 0 until pairCount) {
                    val st = item.stations.getOrNull(pIdx)
                    val grp = item.groups.getOrNull(pIdx)
                    val groupName = resolveGroupLabel(pIdx, grp?.groupName)
                    val stTitle = st?.title ?: "ST${pIdx + 1}"
                    val stLocation = st?.location.orEmpty()
                    val stDescription = st?.description.orEmpty()
                    val stLocHtml = if (stLocation.isNotBlank()) "<br><small style='color:#64748b;'>📍${escapeHtml(stLocation)}</small>" else ""
                    val stDescHtml = if (stDescription.isNotBlank()) "<br><small style='color:#475569;'>${escapeHtml(stDescription)}</small>" else ""
                    val cNames = st?.getEffectiveCoachNames() ?: emptyList()
                    val stCoach = if (cNames.isEmpty()) {
                        "-"
                    } else {
                        cNames.joinToString(", ") { cName ->
                            val att = if (plan.coachAttendances.containsKey(cName)) " [${plan.coachAttendances[cName]}]" else ""
                            "$cName$att"
                        }
                    }

                    val sortedGroupPlayers = (grp?.playerIds?.mapNotNull { pId ->
                        allPlayers.find { it.id == pId }
                    } ?: emptyList()).sortedByGradeAndNumber()
                    val regularPlayerStrings = sortedGroupPlayers.map { p ->
                        val gradeHtml = if (p.grade.isNotBlank()) {
                            val short = extractGradeBadgeText(p.grade)
                            val bgHex = when (short) {
                                "6" -> "#7c3aed"
                                "5" -> "#ea580c"
                                "4" -> "#16a34a"
                                "3" -> "#2563eb"
                                "2" -> "#0891b2"
                                "1" -> "#db2777"
                                else -> "#475569"
                            }
                            "<span style=\"display:inline-block;width:13px;height:13px;line-height:13px;text-align:center;border-radius:50%;background:$bgHex;color:#fff;font-size:8.5px;font-weight:bold;margin-right:2px;\">${escapeHtml(short)}</span>"
                        } else ""
                        val attStr = plan.playerAttendances[p.id]?.let { " [$it]" } ?: ""
                        "$gradeHtml${escapeHtml(p.name)}${escapeHtml(attStr)}"
                    }
                    val guestBadgesHtml = grp?.customPlayerNames?.filter { it.isNotBlank() }?.map {
                        "<span style=\"display:inline-block;padding:1px 5px;background:#fef3c7;border:1px solid #f59e0b;border-radius:4px;color:#92400e;font-weight:bold;font-size:9px;margin-right:3px;\">🌟体験: ${escapeHtml(it)}</span>"
                    } ?: emptyList()
                    val totalGroupCount = regularPlayerStrings.size + guestBadgesHtml.size
                    val memberText = when {
                        totalGroupCount == 0 -> "未設定"
                        regularPlayerStrings.isEmpty() -> guestBadgesHtml.joinToString(" ")
                        guestBadgesHtml.isEmpty() -> regularPlayerStrings.joinToString(", ")
                        else -> regularPlayerStrings.joinToString(", ") + "<div style=\"margin-top:3px;\">" + guestBadgesHtml.joinToString(" ") + "</div>"
                    }

                    val tagLabel = if (item.type == PracticeItemType.TWO_TEAM) "チーム${pIdx + 1}" else "ST${pIdx + 1}"
                    subTableHtml.append("""
                                <tr>
                                    <td style="text-align: center;"><span class="st-tag">$tagLabel</span></td>
                                    <td style="text-align: center;"><b>${escapeHtml(groupName)}</b> <small>(${totalGroupCount}名)</small></td>
                                    <td><b>${escapeHtml(stTitle)}</b>$stLocHtml$stDescHtml</td>
                                    <td><span class="text-coach">${escapeHtml(stCoach)}</span></td>
                                    <td class="members-cell">$memberText</td>
                                </tr>
                    """.trimIndent())
                }

                subTableHtml.append("""
                            </tbody>
                        </table>
                    </div>
                """.trimIndent())

                rowsHtml.append("""
                    <tr class="$rowClass">
                        <td colspan="5" class="rotation-container">$subTableHtml</td>
                    </tr>
                """.trimIndent())
            }
        }

        val coachesSummaryHtml = if (plan.participatingCoachNames.isEmpty()) "未設定" else plan.participatingCoachNames.joinToString(", ") { cName ->
            val note = plan.coachAttendances[cName]
            if (!note.isNullOrBlank()) "$cName[$note]" else cName
        }

        val regularParticipatingIds = filterRegularParticipatingPlayerIds(plan.participatingPlayerIds, allPlayers)
        val regularIdSet = regularParticipatingIds.toSet()
        val playerAttList = plan.playerAttendances.filter { it.value.isNotBlank() && it.key in regularIdSet }
        val playerAttSummaryHtml = if (playerAttList.isNotEmpty()) {
            " (" + playerAttList.mapNotNull { (pId, note) ->
                allPlayers.find { it.id == pId }?.let { "${it.name}[$note]" }
            }.joinToString(", ") + ")"
        } else ""
        val trialSummary = buildTrialAndPreEnrolledSummary(
            participatingPlayerIds = plan.participatingPlayerIds,
            allPlayers = allPlayers,
            guestPlayerNames = plan.guestPlayerNames,
            playerAttendances = plan.playerAttendances
        )
        val guestBannerHtml = if (trialSummary != null) {
            """<div style="margin-top:6px;padding:6px 10px;background:#fef3c7;border:1px solid #f59e0b;border-radius:6px;color:#92400e;font-weight:bold;font-size:12px;">${escapeHtml(trialSummary.toBannerText(includeEmoji = true))}</div>"""
        } else ""

        return """
<!DOCTYPE html>
<html lang="ja">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>【${escapeHtml(teamName)}】練習計画表 (${escapeHtml(plan.date)})</title>
<style>
    @page {
        size: A4 portrait;
        margin: 10mm;
    }
    * {
        box-sizing: border-box;
    }
    body {
        font-family: -apple-system, BlinkMacSystemFont, "Hiragino Kaku Gothic ProN", "Yu Gothic", Meiryo, sans-serif;
        color: #1f2937;
        background-color: #f3f4f6;
        margin: 0;
        padding: 12px;
        line-height: 1.45;
    }
    .container {
        max-width: 840px;
        margin: 0 auto;
        background: #fff;
        padding: 20px;
        border-radius: 12px;
        box-shadow: 0 4px 12px rgba(0,0,0,0.06);
    }
    .header {
        display: flex;
        justify-content: space-between;
        align-items: baseline;
        border-bottom: 3px solid #1e3a8a;
        padding-bottom: 8px;
        margin-bottom: 16px;
    }
    .team-title {
        font-size: 22px;
        font-weight: bold;
        color: #1e3a8a;
    }
    .created-date {
        font-size: 11px;
        color: #6b7280;
    }
    .plan-card {
        background: #eff6ff;
        border: 1px solid #bfdbfe;
        border-radius: 8px;
        padding: 14px 16px;
        margin-bottom: 16px;
    }
    .plan-title {
        font-size: 19px;
        font-weight: bold;
        color: #1e3a8a;
        margin-bottom: 8px;
    }
    .meta-grid {
        display: grid;
        grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
        gap: 8px 16px;
        font-size: 13.5px;
    }
    .meta-item {
        color: #374151;
    }
    .meta-item b {
        color: #111827;
    }
    .notes-box {
        margin-top: 10px;
        padding-top: 8px;
        border-top: 1px dashed #bfdbfe;
        font-size: 12.5px;
        color: #4b5563;
    }
    table.schedule-table {
        width: 100%;
        border-collapse: collapse;
        margin-bottom: 16px;
        font-size: 13px;
    }
    table.schedule-table th {
        background: #1e3a8a;
        color: #fff;
        padding: 9px 12px;
        text-align: left;
        font-weight: bold;
    }
    table.schedule-table td {
        padding: 10px 12px;
        border-bottom: 1px solid #e5e7eb;
        vertical-align: top;
    }
    table.schedule-table tr.even {
        background: #f9fafb;
    }
    .badge {
        display: inline-block;
        padding: 3px 8px;
        border-radius: 4px;
        font-size: 11px;
        font-weight: bold;
        margin-right: 6px;
    }
    .badge-defense { background: #dbeafe; color: #1e40af; }
    .badge-offense { background: #fee2e2; color: #991b1b; }
    .badge-running { background: #dcfce7; color: #166534; }
    .badge-defense-running { background: #ede9fe; color: #6b21a8; }
    .badge-part { background: #e0e7ff; color: #3730a3; }
    .badge-game { background: #fef3c7; color: #92400e; }
    .badge-rest { background: #f1f5f9; color: #475569; }
    .badge-general { background: #f3f4f6; color: #374151; }
    .rotation-container {
        background: #fffbeb !important;
        padding: 0 !important;
    }
    .rotation-box {
        padding: 12px 14px;
        background: #fefce8;
        border: 1px solid #fef08a;
        border-radius: 6px;
        margin: 4px 0 8px 0;
    }
    .rot-header {
        font-size: 12.5px;
        color: #92400e;
        margin-bottom: 8px;
    }
    table.rot-table {
        width: 100%;
        border-collapse: collapse;
        background: #fff;
        font-size: 12px;
    }
    table.rot-table th {
        background: #fef9c3;
        color: #854d0e;
        padding: 6px 8px;
        font-size: 11px;
        border-bottom: 1px solid #fde047;
    }
    table.rot-table td {
        padding: 6px 8px;
        border-bottom: 1px solid #fef08a;
    }
    .st-tag {
        display: inline-block;
        background: #1e3a8a;
        color: #fff;
        padding: 2px 7px;
        border-radius: 4px;
        font-size: 10.5px;
        font-weight: bold;
    }
    .text-coach {
        color: #2563eb;
        font-size: 11.5px;
        font-weight: bold;
    }
    .members-cell {
        color: #374151;
        font-size: 12px;
        line-height: 1.35;
    }
    .footer {
        text-align: center;
        font-size: 11px;
        color: #9ca3af;
        margin-top: 20px;
        border-top: 1px solid #e5e7eb;
        padding-top: 10px;
    }

    /* 📱 スマホ表示最適化 (画面幅640px以下) */
    @media screen and (max-width: 640px) {
        body {
            padding: 6px;
        }
        .container {
            padding: 14px;
            border-radius: 8px;
        }
        .team-title {
            font-size: 18px;
        }
        .plan-title {
            font-size: 17px;
        }
        .meta-grid {
            grid-template-columns: 1fr;
            gap: 4px;
            font-size: 12.5px;
        }
        table.schedule-table, table.schedule-table tbody, table.schedule-table tr {
            display: block;
            width: 100%;
        }
        table.schedule-table thead {
            display: none;
        }
        table.schedule-table tr {
            margin-bottom: 12px;
            background: #fff;
            border: 1px solid #e5e7eb;
            border-radius: 8px;
            padding: 10px;
            box-shadow: 0 1px 3px rgba(0,0,0,0.05);
        }
        table.schedule-table tr.even {
            background: #fafafa;
        }
        table.schedule-table td {
            display: block;
            padding: 2px 0;
            border: none;
            width: 100% !important;
        }
        .time-col {
            font-size: 12.5px;
            color: #1e40af;
            font-weight: bold;
            margin-bottom: 3px;
        }
        .title-col {
            font-size: 16px !important;
            font-weight: bold;
            color: #111827;
            margin-bottom: 4px;
            line-height: 1.35;
        }
        .coach-col::before {
            content: "👤 担当: ";
            font-weight: bold;
            color: #4b5563;
        }
        .location-col::before {
            content: "📍 場所: ";
            font-weight: bold;
            color: #4b5563;
        }
        .notes-col::before {
            content: "📝 内容: ";
            font-weight: bold;
            color: #4b5563;
        }
        .coach-col, .location-col, .notes-col {
            font-size: 12px;
            margin-top: 2px;
        }
        .rotation-container {
            margin-top: 6px;
            padding: 8px !important;
            border-radius: 6px;
        }
        .rotation-box {
            padding: 8px;
        }
    }

    @media print {
        body {
            background: transparent;
            padding: 0;
        }
        .container {
            box-shadow: none;
            padding: 0;
            max-width: 100%;
        }
    }
</style>
</head>
<body>
<div class="container">
    <div class="header">
        <div class="team-title">⚾ 【${escapeHtml(teamName)}】 練習計画表</div>
        <div class="created-date">作成日: $nowStr</div>
    </div>

    <div class="plan-card">
        <div class="plan-title">${escapeHtml(plan.date)}  ${escapeHtml(plan.title)}</div>
        <div class="meta-grid">
            <div class="meta-item"><b>⏰ 時間:</b> ${escapeHtml(plan.startTime)} 〜 ${escapeHtml(plan.endTime)}</div>
            <div class="meta-item"><b>📍 場所:</b> ${escapeHtml(plan.location.ifBlank { "グラウンド" })}</div>
            <div class="meta-item"><b>👤 参加指導者:</b> ${escapeHtml(coachesSummaryHtml)}</div>
            <div class="meta-item"><b>👥 参加選手:</b> ${regularParticipatingIds.size}名${escapeHtml(playerAttSummaryHtml)}</div>
        </div>
        $guestBannerHtml
        ${if (plan.notes.isNotBlank()) "<div class=\"notes-box\"><b>📝 連絡・注意事項:</b> " + escapeHtml(plan.notes) + "</div>" else ""}
    </div>

    <table class="schedule-table">
        <thead>
            <tr>
                <th class="time-col">時間</th>
                <th class="title-col">練習メニュー</th>
                <th class="coach-col">担当</th>
                <th class="location-col">場所</th>
                <th class="notes-col">備考・内容</th>
            </tr>
        </thead>
        <tbody>
            $rowsHtml
        </tbody>
    </table>

    <div class="footer">
        ※ グラウンド状況や天候、進行度合いにより、メニューおよび時間を柔軟に変更する場合があります。
    </div>
</div>
</body>
</html>
        """.trimIndent()
    }

    /**
     * LINEやメール連絡用のプレーンテキストを生成
     */
    fun generatePlainText(
        plan: PracticePlan,
        teamName: String,
        allPlayers: List<Player>,
        includeBreaks: Boolean = true
    ): String {
        val sb = StringBuilder()
        sb.appendLine("【${teamName} 練習計画】")
        sb.appendLine("📅 日程: ${plan.date}")
        sb.appendLine("📌 練習: ${plan.title}")
        sb.appendLine("⏰ 時間: ${plan.startTime} 〜 ${plan.endTime}")
        sb.appendLine("📍 場所: ${plan.location.ifBlank { "グラウンド" }}")
        if (plan.participatingCoachNames.isNotEmpty()) {
            val coachesStr = plan.participatingCoachNames.joinToString(", ") { cName ->
                val note = plan.coachAttendances[cName]
                if (!note.isNullOrBlank()) "$cName[$note]" else cName
            }
            sb.appendLine("👤 指導者: $coachesStr")
        }
        val regularParticipatingIds = filterRegularParticipatingPlayerIds(plan.participatingPlayerIds, allPlayers)
        val regularIdSet = regularParticipatingIds.toSet()
        val attPlayers = plan.playerAttendances.filter { it.value.isNotBlank() && it.key in regularIdSet }
        if (attPlayers.isNotEmpty()) {
            val pNotes = attPlayers.mapNotNull { (pId, note) ->
                allPlayers.find { it.id == pId }?.let { "${it.name}[$note]" }
            }.joinToString(", ")
            sb.appendLine("👥 参加選手: ${regularParticipatingIds.size}名 (時間指定: $pNotes)")
        } else {
            sb.appendLine("👥 参加選手: ${regularParticipatingIds.size}名")
        }
        val trialTextSummary = buildTrialAndPreEnrolledSummary(
            participatingPlayerIds = plan.participatingPlayerIds,
            allPlayers = allPlayers,
            guestPlayerNames = plan.guestPlayerNames,
            playerAttendances = plan.playerAttendances
        )
        if (trialTextSummary != null) {
            sb.appendLine(trialTextSummary.toBannerText(includeEmoji = true))
        }

        if (plan.notes.isNotBlank()) {
            sb.appendLine("📝 連絡: ${plan.notes}")
        }
        sb.appendLine()
        sb.appendLine("▼ タイムスケジュール")

        var startCal = parseTimeToCalendar(plan.startTime)
        val rawStartTimes = mutableListOf<String>()
        val rawTimeRanges = plan.items.map { item ->
            val duration = calculatePracticeItemDurationMinutes(item)
            val startStr = formatCalTime(startCal)
            rawStartTimes.add(startStr)
            val endCal = (startCal.clone() as Calendar).apply { add(Calendar.MINUTE, duration) }
            val timeRange = "$startStr~${formatCalTime(endCal)}"
            startCal = endCal
            Triple(item, timeRange, duration)
        }
        val textPeriods = classifyPracticePeriods(plan.items, rawStartTimes)
        var lastTextPeriod: PracticeSessionPeriod? = null
        var displayIdx = 0
        rawTimeRanges.forEachIndexed { rawIdx, (item, timeRange, duration) ->
            val period = textPeriods.getOrElse(rawIdx) { PracticeSessionPeriod.MORNING }
            if (!includeBreaks && isBreakCategory(item.category)) return@forEachIndexed
            if (period != PracticeSessionPeriod.LUNCH && period != lastTextPeriod) {
                sb.appendLine(if (period == PracticeSessionPeriod.MORNING) "【☀️ 午前の部】" else "【🌤️ 午後の部】")
            }
            lastTextPeriod = period
            displayIdx++
            val idx = displayIdx - 1

            val categoryPrefix = if (item.category.isNotBlank()) "[${item.category}] " else ""

            if (item.type == PracticeItemType.ROTATION) {
                val restNotice = if (item.restBetweenRoundsMinutes > 0) " (各${item.durationMinutes}分+給水${item.restBetweenRoundsMinutes}分×${item.rounds}周)" else " (${item.durationMinutes}分×${item.rounds}周)"
                sb.appendLine("${idx + 1}. $timeRange 🔄 $categoryPrefix${item.title}$restNotice ＝ 計${duration}分")
                val pairCount = maxOf(item.stations.size, item.groups.size)
                for (pIdx in 0 until pairCount) {
                    val st = item.stations.getOrNull(pIdx)
                    val grp = item.groups.getOrNull(pIdx)
                    val groupName = resolveGroupLabel(pIdx, grp?.groupName)
                    val pNames = (grp?.playerIds?.mapNotNull { pId ->
                        allPlayers.find { it.id == pId }
                    } ?: emptyList()).sortedByGradeAndNumber().map { p ->
                        val att = plan.playerAttendances[p.id]?.let { "[$it]" } ?: ""
                        "${p.name}$att"
                    } + (grp?.customPlayerNames?.filter { it.isNotBlank() }?.map { "🌟$it(体験)" } ?: emptyList())
                    val stTitle = st?.title ?: "ST${pIdx + 1}"
                    val stLoc = st?.location.orEmpty()
                    val stDesc = st?.description.orEmpty()
                    val locStr = if (stLoc.isNotBlank()) " 📍$stLoc" else ""
                    val descStr = if (stDesc.isNotBlank()) " ($stDesc)" else ""
                    val cNames = st?.getEffectiveCoachNames() ?: emptyList()
                    val coachStr = if (cNames.isNotEmpty()) {
                        val namesWithAtt = cNames.joinToString(", ") { cName ->
                            val coachAtt = if (plan.coachAttendances.containsKey(cName)) " [${plan.coachAttendances[cName]}]" else ""
                            "$cName$coachAtt"
                        }
                        " / 担当: $namesWithAtt"
                    } else ""
                    sb.appendLine("   ST${pIdx + 1}($stTitle$locStr$descStr$coachStr) 【$groupName】: ${pNames.joinToString(", ")}")
                }
            } else if (item.type == PracticeItemType.TWO_TEAM) {
                sb.appendLine("${idx + 1}. $timeRange 👥 $categoryPrefix${item.title} (${item.durationMinutes}分)")
                val teamCount = maxOf(2, item.groups.size, item.stations.size)
                for (tIdx in 0 until teamCount) {
                    val st = item.stations.getOrNull(tIdx)
                    val grp = item.groups.getOrNull(tIdx)
                    val defaultTeamName = if (tIdx == 0) "Aチーム" else if (tIdx == 1) "Bチーム" else "グループ${tIdx + 1}"
                    val teamName = grp?.groupName?.ifBlank { defaultTeamName } ?: defaultTeamName
                    val pNames = (grp?.playerIds?.mapNotNull { pId ->
                        allPlayers.find { it.id == pId }
                    } ?: emptyList()).sortedByGradeAndNumber().map { p ->
                        val att = plan.playerAttendances[p.id]?.let { "[$it]" } ?: ""
                        "${p.name}$att"
                    } + (grp?.customPlayerNames?.filter { it.isNotBlank() }?.map { "🌟$it(体験)" } ?: emptyList())
                    val cNames = st?.getEffectiveCoachNames() ?: emptyList()
                    val coachStr = if (cNames.isNotEmpty()) {
                        val namesWithAtt = cNames.joinToString(", ") { cName ->
                            val coachAtt = if (plan.coachAttendances.containsKey(cName)) " [${plan.coachAttendances[cName]}]" else ""
                            "$cName$coachAtt"
                        }
                        " / 担当: $namesWithAtt"
                    } else ""
                    sb.appendLine("   【$teamName$coachStr】: ${pNames.joinToString(", ")}")
                }
            } else {
                val coachAtt = if (item.coachName.isNotBlank() && plan.coachAttendances.containsKey(item.coachName)) " [${plan.coachAttendances[item.coachName]}]" else ""
                val detail = listOfNotNull(
                    if (item.coachName.isNotBlank()) "担当: ${item.coachName}$coachAtt" else null,
                    if (item.location.isNotBlank()) item.location else null,
                    if (item.notes.isNotBlank()) item.notes else null
                ).joinToString(" / ")
                val isRest = isBreakCategory(item.category)
                val prefixIcon = if (isRest) "☕ " else ""
                sb.appendLine("${idx + 1}. $timeRange $prefixIcon$categoryPrefix${item.title} (${item.durationMinutes}分) ${if (detail.isNotBlank()) "[$detail]" else ""}")
            }
        }

        return sb.toString().trim()
    }

    /**
     * Android標準のPrintManagerを起動して高品位PDF印刷・保存
     */
    fun printOrSavePdf(
        context: Context,
        plan: PracticePlan,
        teamName: String,
        allPlayers: List<Player>,
        includeBreaks: Boolean = true
    ) {
        val htmlContent = generateHtml(plan, teamName, allPlayers, includeBreaks)
        val activity = context as? Activity ?: return
        if (activity.isFinishing || activity.isDestroyed) return

        activity.runOnUiThread {
            if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
            var createdWebView: WebView? = null
            try {
                val webView = WebView(activity).apply {
                    settings.javaScriptEnabled = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                }
                createdWebView = webView
                var handled = false
                webView.webViewClient = object : WebViewClient() {
                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: android.webkit.RenderProcessGoneDetail?
                    ): Boolean {
                        runCatching { view?.destroy() }
                        AppToast.show("PDF印刷の描画処理が中断しました")
                        return true
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (handled) return
                        handled = true
                        if (activity.isFinishing || activity.isDestroyed) {
                            runCatching { webView.destroy() }
                            return
                        }
                        val printManager = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                        if (printManager == null) {
                            runCatching { webView.destroy() }
                            return
                        }
                        val delegateAdapter = try {
                            webView.createPrintDocumentAdapter("練習計画_${plan.date}")
                        } catch (_: Throwable) {
                            runCatching { webView.destroy() }
                            AppToast.show("PDF印刷の起動に失敗しました")
                            return
                        }
                        val safeAdapter = object : android.print.PrintDocumentAdapter() {
                            override fun onStart() {
                                delegateAdapter.onStart()
                            }

                            override fun onLayout(
                                oldAttributes: PrintAttributes?,
                                newAttributes: PrintAttributes?,
                                cancellationSignal: android.os.CancellationSignal?,
                                callback: LayoutResultCallback?,
                                extras: android.os.Bundle?
                            ) {
                                delegateAdapter.onLayout(oldAttributes, newAttributes, cancellationSignal, callback, extras)
                            }

                            override fun onWrite(
                                pages: Array<out android.print.PageRange>?,
                                destination: android.os.ParcelFileDescriptor?,
                                cancellationSignal: android.os.CancellationSignal?,
                                callback: WriteResultCallback?
                            ) {
                                delegateAdapter.onWrite(pages, destination, cancellationSignal, callback)
                            }

                            override fun onFinish() {
                                try {
                                    delegateAdapter.onFinish()
                                } finally {
                                    webView.post { runCatching { webView.destroy() } }
                                }
                            }
                        }
                        val printAttributes = PrintAttributes.Builder()
                            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                            .setResolution(PrintAttributes.Resolution("id", "print", 300, 300))
                            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                            .build()
                        try {
                            printManager.print(
                                "練習計画_${plan.date}",
                                safeAdapter,
                                printAttributes
                            )
                        } catch (_: Throwable) {
                            runCatching { webView.destroy() }
                            AppToast.show("PDF印刷の起動に失敗しました")
                        }
                    }
                }
                webView.loadDataWithBaseURL(null, htmlContent, "text/html; charset=UTF-8", "UTF-8", null)
            } catch (_: Throwable) {
                runCatching { createdWebView?.destroy() }
                AppToast.show("PDF印刷の起動に失敗しました")
            }
        }
    }

    /**
     * PDFファイルを直接生成して端末に保存し、LINE等に送信
     */
    suspend fun sharePdfFile(
        context: Context,
        plan: PracticePlan,
        teamName: String,
        allPlayers: List<Player>,
        includeBreaks: Boolean = true
    ) {
        val file = try {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                buildPracticePdfFile(context, plan, teamName, allPlayers, includeBreaks)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            if (file == null) {
                AppToast.show("PDF作成・共有に失敗しました")
                return@withContext
            }
            val shared = ShareFileHelper.shareFile(
                context = context,
                file = file,
                mimeType = "application/pdf",
                chooserTitle = "練習計画(PDF)を共有・送信",
                subject = "【練習計画】${plan.date} ${plan.title}",
                text = "${teamName}の練習計画（${plan.date}）です。添付のPDFファイルをご確認ください。",
                clipDataLabel = "PDF"
            )
            if (!shared) {
                AppToast.show("PDF作成・共有に失敗しました")
            }
        }
    }

    private fun buildPracticePdfFile(
        context: Context,
        plan: PracticePlan,
        teamName: String,
        allPlayers: List<Player>,
        includeBreaks: Boolean
    ): File {
        val file = ShareFileHelper.createSharedFile(
            context = context,
            subDir = "practice_pdf",
            rawFileName = "practice_plan_${plan.date.replace("-", "")}",
            extension = "pdf"
        )

        val pdfDoc = android.graphics.pdf.PdfDocument()
        try {
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            var pageNumber = 1
            var page = pdfDoc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
            var canvas = page.canvas

            fun drawPageHeader(pCanvas: android.graphics.Canvas, pageNo: Int): Float {
                pCanvas.drawColor(android.graphics.Color.WHITE)
                paint.color = android.graphics.Color.parseColor("#1E3A8A")
                paint.style = android.graphics.Paint.Style.FILL
                pCanvas.drawRect(24f, 24f, 571f, 54f, paint)
                paint.color = android.graphics.Color.WHITE
                paint.textSize = 15f
                paint.isFakeBoldText = true
                pCanvas.drawText("⚾ 【$teamName】 練習計画表", 36f, 44f, paint)
                paint.textSize = 9f
                paint.isFakeBoldText = false
                val dateLabel = if (pageNo == 1) "作成日: ${plan.date}" else "${plan.date} (${pageNo}ページ)"
                pCanvas.drawText(dateLabel, 470f, 44f, paint)
                return 70f
            }

            fun drawTableHeader(pCanvas: android.graphics.Canvas, y: Float): Float {
                paint.style = android.graphics.Paint.Style.FILL
                paint.color = android.graphics.Color.parseColor("#1E3A8A")
                pCanvas.drawRect(24f, y, 571f, y + 20f, paint)
                paint.color = android.graphics.Color.WHITE
                paint.textSize = 9.5f
                paint.isFakeBoldText = true
                pCanvas.drawText("時間", 30f, y + 14f, paint)
                pCanvas.drawText("練習メニュー", 135f, y + 14f, paint)
                pCanvas.drawText("担当", 350f, y + 14f, paint)
                pCanvas.drawText("場所", 440f, y + 14f, paint)
                return y + 20f
            }

            var currentY = drawPageHeader(canvas, pageNumber)

            // 基本情報ボックス（指導者行・選手行を分離し動的ボックス高さ）
            val coachesText = if (plan.participatingCoachNames.isEmpty()) {
                "未設定"
            } else {
                plan.participatingCoachNames.joinToString(", ") { cName ->
                    val note = plan.coachAttendances[cName]
                    if (!note.isNullOrBlank()) "$cName[$note]" else cName
                }
            }
            val attPlayers = plan.playerAttendances.filter { it.value.isNotBlank() }
            val attSuffix = if (attPlayers.isNotEmpty()) {
                val pStr = attPlayers.mapNotNull { (pId, note) ->
                    allPlayers.find { it.id == pId }?.let { "${it.name}[$note]" }
                }.joinToString(", ")
                " (時間指定: $pStr)"
            } else ""
            val fullCoachesLine = "👤 指導者: $coachesText"
            val regularParticipantIds = plan.participatingPlayerIds.filter { id ->
                val p = allPlayers.find { it.id == id }
                p != null && !p.isTemporary && !p.isPreEnrolled()
            }
            val fullPlayersLine = "👥 参加選手: ${regularParticipantIds.size}名$attSuffix"

            val infoLines = mutableListOf<Triple<String, Int, Boolean>>()
            infoLines.add(Triple("⏰ 時間: ${plan.startTime} 〜 ${plan.endTime}    📍 場所: ${plan.location.ifBlank { "グラウンド" }}", android.graphics.Color.parseColor("#374151"), false))
            infoLines.add(Triple(fullCoachesLine.let { if (it.length > 72) it.take(72) + "…" else it }, android.graphics.Color.parseColor("#374151"), false))
            infoLines.add(Triple(fullPlayersLine.let { if (it.length > 72) it.take(72) + "…" else it }, android.graphics.Color.parseColor("#374151"), false))
            if (plan.guestPlayerNames.isNotEmpty()) {
                val guestLine = "🌟 体験参加 (${plan.guestPlayerNames.size}名): ${plan.guestPlayerNames.joinToString("・")}"
                infoLines.add(Triple(if (guestLine.length > 68) guestLine.take(68) + "…" else guestLine, android.graphics.Color.parseColor("#92400E"), true))
            }
            if (plan.notes.isNotBlank()) {
                val noteShort = if (plan.notes.length > 68) plan.notes.take(68) + "…" else plan.notes
                infoLines.add(Triple("📝 連絡: $noteShort", android.graphics.Color.parseColor("#6B7280"), false))
            }
            val boxHeight = 26f + infoLines.size * 14f + 8f

            paint.color = android.graphics.Color.parseColor("#EFF6FF")
            paint.style = android.graphics.Paint.Style.FILL
            canvas.drawRoundRect(24f, currentY, 571f, currentY + boxHeight, 6f, 6f, paint)
            paint.color = android.graphics.Color.parseColor("#BFDBFE")
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeWidth = 1f
            canvas.drawRoundRect(24f, currentY, 571f, currentY + boxHeight, 6f, 6f, paint)

            paint.style = android.graphics.Paint.Style.FILL
            paint.color = android.graphics.Color.parseColor("#1E3A8A")
            paint.textSize = 13f
            paint.isFakeBoldText = true
            canvas.drawText("${plan.date}  ${plan.title}", 34f, currentY + 18f, paint)

            paint.textSize = 9.5f
            var lineY = currentY + 34f
            infoLines.forEach { (text, col, bold) ->
                paint.color = col
                paint.isFakeBoldText = bold
                canvas.drawText(text, 34f, lineY, paint)
                lineY += 14f
            }
            paint.isFakeBoldText = false
            currentY += boxHeight + 12f

            // スケジュール表ヘッダー
            currentY = drawTableHeader(canvas, currentY)

            fun ensureSpace(neededHeight: Float) {
                if (currentY + neededHeight > 790f) {
                    pdfDoc.finishPage(page)
                    pageNumber++
                    page = pdfDoc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
                    canvas = page.canvas
                    currentY = drawPageHeader(canvas, pageNumber)
                    currentY = drawTableHeader(canvas, currentY)
                }
            }

            // アイテム描画
            var startCal = parseTimeToCalendar(plan.startTime)
            var displayRowIdx = 0
            plan.items.forEach { item ->
                val isRotation = item.type == PracticeItemType.ROTATION
                val duration = calculatePracticeItemDurationMinutes(item)
                val endCal = (startCal.clone() as Calendar).apply { add(Calendar.MINUTE, duration) }
                val timeRange = "${formatCalTime(startCal)}~${formatCalTime(endCal)}"
                startCal = endCal
                if (!includeBreaks && isBreakCategory(item.category)) return@forEach
                ensureSpace(if (isRotation) 40f else 22f)
                val idx = displayRowIdx++

                // 行背景
                if (idx % 2 == 1) {
                    paint.color = android.graphics.Color.parseColor("#F9FAFB")
                    canvas.drawRect(24f, currentY, 571f, currentY + (if (isRotation) 22f else 22f), paint)
                }

                // 罫線
                paint.color = android.graphics.Color.parseColor("#E5E7EB")
                paint.strokeWidth = 0.5f
                paint.style = android.graphics.Paint.Style.STROKE
                canvas.drawLine(24f, currentY, 571f, currentY, paint)
                paint.style = android.graphics.Paint.Style.FILL

                // 時間
                paint.color = android.graphics.Color.parseColor("#1E3A8A")
                paint.textSize = 9f
                paint.isFakeBoldText = true
                canvas.drawText(timeRange, 30f, currentY + 14f, paint)

                // タイトル
                paint.color = android.graphics.Color.parseColor("#111827")
                val catTag = if (item.category.isNotBlank()) "[${item.category}] " else ""
                val restNotice = if (isRotation && item.restBetweenRoundsMinutes > 0) " (各${item.durationMinutes}分+給水${item.restBetweenRoundsMinutes}分×${item.rounds}周)" else " (${duration}分)"
                val titleText = if (isRotation) "🔄 $catTag${item.title}$restNotice" else "$catTag${item.title} (${duration}分)"
                canvas.drawText(titleText, 135f, currentY + 14f, paint)

                // 担当・場所
                paint.color = android.graphics.Color.parseColor("#4B5563")
                paint.isFakeBoldText = false
                val rawItemCoaches = item.coachName
                    .split("・", "、", ",")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .ifEmpty { listOf("-") }
                val coachWithAtt = rawItemCoaches.joinToString("・") { cName ->
                    val att = if (cName != "-" && plan.coachAttendances.containsKey(cName)) " [${plan.coachAttendances[cName]}]" else ""
                    "$cName$att"
                }
                val coachDisplayRaw = if (isRotation) "${item.stations.size}箇所ローテ" else coachWithAtt
                val coachDisplay = if (coachDisplayRaw.length > 14) coachDisplayRaw.take(14) + "…" else coachDisplayRaw
                val locRaw = item.location.ifBlank { "-" }
                val locDisplay = if (locRaw.length > 16) locRaw.take(16) + "…" else locRaw
                canvas.drawText(coachDisplay, 350f, currentY + 14f, paint)
                canvas.drawText(locDisplay, 440f, currentY + 14f, paint)

                currentY += 22f

                // ローテーション詳細（ST-班 相対表）
                if (isRotation && item.stations.isNotEmpty()) {
                    val pairCount = maxOf(item.stations.size, item.groups.size)
                    for (pIdx in 0 until pairCount) {
                        ensureSpace(18f)
                        val st = item.stations.getOrNull(pIdx)
                        val grp = item.groups.getOrNull(pIdx)
                        val groupLabel = resolveGroupLabel(pIdx, grp?.groupName)

                        // 背景
                        paint.color = android.graphics.Color.parseColor("#FFFBEB")
                        canvas.drawRect(30f, currentY, 565f, currentY + 16f, paint)

                        // 枠線
                        paint.color = android.graphics.Color.parseColor("#FDE047")
                        paint.style = android.graphics.Paint.Style.STROKE
                        paint.strokeWidth = 0.5f
                        canvas.drawRect(30f, currentY, 565f, currentY + 16f, paint)
                        paint.style = android.graphics.Paint.Style.FILL

                        // ST & 班名
                        paint.color = android.graphics.Color.parseColor("#1E3A8A")
                        paint.textSize = 8f
                        paint.isFakeBoldText = true
                        canvas.drawText("ST${pIdx + 1} 【$groupLabel】", 36f, currentY + 11f, paint)

                        // メニュー & 担当
                        paint.color = android.graphics.Color.parseColor("#92400E")
                        paint.isFakeBoldText = true
                        val stMenu = st?.title ?: ""
                        val cNames = st?.getEffectiveCoachNames() ?: emptyList()
                        val coachStr = if (cNames.isNotEmpty()) {
                            val namesWithAtt = cNames.joinToString(",") { cName ->
                                val coachAtt = if (plan.coachAttendances.containsKey(cName)) "[${plan.coachAttendances[cName]}]" else ""
                                "$cName$coachAtt"
                            }
                            "($namesWithAtt)"
                        } else ""
                        canvas.drawText("$stMenu $coachStr", 135f, currentY + 11f, paint)

                        // メンバー一覧（学年・背番号順＋体験生）
                        val playerStrings = (grp?.playerIds?.mapNotNull { pId ->
                            allPlayers.find { it.id == pId }
                        } ?: emptyList()).sortedByGradeAndNumber().map { p ->
                            val gradeStr = if (p.grade.isNotBlank()) formatGradeCircled(p.grade) else ""
                            val attStr = plan.playerAttendances[p.id]?.let { "[$it]" } ?: ""
                            "$gradeStr${p.name}$attStr"
                        } + (grp?.customPlayerNames?.filter { it.isNotBlank() }?.map { "🌟$it(体験)" } ?: emptyList())
                        val mText = if (playerStrings.isEmpty()) "未設定" else playerStrings.joinToString(", ")
                        paint.color = android.graphics.Color.parseColor("#374151")
                        paint.textSize = 7.5f
                        paint.isFakeBoldText = false
                        val clippedMText = if (mText.length > 38) mText.take(38) + "..." else mText
                        canvas.drawText(clippedMText, 320f, currentY + 11f, paint)

                        currentY += 16f
                    }
                    currentY += 4f
                }
            }

            // フッター
            paint.color = android.graphics.Color.parseColor("#9CA3AF")
            paint.textSize = 7.5f
            paint.isFakeBoldText = false
            canvas.drawText("※ グラウンド状況や天候、進行度合いにより、メニューおよび時間を柔軟に変更する場合があります。", 120f, 825f, paint)

            pdfDoc.finishPage(page)

            // ファイル出力
            java.io.FileOutputStream(file).use { fos ->
                pdfDoc.writeTo(fos)
            }
            return file
        } finally {
            pdfDoc.close()
        }
    }

    /**
     * LINEや各種アプリへ直接テキストを送信
     */
    fun sharePlainText(
        context: Context,
        plan: PracticePlan,
        teamName: String,
        allPlayers: List<Player>,
        includeBreaks: Boolean = true
    ) {
        try {
            val text = generatePlainText(plan, teamName, allPlayers, includeBreaks)
            val shared = ShareFileHelper.sharePlainText(
                context = context,
                text = text,
                chooserTitle = "練習計画テキストを送信",
                subject = "【練習計画】${plan.date} ${plan.title}"
            )
            if (!shared) {
                AppToast.show("送信に失敗しました")
            }
        } catch (_: Exception) {
            AppToast.show("送信に失敗しました")
        }
    }

    /**
     * HTMLファイルとして保存し、外部アプリへファイル共有
     */
    fun shareHtmlFile(
        context: Context,
        plan: PracticePlan,
        teamName: String,
        allPlayers: List<Player>
    ) {
        try {
            val htmlContent = generateHtml(plan, teamName, allPlayers)
            val file = ShareFileHelper.createSharedFile(
                context = context,
                subDir = "practice_html",
                rawFileName = "practice_plan_${plan.date.replace("-", "")}",
                extension = "html"
            )
            file.writeText(htmlContent)

            val shared = ShareFileHelper.shareFile(
                context = context,
                file = file,
                mimeType = "*/*",
                chooserTitle = "練習計画(HTML)を共有",
                subject = "【練習計画】${plan.date} ${plan.title}",
                text = "${teamName}の練習計画です（${plan.date}）。添付ファイルを開いてご確認ください。",
                clipDataLabel = "HTML"
            )
            if (!shared) {
                AppToast.show("HTML共有に失敗しました")
            }
        } catch (_: Exception) {
            AppToast.show("HTML共有に失敗しました")
        }
    }

    /**
     * HTMLを端末のブラウザで直接開いてプレビュー
     */
    fun openInBrowser(
        context: Context,
        plan: PracticePlan,
        teamName: String,
        allPlayers: List<Player>
    ) {
        try {
            val htmlContent = generateHtml(plan, teamName, allPlayers)
            val file = ShareFileHelper.createSharedFile(
                context = context,
                subDir = "practice_html",
                rawFileName = "practice_plan_${plan.date.replace("-", "")}",
                extension = "html"
            )
            file.writeText(htmlContent)

            val contentUri = FileProvider.getUriForFile(
                context,
                ShareFileHelper.fileProviderAuthority(context),
                file
            )

            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "text/html")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(viewIntent)
        } catch (_: Exception) {
            AppToast.show("ブラウザ起動に失敗しました")
        }
    }

    /**
     * LINE等用プレーンテキストをクリップボードにコピー
     */
    fun copyTextToClipboard(
        context: Context,
        plan: PracticePlan,
        teamName: String,
        allPlayers: List<Player>,
        includeBreaks: Boolean = true
    ) {
        val text = generatePlainText(plan, teamName, allPlayers, includeBreaks)
        ShareFileHelper.copyTextToClipboard(
            context = context,
            label = "練習計画",
            text = text,
            toastMessage = "LINE連絡用テキストをコピーしました！"
        )
    }

    private fun escapeHtml(text: String): String {
        return text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
    }

    private fun parseTimeToCalendar(timeStr: String): Calendar =
        PracticePlanEditViewModel.parseTimeToCalendar(timeStr)

    private fun formatCalTime(cal: Calendar): String {
        val h = cal.get(Calendar.HOUR_OF_DAY)
        val m = cal.get(Calendar.MINUTE)
        return String.format(Locale.JAPAN, "%02d:%02d", h, m)
    }
}
