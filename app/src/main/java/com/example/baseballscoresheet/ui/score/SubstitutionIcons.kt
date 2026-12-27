package com.example.baseballscoresheet.ui.score

import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path

/**
 * 代打アクション用の野球バットアイコン（24x24 アウトライン調）。
 */
internal val BaseballBatIcon: ImageVector by lazy {
    materialIcon(name = "Custom.BaseballBat") {
        // バット本体（右上バレル → 左下グリップ）
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(19.6f, 4.4f)
            curveTo(20.6f, 5.4f, 20.6f, 7.0f, 19.6f, 8.0f)
            lineTo(13.2f, 14.4f)
            lineTo(9.0f, 18.0f)
            lineTo(6.0f, 15.0f)
            lineTo(9.6f, 10.8f)
            lineTo(16.0f, 4.4f)
            curveTo(17.0f, 3.4f, 18.6f, 3.4f, 19.6f, 4.4f)
            close()
        }
        // グリップエンド（ノブ）
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(6.0f, 15.0f)
            lineTo(4.2f, 16.8f)
            moveTo(9.0f, 18.0f)
            lineTo(7.2f, 19.8f)
            moveTo(4.2f, 16.8f)
            lineTo(7.2f, 19.8f)
        }
        // バットのテープ位置ライン
        materialPath {
            moveTo(10.0f, 11.4f)
            lineTo(12.6f, 14.0f)
            lineTo(11.6f, 15.0f)
            lineTo(9.0f, 12.4f)
            close()
        }
    }
}

/**
 * 守備交代・守備位置変更用の野球グローブアイコン（24x24 アウトライン調）。
 */
internal val BaseballGloveIcon: ImageVector by lazy {
    materialIcon(name = "Custom.BaseballGlove") {
        // グローブ外周（4本指＋親指＋手首カフ）
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(7.0f, 20.0f)
            lineTo(7.0f, 16.5f)
            lineTo(4.6f, 13.0f)
            curveTo(3.9f, 12.0f, 4.1f, 10.6f, 5.1f, 10.0f)
            curveTo(6.0f, 9.4f, 7.1f, 9.8f, 7.7f, 10.7f)
            lineTo(8.3f, 7.0f)
            curveTo(8.5f, 5.6f, 9.6f, 4.6f, 11.0f, 4.6f)
            curveTo(12.0f, 4.6f, 12.9f, 5.1f, 13.4f, 5.9f)
            curveTo(14.1f, 4.7f, 15.7f, 4.4f, 16.9f, 5.1f)
            curveTo(18.0f, 5.8f, 18.5f, 7.1f, 18.1f, 8.3f)
            lineTo(18.6f, 8.6f)
            curveTo(19.6f, 9.2f, 20.0f, 10.6f, 19.4f, 11.8f)
            lineTo(17.0f, 16.5f)
            lineTo(17.0f, 20.0f)
            close()
        }
        // ポケット（捕球面）と指ライン
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.6f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(10.0f, 15.5f)
            curveTo(11.3f, 14.3f, 12.9f, 14.3f, 14.2f, 15.5f)
            moveTo(13.4f, 6.0f)
            lineTo(12.7f, 10.5f)
            moveTo(16.0f, 7.2f)
            lineTo(15.2f, 11.0f)
            moveTo(9.2f, 10.0f)
            curveTo(10.3f, 9.2f, 11.6f, 9.2f, 12.7f, 10.0f)
        }
    }
}
