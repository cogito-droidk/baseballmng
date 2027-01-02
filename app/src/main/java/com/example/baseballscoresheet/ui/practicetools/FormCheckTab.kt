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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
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
import com.example.baseballscoresheet.data.FormCheckLandmarks
import com.example.baseballscoresheet.data.FormCheckLoopRange
import com.example.baseballscoresheet.data.FormCheckMode
import com.example.baseballscoresheet.data.FormCheckRecord
import com.example.baseballscoresheet.data.FormCheckTrailLogic
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PoseFrame
import com.example.baseballscoresheet.data.TrailSample
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppToast
import com.example.baseballscoresheet.ui.components.DeleteConfirmContent
import com.example.baseballscoresheet.ui.components.DeleteConfirmDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val FORM_CHECK_FRAME_STEP_MS = 33L
internal const val FORM_CHECK_IDLE_PAUSE_MS = 60_000L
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

/** 診断項目タップ等で外部から左右同時シークを指示するトリガー。 */
internal data class CompareSeekRequest(
    val leftMs: Long,
    val rightMs: Long,
    val nonce: Long
)

@OptIn(UnstableApi::class)
@Composable
internal fun FormCheckTab(
    players: List<Player>,
    selectedPlayerId: Long?,
    onSelectPlayer: (Long?) -> Unit,
    records: List<FormCheckRecord>,
    onSaveRecord: suspend (FormCheckRecord) -> Boolean,
    onDeleteRecord: suspend (Long) -> Boolean = { false },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var selectedModeIndex by rememberSaveable { mutableIntStateOf(0) }
    val selectedMode = FormCheckMode.entries[selectedModeIndex.coerceIn(0, FormCheckMode.entries.lastIndex)]

    var showSkeleton by rememberSaveable { mutableStateOf(true) }
    var showTrail by rememberSaveable { mutableStateOf(true) }
    var speedIndex by rememberSaveable { mutableIntStateOf(0) }
    val playbackSpeed = PLAYBACK_SPEEDS[speedIndex.coerceIn(0, PLAYBACK_SPEEDS.lastIndex)]
    var compareMode by rememberSaveable { mutableStateOf(false) }

    var currentRecordsByMode by remember { mutableStateOf<Map<FormCheckMode, FormCheckRecord>>(emptyMap()) }
    var customCompareRecord by remember { mutableStateOf<FormCheckRecord?>(null) }
    var selectedHistoryId by remember { mutableStateOf<Long?>(null) }
    var deleteTarget by remember { mutableStateOf<FormCheckRecord?>(null) }
    var compareSeekRequest by remember { mutableStateOf<CompareSeekRequest?>(null) }

    var isExtracting by remember { mutableStateOf(false) }
    var extractProgress by remember { mutableFloatStateOf(0f) }
    var extractStageLabel by remember { mutableStateOf("骨格データを解析中…") }
    var isExtractingCompare by remember { mutableStateOf(false) }
    var compareExtractProgress by remember { mutableFloatStateOf(0f) }
    var extractJob by remember { mutableStateOf<Job?>(null) }
    var compareExtractJob by remember { mutableStateOf<Job?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var extractErrorMessage by remember { mutableStateOf<String?>(null) }
    var modelMissing by remember { mutableStateOf(false) }
    var videoUnavailable by remember { mutableStateOf(false) }
    var videoAspectRatio by remember { mutableStateOf<Float?>(null) }

    var positionMs by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    var selectedItemKey by remember { mutableStateOf<String?>(null) }
    var loopEnabled by remember { mutableStateOf(false) }
    var loopRange by remember { mutableStateOf<FormCheckLoopRange?>(null) }
    var isCustomLoop by remember { mutableStateOf(false) }

    LaunchedEffect(selectedPlayerId) {
        currentRecordsByMode = emptyMap(); customCompareRecord = null
        selectedHistoryId = null; compareMode = false; extractErrorMessage = null
    }

    val historyForSelection = remember(records, selectedPlayerId, selectedMode) {
        records.filter { it.playerId == selectedPlayerId && it.mode == selectedMode }
            .sortedByDescending { it.measuredAt }
    }
    val unsavedCurrent = currentRecordsByMode[selectedMode]
    val leftRecord: FormCheckRecord? = unsavedCurrent ?: historyForSelection.firstOrNull()
    val compareCandidates = remember(historyForSelection, leftRecord?.id) {
        historyForSelection.filter { it.id != leftRecord?.id }
    }
    val selectedHistory = remember(compareCandidates, selectedHistoryId) {
        compareCandidates.firstOrNull { it.id == selectedHistoryId } ?: compareCandidates.firstOrNull()
    }
    val rightCompareRecord: FormCheckRecord? = customCompareRecord ?: selectedHistory
    val activeCompareMode = compareMode && leftRecord != null
    val displayedRecord: FormCheckRecord? = if (!activeCompareMode && selectedHistoryId != null) {
        historyForSelection.firstOrNull { it.id == selectedHistoryId } ?: leftRecord
    } else leftRecord

    LaunchedEffect(displayedRecord?.id) {
        loopEnabled = false; loopRange = null; isCustomLoop = false
    }
    LaunchedEffect(Unit) { modelMissing = !FormCheckPoseExtractor.hasModelAsset(context) }

    val latestLoopEnabled by rememberUpdatedState(loopEnabled)
    val latestLoopRange by rememberUpdatedState(loopRange)
    val singlePlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply { repeatMode = Media3Player.REPEAT_MODE_OFF }
    }
    DisposableEffect(singlePlayer) {
        val listener = object : Media3Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                videoAspectRatio = computeVideoAspectRatio(videoSize)
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                handleSinglePlaybackEnded(singlePlayer, playbackState, latestLoopEnabled, latestLoopRange)?.let {
                    positionMs = it
                }
            }
            override fun onPlayerError(error: PlaybackException) { videoUnavailable = true; isPlaying = false }
        }
        singlePlayer.addListener(listener)
        onDispose { singlePlayer.removeListener(listener); singlePlayer.release() }
    }

    var singlePlayerView by remember { mutableStateOf<PlayerView?>(null) }
    var playbackActivityNonce by remember { mutableLongStateOf(0L) }
    FormCheckSinglePlayerLifecycleEffect(
        player = singlePlayer, playerView = singlePlayerView, activeCompareMode = activeCompareMode,
        videoUnavailable = videoUnavailable, positionProvider = { positionMs }, onPaused = { isPlaying = false }
    )

    LaunchedEffect(playbackSpeed) { singlePlayer.setPlaybackSpeed(playbackSpeed) }
    LaunchedEffect(activeCompareMode) {
        if (activeCompareMode) {
            singlePlayer.pause(); singlePlayer.stop(); singlePlayer.clearMediaItems(); isPlaying = false
        }
    }
    LaunchedEffect(displayedRecord?.videoUri, displayedRecord?.id, activeCompareMode) {
        if (activeCompareMode) return@LaunchedEffect
        val rec = displayedRecord
        videoUnavailable = false; videoAspectRatio = null
        val startMs = rec?.let { FormCheckTrailLogic.effectiveClipStartMs(it) } ?: 0L
        positionMs = startMs
        selectedItemKey = rec?.diagnosis?.focusItem?.key
        if (!loadSinglePlayerMedia(singlePlayer, rec, startMs)) videoUnavailable = true
    }
    FormCheckSinglePlaybackPoller(
        player = singlePlayer, record = displayedRecord, isPlaying = isPlaying,
        videoUnavailable = videoUnavailable, activeCompareMode = activeCompareMode,
        loopEnabled = loopEnabled, loopRange = loopRange, activityNonce = playbackActivityNonce,
        onPositionChanged = { positionMs = it }, onStopped = { isPlaying = false }
    )

    val pickVideoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        selectedHistoryId = null; isExtracting = true; extractProgress = 0f
        extractStageLabel = "準備中…"; extractErrorMessage = null; videoUnavailable = false
        val targetMode = selectedMode; val targetPlayerId = selectedPlayerId
        extractJob = launchCancellableExtraction(
            scope = coroutineScope, previousJob = extractJob,
            context = context, uri = uri, mode = targetMode, playerId = targetPlayerId,
            onProgress = { progress, stage -> extractProgress = progress; extractStageLabel = stage },
            onModelMissing = { modelMissing = true; AppToast.show("モデルファイルが見つかりません") },
            onError = { extractErrorMessage = it; AppToast.show(it) },
            onSuccess = { rec ->
                modelMissing = false; extractErrorMessage = null
                currentRecordsByMode = currentRecordsByMode + (targetMode to rec)
                selectedItemKey = rec.diagnosis.focusItem.key
                AppToast.show("解析が完了しました（${rec.frames.size}フレーム）")
            },
            onFinished = { job -> if (extractJob === job) { isExtracting = false; extractJob = null } }
        )
    }

    val pickCompareVideoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        isExtractingCompare = true; compareExtractProgress = 0f; extractStageLabel = "比較動画を解析中…"; extractErrorMessage = null
        val targetMode = selectedMode
        compareExtractJob = launchCancellableExtraction(
            scope = coroutineScope, previousJob = compareExtractJob,
            context = context, uri = uri, mode = targetMode, playerId = null,
            onProgress = { progress, stage -> compareExtractProgress = progress; extractStageLabel = stage },
            onModelMissing = { modelMissing = true; AppToast.show("モデルファイルが見つかりません") },
            onError = { extractErrorMessage = it; AppToast.show(it) },
            onSuccess = { rec ->
                modelMissing = false; extractErrorMessage = null
                customCompareRecord = rec; compareMode = true
                AppToast.show("比較動画を読み込みました（${rec.frames.size}フレーム）")
            },
            onFinished = { job -> if (compareExtractJob === job) { isExtractingCompare = false; compareExtractJob = null } }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            extractJob?.cancel()
            compareExtractJob?.cancel()
        }
    }

    fun seekSingle(targetMs: Long) {
        val rec = displayedRecord ?: return
        val startMs = FormCheckTrailLogic.effectiveClipStartMs(rec)
        val endMs = FormCheckTrailLogic.effectiveClipEndMs(rec)
        val clamped = targetMs.coerceIn(startMs, endMs)
        positionMs = clamped
        playbackActivityNonce = System.nanoTime()
        if (!videoUnavailable) { singlePlayer.pause(); singlePlayer.seekTo(clamped) }
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        CompactPlayerSelectorBar(
            players = players, selectedPlayerId = selectedPlayerId, pbBadgeText = null, onPbClick = null,
            onSelectPlayer = onSelectPlayer
        )
        FormCheckModeAndPickRow(
            selectedModeIndex = selectedModeIndex,
            isExtracting = isExtracting,
            pickButtonLabel = if (activeCompareMode) "メイン動画" else "動画を選ぶ",
            onSelectMode = { index, _ ->
                selectedModeIndex = index; customCompareRecord = null; selectedHistoryId = null
                compareMode = false; extractErrorMessage = null
            },
            onPickVideo = { pickVideoLauncher.launch(arrayOf("video/*")) }
        )
        if (modelMissing) {
            FormCheckNoticeBanner("モデルファイルが見つかりません（assets/pose_landmarker_lite.task を配置してください）", isError = true)
        }
        extractErrorMessage?.let { FormCheckNoticeBanner(it, isError = true) }
        if (isExtracting) FormCheckExtractingCard(extractProgress, extractStageLabel)

        val currentLeft = leftRecord
        if (currentLeft == null) {
            FormCheckEmptyGuideCard()
        } else {
            FormCheckActiveContent(
                currentLeft = currentLeft, displayedRecord = displayedRecord, unsavedCurrent = unsavedCurrent,
                historyForSelection = historyForSelection, compareCandidates = compareCandidates,
                rightCompareRecord = rightCompareRecord, isCustomRight = customCompareRecord != null,
                isExtractingCompare = isExtractingCompare, compareExtractProgress = compareExtractProgress,
                selectedHistoryId = selectedHistoryId, activeCompareMode = activeCompareMode,
                singlePlayer = singlePlayer, positionProvider = { positionMs }, isPlaying = isPlaying,
                videoUnavailable = videoUnavailable, videoAspectRatio = videoAspectRatio,
                showSkeleton = showSkeleton, showTrail = showTrail, playbackSpeed = playbackSpeed, isSaving = isSaving,
                compareSeekRequest = compareSeekRequest, selectedItemKey = selectedItemKey,
                loopEnabled = loopEnabled, loopRange = loopRange, isCustomLoop = isCustomLoop,
                onPlayerViewChanged = { singlePlayerView = it },
                onToggleCompare = { compareMode = it },
                onSelectCurrent = { selectedHistoryId = null },
                onSelectHistory = { id -> customCompareRecord = null; selectedHistoryId = id },
                onPickCompareVideo = { pickCompareVideoLauncher.launch(arrayOf("video/*")) },
                onRequestDelete = { deleteTarget = it },
                onCycleSpeed = { speedIndex = (speedIndex + 1) % PLAYBACK_SPEEDS.size },
                onToggleSkeleton = { showSkeleton = !showSkeleton },
                onToggleTrail = { showTrail = !showTrail },
                onToggleLoop = {
                    val res = nextLoopStateOnToggle(displayedRecord, loopEnabled, loopRange, isCustomLoop)
                    loopEnabled = res.first; loopRange = res.second; isCustomLoop = res.third
                },
                onSetLoopStart = {
                    val res = nextLoopRangeOnEdge(displayedRecord, loopRange, positionMs, isStart = true)
                    if (res != null) { loopRange = res; loopEnabled = true; isCustomLoop = true }
                },
                onSetLoopEnd = {
                    val res = nextLoopRangeOnEdge(displayedRecord, loopRange, positionMs, isStart = false)
                    if (res != null) { loopRange = res; loopEnabled = true; isCustomLoop = true }
                },
                onResetLoop = {
                    displayedRecord?.let { rec ->
                        loopRange = FormCheckCompareLogic.resolveDefaultLoopRange(rec.diagnosis, FormCheckTrailLogic.effectiveClipEndMs(rec))
                        isCustomLoop = false
                    }
                },
                onSeekSingle = ::seekSingle,
                onTogglePlaySingle = {
                    val rec = displayedRecord
                    if (!videoUnavailable && rec != null) {
                        playbackActivityNonce = System.nanoTime()
                        positionMs = toggleSingleClipPlayback(singlePlayer, rec, positionMs, loopEnabled, loopRange)
                    }
                },
                onSaveUnsaved = { toSave ->
                    isSaving = true
                    coroutineScope.launch {
                        if (saveFormCheckWithVideoCopy(context, toSave, records, onSaveRecord)) {
                            currentRecordsByMode = currentRecordsByMode - selectedMode
                        }
                        isSaving = false
                    }
                },
                onSelectItem = { itemKey, leftMs, rightMs ->
                    selectedItemKey = itemKey
                    if (activeCompareMode && rightMs != null) {
                        compareSeekRequest = CompareSeekRequest(leftMs, rightMs, System.nanoTime())
                    } else seekSingle(leftMs)
                }
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
    }

    deleteTarget?.let { target ->
        FormCheckDeleteConfirmDialog(
            target = target,
            onConfirm = {
                deleteTarget = null
                coroutineScope.launch {
                    if (deleteFormCheckWithCleanup(context, target.id, records, onDeleteRecord) && selectedHistoryId == target.id) {
                        selectedHistoryId = null
                    }
                }
            },
            onDismiss = { deleteTarget = null }
        )
    }
}

private fun launchCancellableExtraction(
    scope: kotlinx.coroutines.CoroutineScope,
    previousJob: Job?,
    context: android.content.Context,
    uri: Uri,
    mode: FormCheckMode,
    playerId: Long?,
    onProgress: (Float, String) -> Unit,
    onModelMissing: () -> Unit,
    onError: (String) -> Unit,
    onSuccess: (FormCheckRecord) -> Unit,
    onFinished: (Job) -> Unit
): Job {
    previousJob?.cancel()
    lateinit var launched: Job
    launched = scope.launch {
        try {
            extractRecordFromVideo(context, uri, mode, playerId, onProgress, onModelMissing, onError, onSuccess)
        } finally {
            onFinished(launched)
        }
    }
    return launched
}

private suspend fun extractRecordFromVideo(
    context: android.content.Context,
    uri: Uri,
    mode: FormCheckMode,
    playerId: Long?,
    onProgress: (Float, String) -> Unit,
    onModelMissing: () -> Unit,
    onError: (String) -> Unit,
    onSuccess: (FormCheckRecord) -> Unit
) {
    val res = FormCheckPoseExtractor.extract(context, uri, mode) { progress, stageLabel ->
        withContext(Dispatchers.Main.immediate) { onProgress(progress, stageLabel) }
    }
    when (res) {
        is FormCheckPoseExtractor.ExtractionResult.ModelMissing -> onModelMissing()
        is FormCheckPoseExtractor.ExtractionResult.Error -> onError(res.message)
        is FormCheckPoseExtractor.ExtractionResult.Success -> {
            val diagnosis = FormCheckAnalyzer.analyze(mode, res.frames)
            onSuccess(
                FormCheckRecord(
                    id = System.currentTimeMillis(), playerId = playerId, mode = mode,
                    videoUri = uri.toString(), durationMs = res.durationMs,
                    measuredAt = System.currentTimeMillis(), frames = res.frames, diagnosis = diagnosis,
                    clipStartMs = res.clipStartMs, clipEndMs = res.clipEndMs, peakActionMs = res.peakActionMs
                )
            )
        }
    }
}

private suspend fun saveFormCheckWithVideoCopy(
    context: android.content.Context,
    toSave: FormCheckRecord,
    currentRecords: List<FormCheckRecord>,
    onSaveRecord: suspend (FormCheckRecord) -> Boolean
): Boolean {
    val copiedUri = FormCheckVideoStorage.copyVideoToAppStorage(context, Uri.parse(toSave.videoUri), toSave.id)
    val finalRecord = if (copiedUri != null) toSave.copy(videoUri = copiedUri) else toSave
    val ok = onSaveRecord(finalRecord)
    if (ok) {
        FormCheckVideoStorage.cleanupOrphanedVideos(context, FormCheckAnalyzer.upsertRecord(currentRecords, finalRecord))
        AppToast.show("フォーム解析を保存しました")
    } else AppToast.show("保存に失敗しました")
    return ok
}

private suspend fun deleteFormCheckWithCleanup(
    context: android.content.Context,
    targetId: Long,
    currentRecords: List<FormCheckRecord>,
    onDeleteRecord: suspend (Long) -> Boolean
): Boolean {
    val ok = onDeleteRecord(targetId)
    if (ok) {
        FormCheckVideoStorage.cleanupOrphanedVideos(context, currentRecords.filterNot { it.id == targetId })
        AppToast.show("記録を削除しました")
    } else AppToast.show("削除に失敗しました")
    return ok
}

@Composable
private fun FormCheckDeleteConfirmDialog(target: FormCheckRecord, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val date = formatFormCheckDateTime(target.measuredAt)
    DeleteConfirmDialog(
        content = DeleteConfirmContent(
            title = "フォーム記録を削除",
            message = "${target.mode.label}の記録（${date.ifEmpty { "保存済み" }}）を削除しますか？"
        ),
        onConfirm = onConfirm, onDismiss = onDismiss
    )
}

@OptIn(UnstableApi::class)
@Composable
private fun FormCheckActiveContent(
    currentLeft: FormCheckRecord,
    displayedRecord: FormCheckRecord?,
    unsavedCurrent: FormCheckRecord?,
    historyForSelection: List<FormCheckRecord>,
    compareCandidates: List<FormCheckRecord>,
    rightCompareRecord: FormCheckRecord?,
    isCustomRight: Boolean,
    isExtractingCompare: Boolean,
    compareExtractProgress: Float,
    selectedHistoryId: Long?,
    activeCompareMode: Boolean,
    singlePlayer: ExoPlayer,
    positionProvider: () -> Long,
    isPlaying: Boolean,
    videoUnavailable: Boolean,
    videoAspectRatio: Float?,
    showSkeleton: Boolean,
    showTrail: Boolean,
    playbackSpeed: Float,
    isSaving: Boolean,
    compareSeekRequest: CompareSeekRequest?,
    selectedItemKey: String?,
    loopEnabled: Boolean,
    loopRange: FormCheckLoopRange?,
    isCustomLoop: Boolean,
    onPlayerViewChanged: (PlayerView?) -> Unit,
    onToggleCompare: (Boolean) -> Unit,
    onSelectCurrent: () -> Unit,
    onSelectHistory: (Long) -> Unit,
    onPickCompareVideo: () -> Unit,
    onRequestDelete: (FormCheckRecord) -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleSkeleton: () -> Unit,
    onToggleTrail: () -> Unit,
    onToggleLoop: () -> Unit,
    onSetLoopStart: () -> Unit,
    onSetLoopEnd: () -> Unit,
    onResetLoop: () -> Unit,
    onSeekSingle: (Long) -> Unit,
    onTogglePlaySingle: () -> Unit,
    onSaveUnsaved: (FormCheckRecord) -> Unit,
    onSelectItem: (itemKey: String, leftMs: Long, rightMs: Long?) -> Unit
) {
    val dropdownItems = if (activeCompareMode) compareCandidates else historyForSelection
    val dropdownSelectedId = if (activeCompareMode) rightCompareRecord?.takeUnless { isCustomRight }?.id else selectedHistoryId
    val deletableRecord = dropdownItems.firstOrNull { it.id == dropdownSelectedId }
        ?: if (!activeCompareMode && unsavedCurrent == null) dropdownItems.firstOrNull() else null

    FormCheckViewAndHistoryDropdownRow(
        activeCompareMode = activeCompareMode,
        historyItems = dropdownItems,
        selectedHistoryId = dropdownSelectedId,
        hasUnsaved = unsavedCurrent != null,
        canSave = unsavedCurrent != null && !isSaving,
        deletableRecord = deletableRecord,
        onToggleCompare = onToggleCompare,
        onSelectCurrent = onSelectCurrent,
        onSelectHistory = onSelectHistory,
        onSave = { unsavedCurrent?.let(onSaveUnsaved) },
        onRequestDelete = onRequestDelete
    )

    if (activeCompareMode) {
        FormCheckCompareSection(
            leftRecord = currentLeft, rightRecord = rightCompareRecord, isCustomRight = isCustomRight,
            isExtractingCompare = isExtractingCompare, compareExtractProgress = compareExtractProgress,
            showSkeleton = showSkeleton, showTrail = showTrail, playbackSpeed = playbackSpeed,
            seekRequest = compareSeekRequest,
            onPickCompareVideo = onPickCompareVideo, onCycleSpeed = onCycleSpeed,
            onToggleSkeleton = onToggleSkeleton, onToggleTrail = onToggleTrail
        )
    } else if (displayedRecord != null) {
        if (FormCheckTrailLogic.isAutoTrimmed(displayedRecord)) {
            AutoTrimBadgeStrip(displayedRecord)
        }
        if (videoUnavailable) FormCheckNoticeBanner("動画ファイルが見つかりません（骨格データのみ表示）", isError = false)
        val baselineNoseY = remember(displayedRecord.frames) {
            FormCheckAnalyzer.estimateBaselineNoseY(displayedRecord.frames)
        }
        val clipEndMs = FormCheckTrailLogic.effectiveClipEndMs(displayedRecord)
        val displayLoopRange = remember(loopRange, displayedRecord.id, clipEndMs) {
            loopRange ?: FormCheckCompareLogic.resolveDefaultLoopRange(displayedRecord.diagnosis, clipEndMs)
        }
        FormCheckPlayerSection(
            exoPlayer = singlePlayer, mode = displayedRecord.mode,
            clipStartMs = FormCheckTrailLogic.effectiveClipStartMs(displayedRecord),
            clipEndMs = clipEndMs,
            positionProvider = positionProvider, isPlaying = isPlaying, videoUnavailable = videoUnavailable,
            videoAspectRatio = videoAspectRatio, showSkeleton = showSkeleton, showTrail = showTrail,
            frames = displayedRecord.frames, playbackSpeed = playbackSpeed,
            baselineNoseY = baselineNoseY,
            loopEnabled = loopEnabled, loopRange = displayLoopRange, isCustomLoop = isCustomLoop,
            onPlayerViewChanged = onPlayerViewChanged,
            onSeek = onSeekSingle, onTogglePlay = onTogglePlaySingle, onCycleSpeed = onCycleSpeed,
            onToggleSkeleton = onToggleSkeleton, onToggleTrail = onToggleTrail,
            onToggleLoop = onToggleLoop, onSetLoopStart = onSetLoopStart,
            onSetLoopEnd = onSetLoopEnd, onResetLoop = onResetLoop
        )
    }

    val diagSource = if (activeCompareMode) currentLeft else (displayedRecord ?: currentLeft)
    FormCheckDiagnosisSection(
        diagnosis = diagSource.diagnosis,
        selectedItemKey = selectedItemKey,
        previousDiagnosis = rightCompareRecord?.takeIf { it.id != diagSource.id }?.diagnosis,
        onSeekToItem = { item ->
            val rightMs = if (activeCompareMode && rightCompareRecord != null) {
                rightCompareRecord.diagnosis.items.firstOrNull { it.key == item.key }?.keyFrameMs ?: item.keyFrameMs
            } else null
            onSelectItem(item.key, item.keyFrameMs, rightMs)
        }
    )
}

@Composable
private fun AutoTrimBadgeStrip(record: FormCheckRecord) {
    val startMs = FormCheckTrailLogic.effectiveClipStartMs(record)
    val endMs = FormCheckTrailLogic.effectiveClipEndMs(record)
    val clipLenMs = (endMs - startMs).coerceAtLeast(0L)
    val text = String.format(
        Locale.US,
        "✂ 自動切出: %.1fs〜%.1fs（%.1fs） / 元%.1fs",
        startMs / 1000.0,
        endMs / 1000.0,
        clipLenMs / 1000.0,
        record.durationMs / 1000.0
    )
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun FormCheckModeAndPickRow(
    selectedModeIndex: Int,
    isExtracting: Boolean,
    pickButtonLabel: String,
    onSelectMode: (Int, FormCheckMode) -> Unit,
    onPickVideo: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f).height(36.dp)) {
            FormCheckMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = index == selectedModeIndex,
                    onClick = { if (selectedModeIndex != index) onSelectMode(index, mode) },
                    shape = SegmentedButtonDefaults.itemShape(index, FormCheckMode.entries.size),
                    icon = {},
                    label = {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (index == selectedModeIndex) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }
        Button(
            onClick = onPickVideo,
            enabled = !isExtracting,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            modifier = Modifier.height(36.dp)
        ) { Text(text = pickButtonLabel, style = MaterialTheme.typography.labelMedium, maxLines = 1) }
    }
}

