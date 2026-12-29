package com.example.baseballscoresheet.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.LocalRefinedUi

/**
 * 線区切り・影なしのフラット標準カード。
 * 半透明背景や過剰な elevation を避け、1dp の境界線でくっきり区切る。
 */
@Composable
fun FlatSectionCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    val border = BorderStroke(1.dp, borderColor)
    val colors = CardDefaults.cardColors(containerColor = containerColor)
    val elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)

    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            colors = colors,
            elevation = elevation,
            border = border,
            content = content
        )
    } else {
        Card(
            modifier = modifier,
            shape = shape,
            colors = colors,
            elevation = elevation,
            border = border,
            content = content
        )
    }
}

/**
 * 装飾箱やアイコン枠を使わない簡潔なセクション見出し。
 */
@Composable
fun SectionLabel(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    val refined = LocalRefinedUi.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                top = if (refined) 2.dp else AppSpacing.sm,
                bottom = if (refined) 0.dp else AppSpacing.xs
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (trailing != null) {
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            trailing()
        }
    }
}

/**
 * 認識に必要な情報を落ち着いて表示するタグ（ステータス・形式・カテゴリ等）。
 * 派手な多色ベタ塗りを避け、ニュートラル背景＋1dp枠線（＋任意の小ドット）で整理する。
 */
@Composable
fun NeutralTag(
    text: String,
    modifier: Modifier = Modifier,
    dotColor: Color? = null,
    accent: Boolean = false
) {
    val refined = LocalRefinedUi.current
    val containerColor = if (accent) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = if (accent) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderColor = if (accent) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = AppSpacing.sm,
                vertical = if (refined) 3.dp else AppSpacing.xs
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
            Text(
                text = text,
                style = if (refined) {
                    MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                } else {
                    MaterialTheme.typography.labelSmall
                },
                fontWeight = FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * 絵文字を使わず線アイコンで構成する統一空状態ビュー。
 */
@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(AppSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(40.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (action != null) {
            Spacer(modifier = Modifier.height(AppSpacing.sm))
            action()
        }
    }
}

/**
 * 入力・選択・設定・交代フォーム用の共通ボトムシートラッパー。
 * 固定ヘッダー（タイトル・任意サブタイトル・閉じるボタン）、スクロール可能な本文、
 * 下部固定のキャンセル・確定アクションバーを標準レイアウトとして提供する。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppFormBottomSheet(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    headerIcon: ImageVector? = null,
    confirmText: String? = null,
    onConfirm: (() -> Unit)? = null,
    confirmEnabled: Boolean = true,
    dismissText: String = "キャンセル",
    scrollable: Boolean = true,
    headerActions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val refined = LocalRefinedUi.current
    val sheetShape = if (refined) {
        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    } else {
        BottomSheetDefaults.ExpandedShape
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier,
        shape = sheetShape,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // 固定ヘッダー
            val headerPadding = if (refined) {
                Modifier.padding(start = 16.dp, end = 8.dp, bottom = 8.dp)
            } else {
                Modifier.padding(start = AppSpacing.lg, end = AppSpacing.sm, bottom = AppSpacing.sm)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(headerPadding),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (refined && headerIcon != null) {
                    Icon(
                        imageVector = headerIcon,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                headerActions()
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "閉じる",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 本文（既定で縦スクロール可能）
            val bodyPadding = if (refined) {
                Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            } else {
                Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md)
            }
            val bodyModifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .then(bodyPadding)

            Column(
                modifier = bodyModifier,
                content = content
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 下部固定アクションバー
            val footerPadding = if (refined) {
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            } else {
                Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(footerPadding),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = dismissText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (confirmText != null && onConfirm != null) {
                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                    Button(
                        onClick = onConfirm,
                        enabled = confirmEnabled,
                        shape = RoundedCornerShape(if (refined) 10.dp else 12.dp)
                    ) {
                        if (refined) {
                            Text(
                                text = confirmText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(confirmText)
                        }
                    }
                }
            }
        }
    }
}

/** テキスト入力（OutlinedTextField）共通の角丸。 */
val AppInputFieldShape = RoundedCornerShape(12.dp)
