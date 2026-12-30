package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.GameSubstitution
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.data.ScorebookSymbols
import com.example.baseballscoresheet.ui.detail.PitchRecordEditHelper
import com.example.baseballscoresheet.ui.detail.ScorebookConfig

/**
 * 打撃結果入力シートから渡される構造化入力データ
 */
data class PlayResultInput(
    val category: PlayCategory,
    val detail: String,
    val selectedFielders: List<Int>,
    val batterDest: Int, // 0=アウト, 1=1塁, 2=2塁, 3=3塁, 4=本塁生還
    val runner1Dest: Int? = null,
    val runner2Dest: Int? = null,
    val runner3Dest: Int? = null,
    val rbi: Int = 0,
    val errorFielder: Int? = null,
    val secondaryErrorFielder: Int? = null,
    val battedBallType: String? = null, // 打球種別 ("ゴロ", "フライ", "ライナー", "送球")
    val hitLocation: String? = null, // 安打落下位置 ("OVER", "FRONT", "LINE", "GAP")
    val isBuntHit: Boolean = false,
    val runnerOutSequence: String? = null, // ヒット等で先行走者を刺した場合の守備繋ぎ（例: "9-5", "8-2"）
    val baseCoverSuffix: String? = null, // ベースカバー記号 ("A"=1塁, "B"=2塁, "C"=3塁, "H"=本塁)
    val countAsPitch: Boolean = true,
    val isEarnedRun: Boolean = true,
    val isPending: Boolean = false,
    val memo: String = "",
    val deflectedBoundaryIndices: Set<Int> = emptySet(),
    val isForceOut: Boolean = false,
    val runnerOutIsInterference: Boolean = false, // 安打＋走者守備妨害 (IP)
    val scoredByErrorBases: Set<Int> = emptySet() // 0=打者, 1=1塁走者, 2=2塁走者, 3=3塁走者
)

/**
 * 走塁・エラー入力シートの起動文脈（場面ごとに表示する選択肢・初期選択を制御）
 */
enum class RunnerEventContext {
    /** 通常時（投球前〜投球間） */
    GENERAL,
    /** 打球インプレー確定直後（安打・ゴロ・フライ・エラー・野選・犠打・犠飛・併殺打） */
    AFTER_BATTED_PLAY,
    /** 四球・振り逃げ直後（インプレーかつ暴投・捕逸も発生しうる） */
    AFTER_WALK_OR_DTS,
    /** 牽制メニューからの派生 */
    PICKOFF
}

/**
 * 場面（文脈）と塁上の走者数に応じて、選択可能な走塁・エラーイベント一覧を返す。
 */
internal fun availableRunnerEvents(
    context: RunnerEventContext,
    runnerCount: Int
): List<String> = when (context) {
    RunnerEventContext.AFTER_BATTED_PLAY -> listOf(
        "送球間進塁", "送球エラー進塁", "走塁妨害", "挟殺", "オーバーラン死", "走塁死", "守備妨害", "ボールデッド"
    )
    RunnerEventContext.AFTER_WALK_OR_DTS -> listOf(
        "送球間進塁", "送球エラー進塁", "暴投", "捕逸", "挟殺", "オーバーラン死", "走塁死", "ボールデッド"
    )
    RunnerEventContext.PICKOFF -> listOf(
        "牽制死", "けん制悪送球", "挟殺", "走塁死"
    )
    RunnerEventContext.GENERAL -> buildList {
        add("盗塁")
        add("ディレードスチール")
        if (runnerCount >= 2) add("重盗")
        add("盗塁+送球エラー")
        add("暴投")
        add("捕逸")
        add("ボーク")
        add("ボールデッド")
        add("送球エラー進塁")
        add("けん制悪送球")
        add("挟殺エラー")
        add("走塁妨害")
        add("その他進塁")
        add("挟殺")
        add("挟殺死")
        add("盗塁死")
        add("牽制死")
        add("オーバーラン死")
        add("走塁死")
        add("守備妨害")
    }
}

/**
 * 文脈に応じた走塁・エラーイベントの初期選択を返す。
 */
