package com.example.baseballscoresheet.data

/**
 * 試合記録（PitchRecord）のプレー分類・基本集計ロジックの単一定義。
 * GameStateReducer / ScoreStatsUtils / StatsCalculator の3者で共通利用し、集計結果の一致を保証する。
 */
object PlayClassification {

    val HIT_DETAILS: Set<String> = setOf(
        "単打",
        "二塁打",
        "エンタイトル二塁打",
        "三塁打",
        "本塁打",
        "ランニング本塁打"
    )

    val WALK_DETAILS: Set<String> = setOf(
        "四球",
        "敬遠",
        "申告敬遠"
    )

    val HBP_DETAILS: Set<String> = setOf(
        "死球"
    )

    val WALK_AND_HBP_DETAILS: Set<String> = WALK_DETAILS + HBP_DETAILS

    val STRIKEOUT_DETAILS: Set<String> = setOf(
        "空振り三振",
        "見逃し三振",
        "三振",
        "スリーバント失敗",
        "振り逃げ(アウト)",
        "振り逃げ(セーフ)",
        "振り逃げ"
    )

    val STRIKEOUT_OUT_DETAILS: Set<String> = setOf(
        "空振り三振",
        "見逃し三振",
        "三振",
        "スリーバント失敗",
        "振り逃げ(アウト)"
    )

    val INTERFERENCE_DETAILS: Set<String> = setOf(
        "打撃妨害",
        "走塁妨害"
    )

    val SAC_HIT_DETAILS: Set<String> = setOf(
        "犠打",
        "送りバント"
    )

    val SAC_FLY_DETAILS: Set<String> = setOf(
        "犠飛"
    )

    val SACRIFICE_DETAILS: Set<String> = SAC_HIT_DETAILS + SAC_FLY_DETAILS

    val STEAL_EVENT_DETAILS: Set<String> = setOf(
        "盗塁",
        "ディレードスチール",
        "重盗",
        "盗塁+送球エラー"
    )

    val NON_PINCH_HITTER_SUB_DETAILS: Set<String> = setOf(
        "投手交代",
        "守備交代",
        "守備変更",
        "代走"
    )

    val RUNNER_ERROR_EVENT_DETAILS: Set<String> = setOf(
        "けん制悪送球",
        "盗塁+送球エラー",
        "送球エラー進塁",
        "挟殺エラー"
    )

    val RUNNER_UNEARNED_ADVANCE_DETAILS: Set<String> = RUNNER_ERROR_EVENT_DETAILS + "捕逸"

    private val NON_AT_BAT_PITCH_RESULTS: Set<String> = setOf(
        "走塁イベント",
        "選手交代",
        "チェンジ",
        "牽制"
    )

    private val NON_COUNTED_PITCH_RESULTS: Set<String> = setOf(
        "選手交代",
        "チェンジ",
        "牽制"
    )

    private val STRIKE_PITCH_RESULTS: Set<String> = setOf(
        "ストライク",
        "ファウル",
        "インプレイ"
    )

    /**
     * 投球結果がストライク（見逃し/空振り/ファウル/インプレイ）に該当するか判定する。
     */
    fun isStrikePitchResult(record: PitchRecord): Boolean =
        record.pitchResult in STRIKE_PITCH_RESULTS ||
            (record.eventType == PitchRecord.EVENT_RUNNER && record.playResultDetail == "ファウル落球エラー")

    /**
     * 初球ストライク率の分母となる「有効な1球目」かどうかを判定する。
     * EVENT_RUNNER は「ファウル落球エラー」を除き除外する。
     */
    fun isEligibleFirstPitch(record: PitchRecord): Boolean {
        if (!isCountedPitch(record) || record.pitchNumberInAtBat != 1) return false
        val isRunnerEvent = record.eventType == PitchRecord.EVENT_RUNNER || record.pitchResult == "走塁イベント"
        return !isRunnerEvent || record.playResultDetail == "ファウル落球エラー"
    }

    /**
     * このレコードが1打席（PA）の完了を表すかどうかを判定する。
     * 走塁イベント・選手交代・チェンジ・牽制は常に false。
     */
    fun isPlateAppearance(record: PitchRecord): Boolean {
        if (record.eventType == PitchRecord.EVENT_RUNNER ||
            record.eventType == PitchRecord.EVENT_SUBSTITUTION ||
            record.eventType == PitchRecord.EVENT_INNING_CHANGE ||
            record.pitchResult in NON_AT_BAT_PITCH_RESULTS
        ) return false
        return !record.playResultType.isNullOrBlank() || record.playResultDetail in STRIKEOUT_DETAILS
    }

