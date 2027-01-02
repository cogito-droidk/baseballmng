package com.example.baseballscoresheet.ui.practicetools

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player as Media3Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.baseballscoresheet.data.FormCheckAnalyzer
import com.example.baseballscoresheet.data.FormCheckLandmarks
import com.example.baseballscoresheet.data.FormCheckMode
import com.example.baseballscoresheet.data.FormCheckRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PoseFrame
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppToast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val FRAME_STEP_MS = 33L
private val PLAYBACK_SPEEDS = listOf(1.0f, 0.5f, 0.25f)

private val SKELETON_EDGES: List<Pair<Int, Int>> = listOf(
    FormCheckLandmarks.LEFT_SHOULDER to FormCheckLandmarks.RIGHT_SHOULDER,
    FormCheckLandmarks.LEFT_SHOULDER to FormCheckLandmarks.LEFT_HIP,
    FormCheckLandmarks.RIGHT_SHOULDER to FormCheckLandmarks.RIGHT_HIP,
    FormCheckLandmarks.LEFT_HIP to FormCheckLandmarks.RIGHT_HIP,
    FormCheckLandmarks.LEFT_SHOULDER to FormCheckLandmarks.LEFT_ELBOW,
    FormCheckLandmarks.LEFT_ELBOW to FormCheckLandmarks.LEFT_WRIST,
    FormCheckLandmarks.RIGHT_SHOULDER to FormCheckLandmarks.RIGHT_ELBOW,
    FormCheckLandmarks.RIGHT_ELBOW to FormCheckLandmarks.RIGHT_WRIST,
    FormCheckLandmarks.LEFT_HIP to FormCheckLandmarks.LEFT_KNEE,
    FormCheckLandmarks.LEFT_KNEE to FormCheckLandmarks.LEFT_ANKLE,
    FormCheckLandmarks.RIGHT_HIP to FormCheckLandmarks.RIGHT_KNEE,
    FormCheckLandmarks.RIGHT_KNEE to FormCheckLandmarks.RIGHT_ANKLE
)

