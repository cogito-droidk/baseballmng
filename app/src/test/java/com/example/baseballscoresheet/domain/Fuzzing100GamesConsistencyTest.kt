package com.example.baseballscoresheet.domain

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameHighlightGenerator
import com.example.baseballscoresheet.data.GameHighlightOptions
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.GameSubstitution
import com.example.baseballscoresheet.data.HighlightTeamScope
import com.example.baseballscoresheet.data.ManualBatterLine
import com.example.baseballscoresheet.data.ManualGameStats
import com.example.baseballscoresheet.data.ManualPitcherLine
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PlayerAbilityCalculator
import com.example.baseballscoresheet.data.PlayerNamePrivacyMode
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.data.StatsCalculator
import com.example.baseballscoresheet.data.StatsFilterConfig
import com.example.baseballscoresheet.data.StatsPeriodFilter
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.ui.detail.PitchRecordEditHelper
import com.example.baseballscoresheet.ui.detail.ScoreSheetLayoutHelper
import com.example.baseballscoresheet.ui.score.GameStateReducer
import com.example.baseballscoresheet.ui.score.ScoreSheetModel
import com.example.baseballscoresheet.ui.stats.calculateBattingSplits
import com.example.baseballscoresheet.ui.stats.calculateSprayChart
import com.example.baseballscoresheet.ui.stats.calculateTeamTacticalSplits
import com.example.baseballscoresheet.ui.stats.filterScoreGamesForStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * 固定シード（Random(20261220L)）で100試合の架空試合ログを自動生成し、
 * 1. GameStateReducer.reduceGameState
 * 2. ScoreSheetModelBuilder.buildScoreSheetModel（GameStateReducer経由）
 * 3. StatsCalculator.calculate
 * の3者突き合わせ、および ScoreSheetLayoutHelper の数値安全性（NaN/Inf/負値/例外なし）を検証するテスト。
 */
class Fuzzing100GamesConsistencyTest {

    companion object {
        private const val SEED = 20261220L
        private const val BASE_GAME_COUNT = 200
    }

    private val positions = listOf(
        "ピッチャー", "キャッチャー", "ファースト", "セカンド",
        "サード", "ショート", "レフト", "センター", "ライト"
    )

    private enum class ScenarioProfile {
        NORMAL,
        EXTRA_INNINGS_TIEBREAK,   // 延長12〜15回・タイブレーク
        HEAVY_BULLPEN_REENTRY,    // 5〜7投手継投・同一投手再登板
        BIG_INNING_BAT_AROUND,    // 打者一巡超（10〜14打者）
        EXOTIC_MULTI_OUTS,        // 単独/2野手ライナー併殺・通常併殺・三重殺
        WILD_PITCH_COMBO,         // 四球/三振/振り逃げ＋同時暴投
        COMPLEX_ERRORS,           // 複合エラー・1プレー2失策（E8+E8含む）
        FOUL_DROP_AND_BASERUN,    // 打席途中ファウル落球エラー・牽制死・重盗・盗塁+E
        WALK_OFF,                 // サヨナラ
        OVER_COUNT_AND_LOTTERY,   // 超過カウント(isOverCountContinue)・同点抽選決着
        POST_GAME_EDIT            // 事後編集(applyPlayResultEdit + normalizeHalfInningAfterEdit)
    }

    private data class SimulatedGame(
        val gameIndex: Int,
        val profile: ScenarioProfile,
        val game: Game,
        val visitorTeam: Team,
        val homeTeam: Team,
        val visitorPlayers: List<Player>,
        val homePlayers: List<Player>,
        val lineups: List<GameLineup>,
        val records: List<PitchRecord>,
        val substitutions: List<GameSubstitution>,
        val myIsHome: Boolean
    )

