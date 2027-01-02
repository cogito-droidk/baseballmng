package com.example.baseballscoresheet.ui.practice

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticeItem
import com.example.baseballscoresheet.data.PracticeItemType
import com.example.baseballscoresheet.data.PracticePreset
import com.example.baseballscoresheet.data.RotationGroup
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.random.Random

/**
 * 学年文字列（例: "6年", "5年", "小4"）からソート用の数値を抽出する。
 * "未入団" は 0、それ以外の数値が含まれない文字列は -1 を返す（末尾に並ぶ）。
 */
fun Player.extractGradeNumber(): Int {
    if (grade == Player.GRADE_PRE_ENROLLED) return 0
    val num = Regex("\\d+").find(grade)?.value?.toIntOrNull() ?: return -1
    return if (grade.trimStart().startsWith("中")) num + 6 else num
}

/**
 * 選手リストを「学年降順（6年→1年→未入団→未設定）→ 背番号昇順（1, 2, ...→0/未設定）→ かな/名前昇順」で並べ替える。
 */
fun List<Player>.sortedByGradeAndNumber(): List<Player> {
    return this.sortedWith(
        compareByDescending<Player> { it.extractGradeNumber() }
            .thenBy { if (it.defaultUniformNumber > 0) it.defaultUniformNumber else Int.MAX_VALUE }
            .thenBy { it.kana.ifBlank { it.name } }
    )
}

fun Player.practiceDisplayName(): String {
    return if (hasUniformNumber) "#$defaultUniformNumber $name" else name
}

/**
 * 未入団メンバーかどうかを判定する。
 */
fun Player.isPreEnrolled(): Boolean {
    return grade == Player.GRADE_PRE_ENROLLED
}

/**
 * 未入団メンバーを除外した通常の参加選手IDリストを返す。
 */
fun filterRegularParticipatingPlayerIds(
    participatingPlayerIds: List<Long>,
    allPlayers: List<Player>
): List<Long> {
    val playerMap = allPlayers.associateBy { it.id }
    return participatingPlayerIds.filter { id ->
        val p = playerMap[id]
        p != null && !p.isPreEnrolled()
    }
}

/**
 * 体験生および参加選択されている未入団メンバーを同じ強調枠で表示するための情報。
 */
data class TrialAndPreEnrolledSummary(
    val label: String,
    val names: List<String>
) {
    val count: Int get() = names.size
    fun toBannerText(includeEmoji: Boolean = false): String {
        val prefix = if (includeEmoji) "🌟 " else ""
        return "$prefix$label (${count}名): ${names.joinToString("・")}"
    }
}

/**
 * 当日体験生と参加中の未入団メンバーを1つの表示サマリーにまとめる。
 * どちらも0名の場合は null を返す。
 */
fun buildTrialAndPreEnrolledSummary(
    participatingPlayerIds: List<Long>,
    allPlayers: List<Player>,
    guestPlayerNames: List<String>,
    playerAttendances: Map<Long, String> = emptyMap()
): TrialAndPreEnrolledSummary? {
    val playerMap = allPlayers.associateBy { it.id }
    val preEnrolledPlayers = participatingPlayerIds
        .mapNotNull { playerMap[it] }
        .filter { it.isPreEnrolled() }
        .sortedByGradeAndNumber()

    val preEnrolledNames = preEnrolledPlayers.map { p ->
        val att = playerAttendances[p.id]?.trim().orEmpty()
        if (att.isNotEmpty()) "${p.name}($att)" else p.name
    }
    val validGuests = guestPlayerNames.filter { it.isNotBlank() }

    if (preEnrolledNames.isEmpty() && validGuests.isEmpty()) return null

    val label = when {
        validGuests.isNotEmpty() && preEnrolledNames.isNotEmpty() -> "体験・未入団"
        validGuests.isNotEmpty() -> "体験生"
        else -> "未入団参加"
    }
    return TrialAndPreEnrolledSummary(
        label = label,
        names = validGuests + preEnrolledNames
    )
}

/**
 * ローテーション班分けにおける未割当人数を算出する。
 * 未入団メンバー（GRADE_PRE_ENROLLED）は班に入っていなくても未割当としてカウントしない。
 */
