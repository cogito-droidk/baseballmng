package com.example.baseballscoresheet.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 試合カウント・審判用の「枠付き BSO（3・2・2）ボード」モノクロ線画アイコン。
 * [Icon] の tint に追従してライト／ダーク双方で見やすく描画される。
 */
val BsoBoardIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "BsoBoard",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // 外枠（角丸ボード）
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(5.4f, 2.8f)
            lineTo(18.6f, 2.8f)
            arcTo(3.2f, 3.2f, 0f, false, true, 21.8f, 6.0f)
            lineTo(21.8f, 18.0f)
            arcTo(3.2f, 3.2f, 0f, false, true, 18.6f, 21.2f)
            lineTo(5.4f, 21.2f)
            arcTo(3.2f, 3.2f, 0f, false, true, 2.2f, 18.0f)
            lineTo(2.2f, 6.0f)
            arcTo(3.2f, 3.2f, 0f, false, true, 5.4f, 2.8f)
            close()
        }

        fun addDot(cx: Float, cy: Float, r: Float = 1.7f) {
            path(
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(cx - r, cy)
                arcTo(r, r, 0f, true, false, cx + r, cy)
                arcTo(r, r, 0f, true, false, cx - r, cy)
                close()
            }
        }

        // B: 3 dots
        addDot(7.0f, 7.5f)
        addDot(12.0f, 7.5f)
        addDot(17.0f, 7.5f)
        // S: 2 dots
        addDot(7.0f, 12.0f)
        addDot(12.0f, 12.0f)
        // O: 2 dots
        addDot(7.0f, 16.5f)
        addDot(12.0f, 16.5f)
    }.build()
}
