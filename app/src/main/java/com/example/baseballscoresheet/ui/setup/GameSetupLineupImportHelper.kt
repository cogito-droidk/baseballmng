package com.example.baseballscoresheet.ui.setup

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.LineupPlan

/**
 * 試合設定画面（GameSetupScreen）における過去試合・スタメンプラン読込の純粋ロジック。
 *
 * - 他チームの選手 ID が別チーム側へ混入するのを防ぐため、`targetTeamId` 指定時は
 *   一致する試合・プランのみを候補として返す（全件フォールバックしない）。
 * - DH 制の先発投手（`isStarter && !isDefenseOnly && battingOrder == 0 && position == "ピッチャー"`）を
 *   控えへ落とさずに保持する。
 */
internal object GameSetupLineupImportHelper {

    fun isDhStartingPitcher(lineup: GameLineup): Boolean {
        val isUnorderedStarter = lineup.isStarter && !lineup.isDefenseOnly && lineup.battingOrder == 0
        return isUnorderedStarter && lineup.position == "ピッチャー"
    }

    fun filterPastGameCandidates(games: List<Game>, targetTeamId: Long?): List<Game> {
        val sorted = games.sortedByDescending { it.id }
        return if (targetTeamId != null) {
            sorted.filter { it.homeTeamId == targetTeamId || it.visitorTeamId == targetTeamId }
        } else {
            sorted
        }
    }

    fun filterLineupPlanCandidates(plans: List<LineupPlan>, targetTeamId: Long?): List<LineupPlan> =
        if (targetTeamId != null) {
            plans.filter { it.teamId == targetTeamId }
        } else {
            plans
        }

    fun buildImportedLineups(
        sourceLineups: List<GameLineup>,
        targetPlanId: Long,
        targetTeamId: Long
    ): List<GameLineup> {
        val starters = sourceLineups
            .filter { it.isStarter && !it.isDefenseOnly && it.battingOrder > 0 }
            .sortedBy { it.battingOrder }
        val activeList = starters.ifEmpty {
            sourceLineups
                .filter { !it.isDefenseOnly && it.battingOrder > 0 }
                .sortedBy { it.battingOrder }
        }
        val activeIds = activeList.map { it.playerId }.toSet()

        val dhPitchers = sourceLineups.filter { isDhStartingPitcher(it) && it.playerId !in activeIds }
        val dhPitcherIds = dhPitchers.map { it.playerId }.toSet()

        val defenseOnlyList = sourceLineups.filter {
            it.isDefenseOnly && it.playerId !in activeIds && it.playerId !in dhPitcherIds
        }
        val reservedIds = activeIds + dhPitcherIds + defenseOnlyList.map { it.playerId }.toSet()
        val bench = sourceLineups.filter { it.playerId !in reservedIds }

        val usedOrders = mutableSetOf<Int>()
        val copiedActive = activeList.map { l ->
            val preservedOrder = if (l.battingOrder >= 1 && l.battingOrder !in usedOrders) {
                l.battingOrder
            } else {
                generateSequence(1) { it + 1 }.first { it !in usedOrders }
            }
            usedOrders.add(preservedOrder)
            l.copy(
                gameId = targetPlanId,
                teamId = targetTeamId,
                battingOrder = preservedOrder,
                isStarter = true
            )
        }
        val copiedDhPitchers = dhPitchers.map { l ->
            l.copy(
                gameId = targetPlanId,
                teamId = targetTeamId,
                battingOrder = 0,
                position = "ピッチャー",
                isStarter = true,
                isDefenseOnly = false
            )
        }
        val copiedDefenseOnly = defenseOnlyList.map { l ->
            l.copy(
                gameId = targetPlanId,
                teamId = targetTeamId,
                battingOrder = 0,
                isStarter = true,
                isDefenseOnly = true
            )
        }
        val copiedBench = bench.map { l ->
            l.copy(
                gameId = targetPlanId,
                teamId = targetTeamId,
                battingOrder = 0,
                position = "控え",
                isStarter = false
            )
        }
        return copiedActive + copiedDhPitchers + copiedDefenseOnly + copiedBench
    }
}
