# DESIGN.md — ベボマネ UI/デザイン方針書

本プロジェクトのUI・ビジュアル・文言の基準（Single Source of Truth）です。
画面の新規作成・改修を行う際は、いわゆる「AIっぽいデザイン（AIスロップ）」を避け、**「グラウンドで迷わない、道具としての野球ノート」**を目指します。

---

## 1. 脱・AI臭の10原則

1. **強い色は1つに決める（色）**
   - ブランドの強いアクセント色は `MaterialTheme.colorScheme.primary`（深いグラウンドグリーン）の1色に絞る。
   - 画面内で `primary` / `secondary` / `tertiary` を並列に主張させない。
   - 装飾目的のグラデーション（`Brush.*Gradient`）は禁止。
2. **光と半透明をやめて、線で区切る（質感）**
   - カードやコンテナへの過度な半透明背景（`copy(alpha = 0.1〜0.3f)`）や影（`elevation`）の重ねがけを避ける。
   - `surface` / `surfaceContainerLow` ＋ **`1.dp` の `outlineVariant` 境界線**または `HorizontalDivider` でくっきり区切る。
3. **アプリUIの絵文字をやめ、同じ太さの線アイコンに揃える（アイコン）**
   - アプリ操作UI（見出し・ボタン・メニュー・空状態）での絵文字使用は禁止。
   - アイコンは `Icons.Outlined.*`（方向性のあるものは `Icons.AutoMirrored.Outlined.*`）で統一する。
   - 選択中・ON状態（お気に入り星・アクティブ状態など）のみ `Filled` を使い分ける。
   - すべてのアイコンを色付きの丸／四角コンテナで囲む装飾をやめる。
4. **意味を足していない飾りは外す（装飾・タグ）**
   - カード左端の装飾カラーバー、見出し前のアイコン箱、見出しと重複するラベル（例：「チーム名: 」）を削除する。
   - **認識に不可欠なタグ**（試合ステータス「記録中／終了」、形式「Tボール／トスボール」、練習カテゴリ、学年・ポジション等）は残す。
   - タグの見た目は派手な多色ベタ塗りを避け、**薄いニュートラル背景（`surfaceContainerHigh`）＋ `1.dp` 枠線（必要に応じ小ドット）**で落ち着かせる。
5. **いつの・何の数字かで言い直す（言葉）**
   - 「〜を管理しましょう」「試合に合わせた戦略プラン」のような抽象的・カタログ的な説明文を避ける。
   - 実データ（件数・日付・進行状態・人数）や、押したときの具体的な動詞（「スコアを記録する」「選手を登録する」）で表現する。
6. **強弱は太さより大きさの差とコントラストで（文字）**
   - `FontWeight.Bold` / `ExtraBold` / `Black` の乱用を禁止する。
   - 通常の見出し・カードタイトルは `FontWeight.SemiBold` または `Medium` に抑え、`MaterialTheme.typography.*` の**サイズ差**と **`onSurface` / `onSurfaceVariant` の色差**で階層を作る。
7. **使う余白の数字を決めて、それだけ使う（余白）**
   - 余白は `theme/Spacing.kt` の **`AppSpacing`（`4 / 8 / 12 / 16 / 24 / 32 dp`）** を基本とし、`6.dp` / `10.dp` / `14.dp` 等の半端な手打ちを避ける。
8. **大事な物を、いちばん大きく（カード・優先度）**
   - 重要度の異なる機能を、すべて同じ形・同じ高さのカードで並べない。
   - 最重要アクションは大きく、補助ツールはコンパクトに、管理項目はカードで囲わず線区切り行などで軽く配置する。
9. **意味のある比較・色分けだけを描く（図・グラフ）**
   - 装飾のための多色塗り分けを行わない。比較対象やドメイン上の意味が明確な場合のみ色を使う。
10. **上下の間に意味のない空白エリア（デッドスペース）を作らない（レイアウト密度）**
    - 上部パネルと下部操作エリアの間に `Spacer(Modifier.weight(1f))` や過度な `Arrangement.SpaceBetween` を置いて、画面中央にポッカリ何も無い空白を作らない。
    - 縦に余剰空間が生じる場合は、中央のライブ情報エリア（実況ログ・一覧・プレビュー等）に `.weight(1f)` を与えて表示情報量を増やすか、自然な上詰め＋スクロール構成にする。

