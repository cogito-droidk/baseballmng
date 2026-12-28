package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.GameSubstitution
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.ui.toPositionShort

enum class RetroactiveSubType(val label: String) {
    PITCHER("投手交代忘れ"),
    DEFENSE("守備交代忘れ")
}

enum class RetroactiveStartMode(val label: String) {
    INNING_START("イニング先頭から"),
    FROM_RECORD("途中の打席から指定")
}

enum class RetroactiveEndMode(val label: String) {
    AUTO_STOP("次の交代の前まで修正（おすすめ）"),
    INNING_END("指定イニング末まで")
}

data class RetroactiveSubstitutionRequest(
    val gameId: Long,
    val type: RetroactiveSubType,
    /** true の場合は表の守備（ホームチーム守備）、false の場合は裏の守備（ビジターチーム守備） */
    val isTopDefense: Boolean,
    val defenseTeamId: Long,
    val startMode: RetroactiveStartMode = RetroactiveStartMode.INNING_START,
    val startInning: Int,
    val startRecordId: Long? = null,
    val endMode: RetroactiveEndMode = RetroactiveEndMode.AUTO_STOP,
    val endInning: Int? = null,
    val oldPlayerId: Long,
    val newPlayerId: Long,
    /** 守備交代忘れ時の対象ポジション名（例: "ピッチャー", "ショート"） */
    val position: String = "ピッチャー"
)

data class RetroactiveSnapshot(
    val gameId: Long,
    val pitchRecordsBefore: List<PitchRecord>,
    val substitutionsBefore: List<GameSubstitution>,
    val lineupsBefore: List<GameLineup>
)

data class RetroactiveTargetScope(
    val targetRecords: List<PitchRecord>,
    val autoStoppedAtRecord: PitchRecord? = null,
    val autoStoppedAtSub: GameSubstitution? = null,
    val insertionPointLabel: String = ""
)

data class RetroactiveApplyResult(
    val updatedRecords: List<PitchRecord>,
    val updatedSubstitutions: List<GameSubstitution>,
    val affectedRecordIds: Set<Long>,
    val autoStoppedAtRecordId: Long? = null,
    val reachesLatestDefensePlay: Boolean = false,
    val insertedSubstitution: GameSubstitution? = null,
    val snapshot: RetroactiveSnapshot
)

/**
 * 投手・守備の交代忘れを一括で過去へ遡及修正する純粋関数エンジン。
 * 既存の PlayClassification / StatsCalculator / ScoreSheetRenderer の通常動作を変更しない。
 */
object RetroactiveSubstitutionEngine {

