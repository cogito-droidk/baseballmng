package com.example.baseballscoresheet.ui.stats

/**
 * トーナメント表（4 / 8 / 16 チーム）の山組構築・勝者自動勝ち上がり・下流リセット再計算ロジック（純粋関数）。
 */
object TournamentBracketLogic {

    const val MIN_BRACKET_SIZE = 2
    const val MAX_BRACKET_SIZE = 64

    fun totalRounds(bracketSize: Int): Int {
        val valid = normalizeBracketSize(bracketSize)
        return when (valid) {
            2 -> 1
            4 -> 2
            8 -> 3
            16 -> 4
            32 -> 5
            else -> 6
        }
    }

    fun normalizeBracketSize(raw: Int): Int = when {
        raw <= 2 -> 2
        raw <= 4 -> 4
        raw <= 8 -> 8
        raw <= 16 -> 16
        raw <= 32 -> 32
        else -> MAX_BRACKET_SIZE
    }

    fun roundLabel(round: Int, maxRound: Int): String = when {
        round == maxRound -> "決勝"
        round == maxRound - 1 -> "準決勝"
        round == maxRound - 2 -> "準々決勝"
        else -> "${round}回戦"
    }

    fun effectiveBracketSize(teamCount: Int, requestedBracketSize: Int): Int {
        val normalized = normalizeBracketSize(maxOf(requestedBracketSize, teamCount))
        return if (teamCount > 0 && teamCount <= normalized / 2) {
            normalizeBracketSize(teamCount)
        } else {
            normalized
        }
    }

    /**
     * 明示シード指定と末尾からの自動不戦勝（bye）割当を統合し、
     * 実際に1回戦免除となるチームID集合を返す（プレビュー表示と生成ロジックの単一ソース）。
     */
    fun resolveEffectiveByeTeamIds(
        teams: List<BoardTeam>,
        bracketSize: Int,
        seedTeamIds: List<String>
    ): Set<String> {
        if (teams.isEmpty()) return emptySet()
        val size = effectiveBracketSize(teams.size, bracketSize)
        val totalByes = (size - teams.size).coerceAtLeast(0)
        if (totalByes == 0) return emptySet()
        val seedSet = seedTeamIds.toSet()
        val byeTeamIds = mutableSetOf<String>()
        for (team in teams) {
            if (byeTeamIds.size >= totalByes) break
            if (team.id in seedSet) byeTeamIds.add(team.id)
        }
        if (byeTeamIds.size < totalByes) {
            for (team in teams.asReversed()) {
                if (byeTeamIds.size >= totalByes) break
                if (team.id !in byeTeamIds) byeTeamIds.add(team.id)
            }
        }
        return byeTeamIds
    }

    /**
     * 初期トーナメント試合スロットを構築する。
     * シード（不戦勝）指定チームや参加人数不足の空き枠は1回戦で不戦勝扱いとし、次ラウンドへ自動勝ち上がりさせる。
     */
    fun buildInitialBracketMatches(
        teams: List<BoardTeam>,
        bracketSize: Int,
        seedTeamIds: List<String> = emptyList()
    ): List<BoardMatchResult> {
        require(teams.size <= MAX_BRACKET_SIZE) {
            "トーナメント表は最大${MAX_BRACKET_SIZE}チームまで対応しています (${teams.size})"
        }
        if (teams.isEmpty()) return emptyList()
        val size = effectiveBracketSize(teams.size, bracketSize)
        val maxRound = totalRounds(size)

        val firstRoundCount = size / 2
        val slotsA = arrayOfNulls<BoardTeam>(firstRoundCount)
        val slotsB = arrayOfNulls<BoardTeam>(firstRoundCount)

        // 空き枠（bye）が同一1回戦カードに2つ固まらないよう、
        // シード指定チーム優先→不足分は末尾側の非シードチームへ自動割り当てし、null vs null を構造的に防ぐ。
        val byeTeamIds = resolveEffectiveByeTeamIds(teams, size, seedTeamIds)

        // 並べた順（上から順）に直感的に対戦を組む（例: 1 vs 2, 3 vs 4）。
        var slotCursor = 0
        var waitingSlotForB: Int? = null
        teams.forEach { team ->
            val isByeTeam = team.id in byeTeamIds
            val openSlot = waitingSlotForB
            when {
                isByeTeam && slotCursor < firstRoundCount -> {
                    slotsA[slotCursor] = team
                    slotCursor += 1
                }
                openSlot != null -> {
                    slotsB[openSlot] = team
                    waitingSlotForB = null
                }
                slotCursor < firstRoundCount -> {
                    slotsA[slotCursor] = team
                    waitingSlotForB = slotCursor
                    slotCursor += 1
                }
                else -> {
                    val emptyB = slotsB.indexOfFirst { it == null }
                    if (emptyB >= 0) slotsB[emptyB] = team
                }
            }
        }

        val allMatches = mutableListOf<BoardMatchResult>()
        for (slot in 0 until firstRoundCount) {
            val a = slotsA[slot]
            val b = slotsB[slot]
            val isBye = (a != null && b == null) || (a == null && b != null)
            allMatches.add(
                BoardMatchResult(
                    id = "r1_s$slot",
                    teamAId = a?.id,
                    teamBId = b?.id,
                    status = if (isBye) {
                        if (a != null) BoardMatchStatus.FORFEIT_A else BoardMatchStatus.FORFEIT_B
                    } else {
                        BoardMatchStatus.UNPLAYED
                    },
                    round = 1,
                    slotIndex = slot,
                    isSeedBye = isBye
                )
            )
        }

        var matchesInRound = firstRoundCount / 2
        for (r in 2..maxRound) {
            for (slot in 0 until matchesInRound) {
                allMatches.add(
                    BoardMatchResult(
                        id = "r${r}_s$slot",
                        round = r,
                        slotIndex = slot
                    )
                )
            }
            matchesInRound /= 2
        }

        return allMatches
    }

