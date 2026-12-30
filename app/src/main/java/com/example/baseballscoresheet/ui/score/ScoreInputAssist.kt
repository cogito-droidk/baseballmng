package com.example.baseballscoresheet.ui.score

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.ScoreInputMode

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

    /** ステップ2の送球経路（2野手以上）からステップ3の走者アウト送球繋ぎへ自動連動させる対象プレー。 */
    private val AUTO_LINK_RUNNER_OUT_DETAILS: Set<String> =
        setOf("併殺打", "三重殺", "ゴロ", "犠打", "バント失敗", "野選")

    /**
     * 対象プレー（併殺打・三重殺・ゴロ・犠打・バント失敗・野選）かつステップ2で2野手以上の送球経路が入力済みの場合、
     * 走者アウト送球繋ぎへ自動連動させる先頭2野手（例: 6-4）を返す。フライ・ライナー・犠飛・ファウルフライ等は null。
     */
    fun autoLinkedRunnerOutSequence(
        detail: String,
        selectedFielders: List<Int>
    ): List<Int>? =
        if (detail in AUTO_LINK_RUNNER_OUT_DETAILS && selectedFielders.size >= 2) {
            selectedFielders.take(2)
        } else {
            null
        }

    /**
     * 安打後の追加エラー候補野手リスト（1..maxFielders）を返す。
     * ステップ2で選択した打球方向の野手（例: 左中間 [7, 8] → [7, 8, ...]）を先頭に優先配置する。
     */
    fun prioritizeExtraErrorFielders(
        selectedFielders: List<Int>,
        maxFielders: Int = 9
    ): List<Int> {
        val validRange = 1..maxFielders.coerceAtLeast(1)
        val preferred = selectedFielders.filter { it in validRange }.distinct()
        val rest = validRange.filter { it !in preferred }
        return preferred + rest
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

/** スコア入力画面の右上メニューに表示する入力モード切替項目。 */
@Composable
internal fun ScoreInputModeMenuItems(
    currentMode: ScoreInputMode,
    onSelectMode: (ScoreInputMode) -> Unit
) {
    DropdownMenuItem(
        text = {
            Text(
                text = "入力モード（現在: ${currentMode.label}）",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        enabled = false,
        onClick = {}
    )
    ScoreInputMode.entries.forEach { mode ->
        val isCurrent = currentMode == mode
        DropdownMenuItem(
            text = {
                Text(
                    text = if (isCurrent) "✓ ${mode.label}" else "　${mode.label}",
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
            },
            onClick = { onSelectMode(mode) }
        )
    }
}

/** 走塁イベントシートで「直前の打席」をデフォルト選択するかどうかを判定する純粋関数。 */
internal fun shouldDefaultUsePreviousBatter(
    context: RunnerEventContext,
    previousBattingOrder: Int?
): Boolean = context != RunnerEventContext.GENERAL &&
    context != RunnerEventContext.AFTER_BATTED_PLAY &&
    previousBattingOrder != null

/** TopAppBar に配置するコンパクトなスコア入力モード切替チップ＋3択ドロップダウン。 */
@Composable
internal fun ScoreInputModeChipDropdown(
    currentMode: ScoreInputMode,
    onSelectMode: (ScoreInputMode) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val chipShortLabel = when (currentMode) {
        ScoreInputMode.SIMPLE -> "簡易"
        ScoreInputMode.STANDARD -> "標準"
        ScoreInputMode.DETAIL -> "詳細"
    }
    val menuItems = listOf(
        Triple(ScoreInputMode.SIMPLE, "簡易（かんたん）", "打球方向スキップ可・最短2タップ"),
        Triple(ScoreInputMode.STANDARD, "標準", "打球種別のみ常時表示"),
        Triple(ScoreInputMode.DETAIL, "詳細（ベテラン）", "落下位置・はじきも常時展開")
    )
    androidx.compose.foundation.layout.Box(modifier = modifier) {
        androidx.compose.material3.FilledTonalButton(
            onClick = { expanded = true },
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = androidx.compose.ui.unit.Dp(8f),
                vertical = androidx.compose.ui.unit.Dp(4f)
            ),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(androidx.compose.ui.unit.Dp(12f))
        ) {
            Text(
                text = "$chipShortLabel ▾",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
        androidx.compose.material3.DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            menuItems.forEach { (mode, title, desc) ->
                val isCurrent = currentMode == mode
                DropdownMenuItem(
                    text = {
                        androidx.compose.foundation.layout.Column {
                            Text(
                                text = if (isCurrent) "✓ $title" else title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelectMode(mode)
                    }
                )
            }
        }
    }
}
