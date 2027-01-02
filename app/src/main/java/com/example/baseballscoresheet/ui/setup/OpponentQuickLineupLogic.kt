package com.example.baseballscoresheet.ui.setup

import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.Player

/**
 * 相手チーム「その場クイック入力」の1行データモデル。
 */
data class QuickOpponentRow(
    val battingOrder: Int,
    val uniformNumberText: String = "",
    val name: String = "",
    val position: String = "",
    val existingPlayerId: Long? = null
) {
    val hasUserInput: Boolean
        get() = uniformNumberText.isNotBlank() || name.isNotBlank() || position.isNotBlank()
}

/**
 * 相手チーム クイック入力リストの純粋ロジック（Compose非依存・単体テスト可能）。
 */
object OpponentQuickLineupLogic {

    const val MAX_ROWS = 20
    const val MAX_NAME_LENGTH = 32
    const val MAX_UNIFORM_DIGITS = 3

    /** チーム名または略称から仮選手名プレフィックス（最大4文字）を決定する */
    fun resolveTempPrefix(teamAbbr: String, teamName: String): String {
        return teamAbbr.trim()
            .ifBlank { teamName.trim() }
            .take(4)
            .ifBlank { "相手" }
    }

    /** 仮選手プレースホルダー表示（例: "相手#1"） */
    fun placeholderName(teamAbbr: String, teamName: String, battingOrder: Int): String {
        return "${resolveTempPrefix(teamAbbr, teamName)}#$battingOrder"
    }

    /** 空の初期行リストを生成する */
    fun createEmptyRows(count: Int): List<QuickOpponentRow> {
        val safeCount = count.coerceAtLeast(1)
        return (1..safeCount).map { order ->
            QuickOpponentRow(battingOrder = order)
        }
    }

