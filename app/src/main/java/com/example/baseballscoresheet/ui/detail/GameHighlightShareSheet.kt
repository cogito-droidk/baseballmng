package com.example.baseballscoresheet.ui.detail

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.example.baseballscoresheet.ui.components.AppToast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameHighlightGenerator
import com.example.baseballscoresheet.data.GameHighlightOptions
import com.example.baseballscoresheet.data.HighlightTeamScope
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PlayerNamePrivacyMode
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.SectionLabel
import com.example.baseballscoresheet.ui.icons.outlined.ContentCopy
import com.example.baseballscoresheet.ui.icons.outlined.Image
import com.example.baseballscoresheet.ui.score.GameStateReducer
import com.example.baseballscoresheet.ui.score.LiveGameState
import com.example.baseballscoresheet.ui.score.PitcherGameStats
import com.example.baseballscoresheet.ui.share.ShareFileHelper

/**
 * 試合ハイライト・LINE速報テキストのプレビュー・プライバシー切替・共有を行うボトムシート。
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun GameHighlightShareSheet(
    game: Game,
    visitorTeam: Team?,
    homeTeam: Team?,
    liveState: LiveGameState,
    pitchRecords: List<PitchRecord>,
    allPlayers: List<Player>,
    visitorPitchers: List<Pair<Player, PitcherGameStats>>,
    homePitchers: List<Pair<Player, PitcherGameStats>>,
    onShareWithScoreboardImage: (highlightText: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var privacyModeName by rememberSaveable { mutableStateOf(PlayerNamePrivacyMode.FULL_NAME.name) }
    var teamScopeName by rememberSaveable { mutableStateOf(HighlightTeamScope.MY_TEAM_ONLY.name) }
    var includeScoreboard by rememberSaveable { mutableStateOf(true) }
    var includeKeyMoments by rememberSaveable { mutableStateOf(true) }
    var includePlayerHighlights by rememberSaveable { mutableStateOf(true) }
    var includePitchingSummary by rememberSaveable { mutableStateOf(true) }

    val privacyMode = remember(privacyModeName) {
        PlayerNamePrivacyMode.entries.find { it.name == privacyModeName }
            ?: PlayerNamePrivacyMode.FULL_NAME
    }
    val teamScope = remember(teamScopeName) {
        HighlightTeamScope.entries.find { it.name == teamScopeName }
            ?: HighlightTeamScope.MY_TEAM_ONLY
    }
    val hasMyTeam = visitorTeam?.isMyTeam == true || homeTeam?.isMyTeam == true

    val options = remember(
        privacyMode,
        teamScope,
        includeScoreboard,
        includeKeyMoments,
        includePlayerHighlights,
        includePitchingSummary
    ) {
        GameHighlightOptions(
            privacyMode = privacyMode,
            teamScope = teamScope,
            includeScoreboard = includeScoreboard,
            includeKeyMoments = includeKeyMoments,
            includePlayerHighlights = includePlayerHighlights,
            includePitchingSummary = includePitchingSummary
        )
    }

    val highlight = remember(
        game,
        visitorTeam,
        homeTeam,
        liveState,
        pitchRecords,
        allPlayers,
        visitorPitchers,
        homePitchers,
        options
    ) {
        GameHighlightGenerator.generate(
            game = game,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            liveState = liveState,
            pitchRecords = pitchRecords,
            allPlayers = allPlayers,
            visitorPitchers = visitorPitchers,
            homePitchers = homePitchers,
            options = options
        )
    }

    val visitorLabel = visitorTeam?.abbreviation?.ifBlank { visitorTeam.name } ?: "先攻"
    val homeLabel = homeTeam?.abbreviation?.ifBlank { homeTeam.name } ?: "後攻"
    val subtitle = "$visitorLabel ${liveState.visitorTotalRuns} - ${liveState.homeTotalRuns} $homeLabel（${game.date}）"

    AppFormBottomSheet(
        title = "試合ハイライト・LINE速報",
        subtitle = subtitle,
        dismissText = "閉じる",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            // 選手名のプライバシー表記切替
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                SectionLabel(title = "選手名の表記（プライバシー設定）")
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    PlayerNamePrivacyMode.entries.forEach { mode ->
                        FilterChip(
                            selected = privacyMode == mode,
                            onClick = { privacyModeName = mode.name },
                            label = {
                                Text(
                                    text = mode.label,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        )
                    }
                }
            }

            // 対象チーム切替（自チーム対戦時のみ表示）
            if (hasMyTeam) {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    SectionLabel(title = "ピックアップ対象")
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        HighlightTeamScope.entries.forEach { scope ->
                            FilterChip(
                                selected = teamScope == scope,
                                onClick = { teamScopeName = scope.name },
                                label = {
                                    Text(
                                        text = scope.label,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            )
                        }
                    }
                }
            }

            // 含める項目トグル
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                SectionLabel(title = "テキストに含める項目")
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    FilterChip(
                        selected = includeScoreboard,
                        onClick = { includeScoreboard = !includeScoreboard },
                        label = { Text("スコアボード", maxLines = 1, softWrap = false) }
                    )
                    FilterChip(
                        selected = includeKeyMoments,
                        onClick = { includeKeyMoments = !includeKeyMoments },
                        label = { Text("見どころ", maxLines = 1, softWrap = false) }
                    )
                    FilterChip(
                        selected = includePlayerHighlights,
                        onClick = { includePlayerHighlights = !includePlayerHighlights },
                        label = { Text("個人打撃", maxLines = 1, softWrap = false) }
                    )
                    FilterChip(
                        selected = includePitchingSummary,
                        onClick = { includePitchingSummary = !includePitchingSummary },
                        label = { Text("投手成績", maxLines = 1, softWrap = false) }
                    )
                }
            }

            // プレビュー
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                SectionLabel(
                    title = "速報テキストプレビュー",
                    trailing = {
                        Text(
                            text = "${highlight.fullText.length}文字",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
                FlatSectionCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    SelectionContainer {
                        Text(
                            text = highlight.fullText,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.md)
                        )
                    }
                }
            }

            // 共有・コピーアクション
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    OutlinedButton(
                        onClick = {
                            ShareFileHelper.copyTextToClipboard(
                                context = context,
                                label = "試合ハイライト速報",
                                text = highlight.fullText,
                                toastMessage = "ハイライトテキストをコピーしました"
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Text("コピー", maxLines = 1, softWrap = false)
                    }
                    Button(
                        onClick = {
                            val shared = ShareFileHelper.sharePlainText(
                                context = context,
                                text = highlight.fullText,
                                chooserTitle = "LINE等でハイライトを共有"
                            )
                            if (!shared) {
                                AppToast.show("テキスト共有に失敗しました")
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Text("テキスト共有", maxLines = 1, softWrap = false)
                    }
                }

                OutlinedButton(
                    onClick = { onShareWithScoreboardImage(highlight.fullText) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Image,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text(
                        text = "スコアボード画像とセットで共有",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.xs))
        }
    }
}

/**
 * LINE等の速報共有向けに、試合結果とイニング別スコアボードを1枚のコンパクトな PNG 画像として描画する。
 */