    @Test
    fun fuzz100Games_threeWayConsistencyAndLayoutSafety() {
        val fuzzScale = (System.getProperty("fuzzScale")?.toIntOrNull() ?: 1).coerceIn(1, 10)
        val gameCount = BASE_GAME_COUNT * fuzzScale
        val rng = Random(SEED)
        var totalRecords = 0
        val seenProfiles = mutableSetOf<ScenarioProfile>()

        // シナリオ出現確認カウンタ
        var sawExtraInnings12Plus = false
        var sawTiebreak = false
        var sawPitcherReentry = false
        var sawBatAround10Plus = false
        var sawSingleFielderLineDp = false
        var sawTwoFielderLineDp = false
        var sawRegularDp = false
        var sawTriplePlay = false
        var sawComboWildPitch = false
        var sawDoubleErrorSameFielder = false
        var sawFoulDropError = false
        var sawPickoffOut = false
        var sawDoubleSteal = false
        var sawStealPlusError = false
        var sawWalkOff = false
        var sawOverCountContinue = false
        var sawLotteryResult = false
        var sawPostGameEdit = false

        // バッチ横断検証用コレクション（同一自チームID=100L / 相手チームID=200Lへ集約）
        val batchMyTeam = Team(id = 100L, name = "バッチ自チーム", abbreviation = "自", isMyTeam = true)
        val batchOppTeam = Team(id = 200L, name = "バッチ相手チーム", abbreviation = "相", isMyTeam = false)
        val batchPlayers = (1..16).map { i ->
            Player(
                id = 1000L + i,
                teamId = batchMyTeam.id,
                name = "バッチ選手$i",
                kana = "",
                defaultUniformNumber = i,
                throwBat = "右投右打"
            )
        } + (1..16).map { i ->
            Player(
                id = 2000L + i,
                teamId = batchOppTeam.id,
                name = "バッチ相手$i",
                kana = "",
                defaultUniformNumber = i,
                throwBat = "右投右打"
            )
        }
        val batchGames = mutableListOf<Game>()
        val batchRecords = mutableListOf<PitchRecord>()
        val batchLineups = mutableListOf<GameLineup>()
        val batchSubs = mutableListOf<GameSubstitution>()

        for (gameIndex in 0 until gameCount) {
            val profile = ScenarioProfile.entries[gameIndex % ScenarioProfile.entries.size]
            seenProfiles.add(profile)
            val sim = simulateGame(rng, gameIndex, profile)
            totalRecords += sim.records.size

            // シナリオ網羅チェック用集計
            val maxInn = sim.records.maxOfOrNull { it.inning } ?: 0
            if (maxInn >= 12) sawExtraInnings12Plus = true
            if (sim.records.any { it.playResultDetail == "タイブレーク配置" }) sawTiebreak = true
            if (hasPitcherReentry(sim.records, true) || hasPitcherReentry(sim.records, false)) {
                sawPitcherReentry = true
            }
            val maxBattersInHalf = sim.records
                .filter { PlayClassification.isPlateAppearance(it) }
                .groupBy { Pair(it.inning, it.isTop) }
                .values
                .maxOfOrNull { it.size } ?: 0
            if (maxBattersInHalf >= 10) sawBatAround10Plus = true
            if (sim.records.any { it.playResultDetail == "併殺打" && it.playSequence in setOf("1", "3") }) {
                sawSingleFielderLineDp = true
            }
            if (sim.records.any { it.playResultDetail == "併殺打" && it.playSequence in setOf("4-6", "1-6") }) {
                sawTwoFielderLineDp = true
            }
            if (sim.records.any { it.playResultDetail == "併殺打" && it.playSequence == "6-4-3" }) {
                sawRegularDp = true
            }
            if (sim.records.any { it.playResultDetail == "三重殺" }) sawTriplePlay = true
            if (sim.records.any { it.memo.contains("暴投進塁") }) sawComboWildPitch = true
            if (sim.records.any { it.errorFielder != null && it.errorFielder == it.secondaryErrorFielder }) {
                sawDoubleErrorSameFielder = true
            }
            if (sim.records.any { it.eventType == PitchRecord.EVENT_RUNNER && it.playResultDetail == "ファウル落球エラー" }) {
                sawFoulDropError = true
            }
            if (sim.records.any { it.playResultDetail == "牽制死" }) sawPickoffOut = true
            if (sim.records.any { it.playResultDetail == "重盗" }) sawDoubleSteal = true
            if (sim.records.any { it.playResultDetail == "盗塁+送球エラー" }) sawStealPlusError = true
            if (sim.records.any { it.memo.contains("サヨナラ") }) sawWalkOff = true
            if (sim.records.any { it.isOverCountContinue }) sawOverCountContinue = true
            if (sim.game.endReason in setOf("抽選勝ち", "抽選負け")) sawLotteryResult = true

            // 3者突き合わせ＋レイアウト安全性検証
            assertThreeWayConsistencyAndLayout(sim)

            // 事後編集プロファイル: applyPlayResultEdit + normalizeHalfInningAfterEdit 後の3者一致検証
            if (profile == ScenarioProfile.POST_GAME_EDIT) {
                val edited = applyRandomPostGameEdit(sim)
                if (edited != null) {
                    sawPostGameEdit = true
                    assertThreeWayConsistencyAndLayout(edited)
                }
            }

            // プライバシー検証（先頭30試合分）
            if (gameIndex < 30) {
                assertHighlightPrivacy(sim)
            }

            // バッチ横断検証用コレクションへ代表試合（最大40試合）を収集
            if (gameIndex < 40) {
                val myTeamSrc = if (sim.myIsHome) sim.homeTeam else sim.visitorTeam
                val oppTeamSrc = if (sim.myIsHome) sim.visitorTeam else sim.homeTeam
                val myPlayerIdMap = (if (sim.myIsHome) sim.homePlayers else sim.visitorPlayers)
                    .mapIndexed { idx, p -> p.id to (1001L + idx) }.toMap()
                val oppPlayerIdMap = (if (sim.myIsHome) sim.visitorPlayers else sim.homePlayers)
                    .mapIndexed { idx, p -> p.id to (2001L + idx) }.toMap()
                val playerIdMap = myPlayerIdMap + oppPlayerIdMap
                val newGame = sim.game.copy(
                    homeTeamId = if (sim.myIsHome) batchMyTeam.id else batchOppTeam.id,
                    visitorTeamId = if (sim.myIsHome) batchOppTeam.id else batchMyTeam.id,
                    isFinished = gameIndex % 10 != 9 // 10試合に1試合は進行中試合
                )
                batchGames.add(newGame)
                batchRecords.addAll(sim.records.map { rec ->
                    rec.copy(
                        id = batchRecords.size.toLong() + 1L,
                        batterId = playerIdMap[rec.batterId] ?: rec.batterId,
                        pitcherId = playerIdMap[rec.pitcherId] ?: rec.pitcherId,
                        runnerMovements = rec.runnerMovements.map { mv ->
                            mv.copy(playerId = playerIdMap[mv.playerId] ?: mv.playerId)
                        }
                    )
                })
                batchLineups.addAll(sim.lineups.map { lu ->
                    val newTeamId = if (lu.teamId == myTeamSrc.id) batchMyTeam.id else batchOppTeam.id
                    lu.copy(
                        teamId = newTeamId,
                        playerId = playerIdMap[lu.playerId] ?: lu.playerId
                    )
                })
                batchSubs.addAll(sim.substitutions.map { sub ->
                    val newTeamId = if (sub.teamId == myTeamSrc.id) batchMyTeam.id else batchOppTeam.id
                    sub.copy(
                        teamId = newTeamId,
                        outPlayerId = playerIdMap[sub.outPlayerId] ?: sub.outPlayerId,
                        inPlayerId = playerIdMap[sub.inPlayerId] ?: sub.inPlayerId
                    )
                })
                // suppress unused warning
                oppTeamSrc.id
            }
        }

        // 手動成績（gameCountOverride > 1）と紅白戦をバッチに追加
        val manualGame = Game(
            id = 990001L,
            date = "2026-10-01",
            homeTeamId = batchMyTeam.id,
            visitorTeamId = batchOppTeam.id,
            location = "テスト球場",
            memo = "手動成績テスト",
            isFinished = true,
            manualStats = ManualGameStats(
                myTeamScore = 12,
                opponentScore = 6,
                gameCountOverride = 3,
                winsOverride = 2,
                lossesOverride = 1,
                drawsOverride = 0,
                batterLines = listOf(
                    ManualBatterLine(
                        playerId = 1001L,
                        gamesPlayed = 3,
                        pa = 10,
                        walks = 1,
                        singles = 3,
                        doubles = 1,
                        rbi = 4,
                        runs = 3
                    )
                ),
                pitcherLines = listOf(
                    ManualPitcherLine(
                        playerId = 1001L,
                        gamesPitched = 2,
                        outsRecorded = 18,
                        pitchCount = 90,
                        hitsAllowed = 5,
                        runsAllowed = 2,
                        earnedRuns = 2,
                        strikeouts = 6,
                        walks = 1
                    )
                )
            )
        )
        val intrasquadGame = Game(
            id = 990002L,
            date = "2026-10-02",
            homeTeamId = batchMyTeam.id,
            visitorTeamId = batchMyTeam.id,
            location = "紅白戦グラウンド",
            memo = "紅白戦テスト",
            isFinished = true
        )
        batchGames.add(manualGame)
        batchGames.add(intrasquadGame)

        assertBatchCrossFeatureInvariants(
            teams = listOf(batchMyTeam, batchOppTeam),
            players = batchPlayers,
            games = batchGames,
            records = batchRecords,
            lineups = batchLineups,
            substitutions = batchSubs,
            myTeamId = batchMyTeam.id
        )

        assertEquals("全シナリオプロファイルが実行されていること", ScenarioProfile.entries.size, seenProfiles.size)
        assertTrue("${gameCount}試合で十分なレコード数が生成されていること", totalRecords > 4000 * fuzzScale)
        assertTrue("延長12回以上の試合が含まれること", sawExtraInnings12Plus)
        assertTrue("タイブレークが含まれること", sawTiebreak)
        assertTrue("同一投手の再登板が含まれること", sawPitcherReentry)
        assertTrue("打者一巡超(10打者以上)イニングが含まれること", sawBatAround10Plus)
        assertTrue("1野手単独ライナー併殺が含まれること", sawSingleFielderLineDp)
        assertTrue("2野手ライナー併殺が含まれること", sawTwoFielderLineDp)
        assertTrue("通常併殺(6-4-3)が含まれること", sawRegularDp)
        assertTrue("三重殺が含まれること", sawTriplePlay)
        assertTrue("四球/三振/振り逃げ+同時暴投が含まれること", sawComboWildPitch)
        assertTrue("同一野手2失策(E8+E8等)が含まれること", sawDoubleErrorSameFielder)
        assertTrue("打席途中ファウル落球エラーが含まれること", sawFoulDropError)
        assertTrue("牽制死が含まれること", sawPickoffOut)
        assertTrue("重盗が含まれること", sawDoubleSteal)
        assertTrue("盗塁+送球エラーが含まれること", sawStealPlusError)
        assertTrue("サヨナラ試合が含まれること", sawWalkOff)
        assertTrue("超過カウント(isOverCountContinue)が含まれること", sawOverCountContinue)
        assertTrue("抽選決着試合が含まれること", sawLotteryResult)
        assertTrue("事後編集シナリオが検証されていること", sawPostGameEdit)
    }

    private fun hasPitcherReentry(records: List<PitchRecord>, isTop: Boolean): Boolean {
        val sequence = mutableListOf<Long>()
        for (rec in records) {
            if (rec.isTop != isTop) continue
            if (rec.eventType == PitchRecord.EVENT_INNING_CHANGE) continue
            if (rec.pitcherId <= 0L) continue
            if (sequence.lastOrNull() != rec.pitcherId) {
                sequence.add(rec.pitcherId)
            }
        }
        return sequence.size > sequence.distinct().size
    }

