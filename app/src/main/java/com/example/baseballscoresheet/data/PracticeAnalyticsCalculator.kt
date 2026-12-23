package com.example.baseballscoresheet.data

import java.util.Calendar
import java.util.Locale

enum class PracticeAnalyticsPeriod(val label: String) {
    LAST_30_DAYS("直近30日"),
    LAST_90_DAYS("直近3ヶ月"),
    THIS_FISCAL_YEAR("今年度"),
    ALL("全期間"),
    CUSTOM("期間指定")
}

enum class PracticeAnalyticsScope(val label: String) {
    ALL_EXPANDED("すべて"),
    GENERAL_ONLY("通常のみ"),
    ROTATION_ONLY("ローテ内のみ")
}

data class PracticeCategoryDistribution(
    val category: String,
    val totalMinutes: Int,
    val itemCount: Int,
    val ratio: Double
)

data class PracticeMenuStat(
    val title: String,
    val category: String,
    val count: Int,
    val totalMinutes: Int,
    val averageMinutes: Double,
    val lastDate: String,
    val includesRotation: Boolean = false
)

data class CoachRotationMenuStat(
    val title: String,
    val count: Int,
    val totalMinutes: Int,
    val averageMinutes: Double,
    val lastDate: String
)

data class CoachRotationStat(
    val coachName: String,
    val totalCount: Int,
    val totalMinutes: Int,
    val menus: List<CoachRotationMenuStat>,
    val unassignedMenus: List<String> = emptyList()
)

data class MenuCoachAssignmentStat(
    val coachName: String,
    val count: Int,
    val totalMinutes: Int,
    val lastDate: String
)

data class MenuCoachRotationStat(
    val title: String,
    val totalCount: Int,
    val totalMinutes: Int,
    val coaches: List<MenuCoachAssignmentStat>,
    val unassignedCoaches: List<String> = emptyList()
)

data class PracticeAnalyticsSnapshot(
    val planCount: Int,
    val totalMinutes: Int,
    val totalItemCount: Int,
    val categoryDistributions: List<PracticeCategoryDistribution>,
    val menuStats: List<PracticeMenuStat>,
    val allObservedMenus: List<String>,
    val allObservedCategories: List<String>,
    val cancelledPlanCount: Int = 0,
    val coachRotationStats: List<CoachRotationStat> = emptyList(),
    val menuCoachRotationStats: List<MenuCoachRotationStat> = emptyList(),
    val allRotationCoachNames: List<String> = emptyList()
)

/**
 * 練習メニューのカテゴリ分布・メニュー別回数/合計時間/平均時間を集計するロジック。
 * ローテーション内の各ステーションの展開・スコープ切替に対応。
 * minSdk 24 互換（Calendar ベース）。
 */
object PracticeAnalyticsCalculator {

    private data class FlattenedEntry(
        val title: String,
        val category: String,
        val durationMinutes: Int,
        val date: String,
        val isFromRotation: Boolean,
        val coachNames: List<String> = emptyList()
    )

