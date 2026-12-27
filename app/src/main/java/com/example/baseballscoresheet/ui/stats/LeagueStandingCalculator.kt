package com.example.baseballscoresheet.ui.stats

/**
 * リーグ星取表の順位計算・既存試合一括反映エンジン（純粋関数）。
 * 順位優先度:
 * 1. 勝点（pointRule に従う）
 * 2. 勝率（引き分け除外、勝敗0なら 0.0）
 * 3. 得失点差
 * 4. 直接対決（同一条件の2チーム間の勝敗）
 * 5. チーム登録順
 */
object LeagueStandingCalculator {

    private data class MutableTeamStat(
        val team: BoardTeam,
        val originalOrder: Int,
        var played: Int = 0,
        var wins: Int = 0,
        var draws: Int = 0,
        var losses: Int = 0,
        var runsFor: Int = 0,
        var runsAgainst: Int = 0,
        var points: Int = 0
    )

    fun calculateStandings(board: TournamentBoard): List<LeagueStandingRow> {
        val rule = board.pointRule
        val statsMap = linkedMapOf<String, MutableTeamStat>()
        board.teams.forEachIndexed { idx, team ->
            statsMap[team.id] = MutableTeamStat(team = team, originalOrder = idx)
        }

        // 直接対決勝敗スコア（headToHead[winnerId][loserId] += 1）
        val h2h = mutableMapOf<Pair<String, String>, Int>()

        board.matches.forEach { m ->
            if (!m.isPlayed) return@forEach
            val statA = statsMap[m.teamAId] ?: return@forEach
            val statB = statsMap[m.teamBId] ?: return@forEach

            when (m.status) {
                BoardMatchStatus.UNPLAYED -> Unit
                BoardMatchStatus.FORFEIT_A -> {
                    statA.played += 1; statA.wins += 1; statA.points += rule.winPoints
                    statB.played += 1; statB.losses += 1; statB.points += rule.lossPoints
                    h2h[statA.team.id to statB.team.id] = (h2h[statA.team.id to statB.team.id] ?: 0) + 1
                }
                BoardMatchStatus.FORFEIT_B -> {
                    statB.played += 1; statB.wins += 1; statB.points += rule.winPoints
                    statA.played += 1; statA.losses += 1; statA.points += rule.lossPoints
                    h2h[statB.team.id to statA.team.id] = (h2h[statB.team.id to statA.team.id] ?: 0) + 1
                }
                BoardMatchStatus.FINAL -> {
                    val a = m.scoreA ?: return@forEach
                    val b = m.scoreB ?: return@forEach
                    statA.played += 1; statA.runsFor += a; statA.runsAgainst += b
                    statB.played += 1; statB.runsFor += b; statB.runsAgainst += a
                    when {
                        a > b -> {
                            statA.wins += 1; statA.points += rule.winPoints
                            statB.losses += 1; statB.points += rule.lossPoints
                            h2h[statA.team.id to statB.team.id] = (h2h[statA.team.id to statB.team.id] ?: 0) + 1
                        }
                        b > a -> {
                            statB.wins += 1; statB.points += rule.winPoints
                            statA.losses += 1; statA.points += rule.lossPoints
                            h2h[statB.team.id to statA.team.id] = (h2h[statB.team.id to statA.team.id] ?: 0) + 1
                        }
                        else -> {
                            statA.draws += 1; statA.points += rule.drawPoints
                            statB.draws += 1; statB.points += rule.drawPoints
                        }
                    }
                }
            }
        }

        val sorted = statsMap.values.sortedWith { x, y ->
            // 1. 勝点
            if (x.points != y.points) return@sortedWith y.points.compareTo(x.points)
            // 2. 勝率
            val wx = if (x.wins + x.losses > 0) x.wins.toDouble() / (x.wins + x.losses) else 0.0
            val wy = if (y.wins + y.losses > 0) y.wins.toDouble() / (y.wins + y.losses) else 0.0
            if (wx != wy) return@sortedWith wy.compareTo(wx)
            // 3. 得失点差
            val dx = x.runsFor - x.runsAgainst
            val dy = y.runsFor - y.runsAgainst
            if (dx != dy) return@sortedWith dy.compareTo(dx)
            // 4. 直接対決
            val xy = h2h[x.team.id to y.team.id] ?: 0
            val yx = h2h[y.team.id to x.team.id] ?: 0
            if (xy != yx) return@sortedWith yx.compareTo(xy)
            // 5. 登録順
            x.originalOrder.compareTo(y.originalOrder)
        }

        return sorted.mapIndexed { idx, s ->
            LeagueStandingRow(
                rank = idx + 1,
                team = s.team,
                played = s.played,
                wins = s.wins,
                draws = s.draws,
                losses = s.losses,
                runsFor = s.runsFor,
                runsAgainst = s.runsAgainst,
                points = s.points
            )
        }
    }

    /**
     * 指定2チーム（行チーム・列チーム）の試合結果を返す。
     */
    fun findMatchForPair(
        board: TournamentBoard,
        teamAId: String,
        teamBId: String
    ): BoardMatchResult? = board.matches.firstOrNull { m ->
        (m.teamAId == teamAId && m.teamBId == teamBId) ||
            (m.teamAId == teamBId && m.teamBId == teamAId)
    }

    /**
     * 大会マスタ・対戦相手が一致する未反映の登録済み試合件数を返す。
     */
    fun countPendingAutoSyncMatches(
        board: TournamentBoard,
        candidates: List<BoardGameCandidate>
    ): Int {
        var count = 0
        board.matches.forEach { m ->
            if (m.isPlayed || m.isSeedBye) return@forEach
            val a = board.teamById(m.teamAId)
            val b = board.teamById(m.teamBId)
            if (TournamentBoardHelpers.matchCandidatesForPair(board.tournamentName, a, b, candidates).isNotEmpty()) {
                count += 1
            }
        }
        return count
    }

    /**
     * 大会マスタ・対戦相手が一致する未反映の自チーム試合をすべて1タップで自動反映する。
     */
    fun syncAllMatchingGames(
        board: TournamentBoard,
        candidates: List<BoardGameCandidate>
    ): Pair<TournamentBoard, Int> {
        var syncedCount = 0
        val updatedMatches = board.matches.map { m ->
            if (m.isPlayed || m.isSeedBye) return@map m
            val a = board.teamById(m.teamAId)
            val b = board.teamById(m.teamBId)
            val latest = TournamentBoardHelpers
                .matchCandidatesForPair(board.tournamentName, a, b, candidates)
                .firstOrNull() ?: return@map m

            syncedCount += 1
            val aIsMy = a?.isMyTeam == true
            m.copy(
                scoreA = if (aIsMy) latest.myScore else latest.opponentScore,
                scoreB = if (aIsMy) latest.opponentScore else latest.myScore,
                status = BoardMatchStatus.FINAL,
                linkedGameId = latest.gameId
            )
        }
        val nextBoard = board.copy(matches = updatedMatches)
        val propagated = if (nextBoard.type == TournamentBoardType.BRACKET) {
            TournamentBracketLogic.propagateBracketResults(nextBoard)
        } else {
            nextBoard
        }
        return propagated to syncedCount
    }
}