    private fun simulateGame(
        rng: Random,
        gameIndex: Int,
        profile: ScenarioProfile
    ): SimulatedGame {
        val myIsHome = (gameIndex % 2 == 0)
        val visitorTeam = Team(id = 1L, name = "架空イーグルス$gameIndex", abbreviation = "鷹", isMyTeam = !myIsHome)
        val homeTeam = Team(id = 2L, name = "架空シャークス$gameIndex", abbreviation = "鮫", isMyTeam = myIsHome)

        val visitorPlayers = (1..16).map { i ->
            Player(
                id = 10000L + gameIndex * 100L + i,
                teamId = visitorTeam.id,
                name = "ビジター選手$i",
                kana = "",
                defaultUniformNumber = i,
                throwBat = "右投右打"
            )
        }
        val homePlayers = (1..16).map { i ->
            Player(
                id = 20000L + gameIndex * 100L + i,
                teamId = homeTeam.id,
                name = "ホーム選手$i",
                kana = "",
                defaultUniformNumber = i,
                throwBat = "右投右打"
            )
        }

        val game = Game(
            id = 50000L + gameIndex,
            date = "2026-09-${(gameIndex % 28 + 1).toString().padStart(2, '0')}",
            homeTeamId = homeTeam.id,
            visitorTeamId = visitorTeam.id,
            location = "架空グラウンド",
            memo = "Fuzz#$gameIndex($profile)",
            isFinished = true
        )

        val lineups = visitorPlayers.take(9).mapIndexed { idx, p ->
            GameLineup(game.id, p.id, visitorTeam.id, idx + 1, positions[idx], isStarter = true)
        } + homePlayers.take(9).mapIndexed { idx, p ->
            GameLineup(game.id, p.id, homeTeam.id, idx + 1, positions[idx], isStarter = true)
        }

        val visitorOrder = visitorPlayers.take(9).map { it.id }.toLongArray()
        val homeOrder = homePlayers.take(9).map { it.id }.toLongArray()
        var visitorOrderIdx = 0
        var homeOrderIdx = 0

        // 投手プール（最大7投手：先発 + リリーフ6）
        val visitorPitcherPool = listOf(visitorPlayers[0].id) + visitorPlayers.slice(9..14).map { it.id }
        val homePitcherPool = listOf(homePlayers[0].id) + homePlayers.slice(9..14).map { it.id }
        var visitorPitcherIdx = 0
        var homePitcherIdx = 0
        var visitorCurrentPitcher = visitorPitcherPool[0]
        var homeCurrentPitcher = homePitcherPool[0]

        val records = mutableListOf<PitchRecord>()
        val substitutions = mutableListOf<GameSubstitution>()
        var nextId = 1L
        var nextSubId = 1L
        var visitorTotalRuns = 0
        var homeTotalRuns = 0
        var walkOffDone = false

        val regularInnings = when (profile) {
            ScenarioProfile.EXTRA_INNINGS_TIEBREAK -> rng.nextInt(12, 16) // 12..15回
            ScenarioProfile.HEAVY_BULLPEN_REENTRY -> 7
            ScenarioProfile.WALK_OFF -> 6
            else -> rng.nextInt(5, 8)
        }

        fun bits(r1: Long?, r2: Long?, r3: Long?): String =
            "${if (r1 != null) 1 else 0}${if (r2 != null) 1 else 0}${if (r3 != null) 1 else 0}"

        fun currentOrderIdx(isTop: Boolean): Int = if (isTop) visitorOrderIdx else homeOrderIdx
        fun advanceOrder(isTop: Boolean) {
            if (isTop) visitorOrderIdx = (visitorOrderIdx + 1) % 9
            else homeOrderIdx = (homeOrderIdx + 1) % 9
        }

        // 強制シナリオを1試合内で確実に踏むためのフラグ
        var injectedBatAround = false
        var injectedSingleLineDp = false
        var injectedTwoLineDp = false
        var injectedRegularDp = false
        var injectedTriplePlay = false
        var injectedComboWp = false
        var injectedSameFielderDoubleErr = false
        var injectedCompositeErr = false
        var injectedFoulDropErr = false
        var injectedPickoffOut = false
        var injectedDoubleSteal = false
        var injectedStealPlusErr = false
        var injectedOverCount = false
        var injectedReentryTop = false
        var injectedReentryBottom = false

        for (inning in 1..regularInnings) {
            if (walkOffDone) break

            for (isTop in listOf(true, false)) {
                if (walkOffDone) break

                val offenseOrder = if (isTop) visitorOrder else homeOrder
                var outs = 0
                var r1: Long? = null
                var r2: Long? = null
                var r3: Long? = null
                var battersInHalf = 0

                // 継投（5〜7投手継投＋同一投手再登板）
                if (profile == ScenarioProfile.HEAVY_BULLPEN_REENTRY && inning >= 2) {
                    val pool = if (isTop) homePitcherPool else visitorPitcherPool
                    val prevPitcher = if (isTop) homeCurrentPitcher else visitorCurrentPitcher
                    val nextPoolIdx = (inning - 1).coerceAtMost(pool.size - 1)
                    val shouldReenter = inning == regularInnings &&
                        (if (isTop) !injectedReentryTop else !injectedReentryBottom)
                    val nextPitcher = if (shouldReenter) {
                        if (isTop) injectedReentryTop = true else injectedReentryBottom = true
                        pool[0]
                    } else {
                        if (isTop) homePitcherIdx = nextPoolIdx else visitorPitcherIdx = nextPoolIdx
                        pool[nextPoolIdx]
                    }
                    if (isTop) homeCurrentPitcher = nextPitcher else visitorCurrentPitcher = nextPitcher
                    substitutions.add(
                        GameSubstitution(
                            id = nextSubId++,
                            gameId = game.id,
                            inning = inning,
                            isTop = isTop,
                            teamId = if (isTop) homeTeam.id else visitorTeam.id,
                            battingOrder = 0,
                            outPlayerId = prevPitcher,
                            inPlayerId = nextPitcher,
                            type = "投手交代",
                            oldPosition = "ピッチャー",
                            newPosition = "ピッチャー"
                        )
                    )
                    records.add(
                        PitchRecord(
                            id = nextId++,
                            gameId = game.id,
                            inning = inning,
                            isTop = isTop,
                            batterId = offenseOrder[currentOrderIdx(isTop)],
                            pitcherId = nextPitcher,
                            pitchNumberInAtBat = 0,
                            pitchResult = "選手交代",
                            playResultType = "その他",
                            playResultDetail = "投手交代",
                            outsBefore = 0,
                            runnerStatusBefore = "000",
                            runnerStatusAfter = "000",
                            eventType = PitchRecord.EVENT_SUBSTITUTION,
                            battingOrder = currentOrderIdx(isTop) + 1,
                            isPitchCounted = false
                        )
                    )
                }

                // タイブレーク（10回以降、無死1・2塁スタート）
                if (profile == ScenarioProfile.EXTRA_INNINGS_TIEBREAK && inning >= 10) {
                    val orderIdx = currentOrderIdx(isTop)
                    val tbR1 = offenseOrder[(orderIdx + 8) % 9]
                    val tbR2 = offenseOrder[(orderIdx + 7) % 9]
                    r1 = tbR1
                    r2 = tbR2
                    records.add(
                        PitchRecord(
                            id = nextId++,
                            gameId = game.id,
                            inning = inning,
                            isTop = isTop,
                            batterId = tbR1,
                            pitcherId = if (isTop) homeCurrentPitcher else visitorCurrentPitcher,
                            pitchNumberInAtBat = 0,
                            pitchResult = "走塁イベント",
                            playResultType = "その他",
                            playResultDetail = "タイブレーク配置",
                            outsBefore = 0,
                            outsRecorded = 0,
                            runnerStatusBefore = "000",
                            runnerStatusAfter = "110",
                            eventType = PitchRecord.EVENT_RUNNER,
                            battingOrder = orderIdx + 1,
                            runnerMovements = listOf(
                                RunnerMovement(tbR2, 0, 2, cause = "TB"),
                                RunnerMovement(tbR1, 0, 1, cause = "TB")
                            ),
                            isPitchCounted = false
                        )
                    )
                }

                // 打者一巡超（10〜14打者）イニング判定
                val isBigInning = profile == ScenarioProfile.BIG_INNING_BAT_AROUND &&
                    inning == 2 && isTop && !injectedBatAround
                if (isBigInning) injectedBatAround = true

                val isFinalBottom = !isTop && inning == regularInnings

                while (outs < 3 && battersInHalf < 16) {
                    val orderIdx = currentOrderIdx(isTop)
                    val orderNum = orderIdx + 1
                    val batterId = offenseOrder[orderIdx]
                    val currentPitcher = if (isTop) homeCurrentPitcher else visitorCurrentPitcher
                    val beforeBits = bits(r1, r2, r3)

                    // サヨナラプロファイル最終回裏: 必ず逆転サヨナラを起こす
                    if (profile == ScenarioProfile.WALK_OFF && isFinalBottom) {
                        val needed = (visitorTotalRuns - homeTotalRuns).coerceAtLeast(0) + 1
                        val hitRuns = if (needed >= 4 || (r1 != null && r2 != null && r3 != null)) needed else 1
                        val movements = mutableListOf<RunnerMovement>()
                        var scored = 0
                        if (r3 != null) {
                            movements.add(RunnerMovement(r3, 3, 4, cause = "HR"))
                            r3 = null
                            scored++
                        }
                        if (r2 != null) {
                            movements.add(RunnerMovement(r2, 2, 4, cause = "HR"))
                            r2 = null
                            scored++
                        }
                        if (r1 != null) {
                            movements.add(RunnerMovement(r1, 1, 4, cause = "HR"))
                            r1 = null
                            scored++
                        }
                        val detail = if (homeTotalRuns + scored + 1 > visitorTotalRuns) {
                            movements.add(RunnerMovement(batterId, 0, 4, cause = "HR"))
                            scored++
                            "本塁打"
                        } else {
                            movements.add(RunnerMovement(batterId, 0, 1, cause = "単打"))
                            r1 = batterId
                            "単打"
                        }
                        records.add(
                            PitchRecord(
                                id = nextId++,
                                gameId = game.id,
                                inning = inning,
                                isTop = isTop,
                                batterId = batterId,
                                pitcherId = currentPitcher,
                                pitchNumberInAtBat = 1,
                                pitchResult = "インプレイ",
                                playResultType = "安打",
                                playResultDetail = detail,
                                fielderInvolved = 8,
                                outsBefore = outs,
                                outsRecorded = 0,
                                rbi = scored,
                                runsScored = scored,
                                runnerStatusBefore = beforeBits,
                                runnerStatusAfter = bits(r1, r2, r3),
                                eventType = PitchRecord.EVENT_AT_BAT,
                                battingOrder = orderNum,
                                runnerMovements = movements,
                                isPitchCounted = true,
                                memo = if (homeTotalRuns + scored > visitorTotalRuns) "サヨナラ" else ""
                            )
                        )
                        homeTotalRuns += scored
                        battersInHalf++
                        advanceOrder(isTop)
                        if (homeTotalRuns > visitorTotalRuns && hitRuns >= 1) {
                            walkOffDone = true
                            break
                        }
                        continue
                    }

                    // --- プロファイル固有の強制イベント注入 ---
                    if (isBigInning && battersInHalf < 10) {
                        // 単打・四球を連続させて確実に10打者超＋大量得点
                        val movements = mutableListOf<RunnerMovement>()
                        var runs = 0
                        if (r3 != null) { movements.add(RunnerMovement(r3, 3, 4, cause = "単打")); r3 = null; runs++ }
                        if (r2 != null) { movements.add(RunnerMovement(r2, 2, 3, cause = "単打")); r3 = r2; r2 = null }
                        if (r1 != null) { movements.add(RunnerMovement(r1, 1, 2, cause = "単打")); r2 = r1; r1 = null }
                        movements.add(RunnerMovement(batterId, 0, 1, cause = "単打"))
                        r1 = batterId
                        records.add(
                            PitchRecord(
                                id = nextId++,
                                gameId = game.id,
                                inning = inning,
                                isTop = isTop,
                                batterId = batterId,
                                pitcherId = currentPitcher,
                                pitchNumberInAtBat = 1,
                                pitchResult = "インプレイ",
                                playResultType = "安打",
                                playResultDetail = "単打",
                                fielderInvolved = 7,
                                outsBefore = outs,
                                outsRecorded = 0,
                                rbi = runs,
                                runsScored = runs,
                                runnerStatusBefore = beforeBits,
                                runnerStatusAfter = bits(r1, r2, r3),
                                eventType = PitchRecord.EVENT_AT_BAT,
                                battingOrder = orderNum,
                                runnerMovements = movements,
                                isPitchCounted = true
                            )
                        )
                        if (isTop) visitorTotalRuns += runs else homeTotalRuns += runs
                        battersInHalf++
                        advanceOrder(isTop)
                        continue
                    }

                    // 特殊併殺・三重殺
                    if (profile == ScenarioProfile.EXOTIC_MULTI_OUTS && outs == 0 && r1 != null) {
                        val runner1Id = r1
                        when {
                            !injectedTriplePlay && r2 != null -> {
                                val runner2Id = r2
                                injectedTriplePlay = true
                                val movements = listOf(
                                    RunnerMovement(batterId, 0, 0, isOut = true, outCount = 1, cause = "5"),
                                    RunnerMovement(runner2Id, 2, 0, isOut = true, outCount = 2, cause = "5-4"),
                                    RunnerMovement(runner1Id, 1, 0, isOut = true, outCount = 3, cause = "4-3")
                                )
                                r1 = null; r2 = null
                                records.add(
                                    PitchRecord(
                                        id = nextId++, gameId = game.id, inning = inning, isTop = isTop,
                                        batterId = batterId, pitcherId = currentPitcher, pitchNumberInAtBat = 1,
                                        pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "三重殺",
                                        fielderInvolved = 5, playSequence = "5-4-3", outsBefore = outs, outsRecorded = 3,
                                        runnerStatusBefore = beforeBits, runnerStatusAfter = bits(r1, r2, r3),
                                        eventType = PitchRecord.EVENT_AT_BAT, battingOrder = orderNum,
                                        runnerMovements = movements, isPitchCounted = true
                                    )
                                )
                                outs = 3; battersInHalf++; advanceOrder(isTop)
                                continue
                            }
                            !injectedSingleLineDp -> {
                                injectedSingleLineDp = true
                                val seq = if (rng.nextBoolean()) "1" else "3"
                                val f = seq.toInt()
                                val movements = listOf(
                                    RunnerMovement(batterId, 0, 0, isOut = true, outCount = 1, cause = seq),
                                    RunnerMovement(runner1Id, 1, 0, isOut = true, outCount = 2, cause = seq)
                                )
                                r1 = null
                                records.add(
                                    PitchRecord(
                                        id = nextId++, gameId = game.id, inning = inning, isTop = isTop,
                                        batterId = batterId, pitcherId = currentPitcher, pitchNumberInAtBat = 1,
                                        pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "併殺打",
                                        battedBallType = "ライナー", fielderInvolved = f, playSequence = seq,
                                        outsBefore = outs, outsRecorded = 2,
                                        runnerStatusBefore = beforeBits, runnerStatusAfter = bits(r1, r2, r3),
                                        eventType = PitchRecord.EVENT_AT_BAT, battingOrder = orderNum,
                                        runnerMovements = movements, isPitchCounted = true
                                    )
                                )
                                outs += 2; battersInHalf++; advanceOrder(isTop)
                                continue
                            }
                            !injectedTwoLineDp -> {
                                injectedTwoLineDp = true
                                val seq = if (rng.nextBoolean()) "4-6" else "1-6"
                                val f = seq.substringBefore("-").toInt()
                                val movements = listOf(
                                    RunnerMovement(batterId, 0, 0, isOut = true, outCount = 1, cause = "$f"),
                                    RunnerMovement(runner1Id, 1, 0, isOut = true, outCount = 2, cause = seq)
                                )
                                r1 = null
                                records.add(
                                    PitchRecord(
                                        id = nextId++, gameId = game.id, inning = inning, isTop = isTop,
                                        batterId = batterId, pitcherId = currentPitcher, pitchNumberInAtBat = 1,
                                        pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "併殺打",
                                        battedBallType = "ライナー", fielderInvolved = f, playSequence = seq,
                                        outsBefore = outs, outsRecorded = 2,
                                        runnerStatusBefore = beforeBits, runnerStatusAfter = bits(r1, r2, r3),
                                        eventType = PitchRecord.EVENT_AT_BAT, battingOrder = orderNum,
                                        runnerMovements = movements, isPitchCounted = true
                                    )
                                )
                                outs += 2; battersInHalf++; advanceOrder(isTop)
                                continue
                            }
                            !injectedRegularDp -> {
                                injectedRegularDp = true
                                val movements = listOf(
                                    RunnerMovement(runner1Id, 1, 0, isOut = true, outCount = 1, cause = "6-4"),
                                    RunnerMovement(batterId, 0, 0, isOut = true, outCount = 2, cause = "4-3")
                                )
                                r1 = null
                                records.add(
                                    PitchRecord(
                                        id = nextId++, gameId = game.id, inning = inning, isTop = isTop,
                                        batterId = batterId, pitcherId = currentPitcher, pitchNumberInAtBat = 1,
                                        pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "併殺打",
                                        battedBallType = "ゴロ", fielderInvolved = 6, playSequence = "6-4-3",
                                        outsBefore = outs, outsRecorded = 2,
                                        runnerStatusBefore = beforeBits, runnerStatusAfter = bits(r1, r2, r3),
                                        eventType = PitchRecord.EVENT_AT_BAT, battingOrder = orderNum,
                                        runnerMovements = movements, isPitchCounted = true
                                    )
                                )
                                outs += 2; battersInHalf++; advanceOrder(isTop)
                                continue
                            }
                        }
                    }

                    // 四球/三振/振り逃げ＋同時暴投
                    if (profile == ScenarioProfile.WILD_PITCH_COMBO && !injectedComboWp && r2 != null) {
                        injectedComboWp = true
                        val runner2Id = r2
                        val comboKind = rng.nextInt(3)
                        when (comboKind) {
                            0 -> { // 四球 + 暴投進塁
                                val movements = mutableListOf<RunnerMovement>()
                                var runs = 0
                                if (r3 != null) { movements.add(RunnerMovement(r3, 3, 4, cause = "WP")); r3 = null; runs++ }
                                movements.add(RunnerMovement(runner2Id, 2, 3, cause = "WP")); r3 = runner2Id; r2 = null
                                if (r1 != null) { movements.add(RunnerMovement(r1, 1, 2, cause = "B")); r2 = r1; r1 = null }
                                movements.add(RunnerMovement(batterId, 0, 1, cause = "B"))
                                r1 = batterId
                                records.add(
                                    PitchRecord(
                                        id = nextId++, gameId = game.id, inning = inning, isTop = isTop,
                                        batterId = batterId, pitcherId = currentPitcher, pitchNumberInAtBat = 4,
                                        pitchResult = "ボール", playResultType = "四死球", playResultDetail = "四球",
                                        outsBefore = outs, outsRecorded = 0, rbi = 0, runsScored = runs,
                                        runnerStatusBefore = beforeBits, runnerStatusAfter = bits(r1, r2, r3),
                                        eventType = PitchRecord.EVENT_PITCH, battingOrder = orderNum,
                                        runnerMovements = movements, isPitchCounted = true, memo = "暴投進塁"
                                    )
                                )
                                if (isTop) visitorTotalRuns += runs else homeTotalRuns += runs
                            }
                            1 -> { // 空振り三振 + 暴投進塁
                                val movements = mutableListOf<RunnerMovement>()
                                var runs = 0
                                if (r3 != null) { movements.add(RunnerMovement(r3, 3, 4, cause = "WP")); r3 = null; runs++ }
                                movements.add(RunnerMovement(runner2Id, 2, 3, cause = "WP")); r3 = runner2Id; r2 = null
                                movements.add(RunnerMovement(batterId, 0, 0, isOut = true, outCount = outs + 1, cause = "K"))
                                records.add(
                                    PitchRecord(
                                        id = nextId++, gameId = game.id, inning = inning, isTop = isTop,
                                        batterId = batterId, pitcherId = currentPitcher, pitchNumberInAtBat = 3,
                                        pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "空振り三振",
                                        outsBefore = outs, outsRecorded = 1, rbi = 0, runsScored = runs,
                                        runnerStatusBefore = beforeBits, runnerStatusAfter = bits(r1, r2, r3),
                                        eventType = PitchRecord.EVENT_PITCH, battingOrder = orderNum,
                                        runnerMovements = movements, isPitchCounted = true, memo = "暴投進塁"
                                    )
                                )
                                outs++
                                if (isTop) visitorTotalRuns += runs else homeTotalRuns += runs
                            }
                            else -> { // 振り逃げ(セーフ) + 暴投進塁
                                if (r1 == null) {
                                    val movements = mutableListOf<RunnerMovement>()
                                    var runs = 0
                                    if (r3 != null) { movements.add(RunnerMovement(r3, 3, 4, cause = "WP")); r3 = null; runs++ }
                                    movements.add(RunnerMovement(runner2Id, 2, 3, cause = "WP")); r3 = runner2Id; r2 = null
                                    movements.add(RunnerMovement(batterId, 0, 1, cause = "K+WP"))
                                    r1 = batterId
                                    records.add(
                                        PitchRecord(
                                            id = nextId++, gameId = game.id, inning = inning, isTop = isTop,
                                            batterId = batterId, pitcherId = currentPitcher, pitchNumberInAtBat = 3,
                                            pitchResult = "ストライク", playResultType = "その他", playResultDetail = "振り逃げ(セーフ)",
                                            outsBefore = outs, outsRecorded = 0, rbi = 0, runsScored = runs,
                                            runnerStatusBefore = beforeBits, runnerStatusAfter = bits(r1, r2, r3),
                                            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = orderNum,
                                            runnerMovements = movements, isPitchCounted = true, memo = "暴投進塁"
                                        )
                                    )
                                    if (isTop) visitorTotalRuns += runs else homeTotalRuns += runs
                                } else {
                                    // 一塁が埋まっている場合は通常の三振＋暴投
                                    val movements = listOf(
                                        RunnerMovement(runner2Id, 2, 3, cause = "WP"),
                                        RunnerMovement(batterId, 0, 0, isOut = true, outCount = outs + 1, cause = "K")
                                    )
                                    r3 = runner2Id; r2 = null
                                    records.add(
                                        PitchRecord(
                                            id = nextId++, gameId = game.id, inning = inning, isTop = isTop,
                                            batterId = batterId, pitcherId = currentPitcher, pitchNumberInAtBat = 3,
                                            pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "空振り三振",
                                            outsBefore = outs, outsRecorded = 1,
                                            runnerStatusBefore = beforeBits, runnerStatusAfter = bits(r1, r2, r3),
                                            eventType = PitchRecord.EVENT_PITCH, battingOrder = orderNum,
                                            runnerMovements = movements, isPitchCounted = true, memo = "暴投進塁"
                                        )
                                    )
                                    outs++
                                }
                            }
                        }
                        battersInHalf++; advanceOrder(isTop)
                        continue
                    }

                    // 複合エラー・1プレー2失策（E8+E8含む）
                    if (profile == ScenarioProfile.COMPLEX_ERRORS && !injectedSameFielderDoubleErr) {
                        injectedSameFielderDoubleErr = true
                        val movements = mutableListOf<RunnerMovement>()
                        var runs = 0
                        if (r3 != null) { movements.add(RunnerMovement(r3, 3, 4, cause = "E8", scoredByError = true)); r3 = null; runs++ }
                        if (r2 != null) { movements.add(RunnerMovement(r2, 2, 4, cause = "E8", scoredByError = true)); r2 = null; runs++ }
                        if (r1 != null) { movements.add(RunnerMovement(r1, 1, 3, cause = "E8")); r3 = r1; r1 = null }
                        movements.add(RunnerMovement(batterId, 0, 2, cause = "E8+E8"))
                        r2 = batterId
                        records.add(
                            PitchRecord(
                                id = nextId++, gameId = game.id, inning = inning, isTop = isTop,
                                batterId = batterId, pitcherId = currentPitcher, pitchNumberInAtBat = 1,
                                pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "エラー",
                                fielderInvolved = 8, errorFielder = 8, secondaryErrorFielder = 8,
                                outsBefore = outs, outsRecorded = 0, rbi = 0, runsScored = runs,
                                runnerStatusBefore = beforeBits, runnerStatusAfter = bits(r1, r2, r3),
                                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = orderNum,
                                runnerMovements = movements, isPitchCounted = true, isEarnedRun = false
                            )
                        )
                        if (isTop) visitorTotalRuns += runs else homeTotalRuns += runs
                        battersInHalf++; advanceOrder(isTop)
                        continue
                    }
                    if (profile == ScenarioProfile.COMPLEX_ERRORS && !injectedCompositeErr && r1 != null) {
                        injectedCompositeErr = true
                        val compositeKind = gameIndex % 3
                        val runner1Id = r1
                        when (compositeKind) {
                            0 -> { // 野選 + E
                                val movements = listOf(
                                    RunnerMovement(runner1Id, 1, 2, cause = "FC+E5"),
                                    RunnerMovement(batterId, 0, 1, cause = "FC+E5")
                                )
                                r2 = runner1Id; r1 = batterId
                                records.add(
                                    PitchRecord(
                                        id = nextId++, gameId = game.id, inning = inning, isTop = isTop,
                                        batterId = batterId, pitcherId = currentPitcher, pitchNumberInAtBat = 1,
                                        pitchResult = "インプレイ", playResultType = "野選", playResultDetail = "野選",
                                        fielderInvolved = 5, errorFielder = 5, secondaryErrorFielder = 4,
                                        outsBefore = outs, outsRecorded = 0,
                                        runnerStatusBefore = beforeBits, runnerStatusAfter = bits(r1, r2, r3),
                                        eventType = PitchRecord.EVENT_AT_BAT, battingOrder = orderNum,
                                        runnerMovements = movements, isPitchCounted = true, isEarnedRun = false
                                    )
                                )
                            }
                            1 -> { // 犠打 + E
                                val movements = listOf(
                                    RunnerMovement(runner1Id, 1, 2, cause = "SH+E1"),
                                    RunnerMovement(batterId, 0, 1, cause = "SH+E1")
                                )
                                r2 = runner1Id; r1 = batterId
                                records.add(
                                    PitchRecord(
                                        id = nextId++, gameId = game.id, inning = inning, isTop = isTop,
                                        batterId = batterId, pitcherId = currentPitcher, pitchNumberInAtBat = 1,
                                        pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "エラー",
                                        fielderInvolved = 1, errorFielder = 1, secondaryErrorFielder = 3,
                                        outsBefore = outs, outsRecorded = 0,
                                        runnerStatusBefore = beforeBits, runnerStatusAfter = bits(r1, r2, r3),
                                        eventType = PitchRecord.EVENT_AT_BAT, battingOrder = orderNum,
                                        runnerMovements = movements, isPitchCounted = true, isEarnedRun = false,
                                        memo = "犠打エラー"
                                    )
                                )
                            }
                            else -> { // 振り逃げ + E
                                val movements = listOf(
                                    RunnerMovement(runner1Id, 1, 3, cause = "K+E2"),
                                    RunnerMovement(batterId, 0, 1, cause = "K+E2")
                                )
                                r3 = runner1Id; r1 = batterId
                                records.add(
                                    PitchRecord(
                                        id = nextId++, gameId = game.id, inning = inning, isTop = isTop,
                                        batterId = batterId, pitcherId = currentPitcher, pitchNumberInAtBat = 3,
                                        pitchResult = "ストライク", playResultType = "その他", playResultDetail = "振り逃げ(セーフ)",
                                        fielderInvolved = 2, errorFielder = 2,
                                        outsBefore = outs, outsRecorded = 0,
                                        runnerStatusBefore = beforeBits, runnerStatusAfter = bits(r1, r2, r3),
                                        eventType = PitchRecord.EVENT_AT_BAT, battingOrder = orderNum,
                                        runnerMovements = movements, isPitchCounted = true, isEarnedRun = false
                                    )
                                )
                            }
                        }
                        battersInHalf++; advanceOrder(isTop)
                        continue
                    }

                    // 打席途中ファウル落球エラー・牽制死・重盗・盗塁+送球エラー
                    if (profile == ScenarioProfile.FOUL_DROP_AND_BASERUN) {
                        if (!injectedFoulDropErr) {
                            injectedFoulDropErr = true
                            records.add(
                                PitchRecord(
                                    id = nextId++, gameId = game.id, inning = inning, isTop = isTop,
                                    batterId = batterId, pitcherId = currentPitcher, pitchNumberInAtBat = 0,
                                    pitchResult = "走塁イベント", playResultType = "その他",
                                    playResultDetail = "ファウル落球エラー",
                                    fielderInvolved = 3, errorFielder = 3,
                                    outsBefore = outs, outsRecorded = 0,
                                    runnerStatusBefore = beforeBits, runnerStatusAfter = beforeBits,
                                    eventType = PitchRecord.EVENT_RUNNER, battingOrder = orderNum,
                                    runnerMovements = emptyList(), isPitchCounted = false, isEarnedRun = false
                                )
                            )
                        }
                        if (!injectedDoubleSteal && r1 != null && r2 != null && r3 == null) {
                            injectedDoubleSteal = true
                            val mv = listOf(
                                RunnerMovement(r2, 2, 3, cause = "DS"),
                                RunnerMovement(r1, 1, 2, cause = "DS")
                            )
                            r3 = r2; r2 = r1; r1 = null
                            records.add(
                                PitchRecord(
                                    id = nextId++, gameId = game.id, inning = inning, isTop = isTop,
                                    batterId = mv.first().playerId, pitcherId = currentPitcher, pitchNumberInAtBat = 0,
                                    pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "重盗",
                                    outsBefore = outs, outsRecorded = 0,
                                    runnerStatusBefore = beforeBits, runnerStatusAfter = bits(r1, r2, r3),
                                    eventType = PitchRecord.EVENT_RUNNER, battingOrder = orderNum,
                                    runnerMovements = mv, isPitchCounted = false
                                )
                            )
                            continue
                        }
                        if (!injectedStealPlusErr && r1 != null && r2 == null && r3 == null) {
                            injectedStealPlusErr = true
                            val mv = listOf(RunnerMovement(r1, 1, 3, cause = "S+E2"))
                            r3 = r1; r1 = null
                            records.add(
                                PitchRecord(
                                    id = nextId++, gameId = game.id, inning = inning, isTop = isTop,
                                    batterId = mv.first().playerId, pitcherId = currentPitcher, pitchNumberInAtBat = 0,
                                    pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "盗塁+送球エラー",
                                    fielderInvolved = 2, errorFielder = 2, outsBefore = outs, outsRecorded = 0,
                                    runnerStatusBefore = beforeBits, runnerStatusAfter = bits(r1, r2, r3),
                                    eventType = PitchRecord.EVENT_RUNNER, battingOrder = orderNum,
                                    runnerMovements = mv, isPitchCounted = false, isEarnedRun = false
                                )
                            )
                            continue
                        }
                        if (!injectedPickoffOut && r1 != null && outs < 2) {
                            injectedPickoffOut = true
                            val mv = listOf(RunnerMovement(r1, 1, 0, isOut = true, outCount = outs + 1, cause = "PO"))
                            r1 = null
                            records.add(
                                PitchRecord(
                                    id = nextId++, gameId = game.id, inning = inning, isTop = isTop,
                                    batterId = mv.first().playerId, pitcherId = currentPitcher, pitchNumberInAtBat = 0,
                                    pitchResult = "走塁イベント", playResultType = "アウト", playResultDetail = "牽制死",
                                    outsBefore = outs, outsRecorded = 1,
                                    runnerStatusBefore = beforeBits, runnerStatusAfter = bits(r1, r2, r3),
                                    eventType = PitchRecord.EVENT_RUNNER, battingOrder = orderNum,
                                    runnerMovements = mv, isPitchCounted = false
                                )
                            )
                            outs++
                            continue
                        }
                    }

                    // --- 通常のランダム打席生成（ボール・ストライク・ファウル含む） ---
                    var balls = 0
                    var strikes = 0
                    var pitchNum = 0

                    // 超過カウント投球（審判カウント誤りで続行）
                    if (profile == ScenarioProfile.OVER_COUNT_AND_LOTTERY && !injectedOverCount) {
                        injectedOverCount = true
                        repeat(4) { idx ->
                            pitchNum++
                            records.add(
                                PitchRecord(
                                    id = nextId++, gameId = game.id, inning = inning, isTop = isTop,
                                    batterId = batterId, pitcherId = currentPitcher, pitchNumberInAtBat = pitchNum,
                                    pitchResult = "ボール", outsBefore = outs,
                                    runnerStatusBefore = beforeBits, runnerStatusAfter = beforeBits,
                                    eventType = PitchRecord.EVENT_PITCH, battingOrder = orderNum,
                                    isPitchCounted = true,
                                    isOverCountContinue = idx == 3
                                )
                            )
                        }
                        balls = 3
                    }

                    while (balls < 3 && strikes < 2 && rng.nextInt(100) < 42) {
                        val pr = when (rng.nextInt(3)) {
                            0 -> { balls++; "ボール" }
                            1 -> { strikes++; "ストライク" }
                            else -> { if (strikes < 2) strikes++; "ファウル" }
                        }
                        pitchNum++
                        records.add(
                            PitchRecord(
                                id = nextId++, gameId = game.id, inning = inning, isTop = isTop,
                                batterId = batterId, pitcherId = currentPitcher, pitchNumberInAtBat = pitchNum,
                                pitchResult = pr, outsBefore = outs,
                                runnerStatusBefore = beforeBits, runnerStatusAfter = beforeBits,
                                eventType = PitchRecord.EVENT_PITCH, battingOrder = orderNum,
                                isPitchCounted = true
                            )
                        )
                    }

                    // 打席確定
                    val outcome = rng.nextInt(100)
                    val movements = mutableListOf<RunnerMovement>()
                    var runs = 0
                    var rbi = 0
                    var newOuts = 0
                    var playType = "アウト"
                    var playDetail = "ゴロ"
                    var pitchResult = "インプレイ"
                    var eventType = PitchRecord.EVENT_AT_BAT
                    var fielder: Int? = null
                    var errorFielder: Int? = null
                    var isEarned = true
                    var isPitchCounted = true

                    when {
                        // 安打 (30%)
                        outcome < 30 -> {
                            playType = "安打"
                            when (rng.nextInt(10)) {
                                in 0..5 -> {
                                    playDetail = "単打"; fielder = listOf(4, 6, 7, 8, 9).random(rng)
                                    if (r3 != null) { movements.add(RunnerMovement(r3, 3, 4, cause = "単打")); r3 = null; runs++ }
                                    if (r2 != null) { movements.add(RunnerMovement(r2, 2, 3, cause = "単打")); r3 = r2; r2 = null }
                                    if (r1 != null) { movements.add(RunnerMovement(r1, 1, 2, cause = "単打")); r2 = r1; r1 = null }
                                    movements.add(RunnerMovement(batterId, 0, 1, cause = "単打")); r1 = batterId
                                }
                                in 6..7 -> {
                                    playDetail = "二塁打"; fielder = listOf(7, 8, 9).random(rng)
                                    if (r3 != null) { movements.add(RunnerMovement(r3, 3, 4, cause = "二塁打")); r3 = null; runs++ }
                                    if (r2 != null) { movements.add(RunnerMovement(r2, 2, 4, cause = "二塁打")); r2 = null; runs++ }
                                    if (r1 != null) { movements.add(RunnerMovement(r1, 1, 3, cause = "二塁打")); r3 = r1; r1 = null }
                                    movements.add(RunnerMovement(batterId, 0, 2, cause = "二塁打")); r2 = batterId
                                }
                                8 -> {
                                    playDetail = "三塁打"; fielder = 8
                                    if (r3 != null) { movements.add(RunnerMovement(r3, 3, 4, cause = "三塁打")); r3 = null; runs++ }
                                    if (r2 != null) { movements.add(RunnerMovement(r2, 2, 4, cause = "三塁打")); r2 = null; runs++ }
                                    if (r1 != null) { movements.add(RunnerMovement(r1, 1, 4, cause = "三塁打")); r1 = null; runs++ }
                                    movements.add(RunnerMovement(batterId, 0, 3, cause = "三塁打")); r3 = batterId
                                }
                                else -> {
                                    playDetail = "本塁打"; fielder = 7
                                    if (r3 != null) { movements.add(RunnerMovement(r3, 3, 4, cause = "HR")); r3 = null; runs++ }
                                    if (r2 != null) { movements.add(RunnerMovement(r2, 2, 4, cause = "HR")); r2 = null; runs++ }
                                    if (r1 != null) { movements.add(RunnerMovement(r1, 1, 4, cause = "HR")); r1 = null; runs++ }
                                    movements.add(RunnerMovement(batterId, 0, 4, cause = "HR")); runs++
                                }
                            }
                            rbi = runs
                        }
                        // 四死球 (14%)
                        outcome < 44 -> {
                            playType = "四死球"
                            pitchResult = "ボール"
                            playDetail = if (rng.nextInt(4) == 0) "死球" else "四球"
                            eventType = if (playDetail == "四球") PitchRecord.EVENT_PITCH else PitchRecord.EVENT_AT_BAT
                            if (r1 != null && r2 != null && r3 != null) {
                                movements.add(RunnerMovement(r3, 3, 4, cause = "B")); r3 = null; runs++
                            }
                            if (r1 != null && r2 != null) {
                                movements.add(RunnerMovement(r2, 2, 3, cause = "B")); r3 = r2; r2 = null
                            }
                            if (r1 != null) {
                                movements.add(RunnerMovement(r1, 1, 2, cause = "B")); r2 = r1; r1 = null
                            }
                            movements.add(RunnerMovement(batterId, 0, 1, cause = "B")); r1 = batterId
                            rbi = runs
                        }
                        // 三振 (16%)
                        outcome < 60 -> {
                            playType = "アウト"
                            pitchResult = "ストライク"
                            playDetail = if (rng.nextBoolean()) "空振り三振" else "見逃し三振"
                            eventType = PitchRecord.EVENT_PITCH
                            newOuts = 1
                            movements.add(RunnerMovement(batterId, 0, 0, isOut = true, outCount = outs + 1, cause = "K"))
                        }
                        // エラー (6%)
                        outcome < 66 -> {
                            playType = "エラー"; playDetail = "エラー"
                            fielder = listOf(3, 4, 5, 6).random(rng)
                            errorFielder = fielder
                            isEarned = false
                            if (r3 != null) { movements.add(RunnerMovement(r3, 3, 4, cause = "E$fielder", scoredByError = true)); r3 = null; runs++ }
                            if (r2 != null) { movements.add(RunnerMovement(r2, 2, 3, cause = "E$fielder")); r3 = r2; r2 = null }
                            if (r1 != null) { movements.add(RunnerMovement(r1, 1, 2, cause = "E$fielder")); r2 = r1; r1 = null }
                            movements.add(RunnerMovement(batterId, 0, 1, cause = "E$fielder")); r1 = batterId
                        }
                        // 犠打/犠飛 (6%)
                        outcome < 72 && r3 != null && outs < 2 -> {
                            playType = "アウト"; playDetail = "犠飛"; fielder = 8; newOuts = 1
                            movements.add(RunnerMovement(r3, 3, 4, cause = "SF")); r3 = null; runs++; rbi = 1
                            movements.add(RunnerMovement(batterId, 0, 0, isOut = true, outCount = outs + 1, cause = "8"))
                        }
                        // 通常アウト (残り)
                        else -> {
                            playType = "アウト"
                            playDetail = if (rng.nextBoolean()) "ゴロ" else "フライ"
                            fielder = if (playDetail == "ゴロ") listOf(1, 4, 5, 6).random(rng) else listOf(7, 8, 9).random(rng)
                            newOuts = 1
                            movements.add(RunnerMovement(batterId, 0, 0, isOut = true, outCount = outs + 1, cause = "$fielder"))
                        }
                    }

                    pitchNum++
                    records.add(
                        PitchRecord(
                            id = nextId++, gameId = game.id, inning = inning, isTop = isTop,
                            batterId = batterId, pitcherId = currentPitcher, pitchNumberInAtBat = pitchNum,
                            pitchResult = pitchResult, playResultType = playType, playResultDetail = playDetail,
                            fielderInvolved = fielder, errorFielder = errorFielder,
                            outsBefore = outs, outsRecorded = newOuts, rbi = rbi, runsScored = runs,
                            runnerStatusBefore = beforeBits, runnerStatusAfter = bits(r1, r2, r3),
                            eventType = eventType, battingOrder = orderNum,
                            runnerMovements = movements, isPitchCounted = isPitchCounted,
                            isEarnedRun = isEarned
                        )
                    )
                    if (isTop) visitorTotalRuns += runs else homeTotalRuns += runs
                    outs += newOuts
                    battersInHalf++
                    advanceOrder(isTop)
                }

                // 3アウト未満でイニング打者上限に達した場合は手動チェンジで閉じる
                if (outs < 3 && !walkOffDone) {
                    val nextInning = if (isTop) inning else inning + 1
                    val nextIsTop = !isTop
                    records.add(
                        PitchRecord(
                            id = nextId++, gameId = game.id, inning = nextInning, isTop = nextIsTop,
                            batterId = 0L, pitcherId = 0L, pitchNumberInAtBat = 0,
                            pitchResult = "チェンジ", outsBefore = outs,
                            runnerStatusBefore = bits(r1, r2, r3), runnerStatusAfter = "000",
                            eventType = PitchRecord.EVENT_INNING_CHANGE, isPitchCounted = false
                        )
                    )
                }
            }
        }

        val finalGame = if (profile == ScenarioProfile.OVER_COUNT_AND_LOTTERY && visitorTotalRuns == homeTotalRuns) {
            game.copy(endReason = if (gameIndex % 2 == 0) "抽選勝ち" else "抽選負け")
        } else if (profile == ScenarioProfile.OVER_COUNT_AND_LOTTERY) {
            // 確率的に抽選決着ラベルを検証対象へ含める
            game.copy(endReason = if (myIsHome == (homeTotalRuns >= visitorTotalRuns)) "抽選勝ち" else "抽選負け")
        } else {
            game
        }

        return SimulatedGame(
            gameIndex = gameIndex,
            profile = profile,
            game = finalGame,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            visitorPlayers = visitorPlayers,
            homePlayers = homePlayers,
            lineups = lineups,
            records = records,
            substitutions = substitutions,
            myIsHome = myIsHome
        )
    }