    /**
     * ラウンド1から決勝まで勝者を伝播する。
     * 途中結果が修正・未消化リセットされた場合、下流スロットのチームが変化していれば下流スコア・勝敗も自動クリアする。
     */
    fun propagateBracketResults(board: TournamentBoard): TournamentBoard {
        val size = normalizeBracketSize(board.bracketSize)
        val maxRound = totalRounds(size)
        val byKey = board.matches.associateBy { it.round to it.slotIndex }.toMutableMap()

        for (r in 2..maxRound) {
            val matchCount = size / (1 shl r)
            for (slot in 0 until matchCount) {
                val existing = byKey[r to slot] ?: BoardMatchResult(
                    id = "r${r}_s$slot",
                    round = r,
                    slotIndex = slot
                )
                val parentA = byKey[(r - 1) to (slot * 2)]
                val parentB = byKey[(r - 1) to (slot * 2 + 1)]
                val nextTeamA = parentA?.winnerTeamId()
                val nextTeamB = parentB?.winnerTeamId()

                val participantsChanged =
                    existing.teamAId != nextTeamA || existing.teamBId != nextTeamB

                val updated = if (participantsChanged) {
                    existing.copy(
                        teamAId = nextTeamA,
                        teamBId = nextTeamB,
                        scoreA = null,
                        scoreB = null,
                        status = BoardMatchStatus.UNPLAYED,
                        linkedGameId = null,
                        isSeedBye = false
                    )
                } else {
                    existing
                }
                byKey[r to slot] = updated
            }
        }

        val ordered = mutableListOf<BoardMatchResult>()
        for (r in 1..maxRound) {
            val matchCount = size / (1 shl r)
            for (slot in 0 until matchCount) {
                byKey[r to slot]?.let { ordered.add(it) }
            }
        }
        return board.copy(matches = ordered)
    }

    /**
     * 1試合を更新し、トーナメントの下流ラウンドまで再計算して返す。
     */
    fun updateMatchAndPropagate(
        board: TournamentBoard,
        updatedMatch: BoardMatchResult
    ): TournamentBoard {
        val replaced = board.matches.map { m ->
            if (m.id == updatedMatch.id) updatedMatch else m
        }
        val next = board.copy(matches = replaced)
        return if (board.type == TournamentBoardType.BRACKET) {
            propagateBracketResults(next)
        } else {
            next
        }
    }

    /**
     * 削除された試合 ID を参照している大会表の試合を未消化状態に戻し、
     * トーナメント表の場合は下流ラウンドも再計算して返す。
     * @return 更新後の大会表リストと、1件以上変更があったかどうか
     */
    fun unlinkDeletedGameFromBoards(
        boards: List<TournamentBoard>,
        deletedGameId: Long
    ): Pair<List<TournamentBoard>, Boolean> {
        var changed = false
        val updatedBoards = boards.map { board ->
            if (board.matches.none { it.linkedGameId == deletedGameId }) {
                return@map board
            }
            changed = true
            val clearedMatches = board.matches.map { match ->
                if (match.linkedGameId == deletedGameId) {
                    match.copy(
                        scoreA = null,
                        scoreB = null,
                        status = BoardMatchStatus.UNPLAYED,
                        linkedGameId = null
                    )
                } else {
                    match
                }
            }
            val clearedBoard = board.copy(matches = clearedMatches)
            if (board.type == TournamentBoardType.BRACKET) {
                propagateBracketResults(clearedBoard)
            } else {
                clearedBoard
            }
        }
        return updatedBoards to changed
    }

    /**
     * ラウンドごとの試合リストへグループ化する（描画用）。
     */
    fun roundsOf(board: TournamentBoard): List<List<BoardMatchResult>> {
        val maxRound = totalRounds(board.bracketSize)
        return (1..maxRound).map { r ->
            board.matches
                .filter { it.round == r }
                .sortedBy { it.slotIndex }
        }
    }
}