    /**
     * 既存の相手ラインナップ（仮オーダー・過去試合・詳細編集の結果）からクイック入力行を構築する。
     * 打順が 1..minRows の間は順番を保ち、既存データが空なら空行を minRows 件返す。
     */
    fun fromLineup(
        lineup: List<GameLineup>,
        allPlayers: List<Player>,
        minRows: Int
    ): List<QuickOpponentRow> {
        val starters = lineup
            .filter { !it.isDefenseOnly && it.battingOrder > 0 }
            .sortedBy { it.battingOrder }
        if (starters.isEmpty()) {
            return createEmptyRows(minRows)
        }
        val playersById = allPlayers.associateBy { it.id }
        val rows = starters.mapIndexed { idx, slot ->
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
                existingPlayerId = slot.playerId
            )
        }
        if (rows.size >= minRows) return rows
        val usedOrders = rows.map { it.battingOrder }.toSet()
        val extra = mutableListOf<QuickOpponentRow>()
        var nextOrder = 1
        while (rows.size + extra.size < minRows) {
            if (nextOrder !in usedOrders) {
                extra.add(QuickOpponentRow(battingOrder = nextOrder))
            }
            nextOrder++
        }
        return (rows + extra).sortedBy { it.battingOrder }
    }

    /** 1行分を追加する（上限 MAX_ROWS まで） */
    fun appendRow(rows: List<QuickOpponentRow>): List<QuickOpponentRow> {
        if (rows.size >= MAX_ROWS) return rows
        val nextOrder = (rows.maxOfOrNull { it.battingOrder } ?: 0) + 1
        return rows + QuickOpponentRow(battingOrder = nextOrder)
    }

    /** 背番号入力を数字のみ・最大3桁に正規化する */
    fun sanitizeUniformInput(raw: String): String {
        return raw.filter { it in '0'..'9' }.take(MAX_UNIFORM_DIGITS)
    }

    /** 選手名入力を最大文字数に収める */
    fun sanitizeNameInput(raw: String): String {
        return raw.replace("\n", "").take(MAX_NAME_LENGTH)
    }

    /** いずれかの行にユーザー入力があるか */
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
     * - 空欄の選手名は「${prefix}#${order}」の仮選手名として生成する
     * - 空欄の背番号は、完全未入力の仮行なら order、名前入力ありなら UNIFORM_NUMBER_NONE とする
     * - 未選択の守備位置は、未使用の標準守備位置から自動で補完する（10番目以降は "DH" にはせず "" もしくは "控え" ではなく "ＤＨ" で重複回避）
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

        // ユーザーが明示的に指定した守備位置を差し引いた未使用ポジション一覧
        val explicitlyUsedPositions = rows
            .map { it.position.trim() }
            .filter { it.isNotBlank() }
            .toMutableSet()
        val remainingPositions = defaultPositions
            .filter { it !in explicitlyUsedPositions }
            .toMutableList()

        val playersToUpsert = mutableListOf<Player>()
        val usedPlayerIds = mutableSetOf<Long>()
        val starters = mutableListOf<GameLineup>()

        rows.forEachIndexed { idx, row ->
            val order = if (row.battingOrder > 0) row.battingOrder else idx + 1
            val trimmedName = row.name.trim()
            val trimmedUniform = row.uniformNumberText.trim()
            val parsedUniform = trimmedUniform.toIntOrNull()?.coerceIn(0, 999)
            val resolvedName = trimmedName.ifBlank { "$prefix#$order" }
            val resolvedPos = row.position.trim().ifBlank {
                if (remainingPositions.isNotEmpty()) {
                    remainingPositions.removeAt(0)
                } else {
                    "ＤＨ"
                }
            }
            val isPureTempRow = trimmedName.isBlank() && trimmedUniform.isBlank()
            val resolvedUniform = parsedUniform
                ?: if (isPureTempRow && row.existingPlayerId == null) order else Player.UNIFORM_NUMBER_NONE

            val existing = row.existingPlayerId?.let { playersById[it] }
                ?.takeIf { it.teamId == teamId && it.id !in usedPlayerIds }

            val targetPlayer: Player = when {
                // 既存の仮選手で、まだ割り当てられていない → 上書き再利用
                existing != null && existing.isTemporary -> {
                    val updated = existing.copy(
                        name = resolvedName,
                        defaultUniformNumber = resolvedUniform,
                        defaultPosition = resolvedPos
                    )
                    playersToUpsert.add(updated)
                    updated
                }
                // 既存の登録選手で、名前が変わっていない → ID維持
                existing != null && existing.name == resolvedName -> {
                    if (parsedUniform != null && existing.defaultUniformNumber != parsedUniform) {
                        val updated = existing.copy(defaultUniformNumber = parsedUniform)
                        playersToUpsert.add(updated)
                        updated
                    } else if (trimmedUniform.isBlank() && existing.hasUniformNumber) {
                        // ユーザーが明示的に背番号を消した場合は反映
                        val updated = existing.copy(defaultUniformNumber = Player.UNIFORM_NUMBER_NONE)
                        playersToUpsert.add(updated)
                        updated
                    } else {
                        existing
                    }
                }
                // 同名の既存チーム選手が未使用で存在し、かつ入力された名前がある → 再利用
                trimmedName.isNotBlank() && teamPlayers.any {
                    it.id !in usedPlayerIds && it.name == resolvedName
                } -> {
                    val matched = teamPlayers.first { it.id !in usedPlayerIds && it.name == resolvedName }
                    val updatedUniform = parsedUniform ?: if (trimmedUniform.isBlank()) Player.UNIFORM_NUMBER_NONE else matched.defaultUniformNumber
                    if (matched.isTemporary || matched.defaultUniformNumber != updatedUniform) {
                        val updated = matched.copy(
                            defaultUniformNumber = updatedUniform,
                            defaultPosition = if (matched.isTemporary) resolvedPos else matched.defaultPosition
                        )
                        playersToUpsert.add(updated)
                        updated
                    } else {
                        matched
                    }
                }
                // それ以外 → 新規の仮選手として作成（試合中スコア画面での上書き編集と完全整合）
                else -> {
                    val newId = idSeed * 10L + (idx + 1L)
                    val created = Player(
                        id = newId,
                        teamId = teamId,
                        name = resolvedName,
                        kana = "",
                        defaultUniformNumber = resolvedUniform,
                        throwBat = "右投右打",
                        defaultPosition = resolvedPos,
                        isTemporary = true
                    )
                    playersToUpsert.add(created)
                    created
                }
            }

            usedPlayerIds.add(targetPlayer.id)
            starters.add(
                GameLineup(
                    gameId = planId,
                    playerId = targetPlayer.id,
                    teamId = teamId,
                    battingOrder = order,
                    position = resolvedPos,
                    isStarter = true
                )
            )
        }

        val bench = existingBench
            .filter { it.playerId !in usedPlayerIds }
            .distinctBy { it.playerId }
            .map { it.copy(gameId = planId, teamId = teamId) }

        return ResolvedOpponentLineup(
            playersToUpsert = playersToUpsert.distinctBy { it.id },
            lineups = starters + bench
        )
    }
}