fun calculateRotationUnassignedCount(
    targetPlayers: List<Player>,
    guestPlayerNames: List<String>,
    groups: List<RotationGroup>
): Int {
    val assignedPlayerIds = groups.flatMap { it.playerIds }.toSet()
    val assignedGuestNames = groups.flatMap { it.customPlayerNames }.toSet()
    val requiredPlayers = targetPlayers.filterNot { it.isPreEnrolled() }
    return requiredPlayers.count { it.id !in assignedPlayerIds } +
        guestPlayerNames.count { it !in assignedGuestNames }
}

/**
 * ステーション等のコーチ選択肢1件分の状態。
 */
data class CoachOptionState(
    val name: String,
    val isParticipating: Boolean,
    val isSelected: Boolean
)

/**
 * 参加中コーチに加えて、すでに割り当て済みだが不参加になったコーチも選択肢として残す。
 * これにより、不参加に変更した後でも既存割り当ての解除・変更が可能になる。
 */
fun resolveCoachOptions(
    availableCoaches: List<String>,
    selectedCoaches: List<String>
): List<CoachOptionState> {
    val availableSet = availableCoaches.toSet()
    val result = mutableListOf<CoachOptionState>()
    availableCoaches.forEach { name ->
        result.add(
            CoachOptionState(
                name = name,
                isParticipating = true,
                isSelected = selectedCoaches.contains(name)
            )
        )
    }
    selectedCoaches.forEach { name ->
        if (name.isNotBlank() && name !in availableSet) {
            result.add(
                CoachOptionState(
                    name = name,
                    isParticipating = false,
                    isSelected = true
                )
            )
        }
    }
    return result
}

/**
 * 他のローテーション等の班分け（選手IDおよび体験生名）をコピーして新しい班リストを生成する。
 * コピー先の班名（A班, B班...）を維持しつつ、現在参加中の選手・体験生のみを反映する（filterByCurrent=trueの場合）。
 */
internal fun groupLabelForIndex(idx: Int): String {
    return if (idx in 0..25) {
        "${('A'.code + idx).toChar()}班"
    } else {
        "第${idx + 1}班"
    }
}

fun copyRotationGroups(
    sourceGroups: List<RotationGroup>,
    validPlayerIds: Set<Long>? = null,
    validGuestNames: Set<String>? = null
): List<RotationGroup> {
    return sourceGroups.mapIndexed { idx, src ->
        val filteredIds = if (validPlayerIds != null) {
            src.playerIds.filter { it in validPlayerIds }
        } else {
            src.playerIds
        }
        val filteredGuests = if (validGuestNames != null) {
            src.customPlayerNames.filter { it in validGuestNames }
        } else {
            src.customPlayerNames
        }
        RotationGroup(
            groupName = src.groupName.ifBlank { groupLabelForIndex(idx) },
            playerIds = filteredIds,
            customPlayerNames = filteredGuests
        )
    }
}

/**
 * 選手と体験生を指定された班数に均等配分する（学年均等またはランダム）。
 */
fun distributePlayersAndGuestsToGroups(
    players: List<Player>,
    guestNames: List<String>,
    groupCount: Int,
    byGrade: Boolean,
    random: kotlin.random.Random = kotlin.random.Random.Default
): List<RotationGroup> {
    val count = groupCount.coerceAtLeast(1)
    val idBuckets = List(count) { mutableListOf<Long>() }
    val guestBuckets = List(count) { mutableListOf<String>() }

    val orderedPlayers = if (byGrade) {
        players
            .groupBy { it.extractGradeNumber() }
            .entries
            .sortedByDescending { it.key }
            .flatMap { it.value.shuffled(random) }
    } else {
        players.shuffled(random)
    }

    orderedPlayers.forEachIndexed { idx, player ->
        idBuckets[idx % count].add(player.id)
    }

    // 体験生は現在の人数が少ない班から順に配分してバランスを保つ
    val shuffledGuests = guestNames.shuffled(random)
    shuffledGuests.forEach { guest ->
        val minIdx = (0 until count).minByOrNull { idBuckets[it].size + guestBuckets[it].size } ?: 0
        guestBuckets[minIdx].add(guest)
    }

    return (0 until count).map { idx ->
        RotationGroup(
            groupName = groupLabelForIndex(idx),
            playerIds = idBuckets[idx],
            customPlayerNames = guestBuckets[idx]
        )
    }
}