internal fun defaultRunnerEventForContext(
    context: RunnerEventContext,
    preferredEvent: String? = null,
    runnerCount: Int = 1
): String {
    val allowed = availableRunnerEvents(context, runnerCount)
    if (preferredEvent != null && preferredEvent in allowed) return preferredEvent
    return when (context) {
        RunnerEventContext.AFTER_BATTED_PLAY, RunnerEventContext.AFTER_WALK_OR_DTS -> "送球間進塁"
        RunnerEventContext.PICKOFF -> "牽制死"
        RunnerEventContext.GENERAL -> "盗塁"
    }
}

/**
 * 直前の打撃結果から、続けて開く走塁・エラー入力の文脈を判定する。
 */
internal fun resolveRunnerEventContextForPlay(playDetail: String): RunnerEventContext {
    return when (playDetail) {
        "四球", "振り逃げ(セーフ)", "振り逃げ(アウト)" -> RunnerEventContext.AFTER_WALK_OR_DTS
        else -> RunnerEventContext.AFTER_BATTED_PLAY
    }
}

/**
 * 走者（および打者走者）の目的地で、後位走者が前位走者を追い越しているか判定する。
 * アウト(0)の走者は追い越し判定から除外し、本塁生還(4)同士は同時生還として許容する。
 * 目的地が null の暗黙据え置き走者は、hasRunner1/2/3 が true の場合に開始塁へ据え置きとして扱う。
 */
internal fun hasRunnerOvertake(
    batterDest: Int?,
    runner1Dest: Int?,
    runner2Dest: Int?,
    runner3Dest: Int?,
    hasRunner1: Boolean = runner1Dest != null,
    hasRunner2: Boolean = runner2Dest != null,
    hasRunner3: Boolean = runner3Dest != null
): Boolean {
    val effectiveRunner3 = if (hasRunner3) runner3Dest ?: 3 else null
    val effectiveRunner2 = if (hasRunner2) runner2Dest ?: 2 else null
    val effectiveRunner1 = if (hasRunner1) runner1Dest ?: 1 else null
    // 前位走者から後位走者の順に並べる（3塁 → 2塁 → 1塁 → 打者）
    val orderedDests = listOf(effectiveRunner3, effectiveRunner2, effectiveRunner1, batterDest)
        .filterNotNull()
        .filter { it in 1..4 }
    for (i in 0 until orderedDests.size) {
        for (j in i + 1 until orderedDests.size) {
            val ahead = orderedDests[i]
            val behind = orderedDests[j]
            if (ahead < behind) return true
        }
    }
    return false
}

/**
 * 1プレイで新たに発生したアウト数を計算する。
 */
internal fun countNewOutsInPlay(
    batterDest: Int?,
    hasRunner1: Boolean,
    runner1Dest: Int?,
    hasRunner2: Boolean,
    runner2Dest: Int?,
    hasRunner3: Boolean,
    runner3Dest: Int?
): Int {
    var count = 0
    if (batterDest == 0) count++
    if (hasRunner1 && (runner1Dest ?: 1) == 0) count++
    if (hasRunner2 && (runner2Dest ?: 2) == 0) count++
    if (hasRunner3 && (runner3Dest ?: 3) == 0) count++
    return count
}

/**
 * プレイ後のアウト数が3を超える（4アウト以上になる）場合は不正と判定する。
 */
internal fun isOutsExceeded(outsBefore: Int, newOuts: Int): Boolean =
    (outsBefore + newOuts) > 3

private val FORCE_OR_BATTER_FIRST_BASE_OUT_DETAILS = setOf(
    "ゴロ", "バント失敗", "併殺打", "三重殺",
    "フライ", "ファウルフライ", "ライナー", "インフィールドフライ",
    "犠打", "犠飛",
    "空振り三振", "見逃し三振", "三振", "スリーバント失敗", "振り逃げ(アウト)",
    "反則打球", "守備妨害"
)

/**
 * 野球規則上の「第3アウトが打者の一塁到達前アウト、またはフォースアウト」により
 * 本塁生還が無効となる状況かを判定する。
 */
