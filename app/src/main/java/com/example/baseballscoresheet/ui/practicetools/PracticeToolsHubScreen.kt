package com.example.baseballscoresheet.ui.practicetools

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticeToolTab
import com.example.baseballscoresheet.data.PracticeToolsSettings
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.ResponsiveContentContainer
import com.example.baseballscoresheet.ui.components.ResponsiveMaxWidth
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PracticeToolsHubScreen(
    repository: DataRepository,
    initialTab: Int = 0,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val coroutineScope = rememberCoroutineScope()
    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val teams by repository.teams.collectAsState()
    val players by repository.players.collectAsState()
    val toolsData by repository.practiceToolsData.collectAsState()
    val onUpdateSettings: (PracticeToolsSettings) -> Unit = remember(repository, coroutineScope) {
        { updated ->
            coroutineScope.launch {
                repository.updatePracticeToolsSettings(updated)
            }
        }
    }

    val myTeamId = remember(teams) {
        (teams.find { it.isMyTeam } ?: teams.firstOrNull())?.id
    }
    val myPlayers = remember(players, myTeamId) {
        if (myTeamId != null) {
            players.filter { it.teamId == myTeamId && !it.isTemporary }
                .sortedWith(
                    compareBy<Player> { if (it.hasUniformNumber) it.defaultUniformNumber else 999 }
                        .thenBy { it.name }
                )
        } else {
            emptyList()
        }
    }

    var sharedSelectedPlayerId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedTabIndex by rememberSaveable {
        mutableIntStateOf(initialTab.coerceIn(0, PracticeToolTab.entries.lastIndex))
    }
    val tabStateHolder = rememberSaveableStateHolder()
    val currentTab = PracticeToolTab.entries[selectedTabIndex]

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "練習ツール",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "戻る"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        ResponsiveContentContainer(
            maxWidth = ResponsiveMaxWidth.Form,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    PracticeToolTab.entries.forEachIndexed { index, tab ->
                        SegmentedButton(
                            selected = index == selectedTabIndex,
                            onClick = { selectedTabIndex = index },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = PracticeToolTab.entries.size
                            ),
                            label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }

                tabStateHolder.SaveableStateProvider(currentTab.name) {
                when (currentTab) {
                    PracticeToolTab.SPEED_GUN -> {
                        SpeedGunTab(
                            players = myPlayers,
                            selectedPlayerId = sharedSelectedPlayerId,
                            onSelectPlayer = { sharedSelectedPlayerId = it },
                            summaries = toolsData.speedGunSummaries,
                            settings = toolsData.settings,
                            onUpdateSettings = onUpdateSettings,
                            onSaveSession = { playerId, distanceMeters, sessionSpeedsKmh, isRubberBall ->
                                repository.saveSpeedGunSession(
                                    playerId = playerId,
                                    distanceMeters = distanceMeters,
                                    sessionSpeedsKmh = sessionSpeedsKmh,
                                    isRubberBall = isRubberBall
                                )
                            },
                            onDeleteSummary = { playerId, distanceMeters ->
                                repository.deleteSpeedGunSummary(playerId, distanceMeters)
                            },
                            onUpdatePb = { playerId, distanceMeters, newPbMaxKmh, clearPreviousPb ->
                                repository.updateSpeedGunPersonalBest(
                                    playerId = playerId,
                                    distanceMeters = distanceMeters,
                                    newPbMaxKmh = newPbMaxKmh,
                                    clearPreviousPb = clearPreviousPb
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                    }

                    PracticeToolTab.STOPWATCH -> {
                        BaseRunningStopwatchTab(
                            players = myPlayers,
                            selectedPlayerId = sharedSelectedPlayerId,
                            onSelectPlayer = { sharedSelectedPlayerId = it },
                            summaries = toolsData.baseRunningSummaries,
                            settings = toolsData.settings,
                            onUpdateSettings = onUpdateSettings,
                            onSaveSession = { playerId, baseLengthMeters, baseCount, sessionMillis ->
                                repository.saveBaseRunningSession(
                                    playerId = playerId,
                                    baseLengthMeters = baseLengthMeters,
                                    baseCount = baseCount,
                                    sessionMillis = sessionMillis
                                )
                            },
                            onDeleteSummary = { playerId, baseLengthMeters, baseCount ->
                                repository.deleteBaseRunningSummary(playerId, baseLengthMeters, baseCount)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                    }

                    PracticeToolTab.DECIBEL -> {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                DecibelMeterTab()
                                Spacer(modifier = Modifier.height(16.dp))
                            }
                        }
                    }

                    PracticeToolTab.FORM_CHECK -> {
                        FormCheckTab(
                            players = myPlayers,
                            selectedPlayerId = sharedSelectedPlayerId,
                            onSelectPlayer = { sharedSelectedPlayerId = it },
                            records = toolsData.formCheckRecords,
                            onSaveRecord = { record ->
                                repository.saveFormCheckRecord(record)
                            },
                            onDeleteRecord = { recordId ->
                                repository.deleteFormCheckRecord(recordId)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                    }
                }
                }
            }
        }
    }
}

@Composable
internal fun CompactPlayerSelectorBar(
    players: List<Player>,
    selectedPlayerId: Long?,
    onSelectPlayer: (Long?) -> Unit,
    pbBadgeText: String?,
    onPbClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = remember(players, selectedPlayerId) {
        if (selectedPlayerId == null) {
            "選手: 指定なし"
        } else {
            val p = players.find { it.id == selectedPlayerId }
            if (p != null) {
                val numPrefix = if (p.hasUniformNumber) "#${p.uniformNumberDisplay} " else ""
                "$numPrefix${p.name}"
            } else {
                "選手: 指定なし"
            }
        }
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
        Box(modifier = Modifier.weight(1f)) {
            Surface(
                onClick = { expanded = true },
                shape = AppInputFieldShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = AppSpacing.sm, end = AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    Text(
                        text = selectedLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Outlined.ArrowDropDown,
                        contentDescription = "選手を選択",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("指定なし（フリー計測）") },
                    onClick = {
                        onSelectPlayer(null)
                        expanded = false
                    }
                )
                players.forEach { player ->
                    val numPrefix = if (player.hasUniformNumber) "#${player.uniformNumberDisplay} " else ""
                    val gradeSuffix = player.grade.takeIf { it.isNotBlank() }?.let { "（$it）" } ?: ""
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "$numPrefix${player.name}$gradeSuffix",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        onClick = {
                            onSelectPlayer(player.id)
                            expanded = false
                        }
                    )
                }
            }
        }

        if (!pbBadgeText.isNullOrBlank()) {
            Surface(
                onClick = { onPbClick?.invoke() },
                enabled = onPbClick != null,
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier.heightIn(min = 44.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = AppSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = pbBadgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                    if (onPbClick != null) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "自己ベストを編集",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OptionalPlayerSelector(
    players: List<Player>,
    selectedPlayerId: Long?,
    onSelectPlayer: (Long?) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = remember(players, selectedPlayerId) {
        if (selectedPlayerId == null) {
            "指定なし（フリー計測）"
        } else {
            val p = players.find { it.id == selectedPlayerId }
            if (p != null) {
                val numPrefix = if (p.hasUniformNumber) "#${p.uniformNumberDisplay} " else ""
                "$numPrefix${p.name}"
            } else {
                "指定なし（フリー計測）"
            }
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            label = { Text("対象選手（任意）") },
            trailingIcon = {
                Icon(
                    imageVector = Icons.Outlined.ArrowDropDown,
                    contentDescription = "選手を選択"
                )
            },
            shape = AppInputFieldShape,
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable { expanded = true }
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            DropdownMenuItem(
                text = { Text("指定なし（フリー計測）") },
                onClick = {
                    onSelectPlayer(null)
                    expanded = false
                }
            )
            players.forEach { player ->
                val numPrefix = if (player.hasUniformNumber) "#${player.uniformNumberDisplay} " else ""
                val gradeSuffix = player.grade.takeIf { it.isNotBlank() }?.let { "（$it）" } ?: ""
                DropdownMenuItem(
                    text = {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "$numPrefix${player.name}$gradeSuffix",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    },
                    onClick = {
                        onSelectPlayer(player.id)
                        expanded = false
                    }
                )
            }
        }
    }
}

internal fun performPracticeVibration(context: Context, isError: Boolean = false) {
    runCatching {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return@runCatching
        if (!vibrator.hasVibrator()) return@runCatching
        val durationMs = if (isError) 140L else 45L
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val amplitude = if (isError) 220 else VibrationEffect.DEFAULT_AMPLITUDE
            vibrator.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(durationMs)
        }
    }
}

internal fun formatPracticeSessionDate(epochMillis: Long): String {
    if (epochMillis <= 0L) return ""
    return SimpleDateFormat("M/d", Locale.US).format(Date(epochMillis))
}
