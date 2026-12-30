package com.example.baseballscoresheet.ui.practice

import com.example.baseballscoresheet.ui.components.UnsavedChangesDialog
import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.MenuBook
import com.example.baseballscoresheet.ui.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.PracticeItem
import com.example.baseballscoresheet.data.PracticeItemType
import com.example.baseballscoresheet.data.PracticePreset
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun PracticeAddMenuBottomSheet(
    practicePresets: List<PracticePreset>,
    selectedPresetFilter: String,
    onSelectPresetFilter: (String) -> Unit,
    onDismiss: () -> Unit,
    onSelectDrillClick: () -> Unit,
    onAddGeneralClick: () -> Unit,
    onAddRotationClick: () -> Unit,
    onAddTwoTeamClick: () -> Unit,
    onManagePresetsClick: () -> Unit,
    onPresetClick: (PracticePreset) -> Unit
) {
    val refined = com.example.baseballscoresheet.theme.LocalRefinedUi.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = if (refined) RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp) else androidx.compose.material3.BottomSheetDefaults.ExpandedShape,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (refined) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = "メニューを追加",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            val typeBtnShape = RoundedCornerShape(if (refined) 8.dp else 20.dp)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onSelectDrillClick,
                    shape = typeBtnShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Icon(Icons.AutoMirrored.Outlined.MenuBook, contentDescription = null, modifier = Modifier.size(if (refined) 14.dp else 16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("ノートから", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }

                OutlinedButton(
                    onClick = onAddGeneralClick,
                    shape = typeBtnShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(if (refined) 14.dp else 16.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("通常メニュー", fontSize = 12.5.sp, maxLines = 1)
                }

                Button(
                    onClick = onAddRotationClick,
                    shape = typeBtnShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    if (refined) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text("ローテ", fontSize = 12.5.sp, maxLines = 1)
                }

                val isDarkBtn = com.example.baseballscoresheet.theme.LocalIsDarkTheme.current
                val twoTeamBg = if (isDarkBtn) Color(0xFF3C1E0C) else Color(0xFFFFEDD5)
                val twoTeamFg = if (isDarkBtn) Color(0xFFFDBA74) else Color(0xFF9A3412)
                FilledTonalButton(
                    onClick = onAddTwoTeamClick,
                    shape = typeBtnShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = twoTeamBg)
                ) {
                    if (refined) {
                        Icon(
                            imageVector = Icons.Outlined.Groups,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = twoTeamFg
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text("2班分け", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = twoTeamFg, maxLines = 1)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 定番メニュー（プリセット）ワンタップ追加
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "定番メニューをワンタップ追加",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    TextButton(
                        onClick = onManagePresetsClick,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("定番を編集", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                val filteredPresets = remember(practicePresets, selectedPresetFilter) {
                    practicePresets.filter { matchesPracticePresetFilter(it, selectedPresetFilter) }
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 2.dp)
                ) {
                    items(PRACTICE_PRESET_FILTER_OPTIONS, key = { it }) { filter ->
                        CompactSelectChip(
                            selected = selectedPresetFilter == filter,
                            onClick = { onSelectPresetFilter(filter) }
                        ) {
                            Text(
                                text = filter,
                                fontSize = 11.sp,
                                fontWeight = if (selectedPresetFilter == filter) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }

                if (filteredPresets.isEmpty()) {
                    Text(
                        text = "該当する定番メニューがありません",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else if (refined) {
                    Spacer(modifier = Modifier.height(6.dp))
                    com.example.baseballscoresheet.ui.components.FlatSectionCard(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        filteredPresets.forEachIndexed { idx, preset ->
                            val label = preset.displayLabel.ifBlank { "${preset.title} (${preset.durationMinutes}分)" }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPresetClick(preset) }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (idx < minOf(filteredPresets.size, 8) - 1) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(vertical = 6.dp)
                    ) {
                        items(filteredPresets, key = { it.id }) { preset ->
                            val label = preset.displayLabel.ifBlank { "${preset.title} (${preset.durationMinutes}分)" }
                            val isDarkPreset = com.example.baseballscoresheet.theme.LocalIsDarkTheme.current
                            val containerColor = when {
                                preset.type == PracticeItemType.ROTATION -> MaterialTheme.colorScheme.tertiaryContainer
                                preset.type == PracticeItemType.TWO_TEAM -> if (isDarkPreset) Color(0xFF3C1E0C) else Color(0xFFFFEDD5)
                                isBreakCategory(preset.category) -> if (isDarkPreset) Color(0xFF252E38) else Color(0xFFE2E8F0)
                                else -> MaterialTheme.colorScheme.secondaryContainer
                            }
                            val contentColor = when {
                                preset.type == PracticeItemType.ROTATION -> MaterialTheme.colorScheme.onTertiaryContainer
                                preset.type == PracticeItemType.TWO_TEAM -> if (isDarkPreset) Color(0xFFFDBA74) else Color(0xFF9A3412)
                                isBreakCategory(preset.category) -> if (isDarkPreset) Color(0xFFCBD5E1) else Color(0xFF334155)
                                else -> MaterialTheme.colorScheme.onSecondaryContainer
                            }
                            FilledTonalButton(
                                onClick = { onPresetClick(preset) },
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = containerColor,
                                    contentColor = contentColor
                                )
                            ) {
                                Text(label, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
internal fun PracticeDiscardConfirmDialog(
    onDismiss: () -> Unit,
    onSaveAndBack: () -> Unit,
    onDiscardAndBack: () -> Unit
) {
    UnsavedChangesDialog(
        onDiscard = onDiscardAndBack,
        onDismiss = onDismiss,
        onSaveAndExit = onSaveAndBack,
        title = "変更を保存しますか？",
        message = "編集中の内容が保存されていません。\nこのまま戻ると変更内容が破棄されます。"
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PracticeGeneralItemDialog(
    editingItem: PracticeItem?,
    defaultCoach: String,
    participatingCoaches: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        category: String,
        durationMinutes: Int,
        coachName: String,
        location: String,
        notes: String
    ) -> Unit
) {
    var generalTitle by remember(editingItem) { mutableStateOf(editingItem?.title ?: "") }
    var generalCategory by remember(editingItem) { mutableStateOf(editingItem?.category?.ifBlank { "全体" } ?: "全体") }
    var generalDuration by remember(editingItem) { mutableStateOf(editingItem?.durationMinutes?.toString() ?: "15") }
    var generalCoach by remember(editingItem) { mutableStateOf(editingItem?.coachName ?: defaultCoach) }
    var generalLocation by remember(editingItem) { mutableStateOf(editingItem?.location ?: "") }
    var generalNotes by remember(editingItem) { mutableStateOf(editingItem?.notes ?: "") }

    val categoryOptions = PRACTICE_CATEGORY_OPTIONS
    AppFormBottomSheet(
        title = if (editingItem != null) "通常メニューの編集" else "通常メニューの追加",
        onDismiss = onDismiss,
        confirmText = if (editingItem != null) "更新" else "追加",
        confirmEnabled = generalTitle.isNotBlank(),
        onConfirm = {
            if (generalTitle.isNotBlank()) {
                val dur = (generalDuration.toIntOrNull() ?: 15).coerceIn(1, 600)
                onConfirm(
                    generalTitle.trim(),
                    generalCategory,
                    dur,
                    generalCoach.trim(),
                    generalLocation.trim(),
                    generalNotes.trim()
                )
            }
        }
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = generalTitle,
                onValueChange = { generalTitle = it },
                label = { Text("メニュー名 (例: シートノック)") },
                shape = AppInputFieldShape,
                modifier = Modifier.fillMaxWidth()
            )

            // カテゴリ選択（複数選択可）
            Text("練習カテゴリ（複数選択可）", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                categoryOptions.forEach { cat ->
                    CompactSelectChip(
                        selected = hasPracticeCategory(generalCategory, cat),
                        onClick = {
                            val nextCat = togglePracticeCategory(generalCategory, cat)
                            generalCategory = nextCat
                            if (isBreakCategory(nextCat) && editingItem == null) {
                                generalCoach = ""
                            }
                        }
                    ) {
                        Text(cat, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            OutlinedTextField(
                value = generalDuration,
                onValueChange = { generalDuration = it.filter(Char::isDigit).take(3) },
                label = { Text("所要時間（分）") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = AppInputFieldShape,
                modifier = Modifier.fillMaxWidth()
            )

            // 担当コーチ選択（不参加になった既割当コーチも解除できるよう表示）
            Text("担当コーチ", style = MaterialTheme.typography.labelMedium)
            val generalCoachOptions = resolveCoachOptions(
                availableCoaches = participatingCoaches,
                selectedCoaches = listOfNotNull(generalCoach.ifBlank { null })
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                generalCoachOptions.forEach { opt ->
                    CompactSelectChip(
                        selected = opt.isSelected,
                        selectedContainerColor = if (opt.isParticipating) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                        selectedBorderColor = if (opt.isParticipating) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        onClick = { generalCoach = if (opt.isSelected) "" else opt.name }
                    ) {
                        Text(
                            text = if (opt.isParticipating) opt.name else "${opt.name} (不参加)",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (!opt.isParticipating) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            OutlinedTextField(
                value = generalLocation,
                onValueChange = { generalLocation = it },
                label = { Text("練習場所 (例: 内野・外野)") },
                shape = AppInputFieldShape,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = generalNotes,
                onValueChange = { generalNotes = it },
                label = { Text("内容・メモ (例: 走者付き、サイン確認)") },
                shape = AppInputFieldShape,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
internal fun PracticeCustomCoachDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var customCoachInput by remember { mutableStateOf("") }
    AppFormBottomSheet(
        title = "指導者・コーチの追加",
        onDismiss = onDismiss,
        confirmText = "追加",
        confirmEnabled = customCoachInput.isNotBlank(),
        onConfirm = {
            if (customCoachInput.isNotBlank()) {
                onConfirm(customCoachInput.trim())
            }
        }
    ) {
        OutlinedTextField(
            value = customCoachInput,
            onValueChange = { customCoachInput = it },
            label = { Text("コーチ名 (例: お父さんコーチA)") },
            shape = AppInputFieldShape,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun PracticeGuestPlayerDialog(
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit
) {
    var guestPlayerInput by remember { mutableStateOf("") }
    AppFormBottomSheet(
        title = "体験生の追加（当日参加）",
        subtitle = "当日のみ参加する体験生の名前を入力してください（複数人は読点「、」や改行でまとめて追加できます）。",
        onDismiss = onDismiss,
        confirmText = "追加",
        confirmEnabled = guestPlayerInput.isNotBlank(),
        onConfirm = {
            val entries = guestPlayerInput
                .split("\n", "、", ",", "・")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            onConfirm(entries)
        }
    ) {
        OutlinedTextField(
            value = guestPlayerInput,
            onValueChange = { guestPlayerInput = it },
            label = { Text("体験生名 (例: たろう(3年))") },
            shape = AppInputFieldShape,
            minLines = 1,
            maxLines = 3,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
