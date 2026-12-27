package com.example.baseballscoresheet.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.ui.icons.outlined.Remove

/**
 * 共通の数値ステッパー（12.dp 角丸のアウトライン枠型）。
 * `OutlinedTextField` と同じ outline 枠線＋[AppInputFieldShape] の内側に `− / 値 / ＋` を収める。
 * 増減ロジックは呼び出し側の [onDecrement] / [onIncrement] に任せる低レベル版。
 */
@Composable
fun NumberStepperRow(
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    canDecrement: Boolean = true,
    canIncrement: Boolean = true,
    decrementDescription: String = "減らす",
    incrementDescription: String = "増やす"
) {
    val borderColor = if (enabled) {
        MaterialTheme.colorScheme.outline
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.38f)
    }
    Row(
        modifier = modifier.border(BorderStroke(1.dp, borderColor), AppInputFieldShape).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        StepperButton(onDecrement, enabled && canDecrement) {
            Icon(Icons.Outlined.Remove, contentDescription = decrementDescription, modifier = Modifier.size(18.dp))
        }
        Text(
            text = valueText,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            },
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
        StepperButton(onIncrement, enabled && canIncrement) {
            Icon(Icons.Outlined.Add, contentDescription = incrementDescription, modifier = Modifier.size(18.dp))
        }
    }
}

fun stepClampedValue(value: Int, delta: Int, min: Int, max: Int): Int {
    if (min > max) return min
    return (value.toLong() + delta.toLong()).coerceIn(min.toLong(), max.toLong()).toInt()
}

/**
 * 最小/最大値・ステップ幅・単位ラベル付きの簡易版。[onValueChange] は常に範囲内の値で呼ばれる。
 */
@Composable
fun NumberStepperRow(
    value: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    min: Int = 0,
    max: Int = Int.MAX_VALUE,
    step: Int = 1,
    unit: String = "",
    enabled: Boolean = true,
    decrementDescription: String = "減らす",
    incrementDescription: String = "増やす"
) {
    NumberStepperRow(
        valueText = "$value$unit",
        onDecrement = { onValueChange(stepClampedValue(value, -step, min, max)) },
        onIncrement = { onValueChange(stepClampedValue(value, step, min, max)) },
        modifier = modifier,
        enabled = enabled,
        canDecrement = value > min,
        canIncrement = value < max,
        decrementDescription = decrementDescription,
        incrementDescription = incrementDescription
    )
}

@Composable
private fun StepperButton(
    onClick: () -> Unit,
    enabled: Boolean,
    content: @Composable () -> Unit
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(32.dp),
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.5f)
        ),
        content = content
    )
}