    fun calculate(
        plans: List<PracticePlan>,
        period: PracticeAnalyticsPeriod = PracticeAnalyticsPeriod.ALL,
        scope: PracticeAnalyticsScope = PracticeAnalyticsScope.ALL_EXPANDED,
        customStartDate: String = "",
        customEndDate: String = "",
        excludedMenus: Set<String> = emptySet(),
        excludedCategories: Set<String> = emptySet(),
        excludeCancelled: Boolean = true,
        todayCalendar: Calendar = Calendar.getInstance(),
        registeredCoachNames: List<String> = emptyList(),
        currentSeason: TeamSeason? = null
    ): PracticeAnalyticsSnapshot {
        val (startBound, endBound) = resolveDateBounds(period, customStartDate, customEndDate, todayCalendar, currentSeason)
        val periodPlans = plans.filter { plan ->
            SeasonLogic.isDateInBounds(plan.date, startBound, endBound)
        }
        val cancelledCount = periodPlans.count { it.isCancelled }
        val filteredPlans = if (excludeCancelled) {
            periodPlans.filter { !it.isCancelled }
        } else {
            periodPlans
        }

        val normalizedExcludedMenus = excludedMenus.map { normalizeKey(it) }.filter { it.isNotEmpty() }.toSet()
        val normalizedExcludedCategories = excludedCategories.map { normalizeKey(it) }.filter { it.isNotEmpty() }.toSet()

        val observedMenus = linkedSetOf<String>()
        val observedCategories = linkedSetOf<String>()

        data class CatAcc(val category: String, var minutes: Int = 0, var count: Int = 0)
        data class MenuAcc(
            val title: String,
            var category: String,
            var count: Int = 0,
            var minutes: Int = 0,
            var lastDate: String = "",
            var includesRotation: Boolean = false
        )

        val catMap = linkedMapOf<String, CatAcc>()
        val menuMap = linkedMapOf<String, MenuAcc>()
        data class CoachMenuAcc(
            val title: String,
            var count: Int = 0,
            var minutes: Int = 0,
            var lastDate: String = ""
        )
        data class CoachAcc(
            val coachName: String,
            var totalCount: Int = 0,
            var totalMinutes: Int = 0,
            val menus: LinkedHashMap<String, CoachMenuAcc> = linkedMapOf()
        )
        data class MenuCoachEntryAcc(
            val coachName: String,
            var count: Int = 0,
            var minutes: Int = 0,
            var lastDate: String = ""
        )
        data class RotationMenuAcc(
            val title: String,
            var totalCount: Int = 0,
            var totalMinutes: Int = 0,
            val coaches: LinkedHashMap<String, MenuCoachEntryAcc> = linkedMapOf()
        )
        val coachMap = linkedMapOf<String, CoachAcc>()
        val rotationMenuMap = linkedMapOf<String, RotationMenuAcc>()
        var totalMinutes = 0
        var totalItems = 0
        var effectivePlanCount = 0

        for (plan in filteredPlans) {
            val entries = flattenPlanItems(plan, scope)
            var hasEffectiveItem = false
            for (entry in entries) {
                observedMenus.add(entry.title)
                observedCategories.add(entry.category)

                if (normalizeKey(entry.category) in normalizedExcludedCategories) continue
                if (normalizeKey(entry.title) in normalizedExcludedMenus) continue
                if (entry.durationMinutes <= 0) continue

                hasEffectiveItem = true
                totalMinutes += entry.durationMinutes
                totalItems += 1

                val catKey = normalizeKey(entry.category)
                val catAcc = catMap.getOrPut(catKey) { CatAcc(category = entry.category) }
                catAcc.minutes += entry.durationMinutes
                catAcc.count += 1

                val menuKey = normalizeKey(entry.title)
                val menuAcc = menuMap.getOrPut(menuKey) {
                    MenuAcc(title = entry.title, category = entry.category)
                }
                menuAcc.count += 1
                menuAcc.minutes += entry.durationMinutes
                if (entry.isFromRotation) {
                    menuAcc.includesRotation = true
                    val rotMenuAcc = rotationMenuMap.getOrPut(menuKey) {
                        RotationMenuAcc(title = entry.title)
                    }
                    rotMenuAcc.totalCount += 1
                    rotMenuAcc.totalMinutes += entry.durationMinutes
                    val seenCoachKeys = mutableSetOf<String>()
                    for (coachRaw in entry.coachNames) {
                        val coachName = coachRaw.trim()
                        if (coachName.isEmpty()) continue
                        val coachKey = normalizeKey(coachName)
                        if (!seenCoachKeys.add(coachKey)) continue
                        val cAcc = coachMap.getOrPut(coachKey) {
                            CoachAcc(coachName = coachName)
                        }
                        cAcc.totalCount += 1
                        cAcc.totalMinutes += entry.durationMinutes
                        val cmAcc = cAcc.menus.getOrPut(menuKey) {
                            CoachMenuAcc(title = entry.title)
                        }
                        cmAcc.count += 1
                        cmAcc.minutes += entry.durationMinutes
                        if (entry.date > cmAcc.lastDate) {
                            cmAcc.lastDate = entry.date
                        }

                        val mcAcc = rotMenuAcc.coaches.getOrPut(coachKey) {
                            MenuCoachEntryAcc(coachName = coachName)
                        }
                        mcAcc.count += 1
                        mcAcc.minutes += entry.durationMinutes
                        if (entry.date > mcAcc.lastDate) {
                            mcAcc.lastDate = entry.date
                        }
                    }
                }
                if (entry.date > menuAcc.lastDate) {
                    menuAcc.lastDate = entry.date
                    menuAcc.category = entry.category
                }
            }
            if (hasEffectiveItem) {
                effectivePlanCount += 1
            }
        }

        val categories = catMap.values
            .map { acc ->
                PracticeCategoryDistribution(
                    category = acc.category,
                    totalMinutes = acc.minutes,
                    itemCount = acc.count,
                    ratio = if (totalMinutes > 0) acc.minutes.toDouble() / totalMinutes else 0.0
                )
            }
            .sortedByDescending { it.totalMinutes }

        val menus = menuMap.values
            .map { acc ->
                PracticeMenuStat(
                    title = acc.title,
                    category = acc.category,
                    count = acc.count,
                    totalMinutes = acc.minutes,
                    averageMinutes = if (acc.count > 0) acc.minutes.toDouble() / acc.count else 0.0,
                    lastDate = acc.lastDate,
                    includesRotation = acc.includesRotation
                )
            }
            .sortedWith(compareByDescending<PracticeMenuStat> { it.totalMinutes }.thenByDescending { it.count })

        // ローテーション実績が1件以上ある場合、未担当の登録コーチも0回として比較対象に含める
        if (rotationMenuMap.isNotEmpty()) {
            for (rawCoach in registeredCoachNames) {
                val trimmed = rawCoach.trim()
                if (trimmed.isEmpty()) continue
                val key = normalizeKey(trimmed)
                coachMap.putIfAbsent(key, CoachAcc(coachName = trimmed))
            }
        }

        val orderedRotationMenus = rotationMenuMap.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, RotationMenuAcc>> { it.value.totalCount }
                    .thenByDescending { it.value.totalMinutes }
                    .thenBy { it.value.title }
            )

