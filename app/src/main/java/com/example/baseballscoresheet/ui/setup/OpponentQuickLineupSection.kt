package com.example.baseballscoresheet.ui.setup

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.toPositionJapanese
import com.example.baseballscoresheet.ui.toPositionShort

/**
 * Step 3（相手チーム）カード内に埋め込む「その場クイック入力リスト」。
 * 360dp / 412dp・fontScale 1.0f / 1.15f・ライト/ダーク両対応で 1 行が潰れない幅配分。
 */
@Composable
internal fun OpponentQuickLineupSection(
    rows: List<QuickOpponentRow>,
    teamAbbr: String,
    teamName: String,
    positionOptions: List<String>,
    onUniformChange: (index: Int, value: String) -> Unit,
    onNameChange: (index: Int, value: String) -> Unit,
    onPositionChange: (index: Int, value: String) -> Unit,
    onAddRow: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "クイック入力（空欄のまま開始も可）",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "背番 / 名前 / 守備",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp)
                )
                .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs)
        ) {
            rows.forEachIndexed { index, row ->
                OpponentQuickLineupRowItem(
                    row = row,
                    placeholder = OpponentQuickLineupLogic.placeholderName(
                        teamAbbr = teamAbbr,
                        teamName = teamName,
                        battingOrder = row.battingOrder
                    ),
                    positionOptions = positionOptions,
                    onUniformChange = { onUniformChange(index, it) },
                    onNameChange = { onNameChange(index, it) },
                    onPositionChange = { onPositionChange(index, it) }
                )
                if (index < rows.lastIndex) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )
                }
            }
        }

        if (rows.size < OpponentQuickLineupLogic.MAX_ROWS) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onAddRow,
                    contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                    modifier = Modifier.heightIn(min = 36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text(
                        text = "+ 行を追加",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun OpponentQuickLineupRowItem(
    row: QuickOpponentRow,
    placeholder: String,
    positionOptions: List<String>,
    onUniformChange: (String) -> Unit,
    onNameChange: (String) -> Unit,
    onPositionChange: (String) -> Unit
) {
    var positionMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // 1. 打順バッジ
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = CircleShape,
            modifier = Modifier.size(24.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "${row.battingOrder}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        // 2. 背番号入力欄（数字のみ・コンパクト幅・空欄OK）
        CompactOutlinedInputBox(
            value = row.uniformNumberText,
            onValueChange = { onUniformChange(OpponentQuickLineupLogic.sanitizeUniformInput(it)) },
            placeholder = "#",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textAlign = TextAlign.Center,
            modifier = Modifier.width(52.dp)
        )

        // 3. 選手名入力欄（空欄OK、プレースホルダー: 相手#N）
        CompactOutlinedInputBox(
            value = row.name,
            onValueChange = { onNameChange(OpponentQuickLineupLogic.sanitizeNameInput(it)) },
            placeholder = placeholder,
            keyboardOptions = KeyboardOptions.Default,
            textAlign = TextAlign.Start,
            modifier = Modifier.weight(1f)
        )

        // 4. 守備位置チップ（タップでドロップダウンメニュー）
        Box {
            val isUnset = row.position.isBlank()
            val chipLabel = if (isUnset) "未" else row.position.toPositionShort()
            Surface(
                onClick = { positionMenuExpanded = true },
                shape = RoundedCornerShape(10.dp),
                color = if (isUnset) {
                    MaterialTheme.colorScheme.surface
                } else {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isUnset) {
                        MaterialTheme.colorScheme.outlineVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                ),
                modifier = Modifier
                    .width(46.dp)
                    .heightIn(min = 40.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = chipLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isUnset) FontWeight.Normal else FontWeight.SemiBold,
                        color = if (isUnset) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip
                    )
                }
            }

            DropdownMenu(
                expanded = positionMenuExpanded,
                onDismissRequest = { positionMenuExpanded = false }
            ) {
                positionOptions.forEach { pos ->
                    val short = pos.toPositionShort()
                    val full = pos.toPositionJapanese()
                    val isSelected = row.position == pos
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "$short　$full",
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        },
                        onClick = {
                            onPositionChange(pos)
                            positionMenuExpanded = false
                        }
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "未　未設定",
                            fontWeight = if (row.position.isBlank()) FontWeight.Bold else FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    onClick = {
                        onPositionChange("")
                        positionMenuExpanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun CompactOutlinedInputBox(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardOptions: KeyboardOptions,
    textAlign: TextAlign,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = AppInputFieldShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.heightIn(min = 40.dp)
    ) {
        Box(
            contentAlignment = if (textAlign == TextAlign.Center) Alignment.Center else Alignment.CenterStart,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodySmall.copy(
                        textAlign = textAlign,
                        fontFeatureSettings = if (textAlign == TextAlign.Center) "tnum" else null
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                keyboardOptions = keyboardOptions,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = textAlign,
                    fontFeatureSettings = if (textAlign == TextAlign.Center) "tnum" else null
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