    private fun assertThreeWayConsistencyAndLayout(sim: SimulatedGame) {
        val ctx = "[seed=$SEED, game=${sim.gameIndex}, profile=${sim.profile}, myIsHome=${sim.myIsHome}]"
        val allPlayers = sim.visitorPlayers + sim.homePlayers

        // 1. GameStateReducer.reduceGameState
        val live = GameStateReducer.reduceGameState(sim.game, sim.lineups, sim.records)

        // 2. ScoreSheetModelBuilder.buildScoreSheetModel（先攻・後攻）
        val sheetTop = GameStateReducer.buildScoreSheetModel(
            isTop = true,
            game = sim.game,
            visitorTeam = sim.visitorTeam,
            homeTeam = sim.homeTeam,
            lineups = sim.lineups,
            allPlayers = allPlayers,
            pitchRecords = sim.records
        )
        val sheetBottom = GameStateReducer.buildScoreSheetModel(
            isTop = false,
            game = sim.game,
            visitorTeam = sim.visitorTeam,
            homeTeam = sim.homeTeam,
            lineups = sim.lineups,
            allPlayers = allPlayers,
            pitchRecords = sim.records
        )

        // 3. StatsCalculator.calculate
        val snapshot = StatsCalculator.calculate(
            teams = listOf(sim.homeTeam, sim.visitorTeam),
            players = allPlayers,
            games = listOf(sim.game),
            pitchRecords = sim.records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )

        // === (1) vs (2): GameStateReducer vs ScoreSheetModel ===
        assertSheetMatchesReducer(ctx, "先攻", sheetTop, live.visitorTeamStats, live.homeTeamStats)
        assertSheetMatchesReducer(ctx, "後攻", sheetBottom, live.homeTeamStats, live.visitorTeamStats)

        // === (1) vs (3): GameStateReducer vs StatsCalculator（自チーム） ===
        val myAttack = if (sim.myIsHome) live.homeTeamStats else live.visitorTeamStats
        val oppAttack = if (sim.myIsHome) live.visitorTeamStats else live.homeTeamStats
        val oppIds = (if (sim.myIsHome) sim.visitorPlayers else sim.homePlayers).map { it.id }.toSet()
        val myIds = (if (sim.myIsHome) sim.homePlayers else sim.visitorPlayers).map { it.id }.toSet()
        val myPitchers = live.pitcherStatsMap.filterKeys { it in myIds }.values
        val oppPitchers = live.pitcherStatsMap.filterKeys { it in oppIds }.values

        assertEquals("$ctx 試合数", 1, snapshot.record.games)
        assertEquals(
            "$ctx 勝敗分合計 == 試合数",
            1,
            snapshot.record.wins + snapshot.record.losses + snapshot.record.draws
        )
        val expectedWin = if (myAttack.runs > oppAttack.runs) 1 else 0
        val expectedLoss = if (myAttack.runs < oppAttack.runs) 1 else 0
        val expectedDraw = if (myAttack.runs == oppAttack.runs) 1 else 0
        assertEquals("$ctx 勝利数", expectedWin, snapshot.record.wins)
        assertEquals("$ctx 敗戦数", expectedLoss, snapshot.record.losses)
        assertEquals("$ctx 引分数", expectedDraw, snapshot.record.draws)

        assertEquals("$ctx チーム得点", myAttack.runs, snapshot.record.runsScored)
        assertEquals("$ctx チーム失点", oppAttack.runs, snapshot.record.runsAllowed)
        assertEquals("$ctx チーム打数", myAttack.atBats, snapshot.teamBatting.ab)
        assertEquals("$ctx チーム安打", myAttack.hits, snapshot.teamBatting.hits)
        assertEquals("$ctx チーム四死球", myAttack.walks, snapshot.teamBatting.bbAndHbp)
        assertEquals("$ctx チーム三振", myAttack.strikeouts, snapshot.teamBatting.strikeouts)
        assertEquals("$ctx チーム盗塁", myAttack.stolenBases, snapshot.teamBatting.stolenBases)

        assertEquals(
            "$ctx チーム投球アウト数",
            myPitchers.sumOf { it.outsRecorded },
            snapshot.teamPitching.outsRecorded
        )
        assertEquals(
            "$ctx チーム投手自責点",
            myPitchers.sumOf { it.earnedRuns },
            snapshot.teamPitching.earnedRuns
        )
        assertEquals(
            "$ctx 相手投手失点合計 == 自チーム得点",
            myAttack.runs,
            oppPitchers.sumOf { it.runsAllowed }
        )

        // === ScoreSheetLayoutHelper 安全性検証（先攻・後攻） ===
        assertLayoutHelperSafe(ctx, "先攻", sheetTop)
        assertLayoutHelperSafe(ctx, "後攻", sheetBottom)
    }

