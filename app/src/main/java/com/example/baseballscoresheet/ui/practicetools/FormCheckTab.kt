package com.example.baseballscoresheet.ui.practicetools

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.TextButton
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
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.baseballscoresheet.data.FormCheckAnalyzer
import com.example.baseballscoresheet.data.FormCheckCompareLogic
import com.example.baseballscoresheet.data.FormCheckItemResult
import com.example.baseballscoresheet.data.FormCheckLandmarks
import com.example.baseballscoresheet.data.FormCheckMode
import com.example.baseballscoresheet.data.FormCheckRecord
import com.example.baseballscoresheet.data.FormCheckReferencePoses
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PoseFrame
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppToast
import com.example.baseballscoresheet.ui.components.DeleteConfirmContent
import com.example.baseballscoresheet.ui.components.DeleteConfirmDialog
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
    records: List<FormCheckRecord>,
    onSaveRecord: suspend (FormCheckRecord) -> Boolean,
    onDeleteRecord: suspend (Long) -> Boolean = { false },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var selectedPlayerId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedModeIndex by rememberSaveable { mutableIntStateOf(0) }
    val selectedMode = FormCheckMode.entries[selectedModeIndex.coerceIn(0, FormCheckMode.entries.lastIndex)]

    var showSkeleton by rememberSaveable { mutableStateOf(true) }
    var showGhost by rememberSaveable { mutableStateOf(false) }
    var speedIndex by rememberSaveable { mutableIntStateOf(0) }
    val playbackSpeed = PLAYBACK_SPEEDS[speedIndex.coerceIn(0, PLAYBACK_SPEEDS.lastIndex)]
    var compareMode by rememberSaveable { mutableStateOf(false) }

    var currentRecordsByMode by remember { mutableStateOf<Map<FormCheckMode, FormCheckRecord>>(emptyMap()) }
    var customCompareRecord by remember { mutableStateOf<FormCheckRecord?>(null) }
    var selectedHistoryId by remember { mutableStateOf<Long?>(null) }
    var deleteTarget by remember { mutableStateOf<FormCheckRecord?>(null) }
    var referenceSheetItem by remember { mutableStateOf<FormCheckItemResult?>(null) }
    var compareSeekRequest by remember { mutableStateOf<CompareSeekRequest?>(null) }

    var isExtracting by remember { mutableStateOf(false) }
    var extractProgress by remember { mutableFloatStateOf(0f) }
    var isExtractingCompare by remember { mutableStateOf(false) }
    var compareExtractProgress by remember { mutableFloatStateOf(0f) }
    var isSaving by remember { mutableStateOf(false) }
    var extractErrorMessage by remember { mutableStateOf<String?>(null) }
    var modelMissing by remember { mutableStateOf(false) }
    var videoUnavailable by remember { mutableStateOf(false) }
    var videoAspectRatio by remember { mutableStateOf<Float?>(null) }

    var positionMs by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    var selectedItemKey by remember { mutableStateOf<String?>(null) }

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
    } else {
        leftRecord
    }

    LaunchedEffect(Unit) { modelMissing = !FormCheckPoseExtractor.hasModelAsset(context) }

    val singlePlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply { repeatMode = Media3Player.REPEAT_MODE_OFF }
    }
    DisposableEffect(singlePlayer) {
        val listener = object : Media3Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                videoAspectRatio = if (videoSize.width > 0 && videoSize.height > 0) {
                    (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
                } else null
            }
            override fun onPlayerError(error: PlaybackException) {
                videoUnavailable = true
                isPlaying = false
            }
        }
        singlePlayer.addListener(listener)
        onDispose { singlePlayer.removeListener(listener); singlePlayer.release() }
    }

    LaunchedEffect(playbackSpeed) { singlePlayer.setPlaybackSpeed(playbackSpeed) }
    LaunchedEffect(activeCompareMode) {
        if (activeCompareMode) { singlePlayer.pause(); isPlaying = false }
    }
    LaunchedEffect(displayedRecord?.videoUri, displayedRecord?.id, activeCompareMode) {
        if (activeCompareMode) return@LaunchedEffect
        val rec = displayedRecord
        videoUnavailable = false
        videoAspectRatio = null
        positionMs = 0L
        selectedItemKey = rec?.diagnosis?.focusItem?.key
        if (rec == null || rec.videoUri.isBlank()) {
            singlePlayer.stop(); singlePlayer.clearMediaItems(); return@LaunchedEffect
        }
        runCatching {
            singlePlayer.setMediaItem(MediaItem.fromUri(Uri.parse(rec.videoUri)))
            singlePlayer.prepare()
            singlePlayer.playWhenReady = false
        }.onFailure { videoUnavailable = true }
    }
    LaunchedEffect(isPlaying, videoUnavailable, activeCompareMode) {
        if (isPlaying && !videoUnavailable && !activeCompareMode) {
            while (true) { positionMs = singlePlayer.currentPosition.coerceAtLeast(0L); delay(50L) }
        }
    }

    val pickVideoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        selectedHistoryId = null; isExtracting = true; extractProgress = 0f; extractErrorMessage = null; videoUnavailable = false
        val targetMode = selectedMode; val targetPlayerId = selectedPlayerId
        coroutineScope.launch {
            extractRecordFromVideo(
                context = context, uri = uri, mode = targetMode, playerId = targetPlayerId,
                onProgress = { extractProgress = it },
                onModelMissing = { modelMissing = true; AppToast.show("モデルファイルが見つかりません") },
                onError = { extractErrorMessage = it; AppToast.show(it) },
                onSuccess = { rec ->
                    modelMissing = false; extractErrorMessage = null
                    currentRecordsByMode = currentRecordsByMode + (targetMode to rec)
                    selectedItemKey = rec.diagnosis.focusItem.key
                    AppToast.show("解析が完了しました（${rec.frames.size}フレーム）")
                }
            )
            isExtracting = false
        }
    }

    val pickCompareVideoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        isExtractingCompare = true; compareExtractProgress = 0f; extractErrorMessage = null
        val targetMode = selectedMode
        coroutineScope.launch {
            extractRecordFromVideo(
                context = context, uri = uri, mode = targetMode, playerId = null,
                onProgress = { compareExtractProgress = it },
                onModelMissing = { modelMissing = true; AppToast.show("モデルファイルが見つかりません") },
                onError = { extractErrorMessage = it; AppToast.show(it) },
                onSuccess = { rec ->
                    modelMissing = false; extractErrorMessage = null
                    customCompareRecord = rec; compareMode = true
                    AppToast.show("比較動画を読み込みました（${rec.frames.size}フレーム）")
                }
            )
            isExtractingCompare = false
        }
    }

    fun seekSingle(targetMs: Long) {
        val clamped = targetMs.coerceIn(0L, (displayedRecord?.durationMs ?: 0L).coerceAtLeast(1L))
        positionMs = clamped
        if (!videoUnavailable) { singlePlayer.pause(); singlePlayer.seekTo(clamped) }
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        CompactPlayerSelectorBar(
            players = players, selectedPlayerId = selectedPlayerId, pbBadgeText = null, onPbClick = null,
            onSelectPlayer = { newId ->
                if (newId != selectedPlayerId) {
                    selectedPlayerId = newId; currentRecordsByMode = emptyMap(); customCompareRecord = null
                    selectedHistoryId = null; compareMode = false; extractErrorMessage = null
                }
            }
        )
        FormCheckModeAndPickRow(
            selectedModeIndex = selectedModeIndex, isExtracting = isExtracting,
            onSelectMode = { index, _ ->
                selectedModeIndex = index; customCompareRecord = null
                selectedHistoryId = null; compareMode = false; extractErrorMessage = null
            },
            onPickVideo = { pickVideoLauncher.launch(arrayOf("video/*")) }
        )
        if (modelMissing) {
            FormCheckNoticeBanner("モデルファイルが見つかりません（assets/pose_landmarker_lite.task を配置してください）", isError = true)
        }
        extractErrorMessage?.let { FormCheckNoticeBanner(it, isError = true) }
        if (isExtracting) FormCheckExtractingCard(extractProgress)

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
                singlePlayer = singlePlayer, positionMs = positionMs, isPlaying = isPlaying,
                videoUnavailable = videoUnavailable, videoAspectRatio = videoAspectRatio,
                showSkeleton = showSkeleton, showGhost = showGhost, playbackSpeed = playbackSpeed, isSaving = isSaving,
                compareSeekRequest = compareSeekRequest, selectedItemKey = selectedItemKey,
                onToggleCompare = { compareMode = it },
                onSelectCurrent = { selectedHistoryId = null },
                onSelectHistory = { id -> customCompareRecord = null; selectedHistoryId = id },
                onPickCompareVideo = { pickCompareVideoLauncher.launch(arrayOf("video/*")) },
                onRequestDelete = { deleteTarget = it },
                onCycleSpeed = { speedIndex = (speedIndex + 1) % PLAYBACK_SPEEDS.size },
                onToggleSkeleton = { showSkeleton = !showSkeleton },
                onToggleGhost = { showGhost = !showGhost },
                onSeekSingle = ::seekSingle,
                onTogglePlaySingle = {
                    if (!videoUnavailable) { if (singlePlayer.isPlaying) singlePlayer.pause() else singlePlayer.play() }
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
                },
                onShowReference = { item -> referenceSheetItem = item }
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

    referenceSheetItem?.let { item ->
        val facingRight = remember(leftRecord?.frames, selectedMode) {
            FormCheckReferencePoses.estimateFacingRight(leftRecord?.frames.orEmpty(), selectedMode)
        }
        FormCheckReferenceSheet(
            mode = selectedMode,
            item = item,
            initialFacingRight = facingRight,
            onDismiss = { referenceSheetItem = null }
        )
    }
}

