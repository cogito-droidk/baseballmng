package com.example.baseballscoresheet.ui.practice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.baseballscoresheet.data.Coach
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticeItem
import com.example.baseballscoresheet.data.PracticeItemType
import com.example.baseballscoresheet.data.PracticePlan
import com.example.baseballscoresheet.data.PracticePreset
import com.example.baseballscoresheet.data.RotationGroup
import com.example.baseballscoresheet.data.RotationStation
import com.example.baseballscoresheet.data.RotationStationTemplate
import java.util.Calendar
import java.util.Locale
import java.util.UUID

/**
 * 練習計画作成・編集画面のビジネスロジック・時刻計算・プリセット生成・永続化を担う ViewModel。
 */
class PracticePlanEditViewModel(
    private val repository: DataRepository
) : ViewModel() {

    fun calculateItemTimes(
        startTime: String,
        items: List<PracticeItem>
    ): List<Pair<String, String>> {
        val list = mutableListOf<Pair<String, String>>()
        val cal = parseTimeToCalendar(startTime)
        for (item in items) {
            val startStr = formatCalTime(cal)
            val duration = if (item.type == PracticeItemType.ROTATION) {
                (item.durationMinutes.coerceAtLeast(0) + item.restBetweenRoundsMinutes.coerceAtLeast(0)) *
                    (if (item.rounds > 0) item.rounds else 1)
            } else {
                item.durationMinutes.coerceAtLeast(0)
            }
            cal.add(Calendar.MINUTE, duration)
            val endStr = formatCalTime(cal)
            list.add(startStr to endStr)
        }
        return list
    }

    fun buildSuggestedLocations(
        practicePlans: List<PracticePlan>,
        games: List<Game>,
        savedLocations: List<String> = emptyList()
    ): List<String> {
        val list = mutableListOf<String>()
        savedLocations.mapNotNull { it.trim().takeIf { loc -> loc.isNotEmpty() } }.forEach {
            if (!list.contains(it)) list.add(it)
        }
        practicePlans.mapNotNull { it.location.trim().takeIf { loc -> loc.isNotEmpty() } }.forEach {
            if (!list.contains(it)) list.add(it)
        }
        games.mapNotNull { it.location.trim().takeIf { loc -> loc.isNotEmpty() } }.forEach {
            if (!list.contains(it)) list.add(it)
        }
        return if (list.isEmpty()) {
            listOf("本拠地グラウンド", "第一グラウンド", "学校校庭", "河川敷グラウンド")
        } else {
            list
        }
    }

    fun buildDefaultNewPlanItems(
        defaultCoaches: List<Coach>,
        defaultPlayers: List<Player>
    ): List<PracticeItem> = listOf(
        PracticeItem(
            id = UUID.randomUUID().toString(),
            type = PracticeItemType.GENERAL,
            title = "ウォーミングアップ・体操",
            category = "全体",
            durationMinutes = 20,
            coachName = defaultCoaches.firstOrNull()?.name ?: "",
            location = "グラウンド全体",
            notes = "ランニング、動的ストレッチ、ダッシュ"
        ),
        PracticeItem(
            id = UUID.randomUUID().toString(),
            type = PracticeItemType.GENERAL,
            title = "キャッチボール・ボール回し",
            category = "全体",
            durationMinutes = 15,
            coachName = "",
            location = "外野",
            notes = "フォーム意識、クイックスロー"
        ),
        PracticeItem(
            id = UUID.randomUUID().toString(),
            type = PracticeItemType.ROTATION,
            title = "打撃・走塁ローテーション",
            category = "攻撃",
            durationMinutes = 5,
            rounds = 4,
            stations = listOf(
                RotationStation(UUID.randomUUID().toString(), "トスバッティング", defaultCoaches.firstOrNull()?.name ?: "", "一塁側"),
                RotationStation(UUID.randomUUID().toString(), "ティースタンド打撃", defaultCoaches.getOrNull(1)?.name ?: "", "三塁側"),
                RotationStation(UUID.randomUUID().toString(), "バント・走塁練習", defaultCoaches.getOrNull(2)?.name ?: "", "本塁〜各塁"),
                RotationStation(UUID.randomUUID().toString(), "体幹・素振り", "", "ベンチ裏")
            ),
            groups = listOf(
                RotationGroup("A班", defaultPlayers.take(3).map { it.id }),
                RotationGroup("B班", defaultPlayers.drop(3).take(3).map { it.id }),
                RotationGroup("C班", defaultPlayers.drop(6).take(3).map { it.id }),
                RotationGroup("D班", defaultPlayers.drop(9).map { it.id })
            )
        ),
        PracticeItem(
            id = UUID.randomUUID().toString(),
            type = PracticeItemType.GENERAL,
            title = "シートノック",
            category = "守備",
            durationMinutes = 25,
            coachName = defaultCoaches.firstOrNull()?.name ?: "",
            location = "内野・外野",
            notes = "ポジション別連係、中継確認"
        ),
        PracticeItem(
            id = UUID.randomUUID().toString(),
            type = PracticeItemType.GENERAL,
            title = "クールダウン・整備・ミーティング",
            category = "全体",
            durationMinutes = 15,
            coachName = "",
            location = "ベンチ前",
            notes = "ストレッチ、グラウンドトンボ掛け"
        )
    )

    fun buildPresetItem(
        title: String,
        duration: Int,
        category: String,
        type: PracticeItemType,
        rounds: Int,
        restMinutes: Int,
        notes: String,
        participatingCoaches: List<String>,
        participatingPlayerIds: List<Long>,
        teamPlayers: List<Player> = emptyList(),
        guestPlayerNames: List<String>,
        rotationStationTemplates: List<RotationStationTemplate>,
        existingItems: List<PracticeItem>
    ): PracticeItem {
        return when (type) {
            PracticeItemType.GENERAL -> PracticeItem(
                id = UUID.randomUUID().toString(),
                type = PracticeItemType.GENERAL,
                title = title,
                category = category,
                durationMinutes = duration,
                coachName = if (isBreakCategory(category)) "" else (participatingCoaches.firstOrNull() ?: ""),
                location = "",
                notes = notes
            )
            PracticeItemType.TWO_TEAM -> {
                val targetPlayerIds = when {
                    teamPlayers.isNotEmpty() && participatingPlayerIds.isNotEmpty() ->
                        teamPlayers.filter { participatingPlayerIds.contains(it.id) }.map { it.id }
                    teamPlayers.isNotEmpty() -> teamPlayers.map { it.id }
                    else -> participatingPlayerIds
                }
                val half = (targetPlayerIds.size + 1) / 2
                val groupA = targetPlayerIds.take(half)
                val groupB = targetPlayerIds.drop(half)
                val guestHalf = (guestPlayerNames.size + 1) / 2
                val guestA = guestPlayerNames.take(guestHalf)
                val guestB = guestPlayerNames.drop(guestHalf)
                PracticeItem(
                    id = UUID.randomUUID().toString(),
                    type = PracticeItemType.TWO_TEAM,
                    title = title,
                    category = category,
                    durationMinutes = duration,
                    rounds = 1,
                    notes = notes,
                    stations = listOf(
                        RotationStation(
                            id = UUID.randomUUID().toString(),
                            title = "Aチーム（紅組）",
                            coachName = participatingCoaches.getOrNull(0) ?: "",
                            coachNames = listOfNotNull(participatingCoaches.getOrNull(0))
                        ),
                        RotationStation(
                            id = UUID.randomUUID().toString(),
                            title = "Bチーム（白組）",
                            coachName = participatingCoaches.getOrNull(1) ?: "",
                            coachNames = listOfNotNull(participatingCoaches.getOrNull(1))
                        )
                    ),
                    groups = listOf(
                        RotationGroup("Aチーム", groupA, guestA),
                        RotationGroup("Bチーム", groupB, guestB)
                    )
                )
            }
            PracticeItemType.ROTATION -> {
                val numStations = rounds.coerceAtLeast(1)
                val parsedCats = parsePracticeCategories(category)
                val matchingCats = parsedCats.filter { it in STATION_TEMPLATE_CATEGORY_OPTIONS }
                val preferredTemplates = if (matchingCats.isEmpty()) {
                    rotationStationTemplates
                } else if (matchingCats.size == 1) {
                    rotationStationTemplates.filter { it.category == matchingCats.first() }
                } else {
                    val grouped = matchingCats.map { c -> rotationStationTemplates.filter { it.category == c } }
                    val maxLen = grouped.maxOfOrNull { it.size } ?: 0
                    buildList {
                        for (i in 0 until maxLen) {
                            grouped.forEach { list -> list.getOrNull(i)?.let { add(it) } }
                        }
                    }
                }
                val defaultStations = (1..numStations).map { idx ->
                    val tpl = preferredTemplates.getOrNull(idx - 1)
                    val coach = participatingCoaches.getOrNull(idx - 1) ?: ""
                    RotationStation(
                        id = UUID.randomUUID().toString(),
                        title = tpl?.title ?: when (idx) {
                            1 -> "トスバッティング"
                            2 -> "ティースタンド"
                            3 -> "バント/走塁"
                            4 -> "体幹・素振り"
                            5 -> "守備基本"
                            6 -> "ピッチング・捕手"
                            else -> "メニュー$idx"
                        },
                        coachName = coach,
                        coachNames = listOfNotNull(coach.ifBlank { null }),
                        location = tpl?.location ?: "",
                        description = tpl?.description ?: ""
                    )
                }
                val existingSameCount = existingItems.lastOrNull {
                    it.type == PracticeItemType.ROTATION &&
                        it.groups.size == numStations &&
                        it.groups.any { g -> g.playerIds.isNotEmpty() || g.customPlayerNames.isNotEmpty() }
                }
                val groups = if (existingSameCount != null) {
                    copyRotationGroups(existingSameCount.groups)
                } else {
                    (1..numStations).map { idx ->
                        RotationGroup(groupName = groupLabelForIndex(idx - 1))
                    }
                }
                PracticeItem(
                    id = UUID.randomUUID().toString(),
                    type = PracticeItemType.ROTATION,
                    title = title,
                    category = category,
                    durationMinutes = duration,
                    rounds = numStations,
                    notes = notes,
                    restBetweenRoundsMinutes = restMinutes,
                    stations = defaultStations,
                    groups = groups
                )
            }
        }
    }

    suspend fun savePlan(plan: PracticePlan) {
        repository.insertPracticePlan(plan)
    }

    suspend fun insertPracticePreset(preset: PracticePreset) = repository.insertPracticePreset(preset)
    suspend fun deletePracticePreset(presetId: Long) = repository.deletePracticePreset(presetId)
    suspend fun resetPracticePresetsToDefault() = repository.resetPracticePresetsToDefault()
    suspend fun insertRotationStationTemplate(template: RotationStationTemplate) =
        repository.insertRotationStationTemplate(template)
    suspend fun deleteRotationStationTemplate(templateId: Long) =
        repository.deleteRotationStationTemplate(templateId)
    suspend fun resetRotationStationTemplatesToDefault() =
        repository.resetRotationStationTemplatesToDefault()

    companion object {
        fun parseTimeToCalendar(timeStr: String): Calendar {
            val cal = Calendar.getInstance()
            val parts = timeStr.trim().split(":")
            val parsedH = if (parts.size >= 2) parts[0].trim().toIntOrNull() else null
            val parsedM = if (parts.size >= 2) parts[1].trim().toIntOrNull() else null
            val valid = parsedH != null && parsedM != null && parsedH in 0..23 && parsedM in 0..59
            cal.set(Calendar.HOUR_OF_DAY, if (valid && parsedH != null) parsedH else 9)
            cal.set(Calendar.MINUTE, if (valid && parsedM != null) parsedM else 0)
            cal.set(Calendar.SECOND, 0)
            return cal
        }

        fun formatCalTime(cal: Calendar): String {
            val h = cal.get(Calendar.HOUR_OF_DAY)
            val m = cal.get(Calendar.MINUTE)
            return String.format(Locale.JAPAN, "%02d:%02d", h, m)
        }

        fun provideFactory(repository: DataRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return PracticePlanEditViewModel(repository) as T
                }
            }
    }
}