/**
 * 練習検討モードの表示・共有設定の永続化ヘルパー。
 */
object PracticePreferences {
    private const val PREFS_NAME = "practice_mode_prefs"
    private const val KEY_FONT_SCALE = "practice_font_scale"
    private const val KEY_SHARE_QUALITY_SCALE = "share_image_quality_scale"
    private const val KEY_SHARE_FONT_SCALE = "share_font_scale"
    private const val KEY_SHARE_WIDE_LAYOUT = "share_wide_layout"

    fun getFontScale(context: Context): Float {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_FONT_SCALE, 1.0f)
            .coerceIn(0.9f, 1.5f)
    }

    fun setFontScale(context: Context, scale: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_FONT_SCALE, scale.coerceIn(0.9f, 1.5f))
            .apply()
    }

    fun getShareQualityScale(context: Context): Float {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_SHARE_QUALITY_SCALE, 2.0f)
            .coerceIn(1.0f, 3.0f)
    }

    fun setShareQualityScale(context: Context, scale: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_SHARE_QUALITY_SCALE, scale.coerceIn(1.0f, 3.0f))
            .apply()
    }

    fun getShareFontScale(context: Context): Float {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_SHARE_FONT_SCALE, 1.0f)
            .coerceIn(1.0f, 1.4f)
    }

    fun setShareFontScale(context: Context, scale: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_SHARE_FONT_SCALE, scale.coerceIn(1.0f, 1.4f))
            .apply()
    }

    fun getShareWideLayout(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SHARE_WIDE_LAYOUT, false)
    }

    fun setShareWideLayout(context: Context, wide: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SHARE_WIDE_LAYOUT, wide)
            .apply()
    }
}

/**
 * 1枚共有画像の解像度スケール計算。
 * 縦長コンテンツでも横幅の鮮明さを極力落とさないよう、最大辺(6144px)と総ピクセル上限(1600万px)の範囲で
 * 指定画質倍率を最大限活かす実効スケールと出力サイズを返す。
 */
internal fun computeShareBitmapScale(
    widthPx: Float,
    heightPx: Float,
    qualityScale: Float,
    maxEdgePx: Float = 6144f,
    maxTotalPixels: Float = 16_000_000f
): Float {
    val safeW = if (widthPx.isFinite()) widthPx.coerceAtLeast(1f) else 1f
    val safeH = if (heightPx.isFinite()) heightPx.coerceAtLeast(1f) else 1f
    val edgeLimitScale = minOf(maxEdgePx / safeW, maxEdgePx / safeH)
    val areaLimitScale = kotlin.math.sqrt(maxTotalPixels / (safeW * safeH))
    val maxAllowed = minOf(edgeLimitScale, areaLimitScale).coerceAtLeast(0.05f)
    if (maxAllowed < 1f) return maxAllowed
    val safeQuality = if (qualityScale.isFinite()) qualityScale else 1f
    return safeQuality.coerceIn(1f, maxAllowed)
}

/**
 * コーチや選手のタップ選択用コンパクトチップ。
 * Material3 FilterChip のデフォルト最小タッチサイズ（48dp）による不要な上下余白を抑え、
 * 押しやすさと視認性を両立しつつ行間をスッキリ詰める。
 */
@Composable
fun CompactSelectChip(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selectedContainerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    unselectedContainerColor: Color = MaterialTheme.colorScheme.surface,
    selectedBorderColor: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
    unselectedBorderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    content: @Composable RowScope.() -> Unit
) {
    val bgColor = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        selected -> selectedContainerColor
        else -> unselectedContainerColor
    }
    val borderColor = when {
        !enabled -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        selected -> selectedBorderColor
        else -> unselectedBorderColor
    }
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .defaultMinSize(minHeight = 28.dp),
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        border = BorderStroke(if (selected) 1.2.dp else 0.8.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            content = content
        )
    }
}

val PRACTICE_CATEGORY_OPTIONS: List<String> = listOf(
    "攻撃", "守備", "走塁", "パート", "全体", "試合", "休憩"
)

val PRACTICE_PRESET_FILTER_OPTIONS: List<String> = listOf(
    "すべて", "ローテ", "攻撃", "守備", "走塁", "パート", "全体", "試合", "休憩"
)

val STATION_TEMPLATE_CATEGORY_OPTIONS: List<String> = listOf(
    "攻撃", "守備", "走塁", "パート", "その他"
)

