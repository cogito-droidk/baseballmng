package com.example.baseballscoresheet.ui.detail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfDocument
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameHighlightGenerator
import com.example.baseballscoresheet.data.GameSubstitution
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.ui.components.AppToast
import com.example.baseballscoresheet.ui.score.LiveGameState
import com.example.baseballscoresheet.ui.score.ScoreSheetModel
import com.example.baseballscoresheet.ui.share.ShareFileHelper
import java.io.FileOutputStream
import kotlin.math.ceil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal object GameDetailExportHelper {

    fun buildTextReport(
        game: Game,
        visitorTeam: Team?,
        homeTeam: Team?,
        liveState: LiveGameState,
        pitchRecords: List<PitchRecord>,
        allPlayers: List<Player>,
        topSheetModel: ScoreSheetModel,
        bottomSheetModel: ScoreSheetModel
    ): String = GameHighlightGenerator.generate(
        game = game,
        visitorTeam = visitorTeam,
        homeTeam = homeTeam,
        liveState = liveState,
        pitchRecords = pitchRecords,
        allPlayers = allPlayers,
        visitorPitchers = bottomSheetModel.opponentPitchers,
        homePitchers = topSheetModel.opponentPitchers
    ).fullText

    fun copyTextReport(context: Context, textReport: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("試合結果速報", textReport))
        AppToast.show("試合結果テキストをコピーしました！", longDuration = true)
    }

    fun shareTextReport(context: Context, textReport: String) {
        val shared = ShareFileHelper.sharePlainText(
            context = context,
            text = textReport,
            chooserTitle = "試合結果をテキスト共有"
        )
        if (!shared) {
            AppToast.show("テキスト共有に失敗しました")
        }
    }

    suspend fun shareCustomBitmapAsync(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
        chooserTitle: String
    ) {
        try {
            val file = withContext(Dispatchers.IO) {
                ShareFileHelper.createSharedFile(
                    context = context,
                    subDir = "game_images",
                    rawFileName = fileName,
                    extension = "png"
                ).also { target ->
                    FileOutputStream(target).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
                }
            }
            val shared = ShareFileHelper.shareFile(
                context = context,
                file = file,
                mimeType = "image/png",
                chooserTitle = chooserTitle
            )
            if (!shared) {
                AppToast.show("画像の共有に失敗しました")
            }
        } finally {
            bitmap.recycle()
        }
    }

    suspend fun saveCustomBitmapAsync(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
        successMessage: String
    ) {
        try {
            val outcome = ShareFileHelper.saveBitmapToGalleryOrShareFallback(
                context = context,
                bitmap = bitmap,
                fileName = fileName,
                shareSubDir = "game_images"
            )
            when (outcome) {
                ShareFileHelper.GallerySaveOutcome.SavedToGallery -> AppToast.show(successMessage)
                ShareFileHelper.GallerySaveOutcome.SharedFallback -> Unit
                ShareFileHelper.GallerySaveOutcome.Failed -> AppToast.show("画像の保存に失敗しました")
            }
        } finally {
            bitmap.recycle()
        }
    }

    suspend fun shareScoreSheetImage(
        context: Context,
        game: Game,
        visitorTeam: Team?,
        homeTeam: Team?,
        model: ScoreSheetModel,
        isTop: Boolean,
        substitutions: List<GameSubstitution>,
        allPlayers: List<Player>
    ) {
        val side = if (isTop) visitorTeam?.abbreviation ?: "visitor" else homeTeam?.abbreviation ?: "home"
        val bitmap = withContext(Dispatchers.Default) {
            ScoreSheetRenderer.renderToBitmap(model, scale = 2.2f, substitutions = substitutions, allPlayers = allPlayers)
        }
        if (bitmap == null) {
            AppToast.show("画像生成に失敗しました（メモリ不足）")
            return
        }
        shareCustomBitmapAsync(context, bitmap, "score_${game.date}_$side.png", "スコアシート画像を共有")
    }

    suspend fun saveScoreSheetImage(
        context: Context,
        game: Game,
        visitorTeam: Team?,
        homeTeam: Team?,
        model: ScoreSheetModel,
        isTop: Boolean,
        substitutions: List<GameSubstitution>,
        allPlayers: List<Player>
    ) {
        val teamName = if (isTop) visitorTeam?.name ?: "先攻" else homeTeam?.name ?: "後攻"
        val bitmap = withContext(Dispatchers.Default) {
            ScoreSheetRenderer.renderToBitmap(
                model = model,
                scale = 2.2f,
                substitutions = substitutions,
                allPlayers = allPlayers,
                maxDimensionPx = 8192
            )
        }
        if (bitmap == null) {
            AppToast.show("画像生成に失敗しました（メモリ不足）")
            return
        }
        saveCustomBitmapAsync(context, bitmap, "score_${game.date}_${teamName}.png", "${teamName}のスコアシート画像を保存しました")
    }

    suspend fun shareHighlightWithScoreboardImage(
        context: Context,
        game: Game,
        visitorTeam: Team?,
        homeTeam: Team?,
        liveState: LiveGameState,
        highlightText: String
    ) {
        val visitorName = visitorTeam?.name ?: "先攻"
        val homeName = homeTeam?.name ?: "後攻"
        val visitorAbbr = visitorTeam?.abbreviation?.ifBlank { visitorName } ?: "先攻"
        val homeAbbr = homeTeam?.abbreviation?.ifBlank { homeName } ?: "後攻"
        val fileName = "scoreboard_${game.date}_${visitorAbbr}_vs_${homeAbbr}.png"
        val bitmap = withContext(Dispatchers.Default) {
            createScoreboardShareBitmap(
                game = game,
                visitorName = visitorName,
                homeName = homeName,
                visitorAbbr = visitorAbbr,
                homeAbbr = homeAbbr,
                liveState = liveState
            )
        }
        if (bitmap == null) {
            AppToast.show("画像生成に失敗しました（メモリ不足）")
            return
        }
        try {
            val file = withContext(Dispatchers.IO) {
                ShareFileHelper.createSharedFile(
                    context = context,
                    subDir = "game_images",
                    rawFileName = fileName,
                    extension = "png"
                ).also { target ->
                    FileOutputStream(target).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
                }
            }
            val shared = ShareFileHelper.shareFile(
                context = context,
                file = file,
                mimeType = "image/png",
                chooserTitle = "スコアボード画像と速報を共有",
                text = highlightText
            )
            if (!shared) {
                AppToast.show("スコアボード画像の共有に失敗しました")
            }
        } finally {
            bitmap.recycle()
        }
    }

    suspend fun exportTeamComparisonImage(
        context: Context,
        game: Game,
        visitorTeam: Team?,
        homeTeam: Team?,
        liveState: LiveGameState,
        totalVisitor: Int,
        totalHome: Int,
        share: Boolean
    ) {
        val fileName = "team_stats_${game.date}_${visitorTeam?.abbreviation ?: "V"}_vs_${homeTeam?.abbreviation ?: "H"}.png"
        val visitorName = visitorTeam?.name ?: "先攻"
        val homeName = homeTeam?.name ?: "後攻"
        val bitmap = withContext(Dispatchers.Default) {
            createTeamComparisonBitmap(
                game = game,
                visitorName = visitorName,
                homeName = homeName,
                visitorStats = liveState.visitorTeamStats,
                homeStats = liveState.homeTeamStats,
                totalVisitor = totalVisitor,
                totalHome = totalHome
            )
        }
        if (bitmap == null) {
            AppToast.show("画像生成に失敗しました（メモリ不足）")
            return
        }
        if (share) {
            shareCustomBitmapAsync(context, bitmap, fileName, "チーム別表の画像を共有")
        } else {
            saveCustomBitmapAsync(context, bitmap, fileName, "チーム別表の画像を保存しました")
        }
    }

    suspend fun exportTeamCombinedStatsImage(
        context: Context,
        game: Game,
        visitorTeam: Team?,
        homeTeam: Team?,
        topSheetModel: ScoreSheetModel,
        bottomSheetModel: ScoreSheetModel,
        liveState: LiveGameState,
        totalVisitor: Int,
        totalHome: Int,
        isVisitor: Boolean,
        share: Boolean
    ) {
        val teamName = if (isVisitor) visitorTeam?.name ?: "先攻" else homeTeam?.name ?: "後攻"
        val teamAbbr = if (isVisitor) visitorTeam?.abbreviation ?: "V" else homeTeam?.abbreviation ?: "H"
        val sideLabel = if (isVisitor) "先攻" else "後攻"
        val battingRows = if (isVisitor) topSheetModel.rows else bottomSheetModel.rows
        val battingTotal = if (isVisitor) liveState.visitorTeamStats else liveState.homeTeamStats
        val pitchers = if (isVisitor) bottomSheetModel.opponentPitchers else topSheetModel.opponentPitchers
        val visitorName = visitorTeam?.name ?: "先攻"
        val homeName = homeTeam?.name ?: "後攻"
        val fileName = "team_result_${game.date}_${teamAbbr}.png"
        val bitmap = withContext(Dispatchers.Default) {
            createTeamStatsSummaryBitmap(
                game = game,
                teamName = teamName,
                sideLabel = sideLabel,
                visitorName = visitorName,
                homeName = homeName,
                totalVisitor = totalVisitor,
                totalHome = totalHome,
                battingRows = battingRows,
                teamBattingTotal = battingTotal,
                pitchers = pitchers
            )
        }
        if (bitmap == null) {
            AppToast.show("画像生成に失敗しました（メモリ不足）")
            return
        }
        if (share) {
            shareCustomBitmapAsync(context, bitmap, fileName, "${teamName}の打撃・投手成績を共有")
        } else {
            saveCustomBitmapAsync(context, bitmap, fileName, "${teamName}の打撃・投手成績を保存しました")
        }
    }

    suspend fun exportToPdf(
        context: Context,
        game: Game,
        visitorTeam: Team?,
        homeTeam: Team?,
        topSheetModel: ScoreSheetModel,
        bottomSheetModel: ScoreSheetModel,
        substitutions: List<GameSubstitution>,
        allPlayers: List<Player>
    ) {
        val fileName = "score_${game.date}_${visitorTeam?.abbreviation ?: "V"}_vs_${homeTeam?.abbreviation ?: "H"}"
        val file = withContext(Dispatchers.IO) {
            val pdfDocument = PdfDocument()
            try {
                val topPageWidthPt = ScoreSheetLayoutHelper.computePageWidth(topSheetModel.maxColumn, ScoreSheetRenderer.PAGE_WIDTH)
                val bottomPageWidthPt = ScoreSheetLayoutHelper.computePageWidth(bottomSheetModel.maxColumn, ScoreSheetRenderer.PAGE_WIDTH)
                val sharedPageWidthPt = maxOf(topPageWidthPt, bottomPageWidthPt)
                val pageInfo1 = PdfDocument.PageInfo.Builder(ceil(sharedPageWidthPt).toInt(), ScoreSheetRenderer.PAGE_HEIGHT, 1).create()
                val page1 = pdfDocument.startPage(pageInfo1)
                ScoreSheetRenderer.drawScoreSheet(
                    canvas = page1.canvas,
                    model = topSheetModel,
                    substitutions = substitutions,
                    allPlayers = allPlayers,
                    pageWidthOverride = sharedPageWidthPt
                )
                pdfDocument.finishPage(page1)

                val pageInfo2 = PdfDocument.PageInfo.Builder(ceil(sharedPageWidthPt).toInt(), ScoreSheetRenderer.PAGE_HEIGHT, 2).create()
                val page2 = pdfDocument.startPage(pageInfo2)
                ScoreSheetRenderer.drawScoreSheet(
                    canvas = page2.canvas,
                    model = bottomSheetModel,
                    substitutions = substitutions,
                    allPlayers = allPlayers,
                    pageWidthOverride = sharedPageWidthPt
                )
                pdfDocument.finishPage(page2)

                ShareFileHelper.createSharedFile(
                    context = context,
                    subDir = "game_pdf",
                    rawFileName = fileName,
                    extension = "pdf"
                ).also { target ->
                    FileOutputStream(target).use { pdfDocument.writeTo(it) }
                }
            } finally {
                pdfDocument.close()
            }
        }
        val shared = ShareFileHelper.shareFile(
            context = context,
            file = file,
            mimeType = "application/pdf",
            chooserTitle = "スコアシートPDFを共有"
        )
        if (!shared) {
            AppToast.show("PDF出力に失敗しました")
        }
    }
}
