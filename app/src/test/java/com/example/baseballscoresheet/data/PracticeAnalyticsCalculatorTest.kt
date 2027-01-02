package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticeAnalyticsCalculatorTest {

    @Test
    fun calculate_aggregatesCategoriesAverageMinutesAndRespectsExclusions() {
        val plans = listOf(
            PracticePlan(
                id = 1L,
                teamId = 1L,
                date = "2026-11-10",
                title = "午前練習",
                items = listOf(
                    PracticeItem(id = "1", title = "ウォーミングアップ", category = "全体", durationMinutes = 20),
                    PracticeItem(id = "2", title = "シートノック", category = "守備", durationMinutes = 30),
                    PracticeItem(id = "3", title = "休憩", category = "休憩", durationMinutes = 10),
                    PracticeItem(id = "4", title = "フリー打撃", category = "攻撃", durationMinutes = 40)
                )
            ),
            PracticePlan(
                id = 2L,
                teamId = 1L,
                date = "2026-11-20",
                title = "午後練習",
                items = listOf(
                    PracticeItem(id = "5", title = "ウォーミングアップ", category = "全体", durationMinutes = 15),
                    PracticeItem(id = "6", title = "シートノック", category = "守備", durationMinutes = 50)
                )
            )
        )

        val snap = PracticeAnalyticsCalculator.calculate(
            plans = plans,
            period = PracticeAnalyticsPeriod.ALL,
            excludedMenus = setOf("ウォーミングアップ"),
            excludedCategories = setOf("休憩")
        )

        assertEquals(2, snap.planCount)
        assertEquals(120, snap.totalMinutes)
        assertEquals(3, snap.totalItemCount)

        // 守備: 80分 (66.7%), 攻撃: 40分 (33.3%)
        assertEquals(2, snap.categoryDistributions.size)
        assertEquals("守備", snap.categoryDistributions[0].category)
        assertEquals(80, snap.categoryDistributions[0].totalMinutes)
        assertEquals(80.0 / 120.0, snap.categoryDistributions[0].ratio, 0.0001)

        // シートノック: 2回・合計80分・平均40.0分・最終 2026-11-20
        val knock = snap.menuStats.first { it.title == "シートノック" }
        assertEquals(2, knock.count)
        assertEquals(80, knock.totalMinutes)
        assertEquals(40.0, knock.averageMinutes, 0.0001)
        assertEquals("2026-11-20", knock.lastDate)
    }

    @Test
    fun calculate_expandsRotationStationsAndSupportsScopeFiltering() {
        val plans = listOf(
            PracticePlan(
                id = 1L,
                teamId = 1L,
                date = "2026-12-01",
                title = "午前練習",
                items = listOf(
                    PracticeItem(id = "1", title = "シートノック", category = "守備", durationMinutes = 30),
                    PracticeItem(
                        id = "2",
                        type = PracticeItemType.ROTATION,
                        title = "3班ローテーション",
                        category = "全体",
                        durationMinutes = 15,
                        rounds = 3,
                        stations = listOf(
                            RotationStation(id = "s1", title = "ティー打撃"),
                            RotationStation(id = "s2", title = "内野ノック"),
                            RotationStation(id = "s3", title = "走塁練習")
                        )
                    )
                )
            )
        )

        // すべて（ローテ展開）：通常1件(30分) + ローテ3ステーション(各15分 = 45分) = 75分
        val allSnap = PracticeAnalyticsCalculator.calculate(
            plans = plans,
            scope = PracticeAnalyticsScope.ALL_EXPANDED
        )
        assertEquals(75, allSnap.totalMinutes)
        assertEquals(4, allSnap.totalItemCount)
        assertTrue(allSnap.menuStats.any { it.title == "ティー打撃" && it.includesRotation && it.totalMinutes == 15 })
        assertFalse(allSnap.menuStats.any { it.title == "3班ローテーション" })

        // ローテ内のみ
        val rotOnly = PracticeAnalyticsCalculator.calculate(
            plans = plans,
            scope = PracticeAnalyticsScope.ROTATION_ONLY,
            excludedMenus = setOf("走塁練習")
        )
        assertEquals(30, rotOnly.totalMinutes)
        assertEquals(2, rotOnly.totalItemCount)
        assertFalse(rotOnly.menuStats.any { it.title == "シートノック" })
        assertFalse(rotOnly.menuStats.any { it.title == "走塁練習" })

        // 通常のみ
        val generalOnly = PracticeAnalyticsCalculator.calculate(
            plans = plans,
            scope = PracticeAnalyticsScope.GENERAL_ONLY
        )
        assertEquals(30, generalOnly.totalMinutes)
        assertEquals(1, generalOnly.totalItemCount)
        assertEquals("シートノック", generalOnly.menuStats.single().title)
    }

    @Test
    fun calculate_excludesCancelledPlansByDefaultAndIncludesWhenDisabled() {
        val plans = listOf(
            PracticePlan(
                id = 1L,
                teamId = 1L,
                date = "2026-12-01",
                title = "通常練習",
                isCancelled = false,
                items = listOf(
                    PracticeItem(id = "1", title = "シートノック", category = "守備", durationMinutes = 30)
                )
            ),
            PracticePlan(
                id = 2L,
                teamId = 1L,
                date = "2026-12-05",
                title = "雨天中止練習",
                isCancelled = true,
                items = listOf(
                    PracticeItem(id = "2", title = "フリー打撃", category = "攻撃", durationMinutes = 40)
                )
            )
        )

        // 既定（excludeCancelled = true）：中止計画は除外
        val excluded = PracticeAnalyticsCalculator.calculate(plans = plans)
        assertEquals(1, excluded.planCount)
        assertEquals(1, excluded.cancelledPlanCount)
        assertEquals(30, excluded.totalMinutes)
        assertFalse(excluded.menuStats.any { it.title == "フリー打撃" })

        // excludeCancelled = false：中止計画も含める
        val included = PracticeAnalyticsCalculator.calculate(plans = plans, excludeCancelled = false)
        assertEquals(2, included.planCount)
        assertEquals(1, included.cancelledPlanCount)
        assertEquals(70, included.totalMinutes)
        assertTrue(included.menuStats.any { it.title == "フリー打撃" })
    }

    @Test
    fun calculate_aggregatesCoachRotationAssignments() {
        val plans = listOf(
            PracticePlan(
                id = 1L,
                teamId = 1L,
                date = "2026-12-01",
                title = "午前練習",
                items = listOf(
                    PracticeItem(
                        id = "r1",
                        type = PracticeItemType.ROTATION,
                        title = "ローテ",
                        category = "全体",
                        durationMinutes = 15,
                        rounds = 2,
                        stations = listOf(
                            RotationStation(id = "s1", title = "ティー打撃", coachNames = listOf("田中コーチ", "佐藤コーチ")),
                            RotationStation(id = "s2", title = "内野ノック", coachName = "田中コーチ")
                        )
                    )
                )
            ),
            PracticePlan(
                id = 2L,
                teamId = 1L,
                date = "2026-12-08",
                title = "雨天中止",
                isCancelled = true,
                items = listOf(
                    PracticeItem(
                        id = "r2",
                        type = PracticeItemType.ROTATION,
                        title = "ローテ",
                        category = "全体",
                        durationMinutes = 20,
                        rounds = 1,
                        stations = listOf(
                            RotationStation(id = "s3", title = "走塁", coachNames = listOf("佐藤コーチ"))
                        )
                    )
                )
            )
        )

        val snap = PracticeAnalyticsCalculator.calculate(plans = plans)
        assertEquals(2, snap.coachRotationStats.size)

        val tanaka = snap.coachRotationStats.first { it.coachName == "田中コーチ" }
        assertEquals(2, tanaka.totalCount)
        assertEquals(30, tanaka.totalMinutes)
        assertEquals(2, tanaka.menus.size)

        val sato = snap.coachRotationStats.first { it.coachName == "佐藤コーチ" }
        assertEquals(1, sato.totalCount)
        assertEquals(15, sato.totalMinutes)
        assertEquals("ティー打撃", sato.menus.single().title)
        assertEquals(listOf("内野ノック"), sato.unassignedMenus)
    }

    @Test
    fun calculate_aggregatesMenuCoachAssignmentsAndUnassignedCoaches() {
        val plans = listOf(
            PracticePlan(
                id = 1L,
                teamId = 1L,
                date = "2026-12-01",
                title = "午前練習",
                items = listOf(
                    PracticeItem(
                        id = "r1",
                        type = PracticeItemType.ROTATION,
                        title = "ローテ",
                        category = "全体",
                        durationMinutes = 15,
                        rounds = 2,
                        stations = listOf(
                            RotationStation(id = "s1", title = "ティー打撃", coachNames = listOf("田中コーチ", "佐藤コーチ")),
                            RotationStation(id = "s2", title = "内野ノック", coachName = "田中コーチ")
                        )
                    )
                )
            )
        )

        val snap = PracticeAnalyticsCalculator.calculate(
            plans = plans,
            registeredCoachNames = listOf("田中コーチ", "佐藤コーチ", "鈴木コーチ")
        )

        // 登録済みだが未担当の鈴木コーチも対象に含まれる
        assertEquals(listOf("田中コーチ", "佐藤コーチ", "鈴木コーチ"), snap.allRotationCoachNames)
        val suzuki = snap.coachRotationStats.first { it.coachName == "鈴木コーチ" }
        assertEquals(0, suzuki.totalCount)
        assertEquals(2, suzuki.unassignedMenus.size)

        // メニュー軸の集計
        val tee = snap.menuCoachRotationStats.first { it.title == "ティー打撃" }
        assertEquals(2, tee.coaches.size)
        assertEquals(listOf("鈴木コーチ"), tee.unassignedCoaches)

        val knock = snap.menuCoachRotationStats.first { it.title == "内野ノック" }
        assertEquals(1, knock.coaches.size)
        assertEquals("田中コーチ", knock.coaches.single().coachName)
        assertEquals(listOf("佐藤コーチ", "鈴木コーチ"), knock.unassignedCoaches)
    }

    @Test
    fun calculate_normalizesCategoryKeysDeduplicatesStationCoachesAndCountsOnlyEffectivePlans() {
        val plans = listOf(
            PracticePlan(
                id = 1L,
                teamId = 1L,
                date = "2026-12-01",
                title = "通常練習",
                items = listOf(
                    PracticeItem(id = "1", title = "キャッチボール", category = "守備A", durationMinutes = 20),
                    PracticeItem(id = "2", title = "ノック", category = " 守備a ", durationMinutes = 30),
                    PracticeItem(
                        id = "3",
                        type = PracticeItemType.ROTATION,
                        title = "ローテ",
                        category = "全体",
                        durationMinutes = 15,
                        rounds = 2,
                        stations = listOf(
                            RotationStation(
                                id = "s1",
                                title = "ティー打撃",
                                coachNames = listOf("Tanakaコーチ", " tanakaコーチ ", "佐藤コーチ")
                            )
                        )
                    )
                )
            ),
            // 除外対象メニューのみの計画 → 有効アイテム0件なので planCount に含まれないこと
            PracticePlan(
                id = 2L,
                teamId = 1L,
                date = "2026-12-02",
                title = "休憩のみ計画",
                items = listOf(
                    PracticeItem(id = "4", title = "休憩", category = "休憩", durationMinutes = 15)
                )
            )
        )

        val snap = PracticeAnalyticsCalculator.calculate(
            plans = plans,
            excludedCategories = setOf("休憩")
        )

        // plan2 は除外後に有効アイテムが残らないため 1 件
        assertEquals(1, snap.planCount)

        // "守備A" と " 守備a " が normalizeKey で統合され、初回出現名 "守備A" を保持
        val defenseCats = snap.categoryDistributions.filter { it.category.startsWith("守備") }
        assertEquals(1, defenseCats.size)
        assertEquals("守備A", defenseCats.single().category)
        assertEquals(50, defenseCats.single().totalMinutes)
        assertEquals(2, defenseCats.single().itemCount)

        // 1ステーション内の同一コーチ重複（"Tanakaコーチ" / " tanakaコーチ "）は1回のみカウント
        val tanaka = snap.coachRotationStats.first { it.coachName == "Tanakaコーチ" }
        assertEquals(1, tanaka.totalCount)
        assertEquals(30, tanaka.totalMinutes)
    }

    @Test
    fun calculate_rotationWithoutStationsUsesDurationPlusRestTimesRounds() {
        val plans = listOf(
            PracticePlan(
                id = 10L,
                teamId = 1L,
                date = "2026-12-10",
                title = "ローテ練習",
                items = listOf(
                    PracticeItem(
                        id = "rot-empty",
                        type = PracticeItemType.ROTATION,
                        title = "未設定ローテ",
                        category = "全体",
                        durationMinutes = 12,
                        restBetweenRoundsMinutes = 3,
                        rounds = 3,
                        stations = emptyList()
                    )
                )
            )
        )

        val snap = PracticeAnalyticsCalculator.calculate(
            plans = plans,
            period = PracticeAnalyticsPeriod.ALL,
            scope = PracticeAnalyticsScope.ALL_EXPANDED
        )

        // 12 * 3 + 3 * (3 - 1) = 42分
        assertEquals(42, snap.totalMinutes)
        assertEquals(1, snap.totalItemCount)
        val stat = snap.menuStats.single()
        assertEquals("未設定ローテ", stat.title)
        assertEquals(42, stat.totalMinutes)
        assertTrue(stat.includesRotation)
    }

    @Test
    fun calculate_thisFiscalYearUsesCustomSeasonPeriodWhenConfigured() {
        val customSeason = TeamSeason(
            id = 1L,
            teamId = 1L,
            name = "変則シーズン",
            fiscalYear = 2026,
            startYearMonth = "2026-09",
            endYearMonth = "2027-02",
            isCurrent = true
        )
        val plans = listOf(
            PracticePlan(
                id = 1L,
                teamId = 1L,
                date = "2026-08-31",
                title = "期間前",
                items = listOf(PracticeItem(id = "a", title = "期間前メニュー", category = "守備", durationMinutes = 20))
            ),
            PracticePlan(
                id = 2L,
                teamId = 1L,
                date = "2026-09-01",
                title = "期間開始日",
                items = listOf(PracticeItem(id = "b", title = "対象メニュー1", category = "守備", durationMinutes = 30))
            ),
            PracticePlan(
                id = 3L,
                teamId = 1L,
                date = "2027-02-28",
                title = "期間終了日",
                items = listOf(PracticeItem(id = "c", title = "対象メニュー2", category = "攻撃", durationMinutes = 40))
            ),
            PracticePlan(
                id = 4L,
                teamId = 1L,
                date = "2027-03-01",
                title = "期間後",
                items = listOf(PracticeItem(id = "d", title = "期間後メニュー", category = "攻撃", durationMinutes = 50))
            )
        )

        val snap = PracticeAnalyticsCalculator.calculate(
            plans = plans,
            period = PracticeAnalyticsPeriod.THIS_FISCAL_YEAR,
            currentSeason = customSeason
        )

        assertEquals(2, snap.planCount)
        assertEquals(70, snap.totalMinutes)
        assertEquals(listOf("対象メニュー2", "対象メニュー1"), snap.menuStats.map { it.title })
    }

    @Test
    fun calculate_thisFiscalYear_janToDecSeasonIncludesJanToMarAndDecAndFallbacksWhenUnset() {
        val janToDecSeason = TeamSeason(
            id = 2L,
            teamId = 1L,
            name = "2026年カレンダー年度",
            fiscalYear = 2026,
            startYearMonth = "2026-01",
            endYearMonth = "2026-12",
            isCurrent = true
        )
        val plans = listOf(
            PracticePlan(
                id = 10L,
                teamId = 1L,
                date = "2025-12-31",
                title = "前年末",
                items = listOf(PracticeItem(id = "p0", title = "前年末メニュー", category = "全体", durationMinutes = 15))
            ),
            PracticePlan(
                id = 11L,
                teamId = 1L,
                date = "2026-01-15",
                title = "1月練習",
                items = listOf(PracticeItem(id = "p1", title = "1月メニュー", category = "守備", durationMinutes = 20))
            ),
            PracticePlan(
                id = 12L,
                teamId = 1L,
                date = "2026-03-20",
                title = "3月練習",
                items = listOf(PracticeItem(id = "p2", title = "3月メニュー", category = "攻撃", durationMinutes = 30))
            ),
            PracticePlan(
                id = 13L,
                teamId = 1L,
                date = "2026-12-20",
                title = "12月練習",
                items = listOf(PracticeItem(id = "p3", title = "12月メニュー", category = "走塁", durationMinutes = 40))
            ),
            PracticePlan(
                id = 14L,
                teamId = 1L,
                date = "2026/12/31",
                title = "12月末スラッシュ",
                items = listOf(PracticeItem(id = "p4", title = "12月末メニュー", category = "全体", durationMinutes = 10))
            ),
            PracticePlan(
                id = 15L,
                teamId = 1L,
                date = "2027-01-05",
                title = "翌年1月",
                items = listOf(PracticeItem(id = "p5", title = "翌年メニュー", category = "全体", durationMinutes = 25))
            )
        )
        val todayCal = java.util.Calendar.getInstance().apply { set(2026, java.util.Calendar.DECEMBER, 20) }

        val snapCustom = PracticeAnalyticsCalculator.calculate(
            plans = plans,
            period = PracticeAnalyticsPeriod.THIS_FISCAL_YEAR,
            todayCalendar = todayCal,
            currentSeason = janToDecSeason
        )
        assertEquals(4, snapCustom.planCount)
        assertEquals(100, snapCustom.totalMinutes)
        assertEquals(
            setOf("1月メニュー", "3月メニュー", "12月メニュー", "12月末メニュー"),
            snapCustom.menuStats.map { it.title }.toSet()
        )

        // 開始・終了年月が未設定の場合は従来の4月〜翌3月（2026-04-01〜2027-03-31）にフォールバック
        val unsetSeason = janToDecSeason.copy(startYearMonth = null, endYearMonth = null)
        val snapFallback = PracticeAnalyticsCalculator.calculate(
            plans = plans,
            period = PracticeAnalyticsPeriod.THIS_FISCAL_YEAR,
            todayCalendar = todayCal,
            currentSeason = unsetSeason
        )
        assertEquals(3, snapFallback.planCount)
        assertEquals(75, snapFallback.totalMinutes)
        assertEquals(
            setOf("12月メニュー", "12月末メニュー", "翌年メニュー"),
            snapFallback.menuStats.map { it.title }.toSet()
        )
    }

    @Test
    fun calculate_rotationWithoutStations_usesRestRoundsMinusOne() {
        val plans = listOf(
            PracticePlan(
                id = 10L,
                teamId = 1L,
                date = "2026-12-10",
                title = "ローテ練習",
                items = listOf(
                    PracticeItem(
                        id = "rot-empty",
                        type = PracticeItemType.ROTATION,
                        title = "未設定ローテ",
                        category = "打撃",
                        durationMinutes = 15,
                        rounds = 3,
                        restBetweenRoundsMinutes = 5,
                        stations = emptyList()
                    )
                )
            )
        )
        val snap = PracticeAnalyticsCalculator.calculate(plans = plans)
        assertEquals(55, snap.totalMinutes)
    }

    @Test
    fun calculate_emptyPlans_returnsZeroSummaryWithoutCrash() {
        val snapshot = PracticeAnalyticsCalculator.calculate(plans = emptyList())
        assertEquals(0, snapshot.planCount)
        assertEquals(0, snapshot.totalMinutes)
        assertTrue(snapshot.categoryDistributions.isEmpty())
    }
}
