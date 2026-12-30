package com.example.baseballscoresheet.ui.detail

import com.example.baseballscoresheet.ui.components.AppToast
import com.example.baseballscoresheet.ui.components.NumberStepperRow
import com.example.baseballscoresheet.ui.components.DeleteConfirmContent
import com.example.baseballscoresheet.ui.components.DeleteConfirmDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import com.example.baseballscoresheet.ui.icons.outlined.EditNote
import com.example.baseballscoresheet.ui.icons.outlined.History
import com.example.baseballscoresheet.ui.icons.outlined.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.EmptyStateView
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.score.FieldDirectionPicker
import com.example.baseballscoresheet.ui.score.resolveRunnerEventCauseCode

/**
 * 過去プレイ履歴の編集ロジック（テスト可能な純粋関数群）
 */
object PitchRecordEditHelper {

    val editableResultDetails: List<Pair<String, String>> = listOf(
        "単打" to "安打",
        "二塁打" to "安打",
        "エンタイトル二塁打" to "安打",
        "三塁打" to "安打",
        "本塁打" to "安打",
        "ランニング本塁打" to "安打",
        "ゴロ" to "アウト",
        "フライ" to "アウト",
        "ファウルフライ" to "アウト",
        "ライナー" to "アウト",
        "インフィールドフライ" to "アウト",
        "併殺打" to "アウト",
        "三重殺" to "アウト",
        "バント失敗" to "アウト",
        "スリーバント失敗" to "アウト",
        "空振り三振" to "アウト",
        "見逃し三振" to "アウト",
        "振り逃げ(アウト)" to "アウト",
        "振り逃げ(セーフ)" to "その他",
        "四球" to "四死球",
        "敬遠" to "四死球",
        "申告敬遠" to "四死球",
        "死球" to "四死球",
        "犠打" to "アウト",
        "犠飛" to "アウト",
        "エラー" to "エラー",
        "野選" to "野選",
        "守備妨害" to "アウト",
        "反則打球" to "アウト",
        "走塁死" to "アウト",
        "打撃妨害" to "その他",
        "走塁妨害" to "その他"
    )

    val editableRunnerOutDetails: List<String> = listOf(
        "盗塁死",
        "牽制死",
        "挟殺死",
        "オーバーラン死",
        "走塁死",
        "離塁アウト",
        "守備妨害"
    )

    val editableRunnerAdvanceDetails: List<String> = listOf(
        "盗塁",
        "ディレードスチール",
        "重盗",
        "盗塁+送球エラー",
        "挟殺エラー",
        "暴投",
        "捕逸",
        "ボーク",
        "けん制悪送球",
        "送球エラー進塁",
        "送球間進塁",
        "走塁妨害",
        "ボールデッド",
        "その他進塁"
    )

    val fielderOptions: List<Pair<Int?, String>> = listOf(
        null to "なし",
        1 to "1:投",
        2 to "2:捕",
        3 to "3:一",
        4 to "4:二",
        5 to "5:三",
        6 to "6:遊",
        7 to "7:左",
        8 to "8:中",
        9 to "9:右"
    )

    /**
     * 履歴一覧に表示して事後編集対象とする確定プレイかどうかを判定する。
     * 途中のボール・ストライク・ファウル単体は除外し、打席確定・走塁イベントを対象とする。
     */
    fun isEditablePlayRecord(record: PitchRecord): Boolean {
        if (record.eventType == PitchRecord.EVENT_INNING_CHANGE || record.pitchResult == "チェンジ") return false
        if (record.eventType == PitchRecord.EVENT_SUBSTITUTION || record.pitchResult == "選手交代") return false
        if (record.playResultDetail == "タイブレーク配置") return false
        if (record.eventType == PitchRecord.EVENT_RUNNER || record.pitchResult == "走塁イベント") return true
        return !record.playResultDetail.isNullOrBlank() || !record.playResultType.isNullOrBlank()
    }

    fun resolvePlayResultType(detail: String): String {
        return editableResultDetails.firstOrNull { it.first == detail }?.second ?: when {
            detail in editableRunnerAdvanceDetails -> "その他"
            detail in editableRunnerOutDetails -> "アウト"
            detail.contains("守備妨害") -> "アウト"
            detail.contains("振り逃げ") && detail.contains("アウト") -> "アウト"
            detail.contains("反則打球") -> "アウト"
            detail.contains("打球当たり") || detail.contains("打者走塁死") || detail.contains("打順誤り") -> "アウト"
            (detail.contains("単打") ||
                detail.contains("二塁打") ||
                detail.contains("三塁打") ||
                detail.contains("本塁打") ||
                detail.contains("内野安打") ||
                detail.contains("安打") ||
                detail.contains("タイムリー")) &&
                !detail.contains("併殺") &&
                !detail.contains("犠打") &&
                !detail.contains("打撃妨害") &&
                !detail.contains("反則打球") -> "安打"
            detail.contains("四球") || detail.contains("死球") || detail.contains("敬遠") -> "四死球"
            detail.contains("エラー") || detail.contains("失策") -> "エラー"
            detail.contains("野選") -> "野選"
            detail.contains("振り逃げ") || detail.contains("妨害") -> "その他"
            else -> "アウト"
        }
    }

    val battedBallTypeOptions: List<String> = listOf("ゴロ", "ライナー", "フライ", "バント")

    /**
     * プレー結果文字列から記録上のアウト増減数（0〜3）を推定する。
     */
    fun estimateOutCountForDetail(detail: String): Int = when {
        detail.contains("三重殺") -> 3
        detail.contains("併殺") -> 2
        resolvePlayResultType(detail) == "アウト" -> 1
        else -> 0
    }

    /**
     * 打撃結果の変更に応じて eventType / pitchResult / pitchSubType を同期する。
     */
    internal fun resolvePitchMetaForDetail(
        record: PitchRecord,
        newDetail: String
    ): Triple<String?, String, String?> = when (newDetail) {
        "見逃し三振" -> Triple(record.eventType, "ストライク", PitchRecord.PITCH_SUB_CALLED)
        "空振り三振", "三振", "振り逃げ(セーフ)", "振り逃げ(アウト)" ->
            Triple(record.eventType, "ストライク", PitchRecord.PITCH_SUB_SWING)
        "スリーバント失敗" -> Triple(record.eventType, "ストライク", PitchRecord.PITCH_SUB_BUNT_FOUL)
        in PlayClassification.WALK_AND_HBP_DETAILS -> Triple(PitchRecord.EVENT_PITCH, "ボール", null)
        else -> Triple(PitchRecord.EVENT_AT_BAT, "インプレイ", null)
    }

