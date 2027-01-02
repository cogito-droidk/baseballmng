package com.example.baseballscoresheet.ui.setup

import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.Player

/**
 * 相手チーム「その場クイック入力」の行種別。
 */
enum class QuickOpponentRole {
    /** スタメン打順あり */
    STARTER,
    /** 控え選手 */
    BENCH,
    /** 助っ人守備（打席なし・守備のみ） */
    DEFENSE_ONLY
}

/**
 * 相手チーム「その場クイック入力」の1行データモデル。
 */
data class QuickOpponentRow(
    val battingOrder: Int,
    val uniformNumberText: String = "",
    val name: String = "",
    val position: String = "",
    val existingPlayerId: Long? = null,
    val role: QuickOpponentRole = QuickOpponentRole.STARTER
) {
    val hasUserInput: Boolean
        get() = role != QuickOpponentRole.STARTER ||
            uniformNumberText.isNotBlank() ||
            name.isNotBlank() ||
            position.isNotBlank()
}

/**
 * 相手チーム クイック入力リストの純粋ロジック（Compose非依存・単体テスト可能）。
 */
object OpponentQuickLineupLogic {

    const val MAX_ROWS = 30
    const val MAX_NAME_LENGTH = 32
    const val MAX_UNIFORM_DIGITS = 3
    private const val MIN_STARTER_DELETE_ORDER = 10

    /** チーム名または略称から仮選手名プレフィックス（最大4文字）を決定する */
    fun resolveTempPrefix(teamAbbr: String, teamName: String): String {
        return teamAbbr.trim()
            .ifBlank { teamName.trim() }
            .take(4)
            .ifBlank { "相手" }
    }

    /** 仮選手プレースホルダー表示（例: "相手#1" / "相手控#1" / "助っ人守備"） */
    fun placeholderName(teamAbbr: String, teamName: String, battingOrder: Int): String {
        return "${resolveTempPrefix(teamAbbr, teamName)}#$battingOrder"
    }

    /** ロールに応じた選手名プレースホルダー表示 */
    fun placeholderNameForRow(
        row: QuickOpponentRow,
        teamAbbr: String,
        teamName: String,
        roleIndex: Int
    ): String {
        val prefix = resolveTempPrefix(teamAbbr, teamName)
        return when (row.role) {
            QuickOpponentRole.STARTER -> "$prefix#${row.battingOrder}"
            QuickOpponentRole.BENCH -> "${prefix}控#$roleIndex"
            QuickOpponentRole.DEFENSE_ONLY -> "助っ人守備#$roleIndex"
        }
    }

    /** 空の初期行リストを生成する */
    fun createEmptyRows(count: Int): List<QuickOpponentRow> {
        val safeCount = count.coerceAtLeast(1)
        return (1..safeCount).map { order ->
            QuickOpponentRow(battingOrder = order, role = QuickOpponentRole.STARTER)
        }
    }

