package com.example.baseballscoresheet.ui.setup

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.AttendanceRecord
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.GamePreset
import com.example.baseballscoresheet.data.LineupPlan
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.NeutralTag

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LineupSimulatorTopBar(
    currentPlan: LineupPlan?,
    hasSelectedTeam: Boolean,
    onEditTitleClick: () -> Unit,
    onBackClick: () -> Unit,
    onShareClick: () -> Unit,
    onSaveClick: () -> Unit
) {
    TopAppBar(
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable(onClick = onEditTitleClick)
            ) {
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = currentPlan?.title?.ifBlank { "スタメン検討" } ?: "スタメン検討",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            Icons.Outlined.Edit,
                            contentDescription = "タイトル編集",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (currentPlan != null) {
                        Text(
                            text = currentPlan.date,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                }
            }
        },
        navigationIcon = {
            IconButton(onClick = onBackClick) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "戻る")
            }
        },
        actions = {
            if (hasSelectedTeam) {
                IconButton(onClick = onShareClick) {
                    Icon(Icons.Outlined.Share, contentDescription = "スタメン画像を共有")
                }
                TextButton(onClick = onSaveClick) {
                    Text("保存", fontWeight = FontWeight.Bold)
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AttendanceReferenceBar(
    selectedAttendanceRecord: AttendanceRecord?,
    absentCount: Int,
    hideAttendanceAbsentPlayers: Boolean,
    onOpenPicker: () -> Unit,
    onToggleHideAbsent: () -> Unit,
    onClearAttendance: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selectedAttendanceRecord == null) {
            AssistChip(
                onClick = onOpenPicker,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.FactCheck,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text("出欠を参照", style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.height(30.dp)
            )
        } else {
            val recLabel = selectedAttendanceRecord.title.ifBlank { selectedAttendanceRecord.date }
            FilterChip(
                selected = true,
                onClick = onOpenPicker,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.FactCheck,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = {
                    Text(
                        text = "出欠: ${selectedAttendanceRecord.date.takeLast(5)} $recLabel",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                },
                modifier = Modifier.height(30.dp)
            )
            if (absentCount > 0) {
                NeutralTag(
                    text = "欠席 ${absentCount}名",
                    dotColor = MaterialTheme.colorScheme.error
                )
            }
            FilterChip(
                selected = hideAttendanceAbsentPlayers,
                onClick = onToggleHideAbsent,
                label = {
                    Text(
                        text = "欠席者を候補から隠す",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                },
                modifier = Modifier.height(30.dp)
            )
            IconButton(
                onClick = onClearAttendance,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "出欠参照を解除",
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
internal fun LineupSimulatorTabBar(
    selectedTabIndex: Int,
    subStepCount: Int,
    onSelectTab: (Int) -> Unit
) {
    TabRow(
        selectedTabIndex = selectedTabIndex,
        modifier = Modifier.fillMaxWidth()
    ) {
        Tab(
            selected = selectedTabIndex == 0,
            onClick = { onSelectTab(0) },
            text = { Text("守備位置", style = MaterialTheme.typography.labelLarge) }
        )
        Tab(
            selected = selectedTabIndex == 1,
            onClick = { onSelectTab(1) },
            text = { Text("打順", style = MaterialTheme.typography.labelLarge) }
        )
        Tab(
            selected = selectedTabIndex == 2,
            onClick = { onSelectTab(2) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("交代予定", style = MaterialTheme.typography.labelLarge)
                    if (subStepCount > 0) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape
                        ) {
                            Text(
                                text = "$subStepCount",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TeamOptionsCard(
    teamName: String,
    isTeeBall: Boolean,
    isTossBall: Boolean,
    useDH: Boolean,
    plannedInnings: Int,
    attendanceCount: Int,
    restingCount: Int,
    hideRestingPlayers: Boolean,
    presets: List<GamePreset>,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    onSelectStandardMode: () -> Unit,
    onSelectTeeBallMode: () -> Unit,
    onSelectTossBallMode: () -> Unit,
    onSelectPlannedInnings: (Int) -> Unit,
    onToggleHideResting: (Boolean) -> Unit,
    onToggleUseDH: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val modeLabel = when {
        isTeeBall -> "Tボール"
        isTossBall -> "トスボール"
        useDH -> "通常・DH"
        else -> "通常9人"
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = teamName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "$modeLabel・${plannedInnings}回",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "出席 $attendanceCount 名",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Icon(
                        imageVector = if (isExpanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                        contentDescription = if (isExpanded) "設定を閉じる" else "形式・設定を開く",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (isExpanded) {
                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Spacer(modifier = Modifier.height(6.dp))
                // ルール形式（通常野球 vs Tボール vs トスボール）
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "形式:",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 6.dp)
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = !isTeeBall && !isTossBall,
                            onClick = onSelectStandardMode,
                            label = { Text("通常 (9人)", fontSize = 11.sp) },
                            modifier = Modifier.height(32.dp)
                        )
                        FilterChip(
                            selected = isTeeBall,
                            onClick = onSelectTeeBallMode,
                            label = { Text("Tボール (10人・外野4人)", fontSize = 11.sp) },
                            modifier = Modifier.height(32.dp)
                        )
                        FilterChip(
                            selected = isTossBall,
                            onClick = onSelectTossBallMode,
                            label = { Text("トスボール (10人・中セン)", fontSize = 11.sp) },
                            modifier = Modifier.height(32.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                // 規定イニング数 & プリセット連動
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "回数:",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 6.dp)
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(5, 6, 7, 9).forEach { inn ->
                            FilterChip(
                                selected = plannedInnings == inn,
                                onClick = { onSelectPlannedInnings(inn) },
                                label = { Text("${inn}回", fontSize = 11.sp) },
                                modifier = Modifier.height(30.dp)
                            )
                        }
                        presets.forEach { preset ->
                            AssistChip(
                                onClick = {
                                    onSelectPlannedInnings(preset.maxInnings.coerceIn(1, 12))
                                    Toast.makeText(
                                        context,
                                        "プリセット「${preset.name}」（${preset.maxInnings}回）を適用しました",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                label = { Text("${preset.name}(${preset.maxInnings}回)", fontSize = 11.sp) },
                                modifier = Modifier.height(30.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (restingCount > 0) "欠席非表示 ($restingCount)" else "欠席非表示",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Switch(
                            checked = hideRestingPlayers,
                            onCheckedChange = onToggleHideResting,
                            modifier = Modifier.scale(0.7f)
                        )
                    }

                    if (!isTeeBall && !isTossBall) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End,
                            modifier = Modifier.weight(1.2f)
                        ) {
                            Text(
                                text = "指名打者(DH)制",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Switch(
                                checked = useDH,
                                onCheckedChange = onToggleUseDH,
                                modifier = Modifier.scale(0.7f)
                            )
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End,
                            modifier = Modifier.weight(1.2f)
                        ) {
                            Text(
                                text = if (isTossBall) "10人制 (中セン配置)" else "10人制 (外野4人)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InningSelectorBar(
    selectedInningForPreview: String,
    plannedInnings: Int,
    subSteps: List<SubStep>,
    isStarterMode: Boolean,
    currentInningStepCount: Int,
    hasAnyStarter: Boolean,
    onSelectInning: (String) -> Unit,
    onRequestClearInning: (String) -> Unit,
    onRequestClearAllStarters: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "回:",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(end = 6.dp)
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val maxSubInning = subSteps.mapNotNull {
                    it.inning.removeSuffix("回").toIntOrNull()
                }.maxOrNull() ?: 0
                val displayMaxInnings = maxOf(plannedInnings, maxSubInning).coerceIn(1, 12)
                val inningLabels = buildList {
                    add("スタメン")
                    for (i in 1..displayMaxInnings) add("${i}回")
                }
                inningLabels.forEach { inn ->
                    val isSelected = selectedInningForPreview == inn
                    val hasSubInInning = inn != "スタメン" && subSteps.any { it.inning == inn }

                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectInning(inn) },
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    inn,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                                if (hasSubInInning) {
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .background(MaterialTheme.colorScheme.primary, CircleShape)
                                    )
                                }
                            }
                        },
                        modifier = Modifier.height(30.dp)
                    )
                }
            }
            if (isStarterMode && hasAnyStarter) {
                TextButton(
                    onClick = onRequestClearAllStarters,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(
                        text = "全員未設定",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }

    if (!isStarterMode) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${selectedInningForPreview}の交代編集（タップで守備変更・選手交代／打順は固定）",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f)
                )
                if (currentInningStepCount > 0) {
                    TextButton(
                        onClick = { onRequestClearInning(selectedInningForPreview) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.height(26.dp)
                    ) {
                        Text(
                            text = "リセット($currentInningStepCount)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SelectedStarterActionBar(
    playerName: String,
    battingOrder: Int,
    position: String,
    onRemoveFromStarter: () -> Unit,
    onClearSelection: () -> Unit
) {
    val slotLabel = if (battingOrder > 0) "${battingOrder}番・$position" else position
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "選択中: $playerName（$slotLabel）",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = onRemoveFromStarter,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(
                        text = "未設定にする",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                IconButton(
                    onClick = onClearSelection,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "選択解除",
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SimulatorBenchSection(
    restingCount: Int,
    hideRestingPlayers: Boolean,
    showBenchPlayers: Boolean,
    teamPlayers: List<Player>,
    currentDisplayLineups: List<GameLineup>,
    hasAttendanceFilter: Boolean,
    absentPlayerIds: Set<Long>,
    selectedPlayerId: Long?,
    pulseAlpha: Float,
    isSwapCandidate: (Long) -> Boolean,
    onToggleHideResting: () -> Unit,
    onToggleShowBench: (Boolean) -> Unit,
    onPlayerTapped: (Long) -> Unit,
    onToggleRest: (Long) -> Unit
) {
    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "控え選手",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.width(8.dp))
            FilterChip(
                selected = hideRestingPlayers,
                onClick = onToggleHideResting,
                label = {
                    Text(
                        text = if (restingCount > 0) "欠席非表示 ($restingCount)" else "欠席非表示",
                        fontSize = 10.sp
                    )
                },
                modifier = Modifier.height(26.dp)
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (showBenchPlayers) "表示" else "非表示", fontSize = 11.sp)
            Switch(
                checked = showBenchPlayers,
                onCheckedChange = onToggleShowBench,
                modifier = Modifier.scale(0.75f)
            )
        }
    }

    if (showBenchPlayers) {
        var benchPlayers = teamPlayers.filter { p ->
            val lp = currentDisplayLineups.find { it.playerId == p.id }
            lp == null || !lp.isStarter
        }.sortedWith(
            compareBy(
                { !it.hasUniformNumber },
                { if (it.hasUniformNumber) it.defaultUniformNumber else Int.MAX_VALUE },
                { it.name }
            )
        )

        if (hideRestingPlayers) {
            benchPlayers = benchPlayers.filter { p ->
                val lp = currentDisplayLineups.find { it.playerId == p.id }
                lp?.position != "休み"
            }
        }

        if (hasAttendanceFilter) {
            benchPlayers = benchPlayers.filter { p ->
                p.id !in absentPlayerIds
            }
        }

        BenchPlayerList(
            benchPlayers = benchPlayers,
            selectedPlayerId = selectedPlayerId,
            pulseAlpha = pulseAlpha,
            onPlayerTapped = onPlayerTapped,
            isSwapCandidate = isSwapCandidate,
            onToggleRest = onToggleRest,
            simulatorLineups = currentDisplayLineups,
            absentPlayerIds = absentPlayerIds
        )
    }
    Spacer(modifier = Modifier.height(24.dp))
}

@Composable
internal fun BattingOrderTabContent(
    isStarterMode: Boolean,
    isTeeBall: Boolean,
    isTossBall: Boolean,
    useDH: Boolean,
    maxBattingOrder: Int,
    selectedInningForPreview: String,
    effectiveLineupsForPreview: List<GameLineup>,
    simulatorLineups: List<GameLineup>,
    teamPlayers: List<Player>,
    selectedPlayerId: Long?,
    pulseAlpha: Float,
    draggingOrder: Int?,
    dragOverOrder: Int?,
    absentPlayerIds: Set<Long>,
    isSwapCandidate: (Long) -> Boolean,
    onShareClick: () -> Unit,
    onPlayerTapped: (Long) -> Unit,
    onDraggingOrderChange: (Int?) -> Unit,
    onDragOverOrderChange: (Int?) -> Unit,
    onMoveLineupItem: (Int, Int) -> Unit,
    onEmptySlotTapped: (Int) -> Unit,
    onPositionClick: (Int) -> Unit,
    benchContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onOpenSimulationClick: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isStarterMode) {
                    if (isTeeBall || isTossBall) "打順 (1〜10番)" else "打順"
                } else {
                    if (isTeeBall || isTossBall) "打順 (1〜10番・${selectedInningForPreview})" else "打順 (${selectedInningForPreview})"
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onOpenSimulationClick != null) {
                    FilledTonalButton(
                        onClick = onOpenSimulationClick,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("期待得点", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                FilledTonalButton(
                    onClick = onShareClick,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("画像共有", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Text(
            text = if (isStarterMode) {
                "※ 左のハンドルをドラッグ、または▲▼ボタンで打順を変更できます。守備位置ボタンで守備を変更できます。"
            } else {
                "※ 途中交代では打順は変更できません。控えとの交代（打順引き継ぎ）や守備位置の変更が可能です。"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp)
        )

        BattingOrderList(
            lineups = effectiveLineupsForPreview,
            teamPlayers = teamPlayers,
            selectedPlayerId = selectedPlayerId,
            pulseAlpha = pulseAlpha,
            draggingOrder = draggingOrder,
            dragOverOrder = dragOverOrder,
            onPlayerTapped = onPlayerTapped,
            isSwapCandidate = isSwapCandidate,
            onDragStart = { order ->
                if (isStarterMode) {
                    onDraggingOrderChange(order)
                }
            },
            onDragEnd = {
                if (isStarterMode) {
                    val from = draggingOrder
                    val to = dragOverOrder
                    if (from != null && to != null && from != to) {
                        onMoveLineupItem(from - 1, to - 1)
                    }
                }
                onDraggingOrderChange(null)
                onDragOverOrderChange(null)
            },
            onDragCancel = {
                onDraggingOrderChange(null)
                onDragOverOrderChange(null)
            },
            onDrag = { change, dragAmount, order ->
                if (isStarterMode) {
                    change.consume()
                    val itemHeight = 60f
                    val draggedDistance = dragAmount.y
                    val itemsMoved = (draggedDistance / itemHeight).toInt()
                    val newOrder = (order + itemsMoved).coerceIn(1, maxBattingOrder)
                    if (newOrder != dragOverOrder) {
                        onDragOverOrderChange(newOrder)
                    }
                }
            },
            onEmptySlotTapped = onEmptySlotTapped,
            onPositionClick = onPositionClick,
            onMoveUp = if (isStarterMode) { order ->
                if (order > 1) {
                    onMoveLineupItem(order - 1, order - 2)
                }
            } else null,
            onMoveDown = if (isStarterMode) { order ->
                if (order < maxBattingOrder) {
                    onMoveLineupItem(order - 1, order)
                }
            } else null,
            onMoveItem = if (isStarterMode) onMoveLineupItem else null,
            useDH = useDH,
            maxBattingOrder = maxBattingOrder,
            canReorder = isStarterMode,
            absentPlayerIds = absentPlayerIds
        )

        benchContent()
    }
}

@Composable
internal fun SubstitutionPlanTabContent(
    simulatorLineups: List<GameLineup>,
    subSteps: List<SubStep>,
    teamPlayers: List<Player>,
    simGameId: Long,
    teamId: Long,
    isTeeBall: Boolean,
    isTossBall: Boolean,
    useDH: Boolean,
    hideRestingPlayers: Boolean,
    onSelectInningToEdit: (String) -> Unit,
    onRequestAddSubStep: () -> Unit,
    onRequestClearInning: (String) -> Unit,
    onDeleteSubStep: (SubStep) -> Unit,
    onSaveClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (matrixInnings, matrixRows) = remember(
        simulatorLineups,
        subSteps,
        teamPlayers,
        isTeeBall,
        isTossBall,
        useDH,
        hideRestingPlayers
    ) {
        LineupSubstitutionLogic.buildInningMatrix(
            starterLineups = simulatorLineups,
            subSteps = subSteps,
            teamPlayers = teamPlayers,
            simGameId = simGameId,
            teamId = teamId,
            isTeeBall = isTeeBall,
            isTossBall = isTossBall,
            useDH = useDH,
            maxInnings = 7,
            hideRestingPlayers = hideRestingPlayers
        )
    }
    val groupedSteps = remember(subSteps) {
        subSteps.groupBy { it.inning }.toList()
            .sortedBy { LineupSubstitutionLogic.inningSortValue(it.first) }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "matrix") {
            InningSubstitutionMatrixCard(
                inningLabels = matrixInnings,
                rows = matrixRows,
                onSelectInningToEdit = onSelectInningToEdit
            )
        }

        item(key = "timeline_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "交代タイムライン",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                FilledTonalButton(
                    onClick = onRequestAddSubStep,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("クイック追加", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        if (groupedSteps.isEmpty()) {
            item(key = "empty_timeline") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            "交代",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "登録された交代予定はありません",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "上の表でイニングをタップするか、守備位置・打順タブで回（2回〜）を選んで選手をタップすると自動で登録されます。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            groupedSteps.forEach { (inning, steps) ->
                item(key = "hdr_$inning") {
                    SubstitutionInningHeader(
                        inning = inning,
                        onEditInning = { onSelectInningToEdit(inning) },
                        onClearInning = { onRequestClearInning(inning) }
                    )
                }
                items(steps, key = { it.id }) { step ->
                    SubstitutionTimelineStepCard(
                        step = step,
                        onDelete = { onDeleteSubStep(step) }
                    )
                }
            }
        }

        item(key = "save_btn") {
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onSaveClick,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("スタメン・交代予定を保存")
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
