package com.example.baseballscoresheet.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import com.example.baseballscoresheet.data.Team

/**
 * 対戦相手（または先攻・後攻）チームの共通入力欄。
 * テキスト手入力による部分一致フィルタと、クリア×ボタン・ドロップダウンからの登録済みチーム選択を統合する。
 */
@Composable
fun OpponentTeamField(
    value: String,
    teams: List<Team>,
    onValueChange: (String) -> Unit,
    onSelectTeam: (Team) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "対戦相手チーム名",
    placeholder: String = "入力または登録済みチームを選択",
    clearContentDescription: String = "チーム名をクリア"
) {
    var expanded by remember { mutableStateOf(false) }
    var filterByQuery by remember { mutableStateOf(false) }

    val trimmed = value.trim()
    val filteredTeams = if (!filterByQuery || trimmed.isEmpty()) {
        teams
    } else {
        teams.filter { team ->
            team.name.contains(trimmed, ignoreCase = true) ||
                team.abbreviation.contains(trimmed, ignoreCase = true)
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = { next ->
                onValueChange(next)
                filterByQuery = next.isNotBlank()
                if (teams.isNotEmpty()) {
                    expanded = true
                }
            },
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (value.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                onValueChange("")
                                filterByQuery = false
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = clearContentDescription,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (teams.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                if (expanded) {
                                    expanded = false
                                } else {
                                    filterByQuery = false
                                    expanded = true
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (expanded) {
                                    Icons.Outlined.KeyboardArrowUp
                                } else {
                                    Icons.Outlined.KeyboardArrowDown
                                },
                                contentDescription = if (expanded) "候補を閉じる" else "登録済みチームから選択"
                            )
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        DropdownMenu(
            expanded = expanded && filteredTeams.isNotEmpty(),
            onDismissRequest = { expanded = false },
            properties = PopupProperties(focusable = false),
            modifier = Modifier.fillMaxWidth(0.85f)
        ) {
            filteredTeams.forEach { team ->
                DropdownMenuItem(
                    text = {
                        Text(if (team.isMyTeam) "★ ${team.name} (自チーム)" else team.name)
                    },
                    onClick = {
                        filterByQuery = false
                        expanded = false
                        onSelectTeam(team)
                    }
                )
            }
        }
    }
}
