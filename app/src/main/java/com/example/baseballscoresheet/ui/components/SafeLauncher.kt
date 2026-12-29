package com.example.baseballscoresheet.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.result.ActivityResultLauncher

/**
 * ActivityResultLauncher.launch を安全に呼び出し、対応アプリ不在・権限例外でクラッシュしないようにする。
 */
fun <I> ActivityResultLauncher<I>.safeLaunch(
    input: I,
    @Suppress("UNUSED_PARAMETER") context: Context,
    fallbackMessage: String = "対応するアプリが見つかりません"
): Boolean {
    return try {
        launch(input)
        true
    } catch (_: ActivityNotFoundException) {
        AppToast.show(fallbackMessage)
        false
    } catch (_: SecurityException) {
        AppToast.show(fallbackMessage)
        false
    }
}

/**
 * OutOfMemoryError を捕捉して安全に Bitmap を生成する。失敗時は null を返す。
 */
fun safeCreateBitmap(
    width: Int,
    height: Int,
    config: Bitmap.Config = Bitmap.Config.ARGB_8888,
    maxDimensionPx: Int = 8192
): Bitmap? {
    val safeW = width.coerceIn(1, maxDimensionPx.coerceAtLeast(1))
    val safeH = height.coerceIn(1, maxDimensionPx.coerceAtLeast(1))
    return try {
        Bitmap.createBitmap(safeW, safeH, config)
    } catch (_: OutOfMemoryError) {
        null
    }
}