internal fun hasInvalidThirdOutRun(
    outsBefore: Int,
    batterDest: Int?,
    hasRunner1: Boolean,
    runner1Dest: Int?,
    hasRunner2: Boolean,
    runner2Dest: Int?,
    hasRunner3: Boolean,
    runner3Dest: Int?,
    isForceOut: Boolean,
    detail: String
): Boolean {
    val newOuts = countNewOutsInPlay(
        batterDest = batterDest,
        hasRunner1 = hasRunner1,
        runner1Dest = runner1Dest,
        hasRunner2 = hasRunner2,
        runner2Dest = runner2Dest,
        hasRunner3 = hasRunner3,
        runner3Dest = runner3Dest
    )
    if (outsBefore + newOuts != 3) return false
    val hasRunScored = (batterDest == 4) ||
        (hasRunner1 && runner1Dest == 4) ||
        (hasRunner2 && runner2Dest == 4) ||
        (hasRunner3 && runner3Dest == 4)
    if (!hasRunScored) return false
    return isForceOut || (batterDest == 0 && newOuts == 1 && detail in FORCE_OR_BATTER_FIRST_BASE_OUT_DETAILS)
}

/**
 * 走塁イベント入力シートから渡されるデータ
 */
data class RunnerEventInput(
    val eventName: String, // "盗塁", "重盗", "盗塁+送球エラー", "けん制悪送球", "暴投", "捕逸", "ボーク", "ボールデッド", "送球間進塁", "送球エラー進塁", "牽制死", "盗塁死", "走塁死", "挟殺(アウト)", "その他進塁"
    val targetPlayerId: Long,
    val runner1Dest: Int? = null,
    val runner2Dest: Int? = null,
    val runner3Dest: Int? = null,
    val addPitchCount: Boolean = false,
    val accompanyingPitch: String? = null, // null=入力済み(加算なし), "ボール", "ストライク"
    val errorFielder: Int? = null, // 送球ミス・悪送球時の失策野手番号 (1..9)
    val secondaryErrorFielder: Int? = null, // 連続エラー時の2つ目の失策野手番号 (1..9)
    val playSequence: String? = null, // 盗塁死・牽制死・走塁死・挟殺・守備妨害時の送球繋ぎ/野手番号 (例: "2-6", "1-3-6-3", "4")
    val isEarnedRun: Boolean = true,
    val isPending: Boolean = false, // 判定に迷った時の「あとで確認」フラグ
    val memo: String = "",
    val isForceOut: Boolean = false,
    val isRundownErrorSafe: Boolean = false,
    val battingOrderOverride: Int? = null // 打席完了直後の走塁を直前打者の打順に紐づける場合に指定
)

/**
 * 記録済みプレイに対する送球経路・コメント・保留状態・走塁種別・打撃結果の後日修正を適用する純粋関数
 */
