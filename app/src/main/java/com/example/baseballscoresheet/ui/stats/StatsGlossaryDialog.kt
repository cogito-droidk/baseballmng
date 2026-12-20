package com.example.baseballscoresheet.ui.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag

private data class StatsGlossaryItem(
    val name: String,
    val directionTag: String,
    val accentTag: Boolean,
    val description: String,
    val formula: String
)

private val BATTING_GLOSSARY = listOf(
    StatsGlossaryItem(
        name = "打率 (AVG)",
        directionTag = "高いほど良い",
        accentTag = true,
        description = "打数に対してどれだけヒットを打ったかの割合。打撃の確実性を表す最も基本的な指標です。",
        formula = "安打 ÷ 打数"
    ),
    StatsGlossaryItem(
        name = "出塁率 (OBP)",
        directionTag = "高いほど良い",
        accentTag = true,
        description = "ヒットだけでなく四球・死球も含め、どれだけ塁に出られたかの割合。得点に直結する重要指標です。",
        formula = "(安打 + 四球 + 死球) ÷ (打数 + 四球 + 死球 + 犠飛)"
    ),
    StatsGlossaryItem(
        name = "長打率 (SLG)",
        directionTag = "高いほど良い",
        accentTag = true,
        description = "1打数あたり平均して何塁分進めるかを表します。二塁打・三塁打・本塁打が多いほど高くなります。",
        formula = "塁打 ÷ 打数（単打=1, 二塁打=2, 三塁打=3, 本塁打=4）"
    ),
    StatsGlossaryItem(
        name = "OPS",
        directionTag = "高いほど良い",
        accentTag = true,
        description = "出塁率と長打率を足した総合攻撃指標。打者の貢献度を1つの数字で最も分かりやすく表します。",
        formula = "出塁率 + 長打率"
    ),
    StatsGlossaryItem(
        name = "ISO（純長打力）",
        directionTag = "高いほど良い",
        accentTag = true,
        description = "単打の影響を除いた「純粋な長打力」の指標。長打を打つパワーがあるかを見られます。",
        formula = "長打率 − 打率"
    ),
    StatsGlossaryItem(
        name = "BABIP",
        directionTag = "傾向指標",
        accentTag = false,
        description = "本塁打と三振を除き、フェアゾーンに飛んだ打球がヒットになった割合。足の速さや打球の強さ、運の偏りが表れます。",
        formula = "(安打 − 本塁打) ÷ (打数 − 三振 − 本塁打 + 犠飛)"
    ),
    StatsGlossaryItem(
        name = "BB/K",
        directionTag = "高いほど良い",
        accentTag = true,
        description = "三振1つに対していくつ四死球を選べたかの比率。1.0を超えると選球眼が非常に優秀と言えます。",
        formula = "(四球 + 死球) ÷ 三振"
    ),
    StatsGlossaryItem(
        name = "PA/K",
        directionTag = "高いほど良い",
        accentTag = true,
        description = "何打席に1回三振するかを表します。数字が大きいほど三振が少なく粘り強い打者です。",
        formula = "打席 ÷ 三振"
    ),
    StatsGlossaryItem(
        name = "三振率 (K%)",
        directionTag = "低いほど良い",
        accentTag = false,
        description = "全打席のうち三振に終わった割合。低いほどバットに当ててインプレーにできています。",
        formula = "三振 ÷ 打席"
    ),
    StatsGlossaryItem(
        name = "RP/G・RP/PA（得点生産力）",
        directionTag = "高いほど良い",
        accentTag = true,
        description = "1試合あたり（RP/G）または1打席あたり（RP/PA）に「得点＋打点」でどれだけチームの得点に絡んだかを示します。",
        formula = "(得点 + 打点) ÷ 試合数（または打席数）"
    ),
    StatsGlossaryItem(
        name = "得点圏打率 (RISP)",
        directionTag = "高いほど良い",
        accentTag = true,
        description = "2塁または3塁に走者がいるチャンスの場面での打率。勝負強さの目安になります（スコア記録試合のみ集計）。",
        formula = "得点圏での安打 ÷ 得点圏での打数"
    ),
    StatsGlossaryItem(
        name = "1打席平均球数 (P/PA)",
        directionTag = "傾向指標",
        accentTag = false,
        description = "1打席で相手投手に何球投げさせたかの平均。高いほど球をよく見て相手投手に球数を投げさせています。",
        formula = "見た総球数 ÷ 対象打席数"
    ),
    StatsGlossaryItem(
        name = "初球打率 / 2ストライク打率",
        directionTag = "高いほど良い",
        accentTag = true,
        description = "初球を打った時の打率と、2ストライクに追い込まれてからの打率。積極性や追い込まれてからの粘りが分かります。",
        formula = "該当カウントでの安打 ÷ 該当カウントでの打数"
    ),
    StatsGlossaryItem(
        name = "打球傾向（ゴロ / フライ / ライナー率）",
        directionTag = "傾向指標",
        accentTag = false,
        description = "打球種別の割合（ゴ/フ/ラ）。ライナーや強いゴロが多いと安打になりやすい傾向があります。",
        formula = "各打球数 ÷ 全打球数（ゴロ + フライ + ライナー）"
    )
)

