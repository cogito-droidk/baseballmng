package com.example.baseballscoresheet.ui.practicetools

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.BaseCourse
import com.example.baseballscoresheet.data.BaseLengthPreset
import com.example.baseballscoresheet.data.BaseRunningSummary
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticeToolsLogic
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppToast
import com.example.baseballscoresheet.ui.components.DeleteConfirmDialog
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val RUNNING_SESSION_TARGET = 2

@Suppress("CyclomaticComplexMethod", "LongMethod")
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BaseRunningStopwatchTab(
    players: List<Player>,
    summaries: List<BaseRunningSummary>,
    onSaveSession: suspend (playerId: Long, baseLengthMeters: Double, baseCount: Int, sessionMillis: List<Long>) -> Boolean,
    onDeleteSummary: suspend (playerId: Long, baseLengthMeters: Double, baseCount: Int) -> Boolean,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var selectedPlayerId by rememberSaveable { mutableStateOf<Long?>(null) }
    var basePresetName by rememberSaveable { mutableStateOf(BaseLengthPreset.ELEMENTARY.name) }
    var courseName by rememberSaveable { mutableStateOf(BaseCourse.TO_FIRST.name) }
    var sessionMillisCsv by rememberSaveable { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }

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

    LaunchedEffect(isRunning) {
        if (isRunning) {
            while (true) {
                elapsedMillis = (SystemClock.elapsedRealtime() - startRealtimeMs).coerceAtLeast(0L)
                delay(30L)
            }
        }
    }

    val sessionAvgMs = remember(sessionMillis) { PracticeToolsLogic.calculateSessionAverageMillis(sessionMillis) }
    val sessionBestMs = remember(sessionMillis) { PracticeToolsLogic.calculateSessionBestMillis(sessionMillis) }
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
            content = com.example.baseballscoresheet.ui.components.DeleteConfirmContent(
                title = "走塁記録を削除",
                message = "${selectedPlayer.name}の ${course.label}（${basePreset.shortLabel}）自己ベスト・最新サマリーを削除しますか？"
            ),
            onConfirm = {
                showDeleteConfirm = false
                scope.launch {
                    val ok = onDeleteSummary(selectedPlayer.id, savedSummary.baseLengthMeters, savedSummary.baseCount)
                    if (ok) {
                        AppToast.show("${selectedPlayer.name}の走塁記録を削除しました")
                    } else {
                        AppToast.show("削除に失敗しました")
                    }
                }
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.md),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                OptionalPlayerSelector(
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
                    }
                )
                Text(
                    text = "塁間距離",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    BaseLengthPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = basePreset == preset,
                            onClick = {
                                if (basePreset != preset) {
                                    basePresetName = preset.name
                                    setSessionMillis(emptyList())
                                    elapsedMillis = 0L
                                    hintMessage = null
                                }
                            },
                            enabled = !isRunning,
                            label = { Text(preset.shortLabel) }
                        )
                    }
                }
                Text(
                    text = "計測区間",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    BaseCourse.entries.forEach { c ->
                        FilterChip(
                            selected = course == c,
                            onClick = {
                                if (course != c) {
                                    courseName = c.name
                                    setSessionMillis(emptyList())
                                    elapsedMillis = 0L
                                    hintMessage = null
                                }
                            },
                            enabled = !isRunning,
                            label = { Text(c.label) }
                        )
                    }
                }
            }
        }

        // 平均 ＋ ベスト 2枚カード並列表示
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            FlatSectionCard(modifier = Modifier.weight(1f)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "平均（安定値）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = sessionAvgMs?.let { String.format(Locale.US, "%.2f", it / 1000.0) } ?: "--.--",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "秒 ・ ${sessionMillis.size} / $RUNNING_SESSION_TARGET 本",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            FlatSectionCard(modifier = Modifier.weight(1f)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "ベスト（最速）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = sessionBestMs?.let { String.format(Locale.US, "%.2f", it / 1000.0) } ?: "--.--",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = savedSummary?.let {
                            String.format(Locale.US, "自己ベスト %.2f秒", it.pbBestMillis / 1000.0)
                        } ?: "秒",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 各本チップ（個別 × 削除）
        if (sessionMillis.isNotEmpty()) {
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    Text(
                        text = "計測結果（タップで削除）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        sessionMillis.forEachIndexed { idx, ms ->
                            InputChip(
                                selected = false,
                                onClick = {
                                    setSessionMillis(sessionMillis.filterIndexed { i, _ -> i != idx })
                                },
                                label = {
                                    Text(
                                        text = String.format(Locale.US, "%d本: %.2f秒", idx + 1, ms / 1000.0),
                                        fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "この計測を削除",
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }

        val toggleStopwatch: () -> Unit = {
            if (!isRunning) {
                hintMessage = null
                elapsedMillis = 0L
                startRealtimeMs = SystemClock.elapsedRealtime()
                isRunning = true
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
                    hintMessage = "短すぎる計測のためスキップしました"
                } else {
                    setSessionMillis(sessionMillis + finalMs)
                    hintMessage = null
                }
            }
        }

        // ライブタイマー表示（待機時 surfaceContainerLow + outlineVariant / 計測中のみ primary 反転・面タップで開始/停止）
        Surface(
            onClick = toggleStopwatch,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = if (isRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(
                width = if (isRunning) 1.5.dp else 1.dp,
                color = if (isRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = String.format(Locale.US, "%.2f 秒", elapsedMillis / 1000.0),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = if (isRunning) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = liveMetrics?.let {
                        String.format(Locale.US, "距離 %.1fm ・ 推定 %.2f m/s", it.distanceMeters, it.speedMps)
                    } ?: String.format(Locale.US, "距離 %.1fm", totalDistance),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isRunning) {
                        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                Text(
                    text = if (isRunning) {
                        "タップでストップ"
                    } else {
                        "タップでスタート / ストップ"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isRunning) {
                        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                hintMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isRunning) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Button(
                onClick = toggleStopwatch,
                modifier = Modifier.weight(1f)
            ) {
                Text(if (isRunning) "ストップ（記録）" else "スタート")
            }
            OutlinedButton(
                onClick = {
                    isRunning = false
                    elapsedMillis = 0L
                    hintMessage = null
                },
                enabled = isRunning || elapsedMillis > 0L,
                modifier = Modifier.weight(0.6f)
            ) {
                Text("クリア")
            }
        }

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
            var isSaving by remember { mutableStateOf(false) }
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

        savedSummary?.let { sum ->
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = AppSpacing.md, top = AppSpacing.sm, bottom = AppSpacing.sm, end = AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "前回の保存記録（${course.label} / ${basePreset.shortLabel}）",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "前回平均 %.2f秒 ・ 前回最速 %.2f秒（%d本）",
                                sum.latestAvgMillis / 1000.0,
                                sum.latestBestMillis / 1000.0,
                                sum.sampleCount
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = String.format(Locale.US, "自己ベスト: %.2f秒", sum.pbBestMillis / 1000.0),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "走塁記録を削除",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}