    /**
     * 対象範囲の守備側レコードを抽出し、安全デフォルト時は「次の公式交代の手前」で自動停止する。
     */
    fun resolveTargetScope(
        request: RetroactiveSubstitutionRequest,
        allPitchRecords: List<PitchRecord>,
        allSubstitutions: List<GameSubstitution>
    ): RetroactiveTargetScope {
        val sortedRecords = allPitchRecords
            .filter { it.gameId == request.gameId }
            .sortedBy { it.id }

        val defenseRecords = sortedRecords.filter { rec ->
            rec.isTop == request.isTopDefense &&
                rec.eventType != PitchRecord.EVENT_INNING_CHANGE &&
                rec.pitchResult != "チェンジ"
        }

        val startIndex = when (request.startMode) {
            RetroactiveStartMode.INNING_START -> defenseRecords.indexOfFirst { it.inning >= request.startInning }
            RetroactiveStartMode.FROM_RECORD -> {
                val targetId = request.startRecordId
                if (targetId == null) {
                    defenseRecords.indexOfFirst { it.inning >= request.startInning }
                } else {
                    defenseRecords.indexOfFirst { it.id == targetId }
                }
            }
        }
        if (startIndex < 0) {
            return RetroactiveTargetScope(targetRecords = emptyList())
        }

        val candidateTail = defenseRecords.subList(startIndex, defenseRecords.size)
        val firstRecord = candidateTail.firstOrNull() ?: return RetroactiveTargetScope(emptyList())

        // 同イニング含めて公式交代を収集し、EVENT_SUBSTITUTION マーカーとの突合を優先する
        val subEventInningsAfterFirst = candidateTail
            .drop(1)
            .filter { rec ->
                (rec.eventType == PitchRecord.EVENT_SUBSTITUTION || rec.pitchResult == "選手交代") &&
                    isMatchingOfficialSubRecord(rec, request.type, request.position)
            }
            .map { it.inning }
            .toSet()

        val matchesDefenseTarget: (GameSubstitution) -> Boolean = { sub ->
            val posMatch = request.position.isNotBlank() &&
                (sub.newPosition == request.position || sub.oldPosition == request.position)
            val playerMatch = (request.oldPlayerId > 0L && (sub.outPlayerId == request.oldPlayerId || sub.inPlayerId == request.oldPlayerId)) ||
                (request.newPlayerId > 0L && (sub.outPlayerId == request.newPlayerId || sub.inPlayerId == request.newPlayerId))
            posMatch || playerMatch
        }

        val sameInningNoMarkerSubs = allSubstitutions
            .filter { it.gameId == request.gameId && it.teamId == request.defenseTeamId }
            .filter { sub ->
                when (request.type) {
                    RetroactiveSubType.PITCHER -> sub.type == "投手交代"
                    RetroactiveSubType.DEFENSE -> (sub.type == "守備交代" || sub.type == "投手交代") && matchesDefenseTarget(sub)
                }
            }
            .filter { sub ->
                sub.inning == firstRecord.inning && sub.inning !in subEventInningsAfterFirst
            }
            .sortedBy { it.id }

        val nextOfficialSub = allSubstitutions
            .filter { it.gameId == request.gameId && it.teamId == request.defenseTeamId }
            .filter { sub ->
                when (request.type) {
                    RetroactiveSubType.PITCHER -> sub.type == "投手交代"
                    RetroactiveSubType.DEFENSE -> (sub.type == "守備交代" || sub.type == "投手交代") && matchesDefenseTarget(sub)
                }
            }
            .filter { sub -> sub.inning >= firstRecord.inning }
            .sortedWith(compareBy<GameSubstitution>({ it.inning }, { it.id }))
            .firstOrNull { sub ->
                sub.inning !in subEventInningsAfterFirst && sub.inning > firstRecord.inning
            }

        var stoppedRecord: PitchRecord? = null
        var stoppedSub: GameSubstitution? = null
        val selected = mutableListOf<PitchRecord>()

        for (rec in candidateTail) {
            var shouldStop = false
            // イニング末モード時の上限チェック
            if (request.endMode == RetroactiveEndMode.INNING_END) {
                val limitInning = request.endInning ?: request.startInning
                if (rec.inning > limitInning) {
                    shouldStop = true
                }
            }

            // 次の公式交代（PitchRecord または GameSubstitution）で自動停止
            if (!shouldStop && request.endMode == RetroactiveEndMode.AUTO_STOP && rec.id != firstRecord.id) {
                val isSubEvent = rec.eventType == PitchRecord.EVENT_SUBSTITUTION || rec.pitchResult == "選手交代"
                val sameInningSwitchSub = if (rec.inning == firstRecord.inning) {
                    sameInningNoMarkerSubs.firstOrNull { sub ->
                        val isDifferentInPlayer = sub.inPlayerId > 0L && sub.inPlayerId != request.oldPlayerId
                        when (request.type) {
                            RetroactiveSubType.PITCHER -> isDifferentInPlayer && rec.pitcherId == sub.inPlayerId
                            RetroactiveSubType.DEFENSE -> isDifferentInPlayer &&
                                sub.inPlayerId != request.newPlayerId &&
                                sub.newPosition == request.position &&
                                request.position == "ピッチャー" &&
                                rec.pitcherId == sub.inPlayerId
                        }
                    }
                } else {
                    null
                }
                if (isSubEvent && isMatchingOfficialSubRecord(rec, request.type, request.position)) {
                    stoppedRecord = rec
                    shouldStop = true
                } else if (sameInningSwitchSub != null) {
                    stoppedSub = sameInningSwitchSub
                    shouldStop = true
                } else if (nextOfficialSub != null && rec.inning >= nextOfficialSub.inning) {
                    stoppedSub = nextOfficialSub
                    shouldStop = true
                }
            }

            if (shouldStop) break
            selected.add(rec)
        }

        // 差し替え対象になるのは選手交代/チェンジ以外の実プレー記録のみ
        val playRecords = selected.filter {
            it.eventType != PitchRecord.EVENT_SUBSTITUTION && it.pitchResult != "選手交代"
        }

        val halfLabel = if (request.isTopDefense) "表" else "裏"
        val insertionLabel = if (playRecords.isNotEmpty()) {
            val head = playRecords.first()
            val batterOrderInInning = computeBatterOrdinalInHalf(sortedRecords, head)
            "${head.inning}回${halfLabel} ${batterOrderInInning}人目（${head.pitchNumberInAtBat}球目）の先頭"
        } else {
            "${request.startInning}回${halfLabel}"
        }

        return RetroactiveTargetScope(
            targetRecords = playRecords,
            autoStoppedAtRecord = stoppedRecord,
            autoStoppedAtSub = stoppedSub,
            insertionPointLabel = insertionLabel
        )
    }

