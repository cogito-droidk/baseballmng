package com.example.baseballscoresheet.ui.stats

import com.example.baseballscoresheet.data.DefaultDataRepository
import com.example.baseballscoresheet.data.EraRunBasis
import com.example.baseballscoresheet.data.InMemoryPracticeMigrationStore
import com.example.baseballscoresheet.data.ManualBatterLine
import com.example.baseballscoresheet.data.ManualPitcherLine
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.StatsGameTypeFilter
import com.example.baseballscoresheet.data.StatsPeriodFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TeamStatsViewModelFilterSortTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    private suspend fun setupRepoAndVm(dirName: String): Triple<DefaultDataRepository, TeamStatsViewModel, CoroutineScope> {
        val repo = DefaultDataRepository(
            baseDir = tempFolder.newFolder(dirName),
            migrationStore = InMemoryPracticeMigrationStore(version = 4)
        )
        repo.awaitInitialized()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val vm = TeamStatsViewModel(repo, scope)
        vm.uiState.first { it.snapshot.myTeam != null }
        vm.setPeriod(StatsPeriodFilter.ALL)
        vm.uiState.first { it.filter.period == StatsPeriodFilter.ALL }
        return Triple(repo, vm, scope)
    }

    private suspend fun insertPlayers(repo: DefaultDataRepository, vm: TeamStatsViewModel, players: List<Player>) {
        players.forEach { repo.insertPlayer(it) }
        val expectedIds = players.map { it.id }.toSet()
        vm.uiState.first { state ->
            val loadedIds = state.myPlayers.map { it.id }.toSet()
            expectedIds.all { it in loadedIds }
        }
    }

    private fun requireMyTeamId(vm: TeamStatsViewModel): Long {
        val myTeam = vm.uiState.value.snapshot.myTeam
        assertNotNull(myTeam)
        return myTeam?.id ?: error("myTeam is null")
    }

    @Test
    fun batterSort_avgOpsRispAvg_keepsNullValuesAtEndInBothOrders() = runBlocking {
        val (repo, vm, scope) = setupRepoAndVm("filter_sort_batter")
        try {
            val myTeamId = requireMyTeamId(vm)
            val highAvg = Player(1001L, myTeamId, "高打率", "こうだりつ", 1, "右投右打")
            val lowAvg = Player(1002L, myTeamId, "低打率", "ていだりつ", 2, "右投右打")
            val walkOnly = Player(1003L, myTeamId, "四球のみ", "しきゅうのみ", 3, "右投右打")
            insertPlayers(repo, vm, listOf(highAvg, lowAvg, walkOnly))

            val ok = vm.saveManualGame(
                date = "2026-05-01",
                opponentTeamId = null,
                newOpponentName = "ソート相手B",
                myTeamScore = 5,
                opponentScore = 2,
                gameType = StatsGameTypeFilter.REGULAR,
                memo = "",
                batterLines = listOf(
                    // 打数4 安打3 (単打2, 本塁打1) -> AVG=0.750, SLG=1.500, OBP=0.750, OPS=2.250
                    ManualBatterLine(playerId = highAvg.id, pa = 4, singles = 2, homeRuns = 1),
                    // 打数4 安打1 (単打1) -> AVG=0.250, SLG=0.250, OBP=0.250, OPS=0.500
                    ManualBatterLine(playerId = lowAvg.id, pa = 4, singles = 1),
                    // 打席5 四球5 -> 打数0 のため AVG/SLG/OPS は null（PA は最大）
                    ManualBatterLine(playerId = walkOnly.id, pa = 5, walks = 5)
                ),
                pitcherLines = emptyList()
            )
            assertTrue(ok)
            vm.uiState.first { it.filteredBatters.size == 3 }

            // AVG 降順 -> 昇順
            vm.toggleBatterSort(BatterSortKey.AVG)
            val avgDesc = vm.uiState.first { it.batterSortKey == BatterSortKey.AVG && it.batterSortDesc }
            assertEquals(listOf(highAvg.id, lowAvg.id, walkOnly.id), avgDesc.filteredBatters.map { it.playerId })
            assertNull(avgDesc.filteredBatters.last().avg)

            vm.toggleBatterSort(BatterSortKey.AVG)
            val avgAsc = vm.uiState.first { it.batterSortKey == BatterSortKey.AVG && !it.batterSortDesc }
            assertEquals(listOf(lowAvg.id, highAvg.id, walkOnly.id), avgAsc.filteredBatters.map { it.playerId })
            assertNull(avgAsc.filteredBatters.last().avg)

            // OPS 降順 -> 昇順
            vm.toggleBatterSort(BatterSortKey.OPS)
            val opsDesc = vm.uiState.first { it.batterSortKey == BatterSortKey.OPS && it.batterSortDesc }
            assertEquals(listOf(highAvg.id, lowAvg.id, walkOnly.id), opsDesc.filteredBatters.map { it.playerId })
            assertNull(opsDesc.filteredBatters.last().ops)

            vm.toggleBatterSort(BatterSortKey.OPS)
            val opsAsc = vm.uiState.first { it.batterSortKey == BatterSortKey.OPS && !it.batterSortDesc }
            assertEquals(listOf(lowAvg.id, highAvg.id, walkOnly.id), opsAsc.filteredBatters.map { it.playerId })
            assertNull(opsAsc.filteredBatters.last().ops)

            // RISP_AVG 降順 -> 昇順（全員 null でも安定して破綻せず PA 降順タイブレークを維持）
            vm.toggleBatterSort(BatterSortKey.RISP_AVG)
            val rispDesc = vm.uiState.first { it.batterSortKey == BatterSortKey.RISP_AVG && it.batterSortDesc }
            assertTrue(rispDesc.filteredBatters.all { it.rispAvg == null })
            assertEquals(walkOnly.id, rispDesc.filteredBatters.first().playerId)

            vm.toggleBatterSort(BatterSortKey.RISP_AVG)
            val rispAsc = vm.uiState.first { it.batterSortKey == BatterSortKey.RISP_AVG && !it.batterSortDesc }
            assertTrue(rispAsc.filteredBatters.all { it.rispAvg == null })
            assertEquals(walkOnly.id, rispAsc.filteredBatters.first().playerId)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun pitcherSort_eraWhipKbb_keepsNullValuesAtEndInBothOrders() = runBlocking {
        val (repo, vm, scope) = setupRepoAndVm("filter_sort_pitcher")
        try {
            val myTeamId = requireMyTeamId(vm)
            val ace = Player(2001L, myTeamId, "エース", "えーす", 11, "右投右打")
            val rough = Player(2002L, myTeamId, "打たれ投手", "うたれ", 12, "右投右打")
            val noOuts = Player(2003L, myTeamId, "アウトなし", "あうとなし", 13, "左投左打")
            insertPlayers(repo, vm, listOf(ace, rough, noOuts))

            val ok = vm.saveManualGame(
                date = "2026-05-02",
                opponentTeamId = null,
                newOpponentName = "ソート相手P",
                myTeamScore = 3,
                opponentScore = 5,
                gameType = StatsGameTypeFilter.REGULAR,
                memo = "",
                batterLines = emptyList(),
                pitcherLines = listOf(
                    // 3回(9アウト) 失点1 自責1 被安打1 与四球0 奪三振4 -> ERA良, WHIP良, K/BB=null
                    ManualPitcherLine(
                        playerId = ace.id,
                        outsRecorded = 9,
                        hitsAllowed = 1,
                        runsAllowed = 1,
                        earnedRuns = 1,
                        strikeouts = 4,
                        walks = 0
                    ),
                    // 3回(9アウト) 失点4 自責4 被安打5 与四球2 奪三振2 -> ERA悪, WHIP悪, K/BB=1.0
                    ManualPitcherLine(
                        playerId = rough.id,
                        outsRecorded = 9,
                        hitsAllowed = 5,
                        runsAllowed = 4,
                        earnedRuns = 4,
                        strikeouts = 2,
                        walks = 2
                    ),
                    // 0アウト 与四球1 -> ERA=null, WHIP=null, K/BB=0.0
                    ManualPitcherLine(
                        playerId = noOuts.id,
                        outsRecorded = 0,
                        runsAllowed = 1,
                        earnedRuns = 1,
                        strikeouts = 0,
                        walks = 1
                    )
                )
            )
            assertTrue(ok)
            vm.uiState.first { it.filteredPitchers.size == 3 }

            // ERA 初回は昇順（低い順）-> 2回目は降順
            vm.togglePitcherSort(PitcherSortKey.ERA)
            val eraAsc = vm.uiState.first { it.pitcherSortKey == PitcherSortKey.ERA && !it.pitcherSortDesc }
            assertEquals(listOf(ace.id, rough.id, noOuts.id), eraAsc.filteredPitchers.map { it.playerId })
            assertNull(eraAsc.filteredPitchers.last().era)

            vm.togglePitcherSort(PitcherSortKey.ERA)
            val eraDesc = vm.uiState.first { it.pitcherSortKey == PitcherSortKey.ERA && it.pitcherSortDesc }
            assertEquals(listOf(rough.id, ace.id, noOuts.id), eraDesc.filteredPitchers.map { it.playerId })
            assertNull(eraDesc.filteredPitchers.last().era)

            // WHIP 初回は昇順 -> 2回目は降順
            vm.togglePitcherSort(PitcherSortKey.WHIP)
            val whipAsc = vm.uiState.first { it.pitcherSortKey == PitcherSortKey.WHIP && !it.pitcherSortDesc }
            assertEquals(listOf(ace.id, rough.id, noOuts.id), whipAsc.filteredPitchers.map { it.playerId })
            assertNull(whipAsc.filteredPitchers.last().whip)

            vm.togglePitcherSort(PitcherSortKey.WHIP)
            val whipDesc = vm.uiState.first { it.pitcherSortKey == PitcherSortKey.WHIP && it.pitcherSortDesc }
            assertEquals(listOf(rough.id, ace.id, noOuts.id), whipDesc.filteredPitchers.map { it.playerId })
            assertNull(whipDesc.filteredPitchers.last().whip)

            // K/BB 初回は降順 -> 2回目は昇順（walks == 0 の ace は常に末尾）
            vm.togglePitcherSort(PitcherSortKey.K_BB)
            val kbbDesc = vm.uiState.first { it.pitcherSortKey == PitcherSortKey.K_BB && it.pitcherSortDesc }
            assertEquals(listOf(rough.id, noOuts.id, ace.id), kbbDesc.filteredPitchers.map { it.playerId })
            assertNull(kbbDesc.filteredPitchers.last().kPerBb)

            vm.togglePitcherSort(PitcherSortKey.K_BB)
            val kbbAsc = vm.uiState.first { it.pitcherSortKey == PitcherSortKey.K_BB && !it.pitcherSortDesc }
            assertEquals(listOf(noOuts.id, rough.id, ace.id), kbbAsc.filteredPitchers.map { it.playerId })
            assertNull(kbbAsc.filteredPitchers.last().kPerBb)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun qualificationFilters_filterBattersAndPitchersByThreshold() = runBlocking {
        val (repo, vm, scope) = setupRepoAndVm("filter_sort_qual")
        try {
            val myTeamId = requireMyTeamId(vm)
            val bQual = Player(3001L, myTeamId, "規定打者", "きていだしゃ", 1, "右投右打")
            val bShort = Player(3002L, myTeamId, "不足打者", "ふそくだしゃ", 2, "右投右打")
            val pQual = Player(3011L, myTeamId, "規定投手", "きていとうしゅ", 11, "右投右打")
            val pShort = Player(3012L, myTeamId, "不足投手", "ふそくとうしゅ", 12, "右投右打")
            insertPlayers(repo, vm, listOf(bQual, bShort, pQual, pShort))

            // 規定係数を明確な値（打席: 2.0/試合, 投球回: 1.0/試合）に設定
            vm.updateQualificationFactors(paFactor = 2.0, inningsFactor = 1.0)
            vm.uiState.first { it.qualifiedPaFactor == 2.0 && it.qualifiedInningsFactor == 1.0 }

            // 2試合保存 -> 規定打席 = ceil(2 * 2.0) = 4, 規定投球回 = round(2 * 1.0 * 3) = 6アウト(2回)
            vm.saveManualGame(
                date = "2026-05-10",
                opponentTeamId = null,
                newOpponentName = "規定相手A",
                myTeamScore = 4,
                opponentScore = 1,
                gameType = StatsGameTypeFilter.REGULAR,
                memo = "",
                batterLines = listOf(
                    ManualBatterLine(playerId = bQual.id, pa = 2, singles = 1),
                    ManualBatterLine(playerId = bShort.id, pa = 2, singles = 1)
                ),
                pitcherLines = listOf(
                    ManualPitcherLine(playerId = pQual.id, outsRecorded = 4),
                    ManualPitcherLine(playerId = pShort.id, outsRecorded = 3)
                )
            )
            vm.saveManualGame(
                date = "2026-05-11",
                opponentTeamId = null,
                newOpponentName = "規定相手B",
                myTeamScore = 3,
                opponentScore = 2,
                gameType = StatsGameTypeFilter.REGULAR,
                memo = "",
                batterLines = listOf(
                    ManualBatterLine(playerId = bQual.id, pa = 2, singles = 1)
                ),
                pitcherLines = listOf(
                    ManualPitcherLine(playerId = pQual.id, outsRecorded = 2)
                )
            )
            vm.uiState.first { it.snapshot.filteredGameCount == 2 }

            // 打者 QUALIFIED (4打席以上): bQual(4打席, 2試合) のみ
            vm.setBatterQualification(BatterQualificationFilter(mode = BatterQualificationFilter.Mode.QUALIFIED))
            val bQualState = vm.uiState.first { it.batterQualification.mode == BatterQualificationFilter.Mode.QUALIFIED }
            assertEquals(listOf(bQual.id), bQualState.filteredBatters.map { it.playerId })

            // 打者 CUSTOM (1試合・3打席以上): bQual のみ
            vm.setBatterQualification(
                BatterQualificationFilter(
                    mode = BatterQualificationFilter.Mode.CUSTOM,
                    minGames = 1,
                    minPa = 3
                )
            )
            val bCustomState = vm.uiState.first { it.batterQualification.mode == BatterQualificationFilter.Mode.CUSTOM }
            assertEquals(listOf(bQual.id), bCustomState.filteredBatters.map { it.playerId })

            // 打者 CUSTOM (0, 0) -> ALL に正規化
            vm.setBatterQualification(
                BatterQualificationFilter(
                    mode = BatterQualificationFilter.Mode.CUSTOM,
                    minGames = 0,
                    minPa = 0
                )
            )
            val bAllState = vm.uiState.first { it.batterQualification.mode == BatterQualificationFilter.Mode.ALL }
            assertEquals(2, bAllState.filteredBatters.size)

            // 投手 QUALIFIED (6アウト=2回以上): pQual(6アウト, 2登板) のみ
            vm.setPitcherQualification(PitcherQualificationFilter(mode = PitcherQualificationFilter.Mode.QUALIFIED))
            val pQualState = vm.uiState.first { it.pitcherQualification.mode == PitcherQualificationFilter.Mode.QUALIFIED }
            assertEquals(listOf(pQual.id), pQualState.filteredPitchers.map { it.playerId })

            // 投手 CUSTOM (2登板・1回以上): pQual のみ
            vm.setPitcherQualification(
                PitcherQualificationFilter(
                    mode = PitcherQualificationFilter.Mode.CUSTOM,
                    minGames = 2,
                    minInnings = 1
                )
            )
            val pCustomState = vm.uiState.first { it.pitcherQualification.mode == PitcherQualificationFilter.Mode.CUSTOM }
            assertEquals(listOf(pQual.id), pCustomState.filteredPitchers.map { it.playerId })

            // 投手 CUSTOM (0, 0) -> ALL に正規化
            vm.setPitcherQualification(
                PitcherQualificationFilter(
                    mode = PitcherQualificationFilter.Mode.CUSTOM,
                    minGames = 0,
                    minInnings = 0
                )
            )
            val pAllState = vm.uiState.first { it.pitcherQualification.mode == PitcherQualificationFilter.Mode.ALL }
            assertEquals(2, pAllState.filteredPitchers.size)
            assertFalse(pAllState.pitcherQualification.isActive)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun recentGamesLimit_aggregatesOnlyMostRecentNGames() = runBlocking {
        val (repo, vm, scope) = setupRepoAndVm("filter_sort_recent")
        try {
            val myTeamId = requireMyTeamId(vm)
            val batter = Player(4001L, myTeamId, "直近打者", "ちょっきんだしゃ", 5, "右投右打")
            insertPlayers(repo, vm, listOf(batter))

            val games = listOf(
                "2026-04-01" to 1,
                "2026-04-02" to 2,
                "2026-04-03" to 3,
                "2026-04-04" to 4
            )
            for ((date, hits) in games) {
                vm.saveManualGame(
                    date = date,
                    opponentTeamId = null,
                    newOpponentName = "直近相手_$date",
                    myTeamScore = hits,
                    opponentScore = 0,
                    gameType = StatsGameTypeFilter.REGULAR,
                    memo = "",
                    batterLines = listOf(ManualBatterLine(playerId = batter.id, pa = 4, singles = hits)),
                    pitcherLines = emptyList()
                )
            }
            vm.uiState.first { it.snapshot.filteredGameCount == 4 }

            // 直近2試合 (2026-04-03: 3安打, 2026-04-04: 4安打 -> 計7安打, 8打席)
            vm.setRecentGamesLimit(2)
            val recent2 = vm.uiState.first { it.filter.recentGamesLimit == 2 }
            assertEquals(2, recent2.snapshot.filteredGameCount)
            val recent2Batter = recent2.filteredBatters.firstOrNull { it.playerId == batter.id }
            assertNotNull(recent2Batter)
            assertEquals(8, recent2Batter?.pa)
            assertEquals(7, recent2Batter?.hits)

            // 0 以下を指定すると null（全試合）へ正規化
            vm.setRecentGamesLimit(0)
            val allAgain = vm.uiState.first { it.filter.recentGamesLimit == null }
            assertEquals(4, allAgain.snapshot.filteredGameCount)
            val allBatter = allAgain.filteredBatters.firstOrNull { it.playerId == batter.id }
            assertNotNull(allBatter)
            assertEquals(16, allBatter?.pa)
            assertEquals(10, allBatter?.hits)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun eraRunBasis_switchesPitcherEraBetweenRunsAllowedAndEarnedRuns() = runBlocking {
        val (repo, vm, scope) = setupRepoAndVm("filter_sort_era_basis")
        try {
            val myTeamId = requireMyTeamId(vm)
            val pitcher = Player(5001L, myTeamId, "防御率テスト投手", "ぼうぎょりつ", 18, "右投右打")
            insertPlayers(repo, vm, listOf(pitcher))

            vm.setBaseInnings(5)
            vm.saveManualGame(
                date = "2026-05-20",
                opponentTeamId = null,
                newOpponentName = "防御率相手",
                myTeamScore = 2,
                opponentScore = 3,
                gameType = StatsGameTypeFilter.REGULAR,
                memo = "",
                batterLines = emptyList(),
                pitcherLines = listOf(
                    // 3回(9アウト), 失点3, 自責点1, 5回制
                    ManualPitcherLine(
                        playerId = pitcher.id,
                        outsRecorded = 9,
                        runsAllowed = 3,
                        earnedRuns = 1
                    )
                )
            )
            vm.uiState.first { it.filteredPitchers.size == 1 && it.filter.baseInnings == 5 }

            // 失点ベース: 3 * 5 / 3.0 = 5.0
            vm.setEraRunBasis(EraRunBasis.RUNS_ALLOWED)
            val raState = vm.uiState.first { it.filter.eraRunBasis == EraRunBasis.RUNS_ALLOWED }
            val raEra = raState.filteredPitchers.first().era
            assertNotNull(raEra)
            assertEquals(5.0, raEra ?: -1.0, 1e-6)

            // 自責点ベース: 1 * 5 / 3.0 = 1.666666...
            vm.setEraRunBasis(EraRunBasis.EARNED_RUNS)
            val erState = vm.uiState.first { it.filter.eraRunBasis == EraRunBasis.EARNED_RUNS }
            val erEra = erState.filteredPitchers.first().era
            assertNotNull(erEra)
            assertEquals(5.0 / 3.0, erEra ?: -1.0, 1e-6)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun thisFiscalYear_usesCurrentSeasonExplicitYearMonthRangeForLegacyGames() = runBlocking {
        val (repo, vm, scope) = setupRepoAndVm("filter_sort_season_period")
        try {
            val myTeamId = requireMyTeamId(vm)
            val oppTeam = com.example.baseballscoresheet.data.Team(
                id = 6001L,
                name = "年度フィルタ相手",
                abbreviation = "年相",
                isMyTeam = false
            )
            val batter = Player(6002L, myTeamId, "年度テスト打者", "ねんどてすと", 7, "右投右打")
            repo.insertTeam(oppTeam)
            insertPlayers(repo, vm, listOf(batter))

            val oldSeason = repo.createSeason(
                teamId = myTeamId,
                name = "旧年度",
                fiscalYear = 2025,
                setAsCurrent = false
            )
            val currentSeason = repo.createSeason(
                teamId = myTeamId,
                name = "2026年度",
                fiscalYear = 2026,
                setAsCurrent = true,
                startYearMonth = "2026-01",
                endYearMonth = "2026-12"
            )

            fun game(id: Long, date: String, seasonId: Long?) = com.example.baseballscoresheet.data.Game(
                id = id,
                date = date,
                homeTeamId = myTeamId,
                visitorTeamId = oppTeam.id,
                location = "",
                memo = "",
                isFinished = true,
                seasonId = seasonId,
                manualStats = com.example.baseballscoresheet.data.ManualGameStats(
                    myTeamScore = 4,
                    opponentScore = 2,
                    batterLines = listOf(ManualBatterLine(playerId = batter.id, pa = 3, singles = 1))
                )
            )

            // seasonId = null の既存試合（従来4月〜翌3月だと範囲外の2月）
            repo.insertGame(game(id = 8001L, date = "2026-02-10", seasonId = null))
            // 旧年度 seasonId 付きの既存試合（終了月 2026-12 の試合）
            repo.insertGame(game(id = 8002L, date = "2026-12-20", seasonId = oldSeason.id))
            // 期間外の試合
            repo.insertGame(game(id = 8003L, date = "2025-12-20", seasonId = null))

            vm.setPeriod(StatsPeriodFilter.THIS_FISCAL_YEAR)
            val state = vm.uiState.first {
                it.filter.period == StatsPeriodFilter.THIS_FISCAL_YEAR &&
                    it.myTeamSeasons.any { s -> s.id == currentSeason.id && s.endYearMonth == "2026-12" } &&
                    it.snapshot.filteredGameCount == 2
            }

            assertEquals(2, state.snapshot.filteredGameCount)
            assertEquals(setOf(8001L, 8002L), state.snapshot.record.recentGames.map { it.gameId }.toSet())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun qualificationFilters_returnZeroForNonFiniteOrNonPositiveFactors() {
        assertEquals(0, BatterQualificationFilter.qualifiedMinPa(10, Double.NaN))
        assertEquals(0, BatterQualificationFilter.qualifiedMinPa(10, Double.POSITIVE_INFINITY))
        assertEquals(0, BatterQualificationFilter.qualifiedMinPa(10, -1.0))
        assertEquals(0, PitcherQualificationFilter.qualifiedMinOuts(10, Double.NaN))
        assertEquals(0, PitcherQualificationFilter.qualifiedMinOuts(10, Double.POSITIVE_INFINITY))
        assertEquals(0, PitcherQualificationFilter.qualifiedMinOuts(10, 0.0))
    }
}