---

## 2. 意図的な例外（操作性・実用性を最優先する領域）

見た目だけミニマルにして使いにくくなるのを防ぐため、以下は例外として明確に許可・維持する。

- **外部共有・出力物の絵文字**：LINE共有テキスト、印刷用PDF、共有用画像ダイアログ（`PracticeShareDialog`, `LineupShareDialog`, `UmpireShareDialog`, `PracticePdfExporter`, `GameDetailScreen` 共有テキスト等）では、保護者・チームメンバーへの伝わりやすさを優先し、分かりやすい絵文字を維持する。
- **野球ドメインの意味ある色**：BSOランプ（緑・黄・赤）、球数警告色、ポジション識別色（`PlayerColorHelper`）、スコアシート描画色（`ScoreSheetRenderer`）、打球方向図のフィールド色。
- **遠目・屋外視認のための太字**：スコアボードの得点・イニング・カウント・球数など、ベンチや屋外で一瞬で読む必要がある大きな数字の `Bold` / `ExtraBold`。
- **操作性の基準**：タップ領域は原則 `48.dp` 以上を確保し、審判モード・スコア入力など実戦画面では誤タップ防止と片手操作性を最優先する。

---

## 3. コンポーネント＆トークン標準

- **余白トークン** (`theme/Spacing.kt`):
  - `AppSpacing.xs = 4.dp` / `sm = 8.dp` / `md = 12.dp` / `lg = 16.dp` / `xl = 24.dp` / `xxl = 32.dp`
- **形状・角丸の階層**:
  - 角丸階層: ボトムシート上端 `20.dp` / 主役カード `16.dp` / 標準カード・入力欄 `12.dp` / 操作ボタン・セグメント `8〜10.dp` / タグ・チップ `6〜8.dp`。内側要素は「外側角丸 − 内側余白（下限 `6.dp`）」を目安とする。
  - カプセル禁止: カプセル型（`CircleShape`）は検索バー・丸アイコン・FAB等の明確な用途のみに使用する。
  - 標準カード: `RoundedCornerShape(12.dp)`（または既存画面と調和する `12〜16.dp`）、枠線 `BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)`、影 `elevation = 0.dp`
  - 入力欄 (`OutlinedTextField`): `AppInputFieldShape`（`RoundedCornerShape(12.dp)`）に全画面統一する（検索バー等の意図的な丸型を除く）。`DateTimeInputFields` も通常の `OutlinedTextField` ベースとし、`compact` 時は先頭アイコンを省略して右端アイコンのみ・小さめ文字で、隣接フィールドと高さ・浮き出しラベル・角丸を揃える。
  - 未保存の変更破棄は `UnsavedChangesDialog`、削除確認は `DeleteConfirmDialog`、数値の増減は `12.dp` アウトライン枠型の `NumberStepperRow`（`− / 値 / ＋`）を必ず使用し、独自実装を作らない。
  - タグ・チップ: `RoundedCornerShape(6.dp)`〜`8.dp`
- **等幅数字（`tnum`）と色＋記号の状態区別**:
  - スコア・球数・打率/防御率・時刻・件数・勝敗は `fontFeatureSettings = "tnum"` を標準適用する。
  - 出欠（`✓ / × / ?`）・超過（`▲`）・得失点差（`▲`）・保留（`?`）は色だけで区別せず記号・ラベルを併記する。
- **視認性を高める線画アイコンの配置**:
  - 背景塗りなしの `Icons.Outlined.*`（`14〜18.dp`・線幅統一）を機能入口・セクション見出し・ボトムシートヘッダー（`AppFormBottomSheet.headerIcon`）・主要ボタンへ配置する（色付き丸/四角コンテナで囲まない）。
- **カードの入れ子削減とインデント階層**:
  - カード内カードの入れ子を避け、1枚の `FlatSectionCard` ＋ `HorizontalDivider`（子階層は左インデント＋ガイド線）で整理する。
