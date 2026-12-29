package com.example.baseballscoresheet.ui.drill

import com.example.baseballscoresheet.ui.components.AppToast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.*
import com.example.baseballscoresheet.ui.icons.outlined.ContentCopy
import com.example.baseballscoresheet.ui.icons.outlined.PhotoLibrary
import com.example.baseballscoresheet.ui.icons.outlined.Schedule
import com.example.baseballscoresheet.ui.icons.outlined.SmartDisplay
import com.example.baseballscoresheet.ui.icons.outlined.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import com.example.baseballscoresheet.DrillNoteDetail
import com.example.baseballscoresheet.DrillNoteEdit
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.DrillNote
import com.example.baseballscoresheet.data.PracticeCategories
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.FavoriteStar
import com.example.baseballscoresheet.ui.components.DeleteConfirmDialog
import com.example.baseballscoresheet.ui.components.DeleteConfirmFormatter
import com.example.baseballscoresheet.ui.components.EmptyStateView
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.ResponsiveContentContainer
import com.example.baseballscoresheet.ui.components.ResponsiveMaxWidth
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DrillNoteListScreen(
    repository: DataRepository,
    onItemClick: (NavKey) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val drillNotes by repository.drillNotes.collectAsState()

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isSearchActive by rememberSaveable { mutableStateOf(false) }
    var selectedCategory by rememberSaveable { mutableStateOf("すべて") }
    var selectedLevel by rememberSaveable { mutableStateOf("すべて") }

    val categories = PracticeCategories.DRILL_LIST_FILTERS
    val levels = listOf("すべて", "初心者", "低学年", "高学年", "全体")

    val categoryCounts = remember(drillNotes) {
        buildMap {
            put("すべて", drillNotes.size)
            put("お気に入り", drillNotes.count { it.isFavorite })
            drillNotes.groupingBy { it.category }.eachCount().forEach { (cat, count) ->
                put(cat, count)
            }
        }
    }

    val filteredNotes = remember(drillNotes, searchQuery, selectedCategory, selectedLevel) {
        drillNotes.filter { note ->
            val matchCategory = when (selectedCategory) {
                "すべて" -> true
                "お気に入り" -> note.isFavorite
                else -> note.category == selectedCategory
            }
            val matchLevel = when (selectedLevel) {
                "すべて" -> true
                else -> note.targetLevel == selectedLevel
            }
            val matchSearch = if (searchQuery.isBlank()) true else {
                note.title.contains(searchQuery, ignoreCase = true) ||
                note.description.contains(searchQuery, ignoreCase = true) ||
                note.keyPoints.any { it.contains(searchQuery, ignoreCase = true) }
            }
            matchCategory && matchLevel && matchSearch
        }
    }

    var noteToDelete by remember { mutableStateOf<DrillNote?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (isSearchActive) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("キーワード検索...", style = MaterialTheme.typography.bodyMedium) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = RoundedCornerShape(24.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface
                            ),
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Outlined.Clear, contentDescription = "クリア")
                                    }
                                }
                            }
                        )
                    } else {
                        Column {
                            Text("練習ドリルノート", fontWeight = FontWeight.SemiBold)
                            Text(
                                "${filteredNotes.size}件表示（全${drillNotes.size}件）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "戻る")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        isSearchActive = !isSearchActive
                        if (!isSearchActive) searchQuery = ""
                    }) {
                        Icon(
                            if (isSearchActive) Icons.Outlined.Close else Icons.Outlined.Search,
                            contentDescription = "検索"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onItemClick(DrillNoteEdit(0L)) },
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text("新規メモ追加") }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        ResponsiveContentContainer(
            maxWidth = ResponsiveMaxWidth.List,
            modifier = Modifier.padding(innerPadding)
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
            // カテゴリタブ横スクロール
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = AppSpacing.xs),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                categories.forEach { cat ->
                    val isSelected = selectedCategory == cat
                    val count = categoryCounts[cat] ?: 0
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedCategory = cat },
                        modifier = Modifier.height(30.dp),
                        label = {
                            Text(
                                text = "$cat ($count)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1
                            )
                        },
                        leadingIcon = when {
                            cat == "お気に入り" -> {
                                {
                                    Icon(
                                        if (isSelected) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            isSelected -> {
                                { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(14.dp)) }
                            }
                            else -> null
                        }
                    )
                }
            }

            // 対象レベル絞り込み
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = AppSpacing.xs),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "対象:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                levels.forEach { level ->
                    val isSelected = selectedLevel == level
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedLevel = level },
                        modifier = Modifier.height(30.dp),
                        label = {
                            Text(
                                text = level,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1
                            )
                        }
                    )
                }
            }

            if (filteredNotes.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateView(
                        icon = Icons.AutoMirrored.Outlined.MenuBook,
                        title = "該当するメモ・ドリルがありません",
                        description = "右下の「新規メモ追加」から画像や動画リンク、練習ポイントを保存できます"
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentPadding = PaddingValues(top = AppSpacing.xs, bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    items(filteredNotes, key = { it.id }) { note ->
                        var isCopying by remember { mutableStateOf(false) }
                        DrillNoteCard(
                            note = note,
                            onClick = { onItemClick(DrillNoteDetail(note.id)) },
                            onToggleFavorite = {
                                scope.launch { repository.toggleDrillFavorite(note.id) }
                            },
                            onCopy = {
                                if (isCopying) return@DrillNoteCard
                                isCopying = true
                                scope.launch {
                                    try {
                                        val now = System.currentTimeMillis()
                                        val copied = note.copy(
                                            id = now,
                                            title = "${note.title} (コピー)",
                                            isFavorite = false,
                                            createdAt = now
                                        )
                                        repository.insertDrillNote(copied)
                                        AppToast.show("練習ノートをコピーしました")
                                    } finally {
                                        isCopying = false
                                    }
                                }
                            },
                            onRequestDelete = { noteToDelete = note }
                        )
                    }
                }
            }
            }
        }
    }

    noteToDelete?.let { target ->
        DeleteConfirmDialog(
            content = DeleteConfirmFormatter.forDrillNote(title = target.title),
            onConfirm = {
                scope.launch {
                    repository.deleteDrillNote(target.id)
                    AppToast.show("削除しました")
                }
                noteToDelete = null
            },
            onDismiss = { noteToDelete = null }
        )
    }
}

