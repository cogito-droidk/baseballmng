package com.example.baseballscoresheet.ui.practice

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.RotationStationTemplate
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet

/**
 * ローテーションのステーション練習テンプレート選択・追加・編集・削除ダイアログ。
 * 攻撃・守備などのカテゴリで絞り込んでワンタップ選択でき、テンプレート自体の管理も可能。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StationTemplatePickerDialog(
    templates: List<RotationStationTemplate>,
    initialCategoryFilter: String = "すべて",
    onSelect: (RotationStationTemplate) -> Unit,
    onSaveTemplate: (RotationStationTemplate) -> Unit,
    onDeleteTemplate: (Long) -> Unit,
    onResetDefault: () -> Unit,
    onDismiss: () -> Unit
) {
    val filterCategories = STATION_TEMPLATE_FILTER_OPTIONS
    var selectedFilter by remember {
        mutableStateOf(if (initialCategoryFilter in filterCategories) initialCategoryFilter else "すべて")
    }
    var showEditForm by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var editingTemplate by remember { mutableStateOf<RotationStationTemplate?>(null) }

    var formTitle by remember { mutableStateOf("") }
    var formCategory by remember { mutableStateOf("攻撃") }
    var formLocation by remember { mutableStateOf("") }
    var formDescription by remember { mutableStateOf("") }

    fun openForm(template: RotationStationTemplate?) {
        editingTemplate = template
        formTitle = template?.title ?: ""
        formCategory = template?.category ?: if (selectedFilter != "すべて") selectedFilter else "攻撃"
        formLocation = template?.location ?: ""
        formDescription = template?.description ?: ""
        showEditForm = true
    }

    val filtered = remember(templates, selectedFilter) {
        if (selectedFilter == "すべて") templates else templates.filter { it.category == selectedFilter }
    }

    AppFormBottomSheet(
        title = "練習テンプレから選択",
        onDismiss = onDismiss,
        dismissText = "閉じる",
        scrollable = false
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 440.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // カテゴリフィルタ
            LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                items(filterCategories, key = { it }) { cat ->
                    CompactSelectChip(
                        selected = selectedFilter == cat,
                        onClick = { selectedFilter = cat }
                    ) {
                        Text(
                            text = cat,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selectedFilter == cat) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }

            // 新規テンプレート追加・初期化ボタン
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = { openForm(null) },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("新しい練習テンプレを追加", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
                TextButton(
                    onClick = { showResetConfirm = true },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text("初期に戻す", style = MaterialTheme.typography.labelSmall)
                }
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "該当するテンプレートがありません",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.id }) { tpl ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(tpl) },
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = tpl.category,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                        Text(
                                            text = tpl.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (tpl.location.isNotBlank() || tpl.description.isNotBlank()) {
                                        val sub = listOfNotNull(
                                            tpl.location.takeIf { it.isNotBlank() },
                                            tpl.description.takeIf { it.isNotBlank() }
                                        ).joinToString(" / ")
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { openForm(tpl) },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.Edit,
                                            contentDescription = "編集",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteTemplate(tpl.id) },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.Delete,
                                            contentDescription = "削除",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("練習テンプレを初期状態に戻しますか？") },
            text = { Text("現在の練習テンプレートは初期データ一式に置き換わります。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        onResetDefault()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("初期に戻す")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("キャンセル")
                }
            }
        )
    }

    if (showEditForm) {
        val editCategories = STATION_TEMPLATE_CATEGORY_OPTIONS
        AppFormBottomSheet(
            title = if (editingTemplate != null) "練習テンプレを編集" else "練習テンプレを追加",
            onDismiss = { showEditForm = false },
            confirmText = "保存",
            confirmEnabled = formTitle.isNotBlank(),
            onConfirm = {
                if (formTitle.isNotBlank()) {
                    onSaveTemplate(
                        RotationStationTemplate(
                            id = editingTemplate?.id ?: System.currentTimeMillis(),
                            title = formTitle.trim(),
                            category = formCategory,
                            location = formLocation.trim(),
                            description = formDescription.trim()
                        )
                    )
                    showEditForm = false
                }
            }
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = formTitle,
                    onValueChange = { formTitle = it },
                    label = { Text("練習メニュー名 (例: トスバッティング)") },
                    shape = RoundedCornerShape(8.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("カテゴリ", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    editCategories.forEach { cat ->
                        CompactSelectChip(
                            selected = formCategory == cat,
                            onClick = { formCategory = cat }
                        ) {
                            Text(cat, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                OutlinedTextField(
                    value = formLocation,
                    onValueChange = { formLocation = it },
                    label = { Text("場所 (例: 一塁側、内野)") },
                    shape = RoundedCornerShape(8.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = formDescription,
                    onValueChange = { formDescription = it },
                    label = { Text("説明・ポイント (任意)") },
                    shape = RoundedCornerShape(8.dp),
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