    private fun applyRandomPostGameEdit(sim: SimulatedGame): SimulatedGame? {
        // ランナーなし時のゴロまたは単打を別結果へ事後編集し、normalizeHalfInningAfterEdit 後の3者一致を検証
        val target = sim.records.firstOrNull {
            it.eventType == PitchRecord.EVENT_AT_BAT &&
                it.runnerStatusBefore == "000" &&
                it.playResultDetail in setOf("ゴロ", "フライ", "ライナー", "単打")
        } ?: return null

        val newDetail = when (target.playResultDetail) {
            "単打" -> "二塁打"
            else -> "単打"
        }
        val editedRecord = PitchRecordEditHelper.applyPlayResultEdit(
            record = target,
            newDetail = newDetail,
            fielderInvolved = 7,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = target.batterId,
            pitcherId = target.pitcherId
        )
        val replaced = sim.records.map { if (it.id == target.id) editedRecord else it }
        val normalizedUpdates = PitchRecordEditHelper.normalizeHalfInningAfterEdit(
            allRecords = replaced,
            inning = target.inning,
            isTop = target.isTop,
            editedRecordId = target.id
        ).associateBy { it.id }
        val finalRecords = replaced.map { normalizedUpdates[it.id] ?: it }
        return sim.copy(records = finalRecords)
    }