private suspend fun extractRecordFromVideo(
    context: android.content.Context,
    uri: Uri,
    mode: FormCheckMode,
    playerId: Long?,
    onProgress: (Float) -> Unit,
    onModelMissing: () -> Unit,
    onError: (String) -> Unit,
    onSuccess: (FormCheckRecord) -> Unit
) {
    val res = FormCheckPoseExtractor.extract(context, uri) { progress ->
        withContext(Dispatchers.Main.immediate) { onProgress(progress) }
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
                    measuredAt = System.currentTimeMillis(), frames = res.frames, diagnosis = diagnosis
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
    val date = formatPracticeSessionDate(target.measuredAt)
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
    positionMs: Long,
    isPlaying: Boolean,
    videoUnavailable: Boolean,
    videoAspectRatio: Float?,
    showSkeleton: Boolean,
    showGhost: Boolean,
    playbackSpeed: Float,
    isSaving: Boolean,
    compareSeekRequest: CompareSeekRequest?,
    selectedItemKey: String?,
    onToggleCompare: (Boolean) -> Unit,
    onSelectCurrent: () -> Unit,
    onSelectHistory: (Long) -> Unit,
    onPickCompareVideo: () -> Unit,
    onRequestDelete: (FormCheckRecord) -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleSkeleton: () -> Unit,
    onToggleGhost: () -> Unit,
    onSeekSingle: (Long) -> Unit,
    onTogglePlaySingle: () -> Unit,
    onSaveUnsaved: (FormCheckRecord) -> Unit,
    onSelectItem: (itemKey: String, leftMs: Long, rightMs: Long?) -> Unit,
    onShowReference: (FormCheckItemResult) -> Unit
) {
    FormCheckViewAndHistoryRow(
        activeCompareMode = activeCompareMode,
        historyItems = if (activeCompareMode) compareCandidates else historyForSelection,
        selectedHistoryId = if (activeCompareMode) rightCompareRecord?.takeUnless { isCustomRight }?.id else selectedHistoryId,
        isCustomRight = isCustomRight,
        isExtractingCompare = isExtractingCompare,
        hasUnsaved = unsavedCurrent != null,
        onToggleCompare = onToggleCompare,
        onSelectCurrent = onSelectCurrent,
        onSelectHistory = onSelectHistory,
        onPickCompareVideo = onPickCompareVideo,
        onRequestDelete = onRequestDelete
    )

    if (activeCompareMode) {
        FormCheckCompareSection(
            leftRecord = currentLeft, rightRecord = rightCompareRecord, isCustomRight = isCustomRight,
            isExtractingCompare = isExtractingCompare, compareExtractProgress = compareExtractProgress,
            showSkeleton = showSkeleton, playbackSpeed = playbackSpeed, seekRequest = compareSeekRequest,
            onPickCompareVideo = onPickCompareVideo, onCycleSpeed = onCycleSpeed, onToggleSkeleton = onToggleSkeleton
        )
    } else if (displayedRecord != null) {
        if (videoUnavailable) FormCheckNoticeBanner("動画ファイルが見つかりません（骨格データのみ表示）", isError = false)
        val activeFrame = remember(displayedRecord.frames, positionMs) {
            displayedRecord.frames.minByOrNull { kotlin.math.abs(it.timeMs - positionMs) }
        }
        val baselineNoseY = remember(displayedRecord.frames) {
            FormCheckAnalyzer.estimateBaselineNoseY(displayedRecord.frames)
        }
        val facingRight = remember(displayedRecord.frames, displayedRecord.mode) {
            FormCheckReferencePoses.estimateFacingRight(displayedRecord.frames, displayedRecord.mode)
        }
        val targetPhase = remember(displayedRecord.mode, selectedItemKey, displayedRecord.diagnosis.focusItem.key) {
            FormCheckReferencePoses.phaseForItemKey(
                displayedRecord.mode,
                selectedItemKey ?: displayedRecord.diagnosis.focusItem.key
            )
        }
        val ghostFrame = if (showGhost && !isPlaying && activeFrame != null) {
            remember(targetPhase, activeFrame, facingRight) {
                FormCheckReferencePoses.fitReferencePoseToPlayer(
                    reference = FormCheckReferencePoses.referencePoints(targetPhase),
                    playerFrame = activeFrame,
                    facingRight = facingRight
                )
            }
        } else {
            null
        }
        FormCheckPlayerSection(
            exoPlayer = singlePlayer, durationMs = displayedRecord.durationMs.coerceAtLeast(1L),
            positionMs = positionMs, isPlaying = isPlaying, videoUnavailable = videoUnavailable,
            videoAspectRatio = videoAspectRatio, showSkeleton = showSkeleton, showGhost = showGhost,
            ghostPhaseLabel = targetPhase.label, ghostFrame = ghostFrame, playbackSpeed = playbackSpeed,
            activeFrame = activeFrame, baselineNoseY = baselineNoseY,
            canSave = unsavedCurrent != null && selectedHistoryId == null && !isSaving,
            onSeek = onSeekSingle, onTogglePlay = onTogglePlaySingle, onCycleSpeed = onCycleSpeed,
            onToggleSkeleton = onToggleSkeleton, onToggleGhost = onToggleGhost,
            onSave = { unsavedCurrent?.let(onSaveUnsaved) }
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
        },
        onShowReference = onShowReference
    )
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
                    onClick = { if (selectedModeIndex != index) onSelectMode(index, mode) },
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
        ) { Text(text = "動画を選ぶ", maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
private fun FormCheckViewAndHistoryRow(
    activeCompareMode: Boolean,
    historyItems: List<FormCheckRecord>,
    selectedHistoryId: Long?,
    isCustomRight: Boolean,
    isExtractingCompare: Boolean,
    hasUnsaved: Boolean,
    onToggleCompare: (Boolean) -> Unit,
    onSelectCurrent: () -> Unit,
    onSelectHistory: (Long) -> Unit,
    onPickCompareVideo: () -> Unit,
    onRequestDelete: (FormCheckRecord) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
            FilterChip(
                selected = !activeCompareMode,
                onClick = { onToggleCompare(false) },
                label = { Text("1動画", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
            )
            FilterChip(
                selected = activeCompareMode,
                onClick = { onToggleCompare(true) },
                label = { Text("2動画比較", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
            )
        }
        if (historyItems.isNotEmpty() || activeCompareMode) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (activeCompareMode) {
                    FilterChip(
                        selected = isCustomRight,
                        enabled = !isExtractingCompare,
                        onClick = onPickCompareVideo,
                        label = { Text("別動画を選ぶ", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    )
                } else if (hasUnsaved) {
                    FilterChip(
                        selected = selectedHistoryId == null,
                        onClick = onSelectCurrent,
                        label = { Text("今回(未保存)", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    )
                }
                historyItems.forEach { rec ->
                    val date = formatPracticeSessionDate(rec.measuredAt).ifEmpty { "履歴" }
                    val selected = !isCustomRight &&
                        (selectedHistoryId == rec.id || (activeCompareMode && selectedHistoryId == null && rec == historyItems.first()))
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectHistory(rec.id) },
                        label = { Text(date, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    )
                    if (!activeCompareMode && selected) {
                        TextButton(
                            onClick = { onRequestDelete(rec) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) { Text("削除", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FormCheckNoticeBanner(text: String, isError: Boolean) {
    val bg = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val fg = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Surface(shape = RoundedCornerShape(10.dp), color = bg, modifier = Modifier.fillMaxWidth()) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = fg, modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = 8.dp))
    }
}

@Composable
private fun FormCheckExtractingCard(progress: Float) {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(AppSpacing.sm), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
            val percent = (progress * 100f).toInt().coerceIn(0, 100)
            Text("骨格データを解析中… $percent%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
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
                "真横から全身が入るように（60fps撮影がおすすめ・先頭6秒を解析）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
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
    videoAspectRatio: Float?,
    showSkeleton: Boolean,
    showGhost: Boolean,
    ghostPhaseLabel: String,
    ghostFrame: PoseFrame?,
    playbackSpeed: Float,
    activeFrame: PoseFrame?,
    baselineNoseY: Float?,
    canSave: Boolean,
    onSeek: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleSkeleton: () -> Unit,
    onToggleGhost: () -> Unit,
    onSave: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        Box(
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(Color.Black)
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
                    update = { view -> if (view.player !== exoPlayer) view.player = exoPlayer },
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (showSkeleton || ghostFrame != null) {
                SkeletonOverlayCanvas(
                    frame = if (showSkeleton) activeFrame else null,
                    baselineNoseY = if (showSkeleton) baselineNoseY else null,
                    videoAspectRatio = videoAspectRatio,
                    ghostFrame = ghostFrame,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (ghostFrame != null) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.68f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = "緑:自分 / 水色:お手本（$ghostPhaseLabel）",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Text(formatMs(positionMs), style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
            Slider(
                value = positionMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                onValueChange = { onSeek(it.toLong()) },
                valueRange = 0f..durationMs.toFloat(),
                modifier = Modifier.weight(1f)
            )
            Text(formatMs(durationMs), style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton(onClick = { onSeek(positionMs - FRAME_STEP_MS) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp), modifier = Modifier.weight(1f)) {
                Text("-1コマ", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
            Button(onClick = onTogglePlay, enabled = !videoUnavailable, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp), modifier = Modifier.weight(1.2f)) {
                Text(if (isPlaying) "停止" else "再生", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
            FilledTonalButton(onClick = { onSeek(positionMs + FRAME_STEP_MS) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp), modifier = Modifier.weight(1f)) {
                Text("+1コマ", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onCycleSpeed, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp), modifier = Modifier.weight(0.85f)) {
                Text("${playbackSpeed}x", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, maxLines = 1)
            }
            OutlinedButton(onClick = onToggleSkeleton, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp), modifier = Modifier.weight(1f)) {
                Text(if (showSkeleton) "骨格ON" else "骨格OFF", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
            OutlinedButton(onClick = onToggleGhost, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp), modifier = Modifier.weight(1.1f)) {
                Text(if (showGhost) "お手本ON" else "お手本OFF", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
        if (canSave) {
            FilledTonalButton(onClick = onSave, modifier = Modifier.fillMaxWidth()) {
                Text("この解析を保存", style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun SkeletonOverlayCanvas(
    frame: PoseFrame?,
    baselineNoseY: Float?,
    videoAspectRatio: Float?,
    modifier: Modifier = Modifier,
    ghostFrame: PoseFrame? = null
) {
    val lineColor = Color(0xFF4ADE80)
    val jointColor = Color(0xFFFFFFFF)
    val baselineColor = Color(0xFFFACC15).copy(alpha = 0.7f)
    val ghostLineColor = Color(0xAA38BDF8)
    val ghostJointColor = Color(0xCC7DD3FC)

    Canvas(modifier = modifier) {
        val fit = FormCheckCompareLogic.computeVideoFitRect(
            canvasWidth = size.width,
            canvasHeight = size.height,
            videoAspectRatio = videoAspectRatio
        )
        // お手本ゴースト骨格（背面・破線）
        val ghostLandmarks = ghostFrame?.landmarks
        if (ghostLandmarks != null) {
            val ghostDash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            SKELETON_EDGES.forEach { (fromIdx, toIdx) ->
                val a = ghostLandmarks[fromIdx]
                val b = ghostLandmarks[toIdx]
                if (a != null && b != null) {
                    drawLine(
                        color = ghostLineColor,
                        start = Offset(fit.offsetX + a.x * fit.drawWidth, fit.offsetY + a.y * fit.drawHeight),
                        end = Offset(fit.offsetX + b.x * fit.drawWidth, fit.offsetY + b.y * fit.drawHeight),
                        strokeWidth = 4f,
                        cap = StrokeCap.Round,
                        pathEffect = ghostDash
                    )
                }
            }
            ghostLandmarks.forEach { (idx, pt) ->
                val radius = if (idx == FormCheckLandmarks.NOSE) 6f else 3.5f
                drawCircle(
                    color = ghostJointColor,
                    radius = radius,
                    center = Offset(fit.offsetX + pt.x * fit.drawWidth, fit.offsetY + pt.y * fit.drawHeight)
                )
            }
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
        SKELETON_EDGES.forEach { (fromIdx, toIdx) ->
            val a = landmarks[fromIdx]
            val b = landmarks[toIdx]
            if (a != null && b != null) {
                drawLine(
                    color = lineColor,
                    start = Offset(fit.offsetX + a.x * fit.drawWidth, fit.offsetY + a.y * fit.drawHeight),
                    end = Offset(fit.offsetX + b.x * fit.drawWidth, fit.offsetY + b.y * fit.drawHeight),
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
                center = Offset(fit.offsetX + pt.x * fit.drawWidth, fit.offsetY + pt.y * fit.drawHeight)
            )
        }
    }
}
