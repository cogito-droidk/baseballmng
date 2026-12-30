package com.example.baseballscoresheet.ui.setup

import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LineupSubstitutionLogicTest {

    private val teamId = 1L
    private val gameId = 100L

    private fun player(id: Long, name: String, number: Int = id.toInt()): Player {
        return Player(
            id = id,
            teamId = teamId,
            name = name,
            kana = name,
            defaultUniformNumber = number,
            throwBat = "右投右打"
        )
    }

    private fun starter(playerId: Long, order: Int, pos: String): GameLineup {
        return GameLineup(
            gameId = gameId,
            playerId = playerId,
            teamId = teamId,
            battingOrder = order,
            position = pos,
            isStarter = true
        )
    }

    private fun bench(playerId: Long, pos: String = "控え"): GameLineup {
        return GameLineup(
            gameId = gameId,
            playerId = playerId,
            teamId = teamId,
            battingOrder = 0,
            position = pos,
            isStarter = false
        )
    }

    private fun samplePlayers(): List<Player> = listOf(
        player(1, "山田"),
        player(2, "佐藤"),
        player(3, "鈴木"),
        player(4, "高橋"),
        player(5, "田中"),
        player(6, "伊藤"),
        player(7, "渡辺"),
        player(8, "中村"),
        player(9, "小林"),
        player(10, "加藤"),
        player(11, "吉田"),
        player(12, "山本")
    )

    private fun sampleStarters(): List<GameLineup> = listOf(
        starter(1, 1, "ピッチャー"),
        starter(2, 2, "キャッチャー"),
        starter(3, 3, "ファースト"),
        starter(4, 4, "セカンド"),
        starter(5, 5, "サード"),
        starter(6, 6, "ショート"),
        starter(7, 7, "レフト"),
        starter(8, 8, "センター"),
        starter(9, 9, "ライト"),
        bench(10, "控え"),
        bench(11, "控え"),
        bench(12, "休み")
    )

    @Test
    fun swapTwoFielders_preservesBattingOrderAndSwapsPositions() {
        val players = samplePlayers()
        val prev = sampleStarters()
        // 山田(1番・投) と 佐藤(2番・捕) の守備位置のみ入れ替え
        val next = prev.map {
            when (it.playerId) {
                1L -> it.copy(position = "キャッチャー")
                2L -> it.copy(position = "ピッチャー")
                else -> it
            }
        }

        val steps = LineupSubstitutionLogic.generateSubStepsFromDiff(
            inningLabel = "3回",
            prevLineups = prev,
            nextLineups = next,
            teamPlayers = players,
            maxBattingOrder = 9,
            useDH = false,
            baseId = 1000L
        )

        assertEquals(1, steps.size)
        assertTrue(steps[0].description.startsWith("投手交代:"))

        val recomputed = LineupSubstitutionLogic.computeEffectiveLineups(
            starterLineups = prev,
            subSteps = steps,
            targetInning = "3回",
            teamPlayers = players,
            simGameId = gameId,
            teamId = teamId,
            isTeeBall = false,
            isTossBall = false
        ).associateBy { it.playerId }

        assertEquals("キャッチャー", recomputed[1L]?.position)
        assertEquals(1, recomputed[1L]?.battingOrder)
        assertEquals("ピッチャー", recomputed[2L]?.position)
        assertEquals(2, recomputed[2L]?.battingOrder)
    }

    @Test
    fun threeWayPositionRotation_recomputesCorrectly() {
        val players = samplePlayers()
        val prev = sampleStarters()
        // 3番ファースト→サード、5番サード→ショート、6番ショート→ファースト
        val next = prev.map {
            when (it.playerId) {
                3L -> it.copy(position = "サード")
                5L -> it.copy(position = "ショート")
                6L -> it.copy(position = "ファースト")
                else -> it
            }
        }

        val steps = LineupSubstitutionLogic.generateSubStepsFromDiff(
            inningLabel = "4回",
            prevLineups = prev,
            nextLineups = next,
            teamPlayers = players,
            maxBattingOrder = 9,
            useDH = false,
            baseId = 1000L
        )

        assertEquals(1, steps.size)
        assertTrue(steps[0].description.startsWith("守備ローテーション:"))

        val recomputed = LineupSubstitutionLogic.computeEffectiveLineups(
            starterLineups = prev,
            subSteps = steps,
            targetInning = "4回",
            teamPlayers = players,
            simGameId = gameId,
            teamId = teamId,
            isTeeBall = false,
            isTossBall = false
        ).associateBy { it.playerId }

        assertEquals("サード", recomputed[3L]?.position)
        assertEquals(3, recomputed[3L]?.battingOrder)
        assertEquals("ショート", recomputed[5L]?.position)
        assertEquals(5, recomputed[5L]?.battingOrder)
        assertEquals("ファースト", recomputed[6L]?.position)
        assertEquals(6, recomputed[6L]?.battingOrder)
    }

    @Test
    fun twoSimultaneousBenchSubstitutions_preserveEachBattingOrder() {
        val players = samplePlayers()
        val prev = sampleStarters()
        // 3番 鈴木(一) → 控、加藤(控) → 3番(一)
        // 9番 小林(右) → 控、吉田(控) → 9番(右)
        val next = prev.map {
            when (it.playerId) {
                3L -> it.copy(isStarter = false, battingOrder = 0, position = "控え")
                10L -> it.copy(isStarter = true, battingOrder = 3, position = "ファースト")
                9L -> it.copy(isStarter = false, battingOrder = 0, position = "控え")
                11L -> it.copy(isStarter = true, battingOrder = 9, position = "ライト")
                else -> it
            }
        }

        val steps = LineupSubstitutionLogic.generateSubStepsFromDiff(
            inningLabel = "5回",
            prevLineups = prev,
            nextLineups = next,
            teamPlayers = players,
            maxBattingOrder = 9,
            useDH = false,
            baseId = 2000L
        )

        assertEquals(2, steps.size)

        val recomputed = LineupSubstitutionLogic.computeEffectiveLineups(
            starterLineups = prev,
            subSteps = steps,
            targetInning = "5回",
            teamPlayers = players,
            simGameId = gameId,
            teamId = teamId,
            isTeeBall = false,
            isTossBall = false
        ).associateBy { it.playerId }

        assertEquals(3, recomputed[10L]?.battingOrder)
        assertEquals("ファースト", recomputed[10L]?.position)
        assertFalse(recomputed[3L]?.isStarter ?: true)

        assertEquals(9, recomputed[11L]?.battingOrder)
        assertEquals("ライト", recomputed[11L]?.position)
        assertFalse(recomputed[9L]?.isStarter ?: true)
    }

    @Test
    fun pitcherMoveToFirstAndBenchEntersAsPitcher_recomputesCorrectly() {
        val players = samplePlayers()
        val prev = sampleStarters()
        // 1番 山田(投→一)、3番 鈴木(一→控)、控え 加藤(控→投・3番引き継ぎ)
        val next = prev.map {
            when (it.playerId) {
                1L -> it.copy(position = "ファースト")
                3L -> it.copy(isStarter = false, battingOrder = 0, position = "控え")
                10L -> it.copy(isStarter = true, battingOrder = 3, position = "ピッチャー")
                else -> it
            }
        }

        val steps = LineupSubstitutionLogic.generateSubStepsFromDiff(
            inningLabel = "4回",
            prevLineups = prev,
            nextLineups = next,
            teamPlayers = players,
            maxBattingOrder = 9,
            useDH = false,
            baseId = 3000L
        )

        val recomputed = LineupSubstitutionLogic.computeEffectiveLineups(
            starterLineups = prev,
            subSteps = steps,
            targetInning = "4回",
            teamPlayers = players,
            simGameId = gameId,
            teamId = teamId,
            isTeeBall = false,
            isTossBall = false
        ).associateBy { it.playerId }

        assertEquals(1, recomputed[1L]?.battingOrder)
        assertEquals("ファースト", recomputed[1L]?.position)
        assertEquals(3, recomputed[10L]?.battingOrder)
        assertEquals("ピッチャー", recomputed[10L]?.position)
        assertFalse(recomputed[3L]?.isStarter ?: true)
    }

    @Test
    fun noDiff_returnsEmptySubSteps() {
        val players = samplePlayers()
        val prev = sampleStarters()

        val steps = LineupSubstitutionLogic.generateSubStepsFromDiff(
            inningLabel = "3回",
            prevLineups = prev,
            nextLineups = prev,
            teamPlayers = players,
            maxBattingOrder = 9,
            useDH = false
        )

        assertTrue(steps.isEmpty())
    }

    @Test
    fun buildInningMatrix_tracksChangesActiveCountAndHidesResting() {
        val players = samplePlayers()
        val starters = sampleStarters()
        val subSteps = listOf(
            SubStep(
                id = 1L,
                inning = "4回",
                description = "交代: 鈴木 (一→控) ➡ 加藤 (控→一)"
            )
        )

        val (innings, rows) = LineupSubstitutionLogic.buildInningMatrix(
            starterLineups = starters,
            subSteps = subSteps,
            teamPlayers = players,
            simGameId = gameId,
            teamId = teamId,
            isTeeBall = false,
            isTossBall = false,
            useDH = false,
            maxInnings = 7,
            hideRestingPlayers = true
        )

        assertEquals(listOf("1回", "2回", "3回", "4回", "5回", "6回", "7回"), innings)
        // 休み（山本 id=12）が除外されていること
        assertTrue(rows.none { it.player.id == 12L })

        val suzukiRow = rows.first { it.player.id == 3L }
        assertEquals(3, suzukiRow.activeInningCount) // 1, 2, 3回
        assertFalse(suzukiRow.cells[2].isChangedFromPrev) // 3回は変更なし
        assertTrue(suzukiRow.cells[3].isChangedFromPrev)  // 4回で一→控に変更
        assertEquals("控", suzukiRow.cells[3].positionShort)

        val katoRow = rows.first { it.player.id == 10L }
        assertEquals(4, katoRow.activeInningCount) // 4, 5, 6, 7回
        assertTrue(katoRow.cells[3].isChangedFromPrev) // 4回で控→一に変更
        assertEquals("一", katoRow.cells[3].positionShort)
    }

    @Test
    fun generateSubStepsFromDiff_doesNotEmitBenchOutWhenPlayerRemainsStarterInAnotherOrder() {
        val players = samplePlayers()
        val prev = sampleStarters()
        // 1番山田(投)と2番佐藤(捕)の打順を入れ替え（両者ともスタメンのまま）
        val next = prev.map {
            when (it.playerId) {
                1L -> it.copy(battingOrder = 2)
                2L -> it.copy(battingOrder = 1)
                else -> it
            }
        }

        val steps = LineupSubstitutionLogic.generateSubStepsFromDiff(
            inningLabel = "3回",
            prevLineups = prev,
            nextLineups = next,
            teamPlayers = players,
            maxBattingOrder = 9,
            useDH = false,
            baseId = 1000L
        )

        assertTrue("スタメン同士の打順変更で控え退場ステップが出ないこと: $steps", steps.none { it.description.contains("控") })
    }

    @Test
    fun buildInningMatrix_supportsExtraInningsBeyondNine() {
        val players = samplePlayers()
        val starters = sampleStarters()
        val subSteps = listOf(
            SubStep(id = 1L, inning = "11回", description = "交代: 鈴木 (一→控) ➡ 加藤 (控→一)")
        )

        val (innings, _) = LineupSubstitutionLogic.buildInningMatrix(
            starterLineups = starters,
            subSteps = subSteps,
            teamPlayers = players,
            simGameId = gameId,
            teamId = teamId,
            isTeeBall = false,
            isTossBall = false,
            useDH = false,
            maxInnings = 12,
            hideRestingPlayers = true
        )

        assertEquals(12, innings.size)
        assertEquals("12回", innings.last())
    }

    @Test
    fun inningSortValue_ordersTopBeforeBottomWithinSameInning() {
        assertEquals(1.0, LineupSubstitutionLogic.inningSortValue("1回"), 0.0001)
        assertEquals(1.0, LineupSubstitutionLogic.inningSortValue("1回表"), 0.0001)
        assertEquals(1.5, LineupSubstitutionLogic.inningSortValue("1回裏"), 0.0001)
        assertTrue(
            LineupSubstitutionLogic.inningSortValue("1回表") <
                LineupSubstitutionLogic.inningSortValue("1回裏")
        )
    }

    @Test
    fun parseSubStepAssignments_preservesParenthesesAndColonsInPlayerNames() {
        val parsed = LineupSubstitutionLogic.parseSubStepAssignments(
            "交代: 山田(兄) (遊→投) ➡ 佐藤(6年) (投→遊)"
        )
        assertEquals(
            listOf(
                SubAssignment("山田(兄)", "遊", "投"),
                SubAssignment("佐藤(6年)", "投", "遊")
            ),
            parsed
        )

        val colonName = LineupSubstitutionLogic.parseSubStepAssignments("交代: 田中:兄 (一→控)")
        assertEquals(
            listOf(SubAssignment("田中:兄", "一", "控")),
            colonName
        )
    }

    @Test
    fun parseSubStepAssignments_stripsTrailingOrderTagBeforeSplitting() {
        val parsed = LineupSubstitutionLogic.parseSubStepAssignments(
            "交代: 山田 (遊→控) ➡ 佐藤 (控→遊) (3番)"
        )
        assertEquals(2, parsed.size)
        assertEquals("山田", parsed[0].playerName)
        assertEquals("佐藤", parsed[1].playerName)
        assertEquals(3, parsed[1].targetBattingOrder)
    }

    @Test
    fun inningSortValueAndNumber_extractOnlyFirstNumericToken() {
        assertEquals(3, LineupSubstitutionLogic.inningNumber("3回表(2)"))
        assertEquals(3.5, LineupSubstitutionLogic.inningSortValue("3回裏(2)"), 0.0001)
    }

    @Test
    fun parseSubStepAssignments_supportsFullWidthParentheses() {
        val parsed = LineupSubstitutionLogic.parseSubStepAssignments("交代: 山田 （遊→投）")
        assertEquals(
            listOf(SubAssignment("山田", "遊", "投")),
            parsed
        )
    }

    @Test
    fun computeEffectiveLineups_resolvesSameNamePairSubstitutionByPlayerIds() {
        val players = listOf(
            Player(id = 1L, teamId = teamId, name = "山田", kana = "", defaultUniformNumber = 1, throwBat = "右投右打"),
            Player(id = 2L, teamId = teamId, name = "山田", kana = "", defaultUniformNumber = 2, throwBat = "右投右打")
        )
        val starters = listOf(
            GameLineup(gameId, 1L, teamId, battingOrder = 1, position = "ショート", isStarter = true),
            GameLineup(gameId, 2L, teamId, battingOrder = 0, position = "控え", isStarter = false)
        )
        val subStep = SubStep(
            id = 10L,
            inning = "3回",
            description = "交代: 山田 (遊→控) ➡ 山田 (控→遊)",
            playerId = 2L,
            outPlayerId = 1L,
            inPlayerId = 2L
        )
        val effective = LineupSubstitutionLogic.computeEffectiveLineups(
            starterLineups = starters,
            subSteps = listOf(subStep),
            targetInning = "3回",
            teamPlayers = players,
            simGameId = gameId,
            teamId = teamId,
            isTeeBall = false,
            isTossBall = false
        )
        val p1 = effective.first { it.playerId == 1L }
        val p2 = effective.first { it.playerId == 2L }
        assertFalse(p1.isStarter)
        assertEquals("控え", p1.position)
        assertTrue(p2.isStarter)
        assertEquals(1, p2.battingOrder)
        assertEquals("ショート", p2.position)
    }

    @Test
    fun buildQuickAddSubStep_roundTripsThroughParseSubStepAssignments() {
        val players = listOf(
            Player(id = 1L, teamId = teamId, name = "田中", kana = "", defaultUniformNumber = 1, throwBat = "右投右打"),
            Player(id = 2L, teamId = teamId, name = "鈴木", kana = "", defaultUniformNumber = 2, throwBat = "右投右打"),
            Player(id = 3L, teamId = teamId, name = "佐藤", kana = "", defaultUniformNumber = 3, throwBat = "右投右打")
        )
        val posMap = mapOf(1L to "投", 2L to "遊", 3L to "控")

        // 投手交代（3人連動）
        val pitcherStep = requireNotNull(
            buildQuickAddSubStep(
                subModeIndex = 0,
                selectedInning = "3",
                teamPlayers = players,
                currentPitcher = players[0],
                newPitcherId = 2L,
                formerPitcherDestination = "控え",
                selectedRotationPlayerIds = emptyList(),
                selectedPlayerIdForSub = null,
                selectedNewPosition = "",
                occupyingPlayer = null,
                swapOccupyingPlayer = false,
                getPosition = { posMap[it.id] ?: "控" }
            )
        )
        assertEquals(1L, pitcherStep.outPlayerId)
        assertEquals(2L, pitcherStep.inPlayerId)
        val parsedPitcher = LineupSubstitutionLogic.parseSubStepAssignments(pitcherStep.description)
        assertEquals(2, parsedPitcher.size)
        assertEquals("田中", parsedPitcher[0].playerName)
        assertEquals("鈴木", parsedPitcher[1].playerName)

        // 選手交代（控え→守備）
        val subStep = requireNotNull(
            buildQuickAddSubStep(
                subModeIndex = 2,
                selectedInning = "4",
                teamPlayers = players,
                currentPitcher = players[0],
                newPitcherId = null,
                formerPitcherDestination = "控え",
                selectedRotationPlayerIds = listOf(2L),
                selectedPlayerIdForSub = 3L,
                selectedNewPosition = "",
                occupyingPlayer = null,
                swapOccupyingPlayer = false,
                getPosition = { posMap[it.id] ?: "控" }
            )
        )
        assertEquals(2L, subStep.outPlayerId)
        assertEquals(3L, subStep.inPlayerId)
        val parsedSub = LineupSubstitutionLogic.parseSubStepAssignments(subStep.description)
        assertEquals(2, parsedSub.size)
        assertEquals("鈴木", parsedSub[0].playerName)
        assertEquals("佐藤", parsedSub[1].playerName)
    }

    @Test
    fun parseSubStepAssignments_handlesColonFormatWithPrefixAndFullWidthColon() {
        val halfWidth = LineupSubstitutionLogic.parseSubStepAssignments("交代: 山田 太郎: 投 → 遊")
        assertEquals(listOf(SubAssignment("山田 太郎", "投", "遊")), halfWidth)

        val fullWidth = LineupSubstitutionLogic.parseSubStepAssignments("守備変更：山田 太郎：投 → 遊")
        assertEquals(listOf(SubAssignment("山田 太郎", "投", "遊")), fullWidth)
    }

    @Test
    fun computeEffectiveLineups_excludesBottomInningStepWhenTargetingTopInning() {
        val players = samplePlayers()
        val starters = sampleStarters()
        val steps = listOf(
            SubStep(id = 1L, inning = "3回裏", description = "交代: 山田 (投→控) ➡ 加藤 (控→投)")
        )
        val top3 = LineupSubstitutionLogic.computeEffectiveLineups(
            starterLineups = starters,
            subSteps = steps,
            targetInning = "3回表",
            teamPlayers = players,
            simGameId = gameId,
            teamId = teamId,
            isTeeBall = false,
            isTossBall = false
        ).associateBy { it.playerId }
        val bottom3 = LineupSubstitutionLogic.computeEffectiveLineups(
            starterLineups = starters,
            subSteps = steps,
            targetInning = "3回裏",
            teamPlayers = players,
            simGameId = gameId,
            teamId = teamId,
            isTeeBall = false,
            isTossBall = false
        ).associateBy { it.playerId }

        assertEquals("ピッチャー", top3[1L]?.position)
        assertEquals("控え", bottom3[1L]?.position)
        assertEquals("ピッチャー", bottom3[10L]?.position)
    }

    @Test
    fun subStepDefaultIds_areStrictlyUniqueWithinSameMillisecond() {
        val ids = (1..20).map { SubStep(inning = "1回", description = "交代$it").id }
        assertEquals(ids.size, ids.distinct().size)
    }

    @Test
    fun parseSubStepAssignments_doesNotSpreadTrailingOrderTagAcrossMultipleSegments() {
        val parsed = LineupSubstitutionLogic.parseSubStepAssignments(
            "交代: 山田 (遊→控) ➡ 佐藤 (控→遊) (3番)"
        )
        assertEquals(2, parsed.size)
        assertEquals(null, parsed[0].targetBattingOrder)
        assertEquals(3, parsed[1].targetBattingOrder)

        val single = LineupSubstitutionLogic.parseSubStepAssignments(
            "交代: 佐藤 (控→遊) (3番)"
        )
        assertEquals(1, single.size)
        assertEquals(3, single[0].targetBattingOrder)
    }

    @Test
    fun computeEffectiveLineups_doesNotMisreadOrderNumberInsidePlayerName() {
        val players = listOf(
            Player(id = 1L, teamId = teamId, name = "高橋", kana = "", defaultUniformNumber = 1, throwBat = "右投右打"),
            Player(id = 2L, teamId = teamId, name = "田中", kana = "", defaultUniformNumber = 2, throwBat = "右投右打"),
            Player(id = 10L, teamId = teamId, name = "山田1番", kana = "", defaultUniformNumber = 10, throwBat = "右投右打")
        )
        val starters = listOf(
            GameLineup(gameId, 1L, teamId, battingOrder = 1, position = "ショート", isStarter = true),
            GameLineup(gameId, 2L, teamId, battingOrder = 2, position = "セカンド", isStarter = true),
            GameLineup(gameId, 10L, teamId, battingOrder = 0, position = "控え", isStarter = false)
        )
        // 2番・田中が退き、名前に「1番」を含む山田1番が入っても、1番打順とは誤認せず2番を引き継ぐ
        val steps = listOf(
            SubStep(id = 1L, inning = "3回", description = "交代: 田中 (二→控) ➡ 山田1番 (控→二)")
        )
        val result = LineupSubstitutionLogic.computeEffectiveLineups(
            starterLineups = starters,
            subSteps = steps,
            targetInning = "3回",
            teamPlayers = players,
            simGameId = gameId,
            teamId = teamId,
            isTeeBall = false,
            isTossBall = false
        ).associateBy { it.playerId }
        assertEquals(1, result[1L]?.battingOrder)
        assertEquals(2, result[10L]?.battingOrder)
    }

    @Test
    fun remapSubStepsForOrder_updatesTargetBattingOrderAndTrailingOrderTag() {
        val oldOrder = mapOf(1L to 1, 2L to 2, 3L to 3)
        val steps = listOf(
            SubStep(
                id = 1L,
                inning = "3回",
                description = "交代: 選手1 (遊→控) ➡ 選手9 (控→遊) (1番)",
                targetBattingOrder = 1,
                outPlayerId = 1L,
                inPlayerId = 9L
            )
        )
        // 選手1を3番へ移動
        val remapped = remapSubStepsForOrder(
            orderedIds = listOf(2L, 3L, 1L),
            oldStarterOrderByPlayer = oldOrder,
            steps = steps
        )
        assertEquals(3, remapped.single().targetBattingOrder)
        assertTrue(remapped.single().description.endsWith("(3番)"))
    }
}
