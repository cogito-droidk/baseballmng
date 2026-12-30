package com.example.baseballscoresheet.ui.umpire

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Edit
import com.example.baseballscoresheet.ui.icons.outlined.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BallGreen
import com.example.baseballscoresheet.theme.ButtonBall
import com.example.baseballscoresheet.theme.ButtonFoul
import com.example.baseballscoresheet.theme.ButtonStrike
import com.example.baseballscoresheet.theme.LocalRefinedUi
import com.example.baseballscoresheet.theme.OutRed
import com.example.baseballscoresheet.theme.StrikeAmber
import com.example.baseballscoresheet.ui.components.ClampFontScale

@Composable
internal fun UmpireBsoBoardCard(
    balls: Int,
    strikes: Int,
    outs: Int,
    batterNumber: Int,
    battingTeamName: String,
    isCompactHeight: Boolean = false,
    onBall: () -> Unit,
    onFoul: () -> Unit,
    onStrike: () -> Unit,
    onRunnerOut: () -> Unit,
    onOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val refined = LocalRefinedUi.current
    val buttonHeight = if (isCompactHeight) 38.dp else 46.dp
    // BSOボード (引き締まった適正サイズ固定 + 大きめの打者何人目ラベル)
    ClampFontScale(maxFontScale = if (refined) 1.06f else 1.15f) {
        Card(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (refined) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.surfaceContainerLow
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = if (isCompactHeight) 6.dp else AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 4.dp else 6.dp)
        ) {
            // 大きめの打者人数ヘッダー
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = if (refined) Color.Transparent else MaterialTheme.colorScheme.surface,
                border = if (refined) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (refined) 2.dp else AppSpacing.md, vertical = if (refined) 3.dp else 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${battingTeamName} 攻撃中",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "打者 ",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "$batterNumber",
                                style = if (refined) {
                                    MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum", fontSize = 24.sp)
                                } else {
                                    MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp)
                                },
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = " 人目",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (batterNumber >= 9) {
                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "一巡",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
            if (refined) {
                androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            // Ball (エメラルドグリーン)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("B", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = BallGreen, modifier = Modifier.width(26.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(3) { index ->
                        Surface(
                            shape = CircleShape,
                            color = if (index < balls) BallGreen else MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.size(22.dp)
                        ) {}
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Button(
                    onClick = onBall,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ButtonBall,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                    modifier = Modifier.height(buttonHeight)
                ) {
                    Text("ボール", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Strike (アンバーゴールド) / Foul (スレートネイビー)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("S", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = StrikeAmber, modifier = Modifier.width(26.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(2) { index ->
                        Surface(
                            shape = CircleShape,
                            color = if (index < strikes) StrikeAmber else MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.size(22.dp)
                        ) {}
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Button(
                    onClick = onFoul,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ButtonFoul,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.padding(end = 6.dp).heightIn(min = buttonHeight)
                ) {
                    Text("ファウル", fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
                Button(
                    onClick = onStrike,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ButtonStrike,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.heightIn(min = buttonHeight)
                ) {
                    Text("ストライク", fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }

            // Out (クリムゾンレッド) / 走者アウト
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("O", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = OutRed, modifier = Modifier.width(26.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(2) { index ->
                        Surface(
                            shape = CircleShape,
                            color = if (index < outs) OutRed else MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.size(22.dp)
                        ) {}
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                OutlinedButton(
                    onClick = onRunnerOut,
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.padding(end = 6.dp).heightIn(min = buttonHeight)
                ) {
                    Text("走者アウト", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                Button(
                    onClick = onOut,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OutRed,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                    modifier = Modifier.heightIn(min = buttonHeight)
                ) {
                    Text("アウト", fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
    }
}

@Composable
internal fun UmpireActionButtonRow(
    isCompactHeight: Boolean = false,
    onUndo: () -> Unit,
    onNextBatter: () -> Unit
) {
    val refined = LocalRefinedUi.current
    val buttonHeight = if (isCompactHeight) 42.dp else 46.dp
    val actionShape = RoundedCornerShape(if (refined) 8.dp else 10.dp)
    ClampFontScale(maxFontScale = if (refined) 1.06f else 1.15f) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            // 1球戻す
            OutlinedButton(
                onClick = onUndo,
                contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = 4.dp),
                modifier = Modifier.weight(1f).heightIn(min = buttonHeight),
                shape = actionShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) {
                Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "戻す", modifier = Modifier.size(if (refined) 16.dp else 18.dp))
                Spacer(modifier = Modifier.width(AppSpacing.xs))
                Text("1球戻す", style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }

            // 出塁 / 次打者（安打・死球で+1球加算して次打者へ）
            FilledTonalButton(
                onClick = onNextBatter,
                contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = 4.dp),
                modifier = Modifier.weight(1.35f).heightIn(min = buttonHeight),
                shape = actionShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "出塁 / 次打者",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "安打・死球(+1球)",
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun UmpireSimpleScoreCard(
    viewModel: UmpireViewModel,
    fillSpace: Boolean = false,
    onEditTeamNames: () -> Unit,
    onDecrementScore: () -> Unit,
    onIncrementScore: () -> Unit,
    onAdvanceHalfInning: () -> Unit,
    modifier: Modifier = Modifier
) {
    val topTeamName = if (viewModel.isHomeBattingFirst) {
        viewModel.effectiveHomeTeamName()
    } else {
        viewModel.effectiveVisitorTeamName()
    }
    val bottomTeamName = if (viewModel.isHomeBattingFirst) {
        viewModel.effectiveVisitorTeamName()
    } else {
        viewModel.effectiveHomeTeamName()
    }
    val topTotalScore = if (viewModel.isHomeBattingFirst) viewModel.homeScore else viewModel.visitorScore
    val bottomTotalScore = if (viewModel.isHomeBattingFirst) viewModel.visitorScore else viewModel.homeScore
    val currentBattingTeamName = if (viewModel.isTopInning) topTeamName else bottomTeamName
    val currentHalfScore = viewModel.currentHalfInningScore()
    val halfLabel = if (viewModel.isTopInning) "表" else "裏"
    val nextAdvanceLabel = if (viewModel.isTopInning) {
        "${viewModel.inning}回裏へ進む"
    } else {
        "次の回（${viewModel.inning + 1}回表）へ進む"
    }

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
                .padding(AppSpacing.md),
            verticalArrangement = if (fillSpace) Arrangement.SpaceBetween else Arrangement.spacedBy(AppSpacing.md)
        ) {
            // チーム名＆合計得点ヘッダー（先攻 vs 後攻）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UmpireSimpleTeamTotalBox(
                    roleLabel = "先攻（表）",
                    teamName = topTeamName,
                    totalScore = topTotalScore,
                    isOffense = viewModel.isTopInning,
                    isLocked = viewModel.isLocked,
                    onEditTeamName = onEditTeamNames
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(40.dp)
                ) {
                    Text(
                        text = "vs",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(
                        enabled = !viewModel.isLocked,
                        onClick = {
                            viewModel.saveHistory()
                            viewModel.isHomeBattingFirst = !viewModel.isHomeBattingFirst
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SwapHoriz,
                            contentDescription = "先攻後攻の切替",
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                UmpireSimpleTeamTotalBox(
                    roleLabel = "後攻（裏）",
                    teamName = bottomTeamName,
                    totalScore = bottomTotalScore,
                    isOffense = !viewModel.isTopInning,
                    isLocked = viewModel.isLocked,
                    onEditTeamName = onEditTeamNames
                )
            }

            // 大きめの表・裏イニング別スコアボード
            UmpireMiniScoreboard(
                viewModel = viewModel,
                isLarge = true
            )

            // 現在イニング（表／裏）ステータス表示
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${viewModel.inning}回$halfLabel",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${currentBattingTeamName} 攻撃中",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "この回の得点",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${currentHalfScore}点",
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // 大きめの -1点 / +1点 操作ボタン
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (fillSpace) Modifier.weight(1f).padding(vertical = AppSpacing.sm) else Modifier),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onDecrementScore,
                    enabled = currentHalfScore > 0,
                    modifier = Modifier
                        .weight(1f)
                        .then(
                            if (fillSpace) {
                                Modifier.fillMaxHeight().heightIn(min = 60.dp, max = 96.dp)
                            } else {
                                Modifier.height(60.dp)
                            }
                        ),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.5.dp,
                        if (currentHalfScore > 0) {
                            MaterialTheme.colorScheme.outline
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Text(
                        text = "-1点",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Button(
                    onClick = onIncrementScore,
                    modifier = Modifier
                        .weight(1f)
                        .then(
                            if (fillSpace) {
                                Modifier.fillMaxHeight().heightIn(min = 60.dp, max = 96.dp)
                            } else {
                                Modifier.height(60.dp)
                            }
                        ),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(
                        text = "+1点",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // 表→裏→次イニングへ進む操作ボタン
            FilledTonalButton(
                onClick = onAdvanceHalfInning,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                Text(
                    text = nextAdvanceLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun RowScope.UmpireSimpleTeamTotalBox(
    roleLabel: String,
    teamName: String,
    totalScore: Int,
    isOffense: Boolean,
    isLocked: Boolean,
    onEditTeamName: () -> Unit
) {
    Surface(
        modifier = Modifier.weight(1f),
        shape = RoundedCornerShape(10.dp),
        color = if (isOffense) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (isOffense) 1.5.dp else 1.dp,
            color = if (isOffense) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Text(
                text = if (isOffense) "$roleLabel・攻撃中" else roleLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (isOffense) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isOffense) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = !isLocked, onClick = onEditTeamName)
                    .padding(horizontal = AppSpacing.xs, vertical = 2.dp)
            ) {
                Text(
                    text = teamName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isOffense) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!isLocked) {
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "チーム名変更",
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = "$totalScore",
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                color = if (isOffense) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}

@Composable
internal fun UmpireSimpleActionButtonRow(
    onUndo: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        OutlinedButton(
            onClick = onUndo,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.Undo,
                contentDescription = "戻す",
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(AppSpacing.xs))
            Text("1つ戻す", style = MaterialTheme.typography.labelLarge)
        }
    }
}
