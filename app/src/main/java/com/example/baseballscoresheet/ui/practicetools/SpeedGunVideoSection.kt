package com.example.baseballscoresheet.ui.practicetools

import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.baseballscoresheet.R
import com.example.baseballscoresheet.data.FormCheckAnalyzer
import com.example.baseballscoresheet.data.FormCheckCompareLogic
import com.example.baseballscoresheet.data.FormCheckMode
import com.example.baseballscoresheet.data.SpeedGunVideoLogic
import com.example.baseballscoresheet.data.VideoPitchSpeedResult
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppToast
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.safeLaunch
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val ReleaseMarkerColor = Color(0xFFFBC02D)
private val CatchMarkerColor = Color(0xFF29B6F6)
private val VideoPlaybackSpeeds = listOf(0.25f, 0.5f, 1.0f)

@OptIn(UnstableApi::class)
@Composable
internal fun SpeedGunVideoSection(
    distanceMeters: Double,
    isDistanceValid: Boolean,
    onAddSpeedToSession: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var videoUriString by rememberSaveable { mutableStateOf<String?>(null) }
    val videoUri = remember(videoUriString) { videoUriString?.let { runCatching { Uri.parse(it) }.getOrNull() } }
    var durationMs by remember { mutableLongStateOf(0L) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var releaseMs by rememberSaveable { mutableStateOf<Long?>(null) }
    var catchMs by rememberSaveable { mutableStateOf<Long?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var playbackSpeed by rememberSaveable { mutableFloatStateOf(1.0f) }
    var videoUnavailable by remember { mutableStateOf(false) }
    var hasPoseModel by remember { mutableStateOf(false) }
    var isAnalyzingPose by remember { mutableStateOf(false) }
    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }

    LaunchedEffect(Unit) {
        hasPoseModel = FormCheckPoseExtractor.hasModelAsset(context)
    }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                    videoUnavailable = false
                } else if (playbackState == Player.STATE_ENDED) {
                    isPlaying = false
                }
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

    val latestPositionMs by rememberUpdatedState(positionMs)
    val latestVideoUri by rememberUpdatedState(videoUri)
    val latestUnavailable by rememberUpdatedState(videoUnavailable)
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    exoPlayer.pause()
                    isPlaying = false
                    playerViewRef?.onPause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    playerViewRef?.onResume()
                    if (latestVideoUri != null && !latestUnavailable && exoPlayer.playbackState == Player.STATE_IDLE) {
                        exoPlayer.prepare()
                        exoPlayer.seekTo(latestPositionMs)
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(playbackSpeed) {
        exoPlayer.setPlaybackSpeed(playbackSpeed)
    }

    LaunchedEffect(videoUri) {
        val uri = videoUri
        videoUnavailable = false
        isPlaying = false
        positionMs = 0L
        durationMs = 0L
        if (uri == null) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            return@LaunchedEffect
        }
        val ok = runCatching {
            exoPlayer.setMediaItem(MediaItem.fromUri(uri))
            exoPlayer.prepare()
            exoPlayer.pause()
            exoPlayer.seekTo(0L)
        }.isSuccess
        if (!ok) {
            videoUnavailable = true
        }
    }

    LaunchedEffect(isPlaying, exoPlayer) {
        if (!isPlaying) return@LaunchedEffect
        while (isPlaying) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            delay(SpeedGunVideoLogic.DEFAULT_FRAME_STEP_MS)
        }
    }

    val pickVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        releaseMs = null
        catchMs = null
        videoUriString = uri.toString()
    }

    val seekToMs: (Long) -> Unit = { targetMs ->
        val safeDur = durationMs.coerceAtLeast(1L)
        val clamped = targetMs.coerceIn(0L, safeDur)
        positionMs = clamped
        if (!videoUnavailable && videoUri != null) {
            exoPlayer.pause()
            exoPlayer.seekTo(clamped)
        }
    }

    val videoResult = remember(distanceMeters, releaseMs, catchMs) {
        SpeedGunVideoLogic.calculateVideoPitchSpeed(
            distanceMeters = distanceMeters,
            releaseMs = releaseMs,
            catchMs = catchMs
        )
    }

    val scrollState = rememberScrollState()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
        if (videoUri == null) {
            SpeedGunVideoEmptyCard(
                onPickVideo = { pickVideoLauncher.safeLaunch(arrayOf("video/*"), context) }
            )
        } else {
            SpeedGunVideoPlayerCard(
                exoPlayer = exoPlayer,
                positionMs = positionMs,
                videoUnavailable = videoUnavailable,
                onPlayerViewChanged = { playerViewRef = it },
                onChangeVideo = { pickVideoLauncher.safeLaunch(arrayOf("video/*"), context) }
            )

            SpeedGunVideoSeekBar(
                positionMs = positionMs,
                durationMs = durationMs,
                releaseMs = releaseMs,
                catchMs = catchMs,
                onSeek = seekToMs
            )

            SpeedGunVideoMarkerButtons(
                releaseMs = releaseMs,
                catchMs = catchMs,
                onMarkRelease = {
                    val current = positionMs
                    releaseMs = current
                    if (catchMs == null) {
                        val hintMs = SpeedGunVideoLogic.estimateCatchHintMs(current, durationMs)
                        seekToMs(hintMs)
                    }
                },
                onMarkCatch = {
                    catchMs = positionMs
                }
            )

            SpeedGunVideoTransportRow(
                isPlaying = isPlaying,
                playbackSpeed = playbackSpeed,
                onStepBackward = { seekToMs(positionMs - SpeedGunVideoLogic.DEFAULT_FRAME_STEP_MS) },
                onTogglePlay = {
                    if (videoUnavailable) return@SpeedGunVideoTransportRow
                    if (exoPlayer.isPlaying) {
                        exoPlayer.pause()
                        isPlaying = false
                    } else {
                        if (exoPlayer.playbackState == Player.STATE_ENDED) {
                            exoPlayer.seekTo(0L)
                        }
                        exoPlayer.play()
                        isPlaying = true
                    }
                },
                onStepForward = { seekToMs(positionMs + SpeedGunVideoLogic.DEFAULT_FRAME_STEP_MS) },
                onCycleSpeed = {
                    val idx = VideoPlaybackSpeeds.indexOfFirst { it == playbackSpeed }
                    playbackSpeed = VideoPlaybackSpeeds[(idx + 1) % VideoPlaybackSpeeds.size]
                }
            )

            if (hasPoseModel) {
                OutlinedButton(
                    onClick = {
                        val targetUri = videoUri
                        isAnalyzingPose = true
                        scope.launch {
                            try {
                                val res = FormCheckPoseExtractor.extract(
                                    context = context,
                                    videoUri = targetUri,
                                    mode = FormCheckMode.PITCHING,
                                    onProgress = { _, _ -> }
                                )
                                when (res) {
                                    is FormCheckPoseExtractor.ExtractionResult.Success -> {
                                        val diagnosis = FormCheckAnalyzer.analyze(FormCheckMode.PITCHING, res.frames)
                                        val anchorMs = FormCheckCompareLogic.resolveAutoAlignKeyFrameMs(diagnosis)
                                        seekToMs(anchorMs)
                                        AppToast.show("リリース付近へ移動しました（${formatSecondsShort(anchorMs)}）")
                                    }
                                    is FormCheckPoseExtractor.ExtractionResult.ModelMissing -> {
                                        hasPoseModel = false
                                        AppToast.show("骨格モデルが見つかりませんでした")
                                    }
                                    is FormCheckPoseExtractor.ExtractionResult.Error -> {
                                        AppToast.show(res.message)
                                    }
                                }
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                                android.util.Log.w("SpeedGunVideoSection", "Pose assist failed", e)
                                AppToast.show("自動移動に失敗しました。手動で合わせてください")
                            } finally {
                                isAnalyzingPose = false
                            }
                        }
                    },
                    enabled = !isAnalyzingPose && !videoUnavailable,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.align(Alignment.End).heightIn(min = 34.dp)
                ) {
                    if (isAnalyzingPose) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp).padding(end = 6.dp)
                        )
                        Text("探索中…", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    } else {
                        Text("リリース付近へ", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
        }

        SpeedGunVideoResultCard(
            result = videoResult,
            isDistanceValid = isDistanceValid,
            releaseMs = releaseMs,
            catchMs = catchMs,
            onAddToHistory = { speedKmh ->
                onAddSpeedToSession(speedKmh)
            }
        )
    }
}

