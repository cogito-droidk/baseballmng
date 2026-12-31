package com.example.baseballscoresheet.ui.practicetools

import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.MainActivity
import com.example.baseballscoresheet.data.BaseCourse
import com.example.baseballscoresheet.data.BaseLengthPreset
import com.example.baseballscoresheet.data.BaseRunningSummary
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticeToolsLogic
import com.example.baseballscoresheet.data.PracticeToolsSettings
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.AppToast
import com.example.baseballscoresheet.ui.components.DeleteConfirmContent
import com.example.baseballscoresheet.ui.components.DeleteConfirmDialog
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.Undo
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Suppress("CyclomaticComplexMethod", "LongMethod")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BaseRunningStopwatchTab(
    players: List<Player>,
    summaries: List<BaseRunningSummary>,
    settings: PracticeToolsSettings,
    onUpdateSettings: (PracticeToolsSettings) -> Unit,
    onSaveSession: suspend (playerId: Long, baseLengthMeters: Double, baseCount: Int, sessionMillis: List<Long>) -> Boolean,
    onDeleteSummary: suspend (playerId: Long, baseLengthMeters: Double, baseCount: Int) -> Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedPlayerId by rememberSaveable { mutableStateOf<Long?>(null) }
    val basePresetName = settings.runBasePresetName
    val courseName = settings.runCourseName
    val volumeKeyEnabled = settings.runVolumeKeyEnabled
    val vibrationEnabled = settings.runVibrationEnabled
    var sessionMillisCsv by rememberSaveable { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    val basePreset = remember(basePresetName) {
        BaseLengthPreset.entries.find { it.name == basePresetName } ?: BaseLengthPreset.ELEMENTARY
    }
    val course = remember(courseName) {
        BaseCourse.entries.find { it.name == courseName } ?: BaseCourse.TO_FIRST
    }
    val totalDistance = basePreset.meters * course.baseCount

    val sessionMillis = remember(sessionMillisCsv) {
        if (sessionMillisCsv.isBlank()) {
            emptyList()
        } else {
            sessionMillisCsv.split(',').mapNotNull { it.toLongOrNull()?.takeIf { v -> v > 0L } }
        }
    }
    val setSessionMillis: (List<Long>) -> Unit = { updated ->
        sessionMillisCsv = updated.joinToString(",")
    }

    var isRunning by rememberSaveable { mutableStateOf(false) }
    var startRealtimeMs by rememberSaveable { mutableLongStateOf(0L) }
    var elapsedMillis by rememberSaveable { mutableLongStateOf(0L) }
    var hintMessage by remember { mutableStateOf<String?>(null) }

    val currentVibrationEnabled by rememberUpdatedState(vibrationEnabled)
    val triggerVibration: (Boolean) -> Unit = { isError ->
        if (currentVibrationEnabled) performPracticeVibration(context, isError = isError)
    }

    LaunchedEffect(isRunning) {
        if (isRunning) {
            while (true) {
                elapsedMillis = (SystemClock.elapsedRealtime() - startRealtimeMs).coerceAtLeast(0L)
                delay(30L)
            }
        }
    }

    val toggleStopwatch: () -> Unit = {
        if (!isRunning) {
            hintMessage = null
            elapsedMillis = 0L
            startRealtimeMs = SystemClock.elapsedRealtime()
            isRunning = true
            triggerVibration(false)
        } else {
            val finalMs = (SystemClock.elapsedRealtime() - startRealtimeMs).coerceAtLeast(0L)
            isRunning = false
            elapsedMillis = finalMs
            val metrics = PracticeToolsLogic.calculateBaseRunningMetrics(
                baseLengthMeters = basePreset.meters,
                baseCount = course.baseCount,
                elapsedMillis = finalMs
            )
            if (metrics == null) {
                triggerVibration(true)
                hintMessage = "短すぎる計測のためスキップしました"
            } else {
                triggerVibration(false)
                setSessionMillis(sessionMillis + finalMs)
                hintMessage = null
            }
        }
    }

    val currentVolumeEnabled by rememberUpdatedState(volumeKeyEnabled)
    val currentToggleFn by rememberUpdatedState(toggleStopwatch)
    val activity = context as? MainActivity
    DisposableEffect(activity) {
        val listener: (KeyEvent) -> Boolean = listener@{ event ->
            if (!currentVolumeEnabled) return@listener false
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (event.repeatCount == 0) {
                    currentToggleFn()
                }
                return@listener true
            }
            event.action == KeyEvent.ACTION_UP
        }
        val prev = activity?.volumeKeyListener
        activity?.volumeKeyListener = listener
        onDispose { if (activity?.volumeKeyListener === listener) activity.volumeKeyListener = prev }
    }

    val sessionAvgMs = remember(sessionMillis) { PracticeToolsLogic.calculateSessionAverageMillis(sessionMillis) }
    val sessionBestMs = remember(sessionMillis) { PracticeToolsLogic.calculateSessionBestMillis(sessionMillis) }
    val avgMetrics = remember(basePreset, course, sessionAvgMs) {
        sessionAvgMs?.let { PracticeToolsLogic.calculateBaseRunningMetrics(basePreset.meters, course.baseCount, it.toLong()) }
    }
    val bestMetrics = remember(basePreset, course, sessionBestMs) {
        sessionBestMs?.let { PracticeToolsLogic.calculateBaseRunningMetrics(basePreset.meters, course.baseCount, it) }
    }
    val selectedPlayer = remember(players, selectedPlayerId) {
        selectedPlayerId?.let { pid -> players.find { it.id == pid } }
    }
    val savedSummary = remember(summaries, selectedPlayerId, basePreset, course) {
        val pid = selectedPlayerId ?: return@remember null
        PracticeToolsLogic.findBaseRunningSummary(
            summaries = summaries,
            playerId = pid,
            baseLengthMeters = basePreset.meters,
            baseCount = course.baseCount
        )
    }
    val liveMetrics = remember(basePreset, course, elapsedMillis) {
        PracticeToolsLogic.calculateBaseRunningMetrics(
            baseLengthMeters = basePreset.meters,
            baseCount = course.baseCount,
            elapsedMillis = elapsedMillis
        )
    }

    if (showDeleteConfirm && selectedPlayer != null && savedSummary != null) {
        DeleteConfirmDialog(
            content = DeleteConfirmContent(
                title = "走塁記録を削除",
                message = "${selectedPlayer.name}の ${course.label}（${basePreset.shortLabel}）自己ベスト・最新サマリーを削除しますか？"
            ),
            onConfirm = {
                showDeleteConfirm = false
                scope.launch {
                    val ok = onDeleteSummary(selectedPlayer.id, savedSummary.baseLengthMeters, savedSummary.baseCount)
                    AppToast.show(if (ok) "${selectedPlayer.name}の走塁記録を削除しました" else "削除に失敗しました")
                }
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }

    if (showSettingsSheet) {
        BaseRunningSettingsSheet(
            basePreset = basePreset,
            course = course,
            isRunning = isRunning,
            volumeKeyEnabled = volumeKeyEnabled,
            vibrationEnabled = vibrationEnabled,
            savedSummary = savedSummary,
            onSelectBasePreset = { preset ->
                if (basePreset != preset) {
                    onUpdateSettings(settings.copy(runBasePresetName = preset.name))
                    setSessionMillis(emptyList())
                    elapsedMillis = 0L
                    hintMessage = null
                }
            },
            onSelectCourse = { next ->
                if (course != next) {
                    onUpdateSettings(settings.copy(runCourseName = next.name))
                    setSessionMillis(emptyList())
                    elapsedMillis = 0L
                    hintMessage = null
                }
            },
            onToggleVolumeKey = { onUpdateSettings(settings.copy(runVolumeKeyEnabled = !volumeKeyEnabled)) },
            onToggleVibration = { onUpdateSettings(settings.copy(runVibrationEnabled = !vibrationEnabled)) },
            onDeleteSummary = { showDeleteConfirm = true },
            onDismiss = { showSettingsSheet = false }
        )
    }

    val pbBadgeText = savedSummary?.takeIf { it.pbBestMillis > 0L }?.let {
        String.format(Locale.US, "PB %.2fs", it.pbBestMillis / 1000.0)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
        // 1. 上部1行バー: 選手選択（PBバッジ付）
        CompactPlayerSelectorBar(
            players = players,
            selectedPlayerId = selectedPlayerId,
            onSelectPlayer = { nextId ->
                val hasPendingMeasurement = sessionMillis.isNotEmpty() || isRunning || elapsedMillis > 0L
                if (nextId != selectedPlayerId && hasPendingMeasurement) {
                    setSessionMillis(emptyList())
                    elapsedMillis = 0L
                    isRunning = false
                    hintMessage = null
                    AppToast.show("選手を切り替えたため未保存計測をクリアしました")
                }
                selectedPlayerId = nextId
            },
            pbBadgeText = pbBadgeText,
            onPbClick = if (savedSummary != null) { { showSettingsSheet = true } } else null
        )

        // 2. 設定サマリーストリップ（1行固定・タップで設定シートを開く）
        val extras = buildList {
            if (volumeKeyEnabled) add("音量キーON")
            if (vibrationEnabled) add("バイブ")
        }.joinToString(" / ").ifBlank { "補助OFF" }
        Surface(
            onClick = { showSettingsSheet = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.sm, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                Text(
                    text = String.format(Locale.US, "塁間%s ・ %s(%.1fm) ・ %s", basePreset.shortLabel, course.shortLabel, totalDistance, extras),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
            }
        }

        // 3. 計測区間クイック切替（1行固定）
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            BaseCourse.entries.forEachIndexed { idx, c ->
                SegmentedButton(
                    selected = course == c,
                    onClick = {
                        if (course != c) {
                            onUpdateSettings(settings.copy(runCourseName = c.name))
                            setSessionMillis(emptyList())
                            elapsedMillis = 0L
                            hintMessage = null
                        }
                    },
                    enabled = !isRunning,
                    shape = SegmentedButtonDefaults.itemShape(idx, BaseCourse.entries.size),
                    label = { Text(c.shortLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }

        // 4. サマリー2枚カード（平均 / ベスト・高さ固定）
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            FlatSectionCard(modifier = Modifier.weight(1f)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.sm, vertical = AppSpacing.sm),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text("平均（安定値）", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    Text(
                        text = sessionAvgMs?.let { String.format(Locale.US, "%.2f", it / 1000.0) } ?: "--.--",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1
                    )
                    Text(
                        text = "秒 ・ ${sessionMillis.size}本",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Text(
                        text = avgMetrics?.let { String.format(Locale.US, "推定 %.2f m/s", it.speedMps) } ?: "推定 --.-- m/s",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            FlatSectionCard(modifier = Modifier.weight(1f)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.sm, vertical = AppSpacing.sm),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text("ベスト（最速）", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                    Text(
                        text = sessionBestMs?.let { String.format(Locale.US, "%.2f", it / 1000.0) } ?: "--.--",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                    Text(
                        text = savedSummary?.let { String.format(Locale.US, "自己ベスト %.2f秒", it.pbBestMillis / 1000.0) } ?: "秒",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Text(
                        text = bestMetrics?.let { String.format(Locale.US, "推定 %.2f m/s", it.speedMps) } ?: "推定 --.-- m/s",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }

        // 5. 計測結果履歴ストリップ（40.dp 固定・横スクロール1行）
        BaseRunningHistoryStrip(
            sessionMillis = sessionMillis,
            onUpdateMillis = setSessionMillis
        )

        // 6. 大型ストップウォッチパッド（残りの高さをすべて占有・位置完全固定）
        Surface(
            onClick = toggleStopwatch,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .heightIn(min = 140.dp),
            shape = RoundedCornerShape(16.dp),
            color = if (isRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(
                width = if (isRunning) 1.5.dp else 1.dp,
                color = if (isRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (isRunning || elapsedMillis > 0L) {
                    TextButton(
                        onClick = {
                            isRunning = false
                            elapsedMillis = 0L
                            hintMessage = null
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(AppSpacing.xs)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            tint = if (isRunning) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "やり直す",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isRunning) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 2.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = AppSpacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    Text(
                        text = if (isRunning) "計測中… タップでストップ" else "タップでスタート / ストップ",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isRunning) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                    Text(
                        text = String.format(Locale.US, "%.2f s", elapsedMillis / 1000.0),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = if (isRunning) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Text(
                        text = liveMetrics?.let {
                            String.format(Locale.US, "距離 %.1fm ・ 推定 %.2f m/s", it.distanceMeters, it.speedMps)
                        } ?: String.format(Locale.US, "距離 %.1fm", totalDistance),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isRunning) {
                            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1
                    )
                    Box(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            !hintMessage.isNullOrBlank() -> Text(
                                text = hintMessage.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isRunning) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.error,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            volumeKeyEnabled && !isRunning -> Text(
                                text = "音量キー：押して開始 / 押して停止",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // 7. 最下部固定アクション行
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            OutlinedButton(
                onClick = {
                    isRunning = false
                    elapsedMillis = 0L
                    setSessionMillis(emptyList())
                    hintMessage = null
                },
                enabled = sessionMillis.isNotEmpty(),
                modifier = Modifier.weight(1f)
            ) {
                Text("リセット")
            }
            Button(
                onClick = {
                    val target = selectedPlayer ?: return@Button
                    if (isSaving || sessionMillis.isEmpty()) return@Button
                    val timesToSave = sessionMillis
                    val savedPreset = basePreset
                    val savedCourse = course
                    isSaving = true
                    scope.launch {
                        try {
                            val ok = onSaveSession(target.id, savedPreset.meters, savedCourse.baseCount, timesToSave)
                            if (ok) {
                                val isSameContext = selectedPlayerId == target.id &&
                                    basePreset == savedPreset &&
                                    course == savedCourse
                                if (isSameContext && !isRunning && sessionMillis == timesToSave) {
                                    setSessionMillis(emptyList())
                                    elapsedMillis = 0L
                                }
                                AppToast.show("${target.name}の走塁サマリーを保存しました")
                            } else {
                                AppToast.show("保存に失敗しました。もう一度お試しください")
                            }
                        } finally {
                            isSaving = false
                        }
                    }
                },
                enabled = selectedPlayer != null && sessionMillis.isNotEmpty() && !isRunning && !isSaving,
                modifier = Modifier.weight(1.6f)
            ) {
                Text(
                    text = if (selectedPlayer != null) {
                        "${selectedPlayer.name}にまとめて保存"
                    } else {
                        "選手を選ぶと保存可"
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun BaseRunningHistoryStrip(
    sessionMillis: List<Long>,
    onUpdateMillis: (List<Long>) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = AppSpacing.xs, end = 2.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            if (sessionMillis.isEmpty()) {
                Box(
                    modifier = Modifier.weight(1f).padding(horizontal = AppSpacing.xs),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = "計測結果がここに並びます（タップで削除）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    itemsIndexed(
                        items = sessionMillis,
                        key = { idx, ms -> "$idx-$ms" }
                    ) { idx, ms ->
                        InputChip(
                            selected = false,
                            onClick = { onUpdateMillis(sessionMillis.filterIndexed { i, _ -> i != idx }) },
                            modifier = Modifier.heightIn(min = 32.dp),
                            label = {
                                Text(
                                    text = String.format(Locale.US, "%d:%.2fs", idx + 1, ms / 1000.0),
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "この計測を削除",
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        )
                    }
                }
            }
            TextButton(
                onClick = { onUpdateMillis(sessionMillis.dropLast(1)) },
                enabled = sessionMillis.isNotEmpty(),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Undo,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
                Text("取消", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun BaseRunningSettingsSheet(
    basePreset: BaseLengthPreset,
    course: BaseCourse,
    isRunning: Boolean,
    volumeKeyEnabled: Boolean,
    vibrationEnabled: Boolean,
    savedSummary: BaseRunningSummary?,
    onSelectBasePreset: (BaseLengthPreset) -> Unit,
    onSelectCourse: (BaseCourse) -> Unit,
    onToggleVolumeKey: () -> Unit,
    onToggleVibration: () -> Unit,
    onDeleteSummary: () -> Unit,
    onDismiss: () -> Unit
) {
    AppFormBottomSheet(
        title = "走塁計測の設定",
        dismissText = "閉じる",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            // 1. 塁間距離
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Text(
                    text = "塁間距離",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    BaseLengthPreset.entries.forEachIndexed { idx, preset ->
                        SegmentedButton(
                            selected = basePreset == preset,
                            onClick = { onSelectBasePreset(preset) },
                            enabled = !isRunning,
                            shape = SegmentedButtonDefaults.itemShape(idx, BaseLengthPreset.entries.size),
                            label = { Text(preset.shortLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }

            HorizontalDivider()

            // 2. 計測区間
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Text(
                    text = "計測区間",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    BaseCourse.entries.forEachIndexed { idx, c ->
                        SegmentedButton(
                            selected = course == c,
                            onClick = { onSelectCourse(c) },
                            enabled = !isRunning,
                            shape = SegmentedButtonDefaults.itemShape(idx, BaseCourse.entries.size),
                            label = { Text(c.shortLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }

            HorizontalDivider()

            // 3. 補助機能
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Text(
                    text = "補助機能（ON/OFF）",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    FilterChip(selected = volumeKeyEnabled, onClick = onToggleVolumeKey, label = { Text("音量キー計測") })
                    FilterChip(selected = vibrationEnabled, onClick = onToggleVibration, label = { Text("バイブ") })
                }
                Text(
                    text = "音量キー動作：押して開始 → 押して停止",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (savedSummary != null) {
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    Text(
                        text = "前回の保存記録（${course.label} / ${basePreset.shortLabel}）",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "前回平均 %.2f秒 ・ 前回最速 %.2f秒（%d本）",
                            savedSummary.latestAvgMillis / 1000.0,
                            savedSummary.latestBestMillis / 1000.0,
                            savedSummary.sampleCount
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    NeutralTag(
                        text = String.format(Locale.US, "自己ベスト %.2f秒", savedSummary.pbBestMillis / 1000.0),
                        accent = savedSummary.pbBestMillis > 0L
                    )
                    if (savedSummary.recentSessions.isNotEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "直近の計測履歴（最新${savedSummary.recentSessions.size}回）",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            savedSummary.recentSessions.forEach { entry ->
                                val dateLabel = formatPracticeSessionDate(entry.measuredAt).ifBlank { "-" }
                                val valuesLabel = entry.timesMillis.joinToString(", ") {
                                    String.format(Locale.US, "%.2f", it / 1000.0)
                                }
                                Text(
                                    text = "$dateLabel: $valuesLabel 秒",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onDeleteSummary()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "この記録を削除",
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                }
            }
        }
    }
}
