package com.example.baseballscoresheet.ui.stats

import com.example.baseballscoresheet.ui.components.DeleteConfirmContent
import com.example.baseballscoresheet.ui.components.DeleteConfirmDialog
import android.graphics.Bitmap
import com.example.baseballscoresheet.ui.components.AppToast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
import com.example.baseballscoresheet.ui.icons.outlined.Download
import com.example.baseballscoresheet.ui.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.BatterStats
import com.example.baseballscoresheet.data.CustomStatsMetric
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.PitcherStats
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.data.StatsExportKind
import com.example.baseballscoresheet.data.TeamStatsSnapshot
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.DivisionSingleSelectRow
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.share.ShareFullScreenDialogScaffold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


@Composable
internal fun ManualGamesManageDialog(
    manualGames: List<Game>,
    myTeamDivisions: List<com.example.baseballscoresheet.data.TeamDivision>,
    onRequestSingleDelete: (Game) -> Unit,
    onBulkDelete: (Set<Long>) -> Unit,
    onUpdateDivision: (Set<Long>, Long?) -> Unit,
    onEditGame: (Game) -> Unit = {},
    onDismiss: () -> Unit
) {
    val allIds = remember(manualGames) { manualGames.map { it.id }.toSet() }
    var rawSelectedIds by remember { mutableStateOf(emptySet<Long>()) }
    val selectedIds = remember(rawSelectedIds, allIds) { rawSelectedIds.intersect(allIds) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    var divisionEditTargets by remember { mutableStateOf<Set<Long>?>(null) }
    var divisionEditInitial by remember { mutableStateOf<Long?>(null) }

    val csvIds = remember(manualGames) {
        manualGames.filter { it.manualStats?.sourceLabel == "csv_import" }.map { it.id }.toSet()
    }
    val unassignedIds = remember(manualGames) {
        manualGames.filter { it.divisionId == null }.map { it.id }.toSet()
    }
    val allSelected = allIds.isNotEmpty() && selectedIds.size == allIds.size

    AppFormBottomSheet(
        title = "手動登録・CSV取り込みデータ（${manualGames.size}件）",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        if (manualGames.isEmpty()) {
            Text(
                text = "登録済みの手動・CSVデータはありません。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                // 一括選択チップ
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = allSelected,
                        onClick = {
                            rawSelectedIds = if (allSelected) emptySet() else allIds
                        },
                        label = { Text(if (allSelected) "全解除" else "全選択") }
                    )
                    if (csvIds.isNotEmpty()) {
                        val csvOnlySelected = selectedIds == csvIds
                        FilterChip(
                            selected = csvOnlySelected,
                            onClick = {
                                rawSelectedIds = if (csvOnlySelected) emptySet() else csvIds
                            },
                            label = { Text("CSVのみ (${csvIds.size})") }
                        )
                    }
                    if (myTeamDivisions.isNotEmpty() && unassignedIds.isNotEmpty()) {
                        val unassignedSelected = selectedIds == unassignedIds
                        FilterChip(
                            selected = unassignedSelected,
                            onClick = {
                                rawSelectedIds = if (unassignedSelected) emptySet() else unassignedIds
                            },
                            label = { Text("部門未設定 (${unassignedIds.size})") }
                        )
                    }
                }

                // 選択中の一括操作バー
                if (selectedIds.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (myTeamDivisions.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    divisionEditInitial = null
                                    divisionEditTargets = selectedIds
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "部門変更 (${selectedIds.size})",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = { showBulkDeleteConfirm = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "選択削除 (${selectedIds.size})",
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(modifier = Modifier.fillMaxWidth()) {
                    manualGames.forEachIndexed { idx, g ->
                        if (idx > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = AppSpacing.xs),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                        val isSelected = g.id in selectedIds
                        val ms = g.manualStats
                        val sourceTag = if (ms?.sourceLabel == "csv_import") "CSV" else "簡易登録"
                        val divisionLabel = if (myTeamDivisions.isNotEmpty()) {
                            SeasonLogic.resolveDivisionName(
                                divisionId = g.divisionId,
                                divisions = myTeamDivisions,
                                useShortName = true
                            ) ?: "未設定"
                        } else {
                            null
                        }
                        val title = g.memo.ifBlank { g.tournamentName.ifBlank { sourceTag } }
                        val detailParts = buildList {
                            val bCount = ms?.batterLines?.size ?: 0
                            val pCount = ms?.pitcherLines?.size ?: 0
                            if (bCount > 0) add("打撃${bCount}名")
                            if (pCount > 0) add("投手${pCount}名")
                        }.joinToString(" / ")

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    rawSelectedIds = if (isSelected) {
                                        selectedIds - g.id
                                    } else {
                                        selectedIds + g.id
                                    }
                                }
                                .padding(vertical = AppSpacing.xs),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = { checked ->
                                    rawSelectedIds = if (checked) {
                                        selectedIds + g.id
                                    } else {
                                        selectedIds - g.id
                                    }
                                }
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    NeutralTag(text = sourceTag)
                                    if (divisionLabel != null) {
                                        NeutralTag(
                                            text = divisionLabel,
                                            accent = g.divisionId != null
                                        )
                                    }
                                    Text(
                                        text = g.date.ifBlank { "日付なし" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (detailParts.isNotEmpty()) {
                                    Text(
                                        text = detailParts,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(onClick = { onEditGame(g) }) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = "試合を編集",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (myTeamDivisions.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        divisionEditInitial = g.divisionId
                                        divisionEditTargets = setOf(g.id)
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Tune,
                                        contentDescription = "部門を変更",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(onClick = { onRequestSingleDelete(g) }) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = "成績データを削除",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    divisionEditTargets?.let { targets ->
        var chosenDivisionId by remember(targets, divisionEditInitial) {
            mutableStateOf(divisionEditInitial)
        }
        AppFormBottomSheet(
            title = "部門を変更（${targets.size}件）",
            subtitle = "適用する部門を選択してください。",
            onDismiss = { divisionEditTargets = null },
            confirmText = "適用",
            onConfirm = {
                onUpdateDivision(targets, chosenDivisionId)
                divisionEditTargets = null
                rawSelectedIds = emptySet()
            }
        ) {
            DivisionSingleSelectRow(
                divisions = myTeamDivisions,
                selectedDivisionId = chosenDivisionId,
                onSelect = { chosenDivisionId = it }
            )
        }
    }

    if (showBulkDeleteConfirm && selectedIds.isNotEmpty()) {
        DeleteConfirmDialog(
            content = DeleteConfirmContent(
                title = "選択したデータを削除",
                message = "選択中の ${selectedIds.size} 件の手動・CSVデータをまとめて削除しますか？\n（削除すると集計から除外され、元に戻せません）"
            ),
            onConfirm = {
                onBulkDelete(selectedIds)
                rawSelectedIds = emptySet()
                showBulkDeleteConfirm = false
            },
            onDismiss = { showBulkDeleteConfirm = false }
        )
    }
}

@Composable
internal fun StatsExportDialog(
    periodLabel: String,
    anonymizeNames: Boolean,
    onAnonymizeChanged: (Boolean) -> Unit,
    onShareImage: (StatsImageKind) -> Unit,
    onSaveCsv: (StatsExportKind) -> Unit,
    onShareText: (StatsExportKind) -> Unit,
    onCopyText: (StatsExportKind) -> Unit,
    onDismiss: () -> Unit
) {
    AppFormBottomSheet(
        title = "成績をエクスポート（$periodLabel）",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "個人情報を伏せる（匿名化）",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "名前を出さず背番号（#10等）で表記。AI分析にも便利です",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Switch(
                    checked = anonymizeNames,
                    onCheckedChange = onAnonymizeChanged
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = AppSpacing.xs),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            Text(
                text = "画像として共有（PNG）",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            StatsImageKind.entries.forEach { imgKind ->
                OutlinedButton(
                    onClick = { onShareImage(imgKind) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(imgKind.label)
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = AppSpacing.xs),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            Text(
                text = "CSVファイルとして保存",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            listOf(
                StatsExportKind.BATTING_CSV,
                StatsExportKind.PITCHING_CSV,
                StatsExportKind.TEAM_SUMMARY_CSV
            ).forEach { kind ->
                OutlinedButton(
                    onClick = { onSaveCsv(kind) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(kind.label)
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = AppSpacing.xs),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            Text(
                text = "共有用サマリーテキスト",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                OutlinedButton(
                    onClick = { onCopyText(StatsExportKind.SHARE_TEXT) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("コピー")
                }
                OutlinedButton(
                    onClick = { onShareText(StatsExportKind.SHARE_TEXT) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("共有する")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StatsImagePreviewDialog(
    initialKind: StatsImageKind,
    snapshot: TeamStatsSnapshot,
    periodLabel: String,
    anonymizeNames: Boolean,
    onAnonymizeChanged: (Boolean) -> Unit,
    customMetrics: List<CustomStatsMetric>,
    qualifiedBatters: List<BatterStats> = snapshot.batters,
    qualifiedPitchers: List<PitcherStats> = snapshot.pitchers,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedKind by remember(initialKind) { mutableStateOf(initialKind) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isRendering by remember { mutableStateOf(true) }
    var isSharing by remember { mutableStateOf(false) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(selectedKind, snapshot, periodLabel, anonymizeNames, customMetrics, qualifiedBatters, qualifiedPitchers) {
        isRendering = true
        zoomScale = 1f
        panOffset = Offset.Zero
        val rendered = withContext(Dispatchers.Default) {
            StatsImageExporter.renderBitmap(
                kind = selectedKind,
                snapshot = snapshot,
                periodLabel = periodLabel,
                anonymizeNames = anonymizeNames,
                customMetrics = customMetrics,
                qualifiedBatters = qualifiedBatters,
                qualifiedPitchers = qualifiedPitchers
            )
        }
        if (rendered == null) {
            AppToast.show("画像生成に失敗しました（メモリ不足）")
        }
        previewBitmap = rendered
        isRendering = false
    }

    DisposableEffect(Unit) {
        onDispose {
            previewBitmap = null
        }
    }

    ShareFullScreenDialogScaffold(
        title = "成績画像共有",
        subtitle = "${selectedKind.label}（$periodLabel）",
        onDismiss = onDismiss,
        actions = {
            if (zoomScale > 1.01f) {
                TextButton(
                    onClick = {
                        zoomScale = 1f
                        panOffset = Offset.Zero
                    }
                ) {
                    Text("ズーム解除")
                }
            }
        },
        bottomBar = {
            com.example.baseballscoresheet.ui.share.ShareBottomActionBar(
                secondaryLabel = "PNG保存",
                secondaryIcon = Icons.Outlined.Download,
                secondaryEnabled = !isRendering && !isSharing && previewBitmap != null,
                onSecondaryClick = {
                    val bmp = previewBitmap?.takeIf { !it.isRecycled } ?: return@ShareBottomActionBar
                    if (isSharing) return@ShareBottomActionBar
                    isSharing = true
                    scope.launch {
                        try {
                            val outcome = com.example.baseballscoresheet.ui.share.ShareFileHelper
                                .saveBitmapToGalleryOrShareFallback(
                                    context = context,
                                    bitmap = bmp,
                                    fileName = "stats_${selectedKind.name.lowercase(java.util.Locale.US)}.png"
                                )
                            when (outcome) {
                                com.example.baseballscoresheet.ui.share.ShareFileHelper.GallerySaveOutcome.SavedToGallery ->
                                    AppToast.show("ギャラリーにPNG画像を保存しました")
                                com.example.baseballscoresheet.ui.share.ShareFileHelper.GallerySaveOutcome.SharedFallback -> Unit
                                com.example.baseballscoresheet.ui.share.ShareFileHelper.GallerySaveOutcome.Failed ->
                                    AppToast.show("画像の保存に失敗しました")
                            }
                        } finally {
                            isSharing = false
                        }
                    }
                },
                primaryLabel = if (isSharing) "処理中..." else "画像を共有",
                primaryIcon = Icons.Outlined.Share,
                primaryEnabled = !isRendering && !isSharing && previewBitmap != null,
                onPrimaryClick = {
                    val bmp = previewBitmap?.takeIf { !it.isRecycled } ?: return@ShareBottomActionBar
                    if (isSharing) return@ShareBottomActionBar
                    isSharing = true
                    scope.launch {
                        try {
                            val ok = withContext(Dispatchers.IO) {
                                StatsImageExporter.shareBitmap(context, selectedKind, bmp)
                            }
                            if (!ok) {
                                AppToast.show("画像の共有に失敗しました")
                            }
                        } finally {
                            isSharing = false
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatsImageKind.entries.forEach { kind ->
                        FilterChip(
                            selected = selectedKind == kind,
                            onClick = { selectedKind = kind },
                            label = {
                                Text(
                                    text = when (kind) {
                                        StatsImageKind.TEAM_SUMMARY -> "チームサマリー"
                                        StatsImageKind.BATTING_TABLE -> "個人打撃表"
                                        StatsImageKind.PITCHING_TABLE -> "個人投球表"
                                    },
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        )
                    }
                    FilterChip(
                        selected = anonymizeNames,
                        onClick = { onAnonymizeChanged(!anonymizeNames) },
                        label = {
                            Text(
                                text = if (anonymizeNames) "匿名化 ON" else "匿名化 OFF",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .pointerInput(selectedKind) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (zoomScale * zoom).coerceIn(1f, 3f)
                                zoomScale = nextScale
                                panOffset = if (nextScale > 1f) {
                                    val maxOffsetX = (size.width * (nextScale - 1f)) / 2f
                                    val maxOffsetY = (size.height * (nextScale - 1f)) / 2f
                                    Offset(
                                        x = (panOffset.x + pan.x).coerceIn(-maxOffsetX, maxOffsetX),
                                        y = (panOffset.y + pan.y).coerceIn(-maxOffsetY, maxOffsetY)
                                    )
                                } else {
                                    Offset.Zero
                                }
                            }
                        },
                    contentAlignment = Alignment.TopCenter
                ) {
                    val bmp = previewBitmap
                    if (isRendering || bmp == null || bmp.isRecycled) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState(), enabled = zoomScale <= 1.01f)
                                .padding(AppSpacing.md),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                        ) {
                            Text(
                                text = "下記の内容がPNG画像として共有されます（ピンチで拡大可能）",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Card(
                                modifier = Modifier
                                    .widthIn(max = 520.dp)
                                    .fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = selectedKind.label,
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(bmp.width.coerceAtLeast(1).toFloat() / bmp.height.coerceAtLeast(1).toFloat())
                                        .graphicsLayer(
                                            scaleX = zoomScale,
                                            scaleY = zoomScale,
                                            translationX = panOffset.x,
                                            translationY = panOffset.y
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