    private fun assertHighlightPrivacy(sim: SimulatedGame) {
        val ctx = "[seed=$SEED, game=${sim.gameIndex}, privacy=UNIFORM_NUMBER_ONLY]"
        val allPlayers = sim.visitorPlayers + sim.homePlayers
        val live = GameStateReducer.reduceGameState(sim.game, sim.lineups, sim.records)
        val visitorPitchers = sim.visitorPlayers.mapNotNull { p ->
            live.pitcherStatsMap[p.id]?.let { p to it }
        }
        val homePitchers = sim.homePlayers.mapNotNull { p ->
            live.pitcherStatsMap[p.id]?.let { p to it }
        }
        val result = GameHighlightGenerator.generate(
            game = sim.game,
            visitorTeam = sim.visitorTeam,
            homeTeam = sim.homeTeam,
            liveState = live,
            pitchRecords = sim.records,
            allPlayers = allPlayers,
            visitorPitchers = visitorPitchers,
            homePitchers = homePitchers,
            options = GameHighlightOptions(
                privacyMode = PlayerNamePrivacyMode.UNIFORM_NUMBER_ONLY,
                teamScope = HighlightTeamScope.ALL_TEAMS
            )
        )
        for (player in allPlayers) {
            assertFalse(
                "$ctx 実名(${player.name})がハイライトに混入していないこと",
                result.fullText.contains(player.name)
            )
        }
    }

