package com.example.baseballscoresheet.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Warning
import com.example.baseballscoresheet.ui.icons.outlined.ReportProblem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.theme.StrikeAmber
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 共通フローティングトーストの種別。 */
enum class AppToastType {
    SUCCESS,
    INFO,
    WARNING,
    ERROR
}

/** 共通フローティングトーストの表示データ。 */
data class AppToastMessage(
    val id: Long,
    val type: AppToastType,
    val title: String,
    val subtitle: String? = null,
    val durationMillis: Long = DEFAULT_DURATION_MS
) {
    companion object {
        const val DEFAULT_DURATION_MS = 2800L
        const val LONG_DURATION_MS = 3500L
    }
}

/**
 * アプリ全体から呼び出せる共通フローティングトーストのコントローラ。
 * Composable 外（Exporter・Helper・ViewModel 等）からも安全に呼び出せる。
 * 全画面 Dialog など複数 Window に AppToastHost が配置された場合、
 * LIFO スタックの最上位ホストのみが描画・自動消去タイマーを担当する。
 */
object AppToastController {
    private val idGenerator = AtomicLong(0L)
    private val hostIdGenerator = AtomicLong(0L)
    private val _current = MutableStateFlow<AppToastMessage?>(null)
    val current: StateFlow<AppToastMessage?> = _current.asStateFlow()

    private val _hostStack = MutableStateFlow<List<Long>>(emptyList())
    private val _activeHostId = MutableStateFlow<Long?>(null)
    val activeHostId: StateFlow<Long?> = _activeHostId.asStateFlow()

    fun nextHostId(): Long = hostIdGenerator.incrementAndGet()

    fun registerHost(hostId: Long) {
        _hostStack.update { stack ->
            val next = stack.filterNot { it == hostId } + hostId
            _activeHostId.value = next.lastOrNull()
            next
        }
    }

    fun unregisterHost(hostId: Long) {
        _hostStack.update { stack ->
            val next = stack.filterNot { it == hostId }
            _activeHostId.value = next.lastOrNull()
            next
        }
    }

    fun show(
        title: String,
        subtitle: String? = null,
        type: AppToastType = AppToastType.INFO,
        durationMillis: Long = AppToastMessage.DEFAULT_DURATION_MS
    ) {
        val clampedDuration = durationMillis.coerceIn(2500L, 3500L)
        _current.value = AppToastMessage(
            id = idGenerator.incrementAndGet(),
            type = type,
            title = title,
            subtitle = subtitle?.takeIf { it.isNotBlank() },
            durationMillis = clampedDuration
        )
    }

    fun success(
        title: String,
        subtitle: String? = null,
        durationMillis: Long = AppToastMessage.DEFAULT_DURATION_MS
    ) = show(title, subtitle, AppToastType.SUCCESS, durationMillis)

    fun info(
        title: String,
        subtitle: String? = null,
        durationMillis: Long = AppToastMessage.DEFAULT_DURATION_MS
    ) = show(title, subtitle, AppToastType.INFO, durationMillis)

    fun warning(
        title: String,
        subtitle: String? = null,
        durationMillis: Long = AppToastMessage.DEFAULT_DURATION_MS
    ) = show(title, subtitle, AppToastType.WARNING, durationMillis)

    fun error(
        title: String,
        subtitle: String? = null,
        durationMillis: Long = AppToastMessage.LONG_DURATION_MS
    ) = show(title, subtitle, AppToastType.ERROR, durationMillis)

    fun dismiss() {
        _current.value = null
    }
}

/** 簡易呼び出し用ファサード。 */
object AppToast {
    fun show(
        message: String,
        subtitle: String? = null,
        type: AppToastType? = null,
        longDuration: Boolean = false
    ) {
        val resolvedType = type ?: inferToastType(message)
        val duration = if (longDuration || resolvedType == AppToastType.ERROR) {
            AppToastMessage.LONG_DURATION_MS
        } else {
            AppToastMessage.DEFAULT_DURATION_MS
        }
        AppToastController.show(
            title = message,
            subtitle = subtitle,
            type = resolvedType,
            durationMillis = duration
        )
    }

