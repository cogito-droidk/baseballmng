@file:Suppress("MatchingDeclarationName")

package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.TermHelpIconButton
import com.example.baseballscoresheet.ui.components.TermHelpTab
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.ButtonBall
import com.example.baseballscoresheet.theme.ButtonStrike
import com.example.baseballscoresheet.ui.detail.ScorebookConfig


internal enum class RunnerInputStep {
    EVENT,
    DETAIL
}

@Composable
internal fun RunnerEventInterferenceFielderSection(
    selectedEvent: String,
    interferenceFielder: Int?,
    onFielderSelected: (Int?) -> Unit,
    maxFielders: Int = 9
) {
    val labelPrefix = if (selectedEvent == "走塁妨害") "走塁妨害（OB）に関与した野手" else "守備妨害（IP）の野手"
    val previewCode = if (selectedEvent == "走塁妨害") {
        interferenceFielder?.let { "${it}OB" } ?: "OB"
    } else {
        interferenceFielder?.let { "IP-$it" } ?: "IP"
    }
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = "$labelPrefix（任意）: $previewCode",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary
    )
    Spacer(modifier = Modifier.height(4.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        fielderChipOptions(maxFielders = maxFielders).forEach { (num, label) ->
            FilterChip(
                selected = interferenceFielder == num,
                onClick = { onFielderSelected(if (interferenceFielder == num) null else num) },
                label = { Text(label, fontSize = 10.sp) },
                modifier = Modifier.height(28.dp)
            )
        }
    }
}