    /** 選手交代・チェンジ・牽制などの非打席結果かどうか（単一ソース）。 */
    fun isNonAtBatPitchResult(pitchResult: String): Boolean =
        pitchResult in NON_AT_BAT_PITCH_RESULTS

    /**
     * このレコードが投手の投球数にカウントされるかどうかを判定する。
     * 申告敬遠・牽制・選手交代・チェンジ・isPitchCounted=false は除外する。
     */
    fun isCountedPitch(record: PitchRecord): Boolean {
        if (!record.isPitchCounted) return false
        if (record.eventType == PitchRecord.EVENT_INNING_CHANGE ||
            record.eventType == PitchRecord.EVENT_SUBSTITUTION ||
            record.pitchResult in NON_COUNTED_PITCH_RESULTS ||
            record.playResultDetail == "申告敬遠"
        ) return false
        if (record.eventType == PitchRecord.EVENT_RUNNER || record.pitchResult == "走塁イベント") {
            return record.pitchNumberInAtBat > 0
        }
        return true
    }

    /**
     * レコードの実効的な playResultType を返す（旧データの誤分類バグを救済）。
     * GameStateReducer / StatsCalculator / ScoreSheetModelBuilder で共通利用する単一ソース。
     */
    fun effectivePlayResultType(record: PitchRecord): String? {
        val detail = record.playResultDetail
        if (detail != null) {
            when (detail) {
                in HIT_DETAILS -> return "安打"
                in WALK_AND_HBP_DETAILS -> return "四死球"
                "エラー", "ファウル落球エラー" -> return "エラー"
                "野選" -> return "野選"
                "振り逃げ(セーフ)", "振り逃げ" -> return "その他"
                in INTERFERENCE_DETAILS -> return "その他"
                in SACRIFICE_DETAILS -> return "アウト"
                in STRIKEOUT_DETAILS -> return "アウト"
            }
        }
        return record.playResultType
    }

    /**
     * メタデータ（playResultType / playResultDetail）が欠落した EVENT_PITCH の4球目ボール／3球目ストライクを推定する。
     */
    fun inferCountFinishDetail(record: PitchRecord, ballsBefore: Int, strikesBefore: Int): String? {
        if (record.isOverCountContinue) return null
        val isPitchLike = record.eventType == PitchRecord.EVENT_PITCH ||
            (record.eventType == null && record.pitchResult !in NON_AT_BAT_PITCH_RESULTS && record.pitchResult != "インプレイ")
        if (!isPitchLike) return null
        if (!record.playResultDetail.isNullOrBlank() || !record.playResultType.isNullOrBlank()) return null
        return when {
            record.pitchResult == "ボール" && ballsBefore >= 3 -> "四球"
            record.pitchResult == "ストライク" && strikesBefore >= 2 -> "空振り三振"
            else -> null
        }
    }

    const val PITCH_SUPPLEMENT_DETAIL = "投球数補完"

    fun isPitchSupplementRecord(record: PitchRecord): Boolean =
        record.playResultDetail == PITCH_SUPPLEMENT_DETAIL

    /**
     * このプレーで記録されたアウト数を算出する。
     * 優先順位: outsRecorded（明示値） > runnerMovements のアウト数 > playResultDetail / playResultType からの推定。
     */
    fun computeOutsRecorded(record: PitchRecord): Int {
        record.outsRecorded?.let { return it.coerceAtLeast(0) }
        if (record.runnerMovements.isNotEmpty()) {
            return record.runnerMovements.count { it.isOut }
        }
        return when {
            record.playResultDetail == "三重殺" -> 3
            record.playResultDetail == "併殺打" -> 2
            record.playResultType == "アウト" ||
                record.playResultDetail in STRIKEOUT_OUT_DETAILS ||
                record.playResultDetail in SACRIFICE_DETAILS -> 1
            else -> 0
        }
    }

    /**
     * このプレーで投手に暴投（WP）を計上すべきかどうかを判定する。
     * 単独「暴投」に加え、四球・三振時の同時暴投（暴投進塁タグ）および暴投由来の振り逃げも対象とする。
     */
    fun isWildPitchRecord(record: PitchRecord): Boolean {
        val detail = record.playResultDetail
        if (detail == "暴投") return true
        val memo = record.memo
        if (memo.contains("暴投進塁")) return true
        if (record.runnerMovements.any { it.cause.contains("WP") }) return true
        if (detail in setOf("振り逃げ(セーフ)", "振り逃げ(アウト)", "振り逃げ") &&
            (memo.contains("暴投") || memo.contains("WP"))
        ) {
            return true
        }
        return false
    }