    fun success(title: String, subtitle: String? = null, longDuration: Boolean = false) {
        AppToastController.success(
            title = title,
            subtitle = subtitle,
            durationMillis = if (longDuration) AppToastMessage.LONG_DURATION_MS else AppToastMessage.DEFAULT_DURATION_MS
        )
    }

    fun info(title: String, subtitle: String? = null, longDuration: Boolean = false) {
        AppToastController.info(
            title = title,
            subtitle = subtitle,
            durationMillis = if (longDuration) AppToastMessage.LONG_DURATION_MS else AppToastMessage.DEFAULT_DURATION_MS
        )
    }

    fun warning(title: String, subtitle: String? = null, longDuration: Boolean = false) {
        AppToastController.warning(
            title = title,
            subtitle = subtitle,
            durationMillis = if (longDuration) AppToastMessage.LONG_DURATION_MS else AppToastMessage.DEFAULT_DURATION_MS
        )
    }

    fun error(title: String, subtitle: String? = null, longDuration: Boolean = true) {
        AppToastController.error(
            title = title,
            subtitle = subtitle,
            durationMillis = if (longDuration) AppToastMessage.LONG_DURATION_MS else AppToastMessage.DEFAULT_DURATION_MS
        )
    }

    private fun inferToastType(message: String): AppToastType = when {
        listOf("失敗", "できません", "不正", "見つかりません", "大きすぎ", "開けません").any { message.contains(it) } ->
            AppToastType.ERROR
        listOf("記録しました", "保存しました", "追加しました", "削除しました", "完了", "コピーしました", "書き出しました", "設定しました", "更新しました", "解除しました", "復元しました", "戻しました", "適用しました", "登録しました").any { message.contains(it) } ->
            AppToastType.SUCCESS
        message.contains("エラー") ->
            AppToastType.ERROR
        listOf("注意", "未入力", "入力して", "選択して", "すでに", "重複", "上限", "ありません").any { message.contains(it) } ->
            AppToastType.WARNING
        else -> AppToastType.INFO
    }
}

/**
 * 画面最前面（上部オーバーレイ）に表示する共通フローティングトーストホスト。
 * InningChangeSummaryOverlayBanner と統一デザイン（角丸12dp、枠線、シャドウ、
 * スライドイン/アウト、自動消去 2.5〜3.5秒、×ボタン即閉じ）。
 */
@Composable
fun AppToastHost(
    modifier: Modifier = Modifier,
    controller: AppToastController = AppToastController
) {
    val hostId = remember(controller) { controller.nextHostId() }
    DisposableEffect(controller, hostId) {
        controller.registerHost(hostId)
        onDispose { controller.unregisterHost(hostId) }
    }

    val activeHostId by controller.activeHostId.collectAsState()
    val isActiveHost = activeHostId == hostId
    val message by controller.current.collectAsState()

    LaunchedEffect(isActiveHost, message?.id) {
        if (!isActiveHost) return@LaunchedEffect
        val currentMsg = message ?: return@LaunchedEffect
        delay(currentMsg.durationMillis)
        if (controller.current.value?.id == currentMsg.id) {
            controller.dismiss()
        }
    }

    AnimatedVisibility(
        visible = isActiveHost && message != null,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        message?.let { toast ->
            val accentColor = when (toast.type) {
                AppToastType.SUCCESS -> MaterialTheme.colorScheme.primary
                AppToastType.INFO -> MaterialTheme.colorScheme.primary
                AppToastType.WARNING -> StrikeAmber
                AppToastType.ERROR -> MaterialTheme.colorScheme.error
            }
            val icon = when (toast.type) {
                AppToastType.SUCCESS -> Icons.Outlined.CheckCircle
                AppToastType.INFO -> Icons.Outlined.Info
                AppToastType.WARNING -> Icons.Outlined.Warning
                AppToastType.ERROR -> Icons.Outlined.ReportProblem
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .clickable { controller.dismiss() }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = toast.title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        toast.subtitle?.let { sub ->
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    TextButton(
                        onClick = { controller.dismiss() },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "×",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
