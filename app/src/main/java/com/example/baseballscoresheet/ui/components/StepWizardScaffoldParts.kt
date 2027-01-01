@file:Suppress("MatchingDeclarationName")

package com.example.baseballscoresheet.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.theme.AppSpacing

/**
 * ステップウィザードのタブ項目定義。
 */
data class StepWizardItem(
    val label: String,
    val badgeText: String? = null,
    val hasError: Boolean = false
)

/**
 * 上部の2〜3ステップ切替タブバー（現在ステップ強調＋任意ステップへ直接ジャンプ可能）。
 * DESIGN.md準拠: 1dp境界線・強い色はprimary1色・絵文字なし・360dp幅&fontScale 1.15f配慮。
 */
@Composable
fun StepWizardTabBar(
    steps: List<StepWizardItem>,
    currentStep: Int,
    onStepSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    showStepNumbers: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surface
) {
    Surface(
        color = containerColor,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                steps.forEachIndexed { index, step ->
                    val isSelected = index == currentStep
                    val isCompleted = index < currentStep
                    val accentColor = when {
                        step.hasError -> MaterialTheme.colorScheme.error
                        isSelected -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable { onStepSelected(index) },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            if (showStepNumbers) {
                                val badgeBg = when {
                                    step.hasError -> MaterialTheme.colorScheme.error
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    isCompleted -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                }
                                val badgeFg = when {
                                    step.hasError -> MaterialTheme.colorScheme.onError
                                    isSelected -> MaterialTheme.colorScheme.onPrimary
                                    isCompleted -> MaterialTheme.colorScheme.onPrimaryContainer
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(badgeBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${index + 1}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFeatureSettings = "tnum"
                                        ),
                                        fontWeight = FontWeight.SemiBold,
                                        color = badgeFg,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                Spacer(modifier = Modifier.width(AppSpacing.xs))
                            }
                            Text(
                                text = step.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = accentColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!step.badgeText.isNullOrBlank()) {
                                Spacer(modifier = Modifier.width(AppSpacing.xs))
                                Text(
                                    text = step.badgeText,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = accentColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .background(
                                        if (step.hasError) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        }
                                    )
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

/**
 * 下部ナビゲーションフッター（左：戻る/キャンセル/即開始、右：次へ/保存/開始）。
 * Button/TextButton の Text に color = primary 等を直書きせず、enabled = false 時の無効色を維持する。
 */
@Composable
fun StepWizardFooter(
    primaryActionText: String,
    onPrimaryAction: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryActionText: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    secondaryEnabled: Boolean = true,
    secondaryLeadingIcon: ImageVector? = null,
    primaryEnabled: Boolean = true,
    primaryLeadingIcon: ImageVector? = null,
    primaryTrailingIcon: ImageVector? = null,
    isPrimaryLoading: Boolean = false,
    applyNavigationBarsPadding: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    primaryWeight: Float = 1.25f,
    secondaryWeight: Float = 1f
) {
    Surface(
        color = containerColor,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (applyNavigationBarsPadding) Modifier.navigationBarsPadding() else Modifier)
        ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (secondaryActionText != null && onSecondaryAction != null) {
                    OutlinedButton(
                        onClick = onSecondaryAction,
                        enabled = secondaryEnabled,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (secondaryEnabled) {
                                MaterialTheme.colorScheme.outline
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                        modifier = Modifier
                            .weight(secondaryWeight)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        if (secondaryLeadingIcon != null) {
                            Icon(
                                imageVector = secondaryLeadingIcon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                        }
                        Text(
                            text = secondaryActionText,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Button(
                    onClick = onPrimaryAction,
                    enabled = primaryEnabled && !isPrimaryLoading,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                    modifier = Modifier
                        .weight(if (secondaryActionText != null && onSecondaryAction != null) primaryWeight else 1f)
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    if (isPrimaryLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                    } else if (primaryLeadingIcon != null) {
                        Icon(
                            imageVector = primaryLeadingIcon,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                    }
                    Text(
                        text = primaryActionText,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!isPrimaryLoading && primaryTrailingIcon != null) {
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Icon(
                            imageVector = primaryTrailingIcon,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
