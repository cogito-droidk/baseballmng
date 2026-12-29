package com.example.baseballscoresheet.ui.umpire

import com.example.baseballscoresheet.ui.components.NumberStepperRow
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import com.example.baseballscoresheet.ui.icons.outlined.EditNote
import com.example.baseballscoresheet.ui.icons.outlined.History
import com.example.baseballscoresheet.ui.icons.outlined.LockOpen
import com.example.baseballscoresheet.ui.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import com.example.baseballscoresheet.ui.icons.outlined.Vibration
import com.example.baseballscoresheet.ui.icons.outlined.VoiceOverOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.TournamentRuleConfig
import com.example.baseballscoresheet.data.TournamentRuleLogic
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.LocalRefinedUi
import com.example.baseballscoresheet.theme.PitchWarningOrange
import com.example.baseballscoresheet.ui.components.ClampFontScale
import com.example.baseballscoresheet.ui.components.ClockTimePickerDialog
import com.example.baseballscoresheet.ui.icons.outlined.Schedule
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UmpireModeTopBar(
    isSimpleScoreMode: Boolean,
    isMuted: Boolean,
    isVibrationEnabled: Boolean,
    isLocked: Boolean,
    onBack: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleVibration: () -> Unit,
    onToggleLock: () -> Unit,
    onOpenShare: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHelp: () -> Unit,
    onReset: () -> Unit
) {
    var showOverflowMenu by remember { mutableStateOf(false) }

    TopAppBar(
        title = {
            Text(
                text = when {
                    isSimpleScoreMode -> "簡易スコア"
                    isMuted -> "試合カウントモード"
                    else -> "審判モード"
                },
                fontSize = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "戻る")
            }
        },
        actions = {
            // 審判モード（音声読み上げ）切替アイコン
            IconButton(onClick = onToggleMute) {
                Icon(
                    imageVector = if (!isMuted) Icons.Outlined.RecordVoiceOver else Icons.Outlined.VoiceOverOff,
                    contentDescription = if (!isMuted) "審判モード（音声ON）" else "審判モード切替（現在消音）",
                    tint = if (!isMuted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            // 誤操作防止ロックアイコン
            IconButton(onClick = onToggleLock) {
                Icon(
                    imageVector = if (isLocked) Icons.Filled.Lock else Icons.Outlined.LockOpen,
                    contentDescription = "誤操作防止ロック",
                    tint = if (isLocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }
            // その他メニュー（バイブ / 設定 / 画像保存・共有 / ヘルプ説明書 / 全リセット）
            Box {
                IconButton(onClick = { showOverflowMenu = true }) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = "その他メニュー",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { showOverflowMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(if (isVibrationEnabled) "バイブレーション: ON" else "バイブレーション: OFF") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Vibration,
                                contentDescription = null,
                                tint = if (isVibrationEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        onClick = {
                            showOverflowMenu = false
                            onToggleVibration()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("設定") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        onClick = {
                            showOverflowMenu = false
                            onOpenSettings()
                        }
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("画像保存・共有") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        onClick = {
                            showOverflowMenu = false
                            onOpenShare()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("ヘルプ説明書") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        onClick = {
                            showOverflowMenu = false
                            onOpenHelp()
                        }
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = if (isLocked) "全リセット（ロック中）" else "全リセット",
                                color = if (!isLocked) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                }
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                tint = if (!isLocked) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                }
                            )
                        },
                        enabled = !isLocked,
                        onClick = {
                            showOverflowMenu = false
                            onReset()
                        }
                    )
                }
            }
        }
    )
}

@Composable
internal fun UmpireModeBottomBar(
    quickMemoCount: Int,
    historyCount: Int,
    onOpenQuickMemo: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val refined = LocalRefinedUi.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ClampFontScale(maxFontScale = if (refined) 1.06f else 1.15f) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val btnShape = RoundedCornerShape(if (refined) 8.dp else 12.dp)
                    OutlinedButton(
                        onClick = onOpenQuickMemo,
                        modifier = Modifier
                            .weight(1.6f)
                            .height(48.dp),
                        shape = btnShape,
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.EditNote,
                            contentDescription = null,
                            modifier = Modifier.size(if (refined) 16.dp else 20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (quickMemoCount > 0) {
                                "振り返りメモ ($quickMemoCount)"
                            } else {
                                "振り返りメモを書く"
                            },
                            style = if (refined) {
                                MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
                            } else {
                                MaterialTheme.typography.labelLarge
                            },
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenHistory,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = btnShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.History,
                            contentDescription = null,
                            modifier = Modifier.size(if (refined) 16.dp else 18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (historyCount > 0) {
                                "履歴 ($historyCount)"
                            } else {
                                "履歴"
                            },
                            style = if (refined) {
                                MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
                            } else {
                                MaterialTheme.typography.labelLarge
                            },
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun UmpireModeToggleBar(
    isSimpleScoreMode: Boolean,
    onSelectSimpleScoreMode: (Boolean) -> Unit
) {
    val refined = LocalRefinedUi.current
    val outerShape = RoundedCornerShape(if (refined) 8.dp else 10.dp)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = outerShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        ClampFontScale(maxFontScale = if (refined) 1.06f else 1.15f) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UmpireModeToggleOption(
                    label = "通常",
                    selected = !isSimpleScoreMode,
                    onClick = { onSelectSimpleScoreMode(false) }
                )
                UmpireModeToggleOption(
                    label = "簡易スコア",
                    selected = isSimpleScoreMode,
                    onClick = { onSelectSimpleScoreMode(true) }
                )
            }
        }
    }
}

@Composable
private fun RowScope.UmpireModeToggleOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val refined = LocalRefinedUi.current
    val innerShape = RoundedCornerShape(if (refined) 6.dp else 8.dp)
    Surface(
        modifier = Modifier
            .weight(1f)
            .heightIn(min = 32.dp)
            .clip(innerShape)
            .clickable(onClick = onClick),
        shape = innerShape,
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun UmpireRulePresetCard(
    tournamentRules: List<TournamentRuleConfig>,
    selectedTournamentRuleName: String?,
    changeRuleText: String,
    isLocked: Boolean,
    onSelectTournamentRule: (TournamentRuleConfig) -> Unit
) {
    var headerRuleDropdownExpanded by remember { mutableStateOf(false) }

    // 大会ルール表示別枠（1行コンパクト表示）
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 34.dp)
                .padding(horizontal = AppSpacing.sm, vertical = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val activeRule = tournamentRules.find { it.tournamentName == selectedTournamentRuleName }
            val ruleName = activeRule?.tournamentName ?: "大会ルール"

            // ルール (左側)
            Box(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = ruleName,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(6.dp))
                        .clickable(enabled = !isLocked) { headerRuleDropdownExpanded = true }
                        .padding(horizontal = AppSpacing.sm, vertical = 3.dp)
                )
                DropdownMenu(
                    expanded = headerRuleDropdownExpanded,
                    onDismissRequest = { headerRuleDropdownExpanded = false }
                ) {
                    if (tournamentRules.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text("大会マスタ未登録（設定から追加）") },
                            enabled = false,
                            onClick = { headerRuleDropdownExpanded = false }
                        )
                    } else {
                        tournamentRules.forEach { rule ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(rule.tournamentName, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = TournamentRuleLogic.formatRuleSummary(rule),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                },
                                onClick = {
                                    onSelectTournamentRule(rule)
                                    headerRuleDropdownExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(AppSpacing.sm))

            // 備考 (右側)
            if (changeRuleText.isNotEmpty()) {
                Text(
                    text = changeRuleText,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(6.dp))
                        .padding(horizontal = AppSpacing.sm, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
internal fun UmpireScheduleCard(
    viewModel: UmpireViewModel,
    remainingMinutes: Int?
) {
    val context = LocalContext.current

    // スケジュール設定カード（開始時刻・試合時間・終了予定を1行に集約）
    val startHour = viewModel.startTimeHour
    val startMinute = viewModel.startTimeMinute
    val hasTime = startHour != null && startMinute != null
    val timeStr = if (hasTime) {
        String.format(Locale.US, "%02d:%02d", startHour, startMinute)
    } else {
        "開始時刻"
    }
    val endStr = if (startHour != null && startMinute != null) {
        val totalEnd = startHour * 60 + startMinute + viewModel.durationMinutes
        val endH = (totalEnd / 60) % 24
        val endM = totalEnd % 60
        String.format(Locale.US, "%02d:%02d", endH, endM)
    } else {
        "--:--"
    }

    val remainingColor = when {
        remainingMinutes == null -> MaterialTheme.colorScheme.primary
        remainingMinutes <= 10 -> MaterialTheme.colorScheme.error
        remainingMinutes <= 20 -> PitchWarningOrange
        else -> MaterialTheme.colorScheme.primary
    }
    val timeProgress = if (hasTime && remainingMinutes != null && viewModel.durationMinutes > 0) {
        val elapsed = (viewModel.durationMinutes - remainingMinutes).coerceIn(0, viewModel.durationMinutes)
        elapsed.toFloat() / viewModel.durationMinutes.toFloat()
    } else {
        null
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.sm, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 開始時刻
                var showStartTimePicker by remember { mutableStateOf(false) }
                OutlinedButton(
                    enabled = !viewModel.isLocked,
                    onClick = { showStartTimePicker = true },
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.heightIn(min = 32.dp)
                ) {
                    Text(timeStr, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }

                if (showStartTimePicker) {
                    val cal = remember { Calendar.getInstance() }
                    val initialTimeStr = if (viewModel.startTimeHour != null && viewModel.startTimeMinute != null) {
                        String.format(Locale.US, "%02d:%02d", viewModel.startTimeHour, viewModel.startTimeMinute)
                    } else {
                        ""
                    }
                    ClockTimePickerDialog(
                        initialTime = initialTimeStr,
                        defaultHour = cal.get(Calendar.HOUR_OF_DAY),
                        defaultMinute = cal.get(Calendar.MINUTE),
                        title = "開始時刻を選択",
                        onTimeSelected = { selected ->
                            val parts = selected.split(":")
                            val selectedHour = parts.getOrNull(0)?.toIntOrNull()
                            val selectedMinute = parts.getOrNull(1)?.toIntOrNull()
                            if (selectedHour != null && selectedMinute != null) {
                                viewModel.startTimeHour = selectedHour
                                viewModel.startTimeMinute = selectedMinute
                                viewModel.announced10Min = false
                                viewModel.announced5Min = false
                                viewModel.announcedEnd = false
                            }
                        },
                        onDismiss = { showStartTimePicker = false }
                    )
                }

                // 試合時間
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    NumberStepperRow(
                        value = viewModel.durationMinutes,
                        onValueChange = { viewModel.durationMinutes = it },
                        min = TournamentRuleConfig.MIN_DURATION_MINUTES,
                        max = TournamentRuleConfig.MAX_DURATION_MINUTES,
                        step = 5,
                        unit = "分",
                        enabled = !viewModel.isLocked
                    )
                }

                // 終了予定・残り時間
                val refined = LocalRefinedUi.current
                Column(horizontalAlignment = Alignment.End) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (refined) {
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "終了 ",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = endStr,
                            style = if (refined) {
                                MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum", fontSize = 15.sp)
                            } else {
                                MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp)
                            },
                            fontWeight = FontWeight.Bold,
                            color = if (hasTime) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    if (hasTime && remainingMinutes != null) {
                        Text(
                            text = if (remainingMinutes > 0) "あと${remainingMinutes}分" else "時間終了",
                            style = if (refined) {
                                MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum", fontSize = 11.sp)
                            } else {
                                MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp)
                            },
                            fontWeight = FontWeight.SemiBold,
                            color = remainingColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            if (timeProgress != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(timeProgress)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(3.dp))
                            .background(remainingColor)
                    )
                }
            }
        }
    }
}
