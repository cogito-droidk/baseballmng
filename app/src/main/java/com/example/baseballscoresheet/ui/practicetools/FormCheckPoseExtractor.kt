package com.example.baseballscoresheet.ui.practicetools

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.baseballscoresheet.data.FormCheckLandmarks
import com.example.baseballscoresheet.data.FormCheckMode
import com.example.baseballscoresheet.data.FormCheckTrailLogic
import com.example.baseballscoresheet.data.PoseFrame
import com.example.baseballscoresheet.data.PosePoint
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * 動画からフレームを抽出し、MediaPipe Pose Landmarker（VIDEO モード）で
 * 軽量な主要関節座標（PoseFrame）をオフライン抽出するヘルパー。
 * 6秒超の動画は 2段階スキャン（高速探索 → 本番区間30fps解析）を行う。
 */
object FormCheckPoseExtractor {
    private const val TAG = "FormCheckPoseExtractor"
    const val MODEL_ASSET_PATH = "pose_landmarker_lite.task"
    private const val FRAME_INTERVAL_MS = 33L // 約30fps
    private const val MAX_SINGLE_STAGE_FRAMES = 185 // 6秒÷33ms
    private const val MAX_FRAME_DIM_PX = 480
    private const val COARSE_PROGRESS_WEIGHT = 0.35f

    sealed interface ExtractionResult {
        data class Success(
            val frames: List<PoseFrame>,
            val durationMs: Long,
            val clipStartMs: Long = 0L,
            val clipEndMs: Long = 0L,
            val peakActionMs: Long? = null
        ) : ExtractionResult

        data object ModelMissing : ExtractionResult
        data class Error(val message: String) : ExtractionResult
    }

    /** アセットに pose_landmarker_lite.task が配置されているか確認する。 */
    fun hasModelAsset(context: Context): Boolean = runCatching {
        context.assets.open(MODEL_ASSET_PATH).use { true }
    }.getOrDefault(false)

    suspend fun extract(
        context: Context,
        videoUri: Uri,
        mode: FormCheckMode,
        onProgress: suspend (progress: Float, stageLabel: String) -> Unit
    ): ExtractionResult = withContext(Dispatchers.Default) {
        if (!hasModelAsset(context)) {
            return@withContext ExtractionResult.ModelMissing
        }

        val retriever = MediaMetadataRetriever()
        var landmarker: PoseLandmarker? = null
        try {
            retriever.setDataSource(context, videoUri)
            val durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L

            if (durationMs <= 0L) {
                return@withContext ExtractionResult.Error("動画の長さを取得できませんでした")
            }

            if (durationMs <= FormCheckTrailLogic.AUTO_TRIM_THRESHOLD_MS) {
                landmarker = createLandmarker(context)
                val frames = scanRange(
                    retriever = retriever,
                    landmarker = landmarker,
                    startMs = 0L,
                    endMs = durationMs,
                    intervalMs = FRAME_INTERVAL_MS,
                    maxFrames = MAX_SINGLE_STAGE_FRAMES,
                    useClosestSync = false,
                    progressStart = 0f,
                    progressEnd = 1f,
                    stageLabel = "骨格データを30fps解析中…",
                    onProgress = onProgress
                )
                return@withContext ExtractionResult.Success(
                    frames = frames,
                    durationMs = durationMs,
                    clipStartMs = 0L,
                    clipEndMs = durationMs,
                    peakActionMs = null
                )
            }

            // ステップ 1/2: 動画全体（上限60秒）を280ms刻み・OPTION_CLOSEST_SYNCで高速スキャン
            landmarker = createLandmarker(context)
            val coarseEndMs = durationMs.coerceAtMost(FormCheckTrailLogic.COARSE_SCAN_MAX_DURATION_MS)
            val coarseFrames = scanRange(
                retriever = retriever,
                landmarker = landmarker,
                startMs = 0L,
                endMs = coarseEndMs,
                intervalMs = FormCheckTrailLogic.COARSE_SCAN_INTERVAL_MS,
                maxFrames = 220,
                useClosestSync = true,
                progressStart = 0f,
                progressEnd = COARSE_PROGRESS_WEIGHT,
                stageLabel = "ステップ 1/2: 動画全体から本番の動きを探索中…",
                onProgress = onProgress
            )
            runCatching { landmarker.close() }
            landmarker = null

            val window = FormCheckTrailLogic.computeAutoTrimWindow(coarseFrames, durationMs, mode)
            val startSec = String.format(Locale.US, "%.1f", window.startMs / 1000.0)
            val endSec = String.format(Locale.US, "%.1f", window.endMs / 1000.0)

            // ステップ 2/2: MediaPipe VIDEO の単調増加制約のため再生成して本番区間のみ30fps解析
            landmarker = createLandmarker(context)
            val fineFrames = scanRange(
                retriever = retriever,
                landmarker = landmarker,
                startMs = window.startMs,
                endMs = window.endMs,
                intervalMs = FRAME_INTERVAL_MS,
                maxFrames = MAX_SINGLE_STAGE_FRAMES,
                useClosestSync = false,
                progressStart = COARSE_PROGRESS_WEIGHT,
                progressEnd = 1f,
                stageLabel = "ステップ 2/2: 本番区間（${startSec}s〜${endSec}s）を30fps解析中…",
                onProgress = onProgress
            )

            ExtractionResult.Success(
                frames = fineFrames,
                durationMs = durationMs,
                clipStartMs = window.startMs,
                clipEndMs = window.endMs,
                peakActionMs = window.peakMs
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "extract failed", t)
            ExtractionResult.Error("動画の骨格解析に失敗しました。別の動画でお試しください")
        } finally {
            runCatching { landmarker?.close() }
            runCatching { retriever.release() }
        }
    }

