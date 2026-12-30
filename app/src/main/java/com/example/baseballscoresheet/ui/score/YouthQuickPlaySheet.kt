package com.example.baseballscoresheet.ui.score

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.*
import com.example.baseballscoresheet.ui.icons.outlined.ArrowUpward
import com.example.baseballscoresheet.ui.icons.outlined.FrontHand
import com.example.baseballscoresheet.ui.icons.outlined.LooksTwo
import com.example.baseballscoresheet.ui.icons.outlined.ReportProblem
import com.example.baseballscoresheet.ui.icons.outlined.SportsBaseball
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag

/**
 * 少年野球でよく起きる特殊プレーを1〜2タップで迷わず登録できるクイック記録シート。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YouthQuickPlaySheet(
    outs: Int,
    balls: Int = 0,
    strikes: Int = 0,
    runner1: Player?,
    runner2: Player?,
    runner3: Player?,
    onDismiss: () -> Unit,
    onDroppedThirdStrikeSafe: () -> Unit,
    onDroppedThirdStrikeOut: () -> Unit,
    onIntentionalWalk: () -> Unit,
    onGroundRuleDouble: () -> Unit,
    onInfieldFly: () -> Unit,
    onCatcherInterference: () -> Unit,
    onFoulFlyDropError: (Int) -> Unit = {},
    onAppealOut: (Int) -> Unit,
    onOverCountStrikeContinue: () -> Unit = {},
    onOverCountBallContinue: () -> Unit = {},
    maxFielders: Int = 9
) {
    val canUncaughtStrike = strikes >= 2
    val canUncaughtBase = outs == 2 || runner1 == null
    val canUncaughtSafe = canUncaughtStrike && canUncaughtBase
    val canInfieldFly = outs < 2 && runner1 != null && runner2 != null
    val hasAnyRunner = runner1 != null || runner2 != null || runner3 != null
    var showFoulErrorFielderPicker by remember { mutableStateOf(false) }

    val refined = com.example.baseballscoresheet.theme.LocalRefinedUi.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = if (refined) androidx.compose.foundation.shape.RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp) else BottomSheetDefaults.ExpandedShape,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.lg)
                .padding(bottom = AppSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (refined) {
                    Icon(
                        imageVector = Icons.Outlined.ReportProblem,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = "特殊・少年野球クイック記録",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
            Text(
                text = "試合中によく起きる特殊プレーを1タップで記録します（進塁・打数は自動計算）。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(AppSpacing.xs))

            val quickItems = listOf(
                QuickPlayEntry(
                    icon = Icons.AutoMirrored.Outlined.DirectionsRun,
                    title = "振り逃げ（セーフ）",
                    description = when {
                        !canUncaughtStrike -> "2ストライク時のみ記録できます（現在 ${strikes}S）"
                        !canUncaughtBase -> "無死・1死で1塁走者ありのため成立しません"
                        else -> "第3ストライク捕逸で打者が一塁へ出塁（三振＋出塁）"
                    },
                    badge = "三振・出塁",
                    enabled = canUncaughtSafe,
                    onClick = { onDroppedThirdStrikeSafe(); onDismiss() }
                ),
                QuickPlayEntry(
                    icon = Icons.Outlined.SportsBaseball,
                    title = "振り逃げ（アウト）",
                    description = when {
                        !canUncaughtStrike -> "2ストライク時のみ記録できます（現在 ${strikes}S）"
                        !canUncaughtBase -> "無死・1死で1塁走者ありのため成立しません"
                        else -> "第3ストライクを逸らしたが一塁送球（2-3）でアウト"
                    },
                    badge = "三振・アウト",
                    enabled = canUncaughtSafe,
                    onClick = { onDroppedThirdStrikeOut(); onDismiss() }
                ),
                QuickPlayEntry(
                    icon = Icons.Outlined.FrontHand,
                    title = "申告敬遠（0球）",
                    description = "投球数を増やさず一塁へ出塁（満塁時は押し出し1点）",
                    badge = "四球・0球",
                    enabled = true,
                    onClick = { onIntentionalWalk(); onDismiss() }
                ),
                QuickPlayEntry(
                    icon = Icons.Outlined.LooksTwo,
                    title = "エンタイトル二塁打",
                    description = "ワンバウンド越え等で打者二塁＋全走者が自動で2塁進塁",
                    badge = "二塁打",
                    enabled = true,
                    onClick = { onGroundRuleDouble(); onDismiss() }
                ),
                QuickPlayEntry(
                    icon = Icons.Outlined.ArrowUpward,
                    title = "インフィールドフライ",
                    description = if (canInfieldFly) {
                        "審判の宣告により打者アウト（落球してもアウト・走者保持）"
                    } else {
                        "無死・1死で1・2塁または満塁のときのみ成立します"
                    },
                    badge = "自動アウト",
                    enabled = canInfieldFly,
                    onClick = { onInfieldFly(); onDismiss() }
                ),
                QuickPlayEntry(
                    icon = Icons.Outlined.ReportProblem,
                    title = "打撃妨害（キャッチャー干渉）",
                    description = "捕手ミット接触等で打者一塁へ（打数に含めない）",
                    badge = "出塁",
                    enabled = true,
                    onClick = { onCatcherInterference(); onDismiss() }
                ),
                QuickPlayEntry(
                    icon = Icons.Outlined.ReportProblem,
                    title = "ファウルフライ落球エラー",
                    description = "打席・走者は継続し、守備側チーム失策数（E）に +1 記録",
                    badge = "失策・継続",
                    enabled = true,
                    onClick = { showFoulErrorFielderPicker = !showFoulErrorFielderPicker }
                )
            )

            if (refined) {
                FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                    quickItems.forEachIndexed { idx, entry ->
                        RefinedQuickPlayListRow(entry = entry)
                        if (idx < quickItems.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            } else {
                quickItems.forEach { entry ->
                    QuickPlayRow(
                        icon = entry.icon,
                        title = entry.title,
                        description = entry.description,
                        badge = entry.badge,
                        enabled = entry.enabled,
                        onClick = entry.onClick
                    )
                }
            }
            if (showFoulErrorFielderPicker) {
                val fielderLabels = fielderChipOptions(maxFielders = maxFielders)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    Text(
                        text = "落球した野手を選択",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    fielderLabels.chunked(5).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            rowItems.forEach { (num, label) ->
                                OutlinedButton(
                                    onClick = {
                                        onFoulFlyDropError(num)
                                        onDismiss()
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        label,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                            }
                            repeat((5 - rowItems.size).coerceAtLeast(0)) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            if (hasAnyRunner) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = AppSpacing.xs),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                Text(
                    text = "離塁・アピールアウト（タッチアップ早すぎ・ベース踏み忘れ）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    runner1?.let { p ->
                        OutlinedButton(
                            onClick = {
                                onAppealOut(1)
                                onDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text(
                                "1塁 ${p.name}",
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                    runner2?.let { p ->
                        OutlinedButton(
                            onClick = {
                                onAppealOut(2)
                                onDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text(
                                "2塁 ${p.name}",
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                    runner3?.let { p ->
                        OutlinedButton(
                            onClick = {
                                onAppealOut(3)
                                onDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text(
                                "3塁 ${p.name}",
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (balls >= 3 || strikes >= 2) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = AppSpacing.xs),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                Text(
                    text = "審判カウント誤り（打席続行）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (strikes >= 2) {
                    QuickPlayRow(
                        icon = Icons.Outlined.ReportProblem,
                        title = "ストライク（続行・4S対応）",
                        description = "球数・ストライクに加算しつつ打席を完了させずに続行します",
                        badge = "続行",
                        enabled = true,
                        onClick = {
                            onOverCountStrikeContinue()
                            onDismiss()
                        }
                    )
                }
                if (balls >= 3) {
                    QuickPlayRow(
                        icon = Icons.Outlined.ReportProblem,
                        title = "ボール（続行・5B対応）",
                        description = "球数・ボールに加算しつつ打席を完了させずに続行します",
                        badge = "続行",
                        enabled = true,
                        onClick = {
                            onOverCountBallContinue()
                            onDismiss()
                        }
                    )
                }
            }
        }
    }
}

private data class QuickPlayEntry(
    val icon: ImageVector,
    val title: String,
    val description: String,
    val badge: String,
    val enabled: Boolean,
    val onClick: () -> Unit
)

@Composable
private fun RefinedQuickPlayListRow(entry: QuickPlayEntry) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (entry.enabled) Modifier.clickable(onClick = entry.onClick) else Modifier)
            .heightIn(min = 52.dp)
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        Icon(
            imageVector = entry.icon,
            contentDescription = null,
            tint = if (entry.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            modifier = Modifier.size(16.dp)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (entry.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Text(
                text = entry.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (entry.enabled) 1f else 0.5f),
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
        NeutralTag(text = entry.badge)
    }
}

@Composable
private fun QuickPlayRow(
    icon: ImageVector,
    title: String,
    description: String,
    badge: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    FlatSectionCard(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.size(22.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                    NeutralTag(text = badge)
                }
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.5f)
                )
            }
        }
    }
}