    /**
     * このプレーで捕逸（PB）を計上すべきかどうかを判定する。
     */
    fun isPassedBallRecord(record: PitchRecord): Boolean {
        if (record.playResultDetail == "捕逸") return true
        if (record.memo.contains("捕逸進塁")) return true
        return record.runnerMovements.any { it.cause.contains("PB") }
    }

    /**
     * タイブレークで自動配置された走者のムーブメントかどうか。
     */
    fun isTieBreakerRunnerMovement(movement: RunnerMovement): Boolean =
        movement.isTieBreakerRunner || movement.cause == "TB"

    /**
     * タイブレーク走者配置イベントレコードかどうか。
     */
    fun isTieBreakerRecord(record: PitchRecord): Boolean =
        record.playResultDetail == "タイブレーク配置" ||
            record.runnerMovements.any { isTieBreakerRunnerMovement(it) }

    /**
     * このプレーで投手に計上される自責点数を算出する。
     */
    fun computeEarnedRuns(
        record: PitchRecord,
        unearnedRunnerIds: Set<Long> = emptySet()
    ): Int {
        if (record.runsScored <= 0 || !record.isEarnedRun) return 0
        if (effectivePlayResultType(record) == "エラー" || record.playResultDetail == "エラー") return 0
        return if (record.runnerMovements.isNotEmpty()) {
            record.runnerMovements.count { mv ->
                !mv.isOut && mv.toBase == 4 && !mv.scoredByError && mv.playerId !in unearnedRunnerIds
            }.coerceAtMost(record.runsScored)
        } else {
            if (record.batterId in unearnedRunnerIds) 0 else record.runsScored
        }
    }

    /**
     * 振り逃げ（セーフ出塁）かどうかを判定する。
     */
    fun isDroppedThirdStrikeSafe(record: PitchRecord): Boolean =
        isDroppedThirdStrikeDetail(record.playResultDetail)

    fun isDroppedThirdStrikeDetail(detail: String?): Boolean =
        detail == "振り逃げ(セーフ)" || detail == "振り逃げ"

    /**
     * 振り逃げ（セーフ出塁）時の自責点フラグを単一ソースで解決する。
     * 捕逸（PB）由来は false、暴投（WP）由来は true、その他は defaultValue を返す。
     */
    fun resolveDroppedThirdStrikeIsEarnedRun(
        playResultDetail: String?,
        memo: String = "",
        movementCauses: Iterable<String> = emptyList(),
        defaultValue: Boolean = false
    ): Boolean {
        if (!isDroppedThirdStrikeDetail(playResultDetail)) return defaultValue
        val isPassedBall = memo.contains("捕逸") ||
            memo.contains("パスボール") ||
            memo.contains("PB", ignoreCase = true) ||
            movementCauses.any { it.contains("PB", ignoreCase = true) }
        if (isPassedBall) return false
        val isWildPitch = memo.contains("暴投") ||
            memo.contains("WP", ignoreCase = true) ||
            movementCauses.any { it.contains("WP", ignoreCase = true) }
        if (isWildPitch) return true
        return defaultValue
    }

    /**
     * 打席結果記録時の自責点フラグ（isEarnedRun）を単一ソースで解決する。
     * エラー・打撃妨害は false、振り逃げ(セーフ)は捕逸=false / 暴投=true / その他=defaultValue。
     */
    fun resolveAtBatIsEarnedRun(
        playResultType: String?,
        playResultDetail: String?,
        memo: String = "",
        movementCauses: Iterable<String> = emptyList(),
        defaultValue: Boolean = true
    ): Boolean {
        if (playResultType == "エラー" || playResultDetail == "打撃妨害") return false
        if (isDroppedThirdStrikeDetail(playResultDetail)) {
            return resolveDroppedThirdStrikeIsEarnedRun(
                playResultDetail = playResultDetail,
                memo = memo,
                movementCauses = movementCauses,
                defaultValue = defaultValue
            )
        }
        return defaultValue
    }

    /**
     * 打点（RBI）対象外となるプレー種別・詳細かどうかを判定する。
     * SCOREBOOK_NOTATION.md 準拠（走塁イベント・エラー・併殺打・三重殺・三振/振り逃げ・守備妨害・反則打球）。
     */
    fun isNonRbiPlay(
        isRunnerEvent: Boolean,
        playResultType: String?,
        playResultDetail: String?
    ): Boolean {
        if (isRunnerEvent) return true
        val effType = if (playResultDetail == "エラー" || playResultDetail == "ファウル落球エラー") "エラー" else playResultType
        if (effType == "エラー") return true
        if (playResultDetail in STRIKEOUT_DETAILS || isDroppedThirdStrikeDetail(playResultDetail)) return true
        return playResultDetail in NON_RBI_DETAILS
    }

