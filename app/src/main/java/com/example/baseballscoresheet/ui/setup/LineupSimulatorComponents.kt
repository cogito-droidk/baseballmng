package com.example.baseballscoresheet.ui.setup

import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.AppSettings
import com.example.baseballscoresheet.data.AttendanceLogic
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamDivision
import com.example.baseballscoresheet.data.withSeason
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.*
import com.example.baseballscoresheet.ui.attendance.AttendancePickerDialog
import com.example.baseballscoresheet.ui.components.DivisionFilterBar
import com.example.baseballscoresheet.ui.components.NeutralTag
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json


@Composable
fun SimPositionCard(
    positionName: String,
    player: Player?,
    isSelected: Boolean,
    isSwapCandidate: Boolean = false,
    pulseAlpha: Float = 1f,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDarkSlot = com.example.baseballscoresheet.theme.LocalIsDarkTheme.current
    val brush = player?.getMultiColorBrush(isDark = isDarkSlot)
        ?: if (player == null) {
            val emptyBg = if (isDarkSlot) Color(0xFF3D161A) else Color(0xFFFFEBEE)
            Brush.linearGradient(listOf(emptyBg, emptyBg))
        } else {
            Brush.linearGradient(listOf(Color.LightGray.copy(alpha = 0.4f), Color.LightGray.copy(alpha = 0.4f)))
        }
    val textColor = when {
        player != null && isDarkSlot -> Color(0xFFF1F5F9)
        player != null -> Color(0xFF0F172A)
        isDarkSlot -> Color(0xFFFCA5A5)
        else -> Color(0xFFDC2626)
    }
    val labelColor = when {
        player != null && isDarkSlot -> Color(0xFFCBD5E1)
        player != null -> Color(0xFF1E293B)
        isDarkSlot -> Color(0xFFFCA5A5)
        else -> Color(0xFFDC2626)
    }

    val borderColor = when {
        isSelected -> Color(0xFFFF9800)
        isSwapCandidate -> Color(0xFF00E676).copy(alpha = pulseAlpha)
        player == null -> Color.Red.copy(alpha = 0.8f) // 未設定強調
        else -> Color(0xFFCBD5E1)
    }
    val borderWidth = when {
        isSelected -> 2.dp
        isSwapCandidate -> 2.dp
        else -> 1.dp
    }

    Card(
        modifier = modifier
            .border(
                width = borderWidth,
                color = borderColor,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable { onClick() },
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(brush = brush),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = positionName.toPositionShort(),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = labelColor,
                    maxLines = 1
                )
                Text(
                    text = player?.name ?: "(未設定)",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (player != null && player.hasUniformNumber) {
                    Text(
                        text = player.uniformNumberTag,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF334155),
                        maxLines = 1
                    )
                }
                if (isSelected) {
                    Text(
                        text = "選択中",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFFC2410C)
                    )
                }
            }
        }
    }
}
