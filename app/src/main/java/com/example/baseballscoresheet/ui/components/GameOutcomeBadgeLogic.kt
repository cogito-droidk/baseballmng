package com.example.baseballscoresheet.ui.components

import androidx.compose.ui.graphics.Color
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameOutcome
import com.example.baseballscoresheet.data.GameOutcomeLogic
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.theme.BadgeDrawBgDark
import com.example.baseballscoresheet.theme.BadgeDrawBgLight
import com.example.baseballscoresheet.theme.BadgeDrawBorderDark
import com.example.baseballscoresheet.theme.BadgeDrawBorderLight
import com.example.baseballscoresheet.theme.BadgeDrawFgDark
import com.example.baseballscoresheet.theme.BadgeDrawFgLight
import com.example.baseballscoresheet.theme.BadgeInProgressBgDark
import com.example.baseballscoresheet.theme.BadgeInProgressBgLight
import com.example.baseballscoresheet.theme.BadgeInProgressBorderDark
import com.example.baseballscoresheet.theme.BadgeInProgressBorderLight
import com.example.baseballscoresheet.theme.BadgeInProgressDotDark
import com.example.baseballscoresheet.theme.BadgeInProgressDotLight
import com.example.baseballscoresheet.theme.BadgeInProgressFgDark
import com.example.baseballscoresheet.theme.BadgeInProgressFgLight
import com.example.baseballscoresheet.theme.BadgeLossBgDark
import com.example.baseballscoresheet.theme.BadgeLossBgLight
import com.example.baseballscoresheet.theme.BadgeLossBorderDark
import com.example.baseballscoresheet.theme.BadgeLossBorderLight
import com.example.baseballscoresheet.theme.BadgeLossFgDark
import com.example.baseballscoresheet.theme.BadgeLossFgLight
import com.example.baseballscoresheet.theme.BadgeWinBgDark
import com.example.baseballscoresheet.theme.BadgeWinBgLight
import com.example.baseballscoresheet.theme.BadgeWinBorderDark
import com.example.baseballscoresheet.theme.BadgeWinBorderLight
import com.example.baseballscoresheet.theme.BadgeWinFgDark
import com.example.baseballscoresheet.theme.BadgeWinFgLight
import kotlin.math.pow

/**
 * 試合一覧・直近試合一覧で表示する勝敗・進行ステータスバッジの種別。
 */
enum class GameResultBadgeType(
    val symbol: String,
    val shortLabel: String,
    val contentDescription: String
) {
    WIN(symbol = "○", shortLabel = "勝", contentDescription = "勝利"),
    LOSS(symbol = "×", shortLabel = "負", contentDescription = "敗戦"),
    DRAW(symbol = "△", shortLabel = "分", contentDescription = "引き分け"),
    IN_PROGRESS(symbol = "", shortLabel = "進行中", contentDescription = "試合進行中"),
    FINISHED_NEUTRAL(symbol = "", shortLabel = "終了", contentDescription = "試合終了");

    val displayText: String
        get() = if (symbol.isNotEmpty()) "$symbol$shortLabel" else shortLabel
}

/**
 * 試合一覧カード向けの得点・勝敗サマリー。
 */
data class GameScoreSummary(
    val visitorScore: Int,
    val homeScore: Int,
    val myTeamScore: Int?,
    val opponentScore: Int?,
    val badgeType: GameResultBadgeType
)

/**
 * バッジの配色パレット（ライト／ダーク両対応）。
 */
data class GameOutcomeBadgePalette(
    val containerColor: Color,
    val contentColor: Color,
    val borderColor: Color,
    val dotColor: Color? = null
)

/**
 * 自チーム視点の勝敗判定・バッジ種別決定・配色決定を担う純粋ロジック。
 */
object GameOutcomeBadgeLogic {

    fun fromOutcome(outcome: GameOutcome): GameResultBadgeType = when (outcome) {
        GameOutcome.WIN -> GameResultBadgeType.WIN
        GameOutcome.LOSS -> GameResultBadgeType.LOSS
        GameOutcome.DRAW -> GameResultBadgeType.DRAW
    }

    /**
     * 自チーム得点・相手得点・終了理由から勝敗バッジ種別を判定する。
     * StatsCalculator の勝敗判定ルールと一致させる。
     */
    fun resolveOutcome(
        myScore: Int,
        opponentScore: Int,
        endReason: String = ""
    ): GameResultBadgeType = when {
        myScore > opponentScore -> GameResultBadgeType.WIN
        myScore < opponentScore -> GameResultBadgeType.LOSS
        GameOutcomeLogic.isLotteryWin(endReason) -> GameResultBadgeType.WIN
        GameOutcomeLogic.isLotteryLoss(endReason) -> GameResultBadgeType.LOSS
        else -> GameResultBadgeType.DRAW
    }

