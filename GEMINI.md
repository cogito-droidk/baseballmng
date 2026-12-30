# GEMINI.md — ベボマネ（baseballscore）開発・保守ガイド

本ファイルは、Androidアプリ「ベボマネ（`baseballscore`）」の開発・保守において毎セッション遵守する規約です。
UI・ビジュアル基準は `DESIGN.md`、早稲田式スコアブックの記法基準は `SCOREBOOK_NOTATION.md` を併せて参照してください。

---

## 1. プロジェクト概要・開発環境
- **アプリ概要**: 単体端末完結の少年野球管理 Android アプリ（Kotlin / Jetpack Compose / Material 3）。
- **ビルド・検証コマンド（Windows PowerShell）**:
  - 必ず `.\gradlew.bat` を使用する。
  - ローカル必須検証（Detekt・本体/テストコンパイル）:
    ```powershell
    .\gradlew.bat :app:detekt :app:compileDebugKotlin :app:compileDebugUnitTestKotlin
    ```
  - 対象を絞った高速ユニットテスト実行:
    ```powershell
    .\gradlew.bat :app:testDebugUnitTest --tests "*TargetTestName*"
    ```

---

## 2. ファイルサイズと分割ルール（肥大化防止）
- **1ファイルの目安は 600行以内（上限 800行）**とする。
- 上限を超える場合は、同一パッケージ内で以下の責務ごとに分割する：
  - 画面（Screen） / セクション（Section） / ダイアログ・シート（Dialog / Sheet） / モデル（Models / UiState） / ヘルパー・ビルダー（Helpers / Builder）
- **既存の 1,000行超ファイルへ機能追加する場合**は、先に関連部分を別ファイルへ切り出してから機能を追加する。

---

## 3. アーキテクチャとロジック分離
- 集計・判定・整形・バリデーションなどの**純粋ロジックは Composable 内に直書きしない**。トップレベル関数・専用 `object`・`ViewModel` へ分離し、JVM 単体テストを書く。
- 既存の `DataRepository` 直参照画面を改修する場合でも、新規ロジックは純粋関数として外出しし、テスト可能に保つ。

---

## 4. 集計・早稲田式スコアの単一ソース規約
- 打席・打数・安打・四死球・三振・犠打犠飛・妨害・投球数・アウト数・自責点・盗塁の判定は、必ず **`app/src/main/java/com/example/baseballscoresheet/data/PlayClassification.kt`** を単一ソースとして参照する。
  - 画面や集計処理ごとに日本語のプレー結果文字列リストを重複定義しない。
- 早稲田式表記は **`SCOREBOOK_NOTATION.md`** に厳格に従う。
  - **打球の野手間は中点 `・`**（例: `7・8`）
  - **送球経路はハイフン `-`**（例: `7-6-2`）
  - 上記2種を混同しない。

---

## 5. UI・Kotlin 品質規約（`DESIGN.md` 準拠）
UIデザインの詳細原則は `DESIGN.md` に従うほか、実装時は以下を厳守する：
- **3階層ダイアログ**:
  - 確認ダイアログ: `AlertDialog`
  - 入力フォーム／選択シート: `AppFormBottomSheet`（素の `ModalBottomSheet` を新規使用しない）
  - プレビュー／共有: 全幅 `Dialog`
