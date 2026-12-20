package com.example.baseballscoresheet.ui.practice

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticeItem
import com.example.baseballscoresheet.data.RotationGroup
import com.example.baseballscoresheet.data.RotationStation
import com.example.baseballscoresheet.ui.icons.outlined.ContentCopy
import com.example.baseballscoresheet.ui.icons.outlined.Shuffle
import com.example.baseballscoresheet.ui.icons.outlined.Visibility
import com.example.baseballscoresheet.ui.icons.outlined.VisibilityOff

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RotationGroupsTab(
    refreshKey: Int,
    stations: List<RotationStation>,
    groups: List<RotationGroup>,
    targetPlayers: List<Player>,
    guestPlayerNames: List<String>,
    selectedGroupIndex: Int,
    onSelectGroup: (Int) -> Unit,
    hideOtherGroupPlayers: Boolean,
    onToggleHideOtherGroupPlayers: (Boolean) -> Unit,
    unassignedCount: Int,
    otherGroupSources: List<PracticeItem>,
    onShuffleByGrade: () -> Unit,
    onShuffleRandomly: () -> Unit,
    onCopyGroupsClick: () -> Unit,
    onUpdateGroup: (Int, RotationGroup) -> Unit
) {
    val safeIdx = selectedGroupIndex.coerceIn(0, (groups.size - 1).coerceAtLeast(0))

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // シャッフル＆コピー操作カード
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onShuffleByGrade,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Outlined.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("学年均等", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onShuffleRandomly,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Outlined.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ランダム", style = MaterialTheme.typography.labelMedium)
                    }
                }

                if (otherGroupSources.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onCopyGroupsClick,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (otherGroupSources.size == 1) {
                                "「${otherGroupSources.first().title}」の班分けを反映"
                            } else {
                                "他のローテーションから班分けを反映 (${otherGroupSources.size}件)"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 割当状況バッジ ＆ 他班フィルタ切替
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = if (unassignedCount == 0) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                },
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = if (unassignedCount == 0) "全員割当済 ✓" else "未割当: ${unassignedCount}名",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (unassignedCount == 0) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            FilterChip(
                selected = hideOtherGroupPlayers,
                onClick = { onToggleHideOtherGroupPlayers(!hideOtherGroupPlayers) },
                label = {
                    Text(
                        text = "他班を隠す",
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = if (hideOtherGroupPlayers) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                },
                modifier = Modifier.height(32.dp)
            )
        }

        // 班切替チップバー
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(groups.size) { idx ->
                val isSelected = idx == safeIdx
                val tabLetter = ('A'.code + idx).toChar()
                val grp = groups[idx]
                val stTitle = stations.getOrNull(idx)?.title?.trim().orEmpty()
                val memberCount = grp.playerIds.size + grp.customPlayerNames.size

                Surface(
                    modifier = Modifier.clickable { onSelectGroup(idx) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "${tabLetter}班 (${memberCount}名)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                        if (stTitle.isNotEmpty()) {
                            Text(
                                text = "ST${idx + 1}: " + if (stTitle.length > 6) stTitle.take(6) + "…" else stTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // 選択中の班のメンバー割当カード
        key(refreshKey, safeIdx, hideOtherGroupPlayers) {
            val grp = groups.getOrNull(safeIdx)
            if (grp != null) {
                val groupLetter = ('A'.code + safeIdx).toChar()
                val otherGroupMap = buildMap {
                    groups.forEachIndexed { i, g ->
                        if (i != safeIdx) {
                            val gLetter = ('A'.code + i).toChar()
                            val gName = g.groupName.ifBlank { "${gLetter}班" }
                            g.playerIds.forEach { pId -> put(pId, gName) }
                        }
                    }
                }
                val otherGuestGroupMap = buildMap {
                    groups.forEachIndexed { i, g ->
                        if (i != safeIdx) {
                            val gLetter = ('A'.code + i).toChar()
                            val gName = g.groupName.ifBlank { "${gLetter}班" }
                            g.customPlayerNames.forEach { gPlayer -> put(gPlayer, gName) }
                        }
                    }
                }

                val visiblePlayers = if (hideOtherGroupPlayers) {
                    targetPlayers.filter { p -> grp.playerIds.contains(p.id) || !otherGroupMap.containsKey(p.id) }
                } else {
                    targetPlayers
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${groupLetter}班のメンバー",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${grp.playerIds.size + grp.customPlayerNames.size}名 選択中",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (visiblePlayers.isEmpty()) {
                            Text(
                                text = if (targetPlayers.isEmpty()) {
                                    "参加選手が設定されていません"
                                } else {
                                    "他の班に全員割当済みです。「他班を隠す」をオフにすると全選手を確認できます。"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                visiblePlayers.forEach { player ->
                                    val isInThisGroup = grp.playerIds.contains(player.id)
                                    val otherGroupName = otherGroupMap[player.id]
                                    val isAssignedToOtherGroup = otherGroupName != null

                                    CompactSelectChip(
                                        selected = isInThisGroup,
                                        enabled = !isAssignedToOtherGroup || isInThisGroup,
                                        onClick = {
                                            val updated = if (isInThisGroup) {
                                                grp.copy(playerIds = grp.playerIds.filter { it != player.id })
                                            } else {
                                                grp.copy(playerIds = grp.playerIds + player.id)
                                            }
                                            onUpdateGroup(safeIdx, updated)
                                        }
                                    ) {
                                        if (player.grade.isNotBlank()) {
                                            GradeIconBadge(
                                                grade = player.grade,
                                                sizeDp = 14,
                                                alpha = if (isAssignedToOtherGroup && !isInThisGroup) 0.38f else 1f
                                            )
                                        }
                                        val numPrefix = if (player.hasUniformNumber) "${player.uniformNumberTag} " else ""
                                        if (isAssignedToOtherGroup && !isInThisGroup) {
                                            Text(
                                                text = "$numPrefix${player.name} ($otherGroupName)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                            )
                                        } else {
                                            Text(
                                                text = "$numPrefix${player.name}",
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 体験生セクション
                        val allGuestOptions = (guestPlayerNames + grp.customPlayerNames).distinct()
                        val visibleGuests = if (hideOtherGroupPlayers) {
                            allGuestOptions.filter { g -> grp.customPlayerNames.contains(g) || !otherGuestGroupMap.containsKey(g) }
                        } else {
                            allGuestOptions
                        }
                        if (visibleGuests.isNotEmpty()) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "体験生",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        visibleGuests.forEach { gName ->
                                            val isInThisGroup = grp.customPlayerNames.contains(gName)
                                            val otherGroupName = otherGuestGroupMap[gName]
                                            val isAssignedToOtherGroup = otherGroupName != null

                                            CompactSelectChip(
                                                selected = isInThisGroup,
                                                enabled = !isAssignedToOtherGroup || isInThisGroup,
                                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                selectedBorderColor = MaterialTheme.colorScheme.secondary,
                                                onClick = {
                                                    val updated = if (isInThisGroup) {
                                                        grp.copy(customPlayerNames = grp.customPlayerNames.filter { it != gName })
                                                    } else {
                                                        grp.copy(customPlayerNames = grp.customPlayerNames + gName)
                                                    }
                                                    onUpdateGroup(safeIdx, updated)
                                                }
                                            ) {
                                                if (isAssignedToOtherGroup && !isInThisGroup) {
                                                    Text(
                                                        text = "$gName ($otherGroupName)",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                                    )
                                                } else {
                                                    Text(
                                                        text = gName,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSecondaryContainer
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
        }

        // 前後班切替バー
        if (groups.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { onSelectGroup((safeIdx - 1).coerceAtLeast(0)) },
                    enabled = safeIdx > 0
                ) {
                    Text("← 前の班")
                }
                Text(
                    text = "${('A'.code + safeIdx).toChar()}班 (${safeIdx + 1} / ${groups.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = { onSelectGroup((safeIdx + 1).coerceAtMost(groups.size - 1)) },
                    enabled = safeIdx < groups.size - 1
                ) {
                    Text("次の班 →")
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}