    /**
     * 既存の相手ラインナップ（仮オーダー・過去試合・詳細編集の結果）からクイック入力行を構築する。
     * スタメンに加えて、助っ人守備（isDefenseOnly）および控え（!isDefenseOnly && battingOrder <= 0）も復元する。
     */
    fun fromLineup(
        lineup: List<GameLineup>,
        allPlayers: List<Player>,
        minRows: Int
    ): List<QuickOpponentRow> {
        if (lineup.isEmpty()) {
            return createEmptyRows(minRows)
        }
        val playersById = allPlayers.associateBy { it.id }

        val starters = lineup
            .filter { !it.isDefenseOnly && it.battingOrder > 0 }
            .sortedBy { it.battingOrder }
        val defenseOnly = lineup
            .filter { it.isDefenseOnly }
            .sortedBy { it.playerId }
        val bench = lineup
            .filter { !it.isDefenseOnly && it.battingOrder <= 0 }
            .sortedBy { it.playerId }

        val starterRows = starters.mapIndexed { idx, slot ->
            val player = playersById[slot.playerId]
            val resolvedName = slot.guestDisplayName?.takeIf { it.isNotBlank() }
                ?: player?.name.orEmpty()
            val resolvedUniform = player
                ?.takeIf { it.hasUniformNumber }
                ?.defaultUniformNumber
                ?.toString()
                .orEmpty()
            val resolvedPosition = slot.position
                .trim()
                .takeIf { it.isNotBlank() && it != "控え" && it != "未設定" }
                .orEmpty()
            QuickOpponentRow(
                battingOrder = if (slot.battingOrder > 0) slot.battingOrder else idx + 1,
                uniformNumberText = resolvedUniform,
                name = resolvedName,
                position = resolvedPosition,
                existingPlayerId = slot.playerId,
                role = QuickOpponentRole.STARTER
            )
        }
        val paddedStarters = if (starterRows.size >= minRows) {
            starterRows
        } else {
            val usedOrders = starterRows.map { it.battingOrder }.toSet()
            val extra = mutableListOf<QuickOpponentRow>()
            var nextOrder = 1
            while (starterRows.size + extra.size < minRows) {
                if (nextOrder !in usedOrders) {
                    extra.add(QuickOpponentRow(battingOrder = nextOrder, role = QuickOpponentRole.STARTER))
                }
                nextOrder++
            }
            (starterRows + extra).sortedBy { it.battingOrder }
        }

        val defenseOnlyRows = defenseOnly.map { slot ->
            val player = playersById[slot.playerId]
            val resolvedName = slot.guestDisplayName?.takeIf { it.isNotBlank() }
                ?: player?.name.orEmpty()
            val resolvedUniform = player
                ?.takeIf { it.hasUniformNumber }
                ?.defaultUniformNumber
                ?.toString()
                .orEmpty()
            val resolvedPosition = slot.position
                .trim()
                .takeIf { it.isNotBlank() && it != "控え" && it != "未設定" }
                .orEmpty()
            QuickOpponentRow(
                battingOrder = 0,
                uniformNumberText = resolvedUniform,
                name = resolvedName,
                position = resolvedPosition,
                existingPlayerId = slot.playerId,
                role = QuickOpponentRole.DEFENSE_ONLY
            )
        }

        val benchRows = bench.map { slot ->
            val player = playersById[slot.playerId]
            val resolvedName = slot.guestDisplayName?.takeIf { it.isNotBlank() }
                ?: player?.name.orEmpty()
            val resolvedUniform = player
                ?.takeIf { it.hasUniformNumber }
                ?.defaultUniformNumber
                ?.toString()
                .orEmpty()
            QuickOpponentRow(
                battingOrder = 0,
                uniformNumberText = resolvedUniform,
                name = resolvedName,
                position = "控え",
                existingPlayerId = slot.playerId,
                role = QuickOpponentRole.BENCH
            )
        }

        return paddedStarters + defenseOnlyRows + benchRows
    }

    /** スタメン打順行を1行追加する（上限 MAX_ROWS まで。スタメン末尾へ挿入） */
    fun appendRow(rows: List<QuickOpponentRow>): List<QuickOpponentRow> {
        if (rows.size >= MAX_ROWS) return rows
        val starters = rows.filter { it.role == QuickOpponentRole.STARTER }
        val others = rows.filter { it.role != QuickOpponentRole.STARTER }
        val nextOrder = (starters.maxOfOrNull { it.battingOrder } ?: 0) + 1
        return starters + QuickOpponentRow(battingOrder = nextOrder, role = QuickOpponentRole.STARTER) + others
    }

    /** 助っ人守備行（打席なし・守備のみ）を1行追加する（上限 MAX_ROWS まで） */
    fun appendDefenseOnlyRow(rows: List<QuickOpponentRow>): List<QuickOpponentRow> {
        if (rows.size >= MAX_ROWS) return rows
        val beforeBench = rows.filter { it.role != QuickOpponentRole.BENCH }
        val bench = rows.filter { it.role == QuickOpponentRole.BENCH }
        return beforeBench + QuickOpponentRow(
            battingOrder = 0,
            position = "",
            role = QuickOpponentRole.DEFENSE_ONLY
        ) + bench
    }

    /** 控え行を1行追加する（上限 MAX_ROWS まで） */
    fun appendBenchRow(rows: List<QuickOpponentRow>): List<QuickOpponentRow> {
        if (rows.size >= MAX_ROWS) return rows
        return rows + QuickOpponentRow(
            battingOrder = 0,
            position = "控え",
            role = QuickOpponentRole.BENCH
        )
    }

    /** UI上で削除ボタンを表示できる行か判定する */
    fun canRemoveRow(row: QuickOpponentRow): Boolean {
        return row.role != QuickOpponentRole.STARTER || row.battingOrder >= MIN_STARTER_DELETE_ORDER
    }

    /**
     * 指定インデックスの行を削除する。
     * STARTER行を削除した場合は、残りのSTARTER行の打順を 1 から振り直す。
     */
    fun removeRowAt(rows: List<QuickOpponentRow>, index: Int): List<QuickOpponentRow> {
        if (index !in rows.indices) return rows
        val target = rows[index]
        if (target.role == QuickOpponentRole.STARTER &&
            rows.count { it.role == QuickOpponentRole.STARTER } <= 1
        ) {
            return rows
        }
        val remaining = rows.toMutableList().apply { removeAt(index) }
        if (target.role != QuickOpponentRole.STARTER) {
            return remaining
        }
        var nextOrder = 1
        return remaining.map { row ->
            if (row.role == QuickOpponentRole.STARTER) {
                val updated = row.copy(battingOrder = nextOrder)
                nextOrder++
                updated
            } else {
                row
            }
        }
    }