    /**
     * 指定レコードが該当イニング表裏で「何人目の打者」かを返す（1始まり）。
     */
    fun computeBatterOrdinalInHalf(
        allGameRecords: List<PitchRecord>,
        target: PitchRecord
    ): Int {
        val halfPlays = allGameRecords
            .filter {
                it.inning == target.inning &&
                    it.isTop == target.isTop &&
                    it.eventType != PitchRecord.EVENT_INNING_CHANGE &&
                    it.eventType != PitchRecord.EVENT_SUBSTITUTION &&
                    it.pitchResult != "チェンジ" &&
                    it.pitchResult != "選手交代"
            }
            .sortedBy { it.id }

        var ordinal = 1
        var prevBatterId: Long? = null
        var prevWasAtBatEnd = false
        for (rec in halfPlays) {
            if (prevBatterId != null && (rec.batterId != prevBatterId || prevWasAtBatEnd)) {
                ordinal += 1
            }
            if (rec.id == target.id) return ordinal
            prevBatterId = rec.batterId
            prevWasAtBatEnd = PlayClassification.isPlateAppearance(rec)
        }
        return if (prevWasAtBatEnd && halfPlays.lastOrNull()?.let { target.id > it.id } == true) {
            ordinal + 1
        } else {
            ordinal
        }
    }

    /**
     * UI表示用の人間が読めるラベル（例: 「2人目 佐藤（3球目・ゴロ）」）。
     */
    fun formatRecordChoiceLabel(
        allGameRecords: List<PitchRecord>,
        record: PitchRecord,
        playerMap: Map<Long, Player>
    ): String {
        val ordinal = computeBatterOrdinalInHalf(allGameRecords, record)
        val batterName = playerMap[record.batterId]?.name ?: "打者"
        val resultText = record.playResultDetail ?: record.pitchResult
        return "${ordinal}人目 $batterName（${record.pitchNumberInAtBat}球目・$resultText）"
    }

    private fun isMatchingOfficialSubRecord(
        rec: PitchRecord,
        type: RetroactiveSubType,
        targetPosition: String = ""
    ): Boolean {
        val detail = rec.playResultDetail.orEmpty()
        return when (type) {
            RetroactiveSubType.PITCHER -> detail.contains("投手") || detail == "P"
            RetroactiveSubType.DEFENSE -> when {
                targetPosition.isNotBlank() && detail.contains(targetPosition) -> true
                targetPosition == "ピッチャー" -> detail.contains("投手") || detail == "P"
                targetPosition.isNotBlank() -> false
                else -> detail.contains("守備") || detail.contains("投手")
            }
        }
    }

    /**
     * 対象区間の先頭レコードから変更前選手IDを自動検出する。
     */
    fun detectDefaultOldPlayerId(
        request: RetroactiveSubstitutionRequest,
        targetRecords: List<PitchRecord>,
        lineups: List<GameLineup>
    ): Long? {
        if (request.type == RetroactiveSubType.PITCHER) {
            return targetRecords.firstOrNull { it.pitcherId > 0L }?.pitcherId
                ?: lineups.firstOrNull {
                    it.gameId == request.gameId &&
                        it.teamId == request.defenseTeamId &&
                        it.position == "ピッチャー"
                }?.playerId
        }
        return lineups.firstOrNull {
            it.gameId == request.gameId &&
                it.teamId == request.defenseTeamId &&
                it.position == request.position
        }?.playerId
    }

    /**
     * 変更後候補リストに付ける表示ラベル（現在ポジションバッジ＋背番号）を返す。
     */
    fun formatCandidateBadge(
        player: Player,
        lineups: List<GameLineup>,
        gameId: Long,
        teamId: Long
    ): String {
        val lineup = lineups.firstOrNull {
            it.gameId == gameId && it.teamId == teamId && it.playerId == player.id
        }
        val posLabel = lineup?.position?.toPositionShort() ?: "控"
        val numberTag = if (player.hasUniformNumber) "#${player.defaultUniformNumber}" else ""
        return listOf(posLabel, numberTag).filter { it.isNotBlank() }.joinToString(" ")
    }

