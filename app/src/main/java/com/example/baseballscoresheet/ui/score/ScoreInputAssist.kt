package com.example.baseballscoresheet.ui.score

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.baseballscoresheet.data.PitchRecord

/** 記録操作の自動補完・誤入力防止ロジック（UI から分離した純関数群）。 */
internal object ScoreInputAssist {
    /** 1タップで `X-3` を自動補完する内野手。 */
    val AUTO_FIRST_BASE_FIELDERS: Set<Int> = setOf(1, 2, 4, 5, 6)

    fun shouldPresetFirstBase(tappedFielder: Int): Boolean = tappedFielder in AUTO_FIRST_BASE_FIELDERS

    /** エラー種別と送球経路から失策野手を自動決定する（送球=先頭、捕球=末尾）。 */
    fun autoErrorFielder(errorBattedBallType: String, route: List<Int>): Int? =
        if (errorBattedBallType == "捕球") route.lastOrNull() else route.firstOrNull()

    /** 単打で打者走者が2塁以上、二塁打で3塁以上、三塁打で本塁へ進んだ場合に、エラー野手選択UIを自動展開すべきか。 */
    fun shouldExpandHitError(detail: String, batterDest: Int): Boolean =
        (detail == "単打" && batterDest >= 2) ||
            (detail == "二塁打" && batterDest >= 3) ||
            (detail == "三塁打" && batterDest >= 4)

    /** 走者アウト時の返球経路プリセット。既に入力済みなら維持し、未入力なら打球方向の野手を先頭にする。 */
    fun presetRunnerOutSequence(current: List<Int>, battedFielders: List<Int>): List<Int> {
        if (current.isNotEmpty()) return current
        val first = battedFielders.firstOrNull() ?: return current
        return listOf(first)
    }

    /**
     * 打席完了直後（現打者0球）に走塁イベントを開いた場合の「直前の打席の打順」を返す。
     * 打席完了（三振・四球など）と同時発生した走塁に次打者の打順が付くのを防ぐための候補。
     */
    fun previousAtBatOrder(
        records: List<PitchRecord>,
        inning: Int,
        isTop: Boolean,
        currentAtBatPitchCount: Int
    ): Int? {
        if (currentAtBatPitchCount != 0) return null
        val last = records
            .filter {
                it.eventType != PitchRecord.EVENT_RUNNER &&
                    it.eventType != PitchRecord.EVENT_SUBSTITUTION &&
                    it.pitchResult != "走塁イベント" &&
                    it.pitchResult != "選手交代"
            }
            .maxByOrNull { it.id } ?: return null
        val isPlateAppearanceEnd = last.eventType in setOf(PitchRecord.EVENT_PITCH, PitchRecord.EVENT_AT_BAT) &&
            last.playResultType != null
        if (!isPlateAppearanceEnd || last.inning != inning || last.isTop != isTop) return null
        return last.battingOrder
    }

    /** 走塁イベントに紐づける打順。直前打席を選択中かつ候補がある場合のみ上書きする。 */
    fun resolveRunnerBattingOrder(usePrevious: Boolean, previousOrder: Int?): Int? =
        if (usePrevious) previousOrder else null
}

/** インプレイ・走塁イベント両シートの確定ボタン直上に置く「あとで確認（?）」トグル。 */
@Composable
internal fun PendingQuickToggle(
    isPending: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        FilterChip(
            selected = isPending,
            onClick = onToggle,
            label = { Text("あとで確認（?）", style = MaterialTheme.typography.labelMedium) }
        )
    }
}