private val PITCHING_GLOSSARY = listOf(
    StatsGlossaryItem(
        name = "防御率 (ERA)",
        directionTag = "低いほど良い",
        accentTag = true,
        description = "1試合（設定した5回・7回・9回換算）を投げた場合に何点取られるかを表す投手の基本指標です。",
        formula = "失点（または自責点） × 換算イニング ÷ 投球回"
    ),
    StatsGlossaryItem(
        name = "WHIP",
        directionTag = "低いほど良い",
        accentTag = true,
        description = "1イニングあたり平均して何人の走者（安打＋四球）を出したか。1.00未満なら非常に安定した投球です。",
        formula = "(被安打 + 与四球) ÷ 投球回"
    ),
    StatsGlossaryItem(
        name = "奪三振率 (K/5 等)",
        directionTag = "高いほど良い",
        accentTag = true,
        description = "1試合（換算イニング）投げた場合に何個三振を取れるか。球の威力や決め球の強さを表します。",
        formula = "奪三振 × 換算イニング ÷ 投球回"
    ),
    StatsGlossaryItem(
        name = "与四球率 / BB換算（与四死球率）",
        directionTag = "低いほど良い",
        accentTag = false,
        description = "1試合（換算イニング）あたりの四球数（または四死球数）。低いほど制球力が安定しています。",
        formula = "与四球（または与四死球） × 換算イニング ÷ 投球回"
    ),
    StatsGlossaryItem(
        name = "K/BB",
        directionTag = "高いほど良い",
        accentTag = true,
        description = "与四球1つに対して奪三振をいくつ取れたかの比率。制球力と奪三振力のバランスを示します。",
        formula = "奪三振 ÷ 与四球"
    ),
    StatsGlossaryItem(
        name = "K-BB%",
        directionTag = "高いほど良い",
        accentTag = true,
        description = "奪ったアウトに対する「奪三振−与四死球」の割合。守備に頼らず自分で打者を抑える力を見られます。",
        formula = "(奪三振 − 与四死球) ÷ 奪アウト数"
    ),
    StatsGlossaryItem(
        name = "OPW",
        directionTag = "高いほど良い",
        accentTag = true,
        description = "四死球を1つ出すまでにいくつアウトを取れたか。少年野球で重要な「四球で崩れない力」を表します。",
        formula = "奪アウト数 ÷ (与四球 + 与死球)"
    ),
    StatsGlossaryItem(
        name = "奪三振アウト率",
        directionTag = "高いほど良い",
        accentTag = true,
        description = "取った全アウトのうち、三振で取ったアウトの割合です。",
        formula = "奪三振 ÷ 奪アウト数"
    ),
    StatsGlossaryItem(
        name = "ストライク率 / 初球S%",
        directionTag = "高いほど良い",
        accentTag = true,
        description = "全投球のうちストライク（ファウル・インプレイ含む）の割合と、打者の初球にストライクを取れた割合です。",
        formula = "ストライク球数 ÷ 総投球数 / 初球ストライク数 ÷ 対戦打者数"
    ),
    StatsGlossaryItem(
        name = "1打者平均球数 / 1回平均球数",
        directionTag = "低いほど良い",
        accentTag = false,
        description = "打者1人あたり・1イニングあたりの投球数。少ないほどテンポよく投げられ、球数制限にも余裕が出ます。",
        formula = "総投球数 ÷ 対戦打者数（または投球回）"
    ),
    StatsGlossaryItem(
        name = "GO/AO（ゴロ／フライ比）",
        directionTag = "傾向指標",
        accentTag = false,
        description = "フライアウトに対するゴロアウトの比率。1.0より大きいとゴロを打たせる投手、小さいとフライが多い投手です。",
        formula = "ゴロアウト数 ÷ フライ・ライナーアウト数"
    )
)