- **共通部品** (`ui/components/DesignComponents.kt`):
  - `FlatSectionCard`: 線区切り・影なしの標準カード
  - `SectionLabel`: 装飾箱なしの簡潔なセクション見出し
  - `NeutralTag`: 落ち着いた枠線付きタグ（任意で左端に色ドット）
  - `EmptyStateView`: 線アイコン＋タイトル（`titleMedium`）＋具体的な誘導文（`bodyMedium`）
  - `AppFormBottomSheet`: 入力・選択・設定・交代フォーム用の共通ボトムシートラッパー（固定ヘッダー・スクロール本文・下部固定アクションバー）
- **ボトムシートの統一基準（全104シート）**:
  - 共通 `AppFormBottomSheet`（96件）および個別 `ModalBottomSheet`（8件）は、上端角丸 `20.dp`・固定ヘッダー（任意 `headerIcon`）・固定フッター・確定ボタン `10〜12.dp`（`maxLines = 1`）で統一する。
- **ダイアログ 3 分類ルール**:
  1. **確認ダイアログ**（削除・試合終了・リセット・破棄確認など短文＋Yes/No）：標準 `AlertDialog`。アクションボタンは原則すべて `TextButton`（塗りつぶし `Button` 禁止、破壊的確定は `color = MaterialTheme.colorScheme.error`）。
  2. **入力・選択・設定・交代**（フォーム・一覧選択・複数設定）：`ModalBottomSheet(skipPartiallyExpanded = true)` を標準とし、共通ラッパー `AppFormBottomSheet` を使用（`onConfirm` を渡さない選択専用シートは `dismissText = "閉じる"`）。生 `ModalBottomSheet` を使う場合も `skipPartiallyExpanded = true`・`containerColor = MaterialTheme.colorScheme.surface`・`contentColor = MaterialTheme.colorScheme.onSurface`・内部ルート `Column` の `.navigationBarsPadding()` を必須とする。
  3. **プレビュー・共有・図表**：共有プレビュー系全幅ダイアログは `ShareFullScreenDialogScaffold`（`ui/share/ShareDialogScaffold.kt`）を使用する。
  4. **日付・年月・時刻入力**（`ui/components/DateTimeInputFields.kt`）:
     - 画面側の入力欄はタップ専用（読み取り専用）に統一し、`DateInputField` / `YearMonthInputField` / `TimeInputField` / `DateRangeSelector` を使用する（手入力は各ピッカーダイアログ内のキーボード切替から行う）。
     - 共通ピッカー: 日付＝`CalendarDatePickerDialog`（Material 3 `DatePickerDialog`）、年月＝`YearMonthPickerDialog`（`SeasonLogic.normalizeYearMonthOrNull` 単一ソース）、時刻＝`ClockTimePickerDialog`（Material 3 24時間制 `TimePicker` / `TimeInput` 切替、`HH:mm` 出力）。
     - `android.app.DatePickerDialog` / `android.app.TimePickerDialog` および画面側での生ピッカー直接呼び出しは禁止（ボタン起動のみの正当箇所のみ許可リストで管理）。
     - アイコン統一: 日付・年月＝`Icons.Outlined.CalendarToday`、時刻＝`Icons.Outlined.Schedule`、クリア＝`Icons.Outlined.Clear`。
     - ラベル統一: 「日付」「試合日」「開始日」「終了日」「開始年月」「終了年月」「開始時刻」「終了時刻」「集合時刻」（「〜時間」「(タップ選択)」「(YYYY-MM-DD)」等の表記揺れを使わない）。
     - `360dp` / `412dp` 幅の2列配置では `compact = true` を使い、`YYYY-MM-DD` が省略されないパディング・フォントにする。`DateRangeSelector` は「開始日 > 終了日」の逆転エラーチェックを内蔵する。
- **ナビゲーション・確認ダイアログ**:
  - 戻るアイコンは `Icons.AutoMirrored.Outlined.ArrowBack`（既存画面移行中は `AutoMirrored` 版を維持）
  - データ未取得・ローディング時でも `Scaffold` と `TopAppBar`（戻るボタン）を維持
  - 破壊的操作（削除・試合終了・リセット等）には確認ダイアログを設け、確定ボタンは `TextButton`（`color = MaterialTheme.colorScheme.error`）で統一
- **段階移行フラグ（`LocalRefinedUi`）**:
  - 画面丸ごとの2重化はせず、`AppSettings.useRefinedUi` ＋ `LocalRefinedUi` 経由でトークン・共通部品のみを切り替えて実機検証し、問題なければ旧分岐と設定トグルを削除して一本化する。

