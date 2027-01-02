package com.example.baseballscoresheet.ui.practicetools

import android.net.Uri
import android.view.LayoutInflater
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
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player as Media3Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.baseballscoresheet.R
import com.example.baseballscoresheet.data.FormCheckAnalyzer
import com.example.baseballscoresheet.data.FormCheckCompareLogic
import com.example.baseballscoresheet.data.FormCheckLoopRange
import com.example.baseballscoresheet.data.FormCheckMode
import com.example.baseballscoresheet.data.FormCheckRecord
import com.example.baseballscoresheet.data.FormCheckTrailLogic
import com.example.baseballscoresheet.data.PoseFrame
import com.example.baseballscoresheet.data.TrailSample
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppToast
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
    showTrail: Boolean,
    playbackSpeed: Float,
    seekRequest: CompareSeekRequest?,
    onPickCompareVideo: () -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleSkeleton: () -> Unit,
    onToggleTrail: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val leftPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply { repeatMode = Media3Player.REPEAT_MODE_OFF }
    }
    val rightPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Media3Player.REPEAT_MODE_OFF
            volume = 0f
        }
    }

    val leftStartMs = FormCheckTrailLogic.effectiveClipStartMs(leftRecord)
    val leftEndMs = FormCheckTrailLogic.effectiveClipEndMs(leftRecord)
    val rightStartMs = rightRecord?.let { FormCheckTrailLogic.effectiveClipStartMs(it) } ?: 0L
    val rightEndMs = rightRecord?.let { FormCheckTrailLogic.effectiveClipEndMs(it) } ?: 1L
    val hasRight = rightRecord != null

    var leftPosMs by remember { mutableLongStateOf(leftStartMs) }
    var rightPosMs by remember { mutableLongStateOf(rightStartMs) }
    var leftUnavailable by remember { mutableStateOf(false) }
    var rightUnavailable by remember { mutableStateOf(false) }
    var leftAspectRatio by remember { mutableStateOf<Float?>(null) }
    var rightAspectRatio by remember { mutableStateOf<Float?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var syncLocked by remember { mutableStateOf(false) }
    var offsetMs by remember { mutableLongStateOf(0L) }
    var loopEnabled by remember { mutableStateOf(false) }
    var loopRange by remember { mutableStateOf<FormCheckLoopRange?>(null) }
    var isCustomLoop by remember { mutableStateOf(false) }

    LaunchedEffect(leftRecord.id) {
        loopEnabled = false; loopRange = null; isCustomLoop = false
    }

    var leftPlayerView by remember { mutableStateOf<PlayerView?>(null) }
    var rightPlayerView by remember { mutableStateOf<PlayerView?>(null) }
    var playbackActivityNonce by remember { mutableLongStateOf(0L) }
    FormCheckCompareLifecycleEffect(
        leftPlayer = leftPlayer,
        rightPlayer = rightPlayer,
        leftPlayerView = leftPlayerView,
        rightPlayerView = rightPlayerView,
        leftUnavailable = leftUnavailable,
        rightUnavailable = rightUnavailable,
        hasRight = hasRight,
        leftPosProvider = { leftPosMs },
        rightPosProvider = { rightPosMs },
        onPaused = { isPlaying = false }
    )
    FormCheckCompareIdlePauseEffect(
        isPlaying = isPlaying,
        activityNonce = playbackActivityNonce,
        onTimeout = {
            leftPlayer.pause()
            rightPlayer.pause()
            isPlaying = false
            AppToast.show("省電力のため一時停止しました")
        }
    )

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
            leftPlayer.removeListener(leftListener); rightPlayer.removeListener(rightListener)
            leftPlayer.release(); rightPlayer.release()
        }
    }

    LaunchedEffect(playbackSpeed) { leftPlayer.setPlaybackSpeed(playbackSpeed); rightPlayer.setPlaybackSpeed(playbackSpeed) }
    LaunchedEffect(leftRecord.id, leftRecord.videoUri) {
        leftUnavailable = false; leftAspectRatio = null; leftPosMs = leftStartMs
        preparePlayerSafely(leftPlayer, leftRecord.videoUri, leftStartMs) { leftUnavailable = true }
    }
    LaunchedEffect(rightRecord?.id, rightRecord?.videoUri) {
        rightUnavailable = false; rightAspectRatio = null; rightPosMs = rightStartMs; syncLocked = false
        if (rightRecord == null) { rightPlayer.stop(); rightPlayer.clearMediaItems() }
        else preparePlayerSafely(rightPlayer, rightRecord.videoUri, rightStartMs) { rightUnavailable = true }
    }
    LaunchedEffect(seekRequest?.nonce) {
        val req = seekRequest ?: return@LaunchedEffect
        isPlaying = false
        leftPosMs = seekPlayerSafely(leftPlayer, req.leftMs, leftStartMs, leftEndMs, !leftUnavailable)
        if (hasRight) rightPosMs = seekPlayerSafely(rightPlayer, req.rightMs, rightStartMs, rightEndMs, !rightUnavailable)
    }
    LaunchedEffect(isPlaying, syncLocked, leftUnavailable, rightUnavailable, hasRight, loopEnabled, loopRange) {
        if (!isPlaying) return@LaunchedEffect
        val pollMs = if (loopEnabled) 30L else 50L
        while (true) {
            if (!leftUnavailable) leftPosMs = leftPlayer.currentPosition.coerceAtLeast(0L)
            if (hasRight && !rightUnavailable) rightPosMs = rightPlayer.currentPosition.coerceAtLeast(0L)
            val wrapped = tryWrapCompareLoop(
                leftPlayer = leftPlayer, rightPlayer = rightPlayer,
                leftPosMs = leftPosMs, leftEndMs = leftEndMs, rightEndMs = rightEndMs,
                offsetMs = offsetMs, syncLocked = syncLocked, hasRight = hasRight,
                leftUnavailable = leftUnavailable, rightUnavailable = rightUnavailable,
                loopEnabled = loopEnabled, loopRange = loopRange
            )
            if (wrapped != null) {
                leftPosMs = wrapped.first; rightPosMs = wrapped.second
            } else if (shouldStopSyncedPlayback(syncLocked, leftUnavailable, leftPosMs, leftEndMs, hasRight, rightUnavailable, rightPosMs, rightEndMs)) {
                leftPlayer.pause(); rightPlayer.pause(); isPlaying = false
                break
            }
            delay(pollMs)
        }
    }

    fun seekLeft(targetMs: Long) {
        playbackActivityNonce = System.nanoTime()
        leftPosMs = seekPlayerSafely(leftPlayer, targetMs, leftStartMs, leftEndMs, !leftUnavailable)
    }
    fun seekRight(targetMs: Long) {
        playbackActivityNonce = System.nanoTime()
        if (hasRight) rightPosMs = seekPlayerSafely(rightPlayer, targetMs, rightStartMs, rightEndMs, !rightUnavailable)
    }
    fun seekSynced(targetLeftMs: Long) {
        playbackActivityNonce = System.nanoTime()
        val clampedL = targetLeftMs.coerceIn(leftStartMs, leftEndMs)
        val clampedR = (clampedL - offsetMs).coerceIn(rightStartMs, rightEndMs)
        leftPosMs = seekPlayerSafely(leftPlayer, clampedL, leftStartMs, leftEndMs, !leftUnavailable)
        rightPosMs = seekPlayerSafely(rightPlayer, clampedR, rightStartMs, rightEndMs, hasRight && !rightUnavailable)
    }

    val leftBaseNose = remember(leftRecord.frames) { FormCheckAnalyzer.estimateBaselineNoseY(leftRecord.frames) }
    val rightBaseNose = remember(rightRecord?.frames) { FormCheckAnalyzer.estimateBaselineNoseY(rightRecord?.frames.orEmpty()) }
    val alignLabel = if (leftRecord.mode == FormCheckMode.BATTING) "インパクトで合わせる" else "着地トップで合わせる"
    val rightLabel = resolveRightPaneLabel(rightRecord, isCustomRight)

    var userStackedOverride by remember { mutableStateOf<Boolean?>(null) }
    val isLandscape = (leftAspectRatio ?: rightAspectRatio ?: 1.77f) >= 1.1f
    val isStacked = userStackedOverride ?: isLandscape

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        CompareOptionsRow(
            isStacked = isStacked, showPreviousChip = rightRecord != null && !isCustomRight,
            isCustomRight = isCustomRight, isExtractingCompare = isExtractingCompare,
            onToggleStacked = { userStackedOverride = !isStacked }, onPickCompareVideo = onPickCompareVideo
        )
        CompareVideosLayout(
            mode = leftRecord.mode, isStacked = isStacked,
            leftLabel = "今回 (${formatPracticeSessionDate(leftRecord.measuredAt).ifEmpty { "最新" }})",
            leftPlayer = leftPlayer, leftUnavailable = leftUnavailable, leftFrames = leftRecord.frames,
            leftBaseNose = leftBaseNose, leftAspectRatio = leftAspectRatio,
            leftPosProvider = { leftPosMs },
            onLeftPlayerViewChanged = { leftPlayerView = it },
            onLeftStepMinus = { seekLeft(leftPosMs - FORM_CHECK_FRAME_STEP_MS) },
            onLeftStepPlus = { seekLeft(leftPosMs + FORM_CHECK_FRAME_STEP_MS) },
            rightRecord = rightRecord, rightLabel = rightLabel, rightPlayer = rightPlayer,
            rightUnavailable = rightUnavailable, rightFrames = rightRecord?.frames.orEmpty(),
            rightBaseNose = rightBaseNose, rightAspectRatio = rightAspectRatio,
            rightPosProvider = { rightPosMs },
            onRightPlayerViewChanged = { rightPlayerView = it },
            onRightStepMinus = { seekRight(rightPosMs - FORM_CHECK_FRAME_STEP_MS) },
            onRightStepPlus = { seekRight(rightPosMs + FORM_CHECK_FRAME_STEP_MS) },
            showSkeleton = showSkeleton, showTrail = showTrail, showManualStep = !syncLocked,
            isExtractingCompare = isExtractingCompare, compareExtractProgress = compareExtractProgress,
            onPickCompareVideo = onPickCompareVideo
        )
        CompareSyncControlRow(
            hasRight = hasRight, alignLabel = alignLabel, syncLocked = syncLocked,
            onAutoAlign = {
                val aligned = autoAlignComparePair(leftRecord, rightRecord, leftPlayer, rightPlayer, leftStartMs, leftEndMs, rightStartMs, rightEndMs, !leftUnavailable, !rightUnavailable)
                if (aligned != null) { leftPosMs = aligned.first; rightPosMs = aligned.second; offsetMs = aligned.third; syncLocked = true }
            },
            onToggleSyncLock = {
                if (!syncLocked) offsetMs = FormCheckCompareLogic.computeSyncOffsetMs(leftPosMs, rightPosMs)
                syncLocked = !syncLocked
            }
        )
        val displayLoopRange = remember(loopRange, leftRecord.id, leftEndMs) {
            loopRange ?: FormCheckCompareLogic.resolveDefaultLoopRange(leftRecord.diagnosis, leftEndMs)
        }
        CompareSyncSliderWithLoopHighlight(syncLocked && hasRight, { leftPosMs }, leftStartMs, leftEndMs, loopEnabled, displayLoopRange, ::seekSynced)
        FormCheckLoopBar(
            loopEnabled = loopEnabled,
            loopRange = displayLoopRange,
            isCustomLoop = isCustomLoop,
            onToggleLoop = {
                val res = nextCompareLoopToggle(leftRecord, leftEndMs, loopEnabled, loopRange, isCustomLoop)
                loopEnabled = res.first; loopRange = res.second; isCustomLoop = res.third
            },
            onSetStart = {
                loopRange = nextCompareLoopEdge(leftRecord, leftEndMs, loopRange, leftPosMs, isStart = true)
                loopEnabled = true; isCustomLoop = true
            },
            onSetEnd = {
                loopRange = nextCompareLoopEdge(leftRecord, leftEndMs, loopRange, leftPosMs, isStart = false)
                loopEnabled = true; isCustomLoop = true
            },
            onResetDefault = {
                loopRange = FormCheckCompareLogic.resolveDefaultLoopRange(leftRecord.diagnosis, leftEndMs)
                isCustomLoop = false
            }
        )
        val stepPair: (Long) -> Unit = { delta ->
            if (syncLocked && hasRight) seekSynced(leftPosMs + delta)
            else { seekLeft(leftPosMs + delta); seekRight(rightPosMs + delta) }
        }
        FormCheckTransportBar(
            isPlaying = isPlaying, playEnabled = !leftUnavailable || (hasRight && !rightUnavailable),
            playbackSpeed = playbackSpeed, showSkeleton = showSkeleton, showTrail = showTrail,
            onStepMinus = { stepPair(-FORM_CHECK_FRAME_STEP_MS) },
            onTogglePlay = {
                playbackActivityNonce = System.nanoTime()
                val res = toggleComparePlayback(
                    isPlaying, leftPlayer, rightPlayer, leftPosMs, rightPosMs,
                    leftStartMs, leftEndMs, rightStartMs, rightEndMs, offsetMs,
                    syncLocked, hasRight, leftUnavailable, rightUnavailable, loopEnabled, loopRange
                )
                leftPosMs = res.first; rightPosMs = res.second; isPlaying = res.third
            },
            onStepPlus = { stepPair(FORM_CHECK_FRAME_STEP_MS) },
            onCycleSpeed = onCycleSpeed, onToggleSkeleton = onToggleSkeleton, onToggleTrail = onToggleTrail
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
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(
            onClick = onToggleStacked,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            modifier = Modifier.height(32.dp)
        ) { Text(if (isStacked) "上下 ⇄ 左右" else "左右 ⇄ 上下", fontSize = 11.sp, maxLines = 1) }
        if (showPreviousChip) {
            FilterChip(selected = true, onClick = {}, label = { Text("前回", style = MaterialTheme.typography.labelSmall, maxLines = 1) })
        }
        FilterChip(
            selected = isCustomRight, enabled = !isExtractingCompare, onClick = onPickCompareVideo,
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
        ) { Text(alignLabel, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        FilterChip(
            selected = syncLocked, onClick = onToggleSyncLock,
            label = { Text(if (syncLocked) "同期ロック中" else "同期ロック", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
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
    leftFrames: List<PoseFrame>,
    leftBaseNose: Float?,
    leftAspectRatio: Float?,
    leftPosProvider: () -> Long,
    onLeftPlayerViewChanged: (PlayerView?) -> Unit,
    onLeftStepMinus: () -> Unit,
    onLeftStepPlus: () -> Unit,
    rightRecord: FormCheckRecord?,
    rightLabel: String,
    rightPlayer: ExoPlayer,
    rightUnavailable: Boolean,
    rightFrames: List<PoseFrame>,
    rightBaseNose: Float?,
    rightAspectRatio: Float?,
    rightPosProvider: () -> Long,
    onRightPlayerViewChanged: (PlayerView?) -> Unit,
    onRightStepMinus: () -> Unit,
    onRightStepPlus: () -> Unit,
    showSkeleton: Boolean,
    showTrail: Boolean,
    showManualStep: Boolean,
    isExtractingCompare: Boolean,
    compareExtractProgress: Float,
    onPickCompareVideo: () -> Unit
) {
    val paneAspectRatio = if (isStacked) 16f / 9f else 9f / 10f
    if (isStacked) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CompareVideoPane(
                leftLabel, mode, leftPlayer, leftUnavailable, showSkeleton, showTrail, leftFrames,
                leftBaseNose, leftAspectRatio, paneAspectRatio, leftPosProvider, showManualStep,
                onLeftPlayerViewChanged, onLeftStepMinus, onLeftStepPlus, Modifier.fillMaxWidth()
            )
            if (rightRecord != null) {
                CompareVideoPane(
                    rightLabel, mode, rightPlayer, rightUnavailable, showSkeleton, showTrail, rightFrames,
                    rightBaseNose, rightAspectRatio, paneAspectRatio, rightPosProvider, showManualStep,
                    onRightPlayerViewChanged, onRightStepMinus, onRightStepPlus, Modifier.fillMaxWidth()
                )
            } else {
                EmptyCompareVideoPane(rightLabel, isExtractingCompare, compareExtractProgress, paneAspectRatio, onPickCompareVideo, Modifier.fillMaxWidth())
            }
        }
    } else {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CompareVideoPane(
                leftLabel, mode, leftPlayer, leftUnavailable, showSkeleton, showTrail, leftFrames,
                leftBaseNose, leftAspectRatio, paneAspectRatio, leftPosProvider, showManualStep,
                onLeftPlayerViewChanged, onLeftStepMinus, onLeftStepPlus, Modifier.weight(1f)
            )
            if (rightRecord != null) {
                CompareVideoPane(
                    rightLabel, mode, rightPlayer, rightUnavailable, showSkeleton, showTrail, rightFrames,
                    rightBaseNose, rightAspectRatio, paneAspectRatio, rightPosProvider, showManualStep,
                    onRightPlayerViewChanged, onRightStepMinus, onRightStepPlus, Modifier.weight(1f)
                )
            } else {
                EmptyCompareVideoPane(rightLabel, isExtractingCompare, compareExtractProgress, paneAspectRatio, onPickCompareVideo, Modifier.weight(1f))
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
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(
            modifier = Modifier.fillMaxWidth().aspectRatio(paneAspectRatio).clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center
        ) {
            Column(modifier = Modifier.padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (isExtracting) {
                    val percent = (progress * 100f).toInt().coerceIn(0, 100)
                    Text("解析中 $percent%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                } else {
                    Text("お手本や別テイクと比較できます", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    Button(onClick = onPickCompareVideo, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp), modifier = Modifier.height(34.dp)) {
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
    showTrail: Boolean,
    frames: List<PoseFrame>,
    baselineNoseY: Float?,
    videoAspectRatio: Float?,
    paneAspectRatio: Float,
    positionProvider: () -> Long,
    showManualStep: Boolean,
    onPlayerViewChanged: (PlayerView?) -> Unit,
    onStepMinus: () -> Unit,
    onStepPlus: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            ComparePaneTimeText(positionProvider)
        }
        Box(modifier = Modifier.fillMaxWidth().aspectRatio(paneAspectRatio).clip(RoundedCornerShape(10.dp)).background(Color.Black)) {
            if (!unavailable) {
                AndroidView(
                    factory = { ctx ->
                        (LayoutInflater.from(ctx).inflate(R.layout.view_form_check_player, null, false) as PlayerView).apply {
                            player = exoPlayer
                            onPlayerViewChanged(this)
                        }
                    },
                    update = { view ->
                        if (view.player !== exoPlayer) view.player = exoPlayer
                        onPlayerViewChanged(view)
                    },
                    onRelease = { view ->
                        view.player = null
                        onPlayerViewChanged(null)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Surface(color = Color.Black.copy(alpha = 0.65f), modifier = Modifier.align(Alignment.BottomCenter)) {
                    Text("骨格のみ", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
            if (showSkeleton || showTrail) {
                CompareSkeletonOverlaySlot(
                    frames = frames,
                    positionProvider = positionProvider,
                    baselineNoseY = baselineNoseY,
                    videoAspectRatio = videoAspectRatio,
                    mode = mode,
                    showSkeleton = showSkeleton,
                    showTrail = showTrail,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        if (showManualStep) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(onClick = onStepMinus, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp), modifier = Modifier.weight(1f).height(30.dp)) {
                    Text("-1", fontSize = 11.sp, maxLines = 1)
                }
                OutlinedButton(onClick = onStepPlus, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp), modifier = Modifier.weight(1f).height(30.dp)) {
                    Text("+1", fontSize = 11.sp, maxLines = 1)
                }
            }
        }
    }
}

private fun computeAspectRatio(videoSize: VideoSize): Float? =
    if (videoSize.width > 0 && videoSize.height > 0) {
        (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
    } else null

private fun preparePlayerSafely(player: ExoPlayer, videoUri: String, startMs: Long, onError: () -> Unit) {
    if (!FormCheckVideoStorage.isVideoUriAvailable(videoUri)) {
        player.stop()
        player.clearMediaItems()
        onError()
        return
    }
    runCatching {
        player.setMediaItem(MediaItem.fromUri(Uri.parse(videoUri)))
        player.prepare()
        if (startMs > 0L) player.seekTo(startMs)
        player.playWhenReady = false
    }.onFailure { onError() }
}

private fun seekPlayerSafely(player: ExoPlayer, targetMs: Long, minMs: Long, maxMs: Long, available: Boolean): Long {
    val clamped = targetMs.coerceIn(minMs, maxMs.coerceAtLeast(minMs))
    if (available) { player.pause(); player.seekTo(clamped) }
    return clamped
}

private fun shouldStopSyncedPlayback(
    syncLocked: Boolean,
    leftUnavailable: Boolean,
    leftPosMs: Long,
    leftEndMs: Long,
    hasRight: Boolean,
    rightUnavailable: Boolean,
    rightPosMs: Long,
    rightEndMs: Long
): Boolean {
    if (!syncLocked) return false
    val leftEnded = !leftUnavailable && leftPosMs >= leftEndMs
    val rightEnded = hasRight && !rightUnavailable && rightPosMs >= rightEndMs
    return leftEnded || rightEnded
}

private fun resolveRightPaneLabel(rightRecord: FormCheckRecord?, isCustomRight: Boolean): String = when {
    rightRecord == null -> "比較動画"
    isCustomRight -> "別動画"
    else -> "前回 (${formatPracticeSessionDate(rightRecord.measuredAt).ifEmpty { "比較" }})"
}

private fun trailOrEmpty(record: FormCheckRecord?, posMs: Long, showTrail: Boolean): List<TrailSample> =
    if (showTrail && record != null) FormCheckTrailLogic.buildWristTrailPoints(record.frames, posMs) else emptyList()

private fun startClipIfAvailable(
    player: ExoPlayer,
    currentPosMs: Long,
    startMs: Long,
    endMs: Long,
    available: Boolean
): Long {
    if (!available) return currentPosMs
    val target = if (currentPosMs >= endMs || currentPosMs < startMs) {
        player.seekTo(startMs)
        startMs
    } else currentPosMs
    player.play()
    return target
}

@Composable
private fun CompareSyncSliderRow(
    posMs: Long,
    startMs: Long,
    endMs: Long,
    onSeek: (Long) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(26.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(formatMs(posMs), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        Slider(
            value = posMs.toFloat().coerceIn(startMs.toFloat(), endMs.toFloat()),
            onValueChange = { onSeek(it.toLong()) },
            valueRange = startMs.toFloat()..endMs.toFloat(),
            modifier = Modifier.weight(1f)
        )
        Text(formatMs(endMs), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
    }
}

private fun nearestPoseFrame(frames: List<PoseFrame>, targetMs: Long): PoseFrame? =
    frames.minByOrNull { kotlin.math.abs(it.timeMs - targetMs) }

@OptIn(UnstableApi::class)
@Composable
private fun FormCheckCompareLifecycleEffect(
    leftPlayer: ExoPlayer,
    rightPlayer: ExoPlayer,
    leftPlayerView: PlayerView?,
    rightPlayerView: PlayerView?,
    leftUnavailable: Boolean,
    rightUnavailable: Boolean,
    hasRight: Boolean,
    leftPosProvider: () -> Long,
    rightPosProvider: () -> Long,
    onPaused: () -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestLeftView by rememberUpdatedState(leftPlayerView)
    val latestRightView by rememberUpdatedState(rightPlayerView)
    val latestLeftUnavailable by rememberUpdatedState(leftUnavailable)
    val latestRightUnavailable by rememberUpdatedState(rightUnavailable)
    val latestHasRight by rememberUpdatedState(hasRight)
    val latestLeftPosProvider by rememberUpdatedState(leftPosProvider)
    val latestRightPosProvider by rememberUpdatedState(rightPosProvider)
    val latestOnPaused by rememberUpdatedState(onPaused)

    DisposableEffect(lifecycleOwner, leftPlayer, rightPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    leftPlayer.pause()
                    rightPlayer.pause()
                    latestOnPaused()
                    latestLeftView?.onPause()
                    latestRightView?.onPause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    latestLeftView?.onResume()
                    latestRightView?.onResume()
                    resumePlayerFrame(leftPlayer, !latestLeftUnavailable, latestLeftPosProvider())
                    resumePlayerFrame(rightPlayer, latestHasRight && !latestRightUnavailable, latestRightPosProvider())
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}

private fun resumePlayerFrame(player: ExoPlayer, shouldRestore: Boolean, positionMs: Long) {
    if (!shouldRestore || player.mediaItemCount <= 0) return
    if (player.playbackState == Media3Player.STATE_IDLE) {
        player.prepare()
    }
    player.seekTo(positionMs.coerceAtLeast(0L))
}

private fun tryWrapCompareLoop(
    leftPlayer: ExoPlayer,
    rightPlayer: ExoPlayer,
    leftPosMs: Long,
    leftEndMs: Long,
    rightEndMs: Long,
    offsetMs: Long,
    syncLocked: Boolean,
    hasRight: Boolean,
    leftUnavailable: Boolean,
    rightUnavailable: Boolean,
    loopEnabled: Boolean,
    loopRange: FormCheckLoopRange?
): Pair<Long, Long>? {
    if (!loopEnabled || loopRange == null || leftPosMs < loopRange.endMs) return null
    return seekCompareToTarget(
        leftPlayer, rightPlayer, loopRange.startMs, leftEndMs, rightEndMs,
        offsetMs, syncLocked, hasRight, leftUnavailable, rightUnavailable
    )
}

private fun seekCompareLoopStartIfNeeded(
    leftPlayer: ExoPlayer,
    rightPlayer: ExoPlayer,
    leftPosMs: Long,
    rightPosMs: Long,
    leftEndMs: Long,
    rightEndMs: Long,
    offsetMs: Long,
    syncLocked: Boolean,
    hasRight: Boolean,
    leftUnavailable: Boolean,
    rightUnavailable: Boolean,
    loopEnabled: Boolean,
    loopRange: FormCheckLoopRange?
): Pair<Long, Long> {
    if (!loopEnabled || loopRange == null || leftPosMs in loopRange.startMs..(loopRange.endMs - 80L)) {
        return leftPosMs to rightPosMs
    }
    return seekCompareToTarget(
        leftPlayer, rightPlayer, loopRange.startMs, leftEndMs, rightEndMs,
        offsetMs, syncLocked, hasRight, leftUnavailable, rightUnavailable
    )
}

private fun seekCompareToTarget(
    leftPlayer: ExoPlayer,
    rightPlayer: ExoPlayer,
    targetLeftMs: Long,
    leftEndMs: Long,
    rightEndMs: Long,
    offsetMs: Long,
    syncLocked: Boolean,
    hasRight: Boolean,
    leftUnavailable: Boolean,
    rightUnavailable: Boolean
): Pair<Long, Long> {
    return if (syncLocked && hasRight) {
        val (nextL, nextR) = FormCheckCompareLogic.computeSyncedPositions(targetLeftMs, offsetMs, leftEndMs, rightEndMs)
        if (!leftUnavailable) leftPlayer.seekTo(nextL)
        if (!rightUnavailable) rightPlayer.seekTo(nextR)
        nextL to nextR
    } else {
        if (!leftUnavailable) leftPlayer.seekTo(targetLeftMs)
        targetLeftMs to rightPlayer.currentPosition.coerceAtLeast(0L)
    }
}

private fun nextCompareLoopToggle(
    leftRecord: FormCheckRecord,
    leftEndMs: Long,
    currentEnabled: Boolean,
    currentRange: FormCheckLoopRange?,
    currentCustom: Boolean
): Triple<Boolean, FormCheckLoopRange?, Boolean> {
    val nextEnabled = !currentEnabled
    return if (nextEnabled && currentRange == null) {
        Triple(true, FormCheckCompareLogic.resolveDefaultLoopRange(leftRecord.diagnosis, leftEndMs), false)
    } else {
        Triple(nextEnabled, currentRange, currentCustom)
    }
}

private fun nextCompareLoopEdge(
    leftRecord: FormCheckRecord,
    leftEndMs: Long,
    currentRange: FormCheckLoopRange?,
    leftPosMs: Long,
    isStart: Boolean
): FormCheckLoopRange {
    val base = currentRange ?: FormCheckCompareLogic.resolveDefaultLoopRange(leftRecord.diagnosis, leftEndMs)
    return if (isStart) {
        FormCheckCompareLogic.updateLoopStart(base, leftPosMs, leftEndMs)
    } else {
        FormCheckCompareLogic.updateLoopEnd(base, leftPosMs, leftEndMs)
    }
}

private fun autoAlignComparePair(
    leftRecord: FormCheckRecord,
    rightRecord: FormCheckRecord?,
    leftPlayer: ExoPlayer,
    rightPlayer: ExoPlayer,
    leftStartMs: Long,
    leftEndMs: Long,
    rightStartMs: Long,
    rightEndMs: Long,
    leftAvailable: Boolean,
    rightAvailable: Boolean
): Triple<Long, Long, Long>? {
    val targetRight = rightRecord ?: return null
    val leftKeyMs = FormCheckCompareLogic.resolveAutoAlignKeyFrameMs(leftRecord.diagnosis)
    val rightKeyMs = FormCheckCompareLogic.resolveAutoAlignKeyFrameMs(targetRight.diagnosis)
    val nextL = seekPlayerSafely(leftPlayer, leftKeyMs, leftStartMs, leftEndMs, leftAvailable)
    val nextR = seekPlayerSafely(rightPlayer, rightKeyMs, rightStartMs, rightEndMs, rightAvailable)
    val offset = FormCheckCompareLogic.computeSyncOffsetMs(leftKeyMs, rightKeyMs)
    return Triple(nextL, nextR, offset)
}

@Composable
private fun CompareSyncSliderWithLoopHighlight(
    visible: Boolean,
    leftPosProvider: () -> Long,
    leftStartMs: Long,
    leftEndMs: Long,
    loopEnabled: Boolean,
    loopRange: FormCheckLoopRange,
    onSeekSynced: (Long) -> Unit
) {
    if (!visible) return
    CompareSyncSliderRow(leftPosProvider(), leftStartMs, leftEndMs, onSeekSynced)
    if (loopEnabled) {
        FormCheckLoopHighlightBar(
            clipStartMs = leftStartMs,
            clipEndMs = leftEndMs,
            loopRange = loopRange
        )
    }
}

@Composable
private fun ComparePaneTimeText(positionProvider: () -> Long) {
    Text(
        text = formatMs(positionProvider()),
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun CompareSkeletonOverlaySlot(
    frames: List<PoseFrame>,
    positionProvider: () -> Long,
    baselineNoseY: Float?,
    videoAspectRatio: Float?,
    mode: FormCheckMode,
    showSkeleton: Boolean,
    showTrail: Boolean,
    modifier: Modifier = Modifier
) {
    val posMs = positionProvider()
    val activeFrame = if (showSkeleton) nearestPoseFrame(frames, posMs) else null
    val trailPoints = if (showTrail) FormCheckTrailLogic.buildWristTrailPoints(frames, posMs) else emptyList()
    SkeletonOverlayCanvas(
        frame = activeFrame,
        baselineNoseY = if (showSkeleton) baselineNoseY else null,
        videoAspectRatio = videoAspectRatio,
        mode = mode,
        trailPoints = trailPoints,
        modifier = modifier
    )
}

@Composable
private fun FormCheckCompareIdlePauseEffect(
    isPlaying: Boolean,
    activityNonce: Long,
    onTimeout: () -> Unit
) {
    val latestOnTimeout by rememberUpdatedState(onTimeout)
    LaunchedEffect(isPlaying, activityNonce) {
        if (!isPlaying) return@LaunchedEffect
        delay(FORM_CHECK_IDLE_PAUSE_MS)
        latestOnTimeout()
    }
}

private fun toggleComparePlayback(
    isPlaying: Boolean,
    leftPlayer: ExoPlayer,
    rightPlayer: ExoPlayer,
    leftPosMs: Long,
    rightPosMs: Long,
    leftStartMs: Long,
    leftEndMs: Long,
    rightStartMs: Long,
    rightEndMs: Long,
    offsetMs: Long,
    syncLocked: Boolean,
    hasRight: Boolean,
    leftUnavailable: Boolean,
    rightUnavailable: Boolean,
    loopEnabled: Boolean,
    loopRange: FormCheckLoopRange?
): Triple<Long, Long, Boolean> {
    if (isPlaying) {
        leftPlayer.pause()
        rightPlayer.pause()
        return Triple(leftPosMs, rightPosMs, false)
    }
    val sought = seekCompareLoopStartIfNeeded(
        leftPlayer, rightPlayer, leftPosMs, rightPosMs, leftEndMs, rightEndMs,
        offsetMs, syncLocked, hasRight, leftUnavailable, rightUnavailable, loopEnabled, loopRange
    )
    val nextL = startClipIfAvailable(leftPlayer, sought.first, leftStartMs, leftEndMs, !leftUnavailable)
    val nextR = startClipIfAvailable(rightPlayer, sought.second, rightStartMs, rightEndMs, hasRight && !rightUnavailable)
    val nowPlaying = !leftUnavailable || (hasRight && !rightUnavailable)
    return Triple(nextL, nextR, nowPlaying)
}