internal fun applyPlayRecordEdit(
    record: PitchRecord,
    selectedFielders: List<Int>,
    memo: String,
    isPending: Boolean,
    newRunnerEventDetail: String? = null,
    newPlayResultDetail: String? = null,
    maxFielders: Int = 10,
    battedBallType: String? = record.battedBallType,
    hitLocation: String? = record.hitLocation
): PitchRecord {
    val cleanedFielders = selectedFielders.filter { it in 1..maxFielders }
    val newSequence = if (
        !record.playSequence.isNullOrBlank() &&
        cleanedFielders == extractFielderNumbers(record.playSequence)
    ) {
        record.playSequence
    } else {
        cleanedFielders.takeIf { it.isNotEmpty() }?.joinToString("-")
    }
    val newFielder = cleanedFielders.firstOrNull() ?: record.fielderInvolved
    val isRunnerEvent = record.eventType == PitchRecord.EVENT_RUNNER || record.pitchResult == "走塁イベント"
    val isAtBatEditable = !isRunnerEvent &&
        record.eventType != PitchRecord.EVENT_INNING_CHANGE &&
        record.eventType != PitchRecord.EVENT_SUBSTITUTION &&
        !record.playResultDetail.isNullOrBlank()
    val updatedDetail = when {
        isRunnerEvent && !newRunnerEventDetail.isNullOrBlank() -> newRunnerEventDetail
        isAtBatEditable && !newPlayResultDetail.isNullOrBlank() -> newPlayResultDetail
        else -> record.playResultDetail
    }
    val updatedPlayResultType = when {
        isRunnerEvent && !newRunnerEventDetail.isNullOrBlank() ->
            PitchRecordEditHelper.resolvePlayResultType(newRunnerEventDetail)
        isAtBatEditable && !newPlayResultDetail.isNullOrBlank() ->
            PitchRecordEditHelper.resolvePlayResultType(newPlayResultDetail)
        else -> record.playResultType
    }
    val isRunnerErrorEvent = updatedDetail in setOf("けん制悪送球", "盗塁+送球エラー", "送球エラー進塁", "挟殺エラー")
    val newErrorFielder = when {
        updatedPlayResultType == "エラー" -> {
            if (record.battedBallType == "捕球") cleanedFielders.lastOrNull() ?: newFielder ?: record.errorFielder
            else cleanedFielders.firstOrNull() ?: newFielder ?: record.errorFielder
        }
        updatedDetail == "打撃妨害" -> cleanedFielders.firstOrNull() ?: record.errorFielder ?: 2
        isAtBatEditable && record.playResultType == "安打" && record.errorFielder != null && updatedPlayResultType == "安打" -> record.errorFielder
        isAtBatEditable && !newPlayResultDetail.isNullOrBlank() && updatedPlayResultType != "エラー" -> null
        isRunnerEvent && isRunnerErrorEvent -> cleanedFielders.firstOrNull() ?: record.errorFielder
        isRunnerEvent && !isRunnerErrorEvent -> null
        else -> record.errorFielder
    }
    val newSecondaryErrorFielder = when {
        !isRunnerEvent && (updatedPlayResultType == "エラー" || (record.playResultType == "安打" && updatedPlayResultType == "安打")) ->
            record.secondaryErrorFielder
        isRunnerEvent && isRunnerErrorEvent ->
            record.secondaryErrorFielder
        else -> null
    }
    val movementCauses = record.runnerMovements.map { it.cause }
    val isUnearnedAtBatDetail = !PlayClassification.resolveAtBatIsEarnedRun(
        playResultType = updatedPlayResultType,
        playResultDetail = updatedDetail,
        memo = memo.trim(),
        movementCauses = movementCauses,
        defaultValue = true
    )
    val wasUnearnedAtBatDetail = !PlayClassification.resolveAtBatIsEarnedRun(
        playResultType = record.playResultType,
        playResultDetail = record.playResultDetail,
        memo = record.memo,
        movementCauses = movementCauses,
        defaultValue = true
    )
    val isUnearnedRunnerDetail = isRunnerErrorEvent || updatedDetail == "捕逸"
    val wasUnearnedRunnerDetail = record.playResultDetail in setOf(
        "けん制悪送球", "盗塁+送球エラー", "送球エラー進塁", "挟殺エラー", "捕逸"
    )
    val updatedIsEarnedRun = when {
        isAtBatEditable && isUnearnedAtBatDetail -> false
        isAtBatEditable && !newPlayResultDetail.isNullOrBlank() && wasUnearnedAtBatDetail && !isUnearnedAtBatDetail -> true
        isRunnerEvent && !newRunnerEventDetail.isNullOrBlank() && isUnearnedRunnerDetail -> false
        isRunnerEvent && !newRunnerEventDetail.isNullOrBlank() && wasUnearnedRunnerDetail && !isUnearnedRunnerDetail -> true
        else -> record.isEarnedRun
    }
    val (rawMovements, rawRunnerStatusAfter) = when {
        isRunnerEvent && !updatedDetail.isNullOrBlank() -> {
            val advanceCause = resolveRunnerEventCauseCode(
                eventName = updatedDetail,
                errorFielder = newErrorFielder,
                playSequence = newSequence,
                isOut = false,
                secondaryErrorFielder = newSecondaryErrorFielder
            )
            val outCause = resolveRunnerEventCauseCode(
                eventName = updatedDetail,
                errorFielder = newErrorFielder,
                playSequence = newSequence,
                isOut = true,
                secondaryErrorFielder = newSecondaryErrorFielder
            )
            val movements = record.runnerMovements.map { m ->
                var updated = when {
                    m.isOut -> m.copy(cause = outCause)
                    m.toBase > m.fromBase -> m.copy(cause = advanceCause)
                    updatedDetail == "挟殺エラー" && m.playerId == record.batterId && m.toBase >= m.fromBase ->
                        m.copy(cause = advanceCause)
                    else -> m
                }
                if (updatedIsEarnedRun != record.isEarnedRun && !updated.isOut && updated.toBase == 4) {
                    updated = updated.copy(scoredByError = !updatedIsEarnedRun)
                }
                updated
            }
            movements to record.runnerStatusAfter
        }
        isAtBatEditable && !newPlayResultDetail.isNullOrBlank() -> {
            PitchRecordEditHelper.syncAtBatRunnerState(
                record = record,
                resolvedType = updatedPlayResultType ?: record.playResultType.orEmpty(),
                newDetail = newPlayResultDetail,
                newBatterId = record.batterId,
                newIsEarnedRun = updatedIsEarnedRun
            )
        }
        else -> record.runnerMovements to record.runnerStatusAfter
    }
    val updatedMovements = if (isAtBatEditable && !newPlayResultDetail.isNullOrBlank()) {
        PitchRecordEditHelper.applyMultiOutRunnerSync(rawMovements, record.outsBefore, newPlayResultDetail)
    } else {
        rawMovements
    }
    val updatedRunnerStatusAfter = if (isAtBatEditable && !newPlayResultDetail.isNullOrBlank() && updatedMovements.isNotEmpty()) {
        val has1 = updatedMovements.any { !it.isOut && it.toBase == 1 }
        val has2 = updatedMovements.any { !it.isOut && it.toBase == 2 }
        val has3 = updatedMovements.any { !it.isOut && it.toBase == 3 }
        "${if (has1) '1' else '0'}${if (has2) '1' else '0'}${if (has3) '1' else '0'}"
    } else {
        rawRunnerStatusAfter
    }
    val (updatedEventType, updatedPitchResult, updatedPitchSubType) = if (isAtBatEditable && !newPlayResultDetail.isNullOrBlank()) {
        PitchRecordEditHelper.resolvePitchMetaForDetail(record, newPlayResultDetail)
    } else {
        Triple(record.eventType, record.pitchResult, record.pitchSubType)
    }
    val updatedRunsScored = if (isAtBatEditable && !newPlayResultDetail.isNullOrBlank() && updatedMovements.isNotEmpty()) {
        updatedMovements.count { !it.isOut && it.toBase == 4 }
    } else {
        record.runsScored
    }
    val updatedOutsRecorded = if (isAtBatEditable && !newPlayResultDetail.isNullOrBlank()) {
        if (updatedMovements.isNotEmpty()) {
            updatedMovements.count { it.isOut }
        } else {
            val maxPossible = (3 - record.outsBefore).coerceAtLeast(0)
            val wasOut = record.playResultType == "アウト"
            val isOut = updatedPlayResultType == "アウト"
            when (newPlayResultDetail) {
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
        record.outsRecorded
    }
    val updatedRbi = PitchRecordEditHelper.resolveEditedRbi(
        record = record,
        isRunnerEvent = isRunnerEvent,
        updatedPlayResultType = updatedPlayResultType,
        updatedDetail = updatedDetail,
        updatedMovements = updatedMovements,
        updatedRunsScored = updatedRunsScored,
        updatedIsEarnedRun = updatedIsEarnedRun
    )
    val updatedIsPitchCounted = when {
        updatedDetail == "申告敬遠" -> false
        record.playResultDetail == "申告敬遠" && updatedDetail != "申告敬遠" -> true
        else -> record.isPitchCounted
    }
    return record.copy(
        eventType = updatedEventType,
        pitchResult = updatedPitchResult,
        pitchSubType = updatedPitchSubType,
        isPitchCounted = updatedIsPitchCounted,
        playResultType = updatedPlayResultType,
        playResultDetail = updatedDetail,
        playSequence = newSequence,
        fielderInvolved = newFielder,
        errorFielder = newErrorFielder,
        secondaryErrorFielder = newSecondaryErrorFielder,
        battedBallType = battedBallType,
        hitLocation = hitLocation,
        isEarnedRun = updatedIsEarnedRun,
        runnerMovements = updatedMovements,
        runnerStatusAfter = updatedRunnerStatusAfter,
        outsRecorded = updatedOutsRecorded,
        runsScored = updatedRunsScored,
        rbi = updatedRbi,
        memo = memo.trim(),
        isPending = isPending
    )
}

/**
 * 投手交代（スタメン内守備交換／ベンチリリーフ）の GameSubstitution リストを生成する純関数。
 */
internal fun buildPitcherSubstitutions(
    gameId: Long,
    inning: Int,
    isTop: Boolean,
    defenseTeamId: Long,
    currentPitcherLineup: GameLineup?,
    candidatePlayerId: Long,
    candidateLineup: GameLineup?,
    nextId: () -> Long
): List<GameSubstitution> {
    val isFieldSwap = candidateLineup != null && candidateLineup.battingOrder > 0
    return buildList {
        add(
            GameSubstitution(
                id = nextId(),
                gameId = gameId,
                inning = inning,
                isTop = isTop,
                teamId = defenseTeamId,
                battingOrder = currentPitcherLineup?.battingOrder ?: 0,
                outPlayerId = currentPitcherLineup?.playerId ?: -1L,
                inPlayerId = if (isFieldSwap) currentPitcherLineup?.playerId ?: -1L else candidatePlayerId,
                type = if (isFieldSwap) "守備交代" else "投手交代",
                oldPosition = "ピッチャー",
                newPosition = if (isFieldSwap) candidateLineup.position else "ピッチャー"
            )
        )
        if (isFieldSwap) {
            add(
                GameSubstitution(
                    id = nextId(),
                    gameId = gameId,
                    inning = inning,
                    isTop = isTop,
                    teamId = defenseTeamId,
                    battingOrder = candidateLineup.battingOrder,
                    outPlayerId = candidatePlayerId,
                    inPlayerId = candidatePlayerId,
                    type = "守備交代",
                    oldPosition = candidateLineup.position,
                    newPosition = "ピッチャー"
                )
            )
        }
    }
}

private val FIELDER_NUM_REGEX = Regex("""\d+""")

/**
 * 守備経路文字列（例: "1・4-3", "6.2.5.1.4-5", "3-10", "-6", "3-1A"）から野手番号(1..maxFielders)を安全に抽出する。
 */
internal fun extractFielderNumbers(sequence: String?, maxFielders: Int = 10): List<Int> {
    if (sequence.isNullOrBlank()) return emptyList()
    return FIELDER_NUM_REGEX.findAll(sequence)
        .mapNotNull { it.value.toIntOrNull() }
        .filter { it in 1..maxFielders }
        .toList()
}

/**
 * 挟殺プレーの野手リストを「途中ドット(.)区切り＋最後のみハイフン(-)」へ整形し、末尾に T.O または E を付与する。
 * 例: ([6, 2, 5, 1, 4, 5], false) -> "6.2.5.1.4-5 T.O"
 * 例: ([6, 2, 5, 1, 4, 5], true)  -> "6.2.5.1.4-5E"
 */
internal fun formatRundownSequence(
    fielders: List<Int>,
    isErrorSafe: Boolean,
    symbols: ScorebookSymbols = ScorebookConfig.symbols,
    maxFielders: Int = 10
): String {
    val cleaned = fielders.filter { it in 1..maxFielders }
    if (cleaned.isEmpty()) {
        return if (isErrorSafe) symbols.error else symbols.touchOut
    }
    val base = if (cleaned.size == 1) {
        "${cleaned.first()}"
    } else {
        cleaned.dropLast(1).joinToString(".") + "-" + cleaned.last()
    }
    return if (isErrorSafe) "$base${symbols.error}" else "$base ${symbols.touchOut}"
}

/**
 * オーバーラン死の略記（先頭ハイフン記法: "-6 T.O"）を生成する。
 */
internal fun formatOverrunOutSequence(
    fielder: Int?,
    symbols: ScorebookSymbols = ScorebookConfig.symbols,
    maxFielders: Int = 10
): String {
    return if (fielder in 1..maxFielders) "-$fielder ${symbols.touchOut}" else symbols.touchOut
}

/**
 * 走者アウト時の進塁事由文字列（T.O / F.O）を整形する。
 */
internal fun formatRunnerOutCause(
    sequence: String?,
    isForceOut: Boolean,
    symbols: ScorebookSymbols = ScorebookConfig.symbols
): String {
    val outSym = if (isForceOut) symbols.forceOut else symbols.touchOut
    val seq = sequence?.trim().orEmpty()
    if (seq.isEmpty()) return outSym
    if (seq.endsWith(symbols.forceOut) || seq.endsWith(symbols.touchOut)) return seq
    return "$seq $outSym"
}

/**
 * 走塁イベントの進塁・アウト事由コードを解決する。
 */
internal fun resolveRunnerEventCauseCode(
    eventName: String,
    errorFielder: Int?,
    playSequence: String?,
    isOut: Boolean,
    isForceOut: Boolean = false,
    symbols: ScorebookSymbols = ScorebookConfig.symbols,
    secondaryErrorFielder: Int? = null
): String {
    if (isOut) {
        val seq = playSequence?.trim().orEmpty()
        return when (eventName) {
            "盗塁死" -> if (seq.isNotEmpty()) "${symbols.caughtStealing} $seq" else symbols.caughtStealing
            "牽制死" -> if (seq.isNotEmpty()) "${symbols.pickoff}$seq ${symbols.touchOut}" else "${symbols.pickoff} ${symbols.touchOut}"
            "離塁アウト" -> if (seq.isNotEmpty()) "AP $seq" else "AP"
            "守備妨害" -> if (seq.isNotEmpty()) "${symbols.illegalPlay}-$seq" else symbols.illegalPlay
            "オーバーラン死" -> when {
                seq.isEmpty() -> symbols.touchOut
                seq.endsWith(symbols.touchOut) -> seq
                seq.startsWith("-") -> "$seq ${symbols.touchOut}"
                else -> formatOverrunOutSequence(seq.toIntOrNull() ?: extractFielderNumbers(seq).firstOrNull(), symbols)
            }
            "挟殺", "挟殺死" -> when {
                seq.isEmpty() -> symbols.touchOut
                seq.endsWith(symbols.touchOut) -> seq
                seq.contains(".") || seq.contains("-") -> "$seq ${symbols.touchOut}"
                else -> formatRundownSequence(extractFielderNumbers(seq), isErrorSafe = false, symbols = symbols)
            }
            else -> formatRunnerOutCause(seq, isForceOut = isForceOut, symbols = symbols)
        }
    }
    return when (eventName) {
        "盗塁", "重盗" -> symbols.stolenBase
        "ディレードスチール" -> symbols.doubleSteal
        "盗塁+送球エラー" -> {
            val base = if (errorFielder != null) "${symbols.stolenBase}+${symbols.error}$errorFielder" else "${symbols.stolenBase}+${symbols.error}"
            if (secondaryErrorFielder != null) "$base+${symbols.error}$secondaryErrorFielder" else base
        }
        "けん制悪送球" -> {
            val dest = playSequence?.trim().orEmpty()
            val errPart = if (errorFielder != null) "${symbols.pickoff}${errorFielder}${symbols.error}" else "${symbols.pickoff}${symbols.error}"
            val withDest = if (dest.isNotEmpty() && dest.toIntOrNull() != errorFielder) "$errPart-$dest" else errPart
            if (secondaryErrorFielder != null) "$withDest+${symbols.error}$secondaryErrorFielder" else withDest
        }
        "挟殺", "挟殺エラー" -> {
            val seq = playSequence?.trim().orEmpty()
            when {
                seq.isEmpty() -> if (errorFielder != null) "$errorFielder${symbols.error}" else symbols.error
                seq.endsWith(symbols.error) -> seq
                seq.contains(".") || seq.contains("-") -> "$seq${symbols.error}"
                else -> formatRundownSequence(extractFielderNumbers(seq), isErrorSafe = true, symbols = symbols)
            }
        }
        "送球エラー進塁" -> {
            val base = if (errorFielder != null) "${symbols.error}$errorFielder" else symbols.error
            if (secondaryErrorFielder != null) "$base+${symbols.error}$secondaryErrorFielder" else base
        }
        "暴投" -> symbols.wildPitch
        "捕逸" -> symbols.passedBall
        "ボーク" -> symbols.balk
        "ボールデッド" -> symbols.ballDead
        "走塁妨害" -> {
            val fielder = errorFielder ?: playSequence?.trim()?.toIntOrNull()
            if (fielder != null) "${fielder}${symbols.obstruction}" else symbols.obstruction
        }
        "送球間進塁" -> "進"
        else -> "進"
    }
}

private val VALID_BASE_COVER_SUFFIXES = setOf("A", "B", "C", "H")

/**
 * 送球経路の野手番号リストに「はじき（・）」境界とベースカバー記号（A/B/C/H）を付与して文字列化する。
 * 例: ([1, 4, 3], setOf(0), null) -> "1・4-3"
 */
internal fun formatPlaySequenceWithDeflections(
    selectedFielders: List<Int>,
    deflectedBoundaryIndices: Set<Int> = emptySet(),
    baseCoverSuffix: String? = null,
    maxFielders: Int = 10
): String? {
    val keptIndices = selectedFielders.indices.filter { selectedFielders[it] in 1..maxFielders }
    if (keptIndices.isEmpty()) return null
    val baseRoute = buildString {
        keptIndices.forEachIndexed { newIdx, origIdx ->
            if (newIdx > 0) {
                val prevOrigIdx = keptIndices[newIdx - 1]
                val hasDeflectionBetween = (prevOrigIdx until origIdx).any { it in deflectedBoundaryIndices }
                append(if (hasDeflectionBetween) "・" else "-")
            }
            append(selectedFielders[origIdx])
        }
    }
    val suffix = baseCoverSuffix?.trim()?.uppercase()?.takeIf { it in VALID_BASE_COVER_SUFFIXES }
    return if (suffix != null) "$baseRoute$suffix" else baseRoute
}

/**
 * 送球経路の野手番号リストに任意のベースカバー記号（A=1塁, B=2塁, C=3塁, H=本塁）を付与して文字列化する。
 * 例: ([3], "A") -> "3A", ([3, 1], "A") -> "3-1A", ([2, 1], "H") -> "2-1H"
 */
internal fun formatPlaySequenceWithBaseCover(
    selectedFielders: List<Int>,
    baseCoverSuffix: String?
): String? = formatPlaySequenceWithDeflections(selectedFielders, emptySet(), baseCoverSuffix)

private val DEAD_BALL_OR_STOP_PLAY_DETAILS = setOf(
    "本塁打",
    "エンタイトル二塁打",
    "死球",
    "敬遠",
    "申告敬遠",
    "打撃妨害",
    "見逃し三振",
    "空振り三振",
    "三振",
    "スリーバント失敗",
    "反則打球",
    "守備妨害"
)

/**
 * 打撃結果・走塁イベント確定後に「続けて走塁・エラー入力」が可能か判定する。
 * ボールデッド／プレイ停止系では不可とし、確定後のアウト数が3未満かつ塁上に1人以上走者が残る場合に true。
 */
internal fun shouldAllowFollowUpRunnerEvent(
    outsBefore: Int,
    batterDest: Int?,
    hasRunner1: Boolean,
    runner1Dest: Int?,
    hasRunner2: Boolean,
    runner2Dest: Int?,
    hasRunner3: Boolean,
    runner3Dest: Int?,
    playDetail: String? = null
): Boolean {
    if (playDetail != null && playDetail in DEAD_BALL_OR_STOP_PLAY_DETAILS) return false
    var outsAfter = outsBefore
    var runnersRemaining = 0

    if (batterDest != null) {
        if (batterDest == 0) outsAfter++
        else if (batterDest in 1..3) runnersRemaining++
    }
    if (hasRunner1) {
        val d = runner1Dest ?: 1
        if (d == 0) outsAfter++
        else if (d in 1..3) runnersRemaining++
    }
    if (hasRunner2) {
        val d = runner2Dest ?: 2
        if (d == 0) outsAfter++
        else if (d in 1..3) runnersRemaining++
    }
    if (hasRunner3) {
        val d = runner3Dest ?: 3
        if (d == 0) outsAfter++
        else if (d in 1..3) runnersRemaining++
    }
    return outsAfter < 3 && runnersRemaining > 0
}

/**
 * 打撃結果記録時の自責点フラグ（isEarnedRun）を解決する。
 * PlayClassification.resolveAtBatIsEarnedRun に委譲する。
 */
internal fun resolvePlayResultIsEarnedRun(
    normalizedType: String,
    input: PlayResultInput,
    movements: List<RunnerMovement>
): Boolean = PlayClassification.resolveAtBatIsEarnedRun(
    playResultType = normalizedType,
    playResultDetail = input.detail,
    memo = input.memo,
    movementCauses = movements.map { it.cause },
    defaultValue = input.isEarnedRun
)
