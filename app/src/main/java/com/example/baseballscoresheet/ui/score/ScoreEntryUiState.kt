package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.GamePreset
import com.example.baseballscoresheet.data.GameSubstitution
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.ui.toPositionShort

/**
 * スコア記録画面の集約UI状態
 */
data class ScoreEntryUiState(
    val isLoading: Boolean = true,
    val game: Game? = null,
    val visitorTeam: Team? = null,
    val homeTeam: Team? = null,
    val allPlayers: List<Player> = emptyList(),
    val lineups: List<GameLineup> = emptyList(),
    val substitutions: List<GameSubstitution> = emptyList(),
    val pitchRecords: List<PitchRecord> = emptyList(),
    val presets: List<GamePreset> = emptyList(),
    val liveState: LiveGameState = LiveGameState(),
    val visitorOrder: List<GameLineup> = emptyList(),
    val homeOrder: List<GameLineup> = emptyList(),
    val currentBatterLineup: GameLineup? = null,
    val currentBatter: Player? = null,
    val nextBatter: Player? = null,
    val currentPitcherLineup: GameLineup? = null,
    val currentPitcher: Player? = null,
    val runner1Player: Player? = null,
    val runner2Player: Player? = null,
    val runner3Player: Player? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false
) {
    val currentBatterStats: BatterGameStats?
        get() = currentBatter?.let { liveState.batterStatsMap[it.id] }

    val currentPitcherStats: PitcherGameStats?
        get() = currentPitcher?.let { liveState.pitcherStatsMap[it.id] }

    val visitorCurrentPitcher: Player?
        get() {
            val teamId = game?.visitorTeamId ?: return null
            val pid = (lineups.find { it.teamId == teamId && it.position == "ピッチャー" }
                ?: visitorOrder.find { it.position == "ピッチャー" })
                ?.playerId ?: return null
            return allPlayers.find { it.id == pid }
        }

    val homeCurrentPitcher: Player?
        get() {
            val teamId = game?.homeTeamId ?: return null
            val pid = (lineups.find { it.teamId == teamId && it.position == "ピッチャー" }
                ?: homeOrder.find { it.position == "ピッチャー" })
                ?.playerId ?: return null
            return allPlayers.find { it.id == pid }
        }

    val visitorCurrentPitcherCount: Int
        get() = visitorCurrentPitcher?.let { liveState.pitcherStatsMap[it.id]?.pitchCount } ?: 0

    val homeCurrentPitcherCount: Int
        get() = homeCurrentPitcher?.let { liveState.pitcherStatsMap[it.id]?.pitchCount } ?: 0

    val currentOrderList: List<GameLineup>
        get() = if (liveState.isTop) visitorOrder else homeOrder

    val currentBatterIndex: Int
        get() = if (liveState.isTop) liveState.visitorBatterIndex else liveState.homeBatterIndex

    val currentBattingOrderNumber: Int
        get() = currentBatterLineup?.battingOrder ?: (currentBatterIndex + 1)

    val hasRunners: Boolean
        get() = runner1Player != null || runner2Player != null || runner3Player != null

    val lastRecord: PitchRecord?
        get() = pitchRecords.maxByOrNull { it.id }

    val pendingRecords: List<PitchRecord>
        get() = pitchRecords.filter { it.isPending }

    /**
     * 指定チームのこの試合に属する有効選手一覧（正規選手＋この試合のラインナップに含まれる一時選手のみ）
     * 他試合で作成された無関係な一時選手の混入・重複を防止する。
     */
    fun gameRosterForTeam(teamId: Long): List<Player> {
        val gameLineupPlayerIds = lineups.filter { it.teamId == teamId }.map { it.playerId }.toSet()
        return allPlayers.filter { p ->
            p.teamId == teamId && (!p.isTemporary || p.id in gameLineupPlayerIds)
        }
    }

    /**
     * 代打・代走の候補リスト（現在出場中の選手を除外、includeReentry=false の場合は交代済選手も除外）
     */
    fun benchCandidatesForTeam(teamId: Long, includeReentry: Boolean = true): List<Pair<Player, String>> {
        val teamLineups = lineups.filter { it.teamId == teamId }
        val activeIds = teamLineups
            .filter { (it.battingOrder > 0 || it.position == "ピッチャー") && it.position != "控え" }
            .map { it.playerId }
            .toSet()
        val subbedOutIds = substitutions
            .filter {
                it.teamId == teamId &&
                    GameStateReducer.isValidPlayerId(it.outPlayerId) &&
                    it.outPlayerId != it.inPlayerId
            }
            .map { it.outPlayerId }
            .toSet()
        return gameRosterForTeam(teamId)
            .filter { it.id !in activeIds && (includeReentry || it.id !in subbedOutIds) }
            .sortedWith(compareBy<Player>({ it.id in subbedOutIds }, { it.defaultUniformNumber }, { it.name }))
            .map { p -> p to if (p.id in subbedOutIds) "交代済" else "控え" }
    }

    /**
     * 投手交代の候補リスト（現在の投手を除外、出場中野手・控え・交代済みを区別表示）
     */
    fun pitcherCandidatesForTeam(teamId: Long, includeReentry: Boolean = true): List<Pair<Player, String>> {
        val teamLineups = lineups.filter { it.teamId == teamId }
        val activeIds = teamLineups
            .filter { (it.battingOrder > 0 || it.position == "ピッチャー") && it.position != "控え" }
            .map { it.playerId }
            .toSet()
        val subbedOutIds = substitutions
            .filter {
                it.teamId == teamId &&
                    GameStateReducer.isValidPlayerId(it.outPlayerId) &&
                    it.outPlayerId != it.inPlayerId
            }
            .map { it.outPlayerId }
            .toSet()
        return gameRosterForTeam(teamId)
            .filter { p ->
                p.id != currentPitcher?.id && (includeReentry || p.id in activeIds || p.id !in subbedOutIds)
            }
            .map { p ->
                val l = teamLineups.find { it.playerId == p.id }
                val label = when {
                    l != null && l.battingOrder > 0 && l.position != "控え" -> "${l.battingOrder}番・${l.position.toPositionShort()}"
                    l != null && l.position == "ピッチャー" -> l.position.toPositionShort()
                    p.id in subbedOutIds -> "交代済"
                    else -> "控え"
                }
                p to label
            }
    }

    fun buildScoreSheet(isTop: Boolean): ScoreSheetModel? {
        val g = game ?: return null
        return GameStateReducer.buildScoreSheetModel(
            isTop = isTop,
            game = g,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            lineups = lineups,
            allPlayers = allPlayers,
            pitchRecords = pitchRecords
        )
    }
}
