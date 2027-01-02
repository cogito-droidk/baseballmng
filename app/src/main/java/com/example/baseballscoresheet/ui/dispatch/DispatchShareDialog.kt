package com.example.baseballscoresheet.ui.dispatch

import com.example.baseballscoresheet.ui.components.AppToast
import com.example.baseballscoresheet.ui.components.safeLaunch
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import com.example.baseballscoresheet.ui.icons.outlined.ContentCopy
import com.example.baseballscoresheet.ui.icons.outlined.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.example.baseballscoresheet.data.Coach
import com.example.baseballscoresheet.data.DispatchLogic
import com.example.baseballscoresheet.data.DispatchPlan
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.share.ShareDualActionRow
import com.example.baseballscoresheet.ui.share.ShareFileHelper
import com.example.baseballscoresheet.ui.share.ShareFormatUtils
import com.example.baseballscoresheet.ui.share.ShareFullScreenDialogScaffold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DispatchShareDialog(
    plan: DispatchPlan,
    playersById: Map<Long, Player>,
    coachesById: Map<Long, Coach> = emptyMap(),
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    val shareText = remember(plan, playersById, coachesById) {
        DispatchLogic.buildShareText(plan, playersById, coachesById)
    }
    val previewBitmap = remember(plan, playersById, coachesById) {
        DispatchImageExporter.renderBitmap(plan, playersById, coachesById)
    }
    DisposableEffect(previewBitmap) {
        onDispose {
            if (!previewBitmap.isRecycled) {
                previewBitmap.recycle()
            }
        }
    }

    val saveImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                ShareFileHelper.saveBitmapToUri(context, uri, previewBitmap)
            }
            AppToast.show(if (saved) "配車表画像を保存しました" else "画像の保存に失敗しました")
        }
    }

    ShareFullScreenDialogScaffold(
        title = "配車表を共有",
        onDismiss = onDismiss
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("画像で共有") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("テキストで共有") }
                )
            }

            if (selectedTab == 0) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    ShareDualActionRow(
                        secondaryLabel = "PNG保存",
                        secondaryIcon = Icons.Outlined.Download,
                        onSecondaryClick = {
                            val fileName = ShareFormatUtils.buildExportFileName(
                                prefix = "dispatch",
                                title = plan.date.ifBlank { "plan" },
                                extension = "png"
                            )
                            saveImageLauncher.safeLaunch(fileName, context)
                        },
                        primaryLabel = "画像を共有",
                        primaryIcon = Icons.Outlined.Share,
                        onPrimaryClick = {
                            val ok = DispatchImageExporter.shareBitmap(
                                context = context,
                                bitmap = previewBitmap,
                                title = plan.title.ifBlank { plan.date }
                            )
                            if (!ok) {
                                AppToast.show("画像の共有に失敗しました")
                            }
                        }
                    )

                    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            bitmap = previewBitmap.asImageBitmap(),
                            contentDescription = "配車表プレビュー",
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.xs)
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    ShareDualActionRow(
                        secondaryLabel = "コピー",
                        secondaryIcon = Icons.Outlined.ContentCopy,
                        onSecondaryClick = {
                            ShareFileHelper.copyTextToClipboard(
                                context = context,
                                label = "配車表",
                                text = shareText,
                                toastMessage = "テキストをコピーしました"
                            )
                        },
                        primaryLabel = "テキスト共有",
                        primaryIcon = Icons.Outlined.Share,
                        onPrimaryClick = {
                            ShareFileHelper.sharePlainText(
                                context = context,
                                text = shareText,
                                chooserTitle = "配車テキストを共有"
                            )
                        }
                    )

                    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = shareText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(AppSpacing.lg)
                        )
                    }
                }
            }
        }
    }
}
