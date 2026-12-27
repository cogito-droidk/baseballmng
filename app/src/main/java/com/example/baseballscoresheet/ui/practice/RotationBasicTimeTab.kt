package com.example.baseballscoresheet.ui.practice

import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RotationBasicTimeTab(
    title: String,
    onTitleChange: (String) -> Unit,
    category: String,
    categoryOptions: List<String>,
    onCategoryChange: (String) -> Unit,
    groupCount: Int,
    onGroupCountChange: (Int) -> Unit,
    durationMinutes: String,
    onDurationMinutesChange: (String) -> Unit,
    rounds: Int,
    onRoundsChange: (Int) -> Unit,
    restBetweenRoundsMinutes: Int,
    onRestBetweenRoundsChange: (Int) -> Unit,
    onNextTab: () -> Unit
) {
    val dur = (durationMinutes.toIntOrNull() ?: 5).coerceAtLeast(0)
    val safeRounds = rounds.coerceAtLeast(1)
    val singleSetTotal = dur + restBetweenRoundsMinutes.coerceAtLeast(0)
    val totalDuration = calculateRotationTotalMinutes(dur, restBetweenRoundsMinutes, safeRounds)
    val restSummary = if (restBetweenRoundsMinutes > 0) {
        "（練習${dur}分 + 給水${restBetweenRoundsMinutes}分）"
    } else {
        "${dur}分"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 基本情報カード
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
                Text(
                    text = "基本情報",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = onTitleChange,
                    label = { Text("メニュー名 (例: 守備走塁ローテーション)") },
                    shape = AppInputFieldShape,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "カテゴリ（複数選択可）",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        categoryOptions.forEach { cat ->
                            CompactSelectChip(
                                selected = hasPracticeCategory(category, cat),
                                onClick = { onCategoryChange(togglePracticeCategory(category, cat)) }
                            ) {
                                Text(cat, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }

        // 構成・時間設定カード
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "構成・時間設定",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "${groupCount}箇所 (A〜${('A'.code + groupCount - 1).toChar()}班)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                // 箇所数選択
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "ステーション数（班数）",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        (2..6).forEach { count ->
                            val endLetter = ('A'.code + count - 1).toChar()
                            CompactSelectChip(
                                selected = groupCount == count,
                                onClick = { onGroupCountChange(count) }
                            ) {
                                Text("${count}箇所 (A-$endLetter)", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                // 1セット時間 ＆ 周回数
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = durationMinutes,
                        onValueChange = { onDurationMinutesChange(it.filter(Char::isDigit)) },
                        label = { Text("1セット時間 (分)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = AppInputFieldShape,
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = rounds.toString(),
                        onValueChange = { raw ->
                            val digits = raw.filter(Char::isDigit)
                            onRoundsChange((digits.toIntOrNull() ?: 1).coerceAtLeast(1))
                        },
                        label = { Text("セット数 (周回)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = AppInputFieldShape,
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                // セット間給水・移動
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "セット間の給水・移動",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = if (restBetweenRoundsMinutes == 0) "なし" else "${restBetweenRoundsMinutes}分 / 回",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0 to "なし", 1 to "1分", 2 to "2分(推奨)", 3 to "3分", 5 to "5分").forEach { (min, label) ->
                                CompactSelectChip(
                                    selected = restBetweenRoundsMinutes == min,
                                    onClick = { onRestBetweenRoundsChange(min) }
                                ) {
                                    Text(label, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }

                // 合計時間プレビュー
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "合計所要時間",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                            Text(
                                text = "$restSummary × ${rounds}回",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Text(
                            text = "計 ${totalDuration}分",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // 次タブへの誘導ボタン
        FilledTonalButton(
            onClick = onNextTab,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("次へ：各ステーションのメニュー・コーチを設定 →", fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}
