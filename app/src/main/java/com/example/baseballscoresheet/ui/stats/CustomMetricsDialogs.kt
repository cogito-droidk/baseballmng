package com.example.baseballscoresheet.ui.stats

import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.CustomMetricEvaluator
import com.example.baseballscoresheet.data.CustomMetricFormat
import com.example.baseballscoresheet.data.CustomMetricTarget
import com.example.baseballscoresheet.data.CustomStatsMetric
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.DeleteConfirmDialog
import com.example.baseballscoresheet.ui.components.DeleteConfirmFormatter
import com.example.baseballscoresheet.ui.components.NeutralTag

@Composable
fun CustomMetricsManageDialog(
    metrics: List<CustomStatsMetric>,
    initialTarget: CustomMetricTarget,
    onSaveMetric: (
        existingId: Long?,
        name: String,
        target: CustomMetricTarget,
        formula: String,
        format: CustomMetricFormat,
        higherIsBetter: Boolean
    ) -> Unit,
    onDeleteMetric: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var editingMetric by remember { mutableStateOf<CustomStatsMetric?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var deletingMetric by remember { mutableStateOf<CustomStatsMetric?>(null) }

    val isAtLimit = metrics.size >= CustomMetricEvaluator.MAX_CUSTOM_METRICS

    AppFormBottomSheet(
        title = "カスタム成績指標（${metrics.size} / ${CustomMetricEvaluator.MAX_CUSTOM_METRICS}件）",
        subtitle = "既存データを使った独自の計算式を追加できます。登録した指標は個人成績表・選手詳細・エクスポートに反映されます。",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            OutlinedButton(
                onClick = { showCreateDialog = true },
                enabled = !isAtLimit,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(AppSpacing.xs))
                Text(if (isAtLimit) "登録上限（20件）に達しています" else "新しい指標を追加")
            }

            if (metrics.isEmpty()) {
                Text(
                    text = "まだカスタム指標はありません。\n例: 四球率 = BB / PA、長打率簡易 = TB / AB",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = AppSpacing.sm)
                )
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                metrics.forEachIndexed { idx, metric ->
                    if (idx > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = AppSpacing.xs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                NeutralTag(text = metric.target.label)
                                Text(
                                    text = metric.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${metric.formula}  （表示: ${metric.format.label}）",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row {
                            IconButton(onClick = { editingMetric = metric }) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = "編集"
                                )
                            }
                            IconButton(onClick = { deletingMetric = metric }) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = "削除",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CustomMetricEditorDialog(
            initial = null,
            defaultTarget = initialTarget,
            onSave = { name, target, formula, format, higherIsBetter ->
                onSaveMetric(null, name, target, formula, format, higherIsBetter)
                showCreateDialog = false
            },
            onDismiss = { showCreateDialog = false }
        )
    }

    editingMetric?.let { target ->
        CustomMetricEditorDialog(
            initial = target,
            defaultTarget = target.target,
            onSave = { name, metricTarget, formula, format, higherIsBetter ->
                onSaveMetric(target.id, name, metricTarget, formula, format, higherIsBetter)
                editingMetric = null
            },
            onDismiss = { editingMetric = null }
        )
    }

    deletingMetric?.let { target ->
        DeleteConfirmDialog(
            content = DeleteConfirmFormatter.forCustomMetric(metricName = target.name),
            onConfirm = {
                onDeleteMetric(target.id)
                deletingMetric = null
            },
            onDismiss = { deletingMetric = null }
        )
    }
}

@Composable
private fun CustomMetricEditorDialog(
    initial: CustomStatsMetric?,
    defaultTarget: CustomMetricTarget,
    onSave: (
        name: String,
        target: CustomMetricTarget,
        formula: String,
        format: CustomMetricFormat,
        higherIsBetter: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var target by remember { mutableStateOf(initial?.target ?: defaultTarget) }
    var formula by remember { mutableStateOf(initial?.formula ?: "") }
    var format by remember { mutableStateOf(initial?.format ?: CustomMetricFormat.DECIMAL2) }
    var higherIsBetter by remember { mutableStateOf(initial?.higherIsBetter ?: true) }
    val variables = remember(target) { CustomMetricEvaluator.variablesFor(target) }
    val isFormulaTooLong = formula.length > CustomMetricEvaluator.MAX_FORMULA_LENGTH
    val validationError = remember(formula, target) {
        when {
            formula.isBlank() -> null
            formula.length > CustomMetricEvaluator.MAX_FORMULA_LENGTH ->
                "計算式は${CustomMetricEvaluator.MAX_FORMULA_LENGTH}文字以内で入力してください"
            else -> CustomMetricEvaluator.validate(formula, target)
        }
    }
    val canSave = name.isNotBlank() && formula.isNotBlank() && !isFormulaTooLong && validationError == null

    AppFormBottomSheet(
        title = if (initial == null) "カスタム指標を追加" else "カスタム指標を編集",
        onDismiss = onDismiss,
        confirmText = "保存",
        onConfirm = { onSave(name.trim(), target, formula.trim(), format, higherIsBetter) },
        confirmEnabled = canSave
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Text("対象", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                CustomMetricTarget.entries.forEach { t ->
                    FilterChip(
                        selected = target == t,
                        onClick = { target = t },
                        label = { Text(t.label) }
                    )
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("指標名（例: 四球率）") },
                singleLine = true,
                shape = AppInputFieldShape,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = formula,
                onValueChange = { formula = it },
                label = { Text("計算式（例: (H + BB) / PA）") },
                isError = validationError != null,
                supportingText = {
                    val countLabel = "${formula.length} / ${CustomMetricEvaluator.MAX_FORMULA_LENGTH}文字"
                    if (validationError != null) {
                        Text("$validationError ($countLabel)")
                    } else {
                        Text("四則演算 (+ - * /) と括弧 () が使えます（$countLabel）")
                    }
                },
                singleLine = true,
                shape = AppInputFieldShape,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "項目をタップして式に挿入",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                listOf("+", "-", "*", "/", "(", ")").forEach { op ->
                    AssistChip(
                        onClick = { formula = if (formula.isBlank()) op else "$formula $op " },
                        label = { Text(op) }
                    )
                }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                variables.forEach { v ->
                    AssistChip(
                        onClick = {
                            formula = if (formula.isBlank()) v.code else "${formula.trimEnd()} ${v.code}"
                        },
                        label = { Text("${v.code} (${v.label})") }
                    )
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.xs))
            Text("表示形式", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                CustomMetricFormat.entries.forEach { fmt ->
                    FilterChip(
                        selected = format == fmt,
                        onClick = { format = fmt },
                        label = { Text(fmt.label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("大きい方が良い指標", style = MaterialTheme.typography.labelLarge)
                Switch(
                    checked = higherIsBetter,
                    onCheckedChange = { higherIsBetter = it }
                )
            }
        }
    }
}