    /**
     * 打撃結果修正時に runnerMovements（打者ID・出塁/アウト・エラー原因・自責点フラグ）と runnerStatusAfter を同期する。
     * runnerMovements が空のレガシーレコードでは runnerStatusAfter を維持する。
     */
    fun syncAtBatRunnerState(
        record: PitchRecord,
        resolvedType: String,
        newDetail: String,
        newBatterId: Long,
        newIsEarnedRun: Boolean
    ): Pair<List<RunnerMovement>, String> {
        if (record.runnerMovements.isEmpty()) {
            return record.runnerMovements to record.runnerStatusAfter
        }
        val wasExtraBaseHit = record.playResultDetail in setOf("本塁打", "ランニング本塁打", "三塁打") ||
            (record.errorFielder == null && record.playResultDetail in setOf("二塁打", "エンタイトル二塁打"))
        val wasHomeRun = record.playResultDetail in setOf("本塁打", "ランニング本塁打")
        val wasWalkOrInterference = record.playResultType == "四死球" || record.playResultDetail == "打撃妨害"
        val earnedRunChanged = newIsEarnedRun != record.isEarnedRun
        val otherRunnerOuts = record.runnerMovements.filter { it.fromBase > 0 && it.isOut }
        val maxOtherOutCount = otherRunnerOuts.mapNotNull { it.outCount }.maxOrNull()
        val isHomeRun = newDetail == "本塁打" || newDetail == "ランニング本塁打"
        val batterTargetBase = when {
            resolvedType == "アウト" -> 0
            isHomeRun -> 4
            newDetail == "三塁打" -> 3
            newDetail == "二塁打" || newDetail == "エンタイトル二塁打" -> 2
            else -> 1
        }
        val rawMovements = record.runnerMovements.map { m ->
            var updated = if (m.fromBase == 0) {
                val baseUpdated = when {
                    resolvedType == "アウト" -> {
                        val resolvedOutCount = m.outCount
                            ?: ((maxOtherOutCount ?: (record.outsBefore + otherRunnerOuts.size)) + 1).coerceAtMost(3)
                        m.copy(playerId = newBatterId, toBase = 0, isOut = true, outCount = resolvedOutCount)
                    }
                    isHomeRun ->
                        m.copy(playerId = newBatterId, toBase = 4, isOut = false, outCount = null)
                    newDetail == "三塁打" ->
                        m.copy(playerId = newBatterId, toBase = 3, isOut = false, outCount = null)
                    newDetail == "二塁打" || newDetail == "エンタイトル二塁打" ->
                        if (m.isOut || m.toBase < 2 || wasExtraBaseHit) {
                            m.copy(playerId = newBatterId, toBase = 2, isOut = false, outCount = null)
                        } else {
                            m.copy(playerId = newBatterId, isOut = false, outCount = null)
                        }
                    newDetail in setOf("単打", "内野安打", "バント安打") ||
                        resolvedType == "四死球" ||
                        resolvedType == "エラー" ||
                        resolvedType == "野選" ||
                        newDetail == "振り逃げ(セーフ)" ||
                        newDetail == "振り逃げ" ||
                        newDetail == "打撃妨害" ||
                        newDetail == "走塁妨害" ->
                        if (m.isOut || m.toBase == 0 || wasExtraBaseHit) {
                            m.copy(playerId = newBatterId, toBase = 1, isOut = false, outCount = null)
                        } else {
                            m.copy(playerId = newBatterId, isOut = false, outCount = null)
                        }
                    else -> m.copy(playerId = newBatterId)
                }
                when {
                    resolvedType == "エラー" -> baseUpdated.copy(cause = "E")
                    baseUpdated.cause == "E" -> baseUpdated.copy(cause = "")
                    else -> baseUpdated
                }
            } else {
                when {
                    isHomeRun && !m.isOut -> m.copy(toBase = 4)
                    wasHomeRun && !isHomeRun && !m.isOut -> {
                        val revertedBase = if (resolvedType == "アウト") {
                            m.fromBase
                        } else {
                            (m.fromBase + batterTargetBase).coerceAtMost(3)
                        }
                        m.copy(toBase = revertedBase)
                    }
                    wasWalkOrInterference && resolvedType == "アウト" && !m.isOut -> {
                        m.copy(toBase = m.fromBase)
                    }
                    else -> m
                }
            }
            if (earnedRunChanged && updated.toBase == 4 && !updated.isOut) {
                updated = updated.copy(scoredByError = !newIsEarnedRun)
            }
            updated
        }
        // 打者の移動先変更による既存走者との同塁衝突を押し出し/進塁で解消
        val resolvedList = rawMovements.toMutableList()
        // HR下方修正時は既存走者同士が同じ塁に重複しないよう fromBase 降順で空き塁へ割り当てる
        if (wasHomeRun && !isHomeRun) {
            val occupiedByRunners = mutableSetOf<Int>()
            val existingRunnerIndices = resolvedList.indices
                .filter { resolvedList[it].fromBase > 0 && !resolvedList[it].isOut && resolvedList[it].toBase in 1..3 }
                .sortedByDescending { resolvedList[it].fromBase }
            for (rIdx in existingRunnerIndices) {
                val desired = resolvedList[rIdx].toBase.coerceIn(1, 3)
                val assigned = (desired downTo 1).firstOrNull { it !in occupiedByRunners }
                    ?: (1..3).firstOrNull { it !in occupiedByRunners }
                    ?: desired
                resolvedList[rIdx] = resolvedList[rIdx].copy(toBase = assigned)
                occupiedByRunners.add(assigned)
            }
        }
        val batterIdx = resolvedList.indexOfFirst { it.fromBase == 0 && !it.isOut && it.toBase in 1..3 }
        if (batterIdx >= 0) {
            var minBaseForNext = resolvedList[batterIdx].toBase + 1
            val runnerIndices = resolvedList.indices
                .filter { resolvedList[it].fromBase > 0 && !resolvedList[it].isOut && resolvedList[it].toBase in 1..3 }
                .sortedBy { resolvedList[it].fromBase }
            for (rIdx in runnerIndices) {
                val r = resolvedList[rIdx]
                if (r.toBase < minBaseForNext) {
                    val pushedBase = minBaseForNext.coerceAtMost(4)
                    var pushed = r.copy(toBase = pushedBase)
                    if (earnedRunChanged && pushedBase == 4) {
                        pushed = pushed.copy(scoredByError = !newIsEarnedRun)
                    }
                    resolvedList[rIdx] = pushed
                    minBaseForNext = pushedBase + 1
                } else {
                    minBaseForNext = r.toBase + 1
                }
            }
        }
        val updatedMovements = resolvedList.toList()
        val has1 = updatedMovements.any { !it.isOut && it.toBase == 1 }
        val has2 = updatedMovements.any { !it.isOut && it.toBase == 2 }
        val has3 = updatedMovements.any { !it.isOut && it.toBase == 3 }
        val updatedStatusAfter = "${if (has1) '1' else '0'}${if (has2) '1' else '0'}${if (has3) '1' else '0'}"
        return updatedMovements to updatedStatusAfter
    }

    /**
     * 併殺打 / 三重殺への編集時に必要アウト数へ満たない場合は先行走者からアウトへ更新する共通ヘルパー。
     */
    internal fun applyMultiOutRunnerSync(
        movements: List<RunnerMovement>,
        outsBefore: Int,
        newDetail: String?
    ): List<RunnerMovement> {
        if (movements.isEmpty() || (newDetail != "併殺打" && newDetail != "三重殺")) return movements
        val requiredOuts = (if (newDetail == "三重殺") 3 else 2)
            .coerceAtMost((3 - outsBefore).coerceAtLeast(0))
        val currentOuts = movements.count { it.isOut }
        if (currentOuts >= requiredOuts) return movements
        val mutable = movements.toMutableList()
        var outsAssigned = currentOuts
        val leadRunnerIndices = mutable.indices
            .filter { mutable[it].fromBase > 0 && !mutable[it].isOut }
            .sortedByDescending { mutable[it].fromBase }
        for (idx in leadRunnerIndices) {
            if (outsAssigned >= requiredOuts) break
            outsAssigned++
            val r = mutable[idx]
            mutable[idx] = r.copy(
                isOut = true,
                toBase = r.fromBase,
                outCount = (outsBefore + outsAssigned).coerceAtMost(3)
            )
        }
        return mutable.toList()
    }

