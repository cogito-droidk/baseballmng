package com.example.baseballscoresheet.ui.practice

import com.example.baseballscoresheet.data.DefaultDataRepository
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.InMemoryPracticeMigrationStore
import com.example.baseballscoresheet.data.PracticeItem
import com.example.baseballscoresheet.data.PracticeItemType
import com.example.baseballscoresheet.data.PracticePlan
import com.example.baseballscoresheet.data.RotationGroup
import com.example.baseballscoresheet.data.RotationStationTemplate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PracticePlanEditViewModelTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    private suspend fun createRepo(): DefaultDataRepository {
        val repo = DefaultDataRepository(
            baseDir = tempFolder.newFolder("practice_vm"),
            migrationStore = InMemoryPracticeMigrationStore(version = 4)
        )
        repo.awaitInitialized()
        return repo
    }

    @Test
    fun calculateItemTimes_accountsForGeneralAndRotationRestMinutes() = runBlocking {
        val repo = createRepo()
        val vm = PracticePlanEditViewModel(repo)
        val items = listOf(
            PracticeItem(id = "1", type = PracticeItemType.GENERAL, title = "アップ", durationMinutes = 20),
            PracticeItem(
                id = "2",
                type = PracticeItemType.ROTATION,
                title = "ローテ",
                durationMinutes = 10,
                rounds = 3,
                restBetweenRoundsMinutes = 2
            ),
            PracticeItem(id = "3", type = PracticeItemType.GENERAL, title = "ダウン", durationMinutes = 15)
        )

        val times = vm.calculateItemTimes("09:00", items)
        assertEquals(
            listOf(
                "09:00" to "09:20",
                "09:20" to "09:54", // 10 * 3 + 2 * (3 - 1) = 34分
                "09:54" to "10:09"
            ),
            times
        )
    }

    @Test
    fun buildSuggestedLocations_deduplicatesAndFallsBackWhenEmpty() = runBlocking {
        val repo = createRepo()
        val vm = PracticePlanEditViewModel(repo)

        val defaults = vm.buildSuggestedLocations(emptyList(), emptyList())
        assertTrue(defaults.contains("本拠地グラウンド"))

        val plans = listOf(
            PracticePlan(id = 1L, teamId = 1L, date = "2026-05-01", title = "A", location = " 市民球場 "),
            PracticePlan(id = 2L, teamId = 1L, date = "2026-05-02", title = "B", location = "市民球場")
        )
        val games = listOf(
            Game(id = 1L, date = "2026-05-03", homeTeamId = 1L, visitorTeamId = 2L, location = "河川敷", memo = "")
        )
        assertEquals(listOf("市民球場", "河川敷"), vm.buildSuggestedLocations(plans, games))
        assertEquals(
            listOf("登録グラウンド", "市民球場", "河川敷"),
            vm.buildSuggestedLocations(
                practicePlans = plans,
                games = games,
                savedLocations = listOf(" 登録グラウンド ", "市民球場", "")
            )
        )
    }

    @Test
    fun buildPresetItem_createsTwoTeamAndInheritsRotationGroups() = runBlocking {
        val repo = createRepo()
        val vm = PracticePlanEditViewModel(repo)

        val twoTeam = vm.buildPresetItem(
            title = "紅白戦",
            duration = 60,
            category = "試合",
            type = PracticeItemType.TWO_TEAM,
            rounds = 1,
            restMinutes = 0,
            notes = "",
            participatingCoaches = listOf("山田監督", "佐藤コーチ"),
            participatingPlayerIds = listOf(1L, 2L, 3L, 4L, 5L),
            guestPlayerNames = listOf("体験1", "体験2"),
            rotationStationTemplates = emptyList(),
            existingItems = emptyList()
        )
        assertEquals(listOf(1L, 2L, 3L), twoTeam.groups[0].playerIds)
        assertEquals(listOf(4L, 5L), twoTeam.groups[1].playerIds)
        assertEquals(listOf("体験1"), twoTeam.groups[0].customPlayerNames)
        assertEquals(listOf("体験2"), twoTeam.groups[1].customPlayerNames)

        val existingRot = PracticeItem(
            id = "rot-prev",
            type = PracticeItemType.ROTATION,
            title = "前回ローテ",
            rounds = 2,
            groups = listOf(
                RotationGroup("A班", listOf(10L, 11L)),
                RotationGroup("B班", listOf(12L, 13L))
            )
        )
        val nextRot = vm.buildPresetItem(
            title = "守備ローテ",
            duration = 10,
            category = "守備",
            type = PracticeItemType.ROTATION,
            rounds = 2,
            restMinutes = 2,
            notes = "",
            participatingCoaches = listOf("山田監督"),
            participatingPlayerIds = emptyList(),
            guestPlayerNames = emptyList(),
            rotationStationTemplates = listOf(
                RotationStationTemplate(1L, "ゴロ基礎", "守備", "内野", "説明")
            ),
            existingItems = listOf(existingRot)
        )
        assertEquals("ゴロ基礎", nextRot.stations.first().title)
        assertEquals(listOf(10L, 11L), nextRot.groups[0].playerIds)
        assertEquals(listOf(12L, 13L), nextRot.groups[1].playerIds)
    }

    @Test
    fun savePlan_persistsToRepository() = runBlocking {
        val repo = createRepo()
        val myTeamId = repo.teams.value.first { it.isMyTeam }.id
        val vm = PracticePlanEditViewModel(repo)
        val plan = PracticePlan(id = 7001L, teamId = myTeamId, date = "2026-06-15", title = "午前強化練習")

        vm.savePlan(plan)

        assertTrue(repo.practicePlans.value.any { it.id == 7001L && it.title == "午前強化練習" })
    }

    @Test
    fun parseTimeToCalendar_fallsBackTo0900ForOutOfRangeValues() {
        assertEquals("09:00", PracticePlanEditViewModel.formatCalTime(PracticePlanEditViewModel.parseTimeToCalendar("25:00")))
        assertEquals("09:00", PracticePlanEditViewModel.formatCalTime(PracticePlanEditViewModel.parseTimeToCalendar("9:90")))
        assertEquals("09:00", PracticePlanEditViewModel.formatCalTime(PracticePlanEditViewModel.parseTimeToCalendar("-1:30")))
        assertEquals("14:35", PracticePlanEditViewModel.formatCalTime(PracticePlanEditViewModel.parseTimeToCalendar("14:35")))
    }

    @Test
    fun calculateItemTimes_andBuildPresetItem_clampNegativeValuesSafely() = runBlocking {
        val repo = createRepo()
        val vm = PracticePlanEditViewModel(repo)
        val times = vm.calculateItemTimes(
            startTime = "09:00",
            items = listOf(
                PracticeItem(
                    id = "neg-1",
                    title = "負時間テスト",
                    type = PracticeItemType.ROTATION,
                    durationMinutes = 10,
                    restBetweenRoundsMinutes = -5,
                    rounds = 2
                )
            )
        )
        assertEquals("09:00" to "09:20", times.single())

        val zeroRoundRot = vm.buildPresetItem(
            title = "ローテ",
            category = "打撃",
            duration = 10,
            type = PracticeItemType.ROTATION,
            rounds = 0,
            restMinutes = 0,
            notes = "",
            participatingCoaches = emptyList(),
            participatingPlayerIds = emptyList(),
            guestPlayerNames = emptyList(),
            rotationStationTemplates = emptyList(),
            existingItems = emptyList()
        )
        assertEquals(1, zeroRoundRot.rounds)
        assertEquals(1, zeroRoundRot.stations.size)
        assertEquals(1, zeroRoundRot.groups.size)
    }

    @Test
    fun buildPresetItem_rotationFiltersExcludedPlayersAndGuests() = runBlocking {
        val repo = createRepo()
        val vm = PracticePlanEditViewModel(repo)
        val existingRot = PracticeItem(
            id = "rot-existing",
            type = PracticeItemType.ROTATION,
            title = "前回ローテ",
            category = "打撃",
            durationMinutes = 10,
            rounds = 2,
            groups = listOf(
                RotationGroup("A班", playerIds = listOf(1L, 2L), customPlayerNames = listOf("ゲストA", "除外ゲスト")),
                RotationGroup("B班", playerIds = listOf(3L, 4L), customPlayerNames = emptyList())
            )
        )
        val added = vm.buildPresetItem(
            title = "ローテ",
            category = "打撃",
            duration = 10,
            type = PracticeItemType.ROTATION,
            rounds = 2,
            restMinutes = 0,
            notes = "",
            participatingCoaches = emptyList(),
            participatingPlayerIds = listOf(1L, 3L),
            guestPlayerNames = listOf("ゲストA"),
            rotationStationTemplates = emptyList(),
            existingItems = listOf(existingRot)
        )
        assertEquals(listOf(1L), added.groups[0].playerIds)
        assertEquals(listOf("ゲストA"), added.groups[0].customPlayerNames)
        assertEquals(listOf(3L), added.groups[1].playerIds)
    }
}
