package com.example.baseballscoresheet.ui.score

/** ボタン定義。[value] は保存・Reducer 互換の内部値、[label] は UI 表示名。 */
internal data class PlayButton(val value: String, val label: String = value)

/** ボタンセクション。[title] が null の場合は常時固定の上段（ラベルなし）。 */
internal data class PlayButtonSection(val title: String?, val buttons: List<PlayButton>)

internal const val SECTION_RUNNER_ON = "走者あり"
internal const val SECTION_SPECIAL = "特殊"
internal const val SECTION_ADVANCE = "進塁"
internal const val SECTION_OUT = "アウト"

/** 内部値 → 表示ラベル（保存データ互換のため表示のみ変更）。 */
internal fun runnerEventDisplayLabel(value: String): String = when (value) {
    "重盗" -> "ダブルスチール"
    "暴投" -> "暴投（WP）"
    "捕逸" -> "捕逸（PB）"
    else -> value
}

private fun List<PlayButton>.section(title: String?): PlayButtonSection? =
    if (isEmpty()) null else PlayButtonSection(title, this)

private fun buttons(vararg values: String) = values.map { PlayButton(it) }

/** インフィールドフライ: 0〜1死かつ（1・2塁 または 満塁）。 */
internal fun isInfieldFlyAvailable(outs: Int, r1: Boolean, r2: Boolean, r3: Boolean): Boolean =
    outs < 2 && r1 && r2

/** インプレイ入力のセクション構成。上段は状況に依らず固定、下段は状況外を非表示にする。 */
internal fun buildPlayButtonSections(
    category: PlayCategory,
    outs: Int,
    hasRunner1: Boolean,
    hasRunner2: Boolean,
    hasRunner3: Boolean
): List<PlayButtonSection> {
    val hasRunners = hasRunner1 || hasRunner2 || hasRunner3
    fun enabled(d: String) =
        ScoreStatsUtils.isPlayDetailEnabled(d, outs, hasRunners, hasRunner1, hasRunner2, hasRunner3)
    return when (category) {
        PlayCategory.HIT -> listOfNotNull(
            buttons("単打", "二塁打", "三塁打", "本塁打").section(null),
            buttons("エンタイトル二塁打", "ランニング本塁打").section(SECTION_SPECIAL)
        )
        PlayCategory.OUT -> listOfNotNull(
            buttons("ゴロ", "フライ", "ライナー", "ファウルフライ").section(null),
            buttons("犠打", "犠飛", "併殺打", "三重殺", "バント失敗")
                .filter { hasRunners && enabled(it.value) }
                .section(SECTION_RUNNER_ON),
            buildList {
                addAll(buttons("空振り三振", "見逃し三振", "スリーバント失敗"))
                if (isInfieldFlyAvailable(outs, hasRunner1, hasRunner2, hasRunner3)) add(PlayButton("インフィールドフライ"))
                addAll(buttons("守備妨害", "反則打球", "走塁死"))
            }.section(SECTION_SPECIAL)
        )
        PlayCategory.WALK_OTHER -> listOfNotNull(
            buildList {
                addAll(buttons("四球", "死球", "エラー"))
                if (hasRunners) add(PlayButton("野選"))
            }.section(null),
            buildList {
                addAll(buttons("敬遠", "申告敬遠"))
                if (enabled("振り逃げ(セーフ)")) add(PlayButton("振り逃げ(セーフ)"))
                if (enabled("振り逃げ(アウト)")) add(PlayButton("振り逃げ(アウト)"))
                addAll(buttons("打撃妨害", "走塁妨害"))
            }.section(SECTION_SPECIAL)
        )
    }
}

/** 走塁イベント入力のセクション構成（GENERAL 以外は従来一覧を1セクションで返す）。 */
internal fun buildRunnerEventSections(
    context: RunnerEventContext,
    runnerCount: Int
): List<PlayButtonSection> {
    if (context != RunnerEventContext.GENERAL) {
        return listOf(
            PlayButtonSection(
                null,
                availableRunnerEvents(context, runnerCount).map { PlayButton(it, runnerEventDisplayLabel(it)) }
            )
        )
    }
    fun b(v: String) = PlayButton(v, runnerEventDisplayLabel(v))
    return listOfNotNull(
        listOf("盗塁", "暴投", "捕逸", "盗塁死", "牽制死").map(::b).section(null),
        buildList {
            if (runnerCount >= 2) add(b("重盗"))
            addAll(listOf("ディレードスチール", "盗塁+送球エラー", "ボーク", "ボールデッド", "送球エラー進塁", "けん制悪送球", "挟殺エラー").map(::b))
            addAll(listOf("走塁妨害", "その他進塁").map(::b))
        }.section(SECTION_ADVANCE),
        listOf("走塁死", "挟殺死", "オーバーラン死", "離塁アウト", "守備妨害").map(::b).section(SECTION_OUT)
    )
}