private val TEAM_COMMON_GLOSSARY = listOf(
    StatsGlossaryItem(
        name = "勝率",
        directionTag = "高いほど良い",
        accentTag = true,
        description = "引き分けを除いた試合（勝ち＋負け）のうち、勝った試合の割合です。",
        formula = "勝利数 ÷ (勝利数 + 敗戦数)"
    ),
    StatsGlossaryItem(
        name = "得失点差",
        directionTag = "高いほど良い",
        accentTag = true,
        description = "総得点から総失点を引いた値。プラスが大きいほどチーム全体の攻撃力・守備力のバランスが良好です。",
        formula = "総得点 − 総失点"
    ),
    StatsGlossaryItem(
        name = "換算イニング（5回 / 7回 / 9回）",
        directionTag = "集計設定",
        accentTag = false,
        description = "防御率や奪三振率を「1試合あたり」に換算する基準回数です。学童野球なら5回または7回、中学以上なら7回・9回が目安です。",
        formula = "集計条件設定（右上の設定アイコン）から変更可能"
    ),
    StatsGlossaryItem(
        name = "失点ベース vs 自責点ベース",
        directionTag = "集計設定",
        accentTag = false,
        description = "防御率の計算にエラー絡みの失点も含める（失点ベース）か、投手責任の自責点のみにする（自責点ベース）かの切替です。",
        formula = "集計条件設定（右上の設定アイコン）から変更可能"
    ),
    StatsGlossaryItem(
        name = "投球回の表記（例：4.2）",
        directionTag = "見方",
        accentTag = false,
        description = "小数点以下はアウト数（1=1/3回、2=2/3回）を表します。たとえば「4.2」は4回と2アウト（4と2/3回）の意味です。",
        formula = "アウト数 ÷ 3 の商と余り（3アウトで1イニング）"
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsGlossaryDialog(
    initialTab: Int = 0,
    onDismiss: () -> Unit
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    val items = when (selectedTab) {
        0 -> BATTING_GLOSSARY
        1 -> PITCHING_GLOSSARY
        else -> TEAM_COMMON_GLOSSARY
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = "成績指標ガイド",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "各指標の意味・計算式・見方",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Outlined.Close, contentDescription = "閉じる")
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                SecondaryTabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("打撃 (${BATTING_GLOSSARY.size})", maxLines = 1) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("投球 (${PITCHING_GLOSSARY.size})", maxLines = 1) }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("チーム・共通", maxLines = 1) }
                    )
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    items(items, key = { it.name }) { item ->
                        FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(AppSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    NeutralTag(
                                        text = item.directionTag,
                                        accent = item.accentTag
                                    )
                                }
                                Text(
                                    text = item.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "計算式: ${item.formula}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun StatsGlossaryDialogPreview() {
    BaseballScoreSheetTheme {
        StatsGlossaryDialog(initialTab = 0, onDismiss = {})
    }
}
