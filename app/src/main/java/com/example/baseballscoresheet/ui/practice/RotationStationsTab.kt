package com.example.baseballscoresheet.ui.practice

import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.RotationStation
import com.example.baseballscoresheet.data.RotationStationTemplate
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.MenuBook
import com.example.baseballscoresheet.ui.icons.outlined.Shuffle

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RotationStationsTab(
    stations: List<RotationStation>,
    selectedStationIndex: Int,
    onSelectStation: (Int) -> Unit,
    category: String,
    availableCoaches: List<String>,
    stationTemplates: List<RotationStationTemplate>,
    expandedDescriptionStationIds: MutableMap<String, Boolean>,
    onApplyCategoryTemplates: (String) -> Unit,
    onAssignCoachesRandomly: () -> Unit,
    onOpenTemplatePicker: (Int) -> Unit,
    onSaveStationTemplate: (RotationStationTemplate) -> Unit,
    onUpdateStation: (Int, RotationStation) -> Unit,
    onNextTab: () -> Unit
) {
    val context = LocalContext.current
    val safeIdx = selectedStationIndex.coerceIn(0, (stations.size - 1).coerceAtLeast(0))

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 攻撃・守備テンプレート一括反映バー
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = { onApplyCategoryTemplates("攻撃") },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Text("攻撃テンプレ一括", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
            FilledTonalButton(
                onClick = { onApplyCategoryTemplates("守備") },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Text("守備テンプレ一括", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }

        // 担当コーチランダム均等割当ボタン
        OutlinedButton(
            onClick = onAssignCoachesRandomly,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Icon(
                Icons.Outlined.Shuffle,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "担当コーチをランダム均等割当",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
        }

        // ステーション切替チップバー
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(stations.size) { idx ->
                val isSelected = idx == safeIdx
                val st = stations[idx]
                val coachCount = st.getEffectiveCoachNames().size
                val shortTitle = st.title.trim().ifEmpty { "未設定" }

                Surface(
                    modifier = Modifier.clickable { onSelectStation(idx) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "ST${idx + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = if (coachCount > 0) "担当${coachCount}" else "担当なし",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Text(
                            text = if (shortTitle.length > 9) shortTitle.take(9) + "…" else shortTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // 選択中ステーションの編集カード
        val st = stations.getOrNull(safeIdx)
        if (st != null) {
            val trimmedTitle = st.title.trim()
            val isAlreadyTemplate = trimmedTitle.isNotEmpty() && stationTemplates.any {
                it.title.trim().equals(trimmedTitle, ignoreCase = true)
            }
            val templateCategoryForSave = when {
                category.contains("守備") -> "守備"
                category.contains("攻撃") -> "攻撃"
                category.contains("走塁") -> "走塁"
                else -> "その他"
            }
            val isDescriptionExpanded = expandedDescriptionStationIds[st.id] ?: st.description.isNotBlank()

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // ヘッダー＋テンプレート操作
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primary,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "ST${safeIdx + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Text(
                                text = "開始時: ${('A'.code + safeIdx).toChar()}班",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        TextButton(
                            onClick = { onOpenTemplatePicker(safeIdx) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("テンプレから選択", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                    }

                    // 練習内容
                    OutlinedTextField(
                        value = st.title,
                        onValueChange = { onUpdateStation(safeIdx, st.copy(title = it)) },
                        label = { Text("練習内容 (例: トスバッティング)") },
                        shape = AppInputFieldShape,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // テンプレ未登録ならワンタップ登録ボタンを表示
                    if (trimmedTitle.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!isAlreadyTemplate) {
                                FilledTonalButton(
                                    onClick = {
                                        onSaveStationTemplate(
                                            RotationStationTemplate(
                                                id = System.currentTimeMillis(),
                                                title = trimmedTitle,
                                                category = templateCategoryForSave,
                                                location = st.location.trim(),
                                                description = st.description.trim()
                                            )
                                        )
                                        Toast.makeText(
                                            context,
                                            "「$trimmedTitle」を${templateCategoryForSave}テンプレに登録しました",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("テンプレに登録", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "テンプレ登録済",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    // 練習場所
                    OutlinedTextField(
                        value = st.location,
                        onValueChange = { onUpdateStation(safeIdx, st.copy(location = it)) },
                        label = { Text("練習場所 (例: 一塁側、外野)") },
                        shape = AppInputFieldShape,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // 練習説明・ポイント（任意・折りたたみ）
                    if (isDescriptionExpanded) {
                        OutlinedTextField(
                            value = st.description,
                            onValueChange = { onUpdateStation(safeIdx, st.copy(description = it)) },
                            label = { Text("練習説明・ポイント (任意)") },
                            shape = AppInputFieldShape,
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        TextButton(
                            onClick = { expandedDescriptionStationIds[st.id] = true },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("説明・ポイントを追加 (任意)", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // 担当コーチ複数選択
                    val selectedCoaches = st.getEffectiveCoachNames()
                    val coachOptions = resolveCoachOptions(availableCoaches, selectedCoaches)
                    val otherStationMap = buildMap {
                        stations.forEachIndexed { i, station ->
                            if (i != safeIdx) {
                                station.getEffectiveCoachNames().forEach { name ->
                                    put(name, i + 1)
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "担当コーチ",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (coachOptions.isEmpty()) {
                            Text(
                                text = "参加コーチが設定されていません",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                coachOptions.forEach { opt ->
                                    val cName = opt.name
                                    val isSelected = opt.isSelected
                                    val otherStNum = otherStationMap[cName]
                                    val isAssignedToOther = otherStNum != null

                                    CompactSelectChip(
                                        selected = isSelected,
                                        enabled = !isAssignedToOther || isSelected,
                                        selectedContainerColor = if (opt.isParticipating) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.errorContainer
                                        },
                                        selectedBorderColor = if (opt.isParticipating) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        },
                                        onClick = {
                                            val newCoaches = if (isSelected) {
                                                selectedCoaches.filter { it != cName }
                                            } else {
                                                selectedCoaches + cName
                                            }
                                            onUpdateStation(
                                                safeIdx,
                                                st.copy(
                                                    coachNames = newCoaches,
                                                    coachName = newCoaches.joinToString("・")
                                                )
                                            )
                                        }
                                    ) {
                                        when {
                                            !opt.isParticipating -> {
                                                Text(
                                                    text = "$cName (不参加・タップで解除)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onErrorContainer
                                                )
                                            }

                                            isAssignedToOther && !isSelected -> {
                                                Text(
                                                    text = "$cName (ST$otherStNum)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                                )
                                            }

                                            else -> {
                                                Text(cName, style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 前後ステーション切替バー
        if (stations.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { onSelectStation((safeIdx - 1).coerceAtLeast(0)) },
                    enabled = safeIdx > 0
                ) {
                    Text("← 前のST")
                }
                Text(
                    text = "ST${safeIdx + 1} / ${stations.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = { onSelectStation((safeIdx + 1).coerceAtMost(stations.size - 1)) },
                    enabled = safeIdx < stations.size - 1
                ) {
                    Text("次のST →")
                }
            }
        }

        FilledTonalButton(
            onClick = onNextTab,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("次へ：班分け（メンバー割当）を確認 →", fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}
