package com.example.baseballscoresheet.ui.stats

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameOutcomeLogic
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.ui.components.GameOutcomeBadgeLogic
import kotlinx.serialization.Serializable

@Serializable
enum class TournamentBoardType(val label: String) {
    LEAGUE("リーグ星取表"),
    BRACKET("トーナメント表")
}

@Serializable
enum class PointRule(
    val label: String,
    val winPoints: Int,
    val drawPoints: Int,
    val lossPoints: Int
) {
    WIN3_DRAW1_LOSS0("勝3 / 分1 / 負0", 3, 1, 0),
    WIN2_DRAW1_LOSS0("勝2 / 分1 / 負0", 2, 1, 0),
    WIN3_DRAW2_LOSS0("勝3 / 分2 / 負0", 3, 2, 0)
}

@Serializable
enum class BoardMatchStatus(val label: String) {
    UNPLAYED("未消化"),
    FINAL("通常スコア"),
    FORFEIT_A("不戦勝(上/左)"),
    FORFEIT_B("不戦勝(下/右)")
}

@Serializable
data class BoardTeam(
    val id: String,
    val name: String,
    val shortName: String,
    val isMyTeam: Boolean = false,
    val linkedTeamId: Long? = null
)

@Serializable
data class BoardMatchResult(
    val id: String,
    val teamAId: String? = null,
    val teamBId: String? = null,
    val scoreA: Int? = null,
    val scoreB: Int? = null,
    val status: BoardMatchStatus = BoardMatchStatus.UNPLAYED,
    val linkedGameId: Long? = null,
    val round: Int = 0, // リーグは 0、トーナメントは 1..maxRound
    val slotIndex: Int = 0,
    val isSeedBye: Boolean = false,
    val memo: String = ""
) {
    val isPlayed: Boolean
        get() = status == BoardMatchStatus.FORFEIT_A ||
            status == BoardMatchStatus.FORFEIT_B ||
            (status == BoardMatchStatus.FINAL && scoreA != null && scoreB != null)

    /** teamAId が勝者なら teamAId、teamBId が勝者なら teamBId、引き分け/未消化は null */
    fun winnerTeamId(): String? {
        if (isSeedBye && (teamAId == null || teamBId == null)) return teamAId ?: teamBId
        return when (status) {
            BoardMatchStatus.UNPLAYED -> null
            BoardMatchStatus.FORFEIT_A -> teamAId
            BoardMatchStatus.FORFEIT_B -> teamBId
            BoardMatchStatus.FINAL -> {
                val a = scoreA ?: return null
                val b = scoreB ?: return null
                when {
                    a > b -> teamAId
                    b > a -> teamBId
                    else -> null
                }
            }
        }
    }
}

@Serializable
data class TournamentBoard(
    val id: String,
    val title: String,
    val tournamentName: String,
    val type: TournamentBoardType,
    val pointRule: PointRule = PointRule.WIN3_DRAW1_LOSS0,
    val bracketSize: Int = 8, // 4 / 8 / 16
    val teams: List<BoardTeam> = emptyList(),
    val seedTeamIds: List<String> = emptyList(),
    val matches: List<BoardMatchResult> = emptyList(),
    val updatedAt: Long = 0L,
    val seasonId: Long? = null
) {
    fun teamById(teamId: String?): BoardTeam? =
        if (teamId == null) null else teams.firstOrNull { it.id == teamId }
}

/**
 * 既存登録済み Game から抽出した読み取り専用の紐づけ候補。
 */
data class BoardGameCandidate(
    val gameId: Long,
    val date: String,
    val tournamentName: String,
    val opponentTeamId: Long?,
    val opponentName: String,
    val myScore: Int,
    val opponentScore: Int,
    val endReason: String = ""
)

/**
 * リーグ順位表の1行。
 */
data class LeagueStandingRow(
    val rank: Int,
    val team: BoardTeam,
    val played: Int,
    val wins: Int,
    val draws: Int,
    val losses: Int,
    val runsFor: Int,
    val runsAgainst: Int,
    val points: Int
) {
    val runDiff: Int get() = runsFor - runsAgainst
    val winRate: Double
        get() {
            val decided = wins + losses
            return if (decided <= 0) 0.0 else wins.toDouble() / decided.toDouble()
        }
}

/**
 * チーム名・略称の正規化と、既存 Game の読み取り専用照合ヘルパー。
 */
object TournamentBoardHelpers {

    fun normalizeName(raw: String): String =
        raw.replace(Regex("""[\s　]+"""), "").trim().lowercase()