    /**
     * 打点（RBI）対象外となるプレー種別・詳細かどうかを判定する。
     * PlayClassification.kt / SCOREBOOK_NOTATION.md 準拠（走塁イベント・エラー・併殺打・三重殺・三振/振り逃げ・守備妨害・反則打球）。
     */
    fun isNonRbiPlay(
        isRunnerEvent: Boolean,
        playResultType: String?,
        playResultDetail: String?
    ): Boolean = PlayClassification.isNonRbiPlay(
        isRunnerEvent = isRunnerEvent,
        playResultType = playResultType,
        playResultDetail = playResultDetail
    )

    /**
     * 過去プレイ編集後の打点（RBI）を再計算する。
     * - 生還数が 0、または打点対象外プレー（エラー・併殺打・振り逃げ等）は 0。
     * - 呼び出し元で明示的に RBI を変更した場合（requestedRbi != record.rbi）は 0..打点対象生還数 の範囲で尊重。
     * - 打撃結果の変更で打点対象外→対象へ変わった場合や、生還数が変化した場合（例: ゴロ→本塁打、単打→本塁打）は
     *   非エラー生還数へ自動再計算する。
     */
    fun resolveEditedRbi(
        record: PitchRecord,
        isRunnerEvent: Boolean,
        updatedPlayResultType: String?,
        updatedDetail: String?,
        updatedMovements: List<RunnerMovement>,
        updatedRunsScored: Int,
        updatedIsEarnedRun: Boolean,
        requestedRbi: Int? = null
    ): Int {
        if (updatedRunsScored <= 0) return 0
        if (isNonRbiPlay(isRunnerEvent, updatedPlayResultType, updatedDetail)) return 0

        val eligibleRuns = if (updatedMovements.isNotEmpty()) {
            val errorScored = updatedMovements.count { !it.isOut && it.toBase == 4 && it.scoredByError }
            (updatedRunsScored - errorScored).coerceAtLeast(0)
        } else {
            if (updatedIsEarnedRun) updatedRunsScored else 0
        }
        if (eligibleRuns <= 0) return 0

        val detailChanged = updatedDetail != record.playResultDetail || updatedPlayResultType != record.playResultType
        val runsChanged = updatedRunsScored != record.runsScored
        val wasNonRbi = isNonRbiPlay(
            isRunnerEvent = record.eventType == PitchRecord.EVENT_RUNNER || record.pitchResult == "走塁イベント",
            playResultType = record.playResultType,
            playResultDetail = record.playResultDetail
        )
        return when {
            requestedRbi != null && requestedRbi != record.rbi -> requestedRbi.coerceIn(0, eligibleRuns)
            detailChanged && (wasNonRbi || runsChanged) -> eligibleRuns
            runsChanged -> {
                val delta = updatedRunsScored - record.runsScored
                (record.rbi + delta).coerceIn(0, eligibleRuns)
            }
            else -> (requestedRbi ?: record.rbi).coerceIn(0, eligibleRuns)
        }
    }

    data class PlayResultEditOutcome(
        val record: PitchRecord,
        val errorMessage: String? = null
    )

    data class HalfInningNormalizationResult(
        val changedRecords: List<PitchRecord>,
        val neutralizedCount: Int
    )

    fun applyPlayResultEdit(
        record: PitchRecord,
        newDetail: String,
        fielderInvolved: Int?,
        rbi: Int,
        runsScored: Int,
        isEarnedRun: Boolean,
        batterId: Long,
        pitcherId: Long
    ): PitchRecord = applyPlayResultEditWithValidation(
        record = record,
        newDetail = newDetail,
        fielderInvolved = fielderInvolved,
        rbi = rbi,
        runsScored = runsScored,
        isEarnedRun = isEarnedRun,
        batterId = batterId,
        pitcherId = pitcherId
    ).record

