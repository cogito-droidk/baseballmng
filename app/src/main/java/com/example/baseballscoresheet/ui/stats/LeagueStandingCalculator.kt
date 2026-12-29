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
                    val a = m.scoreA
                    val b = m.scoreB
                    if (a != null && b != null) {
                        statA.runsFor += a; statA.runsAgainst += b
                        statB.runsFor += b; statB.runsAgainst += a
                    }
                    h2h[statA.team.id to statB.team.id] = (h2h[statA.team.id to statB.team.id] ?: 0) + 1
                }
                BoardMatchStatus.FORFEIT_B -> {
                    statB.played += 1; statB.wins += 1; statB.points += rule.winPoints
                    statA.played += 1; statA.losses += 1; statA.points += rule.lossPoints
                    val a = m.scoreA
                    val b = m.scoreB
                    if (a != null && b != null) {
                        statA.runsFor += a; statA.runsAgainst += b
                        statB.runsFor += b; statB.runsAgainst += a
                    }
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

        // 勝点・勝率（整数交差積と同値の既約分数）・得失点差でグループ化し、推移律を満たすタイブレークを適用する
        fun gcd(a: Int, b: Int): Int {
            var x = kotlin.math.abs(a)
            var y = kotlin.math.abs(b)
            while (y != 0) {
                val t = x % y
                x = y
                y = t
            }
            return if (x == 0) 1 else x
        }

        fun winRateKey(s: MutableTeamStat): Pair<Int, Int> {
            val decided = s.wins + s.losses
            if (decided <= 0) return 0 to 1
            val g = gcd(s.wins, decided)
            return (s.wins / g) to (decided / g)
        }

        fun compareWinRateDesc(a: Pair<Int, Int>, b: Pair<Int, Int>): Int {
            val lhs = a.first.toLong() * b.second.toLong()
            val rhs = b.first.toLong() * a.second.toLong()
            return rhs.compareTo(lhs)
        }

        fun resolveTiedGroup(group: List<MutableTeamStat>, allowMiniLeague: Boolean): List<MutableTeamStat> {
            if (group.size <= 1) return group
            if (group.size == 2) {
                val x = group[0]
                val y = group[1]
                val xy = h2h[x.team.id to y.team.id] ?: 0
                val yx = h2h[y.team.id to x.team.id] ?: 0
                return when {
                    xy > yx -> listOf(x, y)
                    yx > xy -> listOf(y, x)
                    else -> group.sortedBy { it.originalOrder }
                }
            }
            if (!allowMiniLeague) return group.sortedBy { it.originalOrder }

            val groupIds = group.map { it.team.id }.toSet()
            val miniPoints = groupIds.associateWith { 0 }.toMutableMap()
            val miniDiff = groupIds.associateWith { 0 }.toMutableMap()
            board.matches.forEach { m ->
                if (!m.isPlayed) return@forEach
                val aId = m.teamAId ?: return@forEach
                val bId = m.teamBId ?: return@forEach
                if (aId !in groupIds || bId !in groupIds) return@forEach
                applyMiniLeagueMatch(m, aId, bId, rule, miniPoints, miniDiff)
            }
            val subGroups = group
                .groupBy { (miniPoints[it.team.id] ?: 0) to (miniDiff[it.team.id] ?: 0) }
                .entries
                .sortedWith(
                    compareByDescending<Map.Entry<Pair<Int, Int>, List<MutableTeamStat>>> { it.key.first }
                        .thenByDescending { it.key.second }
                )
            return subGroups.flatMap { (_, sub) ->
                if (sub.size < group.size) {
                    resolveTiedGroup(sub, allowMiniLeague = true)
                } else {
                    sub.sortedBy { it.originalOrder }
                }
            }
        }

        val sortedGroups = statsMap.values
            .groupBy { Triple(it.points, winRateKey(it), it.runsFor - it.runsAgainst) }
            .entries
            .sortedWith { e1, e2 ->
                val pCmp = e2.key.first.compareTo(e1.key.first)
                if (pCmp != 0) return@sortedWith pCmp
                val wCmp = compareWinRateDesc(e1.key.second, e2.key.second)
                if (wCmp != 0) return@sortedWith wCmp
                e2.key.third.compareTo(e1.key.third)
            }

        val sorted = sortedGroups.flatMap { (_, group) ->
            resolveTiedGroup(group, allowMiniLeague = true)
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

    private fun applyMiniLeagueMatch(
        m: BoardMatchResult,
        aId: String,
        bId: String,
        rule: PointRule,
        miniPoints: MutableMap<String, Int>,
        miniDiff: MutableMap<String, Int>
    ) {
        val a = m.scoreA
        val b = m.scoreB
        if (m.status == BoardMatchStatus.UNPLAYED) return
        if (a != null && b != null) {
            miniDiff[aId] = (miniDiff[aId] ?: 0) + (a - b)
            miniDiff[bId] = (miniDiff[bId] ?: 0) + (b - a)
        }
        when (m.status) {
            BoardMatchStatus.UNPLAYED -> Unit
            BoardMatchStatus.FORFEIT_A -> {
                miniPoints[aId] = (miniPoints[aId] ?: 0) + rule.winPoints
                miniPoints[bId] = (miniPoints[bId] ?: 0) + rule.lossPoints
            }
            BoardMatchStatus.FORFEIT_B -> {
                miniPoints[bId] = (miniPoints[bId] ?: 0) + rule.winPoints
                miniPoints[aId] = (miniPoints[aId] ?: 0) + rule.lossPoints
            }
            BoardMatchStatus.FINAL -> {
                if (a == null || b == null) return
                when {
                    a > b -> {
                        miniPoints[aId] = (miniPoints[aId] ?: 0) + rule.winPoints
                        miniPoints[bId] = (miniPoints[bId] ?: 0) + rule.lossPoints
                    }
                    b > a -> {
                        miniPoints[bId] = (miniPoints[bId] ?: 0) + rule.winPoints
                        miniPoints[aId] = (miniPoints[aId] ?: 0) + rule.lossPoints
                    }
                    else -> {
                        miniPoints[aId] = (miniPoints[aId] ?: 0) + rule.drawPoints
                        miniPoints[bId] = (miniPoints[bId] ?: 0) + rule.drawPoints
                    }
                }
            }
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
        if (board.type == TournamentBoardType.BRACKET) {
            var currentBoard = board
            val rounds = currentBoard.matches.map { it.round }.distinct().sorted()
            for (round in rounds) {
                val updatedMatches = currentBoard.matches.map { m ->
                    if (m.round != round || m.isPlayed || m.isSeedBye) return@map m
                    val a = currentBoard.teamById(m.teamAId)
                    val b = currentBoard.teamById(m.teamBId)
                    val latest = TournamentBoardHelpers
                        .matchCandidatesForPair(currentBoard.tournamentName, a, b, candidates)
                        .firstOrNull() ?: return@map m

                    syncedCount += 1
                    val aIsMy = a?.isMyTeam == true
                    val isTieLottery = latest.myScore == latest.opponentScore &&
                        (latest.endReason == "抽選勝ち" || latest.endReason == "抽選負け")
                    val resolvedStatus = if (isTieLottery) {
                        val myWon = latest.endReason == "抽選勝ち"
                        if (aIsMy == myWon) BoardMatchStatus.FORFEIT_A else BoardMatchStatus.FORFEIT_B
                    } else {
                        BoardMatchStatus.FINAL
                    }
                    m.copy(
                        scoreA = if (aIsMy) latest.myScore else latest.opponentScore,
                        scoreB = if (aIsMy) latest.opponentScore else latest.myScore,
                        status = resolvedStatus,
                        linkedGameId = latest.gameId
                    )
                }
                currentBoard = TournamentBracketLogic.propagateBracketResults(
                    currentBoard.copy(matches = updatedMatches)
                )
            }
            return currentBoard to syncedCount
        }
        val updatedMatches = board.matches.map { m ->
            if (m.isPlayed || m.isSeedBye) return@map m
            val a = board.teamById(m.teamAId)
            val b = board.teamById(m.teamBId)
            val latest = TournamentBoardHelpers
                .matchCandidatesForPair(board.tournamentName, a, b, candidates)
                .firstOrNull() ?: return@map m

            syncedCount += 1
            val aIsMy = a?.isMyTeam == true
            val isTieLottery = latest.myScore == latest.opponentScore &&
                (latest.endReason == "抽選勝ち" || latest.endReason == "抽選負け")
            val resolvedStatus = if (isTieLottery) {
                val myWon = latest.endReason == "抽選勝ち"
                if (aIsMy == myWon) BoardMatchStatus.FORFEIT_A else BoardMatchStatus.FORFEIT_B
            } else {
                BoardMatchStatus.FINAL
            }
            m.copy(
                scoreA = if (aIsMy) latest.myScore else latest.opponentScore,
                scoreB = if (aIsMy) latest.opponentScore else latest.myScore,
                status = resolvedStatus,
                linkedGameId = latest.gameId
            )
        }
        return board.copy(matches = updatedMatches) to syncedCount
    }
}
