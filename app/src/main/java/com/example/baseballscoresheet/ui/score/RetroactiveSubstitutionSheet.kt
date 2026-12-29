package com.example.baseballscoresheet.ui.score

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.Undo
import com.example.baseballscoresheet.ui.icons.outlined.ExpandLess
import com.example.baseballscoresheet.ui.icons.outlined.ExpandMore
import com.example.baseballscoresheet.ui.icons.outlined.ReportProblem
import com.example.baseballscoresheet.ui.icons.outlined.SportsBaseball
import com.example.baseballscoresheet.ui.icons.outlined.SwapHoriz
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.GameSubstitution
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.ClampFontScale
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag

private val DEFENSE_POSITIONS = listOf(
    "ピッチャー", "キャッチャー", "ファースト", "セカンド",
    "サード", "ショート", "レフト", "センター", "ライト"
)

/**
 * 投手・守備の交代忘れを一括で過去へ遡及修正するボトムシート。
 * アイコン・カード・カラー規約を YouthQuickPlaySheet.kt と完全統一している。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RetroactiveSubstitutionSheet(
    gameId: Long,
    defenseTeamId: Long,
    defenseTeamName: String,
    isTopDefense: Boolean,
    allPitchRecords: List<PitchRecord>,
    allSubstitutions: List<GameSubstitution>,
    allLineups: List<GameLineup>,
    teamPlayers: List<Player>,
    allPlayers: List<Player>,
    onApply: (RetroactiveSubstitutionRequest) -> Unit,
    onDismiss: () -> Unit,
    isTenFielderGame: Boolean = false,
    onSwitchDefenseSide: ((Boolean) -> Unit)? = null
) {
    val defensePositions = remember(isTenFielderGame, allLineups) {
        val hasCenterTen = isTenFielderGame || allLineups.any { it.position == "中セン" }
        if (hasCenterTen) DEFENSE_POSITIONS + "中セン" else DEFENSE_POSITIONS
    }
    val gameRecords = remember(allPitchRecords, gameId, isTopDefense) {
        allPitchRecords
            .filter {
                it.gameId == gameId &&
                    it.isTop == isTopDefense &&
                    it.eventType != PitchRecord.EVENT_INNING_CHANGE &&
                    it.pitchResult != "チェンジ"
            }
            .sortedBy { it.id }
    }
    val availableInnings = remember(gameRecords) {
        gameRecords.map { it.inning }.distinct().sorted().ifEmpty { listOf(1) }
    }

    var subType by remember { mutableStateOf(RetroactiveSubType.PITCHER) }
    var startMode by remember { mutableStateOf(RetroactiveStartMode.INNING_START) }
    var startInning by remember(availableInnings) { mutableIntStateOf(availableInnings.first()) }
    var startRecordId by remember { mutableStateOf<Long?>(null) }
    var endMode by remember { mutableStateOf(RetroactiveEndMode.AUTO_STOP) }
    var endInning by remember(availableInnings) { mutableIntStateOf(availableInnings.last()) }
    var selectedPosition by remember { mutableStateOf("ピッチャー") }
    var showBreakdown by remember { mutableStateOf(false) }

    val draftRequestBase = remember(
        gameId, subType, isTopDefense, defenseTeamId,
        startMode, startInning, startRecordId, endMode, endInning, selectedPosition
    ) {
        RetroactiveSubstitutionRequest(
            gameId = gameId,
            type = subType,
            isTopDefense = isTopDefense,
            defenseTeamId = defenseTeamId,
            startMode = startMode,
            startInning = startInning,
            startRecordId = startRecordId,
            endMode = endMode,
            endInning = if (endMode == RetroactiveEndMode.INNING_END) endInning else null,
            oldPlayerId = 0L,
            newPlayerId = 0L,
            position = if (subType == RetroactiveSubType.PITCHER) "ピッチャー" else selectedPosition
        )
    }

    val previewScope = remember(draftRequestBase, gameRecords, allSubstitutions) {
        RetroactiveSubstitutionEngine.resolveTargetScope(
            request = draftRequestBase,
            allPitchRecords = allPitchRecords,
            allSubstitutions = allSubstitutions
        )
    }

    val detectedOldPlayerId = remember(draftRequestBase, previewScope.targetRecords, allLineups) {
        RetroactiveSubstitutionEngine.detectDefaultOldPlayerId(
            request = draftRequestBase,
            targetRecords = previewScope.targetRecords,
            lineups = allLineups
        ) ?: 0L
    }
    var selectedOldPlayerId by remember(detectedOldPlayerId) {
        mutableStateOf(detectedOldPlayerId)
    }

    var selectedNewPlayerId by remember(selectedOldPlayerId) {
        mutableStateOf(
            teamPlayers.firstOrNull { it.id != selectedOldPlayerId }?.id ?: 0L
        )
    }

    val request = draftRequestBase.copy(
        oldPlayerId = selectedOldPlayerId,
        newPlayerId = selectedNewPlayerId
    )

    val validation = remember(request, allPitchRecords, allSubstitutions, allLineups, allPlayers) {
        RetroactiveSubstitutionValidator.validateAndPreview(
            request = request,
            allPitchRecords = allPitchRecords,
            allSubstitutions = allSubstitutions,
            allLineups = allLineups,
            allPlayers = allPlayers
        )
    }

    val oldPlayer = teamPlayers.firstOrNull { it.id == selectedOldPlayerId }
        ?: allPlayers.firstOrNull { it.id == selectedOldPlayerId }

    val startRecordCandidates = remember(gameRecords, startInning) {
        gameRecords.filter {
            it.inning == startInning &&
                it.eventType != PitchRecord.EVENT_SUBSTITUTION &&
                it.pitchResult != "選手交代"
        }
    }
    val playerMap = remember(allPlayers) { allPlayers.associateBy { it.id } }

    AppFormBottomSheet(
        title = "交代忘れを一括修正（過去へ遡及）",
        subtitle = "守備側：$defenseTeamName（${if (isTopDefense) "表の守備" else "裏の守備"}）",
        onDismiss = onDismiss,
        dismissText = "キャンセル",
        confirmText = if (validation.canApply) "一括修正を適用" else null,
        onConfirm = if (validation.canApply) {
            { onApply(request) }
        } else {
            null
        }
    ) {
        ClampFontScale(maxFontScale = 1.15f) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                // 0. 守備側の切替（呼び出し元が許可している場合のみ）
                if (onSwitchDefenseSide != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = isTopDefense,
                            onClick = { onSwitchDefenseSide(true) },
                            label = { Text("表の守備") }
                        )
                        FilterChip(
                            selected = !isTopDefense,
                            onClick = { onSwitchDefenseSide(false) },
                            label = { Text("裏の守備") }
                        )
                    }
                }
                // 1. 種別切替（投手交代忘れ / 守備交代忘れ）
                Text("修正種別", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    RetroactiveSubType.entries.forEach { t ->
                        FilterChip(
                            selected = subType == t,
                            onClick = { subType = t },
                            label = { Text(t.label) }
                        )
                    }
                }

                if (subType == RetroactiveSubType.DEFENSE) {
                    Text("対象ポジション", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        defensePositions.forEach { pos ->
                            FilterChip(
                                selected = selectedPosition == pos,
                                onClick = { selectedPosition = pos },
                                label = { Text(pos, maxLines = 1) }
                            )
                        }
                    }
                }

                // 2. 開始位置
                Text("開始位置", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    RetroactiveStartMode.entries.forEach { mode ->
                        FilterChip(
                            selected = startMode == mode,
                            onClick = { startMode = mode },
                            label = { Text(mode.label) }
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    availableInnings.forEach { inn ->
                        FilterChip(
                            selected = startInning == inn,
                            onClick = {
                                startInning = inn
                                startRecordId = null
                                if (endInning < inn) endInning = inn
                            },
                            label = { Text("${inn}回") }
                        )
                    }
                }

                if (startMode == RetroactiveStartMode.FROM_RECORD && startRecordCandidates.isNotEmpty()) {
                    Text("開始打席・投球を選択", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        startRecordCandidates.forEach { rec ->
                            val label = RetroactiveSubstitutionEngine.formatRecordChoiceLabel(
                                allGameRecords = gameRecords,
                                record = rec,
                                playerMap = playerMap
                            )
                            FilterChip(
                                selected = startRecordId == rec.id,
                                onClick = { startRecordId = rec.id },
                                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }

                // 3. 終了位置（安全デフォルト）
                Text("終了位置（安全ガード）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    RetroactiveEndMode.entries.forEach { mode ->
                        FilterChip(
                            selected = endMode == mode,
                            onClick = { endMode = mode },
                            label = { Text(mode.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
                if (endMode == RetroactiveEndMode.AUTO_STOP) {
                    Text(
                        text = "このあとに別の交代記録がある場合は、上書きしないよう直前で止めます",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (endMode == RetroactiveEndMode.INNING_END) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        availableInnings.filter { it >= startInning }.forEach { inn ->
                            FilterChip(
                                selected = endInning == inn,
                                onClick = { endInning = inn },
                                label = { Text("${inn}回末まで") }
                            )
                        }
                    }
                }

                HorizontalDivider()

                // 4. 変更前選手（自動検出）＋変更後選手リスト
                FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
                    ) {
                        Icon(
                            imageVector = if (subType == RetroactiveSubType.PITCHER) Icons.Outlined.SportsBaseball else Icons.Outlined.SwapHoriz,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                            ) {
                                Text(
                                    text = "変更前: ${oldPlayer?.name ?: "未検出"}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                NeutralTag(text = if (selectedOldPlayerId == detectedOldPlayerId) "自動検出" else "手動選択")
                            }
                            if (teamPlayers.size > 1) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    teamPlayers.forEach { cand ->
                                        FilterChip(
                                            selected = selectedOldPlayerId == cand.id,
                                            onClick = { selectedOldPlayerId = cand.id },
                                            label = { Text(cand.name, maxLines = 1) }
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "対象区間から変更前の担当選手を自動取得しました",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Text("変更後選手を選択", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                teamPlayers.filter { it.id != detectedOldPlayerId }.forEach { candidate ->
                    val isSelected = selectedNewPlayerId == candidate.id
                    val badge = RetroactiveSubstitutionEngine.formatCandidateBadge(
                        player = candidate,
                        lineups = allLineups,
                        gameId = gameId,
                        teamId = defenseTeamId
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLowest
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedNewPlayerId = candidate.id }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = candidate.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            NeutralTag(text = badge)
                        }
                    }
                }

                HorizontalDivider()

                // 5. 適用前の3重整合性チェック＆成績差分プレビュー
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (validation.canApply) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (validation.canApply) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(AppSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (validation.canApply) Icons.AutoMirrored.Outlined.Undo else Icons.Outlined.ReportProblem,
                                contentDescription = null,
                                tint = if (validation.canApply) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "適用前 3重整合性チェック",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (!validation.canApply && validation.blockReason != null) {
                            Text(
                                text = validation.blockReason,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        } else {
                            Text(
                                text = "1. 交代衝突: ${validation.collisionNotice}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "2. 対象: ${validation.targetPlayCount}記録（打席${validation.targetAtBatCount} / 球数${validation.targetPitchCount}）",
                                style = MaterialTheme.typography.bodySmall
                            )
                            validation.pitcherDiff?.let { pd ->
                                Text(
                                    text = "   投手差分: ${pd.inningsDeltaText} / ${pd.pitchCountDelta}球 / 失点${pd.runsDelta} / 被安打${pd.hitsDelta} / 奪三振${pd.strikeoutsDelta} / 四死球${pd.walksHbpDelta}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            validation.defenseDiff?.let { dd ->
                                Text(
                                    text = "   守備差分: 刺殺${dd.putoutsDelta} / 補殺${dd.assistsDelta} / 失策${dd.errorsDelta}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = "3. 早稲田式交代線: ${validation.substitutionLinePosition} ／ Undoスナップショット確保済み",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                // 6. 展開可能な「対象打席の内訳」一覧
                if (validation.affectedPlays.isNotEmpty()) {
                    TextButton(
                        onClick = { showBreakdown = !showBreakdown },
                        modifier = Modifier.align(Alignment.Start)
                    ) {
                        Icon(
                            imageVector = if (showBreakdown) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "対象記録の内訳（${validation.affectedPlays.size}件）",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (showBreakdown) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            validation.affectedPlays.take(25).forEach { play ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${play.inningLabel} ${play.batterLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = play.resultLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