    fun applyPlayResultEditWithValidation(
        record: PitchRecord,
        newDetail: String,
        fielderInvolved: Int?,
        rbi: Int,
        runsScored: Int,
        isEarnedRun: Boolean,
        batterId: Long,
        pitcherId: Long
    ): PlayResultEditOutcome {
        val resolvedType = resolvePlayResultType(newDetail)
        val isError = resolvedType == "エラー"
        val isRunnerEvent = record.eventType == PitchRecord.EVENT_RUNNER || record.pitchResult == "走塁イベント"
        val runnerErrorDetails = setOf("盗塁+送球エラー", "送球エラー進塁", "けん制悪送球", "挟殺エラー", "ファウル落球エラー")
        val updatedErrorFielder = when {
            isError -> fielderInvolved
            newDetail == "打撃妨害" -> fielderInvolved ?: record.errorFielder ?: 2
            isRunnerEvent && newDetail in runnerErrorDetails -> fielderInvolved ?: record.errorFielder
            !isRunnerEvent && record.playResultType == "安打" && record.errorFielder != null && resolvedType == "安打" -> record.errorFielder
            else -> null
        }
        val updatedSecondaryErrorFielder = when {
            !isRunnerEvent && (isError || (record.playResultType == "安打" && resolvedType == "安打")) ->
                record.secondaryErrorFielder
            isRunnerEvent && newDetail in runnerErrorDetails ->
                record.secondaryErrorFielder
            else -> null
        }
        val wasNonEarnedAtBat = !isRunnerEvent &&
            (record.playResultType == "エラー" || record.playResultDetail == "打撃妨害")
        val isNowNonEarnedAtBat = !isRunnerEvent &&
            (resolvedType == "エラー" || newDetail == "打撃妨害")
        val defaultEarnedForEdit = if (wasNonEarnedAtBat && !isNowNonEarnedAtBat && isEarnedRun == record.isEarnedRun) {
            true
        } else {
            isEarnedRun
        }
        val effectiveCauses = record.runnerMovements.map {
            if (it.fromBase == 0 && resolvedType != "エラー" && it.cause == "E") "" else it.cause
        }
        val resolvedIsEarnedRun = if (!isRunnerEvent) {
            PlayClassification.resolveAtBatIsEarnedRun(
                playResultType = resolvedType,
                playResultDetail = newDetail,
                memo = record.memo,
                movementCauses = effectiveCauses,
                defaultValue = defaultEarnedForEdit
            )
        } else {
            isEarnedRun
        }
        val (baseMovements, baseStatusAfter) = if (!isRunnerEvent) {
            syncAtBatRunnerState(
                record = record,
                resolvedType = resolvedType,
                newDetail = newDetail,
                newBatterId = batterId,
                newIsEarnedRun = resolvedIsEarnedRun
            )
        } else {
            val advanceCause = resolveRunnerEventCauseCode(
                eventName = newDetail,
                errorFielder = updatedErrorFielder,
                playSequence = record.playSequence,
                isOut = false,
                secondaryErrorFielder = updatedSecondaryErrorFielder
            )
            val outCause = resolveRunnerEventCauseCode(
                eventName = newDetail,
                errorFielder = updatedErrorFielder,
                playSequence = record.playSequence,
                isOut = true,
                secondaryErrorFielder = updatedSecondaryErrorFielder
            )
            val isTargetAdvance = newDetail in editableRunnerAdvanceDetails
            val isTargetOut = newDetail in editableRunnerOutDetails
            val existingOutCount = record.runnerMovements.count { it.isOut }
            val singleOutTargetIdx = if (isTargetOut) {
                val explicitBatterIdx = record.runnerMovements.indexOfFirst { m ->
                    !m.isOut && m.playerId == batterId && m.fromBase in 1..3
                }
                if (explicitBatterIdx >= 0) {
                    explicitBatterIdx
                } else {
                    record.runnerMovements.indices
                        .filter { idx -> !record.runnerMovements[idx].isOut && record.runnerMovements[idx].toBase > record.runnerMovements[idx].fromBase }
                        .maxByOrNull { idx -> record.runnerMovements[idx].fromBase * 10 + record.runnerMovements[idx].toBase }
                        ?: -1
                }
            } else {
                -1
            }
            val runnerMovementsSynced = record.runnerMovements.mapIndexed { idx, m ->
                var updated = when {
                    isTargetAdvance && m.isOut -> {
                        val safeToBase = if (m.toBase > m.fromBase) m.toBase else (m.fromBase + 1).coerceIn(1, 4)
                        m.copy(isOut = false, outCount = null, toBase = safeToBase, cause = advanceCause)
                    }
                    isTargetOut && idx == singleOutTargetIdx -> {
                        m.copy(
                            isOut = true,
                            toBase = 0,
                            outCount = (record.outsBefore + existingOutCount + 1).coerceAtMost(3),
                            cause = outCause
                        )
                    }
                    m.isOut -> m.copy(cause = outCause)
                    m.toBase > m.fromBase -> m.copy(cause = advanceCause)
                    newDetail == "挟殺エラー" && m.playerId == batterId && m.toBase >= m.fromBase ->
                        m.copy(cause = advanceCause)
                    else -> m
                }
                if (isEarnedRun != record.isEarnedRun && !updated.isOut && updated.toBase == 4) {
                    updated = updated.copy(scoredByError = !isEarnedRun)
                }
                updated
            }
            val syncedStatusAfter = if (runnerMovementsSynced != record.runnerMovements && runnerMovementsSynced.isNotEmpty()) {
                val b1 = record.runnerStatusBefore.getOrNull(0) == '1'
                val b2 = record.runnerStatusBefore.getOrNull(1) == '1'
                val b3 = record.runnerStatusBefore.getOrNull(2) == '1'
                val movedFrom = runnerMovementsSynced.filter { it.fromBase in 1..3 }.map { it.fromBase }.toSet()
                val has1 = runnerMovementsSynced.any { !it.isOut && it.toBase == 1 } || (b1 && 1 !in movedFrom)
                val has2 = runnerMovementsSynced.any { !it.isOut && it.toBase == 2 } || (b2 && 2 !in movedFrom)
                val has3 = runnerMovementsSynced.any { !it.isOut && it.toBase == 3 } || (b3 && 3 !in movedFrom)
                "${if (has1) '1' else '0'}${if (has2) '1' else '0'}${if (has3) '1' else '0'}"
            } else {
                record.runnerStatusAfter
            }
            runnerMovementsSynced to syncedStatusAfter
        }

        // 併殺打 / 三重殺への編集時に必要アウト数へ満たない場合は先頭走者からアウトへ更新
        var workingMovements = if (!isRunnerEvent) {
            applyMultiOutRunnerSync(baseMovements, record.outsBefore, newDetail)
        } else {
            baseMovements
        }

        // runsScored 手動増減時に runnerMovements の生還走者数と同期（非HR→HR変更時は走者を3塁へ戻さない）
        val isHomeRunDetail = !isRunnerEvent && (newDetail == "本塁打" || newDetail == "ランニング本塁打")
        val wasHomeRunRecord = !isRunnerEvent &&
            (record.playResultDetail == "本塁打" || record.playResultDetail == "ランニング本塁打")
        val preserveAllHomeRunScorers = isHomeRunDetail && !wasHomeRunRecord
        val desiredRuns = if (preserveAllHomeRunScorers && workingMovements.isNotEmpty()) {
            workingMovements.count { !it.isOut && it.toBase == 4 }.coerceAtLeast(runsScored.coerceAtLeast(0))
        } else {
            runsScored.coerceAtLeast(0)
        }
        if (workingMovements.isNotEmpty() && !preserveAllHomeRunScorers && desiredRuns != record.runsScored) {
            val mutable = workingMovements.toMutableList()
            val currentScoredCount = mutable.count { !it.isOut && it.toBase == 4 }
            if (desiredRuns > currentScoredCount) {
                var remainingToScore = desiredRuns - currentScoredCount
                val advanceCandidates = mutable.indices
                    .filter { !mutable[it].isOut && mutable[it].toBase in 0..3 }
                    .sortedByDescending { mutable[it].fromBase }
                for (idx in advanceCandidates) {
                    if (remainingToScore <= 0) break
                    mutable[idx] = mutable[idx].copy(
                        toBase = 4,
                        scoredByError = !resolvedIsEarnedRun
                    )
                    remainingToScore--
                }
            } else if (desiredRuns < currentScoredCount) {
                var remainingToRevert = currentScoredCount - desiredRuns
                val revertCandidates = mutable.indices
                    .filter { !mutable[it].isOut && mutable[it].toBase == 4 }
                    .sortedByDescending { mutable[it].fromBase }
                for (idx in revertCandidates) {
                    if (remainingToRevert <= 0) break
                    val movedFromBases = mutable.filter { it.fromBase in 1..3 }.map { it.fromBase }.toSet()
                    val unmovedOccupied = if (isRunnerEvent) {
                        (1..3).filter { base ->
                            record.runnerStatusBefore.getOrNull(base - 1) == '1' && base !in movedFromBases
                        }.toSet()
                    } else {
                        emptySet()
                    }
                    val occupiedBases = mutable.indices
                        .filter { it != idx && !mutable[it].isOut && mutable[it].toBase in 1..3 }
                        .map { mutable[it].toBase }
                        .toSet() + unmovedOccupied
                    val fallbackBase = listOf(3, 2, 1).firstOrNull { it !in occupiedBases }
                    if (fallbackBase == null) {
                        return PlayResultEditOutcome(
                            record = record,
                            errorMessage = "塁がすべて埋まっているため得点を減らせません"
                        )
                    }
                    mutable[idx] = mutable[idx].copy(toBase = fallbackBase)
                    remainingToRevert--
                }
            }
            workingMovements = mutable.toList()
        }

        val updatedMovements = workingMovements
        val updatedStatusAfter = if (updatedMovements.isNotEmpty()) {
            val b1 = isRunnerEvent && record.runnerStatusBefore.getOrNull(0) == '1'
            val b2 = isRunnerEvent && record.runnerStatusBefore.getOrNull(1) == '1'
            val b3 = isRunnerEvent && record.runnerStatusBefore.getOrNull(2) == '1'
            val movedFrom = updatedMovements.filter { it.fromBase in 1..3 }.map { it.fromBase }.toSet()
            val has1 = updatedMovements.any { !it.isOut && it.toBase == 1 } || (b1 && 1 !in movedFrom)
            val has2 = updatedMovements.any { !it.isOut && it.toBase == 2 } || (b2 && 2 !in movedFrom)
            val has3 = updatedMovements.any { !it.isOut && it.toBase == 3 } || (b3 && 3 !in movedFrom)
            "${if (has1) '1' else '0'}${if (has2) '1' else '0'}${if (has3) '1' else '0'}"
        } else {
            baseStatusAfter
        }

        val syncedRunsScored = if (updatedMovements.isNotEmpty()) {
            updatedMovements.count { !it.isOut && it.toBase == 4 }
        } else {
            desiredRuns
        }
        val updatedOutsRecorded = if (!isRunnerEvent) {
            if (updatedMovements.isNotEmpty()) {
                updatedMovements.count { it.isOut }
            } else {
                val maxPossible = (3 - record.outsBefore).coerceAtLeast(0)
                val wasOut = PlayClassification.effectivePlayResultType(record) == "アウト"
                val isOut = resolvedType == "アウト"
                when (newDetail) {
                    "三重殺" -> 3.coerceAtMost(maxPossible)
                    "併殺打" -> 2.coerceAtMost(maxPossible)
                    else -> when {
                        !wasOut && isOut -> 1.coerceAtMost(maxPossible)
                        wasOut && !isOut -> 0
                        else -> record.outsRecorded
                    }
                }
            }
        } else {
            if (updatedMovements.isNotEmpty()) updatedMovements.count { it.isOut } else record.outsRecorded
        }
        val (updatedEventType, updatedPitchResult, updatedPitchSubType) = if (!isRunnerEvent) {
            resolvePitchMetaForDetail(record, newDetail)
        } else {
            Triple(record.eventType, record.pitchResult, record.pitchSubType)
        }
        val adjustedRbi = resolveEditedRbi(
            record = record,
            isRunnerEvent = isRunnerEvent,
            updatedPlayResultType = resolvedType,
            updatedDetail = newDetail,
            updatedMovements = updatedMovements,
            updatedRunsScored = syncedRunsScored,
            updatedIsEarnedRun = resolvedIsEarnedRun,
            requestedRbi = rbi
        )
        val updatedIsPitchCounted = when {
            newDetail == "申告敬遠" -> false
            record.playResultDetail == "申告敬遠" && newDetail != "申告敬遠" -> true
            else -> record.isPitchCounted
        }
        return PlayResultEditOutcome(
            record = record.copy(
                eventType = updatedEventType,
                pitchResult = updatedPitchResult,
                pitchSubType = updatedPitchSubType,
                isPitchCounted = updatedIsPitchCounted,
                playResultType = resolvedType,
                playResultDetail = newDetail,
                fielderInvolved = fielderInvolved,
                errorFielder = updatedErrorFielder,
                secondaryErrorFielder = updatedSecondaryErrorFielder,
                rbi = adjustedRbi,
                runsScored = syncedRunsScored,
                isEarnedRun = resolvedIsEarnedRun,
                batterId = batterId,
                pitcherId = pitcherId,
                runnerMovements = updatedMovements,
                runnerStatusAfter = updatedStatusAfter,
                outsRecorded = updatedOutsRecorded
            )
        )
    }