val STATION_TEMPLATE_FILTER_OPTIONS: List<String> = listOf(
    "すべて", "攻撃", "守備", "走塁", "パート", "その他"
)

/**
 * 練習カテゴリ文字列（単一または「・」区切り複数）をカテゴリ一覧に分解する。
 * 既存の互換カテゴリ「守備走塁」は「守備」「走塁」に自動展開する。
 */
fun parsePracticeCategories(category: String): List<String> {
    if (category.isBlank()) return emptyList()
    return category
        .split("・", "、", ",", "/", "／")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .flatMap { token ->
            if (token == "守備走塁") listOf("守備", "走塁") else listOf(token)
        }
        .distinct()
}

/**
 * 複数カテゴリを標準順に並べて「・」区切り文字列に整形する。
 */
fun formatPracticeCategories(categories: List<String>): String {
    val cleaned = categories.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    if (cleaned.isEmpty()) return "全体"
    val ordered = cleaned.sortedBy { cat ->
        val idx = PRACTICE_CATEGORY_OPTIONS.indexOf(cat)
        if (idx >= 0) idx else Int.MAX_VALUE
    }
    return ordered.joinToString("・")
}

/**
 * 複数選択対応のカテゴリのON/OFFを切り替える（最低1つは選択状態を維持）。
 */
fun togglePracticeCategory(currentCategory: String, target: String): String {
    val current = parsePracticeCategories(currentCategory)
    val next = if (current.contains(target)) {
        if (current.size <= 1) current else current.filter { it != target }
    } else {
        current + target
    }
    return formatPracticeCategories(next)
}

fun hasPracticeCategory(category: String, target: String): Boolean {
    return parsePracticeCategories(category).contains(target)
}

fun isBreakCategory(category: String): Boolean {
    return hasPracticeCategory(category, "休憩")
}

/**
 * 定番メニュー（PracticePreset）が指定されたフィルタに一致するかを判定する。
 */
fun matchesPracticePresetFilter(preset: PracticePreset, filter: String): Boolean {
    return when (filter) {
        "すべて" -> true
        "ローテ" -> preset.type == PracticeItemType.ROTATION
        else -> hasPracticeCategory(preset.category, filter)
    }
}

/**
 * 参加コーチ一覧を各ステーションへランダムかつ均等に配分する。
 * - コーチ数 >= ステーション数: 全コーチを均等（人数差最大1名）に配分
 * - コーチ数 < ステーション数: ランダムなステーションへ重複なく1名ずつ配分
 */
fun assignCoachesEvenlyRandom(
    availableCoaches: List<String>,
    stationCount: Int,
    random: Random = Random.Default
): List<List<String>> {
    if (stationCount <= 0) return emptyList()
    val coaches = availableCoaches.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val buckets = MutableList(stationCount) { mutableListOf<String>() }
    if (coaches.isEmpty()) return buckets

    val shuffledCoaches = coaches.shuffled(random)
    val stationOrder = (0 until stationCount).shuffled(random)
    shuffledCoaches.forEachIndexed { index, coach ->
        val targetIdx = stationOrder[index % stationCount]
        buckets[targetIdx].add(coach)
    }
    return buckets.map { it.toList() }
}

/**
 * タイムテーブルの表示タブ（0: すべて, 1: 午前の部, 2: 午後の部）に応じて、
 * 新規メニューを追加する際の挿入インデックスを返す。
 * 午前の部タブ表示中は昼食の直前（午前の部の末尾）へ挿入する。
 */
fun resolveInsertIndexForPeriodTab(
    itemPeriods: List<PracticeSessionPeriod>,
    effectivePeriodFilter: Int
): Int {
    if (effectivePeriodFilter != 1) return itemPeriods.size
    val lastMorningIdx = itemPeriods.indexOfLast { it == PracticeSessionPeriod.MORNING }
    if (lastMorningIdx >= 0) return lastMorningIdx + 1
    val firstLunchIdx = itemPeriods.indexOfFirst { it == PracticeSessionPeriod.LUNCH }
    if (firstLunchIdx >= 0) return firstLunchIdx
    return itemPeriods.size
}

/**
 * 閲覧モードで「現在実施中」の練習項目を示す状態。
 */
