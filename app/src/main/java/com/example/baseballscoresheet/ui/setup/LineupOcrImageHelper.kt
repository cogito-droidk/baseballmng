package com.example.baseballscoresheet.ui.setup

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import com.google.mlkit.vision.text.Text
import java.io.File

internal const val OCR_MAX_DIMENSION_PX = 2048

internal data class DecodedOcrImage(
    val bitmap: Bitmap,
    val rotationDegrees: Int
)

internal fun decodeSampledBitmapForOcr(
    context: Context,
    uri: Uri,
    maxDimensionPx: Int = OCR_MAX_DIMENSION_PX
): DecodedOcrImage? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val srcW = info.size.width
            val srcH = info.size.height
            val maxSide = maxOf(srcW, srcH)
            if (maxSide > maxDimensionPx && srcW > 0 && srcH > 0) {
                val scale = maxDimensionPx.toFloat() / maxSide.toFloat()
                val targetW = (srcW * scale).toInt().coerceAtLeast(1)
                val targetH = (srcH * scale).toInt().coerceAtLeast(1)
                decoder.setTargetSize(targetW, targetH)
            }
        }
        return DecodedOcrImage(bitmap = bitmap, rotationDegrees = 0)
    }

    val tempFile = File.createTempFile("ocr_pick_", ".tmp", context.cacheDir)
    try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            tempFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: return null

        val orientation = runCatching {
            ExifInterface(tempFile.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val rotationDegrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(tempFile.absolutePath, bounds)
        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        if (srcW <= 0 || srcH <= 0) return null
        var sampleSize = 1
        while (srcW / sampleSize > maxDimensionPx || srcH / sampleSize > maxDimensionPx) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = BitmapFactory.decodeFile(tempFile.absolutePath, decodeOpts) ?: return null
        return DecodedOcrImage(bitmap = bitmap, rotationDegrees = rotationDegrees)
    } finally {
        runCatching { tempFile.delete() }
    }
}

/**
 * 紙面の影や照明ムラを除去し、薄い鉛筆・ボールペン文字のコントラストを強調した OCR 用ビットマップを生成する。
 */
internal fun enhanceBitmapForOcr(source: Bitmap): Bitmap {
    val width = source.width
    val height = source.height
    if (width <= 0 || height <= 0) return source

    val argbSource = if (source.config == Bitmap.Config.ARGB_8888) {
        source
    } else {
        source.copy(Bitmap.Config.ARGB_8888, false) ?: return source
    }

    val downW = (width / 24).coerceAtLeast(8)
    val downH = (height / 24).coerceAtLeast(8)
    val tinyBg = Bitmap.createScaledBitmap(argbSource, downW, downH, true)
    val bgBitmap = Bitmap.createScaledBitmap(tinyBg, width, height, true)
    if (tinyBg !== bgBitmap) {
        tinyBg.recycle()
    }

    val totalPixels = width * height
    val srcPixels = IntArray(totalPixels)
    val bgPixels = IntArray(totalPixels)
    argbSource.getPixels(srcPixels, 0, width, 0, 0, width, height)
    bgBitmap.getPixels(bgPixels, 0, width, 0, 0, width, height)
    bgBitmap.recycle()
    if (argbSource !== source) {
        argbSource.recycle()
    }

    val outPixels = IntArray(totalPixels)
    val lowClip = 95
    val highClip = 238
    val span = (highClip - lowClip).coerceAtLeast(1)

    for (i in 0 until totalPixels) {
        val sp = srcPixels[i]
        val bp = bgPixels[i]
        val sr = (sp ushr 16) and 0xFF
        val sg = (sp ushr 8) and 0xFF
        val sb = sp and 0xFF
        val br = (bp ushr 16) and 0xFF
        val bg = (bp ushr 8) and 0xFF
        val bb = bp and 0xFF

        val srcLuma = (77 * sr + 150 * sg + 29 * sb) ushr 8
        val bgLuma = ((77 * br + 150 * bg + 29 * bb) ushr 8).coerceAtLeast(1)
        val normalized = ((srcLuma * 255) / bgLuma).coerceIn(0, 255)
        val stretched = (((normalized - lowClip) * 255) / span).coerceIn(0, 255)
        outPixels[i] = (0xFF shl 24) or (stretched shl 16) or (stretched shl 8) or stretched
    }

    return Bitmap.createBitmap(outPixels, width, height, Bitmap.Config.ARGB_8888)
}

internal fun extractOcrTextBoxes(visionText: Text): List<OcrTextBox> {
    val boxes = mutableListOf<OcrTextBox>()
    for (block in visionText.textBlocks) {
        for (line in block.lines) {
            if (line.elements.size >= 2) {
                for (el in line.elements) {
                    val rect = el.boundingBox ?: continue
                    boxes.add(
                        OcrTextBox(
                            text = el.text,
                            left = rect.left.toFloat(),
                            top = rect.top.toFloat(),
                            right = rect.right.toFloat(),
                            bottom = rect.bottom.toFloat()
                        )
                    )
                }
            } else {
                val rect = line.boundingBox ?: continue
                boxes.add(
                    OcrTextBox(
                        text = line.text,
                        left = rect.left.toFloat(),
                        top = rect.top.toFloat(),
                        right = rect.right.toFloat(),
                        bottom = rect.bottom.toFloat()
                    )
                )
            }
        }
    }
    return boxes
}

internal fun formatRawOcrText(visionText: Text, maxChars: Int = 2000): String {
    val lines = visionText.textBlocks
        .flatMap { it.lines }
        .map { it.text.trim() }
        .filter { it.isNotBlank() }
    if (lines.isEmpty()) return ""
    val joined = lines.joinToString("\n")
    return if (joined.length > maxChars) {
        joined.take(maxChars) + "\n...(省略)"
    } else {
        joined
    }
}