@Composable
internal fun RunnerEventOutChainSection(
    selectedEvent: String,
    outFielders: List<Int>,
    outBaseCoverSuffix: String?,
    isForceOut: Boolean,
    isRundownErrorSafe: Boolean,
    onForceOutChanged: (Boolean) -> Unit,
    onRundownErrorSafeChanged: (Boolean) -> Unit,
    onUndo: () -> Unit,
    onClear: () -> Unit,
    onSelectRoute: (List<Int>) -> Unit,
    onAppendFielder: (Int) -> Unit,
    onBaseCoverSuffixChanged: (String?) -> Unit,
    maxFielders: Int = 9
) {
    val symbols = ScorebookConfig.symbols
    Spacer(modifier = Modifier.height(8.dp))

    if (selectedEvent == "挟殺") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "挟殺結果:",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FilterChip(
                selected = !isRundownErrorSafe,
                onClick = { onRundownErrorSafeChanged(false) },
                label = { Text("アウト (${symbols.touchOut})", fontSize = 11.sp) },
                modifier = Modifier.height(28.dp)
            )
            FilterChip(
                selected = isRundownErrorSafe,
                onClick = { onRundownErrorSafeChanged(true) },
                label = { Text("エラーでセーフ (${symbols.error})", fontSize = 11.sp) },
                modifier = Modifier.height(28.dp)
            )
        }
    } else if (selectedEvent == "走塁死") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "アウト種別:",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FilterChip(
                selected = !isForceOut,
                onClick = { onForceOutChanged(false) },
                label = { Text("${symbols.touchOut} (タッチ)", fontSize = 11.sp) },
                modifier = Modifier.height(28.dp)
            )
            FilterChip(
                selected = isForceOut,
                onClick = { onForceOutChanged(true) },
                label = { Text("${symbols.forceOut} (フォース)", fontSize = 11.sp) },
                modifier = Modifier.height(28.dp)
            )
        }
    }

    val outQuickRoutes = when (selectedEvent) {
        "盗塁死" -> listOf("2-6" to listOf(2, 6), "2-4" to listOf(2, 4), "2-5" to listOf(2, 5))
        "牽制死" -> listOf("1-3" to listOf(1, 3), "1-6" to listOf(1, 6), "1-4" to listOf(1, 4), "2-3" to listOf(2, 3), "2-5" to listOf(2, 5))
        "挟殺" -> listOf("6-2-5-1-4-5" to listOf(6, 2, 5, 1, 4, 5), "1-3-6-3" to listOf(1, 3, 6, 3), "2-5-6" to listOf(2, 5, 6))
        "オーバーラン死" -> emptyList()
        else -> listOf("1-3-6-3" to listOf(1, 3, 6, 3), "2-6" to listOf(2, 6), "5-4" to listOf(5, 4), "6-2" to listOf(6, 2))
    }
    val previewTitle = when (selectedEvent) {
        "挟殺" -> "挟殺送球繋ぎ: " + if (outFielders.isEmpty()) "未設定" else formatRundownSequence(outFielders, isRundownErrorSafe, symbols)
        "オーバーラン死" -> "タッチした野手: " + if (outFielders.isEmpty()) "未設定" else formatOverrunOutSequence(outFielders.firstOrNull(), symbols)
        else -> "アウトの送球繋ぎ（任意）: " + (formatPlaySequenceWithBaseCover(outFielders, outBaseCoverSuffix) ?: "未設定")
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = previewTitle,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f)
        )
        if (outFielders.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectedEvent != "オーバーラン死" && outFielders.size > 1) {
                    TextButton(
                        onClick = onUndo,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(26.dp)
                    ) {
                        Text("1つ戻す", fontSize = 10.sp)
                    }
                }
                TextButton(
                    onClick = onClear,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text("クリア", fontSize = 10.sp, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    if (outQuickRoutes.isNotEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            outQuickRoutes.forEach { (label, route) ->
                FilterChip(
                    selected = outFielders.toList() == route,
                    onClick = { onSelectRoute(route) },
                    label = { Text(label, fontSize = 10.sp) },
                    modifier = Modifier.height(28.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        fielderChipOptions(maxFielders = maxFielders).forEach { (num, label) ->
            AssistChip(
                onClick = { onAppendFielder(num) },
                enabled = selectedEvent == "オーバーラン死" || outFielders.lastOrNull() != num,
                label = { Text(label, fontSize = 10.sp) },
                modifier = Modifier.height(28.dp)
            )
        }
    }
    if (outFielders.isNotEmpty() && selectedEvent !in listOf("挟殺", "オーバーラン死")) {
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "カバー:",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            BASE_COVER_OPTIONS.forEach { (code, label) ->
                FilterChip(
                    selected = outBaseCoverSuffix == code,
                    onClick = { onBaseCoverSuffixChanged(if (outBaseCoverSuffix == code) null else code) },
                    label = { Text(label, fontSize = 10.sp) },
                    modifier = Modifier.height(26.dp)
                )
            }
        }
    }
}

@Composable
internal fun RunnerEventAccompanyingPitchSection(
    selectedEvent: String,
    currentBalls: Int,
    currentStrikes: Int,
    accompanyingPitch: String?,
    onAccompanyingPitchChanged: (String?) -> Unit
) {
    val isBallAtFull = currentBalls >= 3
    val isStrikeAtFull = currentStrikes >= 2
    val ballLabel = if (isBallAtFull) "ボール (+1球)" else "ボール +1"
    val strikeLabel = if (isStrikeAtFull) "ストライク (+1球)" else "ストライク +1"

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(AppSpacing.md)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "投球カウントも一緒に記録",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "現在 B$currentBalls - S$currentStrikes",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            val helperText = when {
                isBallAtFull || isStrikeAtFull ->
                    "※四球/三振になる投球は打撃結果側から記録してください（ここでの選択は投球数+1のみ）"
                selectedEvent in listOf("暴投", "捕逸") && accompanyingPitch == "ボール" ->
                    "※暴投・捕逸のため「ボール +1」を提案中です。先に入力済みの場合は「なし (済)」を選んでください"
                else ->
                    "※先にボール/ストライクを押している場合は「なし (済)」のままにしてください"
            }
            Text(
                text = helperText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(AppSpacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                listOf<Triple<String?, String, Boolean>>(
                    Triple(null, "なし (済)", true),
                    Triple("ボール", ballLabel, true),
                    Triple("ストライク", strikeLabel, true)
                ).forEach { (key, label, isEnabled) ->
                    val selected = accompanyingPitch == key
                    val containerColor = when {
                        !isEnabled -> MaterialTheme.colorScheme.surfaceContainerLowest
                        selected && key == "ボール" -> ButtonBall.copy(alpha = 0.14f)
                        selected && key == "ストライク" -> ButtonStrike.copy(alpha = 0.14f)
                        selected -> MaterialTheme.colorScheme.primaryContainer
                        else -> MaterialTheme.colorScheme.surface
                    }
                    val borderColor = when {
                        !isEnabled -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        selected && key == "ボール" -> ButtonBall
                        selected && key == "ストライク" -> ButtonStrike
                        selected -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.outlineVariant
                    }
                    val textColor = when {
                        !isEnabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                        selected && key == "ボール" -> ButtonBall
                        selected && key == "ストライク" -> ButtonStrike
                        selected -> MaterialTheme.colorScheme.onPrimaryContainer
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    Surface(
                        onClick = { if (isEnabled) onAccompanyingPitchChanged(key) },
                        enabled = isEnabled,
                        shape = RoundedCornerShape(10.dp),
                        color = containerColor,
                        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = AppSpacing.xs)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = textColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            if (currentBalls >= 3 || currentStrikes >= 2) {
                Spacer(modifier = Modifier.height(AppSpacing.xs))
                Text(
                    text = "※ 3B/2S時の選択は打席を終了させず投球数(+1球)のみ記録します",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun RunnerEventDestinationSection(
    runner1: Player?,
    runner2: Player?,
    runner3: Player?,
    r1Dest: Int?,
    r2Dest: Int?,
    r3Dest: Int?,
    outs: Int,
    newOutsCount: Int,
    isDuplicated: Boolean,
    isOvertaken: Boolean,
    isOutsExceeded: Boolean,
    isInvalidThirdOutRun: Boolean,
    onR1DestSelected: (Int) -> Unit,
    onR2DestSelected: (Int) -> Unit,
    onR3DestSelected: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(AppSpacing.md)) {
            Text("走者の移動先", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            if (isDuplicated) {
                Text(
                    text = "同じ塁に複数の走者が重なっています",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (isOvertaken) {
                Text(
                    text = "後位走者が前位走者を追い越しています（移動先を確認してください）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (isOutsExceeded) {
                Text(
                    text = "アウト数が3を超えています（現在 ${outs}アウト ＋ 新規 ${newOutsCount}アウト）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (isInvalidThirdOutRun) {
                Text(
                    text = "第3アウトがフォースアウト／守備妨害のため本塁生還は無効です（移動先を確認してください）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            RunnerDestColumnHeader()
            if (runner1 != null) {
                RunnerDestRow("1塁", runner1.name, r1Dest ?: 1, 1, listOf(0, 1, 2, 3, 4), onR1DestSelected)
            }
            if (runner2 != null) {
                RunnerDestRow("2塁", runner2.name, r2Dest ?: 2, 2, listOf(0, 2, 3, 4), onR2DestSelected)
            }
            if (runner3 != null) {
                RunnerDestRow("3塁", runner3.name, r3Dest ?: 3, 3, listOf(0, 3, 4), onR3DestSelected)
            }
        }
    }
}

@Composable
internal fun RunnerEventPendingMemoSection(
    isPending: Boolean,
    memo: String,
    onTogglePending: () -> Unit,
    onMemoChanged: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        FilterChip(
            selected = isPending,
            onClick = onTogglePending,
            label = { Text("あとで確認（要確認）", style = MaterialTheme.typography.labelMedium) }
        )
        if (isPending) {
            Text(
                text = "履歴の「要確認」から後で修正できます",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    if (isPending || memo.isNotBlank()) {
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedTextField(
            value = memo,
            onValueChange = onMemoChanged,
            label = { Text("メモ（任意：暴投か捕逸か確認など）") },
            singleLine = true,
            shape = AppInputFieldShape,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun RunnerEventSheetFooter(
    currentStep: RunnerInputStep,
    effectiveEventName: String,
    accompanyingPitch: String?,
    isRunnerStateInvalid: Boolean,
    canContinueStep: Boolean,
    onNextStep: () -> Unit,
    onConfirm: () -> Unit,
    onConfirmAndContinue: () -> Unit
) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (currentStep == RunnerInputStep.EVENT) {
            Button(
                onClick = onNextStep,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = "次へ：$effectiveEventName の走者を確認 →",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            val confirmLabel = when (accompanyingPitch) {
                "ボール" -> "記録する：$effectiveEventName（＋ボール）"
                "ストライク" -> "記録する：$effectiveEventName（＋ストライク）"
                else -> "記録する：$effectiveEventName"
            }
            Button(
                onClick = onConfirm,
                enabled = !isRunnerStateInvalid,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = confirmLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (canContinueStep) {
                TextButton(
                    onClick = onConfirmAndContinue,
                    enabled = !isRunnerStateInvalid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                ) {
                    Text(
                        text = "記録してさらに追加の走塁・送球ミスを入力 →",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

/**
 * 早稲田式スコアシートの4部屋（右下=1塁 / 右上=2塁 / 左上=3塁 / 左下=本塁）で
 * 選択中の走塁イベントがどの部屋にどんな記号で記録されるかを示すミニプレビュー。
 */
@Composable
internal fun WasedaRunnerPreviewCard(
    eventName: String,
    fromBase: Int,
    toBaseOrOut: Int?,
    isOutEvent: Boolean
) {
    val targetBase = when {
        toBaseOrOut == null || toBaseOrOut == 0 -> (fromBase + 1).coerceAtMost(4)
        else -> toBaseOrOut.coerceIn(1, 4)
    }
    val symbolHint = when {
        eventName.contains("盗塁死") -> "CS"
        eventName.contains("盗塁") -> "S"
        eventName.contains("暴投") -> "WP"
        eventName.contains("捕逸") -> "PB"
        eventName.contains("ボーク") -> "BK"
        eventName.contains("牽制死") -> ScorebookConfig.symbols.pickoff
        eventName.contains("エラー") -> "E"
        isOutEvent -> "OUT"
        else -> "進塁"
    }
    val baseLabel = when (targetBase) {
        1 -> "1塁側（右下）"
        2 -> "2塁側（右上）"
        3 -> "3塁側（左上）"
        else -> "本塁側（左下）"
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.size(56.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    WasedaMiniRoom(label = if (targetBase == 3) symbolHint else "3", active = targetBase == 3, isOut = isOutEvent, modifier = Modifier.weight(1f))
                    WasedaMiniRoom(label = if (targetBase == 2) symbolHint else "2", active = targetBase == 2, isOut = isOutEvent, modifier = Modifier.weight(1f))
                }
                Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    WasedaMiniRoom(label = if (targetBase == 4) symbolHint else "本", active = targetBase == 4, isOut = isOutEvent, modifier = Modifier.weight(1f))
                    WasedaMiniRoom(label = if (targetBase == 1) symbolHint else "1", active = targetBase == 1, isOut = isOutEvent, modifier = Modifier.weight(1f))
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "早稲田式 記録先ガイド",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "$baseLabel の部屋に「$symbolHint」を記録予定（$eventName）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun WasedaMiniRoom(
    label: String,
    active: Boolean,
    isOut: Boolean,
    modifier: Modifier = Modifier
) {
    val bgColor = when {
        active && isOut -> MaterialTheme.colorScheme.errorContainer
        active -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val fgColor = when {
        active && isOut -> MaterialTheme.colorScheme.onErrorContainer
        active -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = bgColor,
        border = BorderStroke(
            width = if (active) 1.5.dp else 0.5.dp,
            color = if (active) fgColor else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier.fillMaxHeight()
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = 9.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                color = fgColor,
                maxLines = 1
            )
        }
    }
}