data class ActivePracticeItemStatus(
    val itemIndex: Int,
    val remainingMinutes: Int
)

/**
 * `"HH:mm"` 形式の時刻文字列を 0:00 からの経過分数へ変換する（不正値時は null）。
 */
internal fun parseTimeToMinutesOrNull(timeStr: String): Int? {
    val parts = timeStr.trim().split(":")
    if (parts.size != 2) return null
    val hour = parts[0].toIntOrNull() ?: return null
    val minute = parts[1].toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    return hour * 60 + minute
}

/**
 * ローテーション練習の合計所要時間（分）を算出する（休憩回数は rounds - 1）。
 */
internal fun calculateRotationTotalMinutes(
    durationMinutes: Int,
    restBetweenRoundsMinutes: Int,
    rounds: Int
): Int {
    val roundCount = rounds.coerceAtLeast(1)
    val safeDur = durationMinutes.coerceAtLeast(0)
    val safeRest = restBetweenRoundsMinutes.coerceAtLeast(0)
    return safeDur * roundCount + safeRest * (roundCount - 1)
}

/**
 * 1つの練習メニュー項目の合計所要時間（分）を算出する。
 * `PracticePlanEditViewModel.calculateItemTimes` と同一の計算ルールを使用する。
 */
internal fun calculatePracticeItemDurationMinutes(item: PracticeItem): Int {
    return if (item.type == PracticeItemType.ROTATION) {
        calculateRotationTotalMinutes(
            durationMinutes = item.durationMinutes,
            restBetweenRoundsMinutes = item.restBetweenRoundsMinutes,
            rounds = item.rounds
        )
    } else {
        item.durationMinutes.coerceAtLeast(0)
    }
}

private fun nextDayDateStringOrNull(dateStr: String): String? {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
    val parsed = runCatching { sdf.parse(dateStr) }.getOrNull() ?: return null
    val cal = Calendar.getInstance().apply {
        time = parsed
        add(Calendar.DAY_OF_MONTH, 1)
    }
    return sdf.format(cal.time)
}

/**
 * 計画日付と現在日時・現在時刻（分）を照合し、現在実施中の練習項目と残り分数を返す。
 * 対象日が今日でない場合、または予定時間帯外の場合は null を返す。
 * 日跨ぎ（24:00以降）の項目は `planDate + 1日` の時刻として判定する。
 */
fun findActivePracticeItem(
    planDate: String,
    startTime: String,
    items: List<PracticeItem>,
    currentDateStr: String,
    currentMinuteOfDay: Int
): ActivePracticeItemStatus? {
    val trimmedPlanDate = planDate.trim()
    val trimmedCurrentDate = currentDateStr.trim()
    val isSameDay = trimmedPlanDate == trimmedCurrentDate
    val isNextDay = !isSameDay && nextDayDateStringOrNull(trimmedPlanDate) == trimmedCurrentDate
    if ((!isSameDay && !isNextDay) || items.isEmpty()) return null
    var cursorMinute = parseTimeToMinutesOrNull(startTime) ?: return null
    items.forEachIndexed { index, item ->
        val duration = calculatePracticeItemDurationMinutes(item)
        val itemEndMinute = cursorMinute + duration
        if (duration > 0) {
            val matchesSameDay = isSameDay && currentMinuteOfDay in cursorMinute until itemEndMinute
            val matchesWrappedNextDay = isNextDay && itemEndMinute >= 1440 && (currentMinuteOfDay + 1440) in cursorMinute until itemEndMinute
            if (matchesSameDay || matchesWrappedNextDay) {
                val effectiveNow = if (matchesWrappedNextDay) currentMinuteOfDay + 1440 else currentMinuteOfDay
                return ActivePracticeItemStatus(
                    itemIndex = index,
                    remainingMinutes = (itemEndMinute - effectiveNow).coerceAtLeast(1)
                )
            }
        }
        cursorMinute = itemEndMinute
    }
    return null
}

/**
 * 現在の年月日 (`yyyy-MM-dd`) と 0:00 からの経過分数を返す（minSdk 24 互換）。
 */
internal fun currentDateAndMinuteOfDay(calendar: Calendar = Calendar.getInstance()): Pair<String, Int> {
    val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.JAPAN).format(calendar.time)
    val minuteOfDay = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
    return dateStr to minuteOfDay
}
