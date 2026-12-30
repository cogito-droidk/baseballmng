package com.example.baseballscoresheet.ui.practicetools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import com.example.baseballscoresheet.data.PracticeToolsLogic
import com.example.baseballscoresheet.data.SpeedGunSummary
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.NumberStepperRow
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 保存済み球速サマリーの「自己ベスト（PB）だけ」を修正・復旧・クリアするボトムシート。
 * 最新中央値や球数は維持される。
 */
@Composable
internal fun SpeedGunPbEditSheet(
    playerName: String,
    summary: SpeedGunSummary,
    onDismiss: () -> Unit,
    onApplyPb: (newPbMaxKmh: Double, clearPreviousPb: Boolean) -> Unit
) {
    var inputText by remember(summary.playerId, summary.distanceMeters, summary.pbMaxKmh) {
        mutableStateOf(
            if (summary.pbMaxKmh > 0.0) {
                String.format(Locale.US, "%.1f", summary.pbMaxKmh)
            } else {
                String.format(Locale.US, "%.1f", summary.latestMaxKmh.coerceIn(25.0, 170.0))
            }
        )
    }
    val parsedValue = inputText.toDoubleOrNull()?.takeIf {
        it.isFinite() &&
            it in PracticeToolsLogic.MIN_VALID_PITCH_SPEED_KMH..PracticeToolsLogic.MAX_VALID_PITCH_SPEED_KMH
    }

    val adjustBy: (Double) -> Unit = { delta ->
        val base = parsedValue ?: summary.pbMaxKmh.takeIf { it > 0.0 } ?: 80.0
        val next = ((base + delta) * 2.0).roundToInt() / 2.0
        val clamped = next.coerceIn(
            PracticeToolsLogic.MIN_VALID_PITCH_SPEED_KMH,
            PracticeToolsLogic.MAX_VALID_PITCH_SPEED_KMH
        )
        inputText = String.format(Locale.US, "%.1f", clamped)
    }

    AppFormBottomSheet(
        title = "自己ベスト（MAX）を修正",
        subtitle = String.format(Locale.US, "%s ・ %.2fm（最新中央値・球数は維持）", playerName, summary.distanceMeters),
        onDismiss = onDismiss,
        confirmText = "この値で保存",
        confirmEnabled = parsedValue != null,
        onConfirm = {
            val target = parsedValue ?: return@AppFormBottomSheet
            onApplyPb(target, false)
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Text(
                text = String.format(
                    Locale.US,
                    "現在の自己ベスト: %.1f km/h / 前回最速: %.1f km/h",
                    summary.pbMaxKmh,
                    summary.latestMaxKmh
                ),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // 1. 最優先：1つ前の自己ベストに戻す
            if (summary.previousPbMaxKmh > 0.0) {
                Button(
                    onClick = { onApplyPb(summary.previousPbMaxKmh, true) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = String.format(
                            Locale.US,
                            "1つ前の自己ベストに戻す（%.1f km/h）",
                            summary.previousPbMaxKmh
                        ),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // 2. 前回の最速値に合わせる（現在のPBと異なる場合のみ）
            if (summary.latestMaxKmh > 0.0 && kotlin.math.abs(summary.latestMaxKmh - summary.pbMaxKmh) >= 0.05) {
                OutlinedButton(
                    onClick = { onApplyPb(summary.latestMaxKmh, false) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = String.format(
                            Locale.US,
                            "前回の最速値に合わせる（%.1f km/h）",
                            summary.latestMaxKmh
                        )
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 3. 数値を直接修正（0.5刻みステッパー＋直接入力）
            Text(
                text = "数値を直接修正（25.0〜170.0 km/h）",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            NumberStepperRow(
                valueText = "${inputText.ifBlank { "--.-" }} km/h",
                onDecrement = { adjustBy(-0.5) },
                onIncrement = { adjustBy(0.5) }
            )
            OutlinedTextField(
                value = inputText,
                onValueChange = { raw ->
                    inputText = raw.filter { it.isDigit() || it == '.' }.take(5)
                },
                label = { Text("自己ベスト (km/h)") },
                isError = parsedValue == null,
                supportingText = {
                    if (parsedValue == null) {
                        Text("25.0〜170.0 の数値を入力してください", color = MaterialTheme.colorScheme.error)
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = AppInputFieldShape,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 4. 自己ベストだけクリア
            TextButton(
                onClick = { onApplyPb(0.0, true) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "自己ベストだけクリア（次回保存で再登録）",
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
