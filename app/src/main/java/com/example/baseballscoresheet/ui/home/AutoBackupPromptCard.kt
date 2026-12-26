package com.example.baseballscoresheet.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.icons.outlined.CloudUpload

/**
 * 自動バックアップ未設定時にホームへ表示する初回案内カード。
 * 「設定する」で設定画面（バックアップ・復元カード）へ遷移する。
 */
@Composable
internal fun AutoBackupPromptCard(
    onSetupClick: () -> Unit,
    onLaterClick: () -> Unit,
    onNeverClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FlatSectionCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Icon(
                    imageVector = androidx.compose.material.icons.Icons.Outlined.CloudUpload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "データを自動でバックアップしませんか？",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = "機種変更や故障に備え、アプリを閉じるたびに指定フォルダへ自動で書き出せます。設定はあとからでも「設定 > データバックアップ・復元」で変更できます。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = onSetupClick, modifier = Modifier.fillMaxWidth()) {
                Text("設定する")
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onNeverClick) { Text("今後表示しない") }
                TextButton(onClick = onLaterClick) { Text("あとで") }
            }
        }
    }
}