    /**
     * 遡及修正を実行し、更新後のレコード／交代履歴と完全 Undo スナップショットを返す。
     */
    fun applySubstitution(
        request: RetroactiveSubstitutionRequest,
        allPitchRecords: List<PitchRecord>,
        allSubstitutions: List<GameSubstitution>,
        allLineups: List<GameLineup>
    ): RetroactiveApplyResult {
        val gameRecords = allPitchRecords.filter { it.gameId == request.gameId }.sortedBy { it.id }
        val gameSubs = allSubstitutions.filter { it.gameId == request.gameId }.sortedBy { it.id }
        val gameLineups = allLineups.filter { it.gameId == request.gameId }

        val snapshot = RetroactiveSnapshot(
            gameId = request.gameId,
            pitchRecordsBefore = gameRecords,
            substitutionsBefore = gameSubs,
            lineupsBefore = gameLineups
        )

        val scope = resolveTargetScope(request, gameRecords, gameSubs)
        val affectedIds = scope.targetRecords.map { it.id }.toSet()
        if (affectedIds.isEmpty() || request.oldPlayerId == request.newPlayerId) {
            return RetroactiveApplyResult(
                updatedRecords = gameRecords,
                updatedSubstitutions = gameSubs,
                affectedRecordIds = emptySet(),
                autoStoppedAtRecordId = scope.autoStoppedAtRecord?.id,
                insertedSubstitution = null,
                snapshot = snapshot
            )
        }

        val updatedRecords = when (request.type) {
            RetroactiveSubType.PITCHER -> gameRecords.map { rec ->
                if (rec.id in affectedIds && rec.pitcherId == request.oldPlayerId) {
                    rec.copy(pitcherId = request.newPlayerId)
                } else {
                    rec
                }
            }
            RetroactiveSubType.DEFENSE -> gameRecords
        }

        val headRecord = scope.targetRecords.first()
        val nextSubId = ((allSubstitutions.maxOfOrNull { it.id } ?: 0L) + 1L)
        val subTypeCode = if (request.type == RetroactiveSubType.PITCHER) "投手交代" else "守備交代"
        val positionName = if (request.type == RetroactiveSubType.PITCHER) "ピッチャー" else request.position

        val newLineup = gameLineups.firstOrNull {
            it.teamId == request.defenseTeamId && it.playerId == request.newPlayerId
        }
        val oldLineup = gameLineups.firstOrNull {
            it.teamId == request.defenseTeamId && it.playerId == request.oldPlayerId
        }
        val resolvedBattingOrder = newLineup?.battingOrder?.takeIf { it > 0 }
            ?: oldLineup?.battingOrder
            ?: 0
        val resolvedOldPosition = if (request.type == RetroactiveSubType.DEFENSE) {
            newLineup?.position?.takeIf { it.isNotBlank() } ?: positionName
        } else {
            positionName
        }

        val insertedSub = GameSubstitution(
            id = nextSubId,
            gameId = request.gameId,
            inning = headRecord.inning,
            isTop = request.isTopDefense,
            teamId = request.defenseTeamId,
            battingOrder = resolvedBattingOrder,
            outPlayerId = request.oldPlayerId,
            inPlayerId = request.newPlayerId,
            type = subTypeCode,
            oldPosition = resolvedOldPosition,
            newPosition = positionName
        )

        val updatedSubs = (gameSubs + insertedSub)
            .sortedWith(compareBy<GameSubstitution>({ it.inning }, { it.id }))

        val latestDefensePlayId = gameRecords
            .filter {
                it.isTop == request.isTopDefense &&
                    it.eventType != PitchRecord.EVENT_INNING_CHANGE &&
                    it.eventType != PitchRecord.EVENT_SUBSTITUTION &&
                    it.pitchResult != "チェンジ" &&
                    it.pitchResult != "選手交代"
            }
            .maxByOrNull { it.id }
            ?.id
        val reachesLatest = latestDefensePlayId != null &&
            scope.autoStoppedAtRecord == null &&
            scope.autoStoppedAtSub == null &&
            scope.targetRecords.any { it.id == latestDefensePlayId }

        return RetroactiveApplyResult(
            updatedRecords = updatedRecords,
            updatedSubstitutions = updatedSubs,
            affectedRecordIds = affectedIds,
            autoStoppedAtRecordId = scope.autoStoppedAtRecord?.id,
            reachesLatestDefensePlay = reachesLatest,
            insertedSubstitution = insertedSub,
            snapshot = snapshot
        )
    }
}
