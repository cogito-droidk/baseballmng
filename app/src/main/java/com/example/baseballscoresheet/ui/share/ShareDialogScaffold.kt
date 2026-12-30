package com.example.baseballscoresheet.ui.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import com.example.baseballscoresheet.ui.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme

/**
 * 共有プレビューダイアログ共通の全画面 Scaffold シェル。
 * DESIGN.md に従い、閉じるボタン（Icons.Outlined.Close）と TopAppBar を統一する。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareFullScreenDialogScaffold(
    title: String,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        if (subtitle.isNullOrBlank()) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            Column {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Outlined.Close, contentDescription = "閉じる")
                        }
                    },
                    actions = actions
                )
            },
            bottomBar = bottomBar,
            content = content
        )
    }
}

/**
 * 保存・コピー（副ボタン）と共有（主ボタン）を横並び配置する共通アクション行。
 */
@Composable
fun ShareDualActionRow(
    secondaryLabel: String,
    secondaryIcon: ImageVector,
    onSecondaryClick: () -> Unit,
    primaryLabel: String,
    primaryIcon: ImageVector,
    onPrimaryClick: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryEnabled: Boolean = true,
    primaryEnabled: Boolean = true
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        OutlinedButton(
            onClick = onSecondaryClick,
            enabled = secondaryEnabled,
            modifier = Modifier.weight(1f)
        ) {
            Icon(secondaryIcon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(AppSpacing.xs))
            Text(secondaryLabel)
        }
        Button(
            onClick = onPrimaryClick,
            enabled = primaryEnabled,
            modifier = Modifier.weight(1f)
        ) {
            Icon(primaryIcon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(AppSpacing.xs))
            Text(primaryLabel)
        }
    }
}

/**
 * 共有プレビューダイアログの bottomBar に固定配置する標準アクションバー。
 */
@Composable
fun ShareBottomActionBar(
    secondaryLabel: String,
    secondaryIcon: ImageVector,
    onSecondaryClick: () -> Unit,
    primaryLabel: String,
    primaryIcon: ImageVector,
    onPrimaryClick: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryEnabled: Boolean = true,
    primaryEnabled: Boolean = true
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ShareDualActionRow(
                secondaryLabel = secondaryLabel,
                secondaryIcon = secondaryIcon,
                onSecondaryClick = onSecondaryClick,
                primaryLabel = primaryLabel,
                primaryIcon = primaryIcon,
                onPrimaryClick = onPrimaryClick,
                secondaryEnabled = secondaryEnabled,
                primaryEnabled = primaryEnabled,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md)
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ShareDualActionRowPreview() {
    BaseballScoreSheetTheme {
        ShareDualActionRow(
            secondaryLabel = "PNG保存",
            secondaryIcon = Icons.Outlined.Download,
            onSecondaryClick = {},
            primaryLabel = "画像を共有",
            primaryIcon = Icons.Outlined.Share,
            onPrimaryClick = {}
        )
    }
}

/**
 * PNG 画像のプレビュー・端末保存・共有を統一提供する全画面ダイアログ。
 */
@Composable
fun BitmapSharePreviewDialog(
    title: String,
    subtitle: String? = null,
    bitmap: android.graphics.Bitmap,
    filePrefix: String,
    chooserTitle: String = title,
    cacheSubDir: String = "shared_stats",
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val imageBitmap = androidx.compose.runtime.remember(bitmap) { bitmap.asImageBitmap() }
    ShareFullScreenDialogScaffold(
        title = title,
        subtitle = subtitle,
        onDismiss = onDismiss,
        bottomBar = {
            ShareBottomActionBar(
                secondaryLabel = "端末に保存",
                secondaryIcon = Icons.Outlined.Download,
                onSecondaryClick = {
                    val fileName = ShareFormatUtils.buildExportFileName(
                        prefix = filePrefix,
                        timestamp = System.currentTimeMillis().toString(),
                        extension = "png"
                    )
                    scope.launch {
                        val outcome = ShareFileHelper.saveBitmapToGalleryOrShareFallback(
                            context = context,
                            bitmap = bitmap,
                            fileName = fileName
                        )
                        when (outcome) {
                            ShareFileHelper.GallerySaveOutcome.SavedToGallery ->
                                com.example.baseballscoresheet.ui.components.AppToast.success("画像を端末に保存しました")
                            ShareFileHelper.GallerySaveOutcome.SharedFallback -> Unit
                            ShareFileHelper.GallerySaveOutcome.Failed ->
                                com.example.baseballscoresheet.ui.components.AppToast.error("画像の保存に失敗しました")
                        }
                    }
                },
                primaryLabel = "共有",
                primaryIcon = Icons.Outlined.Share,
                onPrimaryClick = {
                    val fileName = ShareFormatUtils.buildExportFileName(
                        prefix = filePrefix,
                        timestamp = System.currentTimeMillis().toString(),
                        extension = "png"
                    )
                    scope.launch {
                        val cachedFile = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            ShareFileHelper.saveBitmapToCache(
                                context = context,
                                bitmap = bitmap,
                                fileName = fileName,
                                cacheSubDir = cacheSubDir
                            )
                        }
                        val ok = cachedFile != null && ShareFileHelper.shareFile(
                            context = context,
                            file = cachedFile,
                            mimeType = "image/png",
                            chooserTitle = chooserTitle
                        )
                        if (!ok) {
                            com.example.baseballscoresheet.ui.components.AppToast.error("画像の共有に失敗しました")
                        }
                    }
                }
            )
        }
    ) { padding ->
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxWidth()
                .padding(AppSpacing.lg),
            contentAlignment = androidx.compose.ui.Alignment.Center
        ) {
            androidx.compose.foundation.Image(
                bitmap = imageBitmap,
                contentDescription = title,
                modifier = Modifier.fillMaxWidth(),
                contentScale = androidx.compose.ui.layout.ContentScale.Fit
            )
        }
    }
}

