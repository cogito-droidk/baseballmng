package com.example.baseballscoresheet.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.icons.outlined.ContentCopy
import com.example.baseballscoresheet.ui.icons.outlined.Download
import com.example.baseballscoresheet.ui.icons.outlined.EditNote
import com.example.baseballscoresheet.ui.icons.outlined.History
import com.example.baseballscoresheet.ui.icons.outlined.Image

/**
 * 試合詳細画面の「共有・出力」シート。
 * スコアシート画像・PDF・LINE試合報告文・ハイライト共有を1か所へ集約する。
 */
@Composable
internal fun GameDetailShareSheet(
    sideLabel: String,
    onOpenSharePreview: () -> Unit,
    onShareScoreSheetImage: () -> Unit,
    onSaveScoreSheetImage: () -> Unit,
    onExportPdf: () -> Unit,
    onOpenHighlightShare: () -> Unit,
    onShareTextReport: () -> Unit,
    onCopyTextReport: () -> Unit,
    onDismiss: () -> Unit
) {
    AppFormBottomSheet(
        title = "共有・出力",
        headerIcon = Icons.Outlined.Share,
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            DetailSheetActionRow(
                icon = Icons.Outlined.Share,
                title = "スコアシート共有プレビュー",
                subtitle = "先攻・後攻を切り替えて画像・PDF・報告文を出力",
                onClick = {
                    onDismiss()
                    onOpenSharePreview()
                }
            )
            DetailSheetActionRow(
                icon = Icons.Outlined.EditNote,
                title = "試合ハイライト・LINE速報を作成",
                subtitle = "ハイライトカードやスコアボード画像付きで共有",
                onClick = {
                    onDismiss()
                    onOpenHighlightShare()
                }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DetailSheetActionRow(
                icon = Icons.Outlined.Share,
                title = "LINE試合報告文を共有",
                subtitle = "試合結果・個人成績のテキスト報告を共有",
                onClick = {
                    onDismiss()
                    onShareTextReport()
                }
            )
            DetailSheetActionRow(
                icon = Icons.Outlined.ContentCopy,
                title = "テキストをコピー",
                subtitle = "試合報告文をクリップボードへコピー",
                onClick = {
                    onDismiss()
                    onCopyTextReport()
                }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DetailSheetActionRow(
                icon = Icons.Outlined.Image,
                title = "スコアシート画像を共有（${sideLabel}）",
                subtitle = "表示中のイニング面を画像で共有",
                onClick = {
                    onDismiss()
                    onShareScoreSheetImage()
                }
            )
            DetailSheetActionRow(
                icon = Icons.Outlined.Download,
                title = "スコアシート画像を保存（${sideLabel}）",
                subtitle = "端末のピクチャ／ギャラリーへ保存",
                onClick = {
                    onDismiss()
                    onSaveScoreSheetImage()
                }
            )
            DetailSheetActionRow(
                icon = Icons.Outlined.Download,
                title = "PDF出力",
                subtitle = "印刷・配布用のスコアシートPDFを出力",
                onClick = {
                    onDismiss()
                    onExportPdf()
                }
            )
        }
    }
}

/**
 * 試合詳細画面の「試合を修正」シート。
 * 交代忘れ一括修正・試合メタ情報編集・記録再開・試合削除を1か所へ集約する。
 */
@Composable
internal fun GameDetailEditSheet(
    isFinished: Boolean,
    onOpenRetroactiveSub: () -> Unit,
    onOpenMetaEdit: () -> Unit,
    onResumeScoreEntry: () -> Unit,
    onResumeFastTranscribe: () -> Unit,
    onRequestDeleteGame: () -> Unit,
    onDismiss: () -> Unit
) {
    AppFormBottomSheet(
        title = "試合を修正",
        headerIcon = Icons.Outlined.Edit,
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            DetailSheetActionRow(
                icon = Icons.Outlined.History,
                title = "交代忘れを一括修正",
                subtitle = "途中出場・守備交代の反映漏れを遡って修正",
                onClick = {
                    onDismiss()
                    onOpenRetroactiveSub()
                }
            )
            DetailSheetActionRow(
                icon = Icons.Outlined.Edit,
                title = "試合情報・終了種別・メモを編集",
                subtitle = "大会名・球場・日付・終了理由・メモを変更",
                onClick = {
                    onDismiss()
                    onOpenMetaEdit()
                }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DetailSheetActionRow(
                icon = Icons.Outlined.EditNote,
                title = if (isFinished) "スコア記録画面で続きを編集・再開" else "通常入力で再開",
                subtitle = if (isFinished) "終了状態を解除してスコア入力画面を開きます" else "リアルタイム入力画面で記録を続けます",
                onClick = {
                    onDismiss()
                    onResumeScoreEntry()
                }
            )
            if (!isFinished) {
                DetailSheetActionRow(
                    icon = Icons.Outlined.EditNote,
                    title = "高速転記で再開",
                    subtitle = "紙スコア高速転記画面で記録を続けます",
                    onClick = {
                        onDismiss()
                        onResumeFastTranscribe()
                    }
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DetailSheetActionRow(
                icon = Icons.Outlined.Delete,
                title = "この試合を削除",
                subtitle = "試合記録と関連する打席・投球データを削除",
                tint = MaterialTheme.colorScheme.error,
                onClick = {
                    onDismiss()
                    onRequestDeleteGame()
                }
            )
        }
    }
}

@Composable
private fun DetailSheetActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    FlatSectionCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(AppSpacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (tint == MaterialTheme.colorScheme.error) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