    private fun createLandmarker(context: Context): PoseLandmarker {
        val baseOptions = BaseOptions.builder()
            .setDelegate(Delegate.CPU)
            .setModelAssetPath(MODEL_ASSET_PATH)
            .build()
        val options = PoseLandmarker.PoseLandmarkerOptions.builder()
            .setBaseOptions(baseOptions)
            .setRunningMode(RunningMode.VIDEO)
            .setNumPoses(1)
            .setMinPoseDetectionConfidence(0.45f)
            .setMinPosePresenceConfidence(0.45f)
            .setMinTrackingConfidence(0.45f)
            .build()
        return PoseLandmarker.createFromOptions(context, options)
    }

    private suspend fun scanRange(
        retriever: MediaMetadataRetriever,
        landmarker: PoseLandmarker,
        startMs: Long,
        endMs: Long,
        intervalMs: Long,
        maxFrames: Int,
        useClosestSync: Boolean,
        progressStart: Float,
        progressEnd: Float,
        stageLabel: String,
        onProgress: suspend (progress: Float, stageLabel: String) -> Unit
    ): List<PoseFrame> {
        val timestamps = buildList {
            var t = startMs.coerceAtLeast(0L)
            val safeEnd = endMs.coerceAtLeast(t)
            while (t <= safeEnd && size < maxFrames) {
                add(t)
                t += intervalMs
            }
        }
        if (timestamps.isEmpty()) return emptyList()

        val frames = mutableListOf<PoseFrame>()
        var lastMpTimestampMs = -1L
        val span = (progressEnd - progressStart).coerceAtLeast(0f)
        timestamps.forEachIndexed { index, timeMs ->
            currentCoroutineContext().ensureActive()
            val safeMpTimestampMs = if (timeMs <= lastMpTimestampMs) lastMpTimestampMs + 1L else timeMs
            lastMpTimestampMs = safeMpTimestampMs
            extractSingleFrame(
                retriever = retriever,
                landmarker = landmarker,
                timeMs = timeMs,
                mpTimestampMs = safeMpTimestampMs,
                useClosestSync = useClosestSync
            )?.let { frames.add(it) }

            val localRatio = (index + 1).toFloat() / timestamps.size.toFloat()
            val totalProgress = (progressStart + span * localRatio).coerceIn(0f, 1f)
            withContext(Dispatchers.Main.immediate) {
                onProgress(totalProgress, stageLabel)
            }
        }
        return frames
    }

    private fun extractSingleFrame(
        retriever: MediaMetadataRetriever,
        landmarker: PoseLandmarker,
        timeMs: Long,
        mpTimestampMs: Long,
        useClosestSync: Boolean
    ): PoseFrame? {
        val rawBitmap = retrieveScaledFrame(retriever, timeMs * 1_000L, useClosestSync) ?: return null
        var scaledBitmap: Bitmap? = null
        var argbBitmap: Bitmap? = null
        return try {
            val resized = scaleDownIfNeeded(rawBitmap)
            if (resized !== rawBitmap) scaledBitmap = resized
            val prepared = ensureArgb8888(resized)
            if (prepared !== resized) argbBitmap = prepared

            val mpImage = BitmapImageBuilder(prepared).build()
            val result = landmarker.detectForVideo(mpImage, mpTimestampMs)
            val person = result.landmarks().firstOrNull() ?: return null
            val filtered = buildMap<Int, PosePoint> {
                for (idx in FormCheckLandmarks.KEY_INDICES) {
                    val lm = person.getOrNull(idx)
                    if (lm != null) {
                        put(
                            idx,
                            PosePoint(
                                x = lm.x(),
                                y = lm.y(),
                                visibility = lm.visibility().orElse(1f)
                            )
                        )
                    }
                }
            }
            if (filtered.isNotEmpty()) PoseFrame(timeMs = timeMs, landmarks = filtered) else null
        } finally {
            recycleSafely(argbBitmap)
            if (scaledBitmap !== argbBitmap) recycleSafely(scaledBitmap)
            if (rawBitmap !== scaledBitmap && rawBitmap !== argbBitmap) recycleSafely(rawBitmap)
        }
    }

    private fun retrieveScaledFrame(
        retriever: MediaMetadataRetriever,
        timeUs: Long,
        useClosestSync: Boolean
    ): Bitmap? {
        val option = if (useClosestSync) {
            MediaMetadataRetriever.OPTION_CLOSEST_SYNC
        } else {
            MediaMetadataRetriever.OPTION_CLOSEST
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            retriever.getScaledFrameAtTime(timeUs, option, MAX_FRAME_DIM_PX, MAX_FRAME_DIM_PX)
        } else {
            retriever.getFrameAtTime(timeUs, option)
        }
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap): Bitmap {
        val maxDim = maxOf(bitmap.width, bitmap.height)
        if (maxDim <= MAX_FRAME_DIM_PX || maxDim <= 0) return bitmap
        val ratio = MAX_FRAME_DIM_PX.toFloat() / maxDim.toFloat()
        val dstW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val dstH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, dstW, dstH, true)
    }

    private fun ensureArgb8888(bitmap: Bitmap): Bitmap {
        if (bitmap.config == Bitmap.Config.ARGB_8888) return bitmap
        return bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: bitmap
    }

    private fun recycleSafely(bitmap: Bitmap?) {
        if (bitmap != null && !bitmap.isRecycled) {
            bitmap.recycle()
        }
    }
}