    /**
     * 1試合分の得点と自チーム視点の勝敗バッジ種別を算出する。
     */
    fun resolveForGame(
        game: Game,
        pitchRecords: List<PitchRecord>,
        myTeamId: Long?
    ): GameScoreSummary {
        val isIntrasquad = myTeamId != null && game.homeTeamId == myTeamId && game.visitorTeamId == myTeamId
        val manual = game.manualStats
        if (manual != null) {
            val myScore = manual.myTeamScore.coerceAtLeast(0)
            val oppScore = manual.opponentScore.coerceAtLeast(0)
            val isHome = myTeamId != null && game.homeTeamId == myTeamId
            val visitorScore = if (isHome) oppScore else myScore
            val homeScore = if (isHome) myScore else oppScore
            val badgeType = if (!game.isFinished) {
                GameResultBadgeType.IN_PROGRESS
            } else if (isIntrasquad) {
                GameResultBadgeType.FINISHED_NEUTRAL
            } else {
                val hasOverride = manual.winsOverride != null ||
                    manual.lossesOverride != null ||
                    manual.drawsOverride != null
                if (hasOverride) {
                    val wins = (manual.winsOverride ?: 0).coerceAtLeast(0)
                    val losses = (manual.lossesOverride ?: 0).coerceAtLeast(0)
                    when {
                        wins > 0 && losses == 0 -> GameResultBadgeType.WIN
                        losses > 0 && wins == 0 -> GameResultBadgeType.LOSS
                        else -> GameResultBadgeType.DRAW
                    }
                } else {
                    resolveOutcome(myScore, oppScore, game.endReason)
                }
            }
            return GameScoreSummary(
                visitorScore = visitorScore,
                homeScore = homeScore,
                myTeamScore = if (isIntrasquad) null else myScore,
                opponentScore = if (isIntrasquad) null else oppScore,
                badgeType = badgeType
            )
        }

        var visitorScore = 0
        var homeScore = 0
        for (rec in pitchRecords) {
            if (rec.gameId != game.id) continue
            val runs = rec.runsScored
            if (runs > 0) {
                if (rec.isTop) visitorScore += runs else homeScore += runs
            }
        }

        val myScore: Int?
        val oppScore: Int?
        when {
            isIntrasquad -> {
                myScore = null
                oppScore = null
            }
            myTeamId != null && game.homeTeamId == myTeamId -> {
                myScore = homeScore
                oppScore = visitorScore
            }
            myTeamId != null && game.visitorTeamId == myTeamId -> {
                myScore = visitorScore
                oppScore = homeScore
            }
            else -> {
                myScore = null
                oppScore = null
            }
        }

        val badgeType = when {
            !game.isFinished -> GameResultBadgeType.IN_PROGRESS
            isIntrasquad || myScore == null || oppScore == null -> GameResultBadgeType.FINISHED_NEUTRAL
            else -> resolveOutcome(myScore, oppScore, game.endReason)
        }

        return GameScoreSummary(
            visitorScore = visitorScore,
            homeScore = homeScore,
            myTeamScore = myScore,
            opponentScore = oppScore,
            badgeType = badgeType
        )
    }

    /**
     * 複数試合の得点・勝敗サマリーを一括算出する（pitchRecords を1回だけグルーピング）。
     */
    fun buildGameScoreSummaries(
        games: List<Game>,
        pitchRecords: List<PitchRecord>,
        myTeamId: Long?
    ): Map<Long, GameScoreSummary> {
        val recordsByGame = pitchRecords.groupBy { it.gameId }
        return games.associate { game ->
            val gameRecords = recordsByGame[game.id].orEmpty()
            game.id to resolveForGame(game, gameRecords, myTeamId)
        }
    }

    fun formatScoreText(summary: GameScoreSummary): String =
        "${summary.visitorScore} - ${summary.homeScore}"

    /**
     * バッジ種別とテーマ（ライト／ダーク）に応じたセマンティック配色を返す。
     * FINISHED_NEUTRAL は呼び出し側の MaterialTheme.colorScheme を使用するため null を返す。
     */
    fun resolveSemanticPalette(
        badgeType: GameResultBadgeType,
        isDark: Boolean
    ): GameOutcomeBadgePalette? = when (badgeType) {
        GameResultBadgeType.WIN -> if (isDark) {
            GameOutcomeBadgePalette(BadgeWinBgDark, BadgeWinFgDark, BadgeWinBorderDark)
        } else {
            GameOutcomeBadgePalette(BadgeWinBgLight, BadgeWinFgLight, BadgeWinBorderLight)
        }
        GameResultBadgeType.LOSS -> if (isDark) {
            GameOutcomeBadgePalette(BadgeLossBgDark, BadgeLossFgDark, BadgeLossBorderDark)
        } else {
            GameOutcomeBadgePalette(BadgeLossBgLight, BadgeLossFgLight, BadgeLossBorderLight)
        }
        GameResultBadgeType.DRAW -> if (isDark) {
            GameOutcomeBadgePalette(BadgeDrawBgDark, BadgeDrawFgDark, BadgeDrawBorderDark)
        } else {
            GameOutcomeBadgePalette(BadgeDrawBgLight, BadgeDrawFgLight, BadgeDrawBorderLight)
        }
        GameResultBadgeType.IN_PROGRESS -> if (isDark) {
            GameOutcomeBadgePalette(
                containerColor = BadgeInProgressBgDark,
                contentColor = BadgeInProgressFgDark,
                borderColor = BadgeInProgressBorderDark,
                dotColor = BadgeInProgressDotDark
            )
        } else {
            GameOutcomeBadgePalette(
                containerColor = BadgeInProgressBgLight,
                contentColor = BadgeInProgressFgLight,
                borderColor = BadgeInProgressBorderLight,
                dotColor = BadgeInProgressDotLight
            )
        }
        GameResultBadgeType.FINISHED_NEUTRAL -> null
    }

    /**
     * WCAG 2.1 の相対輝度から2色間のコントラスト比を算出する（テスト・品質検証用）。
     */
    fun contrastRatio(foreground: Color, background: Color): Double {
        val l1 = relativeLuminance(foreground)
        val l2 = relativeLuminance(background)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun relativeLuminance(color: Color): Double {
        fun linearize(channel: Float): Double {
            val c = channel.toDouble().coerceIn(0.0, 1.0)
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linearize(color.red) +
            0.7152 * linearize(color.green) +
            0.0722 * linearize(color.blue)
    }
}
