package com.example.baseballscoresheet.ui.score

import android.content.Context
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import kotlin.math.roundToInt

data class InningPitchCount(
    val inning: Int,
    val isTop: Boolean,
    val pitches: Int,
    val strikes: Int,
    val balls: Int,
    val walksOrHbp: Int
) {
    val inningLabel: String
        get() = "${inning}回${if (isTop) "表" else "裏"}"

    val strikeRatePercent: Int?
        get() = if (pitches > 0) ((strikes * 100.0) / pitches).roundToInt() else null
}

data class PitcherConditionSnapshot(
    val pitcherId: Long,
    val pitcherName: String,
    val totalPitches: Int,
    val totalStrikes: Int,
    val totalBalls: Int,
    val strikeRatePercent: Int?,
    val firstPitchCount: Int,
    val firstPitchStrikeCount: Int,
    val firstPitchStrikeRatePercent: Int?,
    val recentPitches: List<Boolean>, // 古い順 -> 新しい順 (true=Strike, false=Ball)
    val walks: Int,
    val hbp: Int,
    val hasConsecutiveWalks: Boolean,
    val byInning: List<InningPitchCount>
)

private val STRIKE_PITCH_RESULTS = setOf("ストライク", "ファウル", "インプレイ")

fun isStrikePitchResult(record: PitchRecord): Boolean =
    record.pitchResult in STRIKE_PITCH_RESULTS

/**
 * 既存投球履歴から指定投手のコンディション指標を算出する純粋関数。
 */
fun analyzePitcherCondition(
    records: List<PitchRecord>,
    pitcherId: Long,
    pitcherName: String
): PitcherConditionSnapshot {
    val pitcherRecords = records
        .asSequence()
        .filter { it.pitcherId == pitcherId }
        .sortedBy { it.id }
        .toList()

    val countedPitches = pitcherRecords.filter { PlayClassification.isCountedPitch(it) }
    val totalPitches = countedPitches.size
    val totalStrikes = countedPitches.count { isStrikePitchResult(it) }
    val totalBalls = totalPitches - totalStrikes
    val strikeRate = if (totalPitches > 0) ((totalStrikes * 100.0) / totalPitches).roundToInt() else null

    val firstPitches = countedPitches.filter { it.pitchNumberInAtBat == 1 }
    val firstPitchCount = firstPitches.size
    val firstPitchStrikes = firstPitches.count { isStrikePitchResult(it) }
    val firstPitchStrikeRate =
        if (firstPitchCount > 0) ((firstPitchStrikes * 100.0) / firstPitchCount).roundToInt() else null

    val recentPitches = countedPitches
        .takeLast(10)
        .map { isStrikePitchResult(it) }

    val walks = pitcherRecords.count { it.playResultDetail in PlayClassification.WALK_DETAILS }
    val hbp = pitcherRecords.count { it.playResultDetail in PlayClassification.HBP_DETAILS }
    val hasConsecutiveWalks = detectConsecutiveWalks(pitcherRecords)

    val byInning = pitcherRecords
        .filter {
            PlayClassification.isCountedPitch(it) ||
                it.playResultDetail in PlayClassification.WALK_AND_HBP_DETAILS
        }
        .groupBy { it.inning to it.isTop }
        .entries
        .sortedWith(compareBy({ it.key.first }, { if (it.key.second) 0 else 1 }))
        .map { (key, list) ->
            val counted = list.filter { PlayClassification.isCountedPitch(it) }
            val strikes = counted.count { isStrikePitchResult(it) }
            val walksOrHbp = list.count { it.playResultDetail in PlayClassification.WALK_AND_HBP_DETAILS }
            InningPitchCount(
                inning = key.first,
                isTop = key.second,
                pitches = counted.size,
                strikes = strikes,
                balls = counted.size - strikes,
                walksOrHbp = walksOrHbp
            )
        }

    return PitcherConditionSnapshot(
        pitcherId = pitcherId,
        pitcherName = pitcherName,
        totalPitches = totalPitches,
        totalStrikes = totalStrikes,
        totalBalls = totalBalls,
        strikeRatePercent = strikeRate,
        firstPitchCount = firstPitchCount,
        firstPitchStrikeCount = firstPitchStrikes,
        firstPitchStrikeRatePercent = firstPitchStrikeRate,
        recentPitches = recentPitches,
        walks = walks,
        hbp = hbp,
        hasConsecutiveWalks = hasConsecutiveWalks,
        byInning = byInning
    )
}

/**
 * 3アウト（攻守交代）確定時の1行サマリー文字列を生成する純粋関数。
 * 対象イニングで投球・四死球ともに0の場合は null を返す。
 */
fun formatInningChangeSummary(
    records: List<PitchRecord>,
    inning: Int,
    isTop: Boolean,
    pitcherId: Long,
    pitcherName: String
): String? {
    val inningRecords = records.filter { it.inning == inning && it.isTop == isTop && it.pitcherId == pitcherId }
    val counted = inningRecords.filter { PlayClassification.isCountedPitch(it) }
    val walks = inningRecords.count { it.playResultDetail in PlayClassification.WALK_DETAILS }
    val hbp = inningRecords.count { it.playResultDetail in PlayClassification.HBP_DETAILS }
    if (counted.isEmpty() && walks == 0 && hbp == 0) return null

    val strikes = counted.count { isStrikePitchResult(it) }
    val rateText = if (counted.isNotEmpty()) {
        "${((strikes * 100.0) / counted.size).roundToInt()}%"
    } else {
        "-"
    }
    val halfLabel = if (isTop) "表" else "裏"
    val walkLabel = if (hbp > 0) "四球 $walks / 死球 $hbp" else "四球 $walks"
    return "${inning}回$halfLabel $pitcherName: この回 ${counted.size}球 / S率 $rateText / $walkLabel"
}

private fun detectConsecutiveWalks(sortedPitcherRecords: List<PitchRecord>): Boolean {
    val atBatCompletions = sortedPitcherRecords.filter {
        PlayClassification.isPlateAppearance(it)
    }
    return atBatCompletions
        .zipWithNext()
        .any { (prev, next) ->
            prev.playResultDetail in PlayClassification.WALK_AND_HBP_DETAILS &&
                next.playResultDetail in PlayClassification.WALK_AND_HBP_DETAILS
        }
}

/**
 * 既存 JSON データモデル（AppSettings）を変更せずにチェンジ時サマリー表示設定を永続化する軽量ヘルパー。
 */
object PitcherConditionPrefs {
    private const val PREF_NAME = "pitcher_condition_prefs"
    private const val KEY_CHANGE_SUMMARY_ENABLED = "change_summary_enabled"

    fun isChangeSummaryEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_CHANGE_SUMMARY_ENABLED, true)
    }

    fun setChangeSummaryEnabled(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_CHANGE_SUMMARY_ENABLED, enabled).apply()
    }
}