---

## 4. 画面タイプ別の 1 画面フィット・スクロール削減・操作性統一ルール

端末ごとの画面高さの差による見切れや、機能間の操作性のばらつきを防ぐため、画面を以下の 3 タイプに分けて統一する。

1. **タイプ A：1 画面フィット優先画面**（ホーム、試合カウント／審判モード、スコア入力）
   - 原則スクロールなしで全主要操作が見える構成にする。
   - `BoxWithConstraints` で利用可能な縦サイズ（例：`maxHeight < 680.dp`）に応じて余白・カードパディングを自動調整する。
   - 頻出の補助導線（振り返りメモ・履歴など）は `Scaffold.bottomBar` に常時固定し、親指で 1 タップできる位置に統一する。
   - 超小型端末や大文字設定で見切れないよう、安全弁としての `verticalScroll` は維持する。
2. **タイプ B：一覧画面**（試合・練習・出欠・配車・スタメン一覧）
   - 上部に共通フィルタバー（`SeasonFilterBar` / `DivisionFilterBar`）を配置し、日付ベースの一覧は共通の **年月折りたたみ**（`groupByYearMonthDesc` + `YearMonthSectionHeader`、最新月のみ初期展開）で縦スクロール量を抑える。
   - フィルタ・検索ワード・選択タブ等の状態は `rememberSaveable` で保持し、詳細・編集画面へ遷移して戻ってもクリアされないようにする。
   - 新規作成は右下の `ExtendedFloatingActionButton`、破壊的操作は確認ダイアログで統一する。
3. **タイプ C：入力・編集画面**（練習編集・出欠編集・配車編集・試合設定・手動成績・ドリル編集）
   - 日付・場所・メモなどの基本情報や任意詳細項目は **アコーディオン折りたたみ**（新規作成時は展開／既存編集時は 1 行サマリーに閉じてメイン操作を上部からすぐ触れる）に統一する。
   - 複数対象への割当など複雑な編集画面（配車・ローテーション等）は、縦に長く並べず **「2〜3 タブ分離（基本・準備／割当）＋ 横並び対象切替チップ ＋『他割当済みを隠す』1 タップ割当」** を標準パターンとする。
   - メンバー一覧などは 1 人ずつ個別カードにせず、セクション単位の `FlatSectionCard` ＋ `HorizontalDivider` 区切りにして縦密度と描画軽快さを両立する。
   - 数十件規模の編集画面は `Column + verticalScroll` を基本とし、`LazyColumn` 内での入力欄出入りによるスクロール引っかかりを防ぐ。
4. **ボタン配色・保存配置・通知・見返し導線の統一**
   - 押せるボタン（`Button` / `OutlinedButton` 等）で `Color.White` 等の色直書きを禁止し、`MaterialTheme.colorScheme.surface` ＋ `primary` 枠線・文字色などセマンティックカラーでライト／ダーク双方の視認性を保証する（共有画像カード本体の白紙背景のみ例外）。
   - 編集画面の TopAppBar は「左：戻る／右：共有・保存」で統一し、保存ボタンは右端の `TextButton("保存", fontWeight = FontWeight.SemiBold)` とする。履歴やメモ等の見返し導線は設定の奥に隠さず画面から 1 タップで開ける位置に置く。
   - 完了・エラー・警告・情報通知はアプリ全体で共通フローティングトースト `AppToast`（`ui/components/AppToast.kt` の `AppToastHost` / `AppToastController`：画面上部オーバーレイ、角丸 `12.dp`、種別色枠線、シャドウ、自動消去 2.5〜3.5秒、`×` 即閉じ）に統一し、`Toast.makeText` および `Snackbar` の直接呼び出しを禁止する。
   - **3択確認ダイアログのボタン順序**: `dismissButton` 内に2ボタンを並べる場合は **左：`キャンセル` ／ 右：破壊的操作（`破棄して戻る`・`保存せずリセット` 等、`color = MaterialTheme.colorScheme.error`）** に統一する。
   - **編集・ツール画面のレスポンシブ幅**: すべてのフォーム・ツール・編集画面の本文は `ResponsiveContentContainer(maxWidth = ResponsiveMaxWidth.Form, ...)` でラップする（`AppEditScreenScaffold` 利用を推奨）。
   - **ボタン無効状態の視認性**: `TextButton` / `Button` 内の `Text` に `color = MaterialTheme.colorScheme.primary` 等を直接指定しない（`enabled = false` 時の無効色オーバーライド防止）。
   - **TopAppBar タイトルの太さ**: `MaterialTheme.typography.titleMedium` ＋ `FontWeight.SemiBold` ＋ `maxLines = 1, overflow = TextOverflow.Ellipsis` に統一する。
   - **複製・コピー文言の統一**: 既存データの複製メニュー・ボタンは `複製`、クリップボードへのコピーボタンは `テキストをコピー` に統一する。

