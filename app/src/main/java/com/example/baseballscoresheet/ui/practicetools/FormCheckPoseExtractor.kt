package com.example.baseballscoresheet.ui.practicetools

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.example.baseballscoresheet.data.FormCheckLandmarks
import com.example.baseballscoresheet.data.PoseFrame
import com.example.baseballscoresheet.data.PosePoint
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * 動画から一定間隔でフレームを抽出し、MediaPipe Pose Landmarker（VIDEO モード）で
 * 軽量な主要関節座標（PoseFrame）をオフライン抽出するヘルパー。
 */
object FormCheckPoseExtractor {
    const val MODEL_ASSET_PATH = "pose_landmarker_lite.task"
    private const val FRAME_INTERVAL_MS = 67L // 約15fps
    private const val MAX_FRAMES = 120 // 上限約8秒
    private const val MAX_DURATION_MS = 8_000L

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
        onProgress: (Float) -> Unit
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
                val bitmap = retriever.getFrameAtTime(
                    timeMs * 1_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                ) ?: retriever.getFrameAtTime(
                    timeMs * 1_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST
                )
                if (bitmap != null) {
                    try {
                        val mpImage = BitmapImageBuilder(bitmap).build()
                        val safeTimestampMs = if (timeMs <= lastTimestampMs) lastTimestampMs + 1L else timeMs
                        lastTimestampMs = safeTimestampMs
                        val result = landmarker.detectForVideo(mpImage, safeTimestampMs)
                        val person = result.landmarks().firstOrNull()
                        if (person != null) {
                            val filtered = buildMap<Int, PosePoint> {
                                for (idx in FormCheckLandmarks.KEY_INDICES) {
                                    val lm = person.getOrNull(idx) ?: continue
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
                            if (filtered.isNotEmpty()) {
                                frames.add(PoseFrame(timeMs = timeMs, landmarks = filtered))
                            }
                        }
                    } finally {
                        if (!bitmap.isRecycled) {
                            bitmap.recycle()
                        }
                    }
                }
                onProgress((index + 1).toFloat() / timestamps.size.toFloat())
            }

            ExtractionResult.Success(
                frames = frames,
                durationMs = durationMs
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            ExtractionResult.Error("動画の骨格解析に失敗しました。別の動画でお試しください")
        } finally {
            runCatching { landmarker?.close() }
            runCatching { retriever.release() }
        }
    }
}
