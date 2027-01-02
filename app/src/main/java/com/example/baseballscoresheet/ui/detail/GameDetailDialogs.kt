package com.example.baseballscoresheet.ui.detail

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.AppSettings
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.AppFullScreenDialog
import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.LocationNameField
import com.example.baseballscoresheet.ui.components.TimeInputField
import com.example.baseballscoresheet.ui.components.TournamentNameField

@Composable
internal fun PlayEditImpactConfirmDialog(
    neutralizedCount: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("後続プレーが無効化されます") },
        text = {
            Text(
                "この編集により3アウトに達するため、後続の記録${neutralizedCount}件の得点・アウト・走者記録がクリアされます。このまま保存しますか？"
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("保存して再計算")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("キャンセル")
            }
        }
    )
}

@Composable
internal fun ResumeGameConfirmDialog(
    onResumeScoreEntry: () -> Unit,
    onResumeFastTranscribe: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("試合終了を解除しますか？") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("試合ステータスを「記録中」に戻し、スコア入力画面を開きます。Undoや追加記録、再度の試合終了が行えます。")
                OutlinedButton(
                    onClick = onResumeFastTranscribe,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("高速転記で再開する")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onResumeScoreEntry) {
                Text("通常入力で再開する", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("キャンセル")
            }
        }
    )
}

