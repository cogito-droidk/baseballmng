package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.theme.ButtonBall
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet

internal val FIELDER_CHIP_OPTIONS: List<Pair<Int, String>> = listOf(
    1 to "1投",
    2 to "2捕",
    3 to "3一",
    4 to "4二",
    5 to "5三",
    6 to "6遊",
    7 to "7左",
    8 to "8中",
    9 to "9右"
)

internal fun fielderChipOptions(maxFielders: Int = 9): List<Pair<Int, String>> =
    if (maxFielders >= 10) {
        FIELDER_CHIP_OPTIONS + (10 to "10中セ")
    } else {
        FIELDER_CHIP_OPTIONS
    }

internal val BASE_COVER_OPTIONS: List<Pair<String, String>> = listOf(
    "A" to "A(1塁)",
    "B" to "B(2塁)",
    "C" to "C(3塁)",
    "H" to "H(本塁)"
)

private val RUNNER_DEST_COLUMNS = listOf(0, 1, 2, 3, 4)

/**
 * 試合中オンザフライ選手情報編集ダイアログ（名前・背番号をその場で変更）
 */
@Composable
fun QuickPlayerEditDialog(
    player: Player,
    roleTitle: String,
    onDismiss: () -> Unit,
    onSave: (name: String, uniformNumber: Int) -> Unit
) {
    var name by remember(player.id) { mutableStateOf(player.name) }
    var uniformText by remember(player.id) {
        mutableStateOf(if (player.hasUniformNumber) player.defaultUniformNumber.toString() else "")
    }

    AppFormBottomSheet(
        title = "$roleTitle の情報編集",
        onDismiss = onDismiss,
        confirmText = "保存",
        onConfirm = {
            val num = uniformText.toIntOrNull() ?: Player.UNIFORM_NUMBER_NONE
            onSave(name.trim().ifBlank { player.name }, num)
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "試合中でも選手名・背番号をその場で登録・変更できます。選手交代は画面下部の「交代」から行えます。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("選手名") },
                singleLine = true,
                shape = AppInputFieldShape,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = uniformText,
                onValueChange = { input -> uniformText = input.filter { it.isDigit() }.take(3) },
                label = { Text("背番号（空欄でなし）") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = AppInputFieldShape,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
internal fun RunnerDestColumnHeader() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 2.dp)
    ) {
        Spacer(modifier = Modifier.width(60.dp))
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("アウト", "1塁", "2塁", "3塁", "生還").forEach { title ->
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
internal fun RunnerDestRow(
    label: String,
    subLabel: String,
    currentDest: Int,
    stayBase: Int?,
    options: List<Int>,
    onSelect: (Int) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        Column(modifier = Modifier.width(60.dp).padding(end = 4.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            Text(
                text = subLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            RUNNER_DEST_COLUMNS.forEach { dest ->
                if (dest !in options) {
                    Spacer(modifier = Modifier.weight(1f))
                } else {
                    val text = when {
                        dest == 0 -> "アウト"
                        dest == 4 -> "生還"
                        dest == stayBase -> "${dest}残"
                        else -> "${dest}塁"
                    }
                    val selected = currentDest == dest
                    val containerColor = when {
                        !selected -> MaterialTheme.colorScheme.surface
                        dest == 0 -> MaterialTheme.colorScheme.errorContainer
                        dest == 4 -> ButtonBall.copy(alpha = 0.16f)
                        else -> MaterialTheme.colorScheme.primaryContainer
                    }
                    val borderColor = when {
                        !selected -> MaterialTheme.colorScheme.outlineVariant
                        dest == 0 -> MaterialTheme.colorScheme.error
                        dest == 4 -> ButtonBall
                        else -> MaterialTheme.colorScheme.primary
                    }
                    val contentColor = when {
                        !selected -> MaterialTheme.colorScheme.onSurface
                        dest == 0 -> MaterialTheme.colorScheme.onErrorContainer
                        dest == 4 -> ButtonBall
                        else -> MaterialTheme.colorScheme.onPrimaryContainer
                    }
                    Surface(
                        onClick = { onSelect(dest) },
                        shape = RoundedCornerShape(8.dp),
                        color = containerColor,
                        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize().padding(horizontal = 2.dp)
                        ) {
                            Text(
                                text = text,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = contentColor,
                                maxLines = 1,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun RunnerDestRowPreview() {
    BaseballScoreSheetTheme {
        Column(modifier = Modifier.padding(12.dp).background(MaterialTheme.colorScheme.surface)) {
            RunnerDestColumnHeader()
            RunnerDestRow("打者", "高橋", 1, null, listOf(0, 1, 2, 3, 4)) {}
            RunnerDestRow("1塁", "山田", 2, 1, listOf(0, 1, 2, 3, 4)) {}
            RunnerDestRow("2塁", "鈴木", 3, 2, listOf(0, 2, 3, 4)) {}
            RunnerDestRow("3塁", "佐藤", 4, 3, listOf(0, 3, 4)) {}
        }
    }
}
