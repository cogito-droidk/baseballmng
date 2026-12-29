package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.ui.components.NumberStepperRow
import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.ButtonBall
import com.example.baseballscoresheet.theme.ButtonBatting
import com.example.baseballscoresheet.theme.OutRed
import com.example.baseballscoresheet.ui.icons.outlined.ExpandLess
import com.example.baseballscoresheet.ui.icons.outlined.ExpandMore

internal enum class PlayInputStep {
    RESULT,
    FIELD,
    RUNNERS
}

@Composable
internal fun PlayStepBreadcrumbBar(
    currentStep: PlayInputStep,
    category: PlayCategory,
    detail: String,
    routePreview: String?,
    needsFieldPicker: Boolean,
    needsRunnerStep: Boolean,
    onStepSelected: (PlayInputStep) -> Unit
) {
    val fieldStepTitle = if (category == PlayCategory.HIT) "打球方向" else "守備・送球"
    val steps = buildList {
        add(Triple(PlayInputStep.RESULT, "結果", detail))
        if (needsFieldPicker) {
            add(Triple(PlayInputStep.FIELD, fieldStepTitle, routePreview ?: "任意"))
        }
        if (needsRunnerStep) {
            add(Triple(PlayInputStep.RUNNERS, "走者", "確認"))
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            steps.forEachIndexed { index, (step, title, value) ->
                val selected = currentStep == step
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onStepSelected(step) }
                        .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.size(20.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1
                        )
                        Text(
                            text = value,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (index < steps.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.width(AppSpacing.md),
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
internal fun PlayResultCategoryAndDetailSection(
    category: PlayCategory,
    detail: String,
    outs: Int,
    runner1: Player?,
    runner2: Player?,
    runner3: Player?,
    errorBattedBallType: String,
    onCategorySelected: (PlayCategory) -> Unit,
    onDetailSelected: (String) -> Unit,
    onErrorBattedBallTypeSelected: (String) -> Unit
) {
    val hasRunner1 = runner1 != null
    val hasRunner2 = runner2 != null
    val hasRunner3 = runner3 != null

    // 1. 3大カテゴリ下線タブ
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            val categories = listOf(
                Triple(PlayCategory.HIT, "ヒット", ButtonBall),
                Triple(PlayCategory.OUT, "アウト", OutRed),
                Triple(PlayCategory.WALK_OTHER, "四死球・他", ButtonBatting)
            )
            categories.forEach { (cat, label, accent) ->
                val selected = category == cat
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onCategorySelected(cat) }
                        .heightIn(min = 44.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(vertical = AppSpacing.sm),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .background(if (selected) accent else Color.Transparent)
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }

    Spacer(modifier = Modifier.height(AppSpacing.md))

    // 2. 詳細種別（2〜3列の均等グリッドで一望・ワンタップ選択）
    Text(
        text = "結果を選択（タップで次へ）",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(AppSpacing.sm))

    val sections = buildPlayButtonSections(category, outs, hasRunner1, hasRunner2, hasRunner3)
    val columns = if (category == PlayCategory.HIT) 2 else 3
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        sections.forEachIndexed { index, section ->
            if (index > 0) Spacer(modifier = Modifier.height(AppSpacing.xs))
            section.title?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            section.buttons.chunked(columns).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    rowItems.forEach { btn ->
                        val opt = btn.value
                        val selected = detail == opt
                        Surface(
                            onClick = { onDetailSelected(opt) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                if (selected) 1.5.dp else 1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.xs)
                            ) {
                                Text(
                                    text = btn.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    repeat(columns - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }

    // 2.5. エラー時の打球・送球種別（エラー選択時のみ表示・タップで次へ進む）
    if (detail == "エラー") {
        Spacer(modifier = Modifier.height(AppSpacing.md))
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(AppSpacing.md)) {
                Text(
                    text = "失策種別を選択（タップで守備位置へ進みます）",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(AppSpacing.sm))
                val errorBallTypes = listOf(
                    "ゴロ" to "ゴロ失策",
                    "フライ" to "フライ落球",
                    "ライナー" to "ライナー失策",
                    "送球" to "送球エラー",
                    "捕球" to "捕球エラー"
                )
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    errorBallTypes.chunked(3).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            rowItems.forEach { (key, label) ->
                                val selected = errorBattedBallType == key
                                Surface(
                                    onClick = { onErrorBattedBallTypeSelected(key) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = AppSpacing.xs)) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            repeat(3 - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlayResultFieldPickerSection(
    scoreInputMode: com.example.baseballscoresheet.data.ScoreInputMode = com.example.baseballscoresheet.data.ScoreInputMode.STANDARD,
    category: PlayCategory,
    detail: String,
    errorBattedBallType: String,
    autoCompleteGroundOut: Boolean,
    allowChaining: Boolean,
    selectedFielders: List<Int>,
    quickSuggestions: List<Pair<String, List<Int>>>,
    showBaseCoverSelector: Boolean,
    baseCoverSuffix: String?,
    deflectedBoundaryIndices: Set<Int>,
    hitBattedBallType: String?,
    isBuntHit: Boolean,
    hitLocation: String?,
    showFieldOptionsExpanded: Boolean,
    onToggleFieldOptionsExpanded: () -> Unit,
    onDeflectionBoundaryToggle: (Int) -> Unit,
    onFielderTapped: (Int) -> Unit,
    onUndoFielder: () -> Unit,
    onClearFielders: () -> Unit,
    onSuggestionSelected: (List<Int>) -> Unit,
    onChainDragged: (List<Int>) -> Unit,
    onGapTapped: (List<Int>) -> Unit = {},
    onBaseCoverSuffixChanged: (String?) -> Unit,
    onHitBattedBallTypeChanged: (String?) -> Unit,
    onBuntHitToggle: () -> Unit,
    onHitLocationChanged: (String?) -> Unit,
    onTexasHitToggle: () -> Unit,
    maxFielders: Int = 9
) {
    val hint = when {
        detail == "エラー" && errorBattedBallType == "送球" -> "送球元をタップ（自動-3補完）：投げた野手のエラーになります"
        detail == "エラー" && errorBattedBallType == "捕球" -> "送球元をタップ（自動-3補完）：受けた野手（例: 3=一塁手）のエラーになります"
        detail == "エラー" -> "失策した野手をタップ（${errorBattedBallType}）"
        detail == "打撃妨害" -> "妨害した野手をタップ（既定: 2=捕手）"
        autoCompleteGroundOut -> "1人目タップで「-3」自動補完 ／ なぞって一筆書き送球も可"
        detail == "併殺打" || detail == "三重殺" -> "候補タップ、または守備位置を指で一筆書きドラッグ（例:6→4→3）"
        category == PlayCategory.HIT -> "打球方向をタップ（左中間・右中間は1タップ可）"
        detail == "野選" -> "処理野手→送球先の順にタップ（例: 1→4 で 1FC4）"
        else -> "打球方向をタップ（省略可）"
    }
    FieldDirectionPicker(
        selectedFielders = selectedFielders,
        onFielderTapped = onFielderTapped,
        onUndoFielder = onUndoFielder,
        onClearFielders = onClearFielders,
        allowChaining = allowChaining,
        quickSuggestions = quickSuggestions,
        onSuggestionSelected = onSuggestionSelected,
        onChainDragged = onChainDragged,
        showOutfieldGapButtons = category == PlayCategory.HIT,
        hitLocation = hitLocation,
        onGapTapped = onGapTapped,
        helperHint = hint,
        maxFielders = maxFielders
    )

    // かんたんモードでは詳細オプション（打球種別・落下位置・バント安打・はじき・ベースカバー）を非表示
    if (scoreInputMode == com.example.baseballscoresheet.data.ScoreInputMode.SIMPLE) {
        return
    }

    val hasHitOptions = category == PlayCategory.HIT
    // 標準・詳細モード: 安打時は「打球種別（ゴロ / フライ / ライナー）」の横1行をフィールド図直下に常時表示
    if (hasHitOptions) {
        Spacer(modifier = Modifier.height(AppSpacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Text(
                text = "打球種別",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 2.dp)
            )
            listOf("ゴロ", "フライ", "ライナー").forEach { bt ->
                HitOptionToggleCell(
                    label = bt,
                    selected = hitBattedBallType == bt,
                    onClick = { onHitBattedBallTypeChanged(if (hitBattedBallType == bt) null else bt) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    val hasDeflectionOption = allowChaining && category != PlayCategory.HIT && selectedFielders.size >= 2
    val hasBaseCoverOption = showBaseCoverSelector && selectedFielders.isNotEmpty()
    if (hasDeflectionOption || hasBaseCoverOption || hasHitOptions) {
        Spacer(modifier = Modifier.height(AppSpacing.sm))
        val activeBadges = buildList {
            if (deflectedBoundaryIndices.isNotEmpty()) add("はじき")
            if (baseCoverSuffix != null) add("カバー$baseCoverSuffix")
            if (isBuntHit) add("バント安打")
            when (hitLocation) {
                "TEXAS" -> add("テキサス")
                "OVER" -> add("頭上")
                "FRONT" -> add("前方")
                "LINE" -> add("線上")
                "GAP" -> add("中間")
                null -> Unit
                else -> add(hitLocation)
            }
        }
        CollapsibleOptionCard(
            title = if (hasHitOptions) "落下位置・バント安打" else "はじき・ベースカバー",
            summary = activeBadges.joinToString(" / "),
            expanded = showFieldOptionsExpanded,
            onToggle = onToggleFieldOptionsExpanded
        ) {
            if (hasDeflectionOption) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "はじき(・):",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    for (idx in 0 until selectedFielders.size - 1) {
                        val isDeflected = idx in deflectedBoundaryIndices
                        val sep = if (isDeflected) "・" else "-"
                        FilterChip(
                            selected = isDeflected,
                            onClick = { onDeflectionBoundaryToggle(idx) },
                            label = { Text("${selectedFielders[idx]}$sep${selectedFielders[idx + 1]}", fontSize = 11.sp) },
                            modifier = Modifier.height(30.dp)
                        )
                    }
                }
            }
            if (hasBaseCoverOption) {
                if (hasDeflectionOption) Spacer(modifier = Modifier.height(AppSpacing.xs))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ベースカバー:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    BASE_COVER_OPTIONS.forEach { (code, label) ->
                        FilterChip(
                            selected = baseCoverSuffix == code,
                            onClick = { onBaseCoverSuffixChanged(if (baseCoverSuffix == code) null else code) },
                            label = { Text(label, fontSize = 11.sp) },
                            modifier = Modifier.height(30.dp)
                        )
                    }
                }
            }
            if (hasHitOptions) {
                PlayResultHitOptionsSection(
                    detail = detail,
                    isBuntHit = isBuntHit,
                    hitLocation = hitLocation,
                    onBuntHitToggle = onBuntHitToggle,
                    onHitLocationChanged = onHitLocationChanged,
                    onTexasHitToggle = onTexasHitToggle
                )
            }
        }
    }
}

@Composable
private fun RunnerScoredByErrorChipRow(
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 52.dp, bottom = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
        FilterChip(
            selected = selected,
            onClick = onClick,
            label = {
                Text(
                    text = "エラー生還（非自責）",
                    style = MaterialTheme.typography.labelSmall
                )
            },
            modifier = Modifier.height(30.dp)
        )
        if (selected) {
            Text(
                text = "打点・自責点から除外",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun PlayResultRunnerAdvanceSection(
    category: PlayCategory,
    detail: String,
    outs: Int,
    batterName: String,
    runner1: Player?,
    runner2: Player?,
    runner3: Player?,
    batterDest: Int,
    runner1Dest: Int?,
    runner2Dest: Int?,
    runner3Dest: Int?,
    isDuplicated: Boolean,
    isOvertaken: Boolean,
    isOutsExceeded: Boolean,
    isInvalidThirdOutRun: Boolean,
    newOutsCount: Int,
    expectedRuns: Int,
    manualRbi: Int,
    selectedFielders: List<Int>,
    runnerOutFielders: List<Int>,
    showRunnerOutFieldPicker: Boolean,
    isForceOut: Boolean,
    runnerOutIsInterference: Boolean = false,
    forceOutSymbol: String,
    touchOutSymbol: String,
    interferenceSymbol: String = "IP",
    onForceOutChanged: (Boolean) -> Unit,
    onRunnerOutInterferenceChanged: (Boolean) -> Unit = {},
    onBatterDestSelected: (Int) -> Unit,
    onRunner1DestSelected: (Int) -> Unit,
    onRunner2DestSelected: (Int) -> Unit,
    onRunner3DestSelected: (Int) -> Unit,
    onToggleRunnerOutFieldPicker: () -> Unit,
    onRunnerOutFielderTapped: (Int) -> Unit,
    onRunnerOutUndo: () -> Unit,
    onRunnerOutClear: () -> Unit,
    onRunnerOutRouteSelected: (List<Int>) -> Unit,
    memo: String = "",
    onMemoChanged: (String) -> Unit = {},
    supportsExtraError: Boolean = false,
    hitExtraErrorFielder: Int? = null,
    shouldHighlightExtraError: Boolean = false,
    showExtraErrorCard: Boolean = false,
    onToggleExtraErrorCard: () -> Unit = {},
    onHitExtraErrorFielderChanged: (Int?) -> Unit = {},
    autoLinkedRunnerOutRoute: List<Int>? = null,
    isRunnerOutManualOverride: Boolean = false,
    onEnableRunnerOutManualOverride: () -> Unit = {},
    onResetRunnerOutAutoLink: () -> Unit = {},
    isHitWithExtraError: Boolean = false,
    scoredByErrorBases: Set<Int> = emptySet(),
    onToggleScoredByError: (Int) -> Unit = {},
    onManualRbiChanged: (Int) -> Unit,
    maxFielders: Int = 9
) {
    val hasAnyRunner = runner1 != null || runner2 != null || runner3 != null
    val runnerContextGuide = when {
        detail in PlayClassification.WALK_AND_HBP_DETAILS && hasAnyRunner ->
            "※ 4球目の暴投・捕逸などでフォース以外の走者が進んだ場合も、下の行から進塁先を変更できます"
        detail in listOf("振り逃げ(セーフ)", "振り逃げ(アウト)") && hasAnyRunner ->
            "※ 2・3塁走者が進塁・生還した場合は、下の行から移動先をタップしてください"
        detail in listOf("フライ", "犠飛", "ライナー") && hasAnyRunner ->
            "※ タッチアップ進塁・タッチアップ死（アウト）も各走者の行からそのまま指定できます"
        detail == "インフィールドフライ" && hasAnyRunner ->
            "※ 落球で走者が進塁・アウトになった場合も下の行から変更できます"
        category == PlayCategory.HIT ->
            "※ 送球間に打者がさらに進塁（単打→2塁など）や別走者がアウトになった場合も下の行から変更できます"
        else -> null
    }
    val showWalkPitchTagChips = detail in listOf("四球", "死球") && hasAnyRunner

    fun toggleQuickMemoTag(tag: String) {
        val currentTokens = memo.split(" / ", " ", "　").map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
        if (tag in currentTokens) {
            currentTokens.removeAll { it == tag }
        } else {
            currentTokens.add(tag)
        }
        onMemoChanged(currentTokens.joinToString(" "))
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(AppSpacing.md)) {
            Text(
                text = "走者の進塁・生還確認",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            if (runnerContextGuide != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = runnerContextGuide,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (showWalkPitchTagChips) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    listOf("暴投進塁" to "同時暴投 (WP)", "捕逸進塁" to "同時捕逸 (PB)").forEach { (tag, label) ->
                        val active = memo.contains(tag)
                        FilterChip(
                            selected = active,
                            onClick = { toggleQuickMemoTag(tag) },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.height(30.dp)
                        )
                    }
                }
            }
            if (isDuplicated) {
                ValidationErrorText("同じ塁に複数の走者が重なっています")
            }
            if (isOvertaken) {
                ValidationErrorText("後位走者が前位走者を追い越しています（移動先を確認してください）")
            }
            if (isOutsExceeded) {
                ValidationErrorText("アウト数が3を超えています（現在 ${outs}アウト ＋ 新規 ${newOutsCount}アウト）")
            }
            if (isInvalidThirdOutRun) {
                ValidationErrorText("第3アウトがフォースまたは打者アウトのため、本塁生還は無効です（生還を解除してください）")
            }
            Spacer(modifier = Modifier.height(6.dp))
            RunnerDestColumnHeader()

            val batterOptions = if (detail in listOf("四球", "敬遠", "申告敬遠", "死球", "本塁打", "ランニング本塁打")) {
                listOf(batterDest)
            } else {
                listOf(0, 1, 2, 3, 4)
            }
            RunnerDestRow(
                label = "打者",
                subLabel = batterName,
                currentDest = batterDest,
                stayBase = null,
                options = batterOptions,
                onSelect = onBatterDestSelected
            )
            if (isHitWithExtraError && batterDest == 4) {
                RunnerScoredByErrorChipRow(
                    selected = 0 in scoredByErrorBases,
                    onClick = { onToggleScoredByError(0) }
                )
            }

            if (runner1 != null) {
                RunnerDestRow(
                    label = "1塁",
                    subLabel = runner1.name,
                    currentDest = runner1Dest ?: 1,
                    stayBase = 1,
                    options = listOf(0, 1, 2, 3, 4),
                    onSelect = onRunner1DestSelected
                )
                if (isHitWithExtraError && runner1Dest == 4) {
                    RunnerScoredByErrorChipRow(
                        selected = 1 in scoredByErrorBases,
                        onClick = { onToggleScoredByError(1) }
                    )
                }
            }
            if (runner2 != null) {
                RunnerDestRow(
                    label = "2塁",
                    subLabel = runner2.name,
                    currentDest = runner2Dest ?: 2,
                    stayBase = 2,
                    options = listOf(0, 2, 3, 4),
                    onSelect = onRunner2DestSelected
                )
                if (isHitWithExtraError && runner2Dest == 4) {
                    RunnerScoredByErrorChipRow(
                        selected = 2 in scoredByErrorBases,
                        onClick = { onToggleScoredByError(2) }
                    )
                }
            }
            if (runner3 != null) {
                RunnerDestRow(
                    label = "3塁",
                    subLabel = runner3.name,
                    currentDest = runner3Dest ?: 3,
                    stayBase = 3,
                    options = listOf(0, 3, 4),
                    onSelect = onRunner3DestSelected
                )
                if (isHitWithExtraError && runner3Dest == 4) {
                    RunnerScoredByErrorChipRow(
                        selected = 3 in scoredByErrorBases,
                        onClick = { onToggleScoredByError(3) }
                    )
                }
            }

            val hasAnyRunnerOut = (runner1 != null && runner1Dest == 0) ||
                (runner2 != null && runner2Dest == 0) ||
                (runner3 != null && runner3Dest == 0) ||
                (category == PlayCategory.HIT && batterDest == 0)
            if (hasAnyRunnerOut) {
                PlayResultRunnerOutChainSection(
                    firstHitDir = selectedFielders.firstOrNull(),
                    step2Route = selectedFielders,
                    runnerOutFielders = runnerOutFielders,
                    showRunnerOutFieldPicker = showRunnerOutFieldPicker,
                    autoLinkedRunnerOutRoute = autoLinkedRunnerOutRoute,
                    isRunnerOutManualOverride = isRunnerOutManualOverride,
                    onEnableManualOverride = onEnableRunnerOutManualOverride,
                    onResetAutoLink = onResetRunnerOutAutoLink,
                    isForceOut = isForceOut,
                    runnerOutIsInterference = runnerOutIsInterference,
                    forceOutSymbol = forceOutSymbol,
                    touchOutSymbol = touchOutSymbol,
                    interferenceSymbol = interferenceSymbol,
                    onForceOutChanged = onForceOutChanged,
                    onRunnerOutInterferenceChanged = onRunnerOutInterferenceChanged,
                    onTogglePicker = onToggleRunnerOutFieldPicker,
                    onFielderTapped = onRunnerOutFielderTapped,
                    onUndo = onRunnerOutUndo,
                    onClear = onRunnerOutClear,
                    onRouteSelected = onRunnerOutRouteSelected,
                    maxFielders = maxFielders
                )
            }

            // 安打後の追加エラー（後逸・悪送球）カード（ステップ2から移設）
            if (supportsExtraError) {
                Spacer(modifier = Modifier.height(AppSpacing.sm))
                val isExpanded = showExtraErrorCard || shouldHighlightExtraError || hitExtraErrorFielder != null
                if (!isExpanded) {
                    TextButton(
                        onClick = onToggleExtraErrorCard,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(
                            text = "＋ 安打後の追加エラー（後逸・悪送球）を付ける",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    PlayResultExtraErrorCard(
                        selectedFielders = selectedFielders,
                        hitExtraErrorFielder = hitExtraErrorFielder,
                        shouldHighlight = shouldHighlightExtraError,
                        onHitExtraErrorFielderChanged = onHitExtraErrorFielderChanged,
                        onClose = {
                            onHitExtraErrorFielderChanged(null)
                            if (showExtraErrorCard) onToggleExtraErrorCard()
                        },
                        maxFielders = maxFielders
                    )
                }
            }

            // タイムプレイ注意喚起（第3アウトがフォース/打者アウトでなく、かつ3アウト到達かつ得点時）
            val projectedOuts = outs + newOutsCount
            if (projectedOuts == 3 && expectedRuns > 0 && !isInvalidThirdOutRun) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "注意: 3アウト成立（タイムプレイ：3アウトより先に生還した得点か確認してください）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // 得点が発生している場合のみ打点調整を表示
            if (expectedRuns > 0 || manualRbi > 0) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "得点: $expectedRuns 点 / 打点(RBI):",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    NumberStepperRow(
                        valueText = "$manualRbi",
                        onDecrement = { onManualRbiChanged(manualRbi - 1) },
                        onIncrement = { onManualRbiChanged(manualRbi + 1) },
                        canDecrement = manualRbi > 0,
                        canIncrement = manualRbi < 4,
                        decrementDescription = "打点を減らす",
                        incrementDescription = "打点を増やす"
                    )
                }
            }
        }
    }
    Spacer(modifier = Modifier.height(AppSpacing.sm))
}

@Composable
private fun ValidationErrorText(message: String) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
internal fun CollapsibleOptionCard(
    title: String,
    summary: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = AppSpacing.md, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (summary.isNotBlank()) {
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "閉じる" else "開く",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = AppSpacing.md, end = AppSpacing.md, bottom = AppSpacing.md)
                ) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(bottom = AppSpacing.sm)
                    )
                    content()
                }
            }
        }
    }
}

@Composable
private fun PlayResultRunnerOutChainSection(
    firstHitDir: Int?,
    step2Route: List<Int> = emptyList(),
    runnerOutFielders: List<Int>,
    showRunnerOutFieldPicker: Boolean,
    autoLinkedRunnerOutRoute: List<Int>? = null,
    isRunnerOutManualOverride: Boolean = false,
    onEnableManualOverride: () -> Unit = {},
    onResetAutoLink: () -> Unit = {},
    isForceOut: Boolean,
    runnerOutIsInterference: Boolean,
    forceOutSymbol: String,
    touchOutSymbol: String,
    interferenceSymbol: String,
    onForceOutChanged: (Boolean) -> Unit,
    onRunnerOutInterferenceChanged: (Boolean) -> Unit,
    onTogglePicker: () -> Unit,
    onFielderTapped: (Int) -> Unit,
    onUndo: () -> Unit,
    onClear: () -> Unit,
    onRouteSelected: (List<Int>) -> Unit,
    maxFielders: Int = 9
) {
    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "走者アウト種別:",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FilterChip(
            selected = !isForceOut && !runnerOutIsInterference,
            onClick = { onForceOutChanged(false) },
            label = { Text("$touchOutSymbol (タッチ)", fontSize = 11.sp) },
            modifier = Modifier.height(28.dp)
        )
        FilterChip(
            selected = isForceOut && !runnerOutIsInterference,
            onClick = { onForceOutChanged(true) },
            label = { Text("$forceOutSymbol (フォース)", fontSize = 11.sp) },
            modifier = Modifier.height(28.dp)
        )
        FilterChip(
            selected = runnerOutIsInterference,
            onClick = { onRunnerOutInterferenceChanged(!runnerOutIsInterference) },
            label = { Text("$interferenceSymbol (守備妨害)", fontSize = 11.sp) },
            modifier = Modifier.height(28.dp)
        )
    }

    if (autoLinkedRunnerOutRoute != null && !isRunnerOutManualOverride) {
        val outTypeSymbol = when {
            runnerOutIsInterference -> interferenceSymbol
            isForceOut -> forceOutSymbol
            else -> touchOutSymbol
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.sm, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "ステップ2（${step2Route.joinToString("-")}）から自動連動：$outTypeSymbol ${autoLinkedRunnerOutRoute.joinToString("-")}（再入力不要）",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onEnableManualOverride,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text("手動で変更", fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        return
    }

    val runnerOutSuggestions = remember(firstHitDir) {
        if (firstHitDir != null) {
            filterValidThrowSuggestions(
                listOf(
                    "$firstHitDir-2 (本塁)" to listOf(firstHitDir, 2),
                    "$firstHitDir-6-2" to listOf(firstHitDir, 6, 2),
                    "$firstHitDir-4-2" to listOf(firstHitDir, 4, 2),
                    "$firstHitDir-5 (三塁)" to listOf(firstHitDir, 5),
                    "$firstHitDir-4 (二塁)" to listOf(firstHitDir, 4),
                    "$firstHitDir-3 (一塁)" to listOf(firstHitDir, 3)
                )
            )
        } else {
            listOf(
                "7-2 左→捕" to listOf(7, 2),
                "8-2 中→捕" to listOf(8, 2),
                "9-2 右→捕" to listOf(9, 2),
                "9-5 右→三" to listOf(9, 5),
                "7-4 左→二" to listOf(7, 4),
                "8-6-2" to listOf(8, 6, 2)
            )
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "走者アウト送球繋ぎ: " + if (runnerOutFielders.isEmpty()) "未設定" else runnerOutFielders.joinToString("-"),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (autoLinkedRunnerOutRoute != null && isRunnerOutManualOverride) {
                TextButton(
                    onClick = onResetAutoLink,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text("自動連動に戻す", fontSize = 10.sp)
                }
            }
            TextButton(
                onClick = onTogglePicker,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                modifier = Modifier.height(26.dp)
            ) {
                Text(if (showRunnerOutFieldPicker) "図を閉じる" else "図で繋ぐ", fontSize = 10.sp)
            }
            if (runnerOutFielders.isNotEmpty()) {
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
    if (showRunnerOutFieldPicker) {
        Spacer(modifier = Modifier.height(4.dp))
        FieldDirectionPicker(
            selectedFielders = runnerOutFielders,
            onFielderTapped = onFielderTapped,
            onUndoFielder = onUndo,
            onClearFielders = onClear,
            allowChaining = true,
            quickSuggestions = runnerOutSuggestions,
            onSuggestionSelected = onRouteSelected,
            onChainDragged = onRouteSelected,
            helperHint = "走者をアウトにした送球経路をタップ／なぞって指定",
            maxFielders = maxFielders
        )
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            runnerOutSuggestions.forEach { (label, route) ->
                FilterChip(
                    selected = runnerOutFielders.toList() == route,
                    onClick = { onRouteSelected(route) },
                    label = { Text(label, fontSize = 10.sp) },
                    modifier = Modifier.height(28.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            fielderChipOptions(maxFielders = maxFielders).forEach { (num, label) ->
                AssistChip(
                    onClick = { onFielderTapped(num) },
                    enabled = runnerOutFielders.lastOrNull() != num,
                    label = { Text(label, fontSize = 10.sp) },
                    modifier = Modifier.height(28.dp)
                )
            }
        }
    }
}

@Composable
internal fun PlayResultPendingMemoSection(
    isPending: Boolean,
    memo: String,
    onPendingChanged: (Boolean) -> Unit,
    onMemoChanged: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "あとで確認（保留）にする",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "送球つなぎ等が不明な場合、メモを残して後から修正できます",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = isPending,
                onCheckedChange = onPendingChanged
            )
        }

        if (isPending || memo.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("送球つなぎ不明", "エラーかヒットか要確認", "進塁・アウト要確認", "審判判定メモ").forEach { preset ->
                    AssistChip(
                        onClick = {
                            val nextMemo = if (memo.isBlank()) {
                                preset
                            } else if (memo.contains(preset)) {
                                memo
                            } else {
                                "$memo / $preset"
                            }
                            onMemoChanged(nextMemo)
                            onPendingChanged(true)
                        },
                        label = { Text(preset, fontSize = 10.sp) },
                        modifier = Modifier.height(28.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = memo,
                onValueChange = onMemoChanged,
                placeholder = { Text("例：サードから一塁か二塁か後で確認", style = MaterialTheme.typography.bodySmall) },
                singleLine = true,
                shape = AppInputFieldShape,
                textStyle = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
internal fun PlayResultHitOptionsSection(
    detail: String,
    isBuntHit: Boolean,
    hitLocation: String?,
    onBuntHitToggle: () -> Unit,
    onHitLocationChanged: (String?) -> Unit,
    onTexasHitToggle: () -> Unit,
    maxFielders: Int = 9
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        // 1. 落下位置
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
            Text(
                text = "落下位置（任意）",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val locRows = listOf(
                listOf("FRONT" to "前 (下点)", "OVER" to "オーバー (上点)"),
                listOf("LINE" to "線上 (横点)", "GAP" to "中間")
            )
            locRows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    rowItems.forEach { (code, label) ->
                        HitOptionToggleCell(
                            label = label,
                            selected = hitLocation == code,
                            onClick = { onHitLocationChanged(if (hitLocation == code) null else code) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2. バント安打・テキサスヒット（単打のみ）
        if (detail == "単打") {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                HitOptionToggleCell(
                    label = "バント安打 (BH)",
                    selected = isBuntHit,
                    onClick = onBuntHitToggle,
                    modifier = Modifier.weight(1f)
                )
                HitOptionToggleCell(
                    label = "テキサスヒット (T)",
                    selected = hitLocation == "TEXAS",
                    onClick = onTexasHitToggle,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
internal fun PlayResultExtraErrorCard(
    selectedFielders: List<Int>,
    hitExtraErrorFielder: Int?,
    shouldHighlight: Boolean,
    onHitExtraErrorFielderChanged: (Int?) -> Unit,
    onClose: () -> Unit,
    maxFielders: Int = 9
) {
    val preferredSet = remember(selectedFielders.toList(), maxFielders) {
        selectedFielders.filter { it in 1..maxFielders }.toSet()
    }
    val orderedFielders = remember(selectedFielders.toList(), maxFielders) {
        ScoreInputAssist.prioritizeExtraErrorFielders(selectedFielders, maxFielders = maxFielders)
    }

    val borderColor = when {
        shouldHighlight || hitExtraErrorFielder != null -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val containerColor = when {
        shouldHighlight -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
        else -> MaterialTheme.colorScheme.surface
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = BorderStroke(if (shouldHighlight || hitExtraErrorFielder != null) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (shouldHighlight) "安打後の追加エラー？（進塁オーバー）" else "安打後の追加エラー（後逸・悪送球）",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (shouldHighlight || hitExtraErrorFielder != null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                    if (preferredSet.isNotEmpty()) {
                        Text(
                            text = "※ 打球方向の野手（${preferredSet.sorted().joinToString("・") { "E$it" }}）を先頭に表示中",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = hitExtraErrorFielder?.let { "E$it 選択中" } ?: "なし",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (hitExtraErrorFielder != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = onClose,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text("閉じる", fontSize = 10.sp)
                }
            }

            orderedFielders.chunked(3).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    rowItems.forEach { num ->
                        val baseLabel = fielderChipOptions(maxFielders = maxFielders).find { it.first == num }?.second ?: num.toString()
                        val isPreferred = num in preferredSet
                        val prefix = if (isPreferred) "★" else ""
                        HitOptionToggleCell(
                            label = "$prefix$baseLabel (E$num)",
                            selected = hitExtraErrorFielder == num,
                            isErrorStyle = true,
                            onClick = { onHitExtraErrorFielderChanged(if (hitExtraErrorFielder == num) null else num) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HitOptionToggleCell(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isErrorStyle: Boolean = false
) {
    val containerColor = when {
        !selected -> MaterialTheme.colorScheme.surface
        isErrorStyle -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val borderColor = when {
        !selected -> MaterialTheme.colorScheme.outlineVariant
        isErrorStyle -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }
    val contentColor = when {
        !selected -> MaterialTheme.colorScheme.onSurface
        isErrorStyle -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = modifier.height(34.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = AppSpacing.sm)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun PlayResultSheetFooter(
    buttonLabel: String,
    isRunnerStateInvalid: Boolean,
    canContinueRunner: Boolean,
    nextStepLabel: String? = null,
    onNextStep: (() -> Unit)? = null,
    onConfirm: () -> Unit,
    onConfirmAndContinueRunner: () -> Unit
) {
    val refined = com.example.baseballscoresheet.theme.LocalRefinedUi.current
    val footerBtnShape = RoundedCornerShape(if (refined) 10.dp else 12.dp)
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg, vertical = if (refined) 8.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (nextStepLabel != null && onNextStep != null) {
            OutlinedButton(
                onClick = onNextStep,
                shape = footerBtnShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
            ) {
                Text(
                    text = nextStepLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Button(
            onClick = onConfirm,
            enabled = !isRunnerStateInvalid,
            shape = footerBtnShape,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text(
                text = buttonLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (canContinueRunner) {
            TextButton(
                onClick = onConfirmAndContinueRunner,
                enabled = !isRunnerStateInvalid,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
            ) {
                Text(
                    text = "記録して追加の走塁・送球ミスを入力 →",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
