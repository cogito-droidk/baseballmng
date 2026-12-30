package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.ui.components.NumberStepperRow
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.TournamentRuleConfig
import com.example.baseballscoresheet.data.TournamentRuleLogic
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.ClockTimePickerDialog
import com.example.baseballscoresheet.ui.detail.ScoreSheetRenderer
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * スリーストライク時の判定ボトムシート（他の打撃・走塁・交代シートと統一した下から開く操作性）
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StrikeoutDecisionBottomSheet(
    canUncaught: Boolean,
    hasRunners: Boolean = false,
    onSelectStrikeout: (detail: String, subType: String) -> Unit,
    onOpenDetailSheet: () -> Unit,
    onContinueOverCount: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val options = listOf(
        listOf(
            Triple("空振り三振", "スイングアウト", PitchRecord.PITCH_SUB_SWING) to true,
            Triple("見逃し三振", "コール三振", PitchRecord.PITCH_SUB_CALLED) to true
        ),
        listOf(
            Triple(
                "振り逃げ(セーフ)",
                if (hasRunners && canUncaught) "1塁出塁＋走者確認へ" else "1塁出塁を記録",
                PitchRecord.PITCH_SUB_SWING
            ) to canUncaught,
            Triple(
                "振り逃げ(アウト)",
                if (hasRunners && canUncaught) "送球アウト＋走者確認へ" else "捕手→1塁送球アウト",
                PitchRecord.PITCH_SUB_SWING
            ) to canUncaught
        )
    )

    val refined = com.example.baseballscoresheet.theme.LocalRefinedUi.current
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
                .padding(horizontal = AppSpacing.lg)
                .navigationBarsPadding()
                .padding(bottom = AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "三振の判定",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "3つ目のストライクの結果を選択してください",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!canUncaught) {
                Surface(
                    shape = RoundedCornerShape(if (refined) 8.dp else 10.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (refined) "▲ 1塁走者あり（0死/1死）のため振り逃げは成立しません" else "1塁走者あり（0死/1死）のため振り逃げは成立しません",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm)
                    )
                }
            }

            if (refined) {
                val flatItems = options.flatten()
                com.example.baseballscoresheet.ui.components.FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                    flatItems.forEachIndexed { idx, (item, enabled) ->
                        val (detail, hint, subType) = item
                        val symbolBadge = when (detail) {
                            "空振り三振" -> "SO"
                            "見逃し三振" -> "K"
                            "振り逃げ(セーフ)" -> "出塁"
                            "振り逃げ(アウト)" -> "2-3"
                            else -> ""
                        }
                        val stripeColor = when {
                            !enabled -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            detail == "振り逃げ(セーフ)" -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.error
                        }
                        androidx.compose.foundation.layout.Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (enabled) Modifier.clickable { onSelectStrikeout(detail, subType) } else Modifier)
                                .height(IntrinsicSize.Min),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .background(stripeColor)
                            )
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = detail,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = hint,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (symbolBadge.isNotEmpty()) {
                                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Text(
                                            text = symbolBadge,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                        if (idx < flatItems.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    options.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                        ) {
                            rowItems.forEach { (item, enabled) ->
                                val (detail, hint, subType) = item
                                Surface(
                                    onClick = { onSelectStrikeout(detail, subType) },
                                    enabled = enabled,
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (enabled) {
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (enabled) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.md),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = detail,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = hint,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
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

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onOpenDetailSheet()
                },
                shape = RoundedCornerShape(if (refined) 10.dp else 12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "詳細入力シートで記録（走者進塁・送球を指定）",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            TextButton(
                onClick = {
                    onDismiss()
                    onContinueOverCount()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "審判カウント誤りで続行（3Sでも継続）",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun LiveScoreSheetPreviewDialog(
    state: ScoreEntryUiState,
    onDismiss: () -> Unit
) {
    var previewIsTop by remember { mutableStateOf(state.liveState.isTop) }
    var bitmap by remember { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(previewIsTop, state.pitchRecords, state.lineups, state.substitutions, state.allPlayers) {
        val model = state.buildScoreSheet(previewIsTop)
        if (model != null) {
            bitmap = withContext(Dispatchers.Default) {
                ScoreSheetRenderer.renderToBitmap(
                    model = model,
                    scale = 1.6f,
                    substitutions = state.substitutions,
                    allPlayers = state.allPlayers
                )?.asImageBitmap()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black.copy(alpha = 0.94f)
        ) {
            var scale by remember { mutableFloatStateOf(1f) }
            var offset by remember { mutableStateOf(Offset.Zero) }
            var containerSize by remember { mutableStateOf(IntSize.Zero) }

            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { containerSize = it }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (scale * zoom).coerceIn(1f, 4f)
                                scale = newScale
                                if (newScale > 1f) {
                                    val currentBitmap = bitmap
                                    val aspect = if (currentBitmap != null && currentBitmap.height > 0) {
                                        currentBitmap.width.toFloat() / currentBitmap.height.toFloat()
                                    } else {
                                        1f
                                    }
                                    val renderedH = minOf(containerSize.height.toFloat(), containerSize.width / aspect)
                                    val maxX = (containerSize.width * (newScale - 1f)) / 2f
                                    val maxY = ((renderedH * newScale - containerSize.height.toFloat()) / 2f).coerceAtLeast(0f)
                                    offset = Offset(
                                        x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                                        y = (offset.y + pan.y).coerceIn(-maxY, maxY)
                                    )
                                } else {
                                    offset = Offset.Zero
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val currentBitmap = bitmap
                    if (currentBitmap != null) {
                        Image(
                            bitmap = currentBitmap,
                            contentDescription = "試合中スコアシート",
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(
                                    currentBitmap.width.coerceAtLeast(1).toFloat() /
                                        currentBitmap.height.coerceAtLeast(1).toFloat()
                                )
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offset.x,
                                    translationY = offset.y
                                )
                        )
                    } else {
                        CircularProgressIndicator(color = Color.White)
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = previewIsTop,
                            onClick = { previewIsTop = true; scale = 1f; offset = Offset.Zero },
                            label = { Text("先攻 (${state.visitorTeam?.abbreviation ?: "先攻"})") }
                        )
                        FilterChip(
                            selected = !previewIsTop,
                            onClick = { previewIsTop = false; scale = 1f; offset = Offset.Zero },
                            label = { Text("後攻 (${state.homeTeam?.abbreviation ?: "後攻"})") }
                        )
                    }
                    Button(onClick = onDismiss) {
                        Text("閉じる")
                    }
                }

                Text(
                    text = "ピンチで拡大縮小 / ドラッグで移動",
                    color = Color.LightGray,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(14.dp)
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
internal fun CompactScoreboardCardPreview() {
    BaseballScoreSheetTheme {
        CompactScoreboardCard(
            visitorName = "相手チーム",
            homeName = "マイチーム",
            live = LiveGameState(
                inning = 1,
                isTop = false,
                visitorInningScores = listOf(0),
                homeInningScores = listOf(0),
                visitorTeamStats = TeamBoxStats(runs = 0, hits = 1, errors = 0),
                homeTeamStats = TeamBoxStats(runs = 0, hits = 0, errors = 0)
            ),
            isGameFinished = false
        )
    }
}

@Preview(showBackground = true)
@Composable
internal fun LiveFieldDiamondPanelPreview() {
    BaseballScoreSheetTheme {
        LiveFieldDiamondPanel(
            hasRunner1 = true,
            hasRunner2 = false,
            hasRunner3 = true,
            runner1Player = Player(1L, 1L, "山田", "", 1, "右投右打"),
            runner2Player = null,
            runner3Player = Player(2L, 1L, "佐藤", "", 10, "右投左打"),
            onBaseClick = {},
            modifier = Modifier.size(160.dp)
        )
    }
}

@Preview(showBackground = true)
@Composable
internal fun ContextualQuickFlickButtonPreview() {
    BaseballScoreSheetTheme {
        ContextualQuickFlickButton(
            hasRunners = true,
            onOpenRunnerEvent = {},
            onOpenPickoff = {},
            modifier = Modifier
                .width(156.dp)
                .height(54.dp)
        )
    }
}

/**
 * 試合時間・ルール・球数制限設定ボトムシート
 */
@Composable
internal fun ScoreEntryLocalSettingsSheet(
    game: Game,
    tournamentRules: List<TournamentRuleConfig>,
    durationMinutes: Int,
    maxInnings: Int,
    changeRuleRunsLimit: Int?,
    batterAroundChangeEnabled: Boolean,
    pitchLimitWarning: Int,
    pitchLimitMax: Int,
    onDurationMinutesChange: (Int) -> Unit,
    onMaxInningsChange: (Int) -> Unit,
    onChangeRuleRunsLimitChange: (Int?) -> Unit,
    onBatterAroundChangeEnabledChange: (Boolean) -> Unit,
    onPitchLimitWarningChange: (Int) -> Unit,
    onPitchLimitMaxChange: (Int) -> Unit,
    onApplyTournamentRule: (TournamentRuleConfig) -> Unit,
    onUpdateGameTime: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var expandedRuleMenu by remember { mutableStateOf(false) }

    AppFormBottomSheet(
        title = "試合時間・ルール設定",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (tournamentRules.isNotEmpty()) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { expandedRuleMenu = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("大会マスタから一括設定")
                    }
                    DropdownMenu(expanded = expandedRuleMenu, onDismissRequest = { expandedRuleMenu = false }) {
                        tournamentRules.forEach { rule ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(rule.tournamentName, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = TournamentRuleLogic.formatRuleSummary(rule),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                },
                                onClick = {
                                    onApplyTournamentRule(rule)
                                    expandedRuleMenu = false
                                }
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    val displayScheduledEnd = game.scheduledEndTime.ifBlank {
                        if (!game.isFinished) game.endTime else ""
                    }
                    Text("開始〜終了予定", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = if (game.startTime.isNotBlank() && displayScheduledEnd.isNotBlank()) {
                            "${game.startTime} 〜 $displayScheduledEnd"
                        } else {
                            "未設定"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                FilledTonalButton(
                    onClick = {
                        val cal = Calendar.getInstance()
                        val startMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
                        val startStr = ScoreStatsUtils.formatClockTime(startMin)
                        val endStr = ScoreStatsUtils.calculateEndTime(startStr, durationMinutes) ?: ""
                        onUpdateGameTime(startStr, endStr)
                    },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("今すぐ開始", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            var showStartTimePicker by remember { mutableStateOf(false) }

            OutlinedButton(
                onClick = { showStartTimePicker = true },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (game.startTime.isNotBlank()) "開始時刻を変更 (${game.startTime})" else "開始時刻を手動選択",
                    fontSize = 12.sp
                )
            }

            if (showStartTimePicker) {
                val cal = remember { Calendar.getInstance() }
                ClockTimePickerDialog(
                    initialTime = game.startTime,
                    defaultHour = cal.get(Calendar.HOUR_OF_DAY),
                    defaultMinute = cal.get(Calendar.MINUTE),
                    title = "開始時刻を選択",
                    onTimeSelected = { startStr ->
                        val endStr = ScoreStatsUtils.calculateEndTime(startStr, durationMinutes) ?: ""
                        onUpdateGameTime(startStr, endStr)
                    },
                    onDismiss = { showStartTimePicker = false }
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("試合制限時間", modifier = Modifier.weight(1f))
                NumberStepperRow(
                    value = durationMinutes,
                    onValueChange = onDurationMinutesChange,
                    min = TournamentRuleConfig.MIN_DURATION_MINUTES,
                    max = TournamentRuleConfig.MAX_DURATION_MINUTES,
                    step = 5,
                    unit = "分"
                )
            }

            HorizontalDivider()

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("最大イニング数", modifier = Modifier.weight(1f))
                NumberStepperRow(
                    value = maxInnings,
                    onValueChange = onMaxInningsChange,
                    min = 1
                )
            }
            val currentRunsLimit = changeRuleRunsLimit ?: 0
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("得点交代ルール（0でなし）", modifier = Modifier.weight(1f))
                NumberStepperRow(
                    valueText = if (currentRunsLimit > 0) "${currentRunsLimit}点" else "なし",
                    onDecrement = {
                        val next = (currentRunsLimit - 1).coerceAtLeast(0)
                        onChangeRuleRunsLimitChange(next.takeIf { it > 0 })
                    },
                    onIncrement = {
                        val next = (currentRunsLimit + 1).coerceAtMost(TournamentRuleConfig.MAX_CHANGE_RULE_RUNS)
                        onChangeRuleRunsLimitChange(next)
                    },
                    canDecrement = currentRunsLimit > 0,
                    canIncrement = currentRunsLimit < TournamentRuleConfig.MAX_CHANGE_RULE_RUNS
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("打者一巡で攻守交代", modifier = Modifier.weight(1f))
                Switch(
                    checked = batterAroundChangeEnabled,
                    onCheckedChange = onBatterAroundChangeEnabledChange
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("警告球数", modifier = Modifier.weight(1f))
                NumberStepperRow(
                    valueText = if (pitchLimitWarning > 0) "$pitchLimitWarning" else "なし",
                    onDecrement = { onPitchLimitWarningChange((pitchLimitWarning - 5).coerceAtLeast(0)) },
                    onIncrement = {
                        onPitchLimitWarningChange((pitchLimitWarning + 5).coerceAtMost(TournamentRuleConfig.MAX_PITCH_LIMIT))
                    },
                    canDecrement = pitchLimitWarning > 0,
                    canIncrement = pitchLimitWarning < TournamentRuleConfig.MAX_PITCH_LIMIT
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("上限球数", modifier = Modifier.weight(1f))
                NumberStepperRow(
                    valueText = if (pitchLimitMax > 0) "$pitchLimitMax" else "なし",
                    onDecrement = { onPitchLimitMaxChange((pitchLimitMax - 5).coerceAtLeast(0)) },
                    onIncrement = {
                        onPitchLimitMaxChange((pitchLimitMax + 5).coerceAtMost(TournamentRuleConfig.MAX_PITCH_LIMIT))
                    },
                    canDecrement = pitchLimitMax > 0,
                    canIncrement = pitchLimitMax < TournamentRuleConfig.MAX_PITCH_LIMIT
                )
            }
        }
    }
}