- **日付・年月・時刻入力**: 必ず共通コンポーネント（`DateInputField` / `YearMonthInputField` / `TimeInputField` / `DateRangeSelector`）を使用する。`android.app.DatePickerDialog` / `android.app.TimePickerDialog` および Material 3 生ピッカー（`DatePickerDialog` / `TimePicker` / `TimeInput`）の画面直呼びを禁止する（ボタン起動のみの正当箇所は `ClockTimePickerDialog` の許可リスト管理）。
- **入力欄の角丸**: テキスト入力は `shape = AppInputFieldShape`（`12.dp`）に統一する。`DateTimeInputFields` も通常の `OutlinedTextField` ベース（`compact` 時は右端アイコンのみ）で高さを揃える。
- **共通ダイアログ／ステッパー**: 未保存破棄は `UnsavedChangesDialog`、削除確認は `DeleteConfirmDialog`、数値増減は `12.dp` アウトライン枠型の `NumberStepperRow` を必ず使用する（独自 `AlertDialog` や `Text("-")` / `Text("+")` の直書き禁止）。
- **通知**: `Toast` に統一する（`Snackbar` 不使用）。
- **状態保持**: 画面回転で保持すべきタブ・フィルタ状態は `rememberSaveable` を使用する。
- **数値フォーマット**: `String.format` を使う場合は必ず `Locale.US` を明示する。成績の率表記（打率・出塁率など）は `StatsFormatter` を使用する。
- **Null安全性**: 安全でない `!!`（非null強制）の新規追加を禁止し、エルビス演算子（`?:`）や `let` などで安全に扱う。
- **レイアウト検証・スクショ規約**: UI変更時は `DESIGN.md` 第5章の `360dp × 800dp` / `412dp × 915dp` 基準と、Pages スクショ撮影規約（幅 `640px` PNG）を参照すること。
- **ボトムシートの戻る操作保証**: `AppFormBottomSheet`（および `ModalBottomSheet`）で `SheetValue.Hidden` を `confirmValueChange` でブロックしてシステム「戻る」を無効化しない。未保存確認は `onDismiss` 側で処理する。
- **可変長フォームの遅延描画**: 選手行・明細行など可変長の繰り返し入力カードを含む画面では `Column + verticalScroll` を使わず、`LazyColumn`（安定 `key` 付き）を使う。
- **編集画面の軽量読み込み**: `*EditScreen` / `*EntryScreen` で一覧・集計用の重いViewModel（`TeamStatsViewModel` 等）を `remember` で新規生成しない。必要最小限のデータのみ取得し、読み込み完了前はフォーム描画と未保存判定をガードする（可能なら `AppEditScreenScaffold` を使用する）。
- **シートからの画面遷移**: ボトムシート内から別画面へ遷移する場合は、シート閉鎖と画面遷移アニメーションを同一フレームで競合させない。

---

## 6. 必須テスト・回帰チェック
- スコア記録・集計・過去プレー編集に関わるコードを変更した場合は、以下を必ず実行し、すべてグリーンであることを確認する：
  ```powershell
  .\gradlew.bat :app:testDebugUnitTest --tests "*StatsConsistency*" --tests "*ScorebookInvariant*" --tests "*RandomizedGameConsistency*" --tests "*ScoreEntryViewModelFuzz*"
  ```
- 破壊的変更や大規模リファクタリングを行う際は、**ロジック変更とファイル移動・分割を別ステップに分ける**（純粋分割の後にロジック変更を行う）。
- 新規の永続ストア（`JsonFileStore` / `SharedPreferences`）を追加する場合は、端末ローカル専用キャッシュでない限り必ず `BackupModels`・`BackupCoordinator` に組み込むこと。

---

## 7. モデル分担・サブエージェント委譲ルール（トークン最適化）
- **メインモデル（設計・統率・レビュー）**:
  - 要件整理、アーキテクチャ設計、タスク分解、複雑なロジック変更（スコア集計・早稲田式記法・状態遷移のバグ修正・設計変更を伴う改修）、および最終レビューを担当する。
- **下位モデル（Helium 等の軽量モデル）への委譲対象**:
  - 明確な仕様に沿った実装、純粋ファイル分割、定型コード・テストケースの追加、複数ファイルの読み込み・調査、考える必要のない単純作業は、トークン消費を抑えるため積極的にサブエージェント（`Helium` 等）へ委譲する。
  - 委譲時は「対象ファイル・変更範囲・守るべき制約・完了条件（実行する検証コマンド）」を明示する。
