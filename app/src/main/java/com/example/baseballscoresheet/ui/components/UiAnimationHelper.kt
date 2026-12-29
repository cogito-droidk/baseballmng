package com.example.baseballscoresheet.ui.components

import android.animation.ValueAnimator
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalInspectionMode

/**
 * 「見る・振り返る」系 UI のアニメーション安全ガード・共通イージング定義。
 *
 * - Android 開発者向けオプション等でアニメーションが無効化されている端末
 *   （[ValueAnimator.areAnimatorsEnabled] == false）では即 `1f` にフォールバックする。
 * - Preview / Inspection 環境でも即 `1f` を返す。
 * - PNG / 画像エクスポート等の静的描画関数には `animationProgress: Float = 1f` を渡して固定する。
 */
object UiAnimationHelper {

    const val DURATION_RADAR_MS = 550
    const val DURATION_ROSTER_GAUGE_MS = 500
    const val DURATION_QUEST_BAR_MS = 500
    const val DURATION_SPLIT_CHART_MS = 500
    const val DURATION_SIMULATOR_MS = 400
    const val DURATION_PITCH_GAUGE_MS = 300

    /**
     * 現在環境でアニメーションを再生してよいか判定する。
     */
    fun areAnimatorsEnabled(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ValueAnimator.areAnimatorsEnabled()
            } else {
                true
            }
        } catch (_: Throwable) {
            // JVM単体テスト環境など android.animation がスタブの場合
            false
        }
    }

    /**
     * 標準の減速イージング付き TweenSpec を返す。
     */
    fun standardTween(durationMillis: Int): AnimationSpec<Float> {
        return tween(
            durationMillis = durationMillis,
            easing = FastOutSlowInEasing
        )
    }

    /**
     * 達成済みバッジ等向けの控えめなスプリング。
     */
    fun gentlePopSpring(): AnimationSpec<Float> {
        return spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        )
    }
}

/**
 * キー変更時に `0f -> 1f` へ1回だけアニメーションする進捗値を返す。
 * アニメーション無効端末または InspectionMode では常に `1f`。
 */
@Composable
fun rememberEnterProgress(
    key: Any? = Unit,
    durationMillis: Int = UiAnimationHelper.DURATION_ROSTER_GAUGE_MS,
    delayMillis: Int = 0
): Float {
    val isInspection = LocalInspectionMode.current
    val enabled = !isInspection && UiAnimationHelper.areAnimatorsEnabled()
    val progress = remember(key, enabled) {
        Animatable(if (enabled) 0f else 1f)
    }
    LaunchedEffect(key, enabled) {
        if (!enabled) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = durationMillis,
                    delayMillis = delayMillis,
                    easing = FastOutSlowInEasing
                )
            )
        }
    }
    return progress.value
}

/**
 * 画面生存中（スクロール再利用をまたいで）に1回だけ `0f -> 1f` へ再生する進捗値を返す。
 * `LazyColumn` / `LazyVerticalGrid` 内で再スクロール時に伸び直す暴発を防止する。
 */
@Composable
fun rememberOneShotProgress(
    playKey: Any? = Unit,
    durationMillis: Int = UiAnimationHelper.DURATION_ROSTER_GAUGE_MS
): Float {
    val isInspection = LocalInspectionMode.current
    val enabled = !isInspection && UiAnimationHelper.areAnimatorsEnabled()
    val lastPlayedKey = androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val keyToken = playKey?.toString() ?: "default"
    val alreadyPlayed = lastPlayedKey.value == keyToken
    val progress = remember(keyToken, enabled) {
        Animatable(if (!enabled || alreadyPlayed) 1f else 0f)
    }
    LaunchedEffect(keyToken, enabled) {
        if (!enabled) {
            progress.snapTo(1f)
            lastPlayedKey.value = keyToken
        } else if (lastPlayedKey.value != keyToken) {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = durationMillis,
                    easing = FastOutSlowInEasing
                )
            )
            lastPlayedKey.value = keyToken
        } else {
            progress.snapTo(1f)
        }
    }
    return progress.value
}