    /** 背番号入力を数字のみ・最大3桁に正規化する */
    fun sanitizeUniformInput(raw: String): String {
        return raw.filter { it in '0'..'9' }.take(MAX_UNIFORM_DIGITS)
    }

    /** 選手名入力を最大文字数に収める */
    fun sanitizeNameInput(raw: String): String {
        return raw.replace("\n", "").take(MAX_NAME_LENGTH)
    }

    /** いずれかの行にユーザー入力（または控え・助っ人行の追加）があるか */
    fun hasAnyInput(rows: List<QuickOpponentRow>): Boolean {
        return rows.any { it.hasUserInput }
    }

    /** 試合開始・詳細編集へ渡すための変換結果 */
    data class ResolvedOpponentLineup(
        val playersToUpsert: List<Player>,
        val lineups: List<GameLineup>
    )

    /**
     * クイック入力行を DB 保存用の Player / GameLineup リストへ変換する。
     * - STARTER: battingOrder = 1..N, isStarter = true, isDefenseOnly = false
     * - DEFENSE_ONLY: battingOrder = 0, isStarter = true, isDefenseOnly = true, guestDisplayName = 入力名(空なら null)
     * - BENCH: battingOrder = 0, position = "控え", isStarter = false, isDefenseOnly = false
     * - 既存の通常選手（isTemporary == false）の名前を変更した場合は既存選手を上書きせず別選手として作成する
     */
    fun resolveForSave(
        rows: List<QuickOpponentRow>,
        teamId: Long,
        teamAbbr: String,
        teamName: String,
        planId: Long,
        existingPlayers: List<Player>,
        defaultPositions: List<String>,
        existingBench: List<GameLineup> = emptyList(),
        idSeed: Long = System.currentTimeMillis()
    ): ResolvedOpponentLineup {
        val playersById = existingPlayers.associateBy { it.id }
        val teamPlayers = existingPlayers.filter { it.teamId == teamId }
        val prefix = resolveTempPrefix(teamAbbr, teamName)

        // ユーザーが明示的に指定した守備位置（スタメン・助っ人守備）を差し引いた未使用ポジション一覧
        val explicitlyUsedPositions = rows
            .filter { it.role != QuickOpponentRole.BENCH }
            .map { it.position.trim() }
            .filter { it.isNotBlank() && it != "控え" }
            .toMutableSet()
        val remainingPositions = defaultPositions
            .filter { it !in explicitlyUsedPositions }
            .toMutableList()

        val playersToUpsert = mutableListOf<Player>()
        val usedPlayerIds = mutableSetOf<Long>()
        val resolvedLineups = mutableListOf<GameLineup>()
        var starterOrder = 1
        var defenseIndex = 1
        var benchIndex = 1

        rows.forEachIndexed { idx, row ->
            val trimmedName = row.name.trim()
            val trimmedUniform = row.uniformNumberText.trim()
            val parsedUniform = trimmedUniform.toIntOrNull()?.coerceIn(0, 999)

            val resolvedOrder: Int
            val resolvedName: String
            val resolvedPos: String
            val resolvedUniform: Int
            val isStarterFlag: Boolean
            val isDefenseOnlyFlag: Boolean
            val guestDisplayName: String

            when (row.role) {
                QuickOpponentRole.STARTER -> {
                    val order = if (row.battingOrder > 0) row.battingOrder else starterOrder
                    starterOrder = maxOf(starterOrder + 1, order + 1)
                    resolvedOrder = order
                    resolvedName = trimmedName.ifBlank { "$prefix#$order" }
                    resolvedPos = row.position.trim().ifBlank {
                        if (remainingPositions.isNotEmpty()) remainingPositions.removeAt(0) else "ＤＨ"
                    }
                    val isPureTempRow = trimmedName.isBlank() && trimmedUniform.isBlank()
                    resolvedUniform = parsedUniform
                        ?: if (isPureTempRow && row.existingPlayerId == null) order else Player.UNIFORM_NUMBER_NONE
                    isStarterFlag = true
                    isDefenseOnlyFlag = false
                    guestDisplayName = ""
                }
                QuickOpponentRole.DEFENSE_ONLY -> {
                    val currentDefenseIdx = defenseIndex++
                    resolvedOrder = 0
                    resolvedName = trimmedName.ifBlank { "助っ人守備#$currentDefenseIdx" }
                    resolvedPos = row.position.trim()
                        .takeIf { it.isNotBlank() && it != "控え" }
                        ?: if (remainingPositions.isNotEmpty()) remainingPositions.removeAt(0) else "控え"
                    resolvedUniform = parsedUniform ?: Player.UNIFORM_NUMBER_NONE
                    isStarterFlag = true
                    isDefenseOnlyFlag = true
                    guestDisplayName = trimmedName
                }
                QuickOpponentRole.BENCH -> {
                    val currentBenchIdx = benchIndex++
                    resolvedOrder = 0
                    resolvedName = trimmedName.ifBlank { "${prefix}控#$currentBenchIdx" }
                    resolvedPos = "控え"
                    resolvedUniform = parsedUniform ?: Player.UNIFORM_NUMBER_NONE
                    isStarterFlag = false
                    isDefenseOnlyFlag = false
                    guestDisplayName = ""
                }
            }

            val existing = row.existingPlayerId?.let { playersById[it] }
                ?.takeIf { it.teamId == teamId && it.id !in usedPlayerIds }

            val targetPlayer = resolvePlayerForRow(
                existing = existing,
                teamPlayers = teamPlayers,
                usedPlayerIds = usedPlayerIds,
                trimmedName = trimmedName,
                trimmedUniform = trimmedUniform,
                parsedUniform = parsedUniform,
                resolvedName = resolvedName,
                resolvedUniform = resolvedUniform,
                resolvedPos = resolvedPos,
                teamId = teamId,
                newPlayerId = idSeed * 10L + (idx + 1L),
                playersToUpsert = playersToUpsert
            )

            usedPlayerIds.add(targetPlayer.id)
            resolvedLineups.add(
                GameLineup(
                    gameId = planId,
                    playerId = targetPlayer.id,
                    teamId = teamId,
                    battingOrder = resolvedOrder,
                    position = resolvedPos,
                    isStarter = isStarterFlag,
                    isDefenseOnly = isDefenseOnlyFlag,
                    guestDisplayName = guestDisplayName
                )
            )
        }

        val benchCarryOver = existingBench
            .filter { it.playerId !in usedPlayerIds }
            .distinctBy { it.playerId }
            .map { it.copy(gameId = planId, teamId = teamId) }

        return ResolvedOpponentLineup(
            playersToUpsert = playersToUpsert.distinctBy { it.id },
            lineups = resolvedLineups + benchCarryOver
        )
    }