@OptIn(UnstableApi::class)
@Composable
internal fun FormCheckTab(
    players: List<Player>,
    records: List<FormCheckRecord>,
    onSaveRecord: suspend (FormCheckRecord) -> Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var selectedPlayerId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedModeIndex by rememberSaveable { mutableIntStateOf(0) }
    val selectedMode = FormCheckMode.entries[selectedModeIndex.coerceIn(0, FormCheckMode.entries.lastIndex)]

    var showSkeleton by rememberSaveable { mutableStateOf(true) }
    var speedIndex by rememberSaveable { mutableIntStateOf(0) }
    val playbackSpeed = PLAYBACK_SPEEDS[speedIndex.coerceIn(0, PLAYBACK_SPEEDS.lastIndex)]

    var currentRecord by remember { mutableStateOf<FormCheckRecord?>(null) }
    var viewingPrevious by rememberSaveable { mutableStateOf(false) }

    var isExtracting by remember { mutableStateOf(false) }
    var extractProgress by remember { mutableFloatStateOf(0f) }
    var extractErrorMessage by remember { mutableStateOf<String?>(null) }
    var modelMissing by remember { mutableStateOf(false) }
    var videoUnavailable by remember { mutableStateOf(false) }

    var positionMs by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    var selectedItemKey by remember { mutableStateOf<String?>(null) }

    val historyForSelection = remember(records, selectedPlayerId, selectedMode) {
        records
            .filter { it.playerId == selectedPlayerId && it.mode == selectedMode }
            .sortedByDescending { it.measuredAt }
    }
    val previousRecord = remember(historyForSelection, currentRecord) {
        val current = currentRecord
        if (current != null) historyForSelection.firstOrNull { it.id != current.id }
        else historyForSelection.firstOrNull()
    }
    val displayedRecord: FormCheckRecord? = when {
        viewingPrevious && previousRecord != null -> previousRecord
        currentRecord != null -> currentRecord
        else -> historyForSelection.firstOrNull()
    }

    LaunchedEffect(Unit) {
        modelMissing = !FormCheckPoseExtractor.hasModelAsset(context)
    }

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Media3Player.REPEAT_MODE_OFF
        }
    }
    DisposableEffect(exoPlayer) {
        val listener = object : Media3Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                videoUnavailable = true
                isPlaying = false
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(playbackSpeed) { exoPlayer.setPlaybackSpeed(playbackSpeed) }
    LaunchedEffect(displayedRecord?.videoUri, displayedRecord?.id) {
        val rec = displayedRecord
        videoUnavailable = false
        positionMs = 0L
        selectedItemKey = rec?.diagnosis?.focusItem?.key
        if (rec == null || rec.videoUri.isBlank()) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            return@LaunchedEffect
        }
        runCatching {
            exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(rec.videoUri)))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = false
        }.onFailure { videoUnavailable = true }
    }
    LaunchedEffect(isPlaying, videoUnavailable) {
        if (isPlaying && !videoUnavailable) {
            while (true) {
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                delay(50L)
            }
        }
    }

    val pickVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        viewingPrevious = false
        isExtracting = true
        extractProgress = 0f
        extractErrorMessage = null
        videoUnavailable = false
        coroutineScope.launch {
            val res = FormCheckPoseExtractor.extract(context, uri) { progress ->
                withContext(Dispatchers.Main.immediate) {
                    extractProgress = progress
                }
            }
            when (res) {
                is FormCheckPoseExtractor.ExtractionResult.ModelMissing -> {
                    modelMissing = true
                    AppToast.show("モデルファイルが見つかりません")
                }

                is FormCheckPoseExtractor.ExtractionResult.Error -> {
                    extractErrorMessage = res.message
                    AppToast.show(res.message)
                }

                is FormCheckPoseExtractor.ExtractionResult.Success -> {
                    modelMissing = false
                    extractErrorMessage = null
                    val diagnosis = FormCheckAnalyzer.analyze(selectedMode, res.frames)
                    val record = FormCheckRecord(
                        id = System.currentTimeMillis(),
                        playerId = selectedPlayerId,
                        mode = selectedMode,
                        videoUri = uri.toString(),
                        durationMs = res.durationMs,
                        measuredAt = System.currentTimeMillis(),
                        frames = res.frames,
                        diagnosis = diagnosis
                    )
                    currentRecord = record
                    selectedItemKey = diagnosis.focusItem.key
                    AppToast.show("解析が完了しました（${res.frames.size}フレーム）")
                }
            }
            isExtracting = false
        }
    }

    fun seekAndPause(targetMs: Long) {
        val duration = (displayedRecord?.durationMs ?: 0L).coerceAtLeast(1L)
        val clamped = targetMs.coerceIn(0L, duration)
        positionMs = clamped
        if (!videoUnavailable) {
            exoPlayer.pause()
            exoPlayer.seekTo(clamped)
        }
    }

    val activeFrame = remember(displayedRecord?.frames, positionMs) {
        displayedRecord?.frames.orEmpty().minByOrNull { kotlin.math.abs(it.timeMs - positionMs) }
    }
    val baselineNoseY = remember(displayedRecord?.frames) {
        FormCheckAnalyzer.estimateBaselineNoseY(displayedRecord?.frames.orEmpty())
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        CompactPlayerSelectorBar(
            players = players,
            selectedPlayerId = selectedPlayerId,
            onSelectPlayer = { newId ->
                selectedPlayerId = newId
                viewingPrevious = false
            },
            pbBadgeText = null,
            onPbClick = null
        )

        FormCheckModeAndPickRow(
            selectedModeIndex = selectedModeIndex,
            isExtracting = isExtracting,
            onSelectMode = { index, mode ->
                selectedModeIndex = index
                viewingPrevious = false
                currentRecord = currentRecord?.let { rec ->
                    if (rec.mode == mode) rec
                    else rec.copy(mode = mode, diagnosis = FormCheckAnalyzer.analyze(mode, rec.frames))
                }
            },
            onPickVideo = { pickVideoLauncher.launch(arrayOf("video/*")) }
        )

        if (modelMissing) {
            FormCheckNoticeBanner(
                text = "モデルファイルが見つかりません（assets/pose_landmarker_lite.task を配置してください）",
                isError = true
            )
        }

        extractErrorMessage?.let { errMsg ->
            FormCheckNoticeBanner(
                text = errMsg,
                isError = true
            )
        }

        if (isExtracting) {
            FormCheckExtractingCard(progress = extractProgress)
        }

        val rec = displayedRecord
        if (rec == null) {
            FormCheckEmptyGuideCard()
        } else {
            FormCheckHistoryToggleRow(
                previousRecord = previousRecord,
                viewingPrevious = viewingPrevious,
                onSelectViewingPrevious = { viewingPrevious = it }
            )
            if (videoUnavailable) {
                FormCheckNoticeBanner(
                    text = "動画ファイルが見つかりません（骨格データのみ表示）",
                    isError = false
                )
            }
            FormCheckPlayerSection(
                exoPlayer = exoPlayer,
                durationMs = rec.durationMs.coerceAtLeast(1L),
                positionMs = positionMs,
                isPlaying = isPlaying,
                videoUnavailable = videoUnavailable,
                showSkeleton = showSkeleton,
                playbackSpeed = playbackSpeed,
                activeFrame = activeFrame,
                baselineNoseY = baselineNoseY,
                canSave = currentRecord != null && !viewingPrevious,
                onSeek = ::seekAndPause,
                onTogglePlay = {
                    if (!videoUnavailable) {
                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                    }
                },
                onCycleSpeed = { speedIndex = (speedIndex + 1) % PLAYBACK_SPEEDS.size },
                onToggleSkeleton = { showSkeleton = !showSkeleton },
                onSave = {
                    val toSave = currentRecord ?: return@FormCheckPlayerSection
                    coroutineScope.launch {
                        val ok = onSaveRecord(toSave)
                        AppToast.show(if (ok) "フォーム解析を保存しました" else "保存に失敗しました")
                    }
                }
            )
            FormCheckDiagnosisSection(
                diagnosis = rec.diagnosis,
                selectedItemKey = selectedItemKey,
                onSeekToItem = { item ->
                    selectedItemKey = item.key
                    seekAndPause(item.keyFrameMs)
                }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun FormCheckModeAndPickRow(
    selectedModeIndex: Int,
    isExtracting: Boolean,
    onSelectMode: (Int, FormCheckMode) -> Unit,
    onPickVideo: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
            FormCheckMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = index == selectedModeIndex,
                    onClick = {
                        if (selectedModeIndex != index) {
                            onSelectMode(index, mode)
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(index, FormCheckMode.entries.size),
                    icon = {},
                    label = { Text(mode.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }
        Button(
            onClick = onPickVideo,
            enabled = !isExtracting,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(text = "動画を選ぶ", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun FormCheckNoticeBanner(text: String, isError: Boolean) {
    val bg = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val fg = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = fg,
            modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = 8.dp)
        )
    }
}

@Composable
private fun FormCheckExtractingCard(progress: Float) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            val percent = (progress * 100f).toInt().coerceIn(0, 100)
            Text(
                text = "骨格データを解析中… $percent%",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun FormCheckEmptyGuideCard() {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Text(
                text = "動画を選んでフォームチェック",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "真横から全身が入るように撮ると正確に診断できます",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun FormCheckHistoryToggleRow(
    previousRecord: FormCheckRecord?,
    viewingPrevious: Boolean,
    onSelectViewingPrevious: (Boolean) -> Unit
) {
    if (previousRecord == null) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
        FilterChip(
            selected = !viewingPrevious,
            onClick = { onSelectViewingPrevious(false) },
            label = { Text("今回", maxLines = 1) }
        )
        FilterChip(
            selected = viewingPrevious,
            onClick = { onSelectViewingPrevious(true) },
            label = {
                val date = formatPracticeSessionDate(previousRecord.measuredAt)
                Text(if (date.isNotEmpty()) "前回 ($date)" else "前回", maxLines = 1)
            }
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun FormCheckPlayerSection(
    exoPlayer: ExoPlayer,
    durationMs: Long,
    positionMs: Long,
    isPlaying: Boolean,
    videoUnavailable: Boolean,
    showSkeleton: Boolean,
    playbackSpeed: Float,
    activeFrame: PoseFrame?,
    baselineNoseY: Float?,
    canSave: Boolean,
    onSeek: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleSkeleton: () -> Unit,
    onSave: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black)
        ) {
            if (!videoUnavailable) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            player = exoPlayer
                        }
                    },
                    update = { view ->
                        if (view.player !== exoPlayer) view.player = exoPlayer
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (showSkeleton) {
                SkeletonOverlayCanvas(
                    frame = activeFrame,
                    baselineNoseY = baselineNoseY,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Text(
                text = formatMs(positionMs),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace
            )
            Slider(
                value = positionMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                onValueChange = { onSeek(it.toLong()) },
                valueRange = 0f..durationMs.toFloat(),
                modifier = Modifier.weight(1f)
            )
            Text(
                text = formatMs(durationMs),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = { onSeek(positionMs - FRAME_STEP_MS) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("-1コマ", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
            Button(
                onClick = onTogglePlay,
                enabled = !videoUnavailable,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.weight(1.2f)
            ) {
                Text(if (isPlaying) "停止" else "再生", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
            FilledTonalButton(
                onClick = { onSeek(positionMs + FRAME_STEP_MS) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("+1コマ", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onCycleSpeed,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "${playbackSpeed}x",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1
                )
            }
            OutlinedButton(
                onClick = onToggleSkeleton,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = if (showSkeleton) "骨格 ON" else "骨格 OFF",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1
                )
            }
            if (canSave) {
                FilledTonalButton(
                    onClick = onSave,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1.3f)
                ) {
                    Text("この解析を保存", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun SkeletonOverlayCanvas(
    frame: PoseFrame?,
    baselineNoseY: Float?,
    modifier: Modifier = Modifier
) {
    val lineColor = Color(0xFF4ADE80)
    val jointColor = Color(0xFFFFFFFF)
    val baselineColor = Color(0xFFFACC15).copy(alpha = 0.7f)

    Canvas(modifier = modifier) {
        if (baselineNoseY != null) {
            val y = (baselineNoseY * size.height).coerceIn(0f, size.height)
            drawLine(
                color = baselineColor,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
            )
        }
        val landmarks = frame?.landmarks ?: return@Canvas
        SKELETON_EDGES.forEach { (fromIdx, toIdx) ->
            val a = landmarks[fromIdx]
            val b = landmarks[toIdx]
            if (a != null && b != null) {
                drawLine(
                    color = lineColor,
                    start = Offset(a.x * size.width, a.y * size.height),
                    end = Offset(b.x * size.width, b.y * size.height),
                    strokeWidth = 5f,
                    cap = StrokeCap.Round
                )
            }
        }
        landmarks.forEach { (idx, pt) ->
            val radius = if (idx == FormCheckLandmarks.NOSE) 8f else 5f
            val color = if (idx == FormCheckLandmarks.NOSE) Color(0xFFFACC15) else jointColor
            drawCircle(
                color = color,
                radius = radius,
                center = Offset(pt.x * size.width, pt.y * size.height)
            )
        }
    }
}