    private fun assertBatchCrossFeatureInvariants(
        teams: List<Team>,
        players: List<Player>,
        games: List<Game>,
        records: List<PitchRecord>,
        lineups: List<GameLineup>,
        substitutions: List<GameSubstitution>,
        myTeamId: Long
    ) {
        val filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        val snapshot = StatsCalculator.calculate(
            teams = teams,
            players = players,
            games = games,
            pitchRecords = records,
            filter = filter
        )

        // PlayerAbilityCalculator: 全特能 progressRatio が isFinite()、レーダー各軸 0..99
        val abilities = PlayerAbilityCalculator.calculateAll(
            teams = teams,
            players = players,
            games = games,
            pitchRecords = records,
            lineups = lineups,
            substitutions = substitutions,
            attendanceRecords = emptyList(),
            filter = filter,
            snapshot = snapshot
        )
        assertTrue("PlayerAbilityCalculator の結果が生成されていること", abilities.isNotEmpty())
        for ((playerId, profile) in abilities) {
            val radar = profile.radar
            val axes = listOf(
                "contact" to radar.contact,
                "power" to radar.power,
                "speed" to radar.speed,
                "eye" to radar.eye,
                "pitchingOrContribution" to radar.pitchingOrContribution,
                "defense" to radar.defense
            )
            for ((axisName, value) in axes) {
                assertTrue("Player($playerId) radar.$axisName must be in 0..99 (was $value)", value in 0..99)
            }
            for (badge in profile.badges) {
                assertTrue(
                    "Player($playerId) badge(${badge.definition.id}).progressRatio must be finite",
                    badge.progressRatio.isFinite()
                )
            }
        }

        // SplitStatsCalculator & SprayChartCalculator: 座標範囲内・NaNなし
        val finishedScoreGames = filterScoreGamesForStats(games, myTeamId, filter).filter { it.isFinished }
        val finishedGameIds = finishedScoreGames.map { it.id }.toSet()
        val finishedRecords = records.filter { it.gameId in finishedGameIds }
        val battingSplits = calculateBattingSplits(finishedRecords)
        assertTrue("battingSplits.risp.pa >= 0", battingSplits.risp.pa >= 0)
        assertTrue("battingSplits.basesEmpty.pa >= 0", battingSplits.basesEmpty.pa >= 0)

        val tacticalSplits = calculateTeamTacticalSplits(finishedScoreGames, finishedRecords, myTeamId)
        assertTrue("tacticalSplits.totalRunsScored >= 0", tacticalSplits.totalRunsScored >= 0)

        val spray = calculateSprayChart(finishedRecords)
        for (pt in spray.points) {
            assertTrue("SprayPoint.x must be finite and in 0..1 (was ${pt.x})", pt.x.isFinite() && pt.x in 0f..1f)
            assertTrue("SprayPoint.y must be finite and in 0..1 (was ${pt.y})", pt.y.isFinite() && pt.y in 0f..1f)
        }
    }