    /**
     * 試合後の編集・削除後に、同一ハーフイニングのレコードを時系列で再走査して
     * outsBefore / runnerStatusBefore / runnerStatusAfter および batterId 張り替えを正規化する。
     * 変更があったレコードのみ返す。
     */
    fun normalizeHalfInningAfterEdit(
        allRecords: List<PitchRecord>,
        inning: Int,
        isTop: Boolean,
        oldBatterId: Long? = null,
        newBatterId: Long? = null,
        editedRecordId: Long? = null
    ): List<PitchRecord> = normalizeHalfInningAfterEditWithImpact(
        allRecords = allRecords,
        inning = inning,
        isTop = isTop,
        oldBatterId = oldBatterId,
        newBatterId = newBatterId,
        editedRecordId = editedRecordId
    ).changedRecords

    /**
     * [normalizeHalfInningAfterEdit] と同じ正規化を行い、3アウト超過により無効化される後続レコード件数も返す。
     */
    fun normalizeHalfInningAfterEditWithImpact(
        allRecords: List<PitchRecord>,
        inning: Int,
        isTop: Boolean,
        oldBatterId: Long? = null,
        newBatterId: Long? = null,
        editedRecordId: Long? = null
    ): HalfInningNormalizationResult {
        val halfRecords = allRecords
            .filter { it.inning == inning && it.isTop == isTop }
            .sortedBy { it.id }
        if (halfRecords.isEmpty()) return HalfInningNormalizationResult(emptyList(), 0)

        val shouldRemapBatter = oldBatterId != null && newBatterId != null && oldBatterId != newBatterId
        val changed = mutableListOf<PitchRecord>()
        var neutralizedCount = 0
        var currentOuts = 0
        var baseRunners = arrayOfNulls<Long>(4) // index 1..3 に各塁の走者ID
        fun runnersToStatus(arr: Array<Long?>): String =
            "${if (arr[1] != null) '1' else '0'}${if (arr[2] != null) '1' else '0'}${if (arr[3] != null) '1' else '0'}"
        var currentStatus = "000"
        var passedEdited = editedRecordId == null
        var stopBatterRemap = false

        for (rec in halfRecords) {
            val isOldBatterNewAtBat = rec.batterId == oldBatterId && rec.eventType != PitchRecord.EVENT_RUNNER
            if (rec.id == editedRecordId) {
                passedEdited = true
            } else if (shouldRemapBatter && passedEdited && isOldBatterNewAtBat) {
                // 打者一巡して oldBatterId の新しい打席が始まったらリマップを打ち切る
                stopBatterRemap = true
            }
            if (rec.eventType == PitchRecord.EVENT_INNING_CHANGE || rec.pitchResult == "チェンジ") {
                continue
            }
            val canRemap = shouldRemapBatter && passedEdited && !stopBatterRemap
            val remappedMovements = if (canRemap && rec.runnerMovements.isNotEmpty()) {
                rec.runnerMovements.map { mv ->
                    if (mv.playerId == oldBatterId) mv.copy(playerId = newBatterId) else mv
                }
            } else {
                rec.runnerMovements
            }

            if (rec.eventType == PitchRecord.EVENT_SUBSTITUTION || rec.pitchResult == "選手交代") {
                val subBase = rec.subBase
                val subNewId = rec.subNewPlayerId
                val hasValidSubBase = subBase != null && subBase in 1..3
                if (hasValidSubBase && subNewId != null && subNewId > 0L) {
                    baseRunners[subBase] = subNewId
                    currentStatus = runnersToStatus(baseRunners)
                }
                val updatedSub = rec.copy(
                    outsBefore = currentOuts,
                    runnerStatusBefore = currentStatus,
                    runnerStatusAfter = currentStatus,
                    runnerMovements = remappedMovements
                )
                if (updatedSub != rec) {
                    changed.add(updatedSub)
                }
                continue
            }

            val isTiebreakSetup = rec.playResultDetail == "タイブレーク配置"
            if (!isTiebreakSetup && currentOuts >= 3) {
                val neutralized = rec.copy(
                    outsBefore = 3,
                    outsRecorded = 0,
                    runsScored = 0,
                    rbi = 0,
                    playResultType = null,
                    playResultDetail = null,
                    hitLocation = null,
                    battedBallType = null,
                    fielderInvolved = null,
                    errorFielder = null,
                    secondaryErrorFielder = null,
                    runnerMovements = emptyList(),
                    runnerStatusBefore = currentStatus,
                    runnerStatusAfter = currentStatus
                )
                if (neutralized != rec) {
                    changed.add(neutralized)
                    neutralizedCount++
                }
                continue
            }
            val filteredMovements = if (!isTiebreakSetup && remappedMovements.isNotEmpty()) {
                remappedMovements.filter { mv ->
                    when (mv.fromBase) {
                        in 1..3 -> baseRunners[mv.fromBase] == mv.playerId
                        0 -> mv.playerId > 0L
                        else -> false
                    }
                }
            } else {
                remappedMovements
            }
            // 同一 playerId が重複している場合は1走者1件へ正規化（後続優先）
            val cleanedMovements = if (!isTiebreakSetup && filteredMovements.size > 1) {
                val dedup = LinkedHashMap<Long, RunnerMovement>()
                val anonymous = mutableListOf<RunnerMovement>()
                for (mv in filteredMovements) {
                    if (mv.playerId > 0L) dedup[mv.playerId] = mv else anonymous.add(mv)
                }
                dedup.values.toList() + anonymous
            } else {
                filteredMovements
            }

            val nextRunners = baseRunners.copyOf()
            var pushedAny = false
            val finalMovements = if (cleanedMovements.isNotEmpty()) {
                if (isTiebreakSetup) {
                    for (mv in cleanedMovements) {
                        if (!mv.isOut && mv.toBase in 1..3) {
                            nextRunners[mv.toBase] = mv.playerId
                        }
                    }
                    cleanedMovements
                } else {
                    val normalizedByPlayer = LinkedHashMap<Long, RunnerMovement>()
                    val anonymousMovements = mutableListOf<RunnerMovement>()
                    for (mv in cleanedMovements) {
                        if (mv.playerId > 0L) normalizedByPlayer[mv.playerId] = mv else anonymousMovements.add(mv)
                    }
                    // まず動く元塁を空ける
                    for (mv in cleanedMovements) {
                        if (mv.fromBase in 1..3 && nextRunners[mv.fromBase] == mv.playerId) {
                            nextRunners[mv.fromBase] = null
                        }
                    }
                    // 既存走者との衝突をインプレースで押し出し解決（重複追記しない）
                    val pushCause = cleanedMovements.firstOrNull { !it.isOut && it.fromBase == 0 }?.cause.orEmpty()
                    fun placeRunnerWithPush(base: Int, playerId: Long) {
                        if (base !in 1..3) return
                        val occupant = nextRunners[base]
                        if (occupant != null && occupant != playerId) {
                            pushedAny = true
                            val nextBase = base + 1
                            if (nextBase in 1..3) {
                                placeRunnerWithPush(nextBase, occupant)
                            }
                            val existing = normalizedByPlayer[occupant]
                            if (existing != null) {
                                normalizedByPlayer[occupant] = existing.copy(
                                    toBase = nextBase,
                                    isOut = false,
                                    outCount = null
                                )
                            } else {
                                normalizedByPlayer[occupant] = RunnerMovement(
                                    playerId = occupant,
                                    fromBase = base,
                                    toBase = nextBase,
                                    isOut = false,
                                    cause = pushCause
                                )
                            }
                        }
                        nextRunners[base] = playerId
                    }
                    cleanedMovements
                        .filter { !it.isOut && it.toBase in 1..3 }
                        .sortedWith(compareByDescending<RunnerMovement> { it.toBase }.thenByDescending { it.fromBase })
                        .forEach { mv ->
                            placeRunnerWithPush(mv.toBase, mv.playerId)
                        }
                    normalizedByPlayer.values.toList() + anonymousMovements
                }
            } else {
                cleanedMovements
            }

            // アウト走者の outCount を currentOuts から連番で再採番
            var runningOutSeq = currentOuts
            val outRenumberedMovements = if (!isTiebreakSetup && finalMovements.any { it.isOut }) {
                finalMovements.map { mv ->
                    if (mv.isOut) {
                        runningOutSeq = (runningOutSeq + 1).coerceAtMost(3)
                        if (mv.outCount != runningOutSeq) mv.copy(outCount = runningOutSeq) else mv
                    } else {
                        mv
                    }
                }
            } else {
                finalMovements
            }

            val nextStatus = when {
                isTiebreakSetup -> if (outRenumberedMovements.isNotEmpty()) runnersToStatus(nextRunners) else rec.runnerStatusAfter.ifBlank { currentStatus }
                outRenumberedMovements.isNotEmpty() -> runnersToStatus(nextRunners)
                else -> currentStatus
            }

            val movementsWerePruned = !isTiebreakSetup && filteredMovements.size != remappedMovements.size
            val movementsChanged = movementsWerePruned || pushedAny || outRenumberedMovements != remappedMovements
            val isRunnerEvent = rec.eventType == PitchRecord.EVENT_RUNNER || rec.pitchResult == "走塁イベント"
            val isOrphanedRunnerEvent = isRunnerEvent && !isTiebreakSetup &&
                remappedMovements.isNotEmpty() && cleanedMovements.isEmpty()

            val nextOuts = if (isTiebreakSetup) {
                val tiebreakOuts = if (rec.outsBefore >= 1 || rec.memo.contains("一死")) 1 else 0
                maxOf(currentOuts, rec.outsBefore, tiebreakOuts)
            } else {
                val outsInPlay = if (movementsWerePruned || outRenumberedMovements.isNotEmpty()) {
                    outRenumberedMovements.count { it.isOut }
                } else {
                    rec.outsRecorded?.coerceAtLeast(0) ?: 0
                }
                (currentOuts + outsInPlay).coerceAtMost(3)
            }

            val updatedRunsScored = when {
                isTiebreakSetup -> rec.runsScored
                isOrphanedRunnerEvent -> 0
                outRenumberedMovements.isNotEmpty() -> outRenumberedMovements.count { !it.isOut && it.toBase == 4 }
                else -> rec.runsScored
            }
            val updatedRbi = when {
                isTiebreakSetup -> rec.rbi
                isOrphanedRunnerEvent -> 0
                movementsChanged || updatedRunsScored != rec.runsScored || rec.rbi > updatedRunsScored ->
                    resolveEditedRbi(
                        record = rec,
                        isRunnerEvent = isRunnerEvent,
                        updatedPlayResultType = rec.playResultType,
                        updatedDetail = rec.playResultDetail,
                        updatedMovements = outRenumberedMovements,
                        updatedRunsScored = updatedRunsScored,
                        updatedIsEarnedRun = rec.isEarnedRun
                    )
                else -> rec.rbi
            }
            val updatedOutsRecorded = if (movementsWerePruned || outRenumberedMovements.isNotEmpty()) {
                outRenumberedMovements.count { it.isOut }
            } else {
                rec.outsRecorded
            }

            val updatedRec = rec.copy(
                outsBefore = if (isTiebreakSetup) rec.outsBefore else currentOuts,
                runnerStatusBefore = if (isTiebreakSetup) rec.runnerStatusBefore else currentStatus,
                runnerStatusAfter = nextStatus,
                runnerMovements = outRenumberedMovements,
                runsScored = updatedRunsScored,
                rbi = updatedRbi,
                outsRecorded = updatedOutsRecorded,
                playResultType = if (isOrphanedRunnerEvent) "その他" else rec.playResultType,
                playResultDetail = if (isOrphanedRunnerEvent) "その他進塁" else rec.playResultDetail,
                errorFielder = if (isOrphanedRunnerEvent) null else rec.errorFielder,
                secondaryErrorFielder = if (isOrphanedRunnerEvent) null else rec.secondaryErrorFielder
            )
            if (updatedRec != rec) {
                changed.add(updatedRec)
            }
            currentOuts = nextOuts
            baseRunners = nextRunners
            currentStatus = nextStatus
        }
        return HalfInningNormalizationResult(
            changedRecords = changed,
            neutralizedCount = neutralizedCount
        )
    }