    /**
     * 標準打点（RBI）を算出する。
     * 振り逃げ（三振系）およびエラー・併殺打・三重殺・守備妨害・反則打球・走塁イベントは 0。
     */
    fun computeStandardRbi(
        isRunnerEvent: Boolean,
        playResultType: String?,
        playResultDetail: String?,
        runsScored: Int
    ): Int {
        if (runsScored <= 0) return 0
        return if (isNonRbiPlay(isRunnerEvent, playResultType, playResultDetail)) 0 else runsScored
    }

    val NON_RBI_DETAILS: Set<String> = setOf("併殺打", "三重殺", "守備妨害", "反則打球", "打撃妨害")

    /**
     * 安打として計上すべき打席結果かどうか。
     * 旧データで playResultType="安打" に誤分類された四死球・エラー・野選・妨害・犠打飛・三振を除外する。
     */
    fun isHit(record: PitchRecord): Boolean {
        if (!isPlateAppearance(record)) return false
        val detail = record.playResultDetail
        if (detail in HIT_DETAILS) return true
        val effType = effectivePlayResultType(record)
        val isNonHitType = effType == "エラー" || effType == "野選"
        val isNonHitDetail = detail in WALK_AND_HBP_DETAILS || detail in INTERFERENCE_DETAILS
        val isOtherNonHit = detail in SACRIFICE_DETAILS || detail in STRIKEOUT_DETAILS
        if (isNonHitType || isNonHitDetail || isOtherNonHit) return false
        return effType == "安打"
    }

    fun isWalk(record: PitchRecord): Boolean = record.playResultDetail in WALK_DETAILS

    fun isHbp(record: PitchRecord): Boolean = record.playResultDetail in HBP_DETAILS

    /**
     * normalizeHalfInningAfterEditWithImpact で3アウト後に無効化された後続レコードかどうかを判定する。
     */
    fun isNeutralizedAfterThirdOut(record: PitchRecord): Boolean =
        record.eventType != PitchRecord.EVENT_INNING_CHANGE &&
            record.eventType != PitchRecord.EVENT_SUBSTITUTION &&
            record.outsBefore >= 3 &&
            record.outsRecorded == 0 &&
            record.playResultType == null &&
            record.playResultDetail == null &&
            record.runnerMovements.isEmpty()

    fun isWalkOrHbp(record: PitchRecord): Boolean = record.playResultDetail in WALK_AND_HBP_DETAILS

    fun isStrikeout(record: PitchRecord): Boolean = record.playResultDetail in STRIKEOUT_DETAILS

    fun isInterference(record: PitchRecord): Boolean = record.playResultDetail in INTERFERENCE_DETAILS

    fun isSacHit(record: PitchRecord): Boolean = record.playResultDetail in SAC_HIT_DETAILS

    fun isSacFly(record: PitchRecord): Boolean = record.playResultDetail in SAC_FLY_DETAILS

    fun isSacrifice(record: PitchRecord): Boolean = record.playResultDetail in SACRIFICE_DETAILS

    fun isStolenBaseMovement(record: PitchRecord, movement: RunnerMovement): Boolean {
        if (movement.isOut) return false
        return (record.playResultDetail in STEAL_EVENT_DETAILS &&
            movement.fromBase in 1..3 &&
            movement.toBase > movement.fromBase) ||
            movement.cause == "S" ||
            movement.cause.startsWith("S+") ||
            movement.cause == "DS"
    }

    /**
     * 試合形式に応じた有効野手番号の上限（通常: 1..9、Tボール/トスボール: 1..10［10=中セン］）。
     */
    fun maxFieldersFor(isTeeBall: Boolean = false, isTossBall: Boolean = false): Int =
        if (isTeeBall || isTossBall) 10 else 9

    fun validFielderRange(isTeeBall: Boolean = false, isTossBall: Boolean = false): IntRange =
        1..maxFieldersFor(isTeeBall, isTossBall)

    private val FIELDER_NUM_REGEX = Regex("\\d+")

    /**
     * プレー経路文字列（例: "6-4-3", "7・8", "1→2"）から有効な守備番号リストを抽出する。
     */
    fun parseFielderSequence(sequence: String?, maxFielders: Int = 10): List<Int> {
        if (sequence.isNullOrBlank()) return emptyList()
        return FIELDER_NUM_REGEX.findAll(sequence)
            .mapNotNull { it.value.toIntOrNull() }
            .filter { it in 1..maxFielders }
            .toList()
    }
}