    private fun assertSheetMatchesReducer(
        ctx: String,
        side: String,
        sheet: ScoreSheetModel,
        attackStats: com.example.baseballscoresheet.ui.score.TeamBoxStats,
        defenseStats: com.example.baseballscoresheet.ui.score.TeamBoxStats
    ) {
        val colRuns = sheet.inningColumnStats.values.sumOf { it.runs }
        val colHits = sheet.inningColumnStats.values.sumOf { it.hits }
        val colErrors = sheet.inningColumnStats.values.sumOf { it.errors }
        val rowRbi = sheet.rows.sumOf { it.stats.rbi }
        val rowLob = sheet.rows.sumOf { it.stats.leftOnBase }
        val cellScoredCount = sheet.cells.values.count { it.scored }

        assertEquals("$ctx [$side] イニング別得点合計", attackStats.runs, colRuns)
        assertEquals("$ctx [$side] cell.scored 合計 == 得点", attackStats.runs, cellScoredCount)
        assertEquals("$ctx [$side] イニング別安打合計", attackStats.hits, colHits)
        assertEquals("$ctx [$side] イニング別失策合計", defenseStats.errors, colErrors)
        assertEquals("$ctx [$side] 打点合計", attackStats.rbi, rowRbi)
        assertTrue("$ctx [$side] 残塁 >= 0", rowLob >= 0)
    }

    private fun assertLayoutHelperSafe(ctx: String, side: String, sheet: ScoreSheetModel) {
        val maxCol = maxOf(1, sheet.maxColumn)
        val pageWidth = ScoreSheetLayoutHelper.computePageWidth(maxCol)
        assertFiniteNonNegative("$ctx [$side] computePageWidth", pageWidth)
        assertTrue("$ctx [$side] pageWidth > 0", pageWidth > 0f)

        val cellWidth = ScoreSheetLayoutHelper.computeInningCellWidth(maxCol, pageWidth)
        assertFiniteNonNegative("$ctx [$side] computeInningCellWidth", cellWidth)
        assertTrue("$ctx [$side] cellWidth > 0", cellWidth > 0f)

        for (cell in sheet.cells.values) {
            val grid = ScoreSheetLayoutHelper.computePitchSymbolGrid(cell.pitchSymbols.size, availH = 38f)
            assertTrue("$ctx [$side] pitchGrid.columns in 1..3", grid.columns in 1..3)
            assertTrue("$ctx [$side] pitchGrid.rowsPerColumn >= 1", grid.rowsPerColumn >= 1)
            assertFiniteNonNegative("$ctx [$side] pitchGrid.rowPitch", grid.rowPitch)
            assertFiniteNonNegative("$ctx [$side] pitchGrid.textSize", grid.textSize)

            val room = ScoreSheetLayoutHelper.computeFirstBaseRoomLayout(
                midX = cellWidth / 2f,
                rightEdgeX = cellWidth,
                bottomRoomBaseline = 36f,
                isInningEnd = cell.isInningEnd
            )
            assertFiniteNonNegative("$ctx [$side] firstBase.cx", room.cx)
            assertFiniteNonNegative("$ctx [$side] firstBase.maxWidth", room.maxWidth)
            assertFiniteNonNegative("$ctx [$side] firstBase.baselineY", room.baselineY)

            val measuredW = (cell.dest1Cause?.length ?: 0) * 6.5f
            val fitted = ScoreSheetLayoutHelper.computeFittedTextScale(measuredW, room.maxWidth)
            assertFiniteNonNegative("$ctx [$side] fitted.fontScale", fitted.fontScale)
            assertFiniteNonNegative("$ctx [$side] fitted.scaleX", fitted.scaleX)
            assertTrue("$ctx [$side] fitted.fontScale > 0", fitted.fontScale > 0f)
            assertTrue("$ctx [$side] fitted.scaleX > 0", fitted.scaleX > 0f)
        }
    }

    private fun assertFiniteNonNegative(label: String, value: Float) {
        assertFalse("$label must not be NaN", value.isNaN())
        assertFalse("$label must not be Infinite", value.isInfinite())
        assertTrue("$label must be >= 0 (was $value)", value >= 0f)
    }
}
