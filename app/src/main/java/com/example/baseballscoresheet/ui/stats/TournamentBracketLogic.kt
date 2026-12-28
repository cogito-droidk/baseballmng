package com.example.baseballscoresheet.ui.stats

/**
 * トーナメント表（4 / 8 / 16 チーム）の山組構築・勝者自動勝ち上がり・下流リセット再計算ロジック（純粋関数）。
 */
object TournamentBracketLogic {

    fun totalRounds(bracketSize: Int): Int {
        val valid = normalizeBracketSize(bracketSize)
        return when (valid) {
            4 -> 2
            16 -> 4
            32 -> 5
            else -> 3
        }
    }

    fun normalizeBracketSize(raw: Int): Int = when {
        raw <= 4 -> 4
        raw <= 8 -> 8
        raw <= 16 -> 16
        else -> 32
    }

    fun roundLabel(round: Int, maxRound: Int): String = when {
        round == maxRound -> "決勝"
        round == maxRound - 1 -> "準決勝"
        round == maxRound - 2 -> "準々決勝"
        else -> "${round}回戦"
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
        require(teams.size <= 32) { "トーナメント表は最大32チームまで対応しています (${teams.size})" }
        val size = normalizeBracketSize(maxOf(bracketSize, teams.size))
        val maxRound = totalRounds(size)
        val seedSet = seedTeamIds.toSet()

        val firstRoundCount = size / 2
        val slotsA = arrayOfNulls<BoardTeam>(firstRoundCount)
        val slotsB = arrayOfNulls<BoardTeam>(firstRoundCount)

        // 並べた順（上から順）に直感的に対戦を組む（例: 1 vs 2, 3 vs 4）。
        // 空き枠がある場合（size > teams.size）はシード指定チームを不戦勝スロット（teamB=null）に優先配置する。
        var remainingByes = (size - teams.size).coerceAtLeast(0)
        var slotCursor = 0
        var waitingSlotForB: Int? = null
        teams.forEach { team ->
            val wantsBye = team.id in seedSet && remainingByes > 0
            val openSlot = waitingSlotForB
            if (wantsBye && slotCursor < firstRoundCount) {
                slotsA[slotCursor] = team
                slotCursor += 1
                remainingByes -= 1
            } else if (openSlot != null) {
                slotsB[openSlot] = team
                waitingSlotForB = null
            } else if (slotCursor < firstRoundCount) {
                slotsA[slotCursor] = team
                waitingSlotForB = slotCursor
                slotCursor += 1
            } else {
                // 全スロットの A が埋まった後のフォールバック（B の空きへ順番に配置）
                val emptyB = slotsB.indexOfFirst { it == null }
                if (emptyB >= 0) slotsB[emptyB] = team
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