    fun generateShortName(name: String): String {
        val cleaned = name.replace(Regex("""[\s　]+"""), "").trim()
        return cleaned.take(3).ifEmpty { "チーム" }
    }

    /**
     * 登録済み試合を BoardGameCandidate（読み取り専用）へ変換する。
     */
    fun buildGameCandidates(
        games: List<Game>,
        teams: List<Team>,
        pitchRecords: List<PitchRecord>,
        myTeamId: Long?
    ): List<BoardGameCandidate> {
        if (myTeamId == null || myTeamId <= 0L) return emptyList()
        val teamMap = teams.associateBy { it.id }
        val summaries = GameOutcomeBadgeLogic.buildGameScoreSummaries(
            games = games,
            pitchRecords = pitchRecords,
            myTeamId = myTeamId
        )
        return games.mapNotNull { game ->
            val manual = game.manualStats
            if (manual == null && !game.isFinished) return@mapNotNull null
            if (manual != null && manual.gameCountOverride != 1) return@mapNotNull null
            val summary = summaries[game.id] ?: return@mapNotNull null
            val myScore = summary.myTeamScore ?: return@mapNotNull null
            val oppScore = summary.opponentScore ?: return@mapNotNull null
            val oppId = when (myTeamId) {
                game.homeTeamId -> game.visitorTeamId
                game.visitorTeamId -> game.homeTeamId
                else -> return@mapNotNull null
            }
            val oppName = teamMap[oppId]?.name ?: return@mapNotNull null
            BoardGameCandidate(
                gameId = game.id,
                date = game.date,
                tournamentName = game.tournamentName.trim(),
                opponentTeamId = oppId,
                opponentName = oppName,
                myScore = myScore,
                opponentScore = oppScore,
                endReason = game.endReason.trim()
            )
        }.sortedWith(compareByDescending<BoardGameCandidate> { it.date }.thenByDescending { it.gameId })
    }

    /**
     * 大会名と対戦相手（ID優先・なければ正規化名一致）で試合候補を絞り込む。
     */
    fun matchCandidatesForPair(
        boardTournamentName: String,
        teamA: BoardTeam?,
        teamB: BoardTeam?,
        allCandidates: List<BoardGameCandidate>
    ): List<BoardGameCandidate> {
        if (teamA == null || teamB == null) return emptyList()
        val opponent = when {
            teamA.isMyTeam && !teamB.isMyTeam -> teamB
            teamB.isMyTeam && !teamA.isMyTeam -> teamA
            else -> return emptyList()
        }
        val normBoardTournament = normalizeName(boardTournamentName)
        val normOpponentName = normalizeName(opponent.name)

        return allCandidates.filter { cand ->
            val tournamentMatches = normBoardTournament.isEmpty() ||
                normalizeName(cand.tournamentName) == normBoardTournament
            val opponentMatches = if (opponent.linkedTeamId != null) {
                opponent.linkedTeamId == cand.opponentTeamId
            } else {
                normalizeName(cand.opponentName) == normOpponentName
            }
            tournamentMatches && opponentMatches
        }
    }

    /**
     * 試合候補（同点時の抽選勝ち/抽選負けを含む）から BoardMatchStatus を決定する単一ヘルパー。
     */
    fun resolveBoardMatchStatusForCandidate(
        candidate: BoardGameCandidate,
        aIsMyTeam: Boolean
    ): BoardMatchStatus {
        val isTieLottery = candidate.myScore == candidate.opponentScore &&
            GameOutcomeLogic.isLottery(candidate.endReason)
        return if (isTieLottery) {
            val myWon = GameOutcomeLogic.isLotteryWin(candidate.endReason)
            if (aIsMyTeam == myWon) BoardMatchStatus.FORFEIT_A else BoardMatchStatus.FORFEIT_B
        } else {
            BoardMatchStatus.FINAL
        }
    }

    /**
     * リーグ戦の全カードペア（teamA.id < teamB.id の組み合わせ）の初期試合リストを作成する。
     */
    fun buildLeagueMatches(teams: List<BoardTeam>): List<BoardMatchResult> {
        val result = mutableListOf<BoardMatchResult>()
        for (i in teams.indices) {
            for (j in i + 1 until teams.size) {
                val a = teams[i]
                val b = teams[j]
                result.add(
                    BoardMatchResult(
                        id = "league_${a.id}_${b.id}",
                        teamAId = a.id,
                        teamBId = b.id,
                        round = 0,
                        slotIndex = result.size
                    )
                )
            }
        }
        return result
    }
}
