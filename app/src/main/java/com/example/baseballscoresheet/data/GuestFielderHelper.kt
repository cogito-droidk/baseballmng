package com.example.baseballscoresheet.data

/**
 * 助っ人守備（母・コーチ／守備専任・打席なし）（#127）の純粋ロジック。
 */
object GuestFielderHelper {

    val PRESET_LABELS: List<String> = listOf(
        "母（助っ人）",
        "コーチ（助っ人）",
        "父（助っ人）",
        "OB（助っ人）"
    )

    /** 攻撃打順（守備専任・控えを除く）を昇順で返す。 */
    fun activeBattingLineup(lineups: List<GameLineup>, teamId: Long): List<GameLineup> =
        lineups
            .filter { it.teamId == teamId && !it.isDefenseOnly && it.battingOrder > 0 }
            .sortedBy { it.battingOrder }

    /** 守備専任（助っ人）枠を返す。 */
    fun defenseOnlyEntries(lineups: List<GameLineup>, teamId: Long): List<GameLineup> =
        lineups.filter { it.teamId == teamId && it.isDefenseOnly }

    /** 次の打順インデックスを自然ループで返す（例: 7人打順なら 7 の次は 1）。 */
    fun nextBattingOrder(currentOrder: Int, lineups: List<GameLineup>, teamId: Long): Int {
        val orders = activeBattingLineup(lineups, teamId).map { it.battingOrder }.distinct().sorted()
        if (orders.isEmpty()) return 1
        val idx = orders.indexOf(currentOrder)
        return if (idx == -1 || idx + 1 >= orders.size) orders.first() else orders[idx + 1]
    }

    /**
     * スタメンが規定人数（通常9人／Tボール・トスボール10人）未満のとき、助っ人守備エントリを追加可能かどうか。
     */
    fun canAddGuestFielder(
        lineups: List<GameLineup>,
        teamId: Long,
        isTeeBall: Boolean = false,
        isTossBall: Boolean = false
    ): Boolean {
        val maxFielders = PlayClassification.maxFieldersFor(isTeeBall, isTossBall)
        val battingCount = activeBattingLineup(lineups, teamId).size
        return battingCount in 1 until maxFielders
    }

    /**
     * 試合中に既存メンバーを守備専任（打席なし）へ途中切替できるか判定する。
     * 履歴保護のため、すでに打席記録が存在する選手は切替不可。
     */
    fun canConvertToDefenseOnly(
        lineup: GameLineup,
        pitchRecords: List<PitchRecord>
    ): Boolean {
        if (lineup.isDefenseOnly) return false
        val hasAtBat = pitchRecords.any {
            it.gameId == lineup.gameId &&
                it.batterId == lineup.playerId &&
                it.eventType != PitchRecord.EVENT_SUBSTITUTION &&
                it.eventType != PitchRecord.EVENT_INNING_CHANGE &&
                it.eventType != PitchRecord.EVENT_RUNNER &&
                !PlayClassification.isNonAtBatPitchResult(it.pitchResult) &&
                !PlayClassification.isPitchSupplementRecord(it)
        }
        return !hasAtBat
    }

    /**
     * 指定エントリを守備専任へ変換する（battingOrder = 0）。
     */
    fun convertToDefenseOnly(
        lineup: GameLineup,
        guestLabel: String = ""
    ): GameLineup = lineup.copy(
        battingOrder = 0,
        isDefenseOnly = true,
        guestDisplayName = guestLabel.ifBlank { lineup.guestDisplayName }
    )

    /** 個人成績・打撃レーダーの集計対象から助っ人枠を除外する。 */
    fun isExcludedFromBattingStats(lineup: GameLineup?): Boolean = lineup?.isDefenseOnly == true
}
