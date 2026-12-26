package com.example.baseballscoresheet.ui.score

import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.MainActivity
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet

private const val VOLUME_DOUBLE_CLICK_WINDOW_MS = 250L
private const val VOLUME_SHORT_PRESS_MAX_MS = 600L

/**
 * スコア記録画面で物理音量ボタンによる投球カウント入力を行うエフェクト。
 * ダイアログ・ボトムシート表示中や試合終了時は enabled = false を渡して誤動作を防止する。
 *
 * - 音量上（1回押し）: ストライク
 * - 音量上（2回押し）: ファウル
 * - 音量下（1回押し）: ボール
 */
@Composable
internal fun ScoreEntryVolumeKeyEffect(
    enabled: Boolean,
    onStrike: () -> Unit,
    onBall: () -> Unit,
    onFoul: () -> Unit
) {
    val mainActivity = LocalContext.current as? MainActivity
    val handler = remember { Handler(Looper.getMainLooper()) }
    var upDownTime by remember { mutableLongStateOf(0L) }
    var downDownTime by remember { mutableLongStateOf(0L) }
    var upClickCount by remember { mutableIntStateOf(0) }

    val currentStrike by rememberUpdatedState(onStrike)
    val currentBall by rememberUpdatedState(onBall)
    val currentFoul by rememberUpdatedState(onFoul)

    DisposableEffect(mainActivity, enabled) {
        if (mainActivity != null && enabled) {
            mainActivity.volumeKeyListener = { event ->
                handleScoreVolumeKeyEvent(
                    event = event,
                    handler = handler,
                    getUpDownTime = { upDownTime },
                    setUpDownTime = { upDownTime = it },
                    getDownDownTime = { downDownTime },
                    setDownDownTime = { downDownTime = it },
                    getUpClickCount = { upClickCount },
                    setUpClickCount = { upClickCount = it },
                    onStrike = { currentStrike() },
                    onBall = { currentBall() },
                    onFoul = { currentFoul() }
                )
            }
        }
        onDispose {
            handler.removeCallbacksAndMessages(null)
            upClickCount = 0
            if (mainActivity != null && enabled) {
                mainActivity.volumeKeyListener = null
            }
        }
    }
}

private fun handleScoreVolumeKeyEvent(
    event: KeyEvent,
    handler: Handler,
    getUpDownTime: () -> Long,
    setUpDownTime: (Long) -> Unit,
    getDownDownTime: () -> Long,
    setDownDownTime: (Long) -> Unit,
    getUpClickCount: () -> Int,
    setUpClickCount: (Int) -> Unit,
    onStrike: () -> Unit,
    onBall: () -> Unit,
    onFoul: () -> Unit
): Boolean {
    val keyCode = event.keyCode
    if (keyCode != KeyEvent.KEYCODE_VOLUME_UP && keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) {
        return false
    }
    return when (event.action) {
        KeyEvent.ACTION_DOWN -> {
            if (event.repeatCount == 0) {
                val now = System.currentTimeMillis()
                if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) setUpDownTime(now) else setDownDownTime(now)
            }
            true
        }
        KeyEvent.ACTION_UP -> {
            val now = System.currentTimeMillis()
            if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                val duration = now - getUpDownTime()
                if (duration < VOLUME_SHORT_PRESS_MAX_MS) {
                    val nextCount = getUpClickCount() + 1
                    setUpClickCount(nextCount)
                    handler.removeCallbacksAndMessages(null)
                    handler.postDelayed({
                        if (nextCount == 1) onStrike() else onFoul()
                        setUpClickCount(0)
                    }, VOLUME_DOUBLE_CLICK_WINDOW_MS)
                }
            } else {
                val duration = now - getDownDownTime()
                if (duration < VOLUME_SHORT_PRESS_MAX_MS) {
                    handler.removeCallbacksAndMessages(null)
                    setUpClickCount(0)
                    onBall()
                }
            }
            true
        }
        else -> false
    }
}

/**
 * スコア記録画面のトップバーから開く「バイブ・音量ボタン操作設定」ボトムシート。
 */
@Composable
internal fun ScoreEntryAssistSettingsSheet(
    vibrationEnabled: Boolean,
    volumeKeyEnabled: Boolean,
    onVibrationChange: (Boolean) -> Unit,
    onVolumeKeyChange: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    AppFormBottomSheet(
        title = "バイブ・音量ボタン操作",
        subtitle = "グラウンドから目を離さずに投球カウントを記録",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            AssistToggleRow(
                title = "触覚フィードバック（バイブ）",
                description = "ストライク・ボール・ファウル・取消・球数警告を異なる振動パターンで通知します",
                checked = vibrationEnabled,
                onCheckedChange = onVibrationChange
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            AssistToggleRow(
                title = "音量ボタンで投球カウント操作",
                description = "ONの間、スコア記録画面の音量ボタンで投球を記録できます（ダイアログ表示中は自動無効）",
                checked = volumeKeyEnabled,
                onCheckedChange = onVolumeKeyChange
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(AppSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    Text(
                        text = "音量ボタンの割り当て",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    GuideLineRow("音量 上（1回押し）", "ストライク（2ストライク時は三振）")
                    GuideLineRow("音量 上（2回押し）", "ファウル")
                    GuideLineRow("音量 下（1回押し）", "ボール（3ボール時は四球）")
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(AppSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    Text(
                        text = "バイブレーションパターン",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    GuideLineRow("ストライク", "短・長（ピッ・ピィー）")
                    GuideLineRow("ボール", "短×2（ピピッ）")
                    GuideLineRow("ファウル", "長・短（ピィー・ピッ）")
                    GuideLineRow("取り消し（Undo）", "短×3（ピピピッ）")
                    GuideLineRow("球数警告・上限", "長×3（強振動）")
                }
            }
        }
    }
}

@Composable
private fun AssistToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun GuideLineRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