        val orderedCoaches = coachMap.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, CoachAcc>> { it.value.totalCount }
                    .thenByDescending { it.value.totalMinutes }
                    .thenBy { it.value.coachName }
            )

        val coachRotations = orderedCoaches.map { (_, cAcc) ->
            val menuList = cAcc.menus.values
                .map { m ->
                    CoachRotationMenuStat(
                        title = m.title,
                        count = m.count,
                        totalMinutes = m.minutes,
                        averageMinutes = if (m.count > 0) m.minutes.toDouble() / m.count else 0.0,
                        lastDate = m.lastDate
                    )
                }
                .sortedWith(compareByDescending<CoachRotationMenuStat> { it.count }.thenByDescending { it.totalMinutes })
            val unassignedMenus = orderedRotationMenus
                .filter { (menuKey, _) -> menuKey !in cAcc.menus }
                .map { it.value.title }
            CoachRotationStat(
                coachName = cAcc.coachName,
                totalCount = cAcc.totalCount,
                totalMinutes = cAcc.totalMinutes,
                menus = menuList,
                unassignedMenus = unassignedMenus
            )
        }

        val menuCoachRotations = orderedRotationMenus.map { (_, rAcc) ->
            val assignedList = rAcc.coaches.values
                .map { c ->
                    MenuCoachAssignmentStat(
                        coachName = c.coachName,
                        count = c.count,
                        totalMinutes = c.minutes,
                        lastDate = c.lastDate
                    )
                }
                .sortedWith(
                    compareByDescending<MenuCoachAssignmentStat> { it.count }
                        .thenByDescending { it.totalMinutes }
                        .thenBy { it.coachName }
                )
            val unassignedCoaches = orderedCoaches
                .filter { (coachKey, _) -> coachKey !in rAcc.coaches }
                .map { it.value.coachName }
            MenuCoachRotationStat(
                title = rAcc.title,
                totalCount = rAcc.totalCount,
                totalMinutes = rAcc.totalMinutes,
                coaches = assignedList,
                unassignedCoaches = unassignedCoaches
            )
        }

        return PracticeAnalyticsSnapshot(
            planCount = effectivePlanCount,
            totalMinutes = totalMinutes,
            totalItemCount = totalItems,
            categoryDistributions = categories,
            menuStats = menus,
            allObservedMenus = observedMenus.sorted(),
            allObservedCategories = observedCategories.sorted(),
            cancelledPlanCount = cancelledCount,
            coachRotationStats = coachRotations,
            menuCoachRotationStats = menuCoachRotations,
            allRotationCoachNames = coachRotations.map { it.coachName }
        )
    }

    private fun flattenPlanItems(
        plan: PracticePlan,
        scope: PracticeAnalyticsScope
    ): List<FlattenedEntry> {
        val result = mutableListOf<FlattenedEntry>()
        for (item in plan.items) {
            val baseCategory = item.category.trim().ifBlank { "その他" }
            if (item.type == PracticeItemType.ROTATION) {
                if (scope == PracticeAnalyticsScope.GENERAL_ONLY) continue
                val validStations = item.stations.filter { it.title.isNotBlank() }
                if (validStations.isNotEmpty()) {
                    // ローテーション内の各ステーションに rounds / restBetweenRoundsMinutes を反映して合算が PracticeUtils と一致するように展開
                    val totalRotationMinutes = com.example.baseballscoresheet.ui.practice.calculatePracticeItemDurationMinutes(item)
                    val basePerStation = totalRotationMinutes / validStations.size
                    val remainder = totalRotationMinutes % validStations.size
                    validStations.forEachIndexed { idx, st ->
                        val stationMinutes = basePerStation + if (idx < remainder) 1 else 0
                        result.add(
                            FlattenedEntry(
                                title = st.title.trim(),
                                category = baseCategory,
                                durationMinutes = stationMinutes,
                                date = plan.date,
                                isFromRotation = true,
                                coachNames = st.getEffectiveCoachNames()
                            )
                        )
                    }
                } else {
                    // ステーション未設定のローテーションは親タイトルでフォールバック（PracticeUtils と同じ計算式）
                    val rounds = item.rounds.coerceAtLeast(1)
                    val total = (item.durationMinutes + item.restBetweenRoundsMinutes).coerceAtLeast(0) * rounds
                    result.add(
                        FlattenedEntry(
                            title = item.title.trim().ifBlank { "ローテーション練習" },
                            category = baseCategory,
                            durationMinutes = total,
                            date = plan.date,
                            isFromRotation = true
                        )
                    )
                }
            } else {
                if (scope == PracticeAnalyticsScope.ROTATION_ONLY) continue
                result.add(
                    FlattenedEntry(
                        title = item.title.trim().ifBlank { "無題メニュー" },
                        category = baseCategory,
                        durationMinutes = item.durationMinutes.coerceAtLeast(0),
                        date = plan.date,
                        isFromRotation = false
                    )
                )
            }
        }
        return result
    }

    private fun normalizeKey(raw: String): String = raw.trim().lowercase(Locale.JAPANESE)

    private fun resolveDateBounds(
        period: PracticeAnalyticsPeriod,
        customStart: String,
        customEnd: String,
        today: Calendar,
        currentSeason: TeamSeason? = null
    ): Pair<String?, String?> {
        return when (period) {
            PracticeAnalyticsPeriod.ALL -> null to null
            PracticeAnalyticsPeriod.CUSTOM -> {
                val s = customStart.trim().takeIf { it.isNotBlank() }
                val e = customEnd.trim().takeIf { it.isNotBlank() }
                s to e
            }
            PracticeAnalyticsPeriod.LAST_30_DAYS -> {
                val start = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -30) }
                formatCal(start) to formatCal(today)
            }
            PracticeAnalyticsPeriod.LAST_90_DAYS -> {
                val start = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -90) }
                formatCal(start) to formatCal(today)
            }
            PracticeAnalyticsPeriod.THIS_FISCAL_YEAR -> {
                SeasonLogic.resolveFiscalYearDateBounds(currentSeason, today)
            }
        }
    }

    private fun formatCal(cal: Calendar): String = String.format(
        Locale.US,
        "%04d-%02d-%02d",
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH) + 1,
        cal.get(Calendar.DAY_OF_MONTH)
    )
}