- **委譲のオーバーヘッド防止**:
  - 1〜2ファイルの単純参照や数行の軽微な修正は、サブエージェント起動コストの方が大きいためメインモデルが直接行う。
- **並列実行の原則**:
  - 独立した調査や別ファイルの編集は並列委譲可。ただし、**同一ファイルを複数のサブエージェントに同時編集させない**。
- **2段階チェック（必須）**:
  1. **下位モデル側**: 完了報告前に `:app:compileDebugKotlin` や対象ユニットテストを実行し、グリーンを確認する。
  2. **メインモデル側**: 変更差分を確認し、仕様漏れ・意図しない挙動変更・規約違反（`!!` 混入、`Locale.US` 漏れ、`PlayClassification` 重複定義、日付・年月・時刻の独自ピッカー混入、`OutlinedTextField` の `AppInputFieldShape` 未指定、独自の未保存／削除 `AlertDialog`・`-`/`+` ステッパー直書きなど）がないか必ず最終チェックする（`ReleaseQualityGuardTest` で機械検出される）。
- **エスカレーション基準**:
  - 下位モデルでコンパイル／テスト失敗が **2回以上連続** した場合、または想定外の設計変更・副作用が判明した場合は粘らずメインモデルへ引き上げる。

---

## 8. 横断ロジック共通化・単一ソース・機能間パリティのルール

1. **ドメインロジックの単一ソース原則（`:core:data` 集約）**
   - 2画面または2機能以上（例: 試合入力・高速入力・審判モード・打順シミュレータ・試合詳細・集計・大会ボード）で参照する業務ロジック・判定・正規化・フォーマットは、UI層（`:app`）に個別実装せず `:core:data` の pure Kotlin ロジックに集約すること。
   - 対象例:
     - 大会ルール判定（コールド判定 `TournamentRuleLogic.evaluateMercyRule`、球数制限の正規化・判定 `normalizePitchLimits` / `evaluatePitchLimitState`、残り時間計算・アラートしきい値判定）
     - タイブレーク種別・適用ペイロード生成
     - 助っ人・守備専用選手（`GuestFielderHelper`）の判定・表示名解決
     - 選手名・背番号フォーマット（`PlayerDisplayFormatter`、`hasUniformNumber` ガード必須）
     - 勝敗・抽選勝敗の判定（`GameOutcomeLogic`）
     - シーズン別選手マップ生成（`SeasonLogic.mapByPlayerId`）
   - 新規ロジック実装前に対象ドメインの既存ヘルパーを `:core:data` で検索し、重複実装を禁止する。

2. **機能間パリティチェック（実装前チェックリスト）**
   - 以下の横断機能に仕様追加・修正を入れる場合、関連画面すべてのパリティを確認・同時反映すること:
     - 試合進行系: `ScoreEntry` / `FastTranscribe` / `UmpireMode` / `ManualGameEntry`（終了時メタデータ `endReason`・`endTime`、球数制限、残り時間、コールド、タイブレーク、Undo/Redo）
     - ラインナップ／選手表示系: `GameSetup` / `LineupSimulator` / `ScoreEntry` / `FastTranscribe` / `ScoreSheet`（助っ人・守備専用・背番号未設定）
     - CRUD 編集画面系: DB 書込時の `try/catch` + `AppToast` エラー通知、`isSubmitting` の `finally` リセット、削除・破棄・一括上書き前の確認ダイアログ、未保存変更チェック（`rememberSaveable` 含む）。

3. **ファイルサイズ予防と分割先行ルール**
   - 1ファイル 1,500行を超える前に責務分割を計画し、CI 上限（2,000行: `ReleaseQualityGuardTest`）に近づいたファイル（1,600行超）へ機能追加する場合は、**先に純粋ファイル分割（ロジック変更なし）を別ステップで完了**してから機能追加・修正を行うこと。
   - 純粋ロジック（計算・モデル生成・ルール判定）と Compose UI（画面・シート・ダイアログ）は同一ファイルに混在させないこと。
