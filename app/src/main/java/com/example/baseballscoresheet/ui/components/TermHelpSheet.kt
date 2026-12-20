package com.example.baseballscoresheet.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.HelpOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.theme.AppSpacing

/** ヘッダー右上用の `?` アイコン。タップで [initialTab] を選択した状態のヘルプを開く。 */
@Composable
fun TermHelpIconButton(initialTab: TermHelpTab, modifier: Modifier = Modifier) {
    var show by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { show = true }, modifier = modifier.size(36.dp)) {
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
            contentDescription = "用語ヘルプ",
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    if (show) {
        TermHelpSheet(initialTab = initialTab, onDismiss = { show = false })
    }
}

/** 対比カード形式の用語ヘルプ（4タブ）。 */
@Composable
fun TermHelpSheet(initialTab: TermHelpTab, onDismiss: () -> Unit) {
    var tabIndex by rememberSaveable { mutableStateOf(initialTab.ordinal) }
    val tabs = TermHelpTab.entries
    AppFormBottomSheet(
        title = "用語ヘルプ",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        ScrollableTabRow(selectedTabIndex = tabIndex, edgePadding = 0.dp) {
            tabs.forEachIndexed { i, tab ->
                Tab(selected = i == tabIndex, onClick = { tabIndex = i }, text = { Text(tab.label) })
            }
        }
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .padding(top = AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            TermHelpContent.cards(tabs[tabIndex]).forEach { ContrastCard(it) }
        }
    }
}

@Composable
private fun ContrastCard(card: TermHelpCard) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Text(card.title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            card.options.forEach { opt ->
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm), verticalAlignment = Alignment.Top) {
                    Text(
                        opt.label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.widthIn(min = 72.dp, max = 140.dp)
                    )
                    Text(opt.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ContrastCardPreview() {
    ContrastCard(TermHelpContent.cards(TermHelpTab.BATTING).first())
}
