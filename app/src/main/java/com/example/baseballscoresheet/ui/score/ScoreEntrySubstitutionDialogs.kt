package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import com.example.baseballscoresheet.ui.icons.outlined.SwapHoriz
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.DirectionsRun
import com.example.baseballscoresheet.ui.icons.outlined.History
import com.example.baseballscoresheet.ui.icons.outlined.SportsBaseball
import com.example.baseballscoresheet.ui.icons.outlined.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.toPositionShort

/**
 * 既存控え選手からの交代 ＋ リエントリー切替 ＋ 新規選手追加＆即起用シート
 */
@Composable
internal fun SubstituteWithQuickAddDialog(
    title: String,
    subtitle: String? = null,
    candidates: List<Pair<Player, String>>,
    reentryCandidates: List<Pair<Player, String>> = emptyList(),
    emptyMessage: String,
    addActionLabel: String,
    onSelectCandidate: (Player) -> Unit,
    onAddAndSubstitute: (name: String, uniformNumber: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var showReentry by remember { mutableStateOf(false) }
    var showAddForm by remember { mutableStateOf(candidates.isEmpty() && reentryCandidates.isEmpty()) }
    var newName by remember { mutableStateOf("") }
    var newUniform by remember { mutableStateOf("") }

    AppFormBottomSheet(
        title = title,
        subtitle = subtitle,
        onDismiss = onDismiss,
        confirmText = if (showAddForm) "追加して交代する" else null,
        onConfirm = if (showAddForm) {
            {
                val num = newUniform.toIntOrNull() ?: Player.UNIFORM_NUMBER_NONE
                onAddAndSubstitute(newName, num)
            }
        } else {
            null
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            if (candidates.isEmpty()) {
                Text(
                    text = if (reentryCandidates.isNotEmpty()) {
                        "未出場の控え選手はいません。下の「交代済を表示」からリエントリーするか、新しい選手を追加できます。"
                    } else {
                        emptyMessage
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                candidates.forEach { (player, roleLabel) ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectCandidate(player) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.md),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (player.hasUniformNumber) "${player.name} (${player.uniformNumberTag})" else player.name,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                            Text(
                                text = roleLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (reentryCandidates.isNotEmpty()) {
                FilterChip(
                    selected = showReentry,
                    onClick = { showReentry = !showReentry },
                    label = {
                        Text(
                            text = "交代済を表示（リエントリー・${reentryCandidates.size}名）",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                )
                if (showReentry) {
                    reentryCandidates.forEach { (player, roleLabel) ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectCandidate(player) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(AppSpacing.md),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (player.hasUniformNumber) "${player.name} (${player.uniformNumberTag})" else player.name,
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(AppSpacing.sm))
                                Text(
                                    text = roleLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (!showAddForm) {
                FilledTonalButton(
                    onClick = { showAddForm = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text(addActionLabel, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(AppSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        Text(
                            text = addActionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        OutlinedTextField(
                            value = newName,
                            onValueChange = { newName = it },
                            label = { Text("選手名（空欄なら自動命名）") },
                            singleLine = true,
                            shape = AppInputFieldShape,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = newUniform,
                            onValueChange = { v -> newUniform = v.filter { it.isDigit() }.take(3) },
                            label = { Text("背番号（任意）") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = AppInputFieldShape,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

/**
 * 画面下部の「守備・交代」ボタンから開く統合交代メニューボトムシート
 * - 攻撃側：代打（現在の打者固定）・代走（出塁中の走者選択）
 * - 守備側：投手交代・守備交代／守備位置変更
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SubstitutionMenuBottomSheet(
    inning: Int,
    isTop: Boolean,
    attackTeamName: String,
    defenseTeamName: String,
    currentBattingOrder: Int,
    currentBatter: Player?,
    runner1: Player?,
    runner2: Player?,
    runner3: Player?,
    currentPitcher: Player?,
    onSelectPinchHitter: () -> Unit,
    onSelectPinchRunner: (base: Int) -> Unit,
    onSelectPitcherChange: () -> Unit,
    onOpenDefensePositionEdit: () -> Unit,
    onDismiss: () -> Unit,
    onOpenRetroactiveSub: (() -> Unit)? = null
) {
    val refined = com.example.baseballscoresheet.theme.LocalRefinedUi.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val runners = listOfNotNull(
        runner1?.let { 1 to it },
        runner2?.let { 2 to it },
        runner3?.let { 3 to it }
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = if (refined) RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp) else BottomSheetDefaults.ExpandedShape,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.lg)
                .navigationBarsPadding()
                .padding(bottom = AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (refined) {
                        Icon(
                            imageVector = Icons.Outlined.SwapHoriz,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = "選手交代・守備変更",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = "${inning}回${if (isTop) "表" else "裏"}・現在の状況に応じた交代を選択してください",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 攻撃側セクション
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                Text(
                    text = "攻撃側：$attackTeamName",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                FlatSectionCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (currentBatter != null) {
                                Modifier.clickable {
                                    onDismiss()
                                    onSelectPinchHitter()
                                }
                            } else {
                                Modifier
                            }
                        )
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
                            imageVector = BaseballBatIcon,
                            contentDescription = null,
                            tint = if (currentBatter != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            },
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
                                    text = "代打を出す",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (currentBatter != null) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    }
                                )
                                NeutralTag(text = "攻撃")
                            }
                            Text(
                                text = if (currentBatter != null) {
                                    val tag = if (currentBatter.hasUniformNumber) " (${currentBatter.uniformNumberTag})" else ""
                                    "対象：${currentBattingOrder}番 ${currentBatter.name}$tag（現在の打者のみ）"
                                } else {
                                    "現在の打者が設定されていません"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.DirectionsRun,
                                contentDescription = null,
                                tint = if (runners.isNotEmpty()) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                },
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
                                        text = "代走を出す",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (runners.isNotEmpty()) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                        }
                                    )
                                    NeutralTag(text = "攻撃")
                                }
                                if (runners.isEmpty()) {
                                    Text(
                                        text = "現在出塁中の走者はいません",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    )
                                }
                            }
                        }
                        if (runners.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                            ) {
                                runners.forEach { (base, runner) ->
                                    OutlinedButton(
                                        onClick = {
                                            onDismiss()
                                            onSelectPinchRunner(base)
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = "${base}塁 ${runner.name}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 守備側セクション
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                Text(
                    text = "守備側：$defenseTeamName",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                FlatSectionCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onDismiss()
                            onSelectPitcherChange()
                        }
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
                            imageVector = Icons.Outlined.SportsBaseball,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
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
                                    text = "投手交代",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                NeutralTag(text = "守備")
                            }
                            Text(
                                text = currentPitcher?.let {
                                    val tag = if (it.hasUniformNumber) " (${it.uniformNumberTag})" else ""
                                    "現在の投手：${it.name}$tag"
                                } ?: "投手が未設定です",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                FlatSectionCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onDismiss()
                            onOpenDefensePositionEdit()
                        }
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
                            imageVector = BaseballGloveIcon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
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
                                    text = "守備交代・守備位置変更",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                NeutralTag(text = "守備")
                            }
                            Text(
                                text = "グラウンド配置や打順から守備側の交代・位置入替を行います",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (onOpenRetroactiveSub != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                FlatSectionCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onDismiss()
                            onOpenRetroactiveSub()
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                    ) {
                        if (refined) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .background(com.example.baseballscoresheet.theme.PitchWarningOrange)
                            )
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.History,
                                contentDescription = null,
                                tint = if (refined) com.example.baseballscoresheet.theme.PitchWarningOrange else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(if (refined) 18.dp else 22.dp)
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
                                        text = "交代忘れを一括修正",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    NeutralTag(text = "過去へ遡及")
                                }
                                Text(
                                    text = "通常交代とは別操作です。過去の投手・守備記録をまとめて修正します",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun formatSubstitutionSummary(
    record: PitchRecord,
    allPlayers: List<Player>
): String {
    val outName = allPlayers.find { it.id == record.batterId }?.name
    val inName = record.subNewPlayerId?.let { id -> allPlayers.find { it.id == id }?.name }
    val detail = record.playResultDetail ?: "選手交代"
    val orderPrefix = record.battingOrder?.takeIf { it > 0 }?.let { "(${it}番) " } ?: ""
    val memoSuffix = record.memo.takeIf { it.isNotBlank() }?.let { " [$it]" } ?: ""
    return when (detail) {
        "守備変更" -> {
            val targetName = inName ?: outName ?: "選手"
            "守備変更：$targetName$memoSuffix"
        }
        "代打", "代走", "投手交代", "守備交代" -> {
            val arrow = when {
                outName != null && inName != null && outName != inName -> "$outName→$inName"
                inName != null -> inName
                outName != null -> outName
                else -> ""
            }
            "$detail：$orderPrefix$arrow$memoSuffix".trim()
        }
        else -> {
            val arrow = if (outName != null && inName != null) "$outName→$inName" else (inName ?: outName ?: "")
            "$detail：$arrow$memoSuffix".trim()
        }
    }
}

/**
 * 試合開始後に先攻・後攻（相手チーム含む）の登録選手一覧を確認・修正・控え追加する共通ダイアログ
 */
@Composable
internal fun GameRosterEditDialog(
    visitorTeam: Team?,
    homeTeam: Team?,
    visitorPlayers: List<Player>,
    homePlayers: List<Player>,
    lineups: List<GameLineup>,
    initialSelectVisitor: Boolean = true,
    onUpdatePlayer: (Player, String, Int) -> Unit,
    onAddBenchPlayer: (teamId: Long, name: String, uniformNumber: Int, isTemporaryTeam: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var selectVisitor by remember { mutableStateOf(initialSelectVisitor) }
    val activeTeam = if (selectVisitor) visitorTeam else homeTeam
    val activeTeamId = activeTeam?.id ?: -1L
    val activePlayers = remember(selectVisitor, visitorPlayers, homePlayers, lineups) {
        val raw = if (selectVisitor) visitorPlayers else homePlayers
        val teamLineups = lineups.filter { it.teamId == activeTeamId }.associateBy { it.playerId }
        raw.sortedWith(
            compareBy<Player>(
                { val o = teamLineups[it.id]?.battingOrder ?: 0; if (o > 0) 0 else 1 },
                { teamLineups[it.id]?.battingOrder ?: Int.MAX_VALUE },
                { if (it.hasUniformNumber) it.defaultUniformNumber else Int.MAX_VALUE },
                { it.name }
            )
        )
    }

    var editingPlayer by remember { mutableStateOf<Player?>(null) }
    var editName by remember { mutableStateOf("") }
    var editNum by remember { mutableStateOf("") }
    var showAddForm by remember { mutableStateOf(false) }
    var addName by remember { mutableStateOf("") }
    var addNum by remember { mutableStateOf("") }

    AppFormBottomSheet(
        title = "登録選手の編集",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                FilterChip(
                    selected = selectVisitor,
                    onClick = { selectVisitor = true; editingPlayer = null; showAddForm = false },
                    label = {
                        Text(
                            text = "先攻: ${visitorTeam?.abbreviation?.ifBlank { visitorTeam.name.take(5) } ?: "先攻"}",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = !selectVisitor,
                    onClick = { selectVisitor = false; editingPlayer = null; showAddForm = false },
                    label = {
                        Text(
                            text = "後攻: ${homeTeam?.abbreviation?.ifBlank { homeTeam.name.take(5) } ?: "後攻"}",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            val target = editingPlayer
            if (target != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(AppSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        Text(
                            text = "選手情報を修正",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        OutlinedTextField(
                            shape = AppInputFieldShape,
                            value = editName,
                            onValueChange = { editName = it },
                            label = { Text("選手名") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            shape = AppInputFieldShape,
                            value = editNum,
                            onValueChange = { v -> editNum = v.filter { it.isDigit() }.take(3) },
                            label = { Text("背番号（空欄でなし）") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { editingPlayer = null }) { Text("戻る") }
                            Button(
                                onClick = {
                                    val num = editNum.toIntOrNull() ?: Player.UNIFORM_NUMBER_NONE
                                    onUpdatePlayer(target, editName, num)
                                    editingPlayer = null
                                }
                            ) { Text("保存") }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (activePlayers.isEmpty()) {
                        Text(
                            text = "登録選手がいません",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = AppSpacing.md)
                        )
                    } else {
                        val teamLineups = lineups.filter { it.teamId == activeTeamId }.associateBy { it.playerId }
                        activePlayers.forEach { p ->
                            val l = teamLineups[p.id]
                            val roleLabel = if (l != null && l.battingOrder > 0 && l.position != "控え") {
                                "${l.battingOrder}番・${l.position.toPositionShort()}"
                            } else {
                                "控え"
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        editingPlayer = p
                                        editName = p.name
                                        editNum = if (p.hasUniformNumber) p.defaultUniformNumber.toString() else ""
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = roleLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.width(52.dp)
                                        )
                                        Text(
                                            text = p.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (p.hasUniformNumber) {
                                            Text(
                                                text = p.uniformNumberTag,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Icon(
                                        Icons.Outlined.Edit,
                                        contentDescription = "編集",
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                if (activeTeamId > 0L) {
                    if (!showAddForm) {
                        OutlinedButton(
                            onClick = { addName = ""; addNum = ""; showAddForm = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("控え選手を追加")
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(AppSpacing.sm),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedTextField(
                                    shape = AppInputFieldShape,
                                    value = addName,
                                    onValueChange = { addName = it },
                                    label = { Text("選手名（空欄なら自動命名）") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    shape = AppInputFieldShape,
                                    value = addNum,
                                    onValueChange = { v -> addNum = v.filter { it.isDigit() }.take(3) },
                                    label = { Text("背番号（任意）") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(onClick = { showAddForm = false }) { Text("閉じる") }
                                    Button(
                                        onClick = {
                                            val num = addNum.toIntOrNull() ?: Player.UNIFORM_NUMBER_NONE
                                            onAddBenchPlayer(activeTeamId, addName, num, activeTeam?.isMyTeam != true)
                                            showAddForm = false
                                        }
                                    ) { Text("追加") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
