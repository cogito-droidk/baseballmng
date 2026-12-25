package com.example.baseballscoresheet.ui.message

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.AttendanceRecord
import com.example.baseballscoresheet.data.DispatchPlan
import com.example.baseballscoresheet.data.MessageAudience
import com.example.baseballscoresheet.data.PracticeMatchContactSettings
import com.example.baseballscoresheet.data.PracticeMatchMessageBuilder
import com.example.baseballscoresheet.data.PracticeMatchMessageTemplate
import com.example.baseballscoresheet.data.PracticePlan
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.EmptyStateView
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.FactCheck
import com.example.baseballscoresheet.ui.icons.outlined.CalendarToday
import com.example.baseballscoresheet.ui.icons.outlined.DirectionsCar
import com.example.baseballscoresheet.ui.icons.outlined.RestartAlt

/**
 * 既存の配車計画・出欠記録・練習計画から日時・会場・出欠・配車メモを差し込む選択シート。
 */
@Composable
internal fun ScheduleImportSheet(
    dispatchPlans: List<DispatchPlan>,
    attendanceRecords: List<AttendanceRecord>,
    practicePlans: List<PracticePlan>,
    onSelectDispatchPlan: (DispatchPlan) -> Unit,
    onSelectAttendanceRecord: (AttendanceRecord) -> Unit,
    onSelectPracticePlan: (PracticePlan) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    AppFormBottomSheet(
        title = "予定・出欠・配車から差し込み",
        subtitle = "登録済みの予定を選ぶと日時・会場・出欠・配車メモを自動入力します",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        PrimaryTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("配車 (${dispatchPlans.size})", maxLines = 1, softWrap = false) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("出欠 (${attendanceRecords.size})", maxLines = 1, softWrap = false) }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("練習 (${practicePlans.size})", maxLines = 1, softWrap = false) }
            )
        }

        Spacer(modifier = Modifier.height(AppSpacing.md))

        when (selectedTab) {
            0 -> {
                if (dispatchPlans.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Outlined.DirectionsCar,
                        title = "配車計画がありません",
                        description = "配車設定を作成すると、集合時間・会場・配車メモをここから1タップで差し込めます"
                    )
                } else {
                    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                        dispatchPlans.take(20).forEachIndexed { index, plan ->
                            if (index > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectDispatchPlan(plan)
                                        onDismiss()
                                    }
                                    .padding(AppSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = plan.title.ifBlank { plan.destination.ifBlank { "配車計画" } },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                                    NeutralTag(text = plan.date.ifBlank { "日付未設定" })
                                }
                                val meta = listOfNotNull(
                                    plan.destination.takeIf { it.isNotBlank() }?.let { "会場: $it" },
                                    plan.meetingTime.takeIf { it.isNotBlank() }?.let { "集合: $it" },
                                    if (plan.assignments.isNotEmpty()) "配車 ${plan.assignments.size}台" else null
                                ).joinToString(" ・ ")
                                if (meta.isNotEmpty()) {
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                if (attendanceRecords.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.AutoMirrored.Outlined.FactCheck,
                        title = "出欠記録がありません",
                        description = "出欠管理を登録すると、参加予定人数をここから1タップで差し込めます"
                    )
                } else {
                    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                        attendanceRecords.take(20).forEachIndexed { index, record ->
                            if (index > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectAttendanceRecord(record)
                                        onDismiss()
                                    }
                                    .padding(AppSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = record.title.ifBlank { "出欠記録" },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                                    NeutralTag(text = record.date.ifBlank { "日付未設定" })
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                if (practicePlans.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Outlined.CalendarToday,
                        title = "練習計画がありません",
                        description = "練習メニューを登録すると、日時・会場をここから1タップで差し込めます"
                    )
                } else {
                    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                        practicePlans.take(20).forEachIndexed { index, plan ->
                            if (index > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectPracticePlan(plan)
                                        onDismiss()
                                    }
                                    .padding(AppSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = plan.title.ifBlank { "練習計画" },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                                    NeutralTag(text = plan.date.ifBlank { "日付未設定" })
                                }
                                val meta = listOfNotNull(
                                    plan.startTime.takeIf { it.isNotBlank() }?.let { "開始: $it" },
                                    plan.location.takeIf { it.isNotBlank() }?.let { "会場: $it" }
                                ).joinToString(" ・ ")
                                if (meta.isNotEmpty()) {
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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

/**
 * チーム独自の挨拶文・署名・定番ルール（試合球・審判・ユニフォーム・持ち物）を保存するシート。
 */
@Composable
internal fun ContactDefaultsSheet(
    currentSettings: PracticeMatchContactSettings,
    onSave: (PracticeMatchContactSettings) -> Unit,
    onDismiss: () -> Unit
) {
    var greeting by remember(currentSettings) { mutableStateOf(currentSettings.defaultGreeting) }
    var signature by remember(currentSettings) { mutableStateOf(currentSettings.defaultSignature) }
    var ballRule by remember(currentSettings) { mutableStateOf(currentSettings.defaultBallRule) }
    var umpireRule by remember(currentSettings) { mutableStateOf(currentSettings.defaultUmpireRule) }
    var uniformNote by remember(currentSettings) { mutableStateOf(currentSettings.defaultUniformNote) }
    var belongingsNote by remember(currentSettings) { mutableStateOf(currentSettings.defaultBelongingsNote) }

    AppFormBottomSheet(
        title = "チーム定番ルール・挨拶設定",
        subtitle = "次回以降のメッセージ生成に自動で差し込まれます",
        onDismiss = onDismiss,
        confirmText = "保存",
        onConfirm = {
            onSave(
                currentSettings.copy(
                    defaultGreeting = greeting,
                    defaultSignature = signature,
                    defaultBallRule = ballRule,
                    defaultUmpireRule = umpireRule,
                    defaultUniformNote = uniformNote,
                    defaultBelongingsNote = belongingsNote
                )
            )
            onDismiss()
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
            OutlinedTextField(
                value = greeting,
                onValueChange = { greeting = it },
                label = { Text("定番の挨拶文（空欄時は用途別の標準文）") },
                placeholder = { Text("例：いつも大変お世話になっております。") },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = signature,
                onValueChange = { signature = it },
                label = { Text("署名・連絡先（空欄時は自チーム名）") },
                placeholder = { Text("例：青葉サンダース 試合担当 佐藤") },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = ballRule,
                onValueChange = { ballRule = it },
                label = { Text("試合球の定番ルール") },
                placeholder = { Text(PracticeMatchContactSettings.DEFAULT_BALL_RULE) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = umpireRule,
                onValueChange = { umpireRule = it },
                label = { Text("審判の定番ルール") },
                placeholder = { Text(PracticeMatchContactSettings.DEFAULT_UMPIRE_RULE) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = uniformNote,
                onValueChange = { uniformNote = it },
                label = { Text("保護者向け：ユニフォーム定番") },
                placeholder = { Text(PracticeMatchContactSettings.DEFAULT_UNIFORM_NOTE) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = belongingsNote,
                onValueChange = { belongingsNote = it },
                label = { Text("保護者向け：持ち物定番") },
                placeholder = { Text(PracticeMatchContactSettings.DEFAULT_BELONGINGS_NOTE) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * テンプレート管理シート（ビルトインのカスタマイズ・初期リセット・カスタム新規作成/削除）。
 */
@Composable
internal fun TemplateManagerSheet(
    settings: PracticeMatchContactSettings,
    onSaveSettings: (PracticeMatchContactSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val allTemplates = remember(settings) { PracticeMatchMessageBuilder.resolveTemplates(settings) }
    val builtInIds = remember { PracticeMatchMessageBuilder.builtInTemplates().map { it.id }.toSet() }

    var editingTemplate by remember { mutableStateOf<PracticeMatchMessageTemplate?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }
    var templateToDelete by remember { mutableStateOf<PracticeMatchMessageTemplate?>(null) }
    var templateToReset by remember { mutableStateOf<PracticeMatchMessageTemplate?>(null) }

    AppFormBottomSheet(
        title = "テンプレート管理",
        subtitle = "標準テンプレートの文面変更や独自テンプレートの追加ができます",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
            OutlinedButton(
                onClick = {
                    isCreatingNew = true
                    editingTemplate = PracticeMatchMessageTemplate(
                        id = "custom_${System.currentTimeMillis()}",
                        name = "",
                        audience = MessageAudience.OPPONENT,
                        bodyTemplate = """
                            {{opponent_team}} 関係者様

                            {{greeting}}
                            {{my_team}}です。

                            ・日程：{{date}}
                            ・会場：{{venue}}

                            よろしくお願いいたします。
                            {{signature}}
                        """.trimIndent(),
                        isBuiltInOverride = false
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(AppSpacing.xs))
                Text("新しいテンプレートを作成")
            }

            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                allTemplates.forEachIndexed { index, template ->
                    if (index > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    val isBuiltIn = template.id in builtInIds
                    val isCustomized = settings.customTemplates.any { it.id == template.id }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            Text(
                                text = template.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                                NeutralTag(text = template.audience.label)
                                if (isBuiltIn && isCustomized) {
                                    NeutralTag(text = "カスタム済", accent = true)
                                } else if (!isBuiltIn) {
                                    NeutralTag(text = "独自", accent = true)
                                }
                            }
                        }

                        if (isBuiltIn && isCustomized) {
                            IconButton(onClick = { templateToReset = template }) {
                                Icon(
                                    imageVector = Icons.Outlined.RestartAlt,
                                    contentDescription = "初期文面に戻す"
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                isCreatingNew = false
                                editingTemplate = template
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "編集"
                            )
                        }
                        if (!isBuiltIn) {
                            IconButton(onClick = { templateToDelete = template }) {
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

    editingTemplate?.let { target ->
        TemplateEditorSheet(
            initial = target,
            isNew = isCreatingNew,
            isBuiltIn = target.id in builtInIds,
            onSave = { saved ->
                val updatedList = settings.customTemplates
                    .filterNot { it.id == saved.id } + saved.copy(isBuiltInOverride = saved.id in builtInIds)
                onSaveSettings(settings.copy(customTemplates = updatedList))
                editingTemplate = null
            },
            onDismiss = { editingTemplate = null }
        )
    }

    templateToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { templateToDelete = null },
            title = { Text("テンプレートを削除しますか？") },
            text = { Text("「${target.name}」を削除します。この操作は取り消せません。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        val updatedList = settings.customTemplates.filterNot { it.id == target.id }
                        onSaveSettings(settings.copy(customTemplates = updatedList))
                        templateToDelete = null
                    }
                ) {
                    Text("削除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { templateToDelete = null }) {
                    Text("キャンセル")
                }
            }
        )
    }

    templateToReset?.let { target ->
        AlertDialog(
            onDismissRequest = { templateToReset = null },
            title = { Text("初期文面に戻しますか？") },
            text = { Text("「${target.name}」のカスタマイズを破棄し、標準テンプレートへ戻します。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        val updatedList = settings.customTemplates.filterNot { it.id == target.id }
                        onSaveSettings(settings.copy(customTemplates = updatedList))
                        templateToReset = null
                    }
                ) {
                    Text("戻す", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { templateToReset = null }) {
                    Text("キャンセル")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TemplateEditorSheet(
    initial: PracticeMatchMessageTemplate,
    isNew: Boolean,
    isBuiltIn: Boolean,
    onSave: (PracticeMatchMessageTemplate) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial.name) }
    var audience by remember(initial) { mutableStateOf(initial.audience) }
    var body by remember(initial) { mutableStateOf(initial.bodyTemplate) }

    val canSave = name.trim().isNotEmpty() && body.trim().isNotEmpty()

    AppFormBottomSheet(
        title = if (isNew) "テンプレートを作成" else "テンプレートを編集",
        subtitle = "下の差し込みタグをタップすると本文末尾に追加できます",
        onDismiss = onDismiss,
        confirmText = "保存",
        confirmEnabled = canSave,
        onConfirm = {
            if (canSave) {
                onSave(
                    initial.copy(
                        name = name.trim(),
                        audience = audience,
                        bodyTemplate = body.trim()
                    )
                )
            }
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("テンプレート名") },
                placeholder = { Text("例：雨天中止の連絡") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (!isBuiltIn) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    MessageAudience.entries.forEach { item ->
                        FilterChip(
                            selected = audience == item,
                            onClick = { audience = item },
                            leadingIcon = if (audience == item) {
                                { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            label = { Text(item.label, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text("テンプレート本文") },
                minLines = 7,
                maxLines = 14,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "差し込みタグ（タップで本文へ追加）",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                PracticeMatchMessageBuilder.availablePlaceholders.forEach { ph ->
                    AssistChip(
                        onClick = {
                            body = if (body.isEmpty() || body.endsWith("\n") || body.endsWith(" ")) {
                                body + ph.token
                            } else {
                                "$body ${ph.token}"
                            }
                        },
                        label = { Text(ph.label, maxLines = 1, softWrap = false) }
                    )
                }
            }
        }
    }
}