    @Suppress("LongParameterList")
    private fun resolvePlayerForRow(
        existing: Player?,
        teamPlayers: List<Player>,
        usedPlayerIds: Set<Long>,
        trimmedName: String,
        trimmedUniform: String,
        parsedUniform: Int?,
        resolvedName: String,
        resolvedUniform: Int,
        resolvedPos: String,
        teamId: Long,
        newPlayerId: Long,
        playersToUpsert: MutableList<Player>
    ): Player {
        return when {
            // 既存の仮選手で、まだ割り当てられていない → 上書き再利用
            existing != null && existing.isTemporary -> {
                existing.copy(
                    name = resolvedName,
                    defaultUniformNumber = resolvedUniform,
                    defaultPosition = resolvedPos
                ).also { playersToUpsert.add(it) }
            }
            // 既存の登録選手で、名前が変わっていない → ID維持
            existing != null && existing.name == resolvedName -> {
                if (parsedUniform != null && existing.defaultUniformNumber != parsedUniform) {
                    existing.copy(defaultUniformNumber = parsedUniform).also { playersToUpsert.add(it) }
                } else if (trimmedUniform.isBlank() && existing.hasUniformNumber) {
                    existing.copy(defaultUniformNumber = Player.UNIFORM_NUMBER_NONE).also { playersToUpsert.add(it) }
                } else {
                    existing
                }
            }
            // 同名の既存チーム選手が未使用で存在し、かつ入力された名前がある → 再利用
            trimmedName.isNotBlank() && teamPlayers.any {
                it.id !in usedPlayerIds && it.name == resolvedName
            } -> {
                val matched = teamPlayers.first { it.id !in usedPlayerIds && it.name == resolvedName }
                val updatedUniform = parsedUniform
                    ?: if (trimmedUniform.isBlank()) Player.UNIFORM_NUMBER_NONE else matched.defaultUniformNumber
                if (matched.isTemporary || matched.defaultUniformNumber != updatedUniform) {
                    matched.copy(
                        defaultUniformNumber = updatedUniform,
                        defaultPosition = if (matched.isTemporary) resolvedPos else matched.defaultPosition
                    ).also { playersToUpsert.add(it) }
                } else {
                    matched
                }
            }
            // それ以外 → 新規の仮選手として作成（試合中スコア画面での上書き編集と完全整合）
            else -> {
                Player(
                    id = newPlayerId,
                    teamId = teamId,
                    name = resolvedName,
                    kana = "",
                    defaultUniformNumber = resolvedUniform,
                    throwBat = "右投右打",
                    defaultPosition = resolvedPos,
                    isTemporary = true
                ).also { playersToUpsert.add(it) }
            }
        }
    }
}