internal fun createScoreboardShareBitmap(
    game: Game,
    visitorName: String,
    homeName: String,
    visitorAbbr: String,
    homeAbbr: String,
    liveState: LiveGameState
): Bitmap? {
    val width = 1080
    val height = 430
    val bitmap = com.example.baseballscoresheet.ui.components.safeCreateBitmap(width, height) ?: return null
    val canvas = Canvas(bitmap)
    canvas.drawColor(android.graphics.Color.WHITE)

    val primaryColor = android.graphics.Color.rgb(22, 101, 52)
    val darkText = android.graphics.Color.rgb(15, 23, 42)
    val mutedText = android.graphics.Color.rgb(71, 85, 105)
    val headerBg = android.graphics.Color.rgb(226, 232, 240)
    val borderColor = android.graphics.Color.rgb(203, 213, 225)

    val titlePaint = Paint().apply {
        isAntiAlias = true
        color = darkText
        textSize = 34f
        isFakeBoldText = true
    }
    val subPaint = Paint().apply {
        isAntiAlias = true
        color = mutedText
        textSize = 22f
    }
    val scoreHeaderPaint = Paint().apply {
        isAntiAlias = true
        color = primaryColor
        textSize = 36f
        isFakeBoldText = true
    }
    val headerBgPaint = Paint().apply { color = headerBg }
    val cellHeaderPaint = Paint().apply {
        isAntiAlias = true
        color = darkText
        textSize = 22f
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }
    val cellPaint = Paint().apply {
        isAntiAlias = true
        color = darkText
        textSize = 24f
        textAlign = Paint.Align.CENTER
    }
    val teamCellPaint = Paint().apply {
        isAntiAlias = true
        color = darkText
        textSize = 24f
        isFakeBoldText = true
        textAlign = Paint.Align.LEFT
    }
    val totalCellPaint = Paint().apply {
        isAntiAlias = true
        color = primaryColor
        textSize = 26f
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }
    val linePaint = Paint().apply {
        color = borderColor
        strokeWidth = 2f
    }

    val totalVisitor = liveState.visitorTotalRuns
    val totalHome = liveState.homeTotalRuns
    val endSuffix = if (game.endReason.isNotBlank()) "（${game.endReason}）" else ""

    // ヘッダー情報（自動縮小でチーム名全文を表示）
    fun drawFittedLine(text: String, x: Float, y: Float, maxW: Float, basePaint: Paint, minRatio: Float = 0.65f) {
        val p = Paint(basePaint)
        val minSize = p.textSize * minRatio
        while (p.textSize > minSize && p.measureText(text) > maxW) {
            p.textSize -= 1f
        }
        canvas.drawText(text, x, y, p)
    }

    val maxHeaderW = width - 88f
    val headerTitle = game.tournamentName.trim().ifEmpty { "試合スコアボード" }
    drawFittedLine(headerTitle, 44f, 56f, maxHeaderW, titlePaint)
    val metaLine = buildString {
        append(game.date)
        if (game.location.isNotBlank()) append("  ${game.location.trim()}")
    }
    drawFittedLine(metaLine, 44f, 90f, maxHeaderW, subPaint)
    val matchupLine = "$visitorName $totalVisitor - $totalHome $homeName$endSuffix"
    drawFittedLine(matchupLine, 44f, 144f, maxHeaderW, scoreHeaderPaint, minRatio = 0.55f)

    // スコアボード表（延長10回以上は全イニング表示のため列幅を自動調整）
    val maxInn = maxOf(
        liveState.inning,
        liveState.visitorInningScores.size,
        liveState.homeInningScores.size,
        7
    )

    val tableLeft = 44f
    val tableRight = width - 44f
    val teamColW = 190f
    val rheColW = 68f
    val inningAreaW = (tableRight - tableLeft) - teamColW - rheColW * 3
    val innColW = inningAreaW / maxInn

    val topY = 178f
    val headerH = 52f
    val rowH = 74f

    // ヘッダー行背景
    canvas.drawRect(tableLeft, topY, tableRight, topY + headerH, headerBgPaint)
    canvas.drawText("チーム", tableLeft + 16f, topY + 34f, teamCellPaint)
    val scaledInnHeaderPaint = Paint(cellHeaderPaint).apply {
        if (innColW < 48f) textSize = (textSize * (innColW / 48f)).coerceAtLeast(14f)
    }
    val scaledCellPaint = Paint(cellPaint).apply {
        if (innColW < 48f) textSize = (textSize * (innColW / 48f)).coerceAtLeast(14f)
    }
    val scaledTotalCellPaint = Paint(totalCellPaint).apply {
        if (innColW < 48f) textSize = (textSize * (innColW / 48f)).coerceAtLeast(14f)
    }
    for (inn in 1..maxInn) {
        val cx = tableLeft + teamColW + (inn - 0.5f) * innColW
        canvas.drawText(inn.toString(), cx, topY + 34f, scaledInnHeaderPaint)
    }
    val rheStartX = tableLeft + teamColW + inningAreaW
    canvas.drawText("計", rheStartX + rheColW * 0.5f, topY + 34f, scaledInnHeaderPaint)
    canvas.drawText("安", rheStartX + rheColW * 1.5f, topY + 34f, scaledInnHeaderPaint)
    canvas.drawText("失", rheStartX + rheColW * 2.5f, topY + 34f, scaledInnHeaderPaint)

    // 先攻行 / 後攻行
    val vY = topY + headerH
    val hY = vY + rowH

    fun drawTeamRow(y: Float, label: String, isTopTeam: Boolean) {
        val textY = y + 46f
        drawFittedLine(label, tableLeft + 16f, textY, teamColW - 24f, teamCellPaint, minRatio = 0.6f)
        for (inn in 1..maxInn) {
            val cellText = GameStateReducer.resolveScoreboardCellText(
                inning = inn,
                isTopTeam = isTopTeam,
                currentInning = liveState.inning,
                currentIsTop = liveState.isTop,
                isGameFinished = game.isFinished,
                score = if (isTopTeam) {
                    liveState.visitorInningScores.getOrNull(inn - 1)
                } else {
                    liveState.homeInningScores.getOrNull(inn - 1)
                },
                hasTeamBattedInInning = if (isTopTeam) {
                    inn in liveState.visitorBattedInnings
                } else {
                    inn in liveState.homeBattedInnings
                },
                visitorTotalRuns = totalVisitor,
                homeTotalRuns = totalHome,
                emptyPlaceholder = ""
            )
            val cx = tableLeft + teamColW + (inn - 0.5f) * innColW
            canvas.drawText(cellText, cx, textY, scaledCellPaint)
        }
        val st = if (isTopTeam) liveState.visitorTeamStats else liveState.homeTeamStats
        canvas.drawText(st.runs.toString(), rheStartX + rheColW * 0.5f, textY, scaledTotalCellPaint)
        canvas.drawText(st.hits.toString(), rheStartX + rheColW * 1.5f, textY, scaledCellPaint)
        canvas.drawText(st.errors.toString(), rheStartX + rheColW * 2.5f, textY, scaledCellPaint)
    }

    drawTeamRow(vY, visitorAbbr.ifBlank { visitorName }, isTopTeam = true)
    drawTeamRow(hY, homeAbbr.ifBlank { homeName }, isTopTeam = false)

    // 罫線
    val bottomY = hY + rowH
    canvas.drawLine(tableLeft, topY, tableRight, topY, linePaint)
    canvas.drawLine(tableLeft, vY, tableRight, vY, linePaint)
    canvas.drawLine(tableLeft, hY, tableRight, hY, linePaint)
    canvas.drawLine(tableLeft, bottomY, tableRight, bottomY, linePaint)
    canvas.drawLine(tableLeft, topY, tableLeft, bottomY, linePaint)
    canvas.drawLine(tableRight, topY, tableRight, bottomY, linePaint)
    canvas.drawLine(rheStartX, topY, rheStartX, bottomY, linePaint)

    return bitmap
}
