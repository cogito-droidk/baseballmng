package com.example.baseballscoresheet.ui.drill

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import com.example.baseballscoresheet.ui.icons.outlined.Image
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.baseballscoresheet.util.SecurityUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object DrillImageLoader {
    private val cacheMaxSizeKb: Int =
        ((Runtime.getRuntime().maxMemory() / 1024L) / 8L).toInt().coerceIn(4 * 1024, 32 * 1024)

    private val memoryCache: LruCache<String, Bitmap> = object : LruCache<String, Bitmap>(cacheMaxSizeKb) {
        override fun sizeOf(key: String, bitmap: Bitmap): Int {
            return (bitmap.byteCount / 1024).coerceAtLeast(1)
        }
    }

    suspend fun loadBitmap(context: Context, pathOrUri: String, reqWidth: Int = 800, reqHeight: Int = 800): Bitmap? = withContext(Dispatchers.IO) {
        if (pathOrUri.isBlank()) return@withContext null

        val cacheKey = "$pathOrUri:${reqWidth}x$reqHeight"
        memoryCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return@withContext cached
            memoryCache.remove(cacheKey)
        }

        try {
            val bitmap = if (pathOrUri.startsWith("content://")) {
                val uri = Uri.parse(pathOrUri)
                decodeSampledBitmapFromStream(context, uri, reqWidth, reqHeight)
            } else {
                val rawPath = if (pathOrUri.startsWith("file://")) {
                    Uri.parse(pathOrUri).path.orEmpty()
                } else {
                    pathOrUri
                }
                if (rawPath.isBlank()) {
                    null
                } else {
                    val file = File(rawPath)
                    if (SecurityUtils.isWithinDirectory(context.filesDir, file) && file.exists() && file.isFile) {
                        decodeSampledBitmapFromFile(file, reqWidth, reqHeight)
                    } else {
                        null
                    }
                }
            }

            if (bitmap != null) {
                memoryCache.put(cacheKey, bitmap)
            }
            bitmap
        } catch (_: OutOfMemoryError) {
            memoryCache.evictAll()
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeSampledBitmapFromFile(file: File, reqWidth: Int, reqHeight: Int): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        options.inSampleSize = calculateInSampleSize(options, reqWidth, reqHeight)
        options.inJustDecodeBounds = false
        val decoded = BitmapFactory.decodeFile(file.absolutePath, options) ?: return null
        val degrees = readExifRotationDegrees(file.absolutePath)
        return rotateBitmapIfNeeded(decoded, degrees)
    }

    private fun decodeSampledBitmapFromStream(context: Context, uri: Uri, reqWidth: Int, reqHeight: Int): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        }

        options.inSampleSize = calculateInSampleSize(options, reqWidth, reqHeight)
        options.inJustDecodeBounds = false

        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return null
        val degrees = readExifRotationDegrees(context, uri)
        return rotateBitmapIfNeeded(decoded, degrees)
    }

    internal fun readExifRotationDegrees(filePath: String): Int {
        return runCatching {
            val exif = android.media.ExifInterface(filePath)
            exifOrientationToDegrees(
                exif.getAttributeInt(
                    android.media.ExifInterface.TAG_ORIENTATION,
                    android.media.ExifInterface.ORIENTATION_NORMAL
                )
            )
        }.getOrDefault(0)
    }

    internal fun readExifRotationDegrees(context: Context, uri: Uri): Int {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = android.media.ExifInterface(stream)
                exifOrientationToDegrees(
                    exif.getAttributeInt(
                        android.media.ExifInterface.TAG_ORIENTATION,
                        android.media.ExifInterface.ORIENTATION_NORMAL
                    )
                )
            } ?: 0
        }.getOrDefault(0)
    }

    internal fun exifOrientationToDegrees(orientation: Int): Int = when (orientation) {
        android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90
        android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180
        android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270
        else -> 0
    }

    internal fun rotateBitmapIfNeeded(bitmap: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return bitmap
        val matrix = android.graphics.Matrix().apply { postRotate(degrees.toFloat()) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) {
            bitmap.recycle()
        }
        return rotated
    }

    internal fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
        return calculateInSampleSize(options.outWidth, options.outHeight, reqWidth, reqHeight)
    }

    internal fun calculateInSampleSize(rawWidth: Int, rawHeight: Int, reqWidth: Int, reqHeight: Int): Int {
        if (rawWidth <= 0 || rawHeight <= 0 || reqWidth <= 0 || reqHeight <= 0) return 1
        var inSampleSize = 1
        while (rawHeight / inSampleSize > reqHeight || rawWidth / inSampleSize > reqWidth) {
            inSampleSize *= 2
        }
        return inSampleSize
    }
}

@Composable
fun DrillImage(
    pathOrUri: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val context = LocalContext.current
    var bitmap by remember(pathOrUri) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(pathOrUri) { mutableStateOf(true) }

    LaunchedEffect(pathOrUri) {
        isLoading = true
        bitmap = DrillImageLoader.loadBitmap(context, pathOrUri)
        isLoading = false
    }

    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        contentAlignment = Alignment.Center
    ) {
        val currentBitmap = bitmap
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        } else if (currentBitmap != null) {
            Image(
                bitmap = currentBitmap.asImageBitmap(),
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Image,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(32.dp)
                )
            }
        }
    }
}

@Composable
fun DrillImageZoomDialog(
    pathOrUri: String,
    onDismiss: () -> Unit
) {
    var scale by remember(pathOrUri) { mutableStateOf(1f) }
    var offset by remember(pathOrUri) { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
        ) {
            var containerSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { containerSize = it }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 5f)
                            scale = newScale
                            if (newScale > 1f) {
                                val maxX = ((containerSize.width * (newScale - 1f)) / 2f).coerceAtLeast(0f)
                                val maxY = ((containerSize.height * (newScale - 1f)) / 2f).coerceAtLeast(0f)
                                offset = Offset(
                                    x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                                    y = (offset.y + pan.y).coerceIn(-maxY, maxY)
                                )
                            } else {
                                offset = Offset.Zero
                            }
                        }
                    }
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    ),
                contentAlignment = Alignment.Center
            ) {
                DrillImage(
                    pathOrUri = pathOrUri,
                    contentDescription = "拡大画像",
                    modifier = Modifier.fillMaxWidth().fillMaxHeight(0.85f),
                    contentScale = ContentScale.Fit
                )
            }

            // 閉じるボタン
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(50))
            ) {
                Icon(Icons.Outlined.Close, contentDescription = "閉じる", tint = Color.White)
            }
        }
    }
}