@Composable
fun DrillNoteCard(
    note: DrillNote,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onCopy: () -> Unit = {},
    onRequestDelete: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    FlatSectionCard(
        modifier = modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        Column(modifier = Modifier.padding(AppSpacing.md)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    // カテゴリバッジ
                    val (catColor, catBg) = getCategoryColors(note.category)
                    Surface(
                        color = catBg,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = note.category,
                            color = catColor,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    // レベルバッジ
                    if (note.targetLevel.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = note.targetLevel,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    if (note.estimatedMinutes > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Schedule,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${note.estimatedMinutes}分",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            if (note.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = "お気に入り",
                            tint = if (note.isFavorite) FavoriteStar else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    var showCardMenu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(
                            onClick = { showCardMenu = true },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Outlined.MoreVert,
                                contentDescription = "その他の操作",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showCardMenu,
                            onDismissRequest = { showCardMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("コピーを作成") },
                                leadingIcon = {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = null)
                                },
                                onClick = {
                                    showCardMenu = false
                                    onCopy()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("削除", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    showCardMenu = false
                                    onRequestDelete()
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.xs))

            // メインコンテンツエリア（画像サムネイルがある場合は横並び）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = note.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (note.description.isNotBlank()) {
                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                        Text(
                            text = note.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 17.sp
                        )
                    }
                }

                if (note.imageUris.isNotEmpty()) {
                    DrillImage(
                        pathOrUri = note.imageUris.first(),
                        contentDescription = null,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                }
            }

            // 要点ポイント（最大1〜2行の簡潔な要約。詳細は詳細画面で確認）
            if (note.keyPoints.isNotEmpty()) {
                Spacer(modifier = Modifier.height(AppSpacing.xs))
                Text(
                    text = "要点: ${note.keyPoints.joinToString(" / ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // フッター情報（画像または動画リンクがある場合のみ描画）
            if (note.imageUris.isNotEmpty() || note.videoUrl.isNotBlank()) {
                Spacer(modifier = Modifier.height(AppSpacing.xs))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (note.imageUris.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Outlined.PhotoLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                            Text(
                                text = "${note.imageUris.size}枚の画像",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (note.videoUrl.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Outlined.SmartDisplay,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                            Text(
                                text = "参考動画あり",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

fun getCategoryColors(category: String): Pair<Color, Color> {
    return when (category) {
        "守備" -> com.example.baseballscoresheet.theme.CategoryBlueFg to com.example.baseballscoresheet.theme.CategoryBlue
        "打撃" -> com.example.baseballscoresheet.theme.CategoryPinkFg to com.example.baseballscoresheet.theme.CategoryPink
        "走塁" -> com.example.baseballscoresheet.theme.CategoryGreenFg to com.example.baseballscoresheet.theme.CategoryGreen
        "バッテリー" -> com.example.baseballscoresheet.theme.CategoryPurpleFg to com.example.baseballscoresheet.theme.CategoryPurple
        "サイン・戦術" -> com.example.baseballscoresheet.theme.CategoryAmberFg to com.example.baseballscoresheet.theme.CategoryAmber
        "全体・アップ" -> com.example.baseballscoresheet.theme.CategoryBlueFg to com.example.baseballscoresheet.theme.CategoryBlue
        "ルール・基礎" -> com.example.baseballscoresheet.theme.CategoryGrayFg to com.example.baseballscoresheet.theme.CategoryGray
        else -> com.example.baseballscoresheet.theme.CategoryGrayFg to com.example.baseballscoresheet.theme.CategoryGray
    }
}