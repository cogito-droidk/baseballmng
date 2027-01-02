package com.example.baseballscoresheet.ui.practicetools

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.baseballscoresheet.data.FormCheckLandmarks
import com.example.baseballscoresheet.data.PoseFrame
import com.example.baseballscoresheet.data.PosePoint
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * 動画から一定間隔でフレームを抽出し、MediaPipe Pose Landmarker（VIDEO モード）で
 * 軽量な主要関節座標（PoseFrame）をオフライン抽出するヘルパー。
 */
object FormCheckPoseExtractor {
    private const val TAG = "FormCheckPoseExtractor"
    const val MODEL_ASSET_PATH = "pose_landmarker_lite.task"
    private const val FRAME_INTERVAL_MS = 67L // 約15fps
    private const val MAX_FRAMES = 120 // 上限約8秒
    private const val MAX_DURATION_MS = 8_000L
    private const val MAX_FRAME_DIM_PX = 640

    sealed interface ExtractionResult {
        data class Success(
            val frames: List<PoseFrame>,
            val durationMs: Long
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
        onProgress: suspend (Float) -> Unit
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
            landmarker = PoseLandmarker.createFromOptions(context, options)

            val effectiveDuration = durationMs.coerceAtMost(MAX_DURATION_MS)
            val timestamps = buildList {
                var t = 0L
                while (t <= effectiveDuration && size < MAX_FRAMES) {
                    add(t)
                    t += FRAME_INTERVAL_MS
                }
            }
            if (timestamps.isEmpty()) {
                return@withContext ExtractionResult.Error("解析できるフレームがありませんでした")
            }

            val frames = mutableListOf<PoseFrame>()
            var lastTimestampMs = -1L
            timestamps.forEachIndexed { index, timeMs ->
                currentCoroutineContext().ensureActive()
                val safeTimestampMs = if (timeMs <= lastTimestampMs) lastTimestampMs + 1L else timeMs
                lastTimestampMs = safeTimestampMs
                extractSingleFrame(
                    retriever = retriever,
                    landmarker = landmarker,
                    timeMs = timeMs,
                    safeTimestampMs = safeTimestampMs
                )?.let { frames.add(it) }

                val progress = (index + 1).toFloat() / timestamps.size.toFloat()
                withContext(Dispatchers.Main.immediate) {
                    onProgress(progress)
                }
            }

            ExtractionResult.Success(
                frames = frames,
                durationMs = durationMs
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "extract failed", t)
            val causePart = t.cause?.let { cause ->
                " / cause=${cause::class.java.simpleName}: ${cause.message}"
            }.orEmpty()
            val detail = "${t::class.java.simpleName}: ${t.message ?: "詳細不明"}$causePart"
            ExtractionResult.Error("動画の骨格解析に失敗しました（$detail）")
        } finally {
            runCatching { landmarker?.close() }
            runCatching { retriever.release() }
        }
    }

    private fun extractSingleFrame(
        retriever: MediaMetadataRetriever,
        landmarker: PoseLandmarker,
        timeMs: Long,
        safeTimestampMs: Long
    ): PoseFrame? {
        val rawBitmap = retrieveScaledFrame(retriever, timeMs * 1_000L) ?: return null
        var scaledBitmap: Bitmap? = null
        var argbBitmap: Bitmap? = null
        return try {
            val resized = scaleDownIfNeeded(rawBitmap)
            if (resized !== rawBitmap) scaledBitmap = resized
            val prepared = ensureArgb8888(resized)
            if (prepared !== resized) argbBitmap = prepared

            val mpImage = BitmapImageBuilder(prepared).build()
            val result = landmarker.detectForVideo(mpImage, safeTimestampMs)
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

    private fun retrieveScaledFrame(retriever: MediaMetadataRetriever, timeUs: Long): Bitmap? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            retriever.getScaledFrameAtTime(
                timeUs,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                MAX_FRAME_DIM_PX,
                MAX_FRAME_DIM_PX
            ) ?: retriever.getScaledFrameAtTime(
                timeUs,
                MediaMetadataRetriever.OPTION_CLOSEST,
                MAX_FRAME_DIM_PX,
                MAX_FRAME_DIM_PX
            )
        } else {
            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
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