@Composable
internal fun GameMetaEditBottomSheet(
    game: Game,
    games: List<Game>,
    appSettings: AppSettings,
    onSave: (Game) -> Unit,
    onDismiss: () -> Unit
) {
    var tournament by remember(game.id) { mutableStateOf(game.tournamentName) }
    var startTime by remember(game.id) { mutableStateOf(game.startTime) }
    var endTime by remember(game.id) { mutableStateOf(game.endTime) }
    var location by remember(game.id) { mutableStateOf(game.location) }
    var weather by remember(game.id) { mutableStateOf(game.weather) }
    var endReason by remember(game.id) { mutableStateOf(game.endReason) }
    var plateUmpire by remember(game.id) { mutableStateOf(game.plateUmpire) }
    var baseUmpires by remember(game.id) { mutableStateOf(game.baseUmpires) }
    var lineUmpire by remember(game.id) { mutableStateOf(game.lineUmpire) }
    var managerName by remember(game.id) { mutableStateOf(game.managerName) }
    var announcerName by remember(game.id) { mutableStateOf(game.announcerName) }
    var scorerName by remember(game.id) { mutableStateOf(game.scorerName) }
    var memo by remember(game.id) { mutableStateOf(game.memo) }

    AppFormBottomSheet(
        title = "公式シート情報の編集",
        onDismiss = onDismiss,
        confirmText = "保存",
        onConfirm = {
            val updated = game.copy(
                tournamentName = tournament.trim(),
                startTime = startTime.trim(),
                endTime = endTime.trim(),
                location = location.trim(),
                weather = weather.trim(),
                endReason = endReason.trim(),
                plateUmpire = plateUmpire.trim(),
                baseUmpires = baseUmpires.trim(),
                lineUmpire = lineUmpire.trim(),
                managerName = managerName.trim(),
                announcerName = announcerName.trim(),
                scorerName = scorerName.trim(),
                memo = memo.trim()
            )
            onSave(updated)
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val tournamentSuggestions = remember(games, appSettings.savedTournaments) {
                (appSettings.savedTournaments.map { it.trim() } + games.map { it.tournamentName.trim() })
                    .filter { it.isNotEmpty() }
                    .distinct()
            }
            val locationSuggestions = remember(games, appSettings.savedLocations) {
                (appSettings.savedLocations.map { it.trim() } + games.map { it.location.trim() })
                    .filter { it.isNotEmpty() }
                    .distinct()
            }
            TournamentNameField(
                value = tournament,
                onValueChange = { tournament = it },
                suggestions = tournamentSuggestions,
                label = "大会名・回戦"
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TimeInputField(
                    value = startTime,
                    onValueChange = { startTime = it },
                    label = "開始時刻",
                    onClear = { startTime = "" },
                    compact = true,
                    modifier = Modifier.weight(1f)
                )
                TimeInputField(
                    value = endTime,
                    onValueChange = { endTime = it },
                    label = "終了時刻",
                    onClear = { endTime = "" },
                    compact = true,
                    modifier = Modifier.weight(1f)
                )
            }
            LocationNameField(
                value = location,
                onValueChange = { location = it },
                suggestions = locationSuggestions,
                label = "球場",
                placeholder = "例: 中央小学校、市民球場"
            )
            OutlinedTextField(
                value = weather,
                onValueChange = { weather = it },
                label = { Text("天候・風向") },
                singleLine = true,
                shape = AppInputFieldShape,
                modifier = Modifier.fillMaxWidth()
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "終了種別",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Game.END_REASON_OPTIONS.forEach { (value, label) ->
                        FilterChip(
                            selected = endReason == value,
                            onClick = { endReason = value },
                            label = { Text(label) }
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = plateUmpire,
                    onValueChange = { plateUmpire = it },
                    label = { Text("球審") },
                    singleLine = true,
                    shape = AppInputFieldShape,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = lineUmpire,
                    onValueChange = { lineUmpire = it },
                    label = { Text("線審") },
                    singleLine = true,
                    shape = AppInputFieldShape,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = baseUmpires,
                onValueChange = { baseUmpires = it },
                label = { Text("塁審（① ② ③）") },
                singleLine = true,
                shape = AppInputFieldShape,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = managerName,
                    onValueChange = { managerName = it },
                    label = { Text("監督") },
                    singleLine = true,
                    shape = AppInputFieldShape,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = scorerName,
                    onValueChange = { scorerName = it },
                    label = { Text("記録者") },
                    singleLine = true,
                    shape = AppInputFieldShape,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = announcerName,
                    onValueChange = { announcerName = it },
                    label = { Text("放送者") },
                    singleLine = true,
                    shape = AppInputFieldShape,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = memo,
                    onValueChange = { memo = it },
                    label = { Text("メモ") },
                    singleLine = true,
                    shape = AppInputFieldShape,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
internal fun ScoreSheetZoomDialog(
    zoomBitmap: ImageBitmap,
    onDismiss: () -> Unit
) {
    AppFullScreenDialog(
        onDismissRequest = onDismiss
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.95f))
        ) {
            var scale by remember { mutableFloatStateOf(1f) }
            var offset by remember { mutableStateOf(Offset.Zero) }
            var containerSize by remember { mutableStateOf(IntSize.Zero) }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { containerSize = it }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = newScale
                            if (newScale > 1f) {
                                val aspect = if (zoomBitmap.height > 0) zoomBitmap.width.toFloat() / zoomBitmap.height.toFloat() else 1f
                                val renderedH = minOf(containerSize.height.toFloat(), containerSize.width / aspect)
                                val maxX = (containerSize.width * (newScale - 1f)) / 2f
                                val maxY = ((renderedH * newScale - containerSize.height.toFloat()) / 2f).coerceAtLeast(0f)
                                offset = Offset(
                                    x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                                    y = (offset.y + pan.y).coerceIn(-maxY, maxY)
                                )
                            } else {
                                offset = Offset.Zero
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                val imageAspect = if (zoomBitmap.width > 0 && zoomBitmap.height > 0) {
                    zoomBitmap.width.toFloat() / zoomBitmap.height.toFloat()
                } else {
                    1f
                }
                Image(
                    bitmap = zoomBitmap,
                    contentDescription = "スコアシート拡大",
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(imageAspect)
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y
                        )
                )
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
            ) {
                Text("閉じる")
            }

            Text(
                text = "ピンチ操作で拡大縮小 / ドラッグで移動",
                color = Color.LightGray,
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp)
            )
        }
    }
}
