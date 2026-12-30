package com.example.baseballscoresheet.ui.practicetools

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.PitchDistancePreset
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticeToolsLogic
import com.example.baseballscoresheet.data.SpeedGunSummary
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.AppToast
import com.example.baseballscoresheet.ui.components.DeleteConfirmDialog
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import java.util.Locale
import kotlinx.coroutines.launch

private const val SPEED_SESSION_TARGET = 3

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SpeedGunTab(
    players: List<Player>,
    summaries: List<SpeedGunSummary>,
    onSaveSession: suspend (playerId: Long, distanceMeters: Double, sessionSpeedsKmh: List<Double>) -> Boolean,
    onDeleteSummary: suspend (playerId: Long, distanceMeters: Double) -> Boolean,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var selectedPlayerId by rememberSaveable { mutableStateOf<Long?>(null) }
    var presetName by rememberSaveable { mutableStateOf(PitchDistancePreset.ELEMENTARY.name) }
    var customDistanceText by rememberSaveable { mutableStateOf("16.0") }
    var isRubberBall by rememberSaveable { mutableStateOf(true) }
    var sessionSpeedsCsv by rememberSaveable { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val selectedPreset = remember(presetName) {
        PitchDistancePreset.entries.find { it.name == presetName } ?: PitchDistancePreset.ELEMENTARY
    }
    val customDistanceParsed = remember(selectedPreset, customDistanceText) {
        if (selectedPreset == PitchDistancePreset.CUSTOM) {
            PracticeToolsLogic.parseCustomDistanceMeters(customDistanceText)
        } else {
            selectedPreset.meters
        }
    }
    val isDistanceValid = customDistanceParsed != null && customDistanceParsed > 0.0
    val distanceMeters = customDistanceParsed ?: 0.0

    val sessionSpeeds = remember(sessionSpeedsCsv) {
        if (sessionSpeedsCsv.isBlank()) {
            emptyList()
        } else {
            sessionSpeedsCsv.split(',').mapNotNull { it.toDoubleOrNull()?.takeIf { v -> v.isFinite() && v > 0.0 } }
        }
    }
    val setSessionSpeeds: (List<Double>) -> Unit = { updated ->
        sessionSpeedsCsv = updated.joinToString(",") { String.format(Locale.US, "%.2f", it) }
    }

    var isHolding by remember { mutableStateOf(false) }
    var pressStartNanos by remember { mutableLongStateOf(0L) }
    var invalidHint by remember { mutableStateOf<String?>(null) }

    val sessionAvg = remember(sessionSpeeds) { PracticeToolsLogic.calculateSessionAverage(sessionSpeeds) }
    val sessionMax = remember(sessionSpeeds) { PracticeToolsLogic.calculateSessionMax(sessionSpeeds) }
    val estInitialAvg = remember(sessionAvg, distanceMeters, isRubberBall) {
        sessionAvg?.let { PracticeToolsLogic.estimateInitialPitchSpeedKmh(it, distanceMeters, isRubberBall) }
    }
    val estInitialMax = remember(sessionMax, distanceMeters, isRubberBall) {
        sessionMax?.let { PracticeToolsLogic.estimateInitialPitchSpeedKmh(it, distanceMeters, isRubberBall) }
    }
    val selectedPlayer = remember(players, selectedPlayerId) {
        selectedPlayerId?.let { pid -> players.find { it.id == pid } }
    }
    val savedSummary = remember(summaries, selectedPlayerId, distanceMeters) {
        val pid = selectedPlayerId ?: return@remember null
        if (distanceMeters <= 0.0) return@remember null
        PracticeToolsLogic.findSpeedGunSummary(summaries, pid, distanceMeters)
    }

    if (showDeleteConfirm && selectedPlayer != null && savedSummary != null) {
        DeleteConfirmDialog(
            content = com.example.baseballscoresheet.ui.components.DeleteConfirmContent(
                title = "球速記録を削除",
                message = String.format(
                    Locale.US,
                    "%sの %.2fm 自己ベスト・最新サマリーを削除しますか？",
                    selectedPlayer.name,
                    savedSummary.distanceMeters
                )
            ),
            onConfirm = {
                showDeleteConfirm = false
                scope.launch {
                    val ok = onDeleteSummary(selectedPlayer.id, savedSummary.distanceMeters)
                    if (ok) {
                        AppToast.show("${selectedPlayer.name}の球速記録を削除しました")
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
                        if (nextId != selectedPlayerId && sessionSpeeds.isNotEmpty()) {
                            setSessionSpeeds(emptyList())
                            invalidHint = null
                            AppToast.show("選手を切り替えたため未保存計測をクリアしました")
                        }
                        selectedPlayerId = nextId
                    }
                )
                Text(
                    text = "投球距離",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    PitchDistancePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = selectedPreset == preset,
                            onClick = {
                                presetName = preset.name
                                invalidHint = null
                            },
                            label = { Text(preset.shortLabel) }
                        )
                    }
                }
                if (selectedPreset == PitchDistancePreset.CUSTOM) {
                    OutlinedTextField(
                        value = customDistanceText,
                        onValueChange = { customDistanceText = it },
                        label = { Text("任意距離 (m)") },
                        supportingText = {
                            Text(
                                if (isDistanceValid) "1.0〜50.0m で入力" else "1.0〜50.0 の数値を入力してください",
                                color = if (isDistanceValid) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                        },
                        isError = !isDistanceValid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = AppInputFieldShape,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "初速換算",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilterChip(
                        selected = isRubberBall,
                        onClick = { isRubberBall = true },
                        label = { Text("軟式") }
                    )
                    FilterChip(
                        selected = !isRubberBall,
                        onClick = { isRubberBall = false },
                        label = { Text("硬式") }
                    )
                }
            }
        }

        // 平均（安定値）＋ 最速（MAX） 2枚カード並列表示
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
                        text = sessionAvg?.let { String.format(Locale.US, "%.1f", it) } ?: "--.-",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "km/h ・ ${sessionSpeeds.size} / $SPEED_SESSION_TARGET 球",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    estInitialAvg?.let { est ->
                        Text(
                            text = String.format(Locale.US, "初速(参考) 約%.1f", est),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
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
                        text = "最速（MAX）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = sessionMax?.let { String.format(Locale.US, "%.1f", it) } ?: "--.-",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = savedSummary?.let {
                            String.format(Locale.US, "自己ベスト %.1f", it.pbMaxKmh)
                        } ?: "km/h",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    estInitialMax?.let { est ->
                        Text(
                            text = String.format(Locale.US, "初速(参考) 約%.1f", est),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }

        // 各球チップ（個別 × 削除）
        if (sessionSpeeds.isNotEmpty()) {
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
                        sessionSpeeds.forEachIndexed { idx, kmh ->
                            InputChip(
                                selected = false,
                                onClick = {
                                    setSessionSpeeds(sessionSpeeds.filterIndexed { i, _ -> i != idx })
                                },
                                label = {
                                    Text(
                                        text = String.format(Locale.US, "%d球: %.1f", idx + 1, kmh),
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

        // 長押し計測パッド
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .pointerInput(isDistanceValid, distanceMeters, sessionSpeeds) {
                    detectTapGestures(
                        onPress = {
                            if (!isDistanceValid) {
                                invalidHint = "正しい距離（1.0〜50.0m）を入力してください"
                                return@detectTapGestures
                            }
                            invalidHint = null
                            isHolding = true
                            pressStartNanos = SystemClock.elapsedRealtimeNanos()
                            try {
                                val released = tryAwaitRelease()
                                if (!released) return@detectTapGestures
                                val elapsedNanos = (SystemClock.elapsedRealtimeNanos() - pressStartNanos).coerceAtLeast(0L)
                                val speed = PracticeToolsLogic.calculatePitchSpeedKmh(distanceMeters, elapsedNanos)
                                if (speed == null) {
                                    invalidHint = "長押しの長さが極端だったためスキップしました"
                                } else {
                                    setSessionSpeeds(sessionSpeeds + speed)
                                }
                            } finally {
                                isHolding = false
                            }
                        }
                    )
                },
            shape = RoundedCornerShape(16.dp),
            color = if (isHolding) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.primaryContainer
            },
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        ) {
            Box(
                modifier = Modifier.padding(AppSpacing.md),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    Text(
                        text = if (isHolding) "計測中… 捕球で離す" else "リリースで押し、捕球で離す",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isHolding) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = if (selectedPlayer == null) {
                            "お試しモード（保存するには選手を選択）"
                        } else {
                            "対象: ${selectedPlayer.name} ・ まとめ保存で上書き"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isHolding) {
                            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        },
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        invalidHint?.let { hint ->
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // 操作行：リセット ／ {選手名}にまとめて保存
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            OutlinedButton(
                onClick = {
                    setSessionSpeeds(emptyList())
                    invalidHint = null
                },
                enabled = sessionSpeeds.isNotEmpty(),
                modifier = Modifier.weight(1f)
            ) {
                Text("リセット")
            }
            Button(
                onClick = {
                    val target = selectedPlayer ?: return@Button
                    if (!isDistanceValid || sessionSpeeds.isEmpty()) return@Button
                    val speedsToSave = sessionSpeeds
                    scope.launch {
                        val ok = onSaveSession(target.id, distanceMeters, speedsToSave)
                        if (ok) {
                            setSessionSpeeds(emptyList())
                            AppToast.show("${target.name}の球速サマリーを保存しました")
                        } else {
                            AppToast.show("保存に失敗しました。もう一度お試しください")
                        }
                    }
                },
                enabled = selectedPlayer != null && sessionSpeeds.isNotEmpty() && isDistanceValid,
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
                            text = String.format(Locale.US, "前回の保存記録（%.2fm）", sum.distanceMeters),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "前回平均 %.1f km/h ・ 前回最速 %.1f km/h（%d球）",
                                sum.latestAvgKmh,
                                sum.latestMaxKmh,
                                sum.sampleCount
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = String.format(Locale.US, "自己ベスト: %.1f km/h", sum.pbMaxKmh),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "球速記録を削除",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}
