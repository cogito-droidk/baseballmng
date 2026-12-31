package com.example.baseballscoresheet.ui.player

import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.AppToast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import com.example.baseballscoresheet.theme.LocalIsDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import com.example.baseballscoresheet.ui.icons.outlined.Groups
import com.example.baseballscoresheet.ui.icons.outlined.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.ui.PositionUtils
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.DeleteConfirmDialog
import com.example.baseballscoresheet.ui.components.DeleteConfirmFormatter
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.ResponsiveContentContainer
import com.example.baseballscoresheet.ui.components.ResponsiveMaxWidth
import com.example.baseballscoresheet.ui.getMultiColorBrush
import com.example.baseballscoresheet.ui.setup.LineupOcrImportDialog
import com.example.baseballscoresheet.ui.toPositionJapanese
import com.example.baseballscoresheet.ui.toPositionShort
import com.example.baseballscoresheet.ui.toPositionShortMulti
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerManagerScreen(
    repository: DataRepository,
    teamId: Long,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    
    val teams by repository.teams.collectAsState()
    val allPlayers by repository.players.collectAsState()
    val teamSeasons by repository.teamSeasons.collectAsState()
    
    val team = teams.find { it.id == teamId }
    val players = allPlayers.filter { it.teamId == teamId && !it.isTemporary }

    var showDialog by remember { mutableStateOf(false) }
    var editingPlayer by remember { mutableStateOf<Player?>(null) }
    var playerName by remember { mutableStateOf("") }
    var playerKana by remember { mutableStateOf("") }
    var playerNum by remember { mutableStateOf("") }
    var throwBat by remember { mutableStateOf("右投右打") }
    val selectedPositions = remember { mutableStateListOf<String>() }
    var playerToDelete by remember { mutableStateOf<Player?>(null) }
    var showOcrDialog by rememberSaveable { mutableStateOf(false) }

    val throwBatOptions = listOf("右投右打", "右投左打", "左投左打", "左投右打")
    // 「控え」は選択肢から除外（スタメン外は自動で控え扱い）
    val positionsList = PositionUtils.selectionList

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = "${team?.name ?: ""} 選手名簿") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "戻る")
                    }
                },
                actions = {
                    TextButton(onClick = { showOcrDialog = true }) {
                        Icon(
                            imageVector = androidx.compose.material.icons.Icons.Outlined.PhotoCamera,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("写真OCR", fontWeight = FontWeight.Medium)
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingPlayer = null
                    playerName = ""
                    playerKana = ""
                    playerNum = ""
                    throwBat = "右投右打"
                    selectedPositions.clear()
                    // デフォルト選択なし（「控え」は廃止）
                    showDialog = true
                },
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text("選手登録") }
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
            if (players.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    com.example.baseballscoresheet.ui.components.EmptyStateView(
                        icon = androidx.compose.material.icons.Icons.Outlined.Groups,
                        title = "選手が登録されていません",
                        description = "右下の「選手登録」ボタンから追加してください"
                    )
                }
            } else {
                val sortedPlayers = remember(players) {
                    players.sortedWith(
                        compareBy(
                            { !it.hasUniformNumber },
                            { if (it.hasUniformNumber) it.defaultUniformNumber else Int.MAX_VALUE },
                            { it.name }
                        )
                    )
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 8.dp, top = 8.dp, end = 8.dp, bottom = 80.dp)
                ) {
                    items(sortedPlayers, key = { it.id }) { player ->
                        FlatSectionCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            onClick = {
                                editingPlayer = player
                                playerName = player.name
                                playerKana = player.kana
                                playerNum = if (player.hasUniformNumber) player.defaultUniformNumber.toString() else ""
                                throwBat = player.throwBat
                                selectedPositions.clear()
                                if (player.defaultPosition.isNotBlank()) {
                                    selectedPositions.addAll(player.defaultPosition.split(",").filter { it.isNotBlank() })
                                }
                                showDialog = true
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(player.getMultiColorBrush())
                            ) {
                                val overlayColor = if (isDark) Color.Black.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.5f)
                                val textColor = MaterialTheme.colorScheme.onSurface
                                val textSecondary = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                val textTertiary = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                                val numberBg = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                val numberColor = MaterialTheme.colorScheme.onSurface

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(overlayColor)
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Surface(
                                                color = numberBg,
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = player.uniformNumberDisplay,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = numberColor,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(16.dp))
                                            Column {
                                                Text(
                                                    text = player.name,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = textColor
                                                )
                                                Text(
                                                    text = "${player.kana} (${player.throwBat})",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = textSecondary
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = "守備: ${player.defaultPosition.toPositionShortMulti()}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = textTertiary
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { playerToDelete = player },
                                            colors = IconButtonDefaults.iconButtonColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.2f)),
                                            modifier = Modifier.padding(start = 4.dp)
                                        ) {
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
            }
            }
        }

        if (showDialog) {
            var isSaving by remember { mutableStateOf(false) }
            AppFormBottomSheet(
                title = if (editingPlayer != null) "選手情報の変更" else "選手登録",
                onDismiss = {
                    showDialog = false
                    editingPlayer = null
                },
                confirmText = if (editingPlayer != null) "変更" else "追加",
                confirmEnabled = playerName.isNotBlank() && !isSaving,
                onConfirm = {
                    if (playerName.isNotBlank() && !isSaving) {
                        isSaving = true
                        scope.launch {
                            try {
                                val normalizedName = playerName.trim().take(64)
                                val normalizedKana = playerKana.trim().take(64)
                                val finalPos = if (selectedPositions.isEmpty()) ""
                                    else selectedPositions.joinToString(",")
                                val finalUniform = playerNum.trim().toIntOrNull()?.coerceIn(0, 999)
                                    ?: Player.UNIFORM_NUMBER_NONE
                                val existing = editingPlayer
                                val playerToSave = if (existing != null) {
                                    existing.copy(
                                        name = normalizedName,
                                        kana = normalizedKana,
                                        defaultUniformNumber = finalUniform,
                                        throwBat = throwBat,
                                        defaultPosition = finalPos
                                    )
                                } else {
                                    Player(
                                        id = System.currentTimeMillis(),
                                        teamId = teamId,
                                        name = normalizedName,
                                        kana = normalizedKana,
                                        defaultUniformNumber = finalUniform,
                                        throwBat = throwBat,
                                        defaultPosition = finalPos
                                    )
                                }
                                repository.insertPlayer(playerToSave)
                                val currentSeason = com.example.baseballscoresheet.data.SeasonLogic.resolveCurrentSeason(teamSeasons, teamId)
                                if (currentSeason != null) {
                                    val existingSp = repository.seasonPlayers.value.find {
                                        it.seasonId == currentSeason.id && it.playerId == playerToSave.id
                                    }
                                    repository.upsertSeasonPlayer(
                                        existingSp?.copy(
                                            uniformNumber = playerToSave.defaultUniformNumber,
                                            defaultPosition = playerToSave.defaultPosition
                                        ) ?: com.example.baseballscoresheet.data.SeasonPlayer(
                                            seasonId = currentSeason.id,
                                            playerId = playerToSave.id,
                                            uniformNumber = playerToSave.defaultUniformNumber,
                                            defaultPosition = playerToSave.defaultPosition,
                                            grade = playerToSave.grade,
                                            divisionIds = playerToSave.divisionIds,
                                            isActive = playerToSave.isActive,
                                            excludeFromDefaultPractice = playerToSave.excludeFromDefaultPractice
                                        )
                                    )
                                }
                                showDialog = false
                                editingPlayer = null
                                playerName = ""
                                playerKana = ""
                                playerNum = ""
                                throwBat = "右投右打"
                            } finally {
                                isSaving = false
                            }
                        }
                    }
                }
            ) {
                Column {
                    OutlinedTextField(
                        value = playerName,
                        onValueChange = { playerName = it.take(64) },
                        label = { Text("選手名 (例: 山田 太郎)") },
                        shape = AppInputFieldShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = playerKana,
                        onValueChange = { playerKana = it.take(64) },
                        label = { Text("ふりがな (例: やまだ たろう)") },
                        shape = AppInputFieldShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = playerNum,
                        onValueChange = { playerNum = it.filter(Char::isDigit).take(3) },
                        label = { Text("背番号") },
                        shape = AppInputFieldShape,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Text("得意ポジション (複数選択可)", style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Column {
                        positionsList.chunked(3).forEach { rowList ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                rowList.forEach { pos ->
                                    FilterChip(
                                        selected = selectedPositions.contains(pos),
                                        onClick = {
                                            if (selectedPositions.contains(pos)) {
                                                selectedPositions.remove(pos)
                                            } else {
                                                selectedPositions.add(pos)
                                            }
                                        },
                                        label = {
                                            Text(
                                                PositionUtils.toJapanese[pos] ?: pos,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1
                                            )
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (rowList.size < 3) {
                                    Spacer(modifier = Modifier.weight((3 - rowList.size).toFloat()))
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text("利き腕・打席", style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Column {
                        throwBatOptions.chunked(2).forEach { rowList ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceAround
                            ) {
                                rowList.forEach { option ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clickable { throwBat = option }
                                            .padding(vertical = 4.dp)
                                    ) {
                                        RadioButton(
                                            selected = (throwBat == option),
                                            onClick = { throwBat = option }
                                        )
                                        Text(text = option, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        playerToDelete?.let { player ->
            DeleteConfirmDialog(
                content = DeleteConfirmFormatter.forPlayer(
                    name = player.name,
                    uniformNumber = player.defaultUniformNumber
                ),
                onConfirm = {
                    scope.launch { repository.deletePlayer(player.id) }
                    playerToDelete = null
                },
                onDismiss = { playerToDelete = null }
            )
        }

        if (showOcrDialog) {
            LineupOcrImportDialog(
                teamName = team?.name ?: "",
                onDismiss = { showOcrDialog = false },
                onConfirmImport = { rows ->
                    scope.launch {
                        val existingNames = players.map { it.name }.toMutableSet()
                        val currentSeason = com.example.baseballscoresheet.data.SeasonLogic.resolveCurrentSeason(teamSeasons, teamId)
                        val baseId = System.currentTimeMillis()
                        var addedCount = 0
                        rows.forEachIndexed { idx, row ->
                            val trimmed = row.name.trim()
                            if (trimmed.isBlank() || trimmed in existingNames) return@forEachIndexed
                            val newId = baseId + idx + 1
                            val uniform = row.uniformNumber ?: Player.UNIFORM_NUMBER_NONE
                            repository.insertPlayer(
                                Player(
                                    id = newId,
                                    teamId = teamId,
                                    name = trimmed,
                                    kana = "",
                                    defaultUniformNumber = uniform,
                                    defaultPosition = row.position,
                                    throwBat = "右投右打"
                                )
                            )
                            if (currentSeason != null) {
                                repository.upsertSeasonPlayer(
                                    com.example.baseballscoresheet.data.SeasonPlayer(
                                        seasonId = currentSeason.id,
                                        playerId = newId,
                                        uniformNumber = uniform,
                                        defaultPosition = row.position
                                    )
                                )
                            }
                            existingNames.add(trimmed)
                            addedCount++
                        }
                        showOcrDialog = false
                        AppToast.show("OCRから${addedCount}名の選手を登録しました")
                    }
                }
            )
        }
    }
}
