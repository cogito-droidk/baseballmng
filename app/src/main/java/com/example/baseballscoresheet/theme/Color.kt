package com.example.baseballscoresheet.theme

import androidx.compose.ui.graphics.Color

// ═══════════════════════════════════════════════════════
// 野球アプリ用セマンティックカラー
// ═══════════════════════════════════════════════════════

// --- グラウンド・ベースカラー ---
val BaseballGreen      = Color(0xFF1B5E20)   // グラウンドの緑
val BaseballGreenLight = Color(0xFFE8F5E9)   // 薄い緑背景
val BaseballGold       = Color(0xFFFBC02D)   // 自チームゴールド
val BaseballGoldLight  = Color(0xFFFFFDE7)   // 薄いゴールド背景

// --- BSO（ボール・ストライク・アウト） ---
val BallGreen          = Color(0xFF4CAF50)   // ボール（緑）
val BallGreenDark      = Color(0xFF81C784)   // ボール（ダーク用）
val StrikeAmber        = Color(0xFFFFC107)   // ストライク（黄）
val StrikeAmberDark    = Color(0xFFFFD54F)   // ストライク（ダーク用）
val OutRed             = Color(0xFFF44336)   // アウト（赤）
val OutRedDark         = Color(0xFFEF9A9A)   // アウト（ダーク用）
val BsoInactive        = Color(0xFFCBD5E1)   // BSO消灯
val BsoInactiveDark    = Color(0xFF475569)   // BSO消灯（ダーク用）

// --- 操作ボタン ---
val ButtonBall         = Color(0xFF059669)   // ボールボタン
val ButtonStrike       = Color(0xFFD97706)   // ストライクボタン
val ButtonFoul         = Color(0xFF475569)   // ファウルボタン
val ButtonBatting      = Color(0xFF2563EB)   // 打撃結果ボタン
val ButtonNextBatter   = Color(0xFF2563EB)   // 次打者ボタン
val ButtonUndo         = Color(0xFF64748B)   // 1球戻すボタン

// --- スコアボード ---
val ScoreboardBg       = Color(0xFF0F172A)   // スコアボード背景
val ScoreboardText     = Color(0xFFCBD5E1)   // スコアボード文字
val ScoreboardMuted    = Color(0xFF94A3B8)   // スコアボード補助文字
val ScoreboardDivider  = Color(0xFF334155)   // スコアボード区切り線
val ScoreboardHighlight = Color(0xFFFFD54F)  // スコアボードハイライト
val ScoreboardAccent   = Color(0xFF38BDF8)   // スコアボードアクセント

// --- 状態・ステータス ---
val PitchWarningOrange = Color(0xFFFF9800)   // 球数警告（オレンジ）
val StatusActive       = Color(0xFFE57373)   // 記録中バッジ
val StatusFinished     = Color(0xFF81C784)   // 試合終了バッジ
val FavoriteStar       = Color(0xFFFFA000)   // お気に入り星

// --- 試合勝敗カラーバッジ（ライト／ダーク両対応・WCAG AA 4.5:1以上） ---
val BadgeWinBgLight          = Color(0xFFE6F4EA)
val BadgeWinFgLight          = Color(0xFF14532D)
val BadgeWinBorderLight      = Color(0xFF81C784)
val BadgeWinBgDark           = Color(0xFF143522)
val BadgeWinFgDark           = Color(0xFF86EFAC)
val BadgeWinBorderDark       = Color(0xFF2E7D32)

val BadgeLossBgLight         = Color(0xFFFDECEC)
val BadgeLossFgLight         = Color(0xFF991B1B)
val BadgeLossBorderLight     = Color(0xFFEF9A9A)
val BadgeLossBgDark          = Color(0xFF3D161A)
val BadgeLossFgDark          = Color(0xFFFCA5A5)
val BadgeLossBorderDark      = Color(0xFFB91C1C)

val BadgeDrawBgLight         = Color(0xFFF1F5F9)
val BadgeDrawFgLight         = Color(0xFF334155)
val BadgeDrawBorderLight     = Color(0xFF94A3B8)
val BadgeDrawBgDark          = Color(0xFF252E38)
val BadgeDrawFgDark          = Color(0xFFCBD5E1)
val BadgeDrawBorderDark      = Color(0xFF64748B)

