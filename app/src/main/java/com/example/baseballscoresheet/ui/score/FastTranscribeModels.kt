package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.GameSubstitution
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.RunnerMovement

/**
 * 高速転記モードの打球方向（任意・先押し）。
 * 内野: 1投〜6遊、外野・間: 7左 / 7・8 / 8中 / 8・9 / 9右
 */
enum class FastTranscribeDirection(
    val code: String,
    val label: String,
    val fielders: List<Int>,
    val isInfield: Boolean,
    val isGap: Boolean = false
) {
    P("1", "1投", listOf(1), isInfield = true),
    C("2", "2捕", listOf(2), isInfield = true),
    B1("3", "3一", listOf(3), isInfield = true),
    B2("4", "4二", listOf(4), isInfield = true),
    B3("5", "5三", listOf(5), isInfield = true),
    SS("6", "6遊", listOf(6), isInfield = true),
    LF("7", "7左", listOf(7), isInfield = false),
    LC("7・8", "7・8", listOf(7, 8), isInfield = false, isGap = true),
    CF("8", "8中", listOf(8), isInfield = false),
    CF_SHALLOW("10", "10中セ", listOf(10), isInfield = false),
    RC("8・9", "8・9", listOf(8, 9), isInfield = false, isGap = true),
    RF("9", "9右", listOf(9), isInfield = false);

    val primaryFielder: Int
        get() = fielders.first()

    companion object {
        val infieldOptions: List<FastTranscribeDirection> = entries.filter { it.isInfield }
        val outfieldOptions: List<FastTranscribeDirection> = entries.filter { !it.isInfield && it != CF_SHALLOW }

        fun outfieldOptionsFor(includeTenthFielder: Boolean): List<FastTranscribeDirection> =
            if (includeTenthFielder) entries.filter { !it.isInfield } else outfieldOptions
    }
}

/**
 * 高速転記モードの打席結果ボタン種別。
 */
enum class FastTranscribeAtBatKind(
    val label: String,
    val detail: String,
    val isPrimary: Boolean
) {
    // 上段（定番固定）
    SINGLE("単打", "単打", isPrimary = true),
    DOUBLE("二塁打", "二塁打", isPrimary = true),
    TRIPLE("三塁打", "三塁打", isPrimary = true),
    HOME_RUN("本塁打", "本塁打", isPrimary = true),
    GROUND_OUT("ゴロ", "ゴロ", isPrimary = true),
    FLY_OUT("フライ", "フライ", isPrimary = true),
    LINE_OUT("ライナー", "ライナー", isPrimary = true),
    STRIKEOUT("三振", "空振り三振", isPrimary = true),
    WALK("四球", "四球", isPrimary = true),
    HBP("死球", "死球", isPrimary = true),
    ERROR("エラー", "エラー", isPrimary = true),

    // 下段（状況別）
    DOUBLE_PLAY("併殺打(DP)", "併殺打", isPrimary = false),
    TRIPLE_PLAY("三重殺(TP)", "三重殺", isPrimary = false),
    SAC_HIT("犠打(SH)", "犠打", isPrimary = false),
    SAC_FLY("犠飛(SF)", "犠飛", isPrimary = false),
    FIELDERS_CHOICE("野選(FC)", "野選", isPrimary = false),
    DROPPED_THIRD_STRIKE("振り逃げ", "振り逃げ(セーフ)", isPrimary = false),
    INTENTIONAL_WALK("申告敬遠", "申告敬遠", isPrimary = false),
    INTERFERENCE("打撃妨害", "打撃妨害", isPrimary = false);

    companion object {
        val primaryOptions: List<FastTranscribeAtBatKind> = entries.filter { it.isPrimary }
    }
}

/**
 * 高速転記モードの打席中走塁イベント種別（打順を進めない）。
 */
enum class FastTranscribeRunnerEventKind(
    val label: String,
    val eventName: String,
    val causeCode: String,
    val isOut: Boolean
) {
    STEAL("盗塁(S)", "盗塁", "S", isOut = false),
    DOUBLE_STEAL("ダブルスチール", "重盗", "DS", isOut = false),
    CAUGHT_STEALING("盗塁死(CS)", "盗塁死", "CS", isOut = true),
    WILD_PITCH("暴投(WP)", "暴投", "WP", isOut = false),
    PASSED_BALL("捕逸(PB)", "捕逸", "PB", isOut = false),
    BALK("ボーク", "ボーク", "BK", isOut = false),
    PICKOFF_OUT("牽制死", "牽制死", "ケ", isOut = true)
}

/**
 * 打球確定直後の例外進塁ワンタップ補正種別。
 */
enum class FastTranscribeAdvanceAdjustKind(
    val label: String
) {
    RUNNER_SCORE("走者生還(+1点)"),
    EXTRA_BASE("送球間+1塁"),
    ERROR_EXTRA_BASE("送球E進塁(+1)"),
    HOME_TAG_OUT("本塁タッチアウト"),
    SECOND_TAG_OUT("2塁アウト"),
    THIRD_TAG_OUT("3塁アウト")
}

/**
 * 高速転記モードのタイブレーク配置プリセット。
 */
enum class FastTranscribeTieBreakerMode(
    val label: String,
    val outs: Int,
    val runnerBases: List<Int>
) {
    NO_OUT_12("無死1・2塁", outs = 0, runnerBases = listOf(1, 2)),
    ONE_OUT_123("1死満塁", outs = 1, runnerBases = listOf(1, 2, 3))
}

/**
 * 投球数のあとから補完モード。
 */
enum class FastTranscribePitchSupplementMode(val label: String) {
    OMIT("省略"),
    BY_INNING("イニング別合計"),
    GAME_TOTAL("試合合計のみ")
}

/**
 * 方向＋打席結果から自動補完された守備・表記情報。
 */
data class FastTranscribeFieldingResolution(
    val selectedFielders: List<Int> = emptyList(),
    val playSequence: String? = null,
    val errorFielder: Int? = null,
    val battedBallType: String? = null,
    val hitLocation: String? = null,
    val memo: String = ""
)

/**
 * 交代挿入の種別。
 */
enum class FastTranscribeSubstitutionType(val label: String) {
    PITCHER("投手交代"),
    PINCH_HITTER("代打"),
    PINCH_RUNNER("代走"),
    DEFENSE("守備交代")
}

/**
 * 交代挿入の適用結果。
 */
data class FastTranscribeSubstitutionResult(
    val updatedLineups: List<GameLineup>,
    val substitution: GameSubstitution,
    val record: PitchRecord
)

/**
 * 高速転記モードの1操作分のUndo情報。
 */
data class FastTranscribeUndoEntry(
    val insertedRecords: List<PitchRecord> = emptyList(),
    val previousRecord: PitchRecord? = null,
    val updatedRecord: PitchRecord? = null,
    val lineupsBefore: List<GameLineup>? = null,
    val lineupsAfter: List<GameLineup>? = null,
    val addedSubstitution: GameSubstitution? = null,
    val normalizedBefore: List<PitchRecord> = emptyList()
)

/**
 * 高速転記画面のイニング×打順セル表示用サマリ。
 */
data class FastTranscribeGridCell(
    val inning: Int,
    val battingOrder: Int,
    val records: List<PitchRecord>,
    val label: String,
    val isHit: Boolean,
    val isWalkOrSac: Boolean,
    val isOut: Boolean
)