@Composable
private fun FormCheckViewAndHistoryDropdownRow(
    activeCompareMode: Boolean,
    historyItems: List<FormCheckRecord>,
    selectedHistoryId: Long?,
    hasUnsaved: Boolean,
    canSave: Boolean,
    deletableRecord: FormCheckRecord?,
    onToggleCompare: (Boolean) -> Unit,
    onSelectCurrent: () -> Unit,
    onSelectHistory: (Long) -> Unit,
    onSave: () -> Unit,
    onRequestDelete: (FormCheckRecord) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1.1f).height(36.dp)) {
            listOf("1動画", "2動画比較").forEachIndexed { idx, label ->
                val selected = (idx == 1) == activeCompareMode
                SegmentedButton(
                    selected = selected,
                    onClick = { onToggleCompare(idx == 1) },
                    shape = SegmentedButtonDefaults.itemShape(idx, 2),
                    icon = {},
                    label = {
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }
        if (historyItems.isNotEmpty()) {
            val activeItem = historyItems.firstOrNull { it.id == selectedHistoryId }
                ?: if (hasUnsaved && !activeCompareMode) null else historyItems.first()
            val labelText = if (activeItem == null) "履歴: 未保存" else "履歴: ${formatFormCheckDateTime(activeItem.measuredAt)}"
            Box(modifier = Modifier.weight(0.95f)) {
                OutlinedButton(
                    onClick = { expanded = true },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.fillMaxWidth().height(36.dp)
                ) {
                    Text(text = "$labelText ▾", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    if (!activeCompareMode && hasUnsaved) {
                        DropdownMenuItem(
                            text = { Text(if (selectedHistoryId == null) "✓ 今回（未保存）" else "今回（未保存）") },
                            onClick = { expanded = false; onSelectCurrent() }
                        )
                    }
                    historyItems.forEach { rec ->
                        val isSelected = activeItem?.id == rec.id
                        val date = formatFormCheckDateTime(rec.measuredAt).ifEmpty { "保存済み" }
                        DropdownMenuItem(
                            text = { Text(if (isSelected) "✓ $date" else date) },
                            onClick = { expanded = false; onSelectHistory(rec.id) }
                        )
                    }
                    if (deletableRecord != null) {
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("表示中の記録を削除", color = MaterialTheme.colorScheme.error) },
                            onClick = { expanded = false; onRequestDelete(deletableRecord) }
                        )
                    }
                }
            }
        }
        if (canSave) {
            Button(
                onClick = onSave,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.height(36.dp)
            ) { Text("保存", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
        }
    }
}

@Composable
private fun FormCheckNoticeBanner(text: String, isError: Boolean) {
    val bg = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val fg = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Surface(shape = RoundedCornerShape(10.dp), color = bg, modifier = Modifier.fillMaxWidth()) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = fg, modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = 6.dp))
    }
}

