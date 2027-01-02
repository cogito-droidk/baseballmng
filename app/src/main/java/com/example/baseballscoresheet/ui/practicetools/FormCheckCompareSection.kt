package com.example.baseballscoresheet.ui.practicetools

import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player as Media3Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.baseballscoresheet.data.FormCheckAnalyzer
import com.example.baseballscoresheet.data.FormCheckCompareLogic
import com.example.baseballscoresheet.data.FormCheckMode
import com.example.baseballscoresheet.data.FormCheckRecord
import com.example.baseballscoresheet.data.PoseFrame
import com.example.baseballscoresheet.theme.AppSpacing
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
internal fun FormCheckCompareSection(
    leftRecord: FormCheckRecord,
    rightRecord: FormCheckRecord?,
    isCustomRight: Boolean,
    isExtractingCompare: Boolean,
    compareExtractProgress: Float,
    showSkeleton: Boolean,
    playbackSpeed: Float,
    seekRequest: CompareSeekRequest?,
    onPickCompareVideo: () -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleSkeleton: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val leftPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply { repeatMode = Media3Player.REPEAT_MODE_OFF }
    }
    val rightPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply { repeatMode = Media3Player.REPEAT_MODE_OFF }
    }

    var leftPosMs by remember { mutableLongStateOf(0L) }
    var rightPosMs by remember { mutableLongStateOf(0L) }
    var leftUnavailable by remember { mutableStateOf(false) }
    var rightUnavailable by remember { mutableStateOf(false) }
    var leftAspectRatio by remember { mutableStateOf<Float?>(null) }
    var rightAspectRatio by remember { mutableStateOf<Float?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var syncLocked by remember { mutableStateOf(false) }
    var offsetMs by remember { mutableLongStateOf(0L) }

    val leftDurationMs = leftRecord.durationMs.coerceAtLeast(1L)
    val rightDurationMs = (rightRecord?.durationMs ?: 1L).coerceAtLeast(1L)
    val hasRight = rightRecord != null

    DisposableEffect(leftPlayer, rightPlayer) {
        val leftListener = object : Media3Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing || rightPlayer.isPlaying }
            override fun onVideoSizeChanged(videoSize: VideoSize) { leftAspectRatio = computeAspectRatio(videoSize) }
            override fun onPlayerError(error: PlaybackException) { leftUnavailable = true; leftPlayer.pause() }
        }
        val rightListener = object : Media3Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing || leftPlayer.isPlaying }
            override fun onVideoSizeChanged(videoSize: VideoSize) { rightAspectRatio = computeAspectRatio(videoSize) }
            override fun onPlayerError(error: PlaybackException) { rightUnavailable = true; rightPlayer.pause() }
        }
        leftPlayer.addListener(leftListener)
        rightPlayer.addListener(rightListener)
        onDispose {
            leftPlayer.removeListener(leftListener)
            rightPlayer.removeListener(rightListener)
            leftPlayer.release()
            rightPlayer.release()
        }
    }

    LaunchedEffect(playbackSpeed) {
        leftPlayer.setPlaybackSpeed(playbackSpeed)
        rightPlayer.setPlaybackSpeed(playbackSpeed)
    }
    LaunchedEffect(leftRecord.id, leftRecord.videoUri) {
        leftUnavailable = false; leftAspectRatio = null; leftPosMs = 0L
        preparePlayerSafely(leftPlayer, leftRecord.videoUri) { leftUnavailable = true }
    }
    LaunchedEffect(rightRecord?.id, rightRecord?.videoUri) {
        rightUnavailable = false; rightAspectRatio = null; rightPosMs = 0L; syncLocked = false
        if (rightRecord == null) { rightPlayer.stop(); rightPlayer.clearMediaItems() }
        else preparePlayerSafely(rightPlayer, rightRecord.videoUri) { rightUnavailable = true }
    }
    LaunchedEffect(seekRequest?.nonce) {
        val req = seekRequest ?: return@LaunchedEffect
        isPlaying = false
        leftPosMs = seekPlayerSafely(leftPlayer, req.leftMs, leftDurationMs, !leftUnavailable)
        if (hasRight) rightPosMs = seekPlayerSafely(rightPlayer, req.rightMs, rightDurationMs, !rightUnavailable)
    }
    LaunchedEffect(isPlaying, syncLocked, leftUnavailable, rightUnavailable, hasRight) {
        if (!isPlaying) return@LaunchedEffect
        while (true) {
            if (!leftUnavailable) leftPosMs = leftPlayer.currentPosition.coerceAtLeast(0L)
            if (hasRight && !rightUnavailable) rightPosMs = rightPlayer.currentPosition.coerceAtLeast(0L)
            val reachedEnd = shouldStopSyncedPlayback(
                syncLocked, leftUnavailable, leftPosMs, leftDurationMs, hasRight, rightUnavailable, rightPosMs, rightDurationMs
            )
            if (reachedEnd) {
                leftPlayer.pause(); rightPlayer.pause(); isPlaying = false
                break
            }
            delay(40L)
        }
    }

    fun seekLeft(targetMs: Long) { leftPosMs = seekPlayerSafely(leftPlayer, targetMs, leftDurationMs, !leftUnavailable) }
    fun seekRight(targetMs: Long) {
        if (hasRight) rightPosMs = seekPlayerSafely(rightPlayer, targetMs, rightDurationMs, !rightUnavailable)
    }
    fun seekSynced(targetLeftMs: Long) {
        val (clampedL, clampedR) = FormCheckCompareLogic.computeSyncedPositions(
            targetLeftMs, offsetMs, leftDurationMs, rightDurationMs
        )
        leftPosMs = seekPlayerSafely(leftPlayer, clampedL, leftDurationMs, !leftUnavailable)
        rightPosMs = seekPlayerSafely(rightPlayer, clampedR, rightDurationMs, hasRight && !rightUnavailable)
    }

    val leftFrame = remember(leftRecord.frames, leftPosMs) {
        leftRecord.frames.minByOrNull { kotlin.math.abs(it.timeMs - leftPosMs) }
    }
    val rightFrame = remember(rightRecord?.frames, rightPosMs) {
        rightRecord?.frames.orEmpty().minByOrNull { kotlin.math.abs(it.timeMs - rightPosMs) }
    }
    val leftBaseNose = remember(leftRecord.frames) { FormCheckAnalyzer.estimateBaselineNoseY(leftRecord.frames) }
    val rightBaseNose = remember(rightRecord?.frames) { FormCheckAnalyzer.estimateBaselineNoseY(rightRecord?.frames.orEmpty()) }
    val alignLabel = if (leftRecord.mode == FormCheckMode.BATTING) "インパクトで合わせる" else "着地トップで合わせる"
    val rightLabel = resolveRightPaneLabel(rightRecord, isCustomRight)

    var userStackedOverride by remember { mutableStateOf<Boolean?>(null) }
    val isLandscape = (leftAspectRatio ?: rightAspectRatio ?: 1.77f) >= 1.1f
    val isStacked = userStackedOverride ?: isLandscape

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
        CompareOptionsRow(
            isStacked = isStacked,
            showPreviousChip = rightRecord != null && !isCustomRight,
            isCustomRight = isCustomRight,
            isExtractingCompare = isExtractingCompare,
            onToggleStacked = { userStackedOverride = !isStacked },
            onPickCompareVideo = onPickCompareVideo
        )

        CompareVideosLayout(
            mode = leftRecord.mode,
            isStacked = isStacked,
            leftLabel = "今回 (${formatPracticeSessionDate(leftRecord.measuredAt).ifEmpty { "最新" }})",
            leftPlayer = leftPlayer,
            leftUnavailable = leftUnavailable,
            leftFrame = leftFrame,
            leftBaseNose = leftBaseNose,
            leftAspectRatio = leftAspectRatio,
            leftPosMs = leftPosMs,
            onLeftStepMinus = { seekLeft(leftPosMs - FORM_CHECK_FRAME_STEP_MS) },
            onLeftStepPlus = { seekLeft(leftPosMs + FORM_CHECK_FRAME_STEP_MS) },
            rightRecord = rightRecord,
            rightLabel = rightLabel,
            rightPlayer = rightPlayer,
            rightUnavailable = rightUnavailable,
            rightFrame = rightFrame,
            rightBaseNose = rightBaseNose,
            rightAspectRatio = rightAspectRatio,
            rightPosMs = rightPosMs,
            onRightStepMinus = { seekRight(rightPosMs - FORM_CHECK_FRAME_STEP_MS) },
            onRightStepPlus = { seekRight(rightPosMs + FORM_CHECK_FRAME_STEP_MS) },
            showSkeleton = showSkeleton,
            showManualStep = !syncLocked,
            isExtractingCompare = isExtractingCompare,
            compareExtractProgress = compareExtractProgress,
            onPickCompareVideo = onPickCompareVideo
        )

        CompareSyncControlRow(
            hasRight = hasRight,
            alignLabel = alignLabel,
            syncLocked = syncLocked,
            onAutoAlign = {
                if (rightRecord != null) {
                    val leftKeyMs = FormCheckCompareLogic.resolveAutoAlignKeyFrameMs(leftRecord.diagnosis)
                    val rightKeyMs = FormCheckCompareLogic.resolveAutoAlignKeyFrameMs(rightRecord.diagnosis)
                    seekLeft(leftKeyMs); seekRight(rightKeyMs)
                    offsetMs = FormCheckCompareLogic.computeSyncOffsetMs(leftKeyMs, rightKeyMs)
                    syncLocked = true
                }
            },
            onToggleSyncLock = {
                if (!syncLocked) offsetMs = FormCheckCompareLogic.computeSyncOffsetMs(leftPosMs, rightPosMs)
                syncLocked = !syncLocked
            }
        )

        if (syncLocked && hasRight) {
            Row(
                modifier = Modifier.fillMaxWidth().height(26.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(formatMs(leftPosMs), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                Slider(
                    value = leftPosMs.toFloat().coerceIn(0f, leftDurationMs.toFloat()),
                    onValueChange = { seekSynced(it.toLong()) },
                    valueRange = 0f..leftDurationMs.toFloat(),
                    modifier = Modifier.weight(1f)
                )
                Text(formatMs(leftDurationMs), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            }
        }

        // 1動画モードと共通の1行5ボタン操作バー
        FormCheckTransportBar(
            isPlaying = isPlaying,
            playEnabled = !leftUnavailable || (hasRight && !rightUnavailable),
            playbackSpeed = playbackSpeed,
            showSkeleton = showSkeleton,
            onStepMinus = {
                if (syncLocked && hasRight) seekSynced(leftPosMs - FORM_CHECK_FRAME_STEP_MS)
                else { seekLeft(leftPosMs - FORM_CHECK_FRAME_STEP_MS); seekRight(rightPosMs - FORM_CHECK_FRAME_STEP_MS) }
            },
            onTogglePlay = {
                if (isPlaying) { leftPlayer.pause(); rightPlayer.pause(); isPlaying = false }
                else {
                    if (!leftUnavailable) leftPlayer.play()
                    if (hasRight && !rightUnavailable) rightPlayer.play()
                    isPlaying = !leftUnavailable || (hasRight && !rightUnavailable)
                }
            },
            onStepPlus = {
                if (syncLocked && hasRight) seekSynced(leftPosMs + FORM_CHECK_FRAME_STEP_MS)
                else { seekLeft(leftPosMs + FORM_CHECK_FRAME_STEP_MS); seekRight(rightPosMs + FORM_CHECK_FRAME_STEP_MS) }
            },
            onCycleSpeed = onCycleSpeed,
            onToggleSkeleton = onToggleSkeleton
        )
    }
}

@Composable
private fun CompareOptionsRow(
    isStacked: Boolean,
    showPreviousChip: Boolean,
    isCustomRight: Boolean,
    isExtractingCompare: Boolean,
    onToggleStacked: () -> Unit,
    onPickCompareVideo: () -> Unit
) {
    // 3要素に整理したコンパクト比較サブ行: [上下 ⇄ 左右] [前回] [比較動画を選ぶ]
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(
            onClick = onToggleStacked,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            modifier = Modifier.height(32.dp)
        ) {
            Text(
                text = if (isStacked) "上下 ⇄ 左右" else "左右 ⇄ 上下",
                fontSize = 11.sp,
                maxLines = 1
            )
        }
        if (showPreviousChip) {
            FilterChip(
                selected = true,
                onClick = {},
                label = { Text("前回", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
            )
        }
        FilterChip(
            selected = isCustomRight,
            enabled = !isExtractingCompare,
            onClick = onPickCompareVideo,
            label = { Text("比較動画を選ぶ", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
        )
    }
}

@Composable
private fun CompareSyncControlRow(
    hasRight: Boolean,
    alignLabel: String,
    syncLocked: Boolean,
    onAutoAlign: () -> Unit,
    onToggleSyncLock: () -> Unit
) {
    if (!hasRight) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(
            onClick = onAutoAlign,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            modifier = Modifier.weight(1.3f).height(34.dp)
        ) {
            Text(alignLabel, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        FilterChip(
            selected = syncLocked,
            onClick = onToggleSyncLock,
            label = {
                Text(
                    text = if (syncLocked) "同期ロック中" else "同期ロック",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1
                )
            }
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun CompareVideosLayout(
    mode: FormCheckMode,
    isStacked: Boolean,
    leftLabel: String,
    leftPlayer: ExoPlayer,
    leftUnavailable: Boolean,
    leftFrame: PoseFrame?,
    leftBaseNose: Float?,
    leftAspectRatio: Float?,
    leftPosMs: Long,
    onLeftStepMinus: () -> Unit,
    onLeftStepPlus: () -> Unit,
    rightRecord: FormCheckRecord?,
    rightLabel: String,
    rightPlayer: ExoPlayer,
    rightUnavailable: Boolean,
    rightFrame: PoseFrame?,
    rightBaseNose: Float?,
    rightAspectRatio: Float?,
    rightPosMs: Long,
    onRightStepMinus: () -> Unit,
    onRightStepPlus: () -> Unit,
    showSkeleton: Boolean,
    showManualStep: Boolean,
    isExtractingCompare: Boolean,
    compareExtractProgress: Float,
    onPickCompareVideo: () -> Unit
) {
    val paneAspectRatio = if (isStacked) 16f / 9f else 9f / 10f
    if (isStacked) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CompareVideoPane(
                label = leftLabel, mode = mode, exoPlayer = leftPlayer, unavailable = leftUnavailable,
                showSkeleton = showSkeleton, frame = leftFrame, baselineNoseY = leftBaseNose,
                videoAspectRatio = leftAspectRatio, paneAspectRatio = paneAspectRatio,
                positionMs = leftPosMs, showManualStep = showManualStep,
                onStepMinus = onLeftStepMinus, onStepPlus = onLeftStepPlus,
                modifier = Modifier.fillMaxWidth()
            )
            if (rightRecord != null) {
                CompareVideoPane(
                    label = rightLabel, mode = mode, exoPlayer = rightPlayer, unavailable = rightUnavailable,
                    showSkeleton = showSkeleton, frame = rightFrame, baselineNoseY = rightBaseNose,
                    videoAspectRatio = rightAspectRatio, paneAspectRatio = paneAspectRatio,
                    positionMs = rightPosMs, showManualStep = showManualStep,
                    onStepMinus = onRightStepMinus, onStepPlus = onRightStepPlus,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                EmptyCompareVideoPane(
                    label = rightLabel, isExtracting = isExtractingCompare, progress = compareExtractProgress,
                    paneAspectRatio = paneAspectRatio, onPickCompareVideo = onPickCompareVideo,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    } else {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CompareVideoPane(
                label = leftLabel, mode = mode, exoPlayer = leftPlayer, unavailable = leftUnavailable,
                showSkeleton = showSkeleton, frame = leftFrame, baselineNoseY = leftBaseNose,
                videoAspectRatio = leftAspectRatio, paneAspectRatio = paneAspectRatio,
                positionMs = leftPosMs, showManualStep = showManualStep,
                onStepMinus = onLeftStepMinus, onStepPlus = onLeftStepPlus,
                modifier = Modifier.weight(1f)
            )
            if (rightRecord != null) {
                CompareVideoPane(
                    label = rightLabel, mode = mode, exoPlayer = rightPlayer, unavailable = rightUnavailable,
                    showSkeleton = showSkeleton, frame = rightFrame, baselineNoseY = rightBaseNose,
                    videoAspectRatio = rightAspectRatio, paneAspectRatio = paneAspectRatio,
                    positionMs = rightPosMs, showManualStep = showManualStep,
                    onStepMinus = onRightStepMinus, onStepPlus = onRightStepPlus,
                    modifier = Modifier.weight(1f)
                )
            } else {
                EmptyCompareVideoPane(
                    label = rightLabel, isExtracting = isExtractingCompare, progress = compareExtractProgress,
                    paneAspectRatio = paneAspectRatio, onPickCompareVideo = onPickCompareVideo,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun EmptyCompareVideoPane(
    label: String,
    isExtracting: Boolean,
    progress: Float,
    paneAspectRatio: Float,
    onPickCompareVideo: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(paneAspectRatio)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isExtracting) {
                    val percent = (progress * 100f).toInt().coerceIn(0, 100)
                    Text("解析中 $percent%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                } else {
                    Text(
                        text = "お手本や別テイクと比較できます",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = onPickCompareVideo,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("比較動画を選ぶ", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun CompareVideoPane(
    label: String,
    mode: FormCheckMode,
    exoPlayer: ExoPlayer,
    unavailable: Boolean,
    showSkeleton: Boolean,
    frame: PoseFrame?,
    baselineNoseY: Float?,
    videoAspectRatio: Float?,
    paneAspectRatio: Float,
    positionMs: Long,
    showManualStep: Boolean,
    onStepMinus: () -> Unit,
    onStepPlus: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(formatMs(positionMs), style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(paneAspectRatio)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black)
        ) {
            if (!unavailable) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            player = exoPlayer
                        }
                    },
                    update = { view -> if (view.player !== exoPlayer) view.player = exoPlayer },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    Text("骨格のみ", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
            if (showSkeleton) {
                SkeletonOverlayCanvas(
                    frame = frame,
                    baselineNoseY = baselineNoseY,
                    videoAspectRatio = videoAspectRatio,
                    mode = mode,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        if (showManualStep) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(
                    onClick = onStepMinus,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    modifier = Modifier.weight(1f).height(30.dp)
                ) { Text("-1", fontSize = 11.sp, maxLines = 1) }
                OutlinedButton(
                    onClick = onStepPlus,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    modifier = Modifier.weight(1f).height(30.dp)
                ) { Text("+1", fontSize = 11.sp, maxLines = 1) }
            }
        }
    }
}

private fun computeAspectRatio(videoSize: VideoSize): Float? =
    if (videoSize.width > 0 && videoSize.height > 0) {
        (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
    } else null

private fun preparePlayerSafely(player: ExoPlayer, videoUri: String, onError: () -> Unit) {
    if (videoUri.isBlank()) { player.stop(); player.clearMediaItems(); onError(); return }
    runCatching {
        player.setMediaItem(MediaItem.fromUri(Uri.parse(videoUri)))
        player.prepare(); player.playWhenReady = false
    }.onFailure { onError() }
}

private fun seekPlayerSafely(player: ExoPlayer, targetMs: Long, durationMs: Long, available: Boolean): Long {
    val clamped = targetMs.coerceIn(0L, durationMs)
    if (available) { player.pause(); player.seekTo(clamped) }
    return clamped
}

private fun shouldStopSyncedPlayback(
    syncLocked: Boolean,
    leftUnavailable: Boolean,
    leftPosMs: Long,
    leftDurationMs: Long,
    hasRight: Boolean,
    rightUnavailable: Boolean,
    rightPosMs: Long,
    rightDurationMs: Long
): Boolean {
    if (!syncLocked) return false
    val leftEnded = !leftUnavailable && leftPosMs >= leftDurationMs
    val rightEnded = hasRight && !rightUnavailable && rightPosMs >= rightDurationMs
    return leftEnded || rightEnded
}

private fun resolveRightPaneLabel(rightRecord: FormCheckRecord?, isCustomRight: Boolean): String = when {
    rightRecord == null -> "比較動画"
    isCustomRight -> "別動画"
    else -> "前回 (${formatPracticeSessionDate(rightRecord.measuredAt).ifEmpty { "比較" }})"
}