    fun formatFielderShort(fielder: Int?): String = when (fielder) {
        1 -> "投"
        2 -> "捕"
        3 -> "一"
        4 -> "二"
        5 -> "三"
        6 -> "遊"
        7 -> "左"
        8 -> "中"
        9 -> "右"
        10 -> "中セ"
        else -> ""
    }
}

@Composable
fun PlayHistoryEditTab(
    pitchRecords: List<PitchRecord>,
    allPlayers: List<Player>,
    visitorName: String,
    homeName: String,
    isGameFinished: Boolean,
    onResumeGameClick: () -> Unit,
    onUpdateRecord: (PitchRecord) -> Unit,
    onDeleteRecord: (Long) -> Unit,
    modifier: Modifier = Modifier,
    maxFielders: Int = 9
) {
    val editableRecords = remember(pitchRecords) {
        pitchRecords.filter { PitchRecordEditHelper.isEditablePlayRecord(it) }
    }
    var editingRecord by remember { mutableStateOf<PitchRecord?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        // 上部案内＋記録再開アクションカード
        FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(AppSpacing.md),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "記録の修正・見直し",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "各プレイをタップすると結果・打点・自責点・担当選手を修正できます。変更は全成績に即時反映されます。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (isGameFinished) {
                    OutlinedButton(
                        onClick = onResumeGameClick,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Outlined.EditNote,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Text("試合終了を解除してスコア入力画面に戻る")
                    }
                }
            }
        }

        if (editableRecords.isEmpty()) {
            EmptyStateView(
                icon = Icons.Outlined.History,
                title = "確定したプレイ履歴がありません",
                description = "スコア入力画面で打席や走塁を記録すると、ここに一覧表示されます。"
            )
        } else {
            val grouped = remember(editableRecords) {
                editableRecords.groupBy { it.inning to it.isTop }
            }
            grouped.forEach { (inningPair, records) ->
                val (inning, isTop) = inningPair
                val teamLabel = if (isTop) visitorName else homeName
                Text(
                    text = "${inning}回${if (isTop) "表" else "裏"}（$teamLabel）",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = AppSpacing.xs)
                )

                records.forEach { record ->
                    val batterName = allPlayers.find { it.id == record.batterId }?.name ?: "不明"
                    val pitcherName = allPlayers.find { it.id == record.pitcherId }?.name ?: "不明"
                    val fielderText = PitchRecordEditHelper.formatFielderShort(record.fielderInvolved)
                    val detailLabel = buildString {
                        if (fielderText.isNotEmpty()) append(fielderText)
                        append(record.playResultDetail ?: record.pitchResult)
                    }

                    FlatSectionCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { editingRecord = record }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                                ) {
                                    Text(
                                        text = batterName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    NeutralTag(text = detailLabel)
                                    if (record.rbi > 0) {
                                        NeutralTag(text = "打点${record.rbi}")
                                    }
                                    if (!record.isEarnedRun) {
                                        NeutralTag(text = "非自責")
                                    }
                                }
                                Text(
                                    text = "投手: $pitcherName" +
                                        (if (record.runsScored > 0) " / 得点 ${record.runsScored}" else "") +
                                        (if (!record.playSequence.isNullOrBlank()) " / ${record.playSequence}" else ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                Icons.Outlined.Edit,
                                contentDescription = "修正",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    editingRecord?.let { target ->
        PitchRecordEditDialog(
            record = target,
            allPlayers = allPlayers,
            onDismiss = { editingRecord = null },
            onSave = { updated ->
                onUpdateRecord(updated)
                editingRecord = null
            },
            onDelete = { id ->
                onDeleteRecord(id)
                editingRecord = null
            },
            maxFielders = maxFielders
        )
    }
}

@Composable
fun PitchRecordEditDialog(
    record: PitchRecord,
    allPlayers: List<Player>,
    onDismiss: () -> Unit,
    onSave: (PitchRecord) -> Unit,
    onDelete: (Long) -> Unit,
    maxFielders: Int = 9
) {
    var selectedDetail by remember { mutableStateOf(record.playResultDetail ?: record.pitchResult) }
    var selectedFielder by remember { mutableStateOf(record.fielderInvolved) }
    var selectedBattedBallType by remember { mutableStateOf(record.battedBallType) }
    var selectedHitLocation by remember { mutableStateOf(record.hitLocation) }
    var rbi by remember { mutableIntStateOf(record.rbi) }
    var runsScored by remember { mutableIntStateOf(record.runsScored) }
    var isEarnedRun by remember { mutableStateOf(record.isEarnedRun) }
    var batterId by remember { mutableLongStateOf(record.batterId) }
    var pitcherId by remember { mutableLongStateOf(record.pitcherId) }
    var editScopeMode by remember(record.id) { mutableIntStateOf(0) } // 0=アウト数不変, 1=アウト数変化
    var outDeltaConfirmed by remember(record.id) { mutableStateOf(false) }

    val isRunnerEvent = record.eventType == PitchRecord.EVENT_RUNNER || record.pitchResult == "走塁イベント"
    val hasRunnerOut = record.runnerMovements.any { it.isOut } || record.playResultType == "アウト"
    val initialOutCount = remember(record.id, record.playResultDetail) {
        PitchRecordEditHelper.estimateOutCountForDetail(record.playResultDetail ?: record.pitchResult)
    }
    val newOutCount = remember(selectedDetail) {
        PitchRecordEditHelper.estimateOutCountForDetail(selectedDetail)
    }
    val outDelta = newOutCount - initialOutCount
    LaunchedEffect(outDelta) {
        if (outDelta == 0) outDeltaConfirmed = false
    }

    val allDetailChoices = remember(record.id, isRunnerEvent, hasRunnerOut) {
        val base = if (isRunnerEvent) {
            if (hasRunnerOut) PitchRecordEditHelper.editableRunnerOutDetails else PitchRecordEditHelper.editableRunnerAdvanceDetails
        } else {
            PitchRecordEditHelper.editableResultDetails.map { it.first }
        }
        if (selectedDetail.isNotBlank() && selectedDetail !in base) listOf(selectedDetail) + base else base
    }
    val filteredDetailChoices = remember(allDetailChoices, editScopeMode, initialOutCount, isRunnerEvent) {
        if (isRunnerEvent) {
            allDetailChoices
        } else {
            allDetailChoices.filter { choice ->
                val sameOuts = PitchRecordEditHelper.estimateOutCountForDetail(choice) == initialOutCount
                if (editScopeMode == 0) sameOuts else !sameOuts
            }.ifEmpty { allDetailChoices }
        }
    }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val batterTeamId = remember(allPlayers, record.batterId) {
        allPlayers.find { it.id == record.batterId }?.teamId
    }
    val pitcherTeamId = remember(allPlayers, record.pitcherId) {
        allPlayers.find { it.id == record.pitcherId }?.teamId
    }
    val batterCandidates = remember(allPlayers, batterTeamId) {
        if (batterTeamId != null) allPlayers.filter { it.teamId == batterTeamId } else allPlayers
    }
    val pitcherCandidates = remember(allPlayers, pitcherTeamId) {
        if (pitcherTeamId != null) allPlayers.filter { it.teamId == pitcherTeamId } else allPlayers
    }
    var batterMenuExpanded by remember { mutableStateOf(false) }
    var pitcherMenuExpanded by remember { mutableStateOf(false) }

    val confirmAllowed = outDelta == 0 || outDeltaConfirmed
    AppFormBottomSheet(
        title = "${record.inning}回${if (record.isTop) "表" else "裏"} の記録を修正",
        onDismiss = onDismiss,
        confirmText = "保存して再計算",
        confirmEnabled = confirmAllowed,
        onConfirm = {
            val outcome = PitchRecordEditHelper.applyPlayResultEditWithValidation(
                record = record,
                newDetail = selectedDetail,
                fielderInvolved = selectedFielder,
                rbi = rbi,
                runsScored = runsScored,
                isEarnedRun = isEarnedRun,
                batterId = batterId,
                pitcherId = pitcherId
            )
            val err = outcome.errorMessage
            if (err != null) {
                AppToast.show(err)
            } else {
                val finalRecord = outcome.record.copy(
                    battedBallType = if (!isRunnerEvent) selectedBattedBallType else record.battedBallType,
                    hitLocation = if (!isRunnerEvent) selectedHitLocation else record.hitLocation
                )
                onSave(finalRecord)
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            if (!isRunnerEvent) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    FilterChip(
                        selected = editScopeMode == 0,
                        onClick = { editScopeMode = 0 },
                        label = { Text("アウト数が変わらない修正", style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = editScopeMode == 1,
                        onClick = { editScopeMode = 1 },
                        label = { Text("アウト数が変わる修正", style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 打撃結果の選択
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Text(
                    text = if (!isRunnerEvent && editScopeMode == 0) {
                        "結果（安打⇔エラー・野選など）"
                    } else if (!isRunnerEvent) {
                        "結果（ヒット⇔アウト・併殺打など）"
                    } else {
                        "結果"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    filteredDetailChoices.forEach { detail ->
                        FilterChip(
                            selected = selectedDetail == detail,
                            onClick = {
                            selectedDetail = detail
                            if (!isRunnerEvent) {
                                val nextType = PitchRecordEditHelper.resolvePlayResultType(detail)
                                isEarnedRun = PlayClassification.resolveAtBatIsEarnedRun(
                                    playResultType = nextType,
                                    playResultDetail = detail,
                                    memo = record.memo,
                                    movementCauses = record.runnerMovements.map { it.cause },
                                    defaultValue = if (nextType == "エラー" || detail == "打撃妨害") false else true
                                )
                                if (detail == "本塁打" || detail == "ランニング本塁打") {
                                    val runnerCount = record.runnerMovements.count { it.fromBase > 0 && !it.isOut }
                                    runsScored = maxOf(runsScored, runnerCount + 1)
                                }
                            }
                        },
                            label = { Text(detail) }
                        )
                    }
                }
            }

            if (outDelta != 0) {
                OutDeltaGuardCard(
                    outDelta = outDelta,
                    confirmed = outDeltaConfirmed,
                    onConfirmedChange = { outDeltaConfirmed = it }
                )
            }

            // 打球方向・関与野手（打撃結果登録と同一のフィールド図UI）
            val selectedFieldersList = remember(selectedFielder, maxFielders) {
                listOfNotNull(selectedFielder?.takeIf { it in 1..maxFielders })
            }
            FieldDirectionPicker(
                selectedFielders = selectedFieldersList,
                onFielderTapped = { num -> selectedFielder = num },
                onUndoFielder = { selectedFielder = null },
                onClearFielders = { selectedFielder = null },
                allowChaining = false,
                showOutfieldGapButtons = !isRunnerEvent,
                hitLocation = if (!isRunnerEvent) selectedHitLocation else null,
                onGapTapped = { gap ->
                    selectedFielder = gap.firstOrNull()
                    selectedHitLocation = "GAP"
                },
                helperHint = if (isRunnerEvent) {
                    "関与野手をタップ（省略可）"
                } else {
                    "打球方向をタップ（左中間・右中間も1タップ可）"
                },
                maxFielders = maxFielders
            )

            // 打球質・落下位置（打撃記録のみ・打撃結果登録と同一コード）
            if (!isRunnerEvent) {
                BattedBallQualityAndLocationEditor(
                    battedBallType = selectedBattedBallType,
                    onBattedBallTypeChange = { selectedBattedBallType = if (selectedBattedBallType == it) null else it },
                    hitLocation = selectedHitLocation,
                    onHitLocationChange = { code ->
                        selectedHitLocation = if (selectedHitLocation == code) null else code
                    }
                )
            }

            // 打点・得点ステッパー
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    Text("打点 (RBI)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    NumberStepperRow(
                        value = rbi,
                        onValueChange = { rbi = it },
                        min = 0,
                        max = 4,
                        decrementDescription = "打点を減らす",
                        incrementDescription = "打点を増やす"
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    Text("得点", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    NumberStepperRow(
                        value = runsScored,
                        onValueChange = { runsScored = it },
                        min = 0,
                        max = 4,
                        decrementDescription = "得点を減らす",
                        incrementDescription = "得点を増やす"
                    )
                }
            }

            // 自責点スイッチ
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("自責点として記録", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "OFFにすると投手の自責点（防御率）から除外されます",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = isEarnedRun,
                    onCheckedChange = { isEarnedRun = it }
                )
            }

            // 担当打者・投手変更
            if (batterCandidates.isNotEmpty()) {
                Box {
                    OutlinedButton(
                        onClick = { batterMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val name = batterCandidates.find { it.id == batterId }?.name ?: "不明"
                        Text("打者: $name", modifier = Modifier.weight(1f))
                        Icon(Icons.Outlined.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = batterMenuExpanded,
                        onDismissRequest = { batterMenuExpanded = false }
                    ) {
                        batterCandidates.forEach { player ->
                            DropdownMenuItem(
                                text = { Text("#${player.uniformNumberDisplay} ${player.name}") },
                                onClick = {
                                    batterId = player.id
                                    batterMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }
            if (pitcherCandidates.isNotEmpty()) {
                Box {
                    OutlinedButton(
                        onClick = { pitcherMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val name = pitcherCandidates.find { it.id == pitcherId }?.name ?: "不明"
                        Text("投手: $name", modifier = Modifier.weight(1f))
                        Icon(Icons.Outlined.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = pitcherMenuExpanded,
                        onDismissRequest = { pitcherMenuExpanded = false }
                    ) {
                        pitcherCandidates.forEach { player ->
                            DropdownMenuItem(
                                text = { Text("#${player.uniformNumberDisplay} ${player.name}") },
                                onClick = {
                                    pitcherId = player.id
                                    pitcherMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            TextButton(
                onClick = { showDeleteConfirm = true },
                modifier = Modifier.align(Alignment.Start)
            ) {
                Icon(
                    Icons.Outlined.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(AppSpacing.xs))
                Text("このプレイ記録を削除", color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (showDeleteConfirm) {
        DeleteConfirmDialog(
            content = DeleteConfirmContent(
                title = "プレイ記録を削除しますか？",
                message = "この記録を削除すると、試合のスコア・打撃成績・投手成績が自動で再計算されます。"
            ),
            onConfirm = {
                showDeleteConfirm = false
                onDelete(record.id)
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}

/** アウト数が増減する修正時の警告カード＋必須確認チェック。 */
@Composable
fun OutDeltaGuardCard(
    outDelta: Int,
    confirmed: Boolean,
    onConfirmedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val deltaText = if (outDelta > 0) "+${outDelta} 増えます" else "${outDelta} 減ります"
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "アウト数が $deltaText。この回の走者状態と後続記録が再計算されます。",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onConfirmedChange(!confirmed) }
            ) {
                Checkbox(
                    checked = confirmed,
                    onCheckedChange = onConfirmedChange
                )
                Text(
                    text = "影響を確認して保存する",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

/** 打球質チップ＋落下位置チップ（打撃結果登録と同一コード体系）。 */
@Composable
fun BattedBallQualityAndLocationEditor(
    battedBallType: String?,
    onBattedBallTypeChange: (String) -> Unit,
    hitLocation: String?,
    onHitLocationChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val hitLocationOptions = remember {
        listOf(
            "FRONT" to "前方",
            "OVER" to "頭上",
            "LINE" to "線上",
            "GAP" to "中間",
            "TEXAS" to "テキサス"
        )
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
        Text(
            text = "打球種別",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            PitchRecordEditHelper.battedBallTypeOptions.forEach { type ->
                FilterChip(
                    selected = battedBallType == type,
                    onClick = { onBattedBallTypeChange(type) },
                    label = { Text(type) }
                )
            }
        }
        Text(
            text = "落下位置（任意・打撃結果登録と共通）",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            hitLocationOptions.forEach { (code, label) ->
                FilterChip(
                    selected = hitLocation == code,
                    onClick = { onHitLocationChange(code) },
                    label = { Text(label) }
                )
            }
        }
    }
}
