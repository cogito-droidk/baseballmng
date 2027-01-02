package com.example.baseballscoresheet.ui.practicetools

import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
    rightRecord: FormCheckRecord,
    showSkeleton: Boolean,
    playbackSpeed: Float,
    seekRequest: CompareSeekRequest?,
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
    var isPlaying by remember { mutableStateOf(false) }
    var syncLocked by remember { mutableStateOf(false) }
    var offsetMs by remember { mutableLongStateOf(0L) }

    val leftDurationMs = leftRecord.durationMs.coerceAtLeast(1L)
    val rightDurationMs = rightRecord.durationMs.coerceAtLeast(1L)

    DisposableEffect(leftPlayer, rightPlayer) {
        val leftListener = object : Media3Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing || rightPlayer.isPlaying
            }

            override fun onPlayerError(error: PlaybackException) {
                leftUnavailable = true
                leftPlayer.pause()
            }
        }
        val rightListener = object : Media3Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing || leftPlayer.isPlaying
            }

            override fun onPlayerError(error: PlaybackException) {
                rightUnavailable = true
                rightPlayer.pause()
            }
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
        leftUnavailable = false
        leftPosMs = 0L
        preparePlayerSafely(leftPlayer, leftRecord.videoUri) { leftUnavailable = true }
    }
    LaunchedEffect(rightRecord.id, rightRecord.videoUri) {
        rightUnavailable = false
        rightPosMs = 0L
        preparePlayerSafely(rightPlayer, rightRecord.videoUri) { rightUnavailable = true }
    }
    LaunchedEffect(seekRequest?.nonce) {
        val req = seekRequest ?: return@LaunchedEffect
        leftPlayer.pause()
        rightPlayer.pause()
        isPlaying = false
        val clampedL = req.leftMs.coerceIn(0L, leftDurationMs)
        val clampedR = req.rightMs.coerceIn(0L, rightDurationMs)
        leftPosMs = clampedL
        rightPosMs = clampedR
        if (!leftUnavailable) leftPlayer.seekTo(clampedL)
        if (!rightUnavailable) rightPlayer.seekTo(clampedR)
    }
    LaunchedEffect(isPlaying, syncLocked, leftUnavailable, rightUnavailable) {
        if (isPlaying) {
            while (true) {
                if (!leftUnavailable) leftPosMs = leftPlayer.currentPosition.coerceAtLeast(0L)
                if (!rightUnavailable) rightPosMs = rightPlayer.currentPosition.coerceAtLeast(0L)
                val leftEnded = !leftUnavailable && leftPosMs >= leftDurationMs
                val rightEnded = !rightUnavailable && rightPosMs >= rightDurationMs
                if (syncLocked && (leftEnded || rightEnded)) {
                    leftPlayer.pause()
                    rightPlayer.pause()
                    isPlaying = false
                    break
                }
                delay(40L)
            }
        }
    }

    fun seekLeft(targetMs: Long) {
        val clamped = targetMs.coerceIn(0L, leftDurationMs)
        leftPosMs = clamped
        if (!leftUnavailable) {
            leftPlayer.pause()
            leftPlayer.seekTo(clamped)
        }
    }

    fun seekRight(targetMs: Long) {
        val clamped = targetMs.coerceIn(0L, rightDurationMs)
        rightPosMs = clamped
        if (!rightUnavailable) {
            rightPlayer.pause()
            rightPlayer.seekTo(clamped)
        }
    }

    fun seekSynced(targetLeftMs: Long) {
        val (clampedL, clampedR) = FormCheckCompareLogic.computeSyncedPositions(
            targetLeftMs = targetLeftMs,
            offsetMs = offsetMs,
            leftDurationMs = leftDurationMs,
            rightDurationMs = rightDurationMs
        )
        leftPosMs = clampedL
        rightPosMs = clampedR
        if (!leftUnavailable) {
            leftPlayer.pause()
            leftPlayer.seekTo(clampedL)
        }
        if (!rightUnavailable) {
            rightPlayer.pause()
            rightPlayer.seekTo(clampedR)
        }
    }

    val leftFrame = remember(leftRecord.frames, leftPosMs) {
        leftRecord.frames.minByOrNull { kotlin.math.abs(it.timeMs - leftPosMs) }
    }
    val rightFrame = remember(rightRecord.frames, rightPosMs) {
        rightRecord.frames.minByOrNull { kotlin.math.abs(it.timeMs - rightPosMs) }
    }
    val leftBaseNose = remember(leftRecord.frames) {
        FormCheckAnalyzer.estimateBaselineNoseY(leftRecord.frames)
    }
    val rightBaseNose = remember(rightRecord.frames) {
        FormCheckAnalyzer.estimateBaselineNoseY(rightRecord.frames)
    }
    val alignLabel = if (leftRecord.mode == FormCheckMode.BATTING) {
        "インパクトで合わせる"
    } else {
        "着地トップで合わせる"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CompareVideoPane(
                label = "今回 (${formatPracticeSessionDate(leftRecord.measuredAt).ifEmpty { "最新" }})",
                exoPlayer = leftPlayer,
                unavailable = leftUnavailable,
                showSkeleton = showSkeleton,
                frame = leftFrame,
                baselineNoseY = leftBaseNose,
                positionMs = leftPosMs,
                showManualStep = !syncLocked,
                onStepMinus = { seekLeft(leftPosMs - 33L) },
                onStepPlus = { seekLeft(leftPosMs + 33L) },
                modifier = Modifier.weight(1f)
            )
            CompareVideoPane(
                label = "前回 (${formatPracticeSessionDate(rightRecord.measuredAt).ifEmpty { "比較" }})",
                exoPlayer = rightPlayer,
                unavailable = rightUnavailable,
                showSkeleton = showSkeleton,
                frame = rightFrame,
                baselineNoseY = rightBaseNose,
                positionMs = rightPosMs,
                showManualStep = !syncLocked,
                onStepMinus = { seekRight(rightPosMs - 33L) },
                onStepPlus = { seekRight(rightPosMs + 33L) },
                modifier = Modifier.weight(1f)
            )
        }

        // ワンタップ自動合わせ＆同期ロック
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = {
                    val leftKeyMs = FormCheckCompareLogic.resolveAutoAlignKeyFrameMs(leftRecord.diagnosis)
                    val rightKeyMs = FormCheckCompareLogic.resolveAutoAlignKeyFrameMs(rightRecord.diagnosis)
                    seekLeft(leftKeyMs)
                    seekRight(rightKeyMs)
                    offsetMs = FormCheckCompareLogic.computeSyncOffsetMs(leftKeyMs, rightKeyMs)
                    syncLocked = true
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.weight(1.3f)
            ) {
                Text(alignLabel, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilterChip(
                selected = syncLocked,
                onClick = {
                    if (!syncLocked) {
                        offsetMs = FormCheckCompareLogic.computeSyncOffsetMs(leftPosMs, rightPosMs)
                    }
                    syncLocked = !syncLocked
                },
                label = {
                    Text(
                        text = if (syncLocked) "同期ロック中" else "同期ロック",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                }
            )
        }

        if (syncLocked) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                Text(
                    text = formatMs(leftPosMs),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace
                )
                Slider(
                    value = leftPosMs.toFloat().coerceIn(0f, leftDurationMs.toFloat()),
                    onValueChange = { seekSynced(it.toLong()) },
                    valueRange = 0f..leftDurationMs.toFloat(),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = formatMs(leftDurationMs),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        // 共通再生操作バー
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (syncLocked) {
                FilledTonalButton(
                    onClick = { seekSynced(leftPosMs - 33L) },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("-1コマ", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
            }
            Button(
                onClick = {
                    if (isPlaying) {
                        leftPlayer.pause()
                        rightPlayer.pause()
                        isPlaying = false
                    } else {
                        if (!leftUnavailable) leftPlayer.play()
                        if (!rightUnavailable) rightPlayer.play()
                        isPlaying = !leftUnavailable || !rightUnavailable
                    }
                },
                enabled = !leftUnavailable || !rightUnavailable,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.weight(1.1f)
            ) { Text(if (isPlaying) "停止" else "再生", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
            if (syncLocked) {
                FilledTonalButton(
                    onClick = { seekSynced(leftPosMs + 33L) },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("+1コマ", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
            }
            OutlinedButton(
                onClick = onCycleSpeed,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                modifier = Modifier.weight(0.9f)
            ) {
                Text("${playbackSpeed}x", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, maxLines = 1)
            }
            OutlinedButton(
                onClick = onToggleSkeleton,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(if (showSkeleton) "骨格ON" else "骨格OFF", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun CompareVideoPane(
    label: String,
    exoPlayer: ExoPlayer,
    unavailable: Boolean,
    showSkeleton: Boolean,
    frame: PoseFrame?,
    baselineNoseY: Float?,
    positionMs: Long,
    showManualStep: Boolean,
    onStepMinus: () -> Unit,
    onStepPlus: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatMs(positionMs),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(9f / 10f)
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
                    update = { view ->
                        if (view.player !== exoPlayer) view.player = exoPlayer
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    Text(
                        text = "骨格のみ",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            if (showSkeleton) {
                SkeletonOverlayCanvas(
                    frame = frame,
                    baselineNoseY = baselineNoseY,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        if (showManualStep) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilledTonalButton(
                    onClick = onStepMinus,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("-1コマ", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                FilledTonalButton(
                    onClick = onStepPlus,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("+1コマ", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
            }
        }
    }
}

private fun preparePlayerSafely(
    player: ExoPlayer,
    videoUri: String,
    onError: () -> Unit
) {
    if (videoUri.isBlank()) {
        player.stop()
        player.clearMediaItems()
        onError()
        return
    }
    runCatching {
        player.setMediaItem(MediaItem.fromUri(Uri.parse(videoUri)))
        player.prepare()
        player.playWhenReady = false
    }.onFailure { onError() }
}
