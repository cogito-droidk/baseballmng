package com.example.baseballscoresheet.ui.components

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

/**
 * 投球カウント・スコア記録で共通利用する触覚フィードバック（バイブレーション）ヘルパー。
 * 操作ごとに識別しやすい振動パターンを発生させ、画面を見ずに操作できたか確信を持てるようにする。
 */
class PitchHaptics(
    private val vibrator: Vibrator?,
    private val isEnabled: () -> Boolean
) {
    fun vibratePattern(timings: LongArray, amplitudes: IntArray) {
        if (!isEnabled()) return
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(timings, -1)
            }
        }
    }

    /** ストライク：非対称の2回振動（ピッ・ピィー） */
    fun vibrateStrike() {
        vibratePattern(longArrayOf(0, 70, 80, 180), intArrayOf(0, 255, 0, 255))
    }

    /** ボール：等間隔の2回振動（ピピッ） */
    fun vibrateBall() {
        vibratePattern(longArrayOf(0, 100, 100, 100), intArrayOf(0, 255, 0, 255))
    }

    /** ファウル：非対称の2回振動（ピィー・ピッ） */
    fun vibrateFoul() {
        vibratePattern(longArrayOf(0, 220, 80, 70), intArrayOf(0, 255, 0, 255))
    }

    /** アウト：強めの2回振動（ブーブー） */
    fun vibrateOut() {
        vibratePattern(longArrayOf(0, 300, 150, 300), intArrayOf(0, 255, 0, 255))
    }

    /** 次打者：短＋長（ピッ・ブー） */
    fun vibrateNextBatter() {
        vibratePattern(longArrayOf(0, 100, 100, 300), intArrayOf(0, 255, 0, 255))
    }

    /** 取り消し（Undo）：3回短振動（ピピピッ） */
    fun vibrateUndo() {
        vibratePattern(longArrayOf(0, 80, 80, 80, 80, 80), intArrayOf(0, 255, 0, 255, 0, 255))
    }

    /** 球数・時間制限警告：長振動×3 */
    fun vibrateLimitWarning() {
        vibratePattern(longArrayOf(0, 500, 250, 500, 250, 500), intArrayOf(0, 255, 0, 255, 0, 255))
    }

    companion object {
        fun resolveVibrator(context: Context): Vibrator? {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }
    }
}

@Composable
fun rememberPitchHaptics(isEnabled: () -> Boolean): PitchHaptics {
    val context = LocalContext.current
    val currentEnabled by rememberUpdatedState(isEnabled)
    return remember(context) {
        PitchHaptics(
            vibrator = PitchHaptics.resolveVibrator(context),
            isEnabled = { currentEnabled() }
        )
    }
}
