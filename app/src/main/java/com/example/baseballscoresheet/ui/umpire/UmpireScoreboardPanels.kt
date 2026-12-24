package com.example.baseballscoresheet.ui.umpire

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import com.example.baseballscoresheet.ui.icons.outlined.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.PitchWarningOrange
import com.example.baseballscoresheet.ui.components.ClampFontScale

@Composable
internal fun UmpireScoreboardCard(
    viewModel: UmpireViewModel,
    fillSpace: Boolean = false,
    onEditTeamNames: () -> Unit,
    onEditVisitorPitcher: (pitcherIndex: Int, uniformNumber: String) -> Unit,
    onEditHomePitcher: (pitcherIndex: Int, uniformNumber: String) -> Unit,
    modifier: Modifier = Modifier
) {
    // 得点ボード ＆ 球数
    ClampFontScale(minFontScale = 0.95f, maxFontScale = 1.15f) {
        Card(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (fillSpace) Modifier.fillMaxHeight() else Modifier)
                .padding(horizontal = AppSpacing.sm, vertical = 6.dp),
            verticalArrangement = Arrangement.Top
        ) {
            UmpireInningHeader(viewModel = viewModel)
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            UmpireMiniScoreboard(viewModel = viewModel)

            // 点数制限チェック (5点チェンジなど)
            val currentHalfScore = if (viewModel.isTopInning) {
                if (viewModel.isHomeBattingFirst) viewModel.homeInningScores.getOrNull(viewModel.inning - 1) ?: 0
                else viewModel.visitorInningScores.getOrNull(viewModel.inning - 1) ?: 0
            } else {
                if (viewModel.isHomeBattingFirst) viewModel.visitorInningScores.getOrNull(viewModel.inning - 1) ?: 0
                else viewModel.homeInningScores.getOrNull(viewModel.inning - 1) ?: 0
            }

            if (currentHalfScore >= 5) {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = { viewModel.advanceHalfInning() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PitchWarningOrange,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().height(38.dp)
                ) {
                    Text("${currentHalfScore}点到達・攻守交代（チェンジ）", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 球数・得点エリア (画面サイズに応じて伸縮しつつ最小高さを確保)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (fillSpace) Modifier.weight(1f) else Modifier),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 相手チーム側カード
                val currentVisitorPitcher = viewModel.currentVisitorPitcher
                UmpireTeamScorePitchCard(
                    isOffense = viewModel.isVisitorBatting,
                    isPitching = viewModel.isVisitorPitching,
                    teamName = viewModel.effectiveVisitorTeamName(),
                    isLocked = viewModel.isLocked,
                    fillHeight = fillSpace,
                    currentInningScore = viewModel.visitorInningScores.getOrNull(viewModel.inning - 1) ?: 0,
                    pitchCount = viewModel.visitorPitchCount,
                    pitchLimit1 = viewModel.pitchLimit1,
                    pitchLimit2 = viewModel.pitchLimit2,
                    pitcherIndex = viewModel.visitorCurrentPitcherIndex,
                    isLastPitcher = viewModel.visitorCurrentPitcherIndex >= viewModel.visitorPitchers.lastIndex,
                    pitcherUniformNumber = currentVisitorPitcher.uniformNumber,
                    onEditTeamName = onEditTeamNames,
                    onDecrementScore = {
                        viewModel.saveHistory()
                        val currentScores = viewModel.visitorInningScores.toMutableList()
                        val idx = viewModel.inning - 1
                        if (idx in currentScores.indices) {
                            currentScores[idx] = (currentScores[idx] - 1).coerceAtLeast(0)
                            viewModel.visitorInningScores = currentScores
                        }
                    },
                    onIncrementScore = {
                        viewModel.saveHistory()
                        val currentScores = viewModel.visitorInningScores.toMutableList()
                        val idx = viewModel.inning - 1
                        if (idx in currentScores.indices) {
                            currentScores[idx] = currentScores[idx] + 1
                            viewModel.visitorInningScores = currentScores
                        }
                    },
                    onPrevPitcher = { viewModel.selectPrevVisitorPitcher() },
                    onNextPitcher = { viewModel.selectNextVisitorPitcher() },
                    onEditPitcher = {
                        onEditVisitorPitcher(viewModel.visitorCurrentPitcherIndex, currentVisitorPitcher.uniformNumber)
                    }
                )

                // 中央: 先/後 切替ボタン
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(44.dp)
                ) {
                    Text("vs", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(2.dp))
                    IconButton(
                        enabled = !viewModel.isLocked,
                        onClick = {
                            viewModel.saveHistory()
                            viewModel.isHomeBattingFirst = !viewModel.isHomeBattingFirst
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SwapHoriz,
                            contentDescription = "先攻後攻の切替",
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // 自チーム側カード
                val currentHomePitcher = viewModel.currentHomePitcher
                UmpireTeamScorePitchCard(
                    isOffense = !viewModel.isHomePitching,
                    isPitching = viewModel.isHomePitching,
                    teamName = viewModel.effectiveHomeTeamName(),
                    isLocked = viewModel.isLocked,
                    fillHeight = fillSpace,
                    currentInningScore = viewModel.homeInningScores.getOrNull(viewModel.inning - 1) ?: 0,
                    pitchCount = viewModel.homePitchCount,
                    pitchLimit1 = viewModel.pitchLimit1,
                    pitchLimit2 = viewModel.pitchLimit2,
                    pitcherIndex = viewModel.homeCurrentPitcherIndex,
                    isLastPitcher = viewModel.homeCurrentPitcherIndex >= viewModel.homePitchers.lastIndex,
                    pitcherUniformNumber = currentHomePitcher.uniformNumber,
                    onEditTeamName = onEditTeamNames,
                    onDecrementScore = {
                        viewModel.saveHistory()
                        val currentScores = viewModel.homeInningScores.toMutableList()
                        val idx = viewModel.inning - 1
                        if (idx in currentScores.indices) {
                            currentScores[idx] = (currentScores[idx] - 1).coerceAtLeast(0)
                            viewModel.homeInningScores = currentScores
                        }
                    },
                    onIncrementScore = {
                        viewModel.saveHistory()
                        val currentScores = viewModel.homeInningScores.toMutableList()
                        val idx = viewModel.inning - 1
                        if (idx in currentScores.indices) {
                            currentScores[idx] = currentScores[idx] + 1
                            viewModel.homeInningScores = currentScores
                        }
                    },
                    onPrevPitcher = { viewModel.selectPrevHomePitcher() },
                    onNextPitcher = { viewModel.selectNextHomePitcher() },
                    onEditPitcher = {
                        onEditHomePitcher(viewModel.homeCurrentPitcherIndex, currentHomePitcher.uniformNumber)
                    }
                )
            }
        }
    }
    }
}

@Composable
private fun UmpireInningHeader(viewModel: UmpireViewModel) {
    // イニング（何回表裏）表示および調整ボタン (手動調整はロック中無効、表裏反転もロック中無効)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            enabled = !viewModel.isLocked && viewModel.inning > 1,
            onClick = {
                viewModel.saveHistory()
                viewModel.inning--
            },
            modifier = Modifier.size(28.dp)
        ) {
            Text("-", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }

        val inningText = "${viewModel.inning}回" + (if (viewModel.isTopInning) "表" else "裏")
        Text(
            text = inningText,
            fontSize = 19.sp,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .clickable(enabled = !viewModel.isLocked) {
                    viewModel.saveHistory()
                    viewModel.isTopInning = !viewModel.isTopInning
                }
                .padding(horizontal = 8.dp)
        )

        IconButton(
            enabled = !viewModel.isLocked,
            onClick = {
                viewModel.saveHistory()
                viewModel.inning++
            },
            modifier = Modifier.size(28.dp)
        ) {
            Text("+", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.width(AppSpacing.sm))

        FilledTonalButton(
            enabled = !viewModel.isLocked,
            onClick = {
                viewModel.saveHistory()
                viewModel.isTopInning = !viewModel.isTopInning
            },
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ),
            modifier = Modifier.height(30.dp)
        ) {
            Text("表 ↔ 裏", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun UmpireMiniScoreboard(
    viewModel: UmpireViewModel,
    isLarge: Boolean = false
) {
    // ミニスコアボードUI of イニング
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = if (isLarge) AppSpacing.xs else 0.dp),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = AppSpacing.sm,
                    vertical = if (isLarge) AppSpacing.sm else 6.dp
                )
        ) {
            val maxDisplayInning = maxOf(viewModel.maxInnings, viewModel.inning, viewModel.maxInningReached)
            val dispInnings = (1..maxDisplayInning).toList()

            if (isLarge) {
                Text(
                    text = "※スコア部分タップでイニング・表裏を切替",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = AppSpacing.xs)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 左ヘッダー
                Text(
                    text = "チーム",
                    modifier = Modifier.width(if (isLarge) 64.dp else 58.dp),
                    fontSize = if (isLarge) 12.sp else 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                // イニング番号列
                dispInnings.forEach { inn ->
                    val isCurrent = viewModel.inning == inn
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .padding(1.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (isCurrent) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
                            )
                            .clickable(enabled = true) {
                                viewModel.saveHistory()
                                viewModel.inning = inn
                            }
                            .padding(vertical = if (isLarge) 4.dp else 2.dp)
                    ) {
                        Text(
                            text = "$inn",
                            fontSize = if (isLarge) 14.sp else 13.sp,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                            color = if (isCurrent) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                // 合計
                Text(
                    text = "計",
                    modifier = Modifier.width(if (isLarge) 42.dp else 38.dp),
                    fontSize = if (isLarge) 12.sp else 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = AppSpacing.xs),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            // 先攻スコア (上段 / 表)
            val topLabel = if (viewModel.isHomeBattingFirst) "${viewModel.effectiveHomeShortLabel()}(先)" else "${viewModel.effectiveVisitorShortLabel()}(先)"
            val topScores = if (viewModel.isHomeBattingFirst) viewModel.homeInningScores else viewModel.visitorInningScores
            val topTotal = if (viewModel.isHomeBattingFirst) viewModel.homeScore else viewModel.visitorScore
            UmpireMiniScoreboardRow(
                label = topLabel,
                isTopRow = true,
                isCurrentTeamBatting = viewModel.isTopInning,
                dispInnings = dispInnings,
                scores = topScores,
                totalScore = topTotal,
                currentInning = viewModel.inning,
                currentIsTop = viewModel.isTopInning,
                maxInningReached = viewModel.maxInningReached,
                maxIsTopReached = viewModel.maxIsTopReached,
                isLarge = isLarge,
                onSelectHalf = {
                    viewModel.saveHistory()
                    viewModel.isTopInning = true
                },
                onSelectInningAndHalf = { inn ->
                    viewModel.saveHistory()
                    viewModel.inning = inn
                    viewModel.isTopInning = true
                }
            )

            Spacer(modifier = Modifier.height(AppSpacing.xs))

            // 後攻スコア (下段 / 裏)
            val bottomLabel = if (viewModel.isHomeBattingFirst) "${viewModel.effectiveVisitorShortLabel()}(後)" else "${viewModel.effectiveHomeShortLabel()}(後)"
            val bottomScores = if (viewModel.isHomeBattingFirst) viewModel.visitorInningScores else viewModel.homeInningScores
            val bottomTotal = if (viewModel.isHomeBattingFirst) viewModel.visitorScore else viewModel.homeScore
            UmpireMiniScoreboardRow(
                label = bottomLabel,
                isTopRow = false,
                isCurrentTeamBatting = !viewModel.isTopInning,
                dispInnings = dispInnings,
                scores = bottomScores,
                totalScore = bottomTotal,
                currentInning = viewModel.inning,
                currentIsTop = viewModel.isTopInning,
                maxInningReached = viewModel.maxInningReached,
                maxIsTopReached = viewModel.maxIsTopReached,
                isLarge = isLarge,
                onSelectHalf = {
                    viewModel.saveHistory()
                    viewModel.isTopInning = false
                },
                onSelectInningAndHalf = { inn ->
                    viewModel.saveHistory()
                    viewModel.inning = inn
                    viewModel.isTopInning = false
                }
            )
        }
    }
}

@Composable
private fun UmpireMiniScoreboardRow(
    label: String,
    isTopRow: Boolean,
    isCurrentTeamBatting: Boolean,
    dispInnings: List<Int>,
    scores: List<Int>,
    totalScore: Int,
    currentInning: Int,
    currentIsTop: Boolean,
    maxInningReached: Int,
    maxIsTopReached: Boolean,
    isLarge: Boolean = false,
    onSelectHalf: () -> Unit,
    onSelectInningAndHalf: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            modifier = Modifier
                .width(if (isLarge) 64.dp else 58.dp)
                .clickable(enabled = true, onClick = onSelectHalf),
            fontSize = if (isLarge) 12.sp else 11.sp,
            fontWeight = if (isCurrentTeamBatting) FontWeight.Bold else FontWeight.Medium,
            color = if (isCurrentTeamBatting) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        dispInnings.forEach { inn ->
            val scoreVal = scores.getOrNull(inn - 1)
            val isCurrent = currentInning == inn && (currentIsTop == isTopRow)
            val isReached = if (isTopRow) {
                inn <= maxInningReached
            } else {
                inn < maxInningReached || (inn == maxInningReached && !maxIsTopReached)
            }
            val scoreText = if (isReached) {
                scoreVal?.toString() ?: "0"
            } else {
                "-"
            }
            val activeBg = MaterialTheme.colorScheme.primaryContainer
            val activeBorder = MaterialTheme.colorScheme.primary
            val activeContent = MaterialTheme.colorScheme.onPrimaryContainer
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .padding(1.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (isCurrent) activeBg
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                    .border(
                        width = if (isCurrent) 1.5.dp else 0.5.dp,
                        color = if (isCurrent) activeBorder else MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(6.dp)
                    )
                    .clickable(enabled = true) { onSelectInningAndHalf(inn) }
                    .padding(vertical = if (isLarge) 10.dp else 4.dp)
            ) {
                Text(
                    text = scoreText,
                    fontSize = if (isLarge) 18.sp else 15.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                    color = if (isCurrent) activeContent else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
            }
        }
        Text(
            text = "$totalScore",
            modifier = Modifier.width(if (isLarge) 42.dp else 38.dp),
            fontSize = if (isLarge) 20.sp else 16.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun RowScope.UmpireTeamScorePitchCard(
    isOffense: Boolean,
    isPitching: Boolean,
    teamName: String,
    isLocked: Boolean,
    fillHeight: Boolean = false,
    currentInningScore: Int,
    pitchCount: Int,
    pitchLimit1: Int,
    pitchLimit2: Int,
    pitcherIndex: Int,
    isLastPitcher: Boolean,
    pitcherUniformNumber: String,
    onEditTeamName: () -> Unit,
    onDecrementScore: () -> Unit,
    onIncrementScore: () -> Unit,
    onPrevPitcher: () -> Unit,
    onNextPitcher: () -> Unit,
    onEditPitcher: () -> Unit
) {
    val teamTextColor = if (isOffense) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        modifier = Modifier
            .weight(1f)
            .then(
                if (fillHeight) {
                    Modifier.fillMaxHeight().heightIn(min = 148.dp)
                } else {
                    Modifier.heightIn(min = 148.dp)
                }
            ),
        shape = RoundedCornerShape(10.dp),
        color = if (isOffense) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isOffense) 1.5.dp else 1.dp,
            color = if (isOffense) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(0.dp, Alignment.CenterVertically),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 5.dp, vertical = 2.dp)
        ) {
            Text(
                text = if (isOffense) "攻撃中" else "守備中",
                fontSize = 11.sp,
                fontWeight = if (isOffense) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isOffense) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = !isLocked, onClick = onEditTeamName)
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = teamName,
                    style = MaterialTheme.typography.titleSmall,
                    fontSize = 14.sp,
                    fontWeight = if (isOffense) FontWeight.Bold else FontWeight.SemiBold,
                    color = teamTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!isLocked) {
                    Spacer(modifier = Modifier.width(3.dp))
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "チーム名変更",
                        modifier = Modifier.size(12.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                IconButton(
                    onClick = onDecrementScore,
                    modifier = Modifier.size(26.dp)
                ) {
                    Text("-", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = teamTextColor)
                }
                val scoreBg = if (isOffense) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainerLow
                val scoreTextColor = if (isOffense) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                val scoreBorder = if (isOffense) {
                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                } else {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(42.dp)
                        .height(28.dp)
                        .background(scoreBg, RoundedCornerShape(8.dp))
                        .border(scoreBorder, RoundedCornerShape(8.dp))
                ) {
                    Text(
                        text = currentInningScore.toString(),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = scoreTextColor
                    )
                }
                IconButton(
                    onClick = onIncrementScore,
                    modifier = Modifier.size(26.dp)
                ) {
                    Text("+", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = teamTextColor)
                }
            }

            // 投手球数エリア（2段スリム構成）
            val pitcherBg = if (isPitching) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.surface
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = pitcherBg,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    val countColor = when {
                        pitchLimit2 > 0 && pitchCount >= pitchLimit2 -> MaterialTheme.colorScheme.error
                        pitchLimit1 > 0 && pitchCount >= pitchLimit1 -> PitchWarningOrange
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            IconButton(
                                enabled = pitcherIndex > 0,
                                onClick = onPrevPitcher,
                                modifier = Modifier.size(width = 24.dp, height = 22.dp)
                            ) {
                                Text("<", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            val pitcherLabel = "投${pitcherIndex + 1}" +
                                if (pitcherUniformNumber.isNotEmpty()) "#$pitcherUniformNumber" else ""
                            Text(
                                text = pitcherLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .clickable(onClick = onEditPitcher)
                                    .padding(horizontal = 2.dp)
                            )
                            IconButton(
                                enabled = true,
                                onClick = onNextPitcher,
                                modifier = Modifier.size(width = 24.dp, height = 22.dp)
                            ) {
                                Text(
                                    text = if (isLastPitcher) "+" else ">",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isLastPitcher) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Text(
                            text = if (pitchLimit2 > 0) "$pitchCount/$pitchLimit2" else "${pitchCount}球",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            maxLines = 1,
                            color = countColor
                        )
                    }
                    if (pitchLimit2 > 0) {
                        val pitchProgress = (pitchCount.toFloat() / pitchLimit2.toFloat()).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(pitchProgress)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(countColor)
                            )
                        }
                    }
                }
            }
        }
    }
}
