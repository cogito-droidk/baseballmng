package com.example.baseballscoresheet.ui.components

/** 用語ヘルプのタブ。呼び出し元画面に応じて初期タブを切り替える。 */
enum class TermHelpTab(val label: String) {
    BATTING("打撃・出塁"),
    RUNNING("走塁"),
    INTERFERENCE("3つの妨害"),
    SYMBOLS("記号の見方")
}

/** 対比カードの1選択肢（見出し＋判断基準）。 */
data class TermHelpOption(val label: String, val description: String)

/** 迷う2択・3択を並べた対比カード。 */
data class TermHelpCard(val title: String, val options: List<TermHelpOption>)

object TermHelpContent {
    private fun card(title: String, vararg options: Pair<String, String>) =
        TermHelpCard(title, options.map { TermHelpOption(it.first, it.second) })

    private val batting = listOf(
        card("二塁打 vs 単打＋エラー",
            "二塁打" to "外野の間を抜けて普通に2塁",
            "単打＋エラー" to "単打のあと悪送球やファンブルで2塁へ"),
        card("捕球エラー vs 送球エラー",
            "捕球エラー（6-3E）" to "グラブで落とした・トンネル",
            "送球エラー（6E-3）" to "捕ったあとの投げ先が逸れた"),
        card("野選（FC） vs エラー（E）",
            "野選（FC）" to "別の塁でアウトを狙った結果、打者が生きた",
            "エラー（E）" to "普通にアウトにできた打球・送球をミス"),
        card("犠打 vs バント安打 vs バント失敗",
            "犠打" to "自分はアウトで走者を進めた",
            "バント安打" to "自分がセーフ（エラーなし）",
            "バント失敗" to "前の走者がアウト"),
        card("犠飛 vs フライ（タッチアップ）",
            "犠飛" to "タッチアップで3塁走者が生還（得点）",
            "フライ" to "1→2塁・2→3塁のタッチアップ（打点なし）"),
        card("エンタイトル二塁打 vs 二塁打",
            "エンタイトル二塁打（BD）" to "ワンバウンドで柵越え・ベンチ入り等で審判が「2塁まで」と宣告",
            "二塁打" to "プレー中の打球で2塁へ"),
        card("インフィールドフライ vs フライ",
            "インフィールドフライ" to "無死・1死で1・2塁か満塁、審判が宣告した内野フライ（落としても打者アウト）",
            "フライ" to "宣告がなければ通常のフライ"),
        card("振り逃げ vs 三振",
            "振り逃げ" to "第3ストライクを捕手が落球し、1塁が空いているか2死のときだけ発生",
            "三振" to "上記以外の第3ストライク")
    )

    private val running = listOf(
        card("暴投（WP） vs 捕逸（PB）",
            "暴投（投手責任）" to "捕手が普通に捕れない悪投（ワンバン・頭上など）",
            "捕逸（捕手責任）" to "捕れる範囲の球を後ろへ逸らした"),
        card("盗塁（S） vs ディレードスチール vs ダブルスチール（DS）",
            "盗塁（スチール）" to "投球と同時に走者1人がスタート",
            "ディレードスチール" to "投球よりワンテンポ遅れてスタート（捕手→投手への返球の隙など）",
            "ダブルスチール（DS）" to "2人の走者が同時にスタートして進塁（1・3塁の重盗など）。1・3塁からディレードで2人とも進塁した場合も DS"),
        card("盗塁死（CS） vs 牽制死",
            "盗塁死（CS）" to "投球に合わせて走ってアウト",
            "牽制死" to "投球前の牽制球（または捕手からの牽制）でアウト"),
        card("走塁死 vs 挟殺死 vs 離塁アウト（AP）",
            "走塁死" to "次の塁を狙ってタッチアウト",
            "挟殺死" to "塁間で挟まれてアウト",
            "離塁アウト（AP）" to "タッチアップが早い・ベース踏み忘れのアピール"),
        card("ボーク vs ボールデッド（BD）",
            "ボーク" to "投手の反則投球動作で全走者1つ進塁",
            "ボールデッド（BD）" to "悪送球がベンチやフェンス外へ入った")
    )

    private val interference = listOf(
        card("打撃妨害",
            "状況" to "捕手のミットが打者のバットに当たった",
            "結果" to "打者が1塁へ（打数に含めない）"),
        card("走塁妨害",
            "状況" to "ボールを持っていない野手が走者の進路を塞いだ",
            "結果" to "走者に進塁権"),
        card("守備妨害",
            "状況" to "打者や走者が守備（捕球・送球）を邪魔した",
            "結果" to "攻撃側がアウト")
    )

    private val symbols = listOf(
        card("③（丸囲み） vs (3)（カッコ）",
            "③" to "打点がついた生還・タッチアップ",
            "(3)" to "通常の進塁"),
        card("● （塗りつぶし） vs ○（白抜き）",
            "●" to "自責点（投手責任）",
            "○" to "非自責点（エラー絡み等）"),
        card("7・8（中黒） vs 7-6-2（ハイフン）",
            "・" to "野手の間への打球",
            "-" to "ボールの送球ルート"),
        card("刺 vs 補 vs 失",
            "刺" to "アウトを完成させた数",
            "補" to "送球でアシストした数",
            "失" to "エラー数"),
        card("← / ↓（通過矢印）",
            "通過マーク" to "1つのプレーで複数塁を一気に進んだ印（最終到達塁に原因を記載）"),
        card("?（右上バッジ）",
            "保留" to "あとで確認するマーク")
    )

    fun cards(tab: TermHelpTab): List<TermHelpCard> = when (tab) {
        TermHelpTab.BATTING -> batting
        TermHelpTab.RUNNING -> running
        TermHelpTab.INTERFERENCE -> interference
        TermHelpTab.SYMBOLS -> symbols
    }
}