val BadgeInProgressBgLight     = Color(0xFFFEF3C7)
val BadgeInProgressFgLight     = Color(0xFF92400E)
val BadgeInProgressBorderLight = Color(0xFFF59E0B)
val BadgeInProgressDotLight    = Color(0xFFD97706)
val BadgeInProgressBgDark      = Color(0xFF3B280A)
val BadgeInProgressFgDark      = Color(0xFFFCD34D)
val BadgeInProgressBorderDark  = Color(0xFFD97706)
val BadgeInProgressDotDark     = Color(0xFFFBBF24)

// --- カテゴリ色（練習・ドリル共通） ---
val CategoryBlue       = Color(0xFFE0F2FE)   // 守備系 背景
val CategoryBlueFg     = Color(0xFF0369A1)   // 守備系 文字
val CategoryPink       = Color(0xFFFFE4E6)   // 打撃系 背景
val CategoryPinkFg     = Color(0xFFC62828)   // 打撃系 文字
val CategoryGreen      = Color(0xFFDCFCE7)   // 走塁系 背景
val CategoryGreenFg    = Color(0xFF15803D)   // 走塁系 文字
val CategoryPurple     = Color(0xFFEDE9FE)   // 投球系 背景
val CategoryPurpleFg   = Color(0xFF6D28D9)   // 投球系 文字
val CategoryAmber      = Color(0xFFFEF3C7)   // 全体系 背景
val CategoryAmberFg    = Color(0xFFB45309)   // 全体系 文字
val CategoryGray       = Color(0xFFF3F4F6)   // その他 背景
val CategoryGrayFg     = Color(0xFF475569)   // その他 文字

// --- SNS ---
val LineGreen          = Color(0xFF06C755)   // LINEボタン

// --- グラウンド描画用（Canvas/画像出力向け・テーマ非連動） ---
val FieldGrass         = Color(0xFF2E7D32)   // 芝生
val FieldGrassDark     = Color(0xFF388E3C)   // 芝生（暗め）
val FieldDirt          = Color(0xFFC78D53)   // 土
val FieldDirtDark      = Color(0xFFB57C45)   // 土（暗め）
val FieldThrowLine     = Color(0xFFFFD54F)   // 送球ライン
val FieldNodeFirst     = Color(0xFFE53935)   // 1人目ノード
val FieldNodeOther     = Color(0xFFFF9800)   // 2人目以降ノード
val RunnerHighlight    = Color(0xFFEF4444)   // 走者ハイライト

// --- 形式バッジ ---
val TBallBadgeBg       = Color(0xFFE8F5E9)   // Tボールバッジ背景
val TBallBadgeFg       = Color(0xFF2E7D32)   // Tボールバッジ文字
val TossBallBadgeBg    = Color(0xFFE3F2FD)   // トスボールバッジ背景
val TossBallBadgeFg    = Color(0xFF1565C0)   // トスボールバッジ文字

// --- 学年分布スタックバー ---
val Grade6ColorLight       = Color(0xFF2563EB)
val Grade6ColorDark        = Color(0xFF60A5FA)
val Grade5ColorLight       = Color(0xFF0D9488)
val Grade5ColorDark        = Color(0xFF2DD4BF)
val Grade4ColorLight       = Color(0xFF16A34A)
val Grade4ColorDark        = Color(0xFF4ADE80)
val Grade3ColorLight       = Color(0xFFD97706)
val Grade3ColorDark        = Color(0xFFFBBF24)
val Grade2ColorLight       = Color(0xFFEA580C)
val Grade2ColorDark        = Color(0xFFFB923C)
val Grade1ColorLight       = Color(0xFFDB2777)
val Grade1ColorDark        = Color(0xFFF472B6)
val GradePreColorLight     = Color(0xFF7C3AED)
val GradePreColorDark      = Color(0xFFA78BFA)
val GradeOtherColorLight   = Color(0xFF64748B)
val GradeOtherColorDark    = Color(0xFF94A3B8)

fun gradeDistributionColor(gradeKey: String, isDark: Boolean): Color = when (gradeKey.trim()) {
    "6年" -> if (isDark) Grade6ColorDark else Grade6ColorLight
    "5年" -> if (isDark) Grade5ColorDark else Grade5ColorLight
    "4年" -> if (isDark) Grade4ColorDark else Grade4ColorLight
    "3年" -> if (isDark) Grade3ColorDark else Grade3ColorLight
    "2年" -> if (isDark) Grade2ColorDark else Grade2ColorLight
    "1年" -> if (isDark) Grade1ColorDark else Grade1ColorLight
    "未入団" -> if (isDark) GradePreColorDark else GradePreColorLight
    else -> if (isDark) GradeOtherColorDark else GradeOtherColorLight
}