@Composable
private fun SpeedGunVideoEmptyCard(onPickVideo: () -> Unit) {
    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Text(
                text = "投球動画の2コマから球速を算出",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = "横撮り・投手側（斜め後ろ）のどちらの角度でも同じ時間差計算で使えます",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onPickVideo,
                modifier = Modifier.heightIn(min = 42.dp)
            ) {
                Text("動画を選択", maxLines = 1)
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun SpeedGunVideoPlayerCard(
    exoPlayer: ExoPlayer,
    positionMs: Long,
    videoUnavailable: Boolean,
    onPlayerViewChanged: (PlayerView?) -> Unit,
    onChangeVideo: () -> Unit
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
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "動画を読み込めませんでした",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(6.dp),
            color = Color.Black.copy(alpha = 0.65f),
            modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
        ) {
            Text(
                text = "30fps · ${formatSecondsShort(positionMs)}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        Surface(
            onClick = onChangeVideo,
            shape = RoundedCornerShape(8.dp),
            color = Color.Black.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
        ) {
            Text(
                text = "動画を変更",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun SpeedGunVideoSeekBar(
    positionMs: Long,
    durationMs: Long,
    releaseMs: Long?,
    catchMs: Long?,
    onSeek: (Long) -> Unit
) {
    val safeDur = durationMs.coerceAtLeast(1L).toFloat()
    val clampedPos = positionMs.toFloat().coerceIn(0f, safeDur)
    Column(modifier = Modifier.fillMaxWidth()) {
        Slider(
            value = clampedPos,
            onValueChange = { onSeek(it.toLong()) },
            valueRange = 0f..safeDur,
            enabled = durationMs > 0L,
            modifier = Modifier.fillMaxWidth().height(28.dp)
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            val w = size.width
            val h = size.height
            if (durationMs > 0L) {
                val durF = durationMs.toFloat()
                if (releaseMs != null && catchMs != null && catchMs > releaseMs) {
                    val startX = (releaseMs.toFloat() / durF).coerceIn(0f, 1f) * w
                    val endX = (catchMs.toFloat() / durF).coerceIn(0f, 1f) * w
                    drawRect(
                        color = CatchMarkerColor.copy(alpha = 0.45f),
                        topLeft = Offset(startX, 0f),
                        size = Size((endX - startX).coerceAtLeast(2f), h)
                    )
                }
                if (releaseMs != null) {
                    val rx = (releaseMs.toFloat() / durF).coerceIn(0f, 1f) * w
                    drawRect(
                        color = ReleaseMarkerColor,
                        topLeft = Offset((rx - 3f).coerceAtLeast(0f), 0f),
                        size = Size(6f, h)
                    )
                }
                if (catchMs != null) {
                    val cx = (catchMs.toFloat() / durF).coerceIn(0f, 1f) * w
                    drawRect(
                        color = CatchMarkerColor,
                        topLeft = Offset((cx - 3f).coerceAtLeast(0f), 0f),
                        size = Size(6f, h)
                    )
                }
            }
        }
    }
}

@Composable
private fun SpeedGunVideoMarkerButtons(
    releaseMs: Long?,
    catchMs: Long?,
    onMarkRelease: () -> Unit,
    onMarkCatch: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
        MarkerButton(
            label = "ここがリリース",
            timeText = releaseMs?.let(::formatSecondsShort) ?: "未設定",
            dotColor = ReleaseMarkerColor,
            onClick = onMarkRelease,
            modifier = Modifier.weight(1f)
        )
        MarkerButton(
            label = "ここが捕球",
            timeText = catchMs?.let(::formatSecondsShort) ?: "未設定",
            dotColor = CatchMarkerColor,
            onClick = onMarkCatch,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun MarkerButton(
    label: String,
    timeText: String,
    dotColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = timeText,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun SpeedGunVideoTransportRow(
    isPlaying: Boolean,
    playbackSpeed: Float,
    onStepBackward: () -> Unit,
    onTogglePlay: () -> Unit,
    onStepForward: () -> Unit,
    onCycleSpeed: () -> Unit
) {
    val speedLabel = String.format(Locale.US, "%.2gx", playbackSpeed)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(
            onClick = onStepBackward,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
            modifier = Modifier.weight(0.75f).height(38.dp)
        ) {
            Text("-1", fontSize = 12.sp, fontFamily = FontFamily.Monospace, maxLines = 1, softWrap = false)
        }
        Button(
            onClick = onTogglePlay,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            modifier = Modifier.weight(1.35f).height(38.dp)
        ) {
            Text(
                text = if (isPlaying) "⏸ 停止" else "▶ 再生",
                fontSize = 12.sp,
                maxLines = 1,
                softWrap = false
            )
        }
        OutlinedButton(
            onClick = onStepForward,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
            modifier = Modifier.weight(0.75f).height(38.dp)
        ) {
            Text("+1", fontSize = 12.sp, fontFamily = FontFamily.Monospace, maxLines = 1, softWrap = false)
        }
        OutlinedButton(
            onClick = onCycleSpeed,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
            modifier = Modifier.weight(0.95f).height(38.dp)
        ) {
            Text(speedLabel, fontSize = 12.sp, fontFamily = FontFamily.Monospace, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun SpeedGunVideoResultCard(
    result: VideoPitchSpeedResult?,
    isDistanceValid: Boolean,
    releaseMs: Long?,
    catchMs: Long?,
    onAddToHistory: (Double) -> Unit
) {
    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = result?.let { String.format(Locale.US, "%.1f km/h", it.speedKmh) } ?: "--.- km/h",
                    style = MaterialTheme.typography.headlineSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = if (result != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                val detailText = when {
                    result != null -> {
                        val elapsedSec = result.elapsedMs / 1000.0
                        val slow = result.slowBoundKmh?.let { String.format(Locale.US, "%.1f", it) } ?: "--.-"
                        val fast = result.fastBoundKmh?.let { String.format(Locale.US, "%.1f", it) } ?: "--.-"
                        String.format(Locale.US, "%.2f秒 · ±1コマ %s〜%s km/h", elapsedSec, slow, fast)
                    }
                    !isDistanceValid -> "距離を正しく設定してください"
                    releaseMs == null || catchMs == null -> "リリースと捕球の2コマを指定"
                    catchMs <= releaseMs -> "捕球はリリースより後のコマを選択"
                    else -> "25〜170 km/hの範囲外のため計算不可"
                }
                Text(
                    text = detailText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = { result?.let { onAddToHistory(it.speedKmh) } },
                enabled = result != null,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.height(38.dp)
            ) {
                Text("履歴に追加", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
            }
        }
    }
}

private fun formatSecondsShort(ms: Long): String =
    String.format(Locale.US, "%.2fs", (ms.coerceAtLeast(0L)) / 1000.0)
