package com.example.baseballscoresheet.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.theme.AppSpacing

/**
 * 大会名の入力＋登録済み・過去の大会名からのワンタップ選択を提供する共通入力欄。
 */
@Composable
fun TournamentNameField(
    value: String,
    onValueChange: (String) -> Unit,
    suggestions: List<String>,
    modifier: Modifier = Modifier,
    label: String = "大会名（任意）",
    placeholder: String = "例: 春季大会、練習試合"
) {
    SuggestableTextField(
        value = value,
        onValueChange = onValueChange,
        suggestions = suggestions,
        label = label,
        placeholder = placeholder,
        suggestionCaption = "登録済み・過去の大会から選択",
        clearContentDescription = "大会名をクリア",
        modifier = modifier
    )
}

/**
 * 球場（場所）の入力＋登録済み・過去の球場名からのワンタップ選択を提供する共通入力欄。
 */
@Composable
fun LocationNameField(
    value: String,
    onValueChange: (String) -> Unit,
    suggestions: List<String>,
    modifier: Modifier = Modifier,
    label: String = "球場・場所（任意）",
    placeholder: String = "例: ○○小学校、市民球場"
) {
    SuggestableTextField(
        value = value,
        onValueChange = onValueChange,
        suggestions = suggestions,
        label = label,
        placeholder = placeholder,
        suggestionCaption = "登録済み・過去の球場から選択",
        clearContentDescription = "球場をクリア",
        modifier = modifier
    )
}

@Composable
private fun SuggestableTextField(
    value: String,
    onValueChange: (String) -> Unit,
    suggestions: List<String>,
    label: String,
    placeholder: String,
    suggestionCaption: String,
    clearContentDescription: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            trailingIcon = if (value.isNotBlank()) {
                {
                    IconButton(onClick = { onValueChange("") }) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = clearContentDescription,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else {
                null
            },
            modifier = Modifier.fillMaxWidth()
        )
        if (suggestions.isNotEmpty()) {
            Text(
                text = suggestionCaption,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                suggestions.forEach { name ->
                    FilterChip(
                        selected = value.trim() == name,
                        onClick = {
                            onValueChange(if (value.trim() == name) "" else name)
                        },
                        label = { Text(name, maxLines = 1) }
                    )
                }
            }
        }
    }
}
