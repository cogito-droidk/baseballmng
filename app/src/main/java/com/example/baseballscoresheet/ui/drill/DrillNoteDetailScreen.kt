package com.example.baseballscoresheet.ui.drill

import android.content.Intent
import android.net.Uri
import com.example.baseballscoresheet.ui.components.AppToast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import com.example.baseballscoresheet.ui.icons.outlined.StarBorder
import com.example.baseballscoresheet.ui.icons.outlined.TipsAndUpdates
import com.example.baseballscoresheet.ui.icons.outlined.ZoomIn
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import com.example.baseballscoresheet.DrillNoteEdit
import com.example.baseballscoresheet.PracticePlanEdit
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.DrillNote
import com.example.baseballscoresheet.data.PracticeCategories
import com.example.baseballscoresheet.data.PracticeItem
import com.example.baseballscoresheet.data.PracticeItemType
import com.example.baseballscoresheet.data.PracticePlan
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.DeleteConfirmDialog
import com.example.baseballscoresheet.ui.components.DeleteConfirmFormatter
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.ResponsiveContentContainer
import com.example.baseballscoresheet.ui.components.ResponsiveMaxWidth
import com.example.baseballscoresheet.util.SecurityUtils
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DrillNoteDetailScreen(
    noteId: Long,
    repository: DataRepository,
    onItemClick: (NavKey) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val drillNotes by repository.drillNotes.collectAsState()
    val practicePlans by repository.practicePlans.collectAsState()
    val teams by repository.teams.collectAsState()
    val teamSeasons by repository.teamSeasons.collectAsState()

    val myTeamId = remember(teams) {
        teams.find { it.isMyTeam }?.id ?: teams.firstOrNull()?.id ?: 1L
    }
    val currentSeasonId = remember(teamSeasons, myTeamId) {
        teamSeasons.firstOrNull { it.teamId == myTeamId && it.isCurrent }?.id
    }
    val selectablePlans = remember(practicePlans, myTeamId) {
        practicePlans
            .filter { it.teamId == myTeamId && !it.isCancelled }
            .sortedWith(compareByDescending<PracticePlan> { it.date }.thenByDescending { it.id })
    }

    val note = drillNotes.find { it.id == noteId }

    var selectedImageForZoom by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showAddToPlanDialog by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    if (note == null) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("ドリル詳細・選手への説明", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "戻る")
                        }
                    }
                )
            },
            modifier = modifier
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "このドリルノートが見つかりません（削除済みの可能性があります）",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(onClick = onBack) {
                        Text("一覧へ戻る")
                    }
                }
            }
        }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ドリル詳細・選手への説明", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "戻る")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        scope.launch { repository.toggleDrillFavorite(note.id) }
                    }) {
                        Icon(
                            if (note.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = "お気に入り",
                            tint = if (note.isFavorite) com.example.baseballscoresheet.theme.FavoriteStar else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = { onItemClick(DrillNoteEdit(note.id)) }) {
                        Icon(Icons.Outlined.Edit, contentDescription = "編集")
                    }
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = "その他メニュー")
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("テキスト共有") },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Share, contentDescription = null)
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    val shareText = PracticeCategories.buildDrillNoteShareText(note)
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, note.title)
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                    }
                                    runCatching {
                                        context.startActivity(Intent.createChooser(sendIntent, "ドリルノートを共有"))
                                    }.onFailure {
                                        AppToast.show("共有アプリを開けませんでした")
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "削除",
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showDeleteConfirm = true
                                }
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 6.dp,
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = { showAddToPlanDialog = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Outlined.DateRange, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("練習メニューに追加", fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        modifier = modifier
    ) { innerPadding ->
        ResponsiveContentContainer(
            maxWidth = ResponsiveMaxWidth.List,
            modifier = Modifier.padding(innerPadding)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
            // ヘッダー情報カード
            item {
                FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val (catColor, catBg) = getCategoryColors(note.category)
                            Surface(
                                color = catBg,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = note.category,
                                    color = catColor,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }

                            if (note.targetLevel.isNotEmpty()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "対象: ${note.targetLevel}",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            if (note.estimatedMinutes > 0) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "目安: ${note.estimatedMinutes}分",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = note.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // 画像・写真ストック（タップで大画面拡大）
            if (note.imageUris.isNotEmpty()) {
                item {
                    Text(
                        text = "画像・解説図（タップで拡大）",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(note.imageUris.distinct(), key = { it }) { imageUri ->
                            FlatSectionCard(
                                modifier = Modifier.size(200.dp, 150.dp),
                                onClick = { selectedImageForZoom = imageUri }
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    DrillImage(
                                        pathOrUri = imageUri,
                                        contentDescription = "解説画像",
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.5f),
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(8.dp)
                                            .size(28.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Outlined.ZoomIn,
                                                contentDescription = "拡大",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 指導のポイント・子どもに伝える合言葉（選手に見せるハイライト）
            if (note.keyPoints.isNotEmpty()) {
                item {
                    FlatSectionCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        borderColor = MaterialTheme.colorScheme.primary
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Outlined.TipsAndUpdates,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    "指導のポイント・合言葉",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))

                            note.keyPoints.forEachIndexed { index, point ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primary,
                                        shape = CircleShape,
                                        modifier = Modifier.size(22.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "${index + 1}",
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = point,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        lineHeight = 22.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 詳しい練習内容・説明
            if (note.description.isNotBlank()) {
                item {
                    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                "詳しい練習内容・メモ",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = note.description,
                                style = MaterialTheme.typography.bodyMedium,
                                lineHeight = 22.sp
                            )
                        }
                    }
                }
            }

            // 参考動画リンク
            if (note.videoUrl.isNotBlank()) {
                item {
                    FlatSectionCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.4f),
                        onClick = {
                            val trimmedUrl = note.videoUrl.trim()
                            val parsedUri = Uri.parse(trimmedUrl)
                            val scheme = parsedUri.scheme?.lowercase()
                            if ((scheme != "http" && scheme != "https") || !SecurityUtils.isAllowedExternalUrl(trimmedUrl)) {
                                AppToast.show("http または https のURLのみ開けます")
                                return@FlatSectionCard
                            }
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, parsedUri)
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                AppToast.show("リンクを開けませんでした")
                            }
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.error,
                                shape = CircleShape,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Outlined.PlayArrow,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onError,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "参考動画を視聴する",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    note.videoUrl,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
                                    maxLines = 1
                                )
                            }
                            Icon(
                                Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
            }
        }
    }

    // 画像全画面拡大ダイアログ
    selectedImageForZoom?.let { zoomTarget ->
        DrillImageZoomDialog(
            pathOrUri = zoomTarget,
            onDismiss = { selectedImageForZoom = null }
        )
    }

    // 削除確認ダイアログ
    if (showDeleteConfirm) {
        var isDeleting by remember { mutableStateOf(false) }
        DeleteConfirmDialog(
            content = DeleteConfirmFormatter.forDrillNote(title = note.title),
            onConfirm = {
                if (isDeleting) return@DeleteConfirmDialog
                isDeleting = true
                showDeleteConfirm = false
                scope.launch {
                    repository.deleteDrillNote(note.id)
                    AppToast.show("削除しました")
                    onBack()
                }
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }

    // 練習計画に追加ダイアログ
    if (showAddToPlanDialog) {
        var isSubmitting by remember { mutableStateOf(false) }
        val createNewItem = {
            PracticeItem(
                id = UUID.randomUUID().toString(),
                type = PracticeItemType.GENERAL,
                title = note.title,
                category = PracticeCategories.normalizeDrillCategoryToPractice(note.category),
                durationMinutes = if (note.estimatedMinutes > 0) note.estimatedMinutes else 15,
                notes = PracticeCategories.formatDrillNotesForPractice(note.keyPoints, note.description)
            )
        }

        AppFormBottomSheet(
            title = "練習メニューに追加",
            onDismiss = { showAddToPlanDialog = false },
            confirmText = "新規練習計画を作成して追加",
            onConfirm = {
                if (isSubmitting) return@AppFormBottomSheet
                isSubmitting = true
                scope.launch {
                    try {
                        val newPlan = PracticePlan(
                            id = System.currentTimeMillis(),
                            teamId = myTeamId,
                            seasonId = currentSeasonId,
                            date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date()),
                            title = "新規練習計画",
                            items = listOf(createNewItem())
                        )
                        repository.insertPracticePlan(newPlan)
                        showAddToPlanDialog = false
                        AppToast.show("新しい練習計画を作成して追加しました")
                        onItemClick(PracticePlanEdit(newPlan.id, newPlan.teamId))
                    } finally {
                        isSubmitting = false
                    }
                }
            },
            dismissText = "キャンセル",
            scrollable = false
        ) {
            Text("追加する練習計画を選択してください：", style = MaterialTheme.typography.bodyMedium)

            if (selectablePlans.isEmpty()) {
                Text(
                    "追加できる練習計画がありません。新しく練習計画を作成します。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp)
                ) {
                    items(selectablePlans, key = { it.id }) { plan ->
                        FlatSectionCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            onClick = {
                                if (isSubmitting) return@FlatSectionCard
                                isSubmitting = true
                                scope.launch {
                                    try {
                                        val updatedPlan = plan.copy(items = plan.items + createNewItem())
                                        repository.insertPracticePlan(updatedPlan)
                                        showAddToPlanDialog = false
                                        AppToast.show("「${plan.title}」に追加しました")
                                        onItemClick(PracticePlanEdit(plan.id, plan.teamId))
                                    } finally {
                                        isSubmitting = false
                                    }
                                }
                            }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = plan.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${plan.date} (${plan.startTime}〜${plan.endTime})",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