@Composable
private fun FormCheckExtractingCard(progress: Float, stageLabel: String) {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(AppSpacing.sm), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
            val percent = (progress * 100f).toInt().coerceIn(0, 100)
            Text("$stageLabel $percent%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 2)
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
            modifier = Modifier.fillMaxWidth().padding(AppSpacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Text("動画を選んでフォームチェック", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                "真横から全身が入るように撮影（6秒超の長尺動画も本番動作を自動切り出し）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * 1動画・2動画比較で共通利用する 1行6ボタン操作バー（高さ 36.dp）。
 */
@Composable
internal fun FormCheckTransportBar(
    isPlaying: Boolean,
    playEnabled: Boolean,
    playbackSpeed: Float,
    showSkeleton: Boolean,
    showTrail: Boolean,
    onStepMinus: () -> Unit,
    onTogglePlay: () -> Unit,
    onStepPlus: () -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleSkeleton: () -> Unit,
    onToggleTrail: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth().height(36.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(
            onClick = onStepMinus,
            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
            modifier = Modifier.weight(0.75f).height(36.dp)
        ) { Text("-1", fontSize = 10.5.sp, maxLines = 1) }
        Button(
            onClick = onTogglePlay,
            enabled = playEnabled,
            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
            modifier = Modifier.weight(1.25f).height(36.dp)
        ) { Text(if (isPlaying) "⏸ 停止" else "▶ 再生", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
        OutlinedButton(
            onClick = onStepPlus,
            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
            modifier = Modifier.weight(0.75f).height(36.dp)
        ) { Text("+1", fontSize = 10.5.sp, maxLines = 1) }
        OutlinedButton(
            onClick = onCycleSpeed,
            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
            modifier = Modifier.weight(0.9f).height(36.dp)
        ) { Text("${playbackSpeed}x", fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, maxLines = 1) }
        OutlinedButton(
            onClick = onToggleSkeleton,
            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
            border = BorderStroke(1.dp, if (showSkeleton) Color(0xFF22C55E) else MaterialTheme.colorScheme.outline),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = if (showSkeleton) Color(0x1A22C55E) else Color.Transparent
            ),
            modifier = Modifier.weight(0.9f).height(36.dp)
        ) { Text("骨格", fontSize = 10.5.sp, fontWeight = if (showSkeleton) FontWeight.Bold else FontWeight.Normal, maxLines = 1) }
        OutlinedButton(
            onClick = onToggleTrail,
            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
            border = BorderStroke(1.dp, if (showTrail) Color(0xFFFB923C) else MaterialTheme.colorScheme.outline),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = if (showTrail) Color(0x22FB923C) else Color.Transparent
            ),
            modifier = Modifier.weight(0.9f).height(36.dp)
        ) { Text("軌道", fontSize = 10.5.sp, fontWeight = if (showTrail) FontWeight.Bold else FontWeight.Normal, maxLines = 1) }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun FormCheckPlayerSection(
    exoPlayer: ExoPlayer,
    mode: FormCheckMode,
    clipStartMs: Long,
    clipEndMs: Long,
    positionProvider: () -> Long,
    isPlaying: Boolean,
    videoUnavailable: Boolean,
    videoAspectRatio: Float?,
    showSkeleton: Boolean,
    showTrail: Boolean,
    frames: List<PoseFrame>,
    playbackSpeed: Float,
    baselineNoseY: Float?,
    loopEnabled: Boolean,
    loopRange: FormCheckLoopRange,
    isCustomLoop: Boolean,
    onPlayerViewChanged: (PlayerView?) -> Unit,
    onSeek: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleSkeleton: () -> Unit,
    onToggleTrail: () -> Unit,
    onToggleLoop: () -> Unit,
    onSetLoopStart: () -> Unit,
    onSetLoopEnd: () -> Unit,
    onResetLoop: () -> Unit
) {
    val safeEnd = clipEndMs.coerceAtLeast(clipStartMs + 1L)
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(Color.Black)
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
            }
            if (showSkeleton || showTrail) {
                FormCheckSkeletonOverlaySlot(
                    frames = frames,
                    positionProvider = positionProvider,
                    baselineNoseY = baselineNoseY,
                    videoAspectRatio = videoAspectRatio,
                    mode = mode,
                    showSkeleton = showSkeleton,
                    showTrail = showTrail,
                    modifier = Modifier.fillMaxSize()
                )
                GuideLineLegendChip(
                    mode = mode,
                    showSkeleton = showSkeleton,
                    showTrail = showTrail,
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                )
            }
        }
        FormCheckSeekBarRow(
            positionProvider = positionProvider,
            clipStartMs = clipStartMs,
            safeEnd = safeEnd,
            onSeek = onSeek
        )
        if (loopEnabled) {
            FormCheckLoopHighlightBar(
                clipStartMs = clipStartMs,
                clipEndMs = safeEnd,
                loopRange = loopRange
            )
        }
        FormCheckLoopBar(
            loopEnabled = loopEnabled,
            loopRange = loopRange,
            isCustomLoop = isCustomLoop,
            onToggleLoop = onToggleLoop,
            onSetStart = onSetLoopStart,
            onSetEnd = onSetLoopEnd,
            onResetDefault = onResetLoop
        )
        FormCheckTransportBar(
            isPlaying = isPlaying,
            playEnabled = !videoUnavailable,
            playbackSpeed = playbackSpeed,
            showSkeleton = showSkeleton,
            showTrail = showTrail,
            onStepMinus = { onSeek(positionProvider() - FORM_CHECK_FRAME_STEP_MS) },
            onTogglePlay = onTogglePlay,
            onStepPlus = { onSeek(positionProvider() + FORM_CHECK_FRAME_STEP_MS) },
            onCycleSpeed = onCycleSpeed,
            onToggleSkeleton = onToggleSkeleton,
            onToggleTrail = onToggleTrail
        )
    }
}

@Composable
private fun FormCheckSkeletonOverlaySlot(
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
    val activeFrame = if (showSkeleton) frames.minByOrNull { kotlin.math.abs(it.timeMs - posMs) } else null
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
private fun FormCheckSeekBarRow(
    positionProvider: () -> Long,
    clipStartMs: Long,
    safeEnd: Long,
    onSeek: (Long) -> Unit
) {
    val posMs = positionProvider()
    Row(
        modifier = Modifier.fillMaxWidth().height(26.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(formatMs(posMs), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        Slider(
            value = posMs.toFloat().coerceIn(clipStartMs.toFloat(), safeEnd.toFloat()),
            onValueChange = { onSeek(it.toLong()) },
            valueRange = clipStartMs.toFloat()..safeEnd.toFloat(),
            modifier = Modifier.weight(1f)
        )
        Text(formatMs(safeEnd), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun GuideLineLegendChip(
    mode: FormCheckMode,
    showSkeleton: Boolean,
    showTrail: Boolean,
    modifier: Modifier = Modifier
) {
    val cyanLabel = if (mode == FormCheckMode.PITCHING) "肩ライン" else "体の軸"
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.Black.copy(alpha = 0.58f),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (showSkeleton) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(Color(0xFFFACC15)))
                Text("黄:頭", fontSize = 9.sp, color = Color.White, maxLines = 1)
                Text("/", fontSize = 9.sp, color = Color.White.copy(alpha = 0.6f))
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(Color(0xFF00E5FF)))
                Text("水:$cyanLabel", fontSize = 9.sp, color = Color.White, maxLines = 1)
            }
            if (showSkeleton && showTrail) {
                Text("/", fontSize = 9.sp, color = Color.White.copy(alpha = 0.6f))
            }
            if (showTrail) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(Color(0xFFFB923C)))
                Text("手首軌道", fontSize = 9.sp, color = Color.White, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun SkeletonOverlayCanvas(
    frame: PoseFrame?,
    baselineNoseY: Float?,
    videoAspectRatio: Float?,
    mode: FormCheckMode,
    modifier: Modifier = Modifier,
    trailPoints: List<TrailSample> = emptyList()
) {
    val lineColor = Color(0xFF4ADE80)
    val lineOutlineColor = Color(0x73000000)
    val jointColor = Color(0xFFFFFFFF)
    val baselineColor = Color(0xFFFACC15).copy(alpha = 0.7f)
    val guideLineColor = Color(0x9900E5FF)
    val trailStartColor = Color(0xFFFB923C)
    val trailEndColor = Color(0xFFFEF08A)

    Canvas(modifier = modifier) {
        val fit = FormCheckCompareLogic.computeVideoFitRect(
            canvasWidth = size.width,
            canvasHeight = size.height,
            videoAspectRatio = videoAspectRatio
        )
        // 手首の軌道トレース（オレンジ→ゴールドの残像ライン）
        if (trailPoints.size >= 2) {
            for (i in 1 until trailPoints.size) {
                val p0 = trailPoints[i - 1]
                val p1 = trailPoints[i]
                val f = p1.ageFraction.coerceIn(0f, 1f)
                val start = Offset(fit.offsetX + p0.x * fit.drawWidth, fit.offsetY + p0.y * fit.drawHeight)
                val end = Offset(fit.offsetX + p1.x * fit.drawWidth, fit.offsetY + p1.y * fit.drawHeight)
                val haloW = (2f + 4f * f).dp.toPx()
                val mainW = (1.4f + 3f * f).dp.toPx()
                drawLine(
                    color = Color.Black.copy(alpha = 0.4f * f),
                    start = start,
                    end = end,
                    strokeWidth = haloW,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = lerp(trailStartColor, trailEndColor, f).copy(alpha = 0.25f + 0.75f * f),
                    start = start,
                    end = end,
                    strokeWidth = mainW,
                    cap = StrokeCap.Round
                )
            }
            val tip = trailPoints.last()
            val tipCenter = Offset(fit.offsetX + tip.x * fit.drawWidth, fit.offsetY + tip.y * fit.drawHeight)
            drawCircle(color = Color.Black.copy(alpha = 0.45f), radius = 6.dp.toPx(), center = tipCenter)
            drawCircle(color = trailEndColor, radius = 4.dp.toPx(), center = tipCenter)
        }
        if (baselineNoseY != null) {
            val y = fit.offsetY + baselineNoseY.coerceIn(0f, 1f) * fit.drawHeight
            drawLine(
                color = baselineColor,
                start = Offset(fit.offsetX, y),
                end = Offset(fit.offsetX + fit.drawWidth, y),
                strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
            )
        }
        val landmarks = frame?.landmarks ?: return@Canvas
        val guideDash = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
        val guideWidth = 1.5.dp.toPx()
        if (mode == FormCheckMode.PITCHING) {
            val shoulderYs = listOfNotNull(
                landmarks[FormCheckLandmarks.LEFT_SHOULDER]?.y,
                landmarks[FormCheckLandmarks.RIGHT_SHOULDER]?.y
            )
            if (shoulderYs.isNotEmpty()) {
                val y = fit.offsetY + shoulderYs.average().toFloat().coerceIn(0f, 1f) * fit.drawHeight
                drawLine(color = guideLineColor, start = Offset(fit.offsetX, y), end = Offset(fit.offsetX + fit.drawWidth, y), strokeWidth = guideWidth, pathEffect = guideDash)
            }
        } else {
            val hipXs = listOfNotNull(
                landmarks[FormCheckLandmarks.LEFT_HIP]?.x,
                landmarks[FormCheckLandmarks.RIGHT_HIP]?.x
            )
            if (hipXs.isNotEmpty()) {
                val x = fit.offsetX + hipXs.average().toFloat().coerceIn(0f, 1f) * fit.drawWidth
                drawLine(color = guideLineColor, start = Offset(x, fit.offsetY), end = Offset(x, fit.offsetY + fit.drawHeight), strokeWidth = guideWidth, pathEffect = guideDash)
            }
        }
        val playerOutlineW = 4.5.dp.toPx()
        val playerInnerW = 2.8.dp.toPx()
        SKELETON_EDGES.forEach { (fromIdx, toIdx) ->
            val a = landmarks[fromIdx]
            val b = landmarks[toIdx]
            if (a != null && b != null) {
                val start = Offset(fit.offsetX + a.x * fit.drawWidth, fit.offsetY + a.y * fit.drawHeight)
                val end = Offset(fit.offsetX + b.x * fit.drawWidth, fit.offsetY + b.y * fit.drawHeight)
                drawLine(color = lineOutlineColor, start = start, end = end, strokeWidth = playerOutlineW, cap = StrokeCap.Round)
                drawLine(color = lineColor, start = start, end = end, strokeWidth = playerInnerW, cap = StrokeCap.Round)
            }
        }
        landmarks.forEach { (idx, pt) ->
            val radius = if (idx == FormCheckLandmarks.NOSE) 6.dp.toPx() else 3.8.dp.toPx()
            val color = if (idx == FormCheckLandmarks.NOSE) Color(0xFFFACC15) else jointColor
            drawCircle(color = color, radius = radius, center = Offset(fit.offsetX + pt.x * fit.drawWidth, fit.offsetY + pt.y * fit.drawHeight))
        }
    }
}

private fun formatFormCheckDateTime(epochMillis: Long): String {
    if (epochMillis <= 0L) return ""
    return SimpleDateFormat("M/d HH:mm", Locale.US).format(Date(epochMillis))
}

private fun toggleSingleClipPlayback(
    player: ExoPlayer,
    record: FormCheckRecord,
    currentPosMs: Long,
    loopEnabled: Boolean,
    loopRange: FormCheckLoopRange?
): Long {
    if (player.isPlaying) {
        player.pause()
        return currentPosMs
    }
    val startMs = FormCheckTrailLogic.effectiveClipStartMs(record)
    val endMs = FormCheckTrailLogic.effectiveClipEndMs(record)
    val target = when {
        loopEnabled && loopRange != null && currentPosMs !in loopRange.startMs..(loopRange.endMs - 80L) -> {
            player.seekTo(loopRange.startMs)
            loopRange.startMs
        }
        currentPosMs >= endMs || currentPosMs < startMs -> {
            player.seekTo(startMs)
            startMs
        }
        else -> currentPosMs
    }
    player.play()
    return target
}

private fun advanceSinglePlayback(
    player: ExoPlayer,
    pos: Long,
    clipEnd: Long,
    loopEnabled: Boolean,
    loopRange: FormCheckLoopRange?
): Pair<Long, Boolean> {
    if (loopEnabled && loopRange != null && pos >= loopRange.endMs) {
        player.seekTo(loopRange.startMs)
        return loopRange.startMs to false
    }
    if (pos >= clipEnd) {
        player.pause()
        player.seekTo(clipEnd)
        return clipEnd to true
    }
    return pos to false
}

/**
 * 1動画・2動画比較で共通利用する A-B 区間ループ操作バー（1行、高さ 30.dp）。
 */
@Composable
internal fun FormCheckLoopBar(
    loopEnabled: Boolean,
    loopRange: FormCheckLoopRange,
    isCustomLoop: Boolean,
    onToggleLoop: () -> Unit,
    onSetStart: () -> Unit,
    onSetEnd: () -> Unit,
    onResetDefault: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeMint = Color(0xFF22C55E)
    Row(
        modifier = modifier.fillMaxWidth().height(30.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(
            onClick = onToggleLoop,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
            border = BorderStroke(1.dp, if (loopEnabled) activeMint else MaterialTheme.colorScheme.outline),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = if (loopEnabled) Color(0x1A22C55E) else Color.Transparent
            ),
            modifier = Modifier.weight(1.05f).height(30.dp)
        ) {
            Text(
                text = "🔁 ループ",
                fontSize = 10.5.sp,
                fontWeight = if (loopEnabled) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        OutlinedButton(
            onClick = onSetStart,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
            modifier = Modifier.weight(1f).height(30.dp)
        ) {
            Text("A ${formatShortSec(loopRange.startMs)}", fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
        }
        OutlinedButton(
            onClick = onSetEnd,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
            modifier = Modifier.weight(1f).height(30.dp)
        ) {
            Text("B ${formatShortSec(loopRange.endMs)}", fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
        }
        if (isCustomLoop) {
            OutlinedButton(
                onClick = onResetDefault,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                modifier = Modifier.weight(0.7f).height(30.dp)
            ) {
                Text("基準", fontSize = 10.5.sp, maxLines = 1)
            }
        }
    }
}

/**
 * シークバー直下に A-B ループ区間を示す細いミント色ハイライトバー。
 */
@Composable
internal fun FormCheckLoopHighlightBar(
    clipStartMs: Long,
    clipEndMs: Long,
    loopRange: FormCheckLoopRange,
    modifier: Modifier = Modifier
) {
    val span = (clipEndMs - clipStartMs).coerceAtLeast(1L).toFloat()
    val startFrac = ((loopRange.startMs - clipStartMs).toFloat() / span).coerceIn(0f, 1f)
    val endFrac = ((loopRange.endMs - clipStartMs).toFloat() / span).coerceIn(startFrac, 1f)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(Color.White.copy(alpha = 0.12f))
    ) {
        drawLine(
            color = Color(0xFF22C55E),
            start = Offset(x = size.width * startFrac, y = size.height / 2f),
            end = Offset(x = size.width * endFrac, y = size.height / 2f),
            strokeWidth = size.height,
            cap = StrokeCap.Round
        )
    }
}

internal fun formatShortSec(ms: Long): String =
    String.format(Locale.US, "%.1fs", ms.coerceAtLeast(0L) / 1000.0)

private fun nextLoopStateOnToggle(
    record: FormCheckRecord?,
    currentEnabled: Boolean,
    currentRange: FormCheckLoopRange?,
    currentCustom: Boolean
): Triple<Boolean, FormCheckLoopRange?, Boolean> {
    if (record == null) return Triple(currentEnabled, currentRange, currentCustom)
    val nextEnabled = !currentEnabled
    return if (nextEnabled && currentRange == null) {
        val defaultRange = FormCheckCompareLogic.resolveDefaultLoopRange(
            record.diagnosis,
            FormCheckTrailLogic.effectiveClipEndMs(record)
        )
        Triple(true, defaultRange, false)
    } else {
        Triple(nextEnabled, currentRange, currentCustom)
    }
}

private fun nextLoopRangeOnEdge(
    record: FormCheckRecord?,
    currentRange: FormCheckLoopRange?,
    positionMs: Long,
    isStart: Boolean
): FormCheckLoopRange? {
    val rec = record ?: return null
    val dur = FormCheckTrailLogic.effectiveClipEndMs(rec)
    val base = currentRange ?: FormCheckCompareLogic.resolveDefaultLoopRange(rec.diagnosis, dur)
    return if (isStart) {
        FormCheckCompareLogic.updateLoopStart(base, positionMs, dur)
    } else {
        FormCheckCompareLogic.updateLoopEnd(base, positionMs, dur)
    }
}



private fun computeVideoAspectRatio(videoSize: VideoSize): Float? =
    if (videoSize.width > 0 && videoSize.height > 0) {
        (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
    } else null

private fun loadSinglePlayerMedia(
    player: ExoPlayer,
    record: FormCheckRecord?,
    startMs: Long
): Boolean {
    if (record == null) {
        player.stop()
        player.clearMediaItems()
        return true
    }
    if (!FormCheckVideoStorage.isVideoUriAvailable(record.videoUri)) {
        player.stop()
        player.clearMediaItems()
        return false
    }
    return runCatching {
        player.setMediaItem(MediaItem.fromUri(Uri.parse(record.videoUri)))
        player.prepare()
        if (startMs > 0L) player.seekTo(startMs)
        player.playWhenReady = false
    }.isSuccess
}

@OptIn(UnstableApi::class)
@Composable
private fun FormCheckSinglePlayerLifecycleEffect(
    player: ExoPlayer,
    playerView: PlayerView?,
    activeCompareMode: Boolean,
    videoUnavailable: Boolean,
    positionProvider: () -> Long,
    onPaused: () -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestPlayerView by rememberUpdatedState(playerView)
    val latestActiveCompareMode by rememberUpdatedState(activeCompareMode)
    val latestVideoUnavailable by rememberUpdatedState(videoUnavailable)
    val latestPositionProvider by rememberUpdatedState(positionProvider)
    val latestOnPaused by rememberUpdatedState(onPaused)

    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    player.pause()
                    latestOnPaused()
                    latestPlayerView?.onPause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    latestPlayerView?.onResume()
                    if (!latestActiveCompareMode && !latestVideoUnavailable && player.mediaItemCount > 0) {
                        if (player.playbackState == Media3Player.STATE_IDLE) {
                            player.prepare()
                        }
                        player.seekTo(latestPositionProvider().coerceAtLeast(0L))
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}

private fun handleSinglePlaybackEnded(
    player: ExoPlayer,
    playbackState: Int,
    loopEnabled: Boolean,
    loopRange: FormCheckLoopRange?
): Long? {
    if (playbackState != Media3Player.STATE_ENDED || !loopEnabled || loopRange == null) return null
    player.seekTo(loopRange.startMs)
    player.play()
    return loopRange.startMs
}

@Composable
private fun FormCheckSinglePlaybackPoller(
    player: ExoPlayer,
    record: FormCheckRecord?,
    isPlaying: Boolean,
    videoUnavailable: Boolean,
    activeCompareMode: Boolean,
    loopEnabled: Boolean,
    loopRange: FormCheckLoopRange?,
    activityNonce: Long,
    onPositionChanged: (Long) -> Unit,
    onStopped: () -> Unit
) {
    LaunchedEffect(isPlaying, activityNonce) {
        if (!isPlaying || videoUnavailable || activeCompareMode) return@LaunchedEffect
        delay(FORM_CHECK_IDLE_PAUSE_MS)
        player.pause()
        onStopped()
        AppToast.show("省電力のため一時停止しました")
    }
    LaunchedEffect(isPlaying, videoUnavailable, activeCompareMode, loopEnabled, loopRange, record?.id) {
        val activeRec = record
        val canTrackPlayback = isPlaying && !videoUnavailable && !activeCompareMode
        if (!canTrackPlayback || activeRec == null) return@LaunchedEffect
        val clipEnd = FormCheckTrailLogic.effectiveClipEndMs(activeRec)
        val pollMs = if (loopEnabled) 30L else 50L
        while (true) {
            val pos = player.currentPosition.coerceAtLeast(0L)
            val stepResult = advanceSinglePlayback(player, pos, clipEnd, loopEnabled, loopRange)
            onPositionChanged(stepResult.first)
            if (stepResult.second) {
                onStopped()
                break
            }
            delay(pollMs)
        }
    }
}



