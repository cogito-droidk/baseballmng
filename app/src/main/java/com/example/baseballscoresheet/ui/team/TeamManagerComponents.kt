package com.example.baseballscoresheet.ui.team

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import com.example.baseballscoresheet.data.BulkDivisionMode
import com.example.baseballscoresheet.data.Coach
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.SeasonCoach
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.data.SeasonPlayer
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamDivision
import com.example.baseballscoresheet.data.TeamSeason
import com.example.baseballscoresheet.data.gradeSortRank
import com.example.baseballscoresheet.data.labelGradeSortRank
import com.example.baseballscoresheet.data.roleSortRank
import com.example.baseballscoresheet.data.withSeason
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.LocalIsDarkTheme
import com.example.baseballscoresheet.ui.components.DivisionFilterBar
import com.example.baseballscoresheet.ui.components.DivisionManageDialog
import com.example.baseballscoresheet.ui.components.DivisionMultiSelectRow
import com.example.baseballscoresheet.ui.components.DivisionTagBadge
import com.example.baseballscoresheet.ui.components.EmptyStateView
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.PositionUtils
import com.example.baseballscoresheet.ui.getMultiColorBrush
import com.example.baseballscoresheet.ui.toPositionShortMulti
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PlayerRosterRow(
    player: Player,
    isDark: Boolean,
    divisionLabels: List<String> = emptyList(),
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onDeleteClick: () -> Unit
) {
    val bgBrush = remember(player.defaultPosition) { player.getMultiColorBrush() }
    val posShort = remember(player.defaultPosition) { player.defaultPosition.toPositionShortMulti() }
    val textColor = if (player.isActive) Color(0xFF1A1C1E) else MaterialTheme.colorScheme.onSurfaceVariant
    val textSecondary = if (player.isActive) Color(0xFF3F454B) else MaterialTheme.colorScheme.onSurfaceVariant
    val numberBg = if (player.isActive) Color.Black.copy(alpha = 0.10f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    val deleteTint = if (player.isActive) Color(0xFFB3261E) else MaterialTheme.colorScheme.error

    val subInfo = remember(player.kana, player.throwBat, posShort) {
        buildList {
            if (player.kana.isNotBlank()) add(player.kana)
            if (player.throwBat.isNotBlank()) add(player.throwBat)
            if (posShort.isNotBlank()) add("守備:$posShort")
        }.joinToString(" ・ ")
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.sm, vertical = 2.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (player.isActive) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = if (isSelectionMode && isSelected) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        },
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        val innerModifier = if (player.isActive) {
            Modifier
                .fillMaxWidth()
                .background(bgBrush)
                .padding(horizontal = AppSpacing.md, vertical = 6.dp)
        } else {
            Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = 6.dp)
        }
        Row(
            modifier = innerModifier,
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                if (isSelectionMode) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onClick() },
                        modifier = Modifier
                            .size(32.dp)
                            .padding(end = AppSpacing.xs)
                    )
                }
                Surface(
                    color = numberBg,
                    shape = RoundedCornerShape(7.dp),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = player.uniformNumberDisplay,
                            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                            color = textColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Spacer(modifier = Modifier.width(AppSpacing.md))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = player.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (player.grade.isNotBlank()) {
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                            Surface(
                                color = if (player.isActive) {
                                    Color.Black.copy(alpha = 0.08f)
                                } else if (player.grade == Player.GRADE_PRE_ENROLLED) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                shape = RoundedCornerShape(5.dp)
                            ) {
                                Text(
                                    text = player.grade,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = if (player.isActive) {
                                        Color(0xFF1A1C1E)
                                    } else if (player.grade == Player.GRADE_PRE_ENROLLED) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    },
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                    maxLines = 1
                                )
                            }
                        }
                        divisionLabels.forEach { divLabel ->
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                            DivisionTagBadge(label = divLabel)
                        }
                        if (!player.isActive) {
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                            NeutralTag(text = "移行済")
                        } else if (player.excludeFromDefaultPractice && player.grade != Player.GRADE_PRE_ENROLLED) {
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                            NeutralTag(text = "練習既定外")
                        }
                    }
                    if (subInfo.isNotBlank()) {
                        Text(
                            text = subInfo,
                            style = MaterialTheme.typography.bodySmall,
                            color = textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (!isSelectionMode) {
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier
                        .padding(start = AppSpacing.xs)
                        .size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = "除外・削除",
                        tint = deleteTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun CoachRosterRow(
    coach: Coach,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val textColor = if (coach.isActive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.sm, vertical = 2.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (coach.isActive) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    color = if (coach.isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(7.dp),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = coach.role.take(2),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (coach.isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Spacer(modifier = Modifier.width(AppSpacing.md))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = coach.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NeutralTag(text = coach.role)
                        if (coach.label.isNotBlank()) {
                            NeutralTag(text = coach.label)
                        }
                        if (!coach.isActive) {
                            NeutralTag(text = "移行済・不在")
                        } else if (coach.excludeFromDefaultPractice) {
                            NeutralTag(text = "練習既定外")
                        }
                    }
                }
            }
            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier
                    .padding(start = AppSpacing.xs)
                    .size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "除外・削除",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