---

## 5. レイアウト検証基準 ＆ GitHub Pages スクリーンショット撮影規約

### 5.1 レイアウト検証基準（Compose `@Preview` / 実機確認）
- **主流端末幅**: `412dp × 915dp`（Pixel 8 / 9 / 9a、Galaxy S24 / S25 等の標準サイズ）
- **最小安全基準**: `360dp × 800dp`（`fontScale = 1.0f` および `1.15f`）で、文字見切れ・不自然な1文字折り返し・下部クリップが起きないこと。
- **Android システム表示＋1段階／フォント＋1段階の3パターン検証**:
  1. `412dp × 915dp` × `fontScale = 1.15f`（フォントサイズ＋1段階）
  2. `360dp × 800dp` × `fontScale = 1.0f`（表示サイズ＋1段階相当）
  3. `360dp × 800dp` × `fontScale = 1.15f`（表示＋フォント両方＋1段階）
  既存の情報・操作を削らず1画面収まり（タイプA画面）と崩れゼロを保証する。スコア入力の2段パッド・セグメント・タブは `maxLines = 1` ＋ テキスト縮小追従（上限スケール抑制）で途中改行・下部押し出しを防ぐ。
- **TopAppBar 原則**: タイトルは短い名称＋`MaterialTheme.typography.titleMedium`＋`maxLines = 1, overflow = TextOverflow.Ellipsis` を原則とし、アクションボタンやサブタイトルと干渉しないようにする。
- **チップ／タブ原則**: 複数の `FilterChip` やタブを横並びにする場合は `maxLines = 1, softWrap = false` を基本とし、横幅が逼迫する場合はスイッチ行と分離して 2 段構成にするか短いラベルを採用する。
- **Web / GitHub Pages 納品前スクリーンショット確認**: PC・タブレット・スマホの実画面スクリーンショットで、角丸・間隔・整列・視覚的な重点・装飾・情報密度・色彩・複数画面対応・プロダクト独自性の9項目を項目ごとに点検する。

### 5.2 GitHub Pages（`docs/images/screens/screen-*.png`）撮影規約
- **撮影端末 / エミュレータ**: 縦横比 `9:20`（例: `412dp × 915dp` / `1080 × 2400px`）、OS文字サイズ標準（`fontScale = 1.0`）、ライトテーマ
- **出力形式・サイズ**: **幅 `640px`（`640 × 1422px` 基準、アスペクト比維持）の PNG**
- **撮影データ・目視チェック**: 個人情報を含む実データではなくダミーデータ（青葉サンダース等）で撮影し、撮影後に文字切れ・縦クリップ・ステータスバー被りがないことを目視確認する。

### 5.3 スクリーンショットファイル対応表
| ファイル名 | 画面名 |
| --- | --- |
| `screen-01.png` | ホーム画面 |
| `screen-02.png` | スコア記録（リアルタイム入力） |
| `screen-03.png` | 試合結果詳細 ＆ 早稲田式スコアブック |
| `screen-04.png` | 試合カウント・審判 |
| `screen-05.png` | チーム・個人成績 |
| `screen-06.png` | 出欠管理 |
| `screen-07.png` | 練習メニュー（計画・閲覧・分析） |
| `screen-08.png` | スタメン検討 |
| `screen-09.png` | 配車設定 |
| `screen-10.png` | 練習ドリルノート |
| `screen-11.png` | 野球ルール図解 |
| `screen-12.png` | チーム・メンバー管理 |
| `screen-13.png` | アプリ設定 ＆ バックアップ |
