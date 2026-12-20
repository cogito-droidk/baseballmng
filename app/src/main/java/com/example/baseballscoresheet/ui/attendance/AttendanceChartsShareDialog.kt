package com.example.baseballscoresheet.ui.attendance

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.example.baseballscoresheet.data.AttendanceStatsLogic
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.icons.outlined.Download
import com.example.baseballscoresheet.ui.share.ShareDualActionRow
import com.example.baseballscoresheet.ui.share.ShareFileHelper
import com.example.baseballscoresheet.ui.share.ShareFullScreenDialogScaffold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 出欠グラフのプレビュー確認・PNG保存・共有を行うフルスクリーンダイアログ。
 * 配車表・練習メニュー・スタメン・審判共有と同一の UI 導線に統一している。
 */
@Composable
fun AttendanceChartsShareDialog(
    overview: AttendanceStatsLogic.AttendanceOverview,
    trendPoints: List<AttendanceStatsLogic.AttendanceTrendPoint>,
    memberStats: List<AttendanceStatsLogic.MemberAttendanceStat>,
    uniformNumberMap: Map<Long, Int>,
    forCoach: Boolean,
    granularityLabel: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val targetLabel = if (forCoach) "指導者" else "選手"
    var includeMemberList by rememberSaveable { mutableStateOf(true) }
    var anonymizeNames by rememberSaveable { mutableStateOf(false) }

    val previewBitmap = remember(
        overview,
        trendPoints,
        memberStats,
        uniformNumberMap,
        forCoach,
        granularityLabel,
        includeMemberList,
        anonymizeNames
    ) {
        AttendanceChartsImageExporter.renderBitmap(
            overview = overview,
            trendPoints = trendPoints,
            memberStats = memberStats,
            uniformNumberMap = uniformNumberMap,
            forCoach = forCoach,
            granularityLabel = granularityLabel,
            includeMemberList = includeMemberList,
            anonymizeNames = anonymizeNames
        )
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
            Toast.makeText(
                context,
                if (saved) "出欠グラフ画像を保存しました" else "画像の保存に失敗しました",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    ShareFullScreenDialogScaffold(
        title = "出欠グラフを共有",
        subtitle = "$targetLabel ・ $granularityLabel",
        onDismiss = onDismiss
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            ShareDualActionRow(
                secondaryLabel = "PNG保存",
                secondaryIcon = Icons.Outlined.Download,
                onSecondaryClick = {
                    saveImageLauncher.launch(AttendanceChartsImageExporter.buildFileName(forCoach))
                },
                primaryLabel = "画像を共有",
                primaryIcon = Icons.Outlined.Share,
                onPrimaryClick = {
                    val ok = AttendanceChartsImageExporter.shareBitmap(
                        context = context,
                        bitmap = previewBitmap,
                        forCoach = forCoach
                    )
                    if (!ok) {
                        Toast.makeText(context, "画像の共有に失敗しました", Toast.LENGTH_SHORT).show()
                    }
                }
            )

            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { includeMemberList = !includeMemberList }
                            .padding(vertical = AppSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = includeMemberList,
                            onCheckedChange = { includeMemberList = it }
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Text(
                            text = "${targetLabel}別の出席率一覧を含める",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { anonymizeNames = !anonymizeNames }
                            .padding(vertical = AppSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = anonymizeNames,
                            onCheckedChange = { anonymizeNames = it }
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Column {
                            Text(
                                text = "氏名を隠す（背番号のみ表示）",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = if (forCoach) {
                                    "指導者1・指導者2…として表示します"
                                } else {
                                    "背番号ありは #番号、なしは 選手1… で表示します"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = "出欠グラフプレビュー",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.xs)
                )
            }
        }
    }
}
