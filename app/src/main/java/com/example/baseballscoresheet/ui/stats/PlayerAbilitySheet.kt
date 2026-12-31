package com.example.baseballscoresheet.ui.stats

import android.graphics.Bitmap
import com.example.baseballscoresheet.ui.components.AppToast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.example.baseballscoresheet.ui.icons.outlined.ReportProblem
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.BadgeTier
import com.example.baseballscoresheet.data.EvaluatedSpecialBadge
import com.example.baseballscoresheet.data.PlayerAbilityProfile
import com.example.baseballscoresheet.data.SpecialBadgeCategory
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.components.SectionLabel
import com.example.baseballscoresheet.ui.icons.outlined.Download
import com.example.baseballscoresheet.ui.icons.outlined.TipsAndUpdates
import com.example.baseballscoresheet.ui.share.ShareBottomActionBar
import com.example.baseballscoresheet.ui.share.ShareFullScreenDialogScaffold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 選手の6軸能力パラメータ＆特殊能力バッジ詳細を表示するボトムシート。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerAbilitySheet(
    profile: PlayerAbilityProfile,
    conditionLabel: String? = null,
    periodLabel: String,
    teamName: String = "",
    pastRadarResolver: ((com.example.baseballscoresheet.data.GrowthGhostPeriod) -> com.example.baseballscoresheet.data.PlayerRadarParams?)? = null,
    speedGunSummaries: List<com.example.baseballscoresheet.data.SpeedGunSummary> = emptyList(),
    onDismiss: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedCategoryKey by rememberSaveable { mutableStateOf("ALL") }
    var showNegativeAbilities by rememberSaveable { mutableStateOf(false) }
    var showSpeedDetails by rememberSaveable { mutableStateOf(false) }
    var ghostPeriodName by rememberSaveable {
        mutableStateOf(com.example.baseballscoresheet.data.GrowthGhostPeriod.NONE.name)
    }
    var inspectedBadge by remember { mutableStateOf<EvaluatedSpecialBadge?>(null) }
    var showShareDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val player = profile.player
    val subtitle = buildString {
        append(periodLabel)
        if (!conditionLabel.isNullOrBlank()) {
            append(" ・ ")
            append(conditionLabel)
        }
    }

    AppFormBottomSheet(
        title = player.nameWithUniform,
        subtitle = subtitle,
        onDismiss = onDismiss,
        dismissText = "閉じる",
        headerActions = {
            IconButton(
                onClick = {
                    val next = !showNegativeAbilities
                    showNegativeAbilities = next
                    AppToast.show(if (next) "課題（マイナス能力）を表示" else "課題（マイナス能力）を非表示")
                }
            ) {
                Icon(
                    imageVector = Icons.Outlined.ReportProblem,
                    contentDescription = if (showNegativeAbilities) "課題（マイナス能力）を非表示" else "課題（マイナス能力）を表示",
                    tint = if (showNegativeAbilities) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            // 選手属性タグ
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (player.throwBat.isNotBlank()) {
                    NeutralTag(text = player.throwBat)
                }
                if (player.grade.isNotBlank()) {
                    NeutralTag(text = player.grade)
                }
                NeutralTag(
                    text = "特能 ${profile.unlockedBadges.size}個",
                    accent = profile.unlockedBadges.isNotEmpty()
                )
                val playerSpeeds = remember(speedGunSummaries, player.id) {
                    speedGunSummaries
                        .filter { it.playerId == player.id && it.pbMaxKmh > 0.0 }
                        .sortedByDescending { it.pbMaxKmh }
                }
                val primarySpeed = remember(playerSpeeds) {
                    playerSpeeds.firstOrNull { kotlin.math.abs(it.distanceMeters - 16.0) < 0.01 }
                        ?: playerSpeeds.firstOrNull()
                }
                if (primarySpeed != null) {
                    val distLabel = if (primarySpeed.distanceMeters % 1.0 == 0.0) {
                        "${primarySpeed.distanceMeters.toInt()}m"
                    } else {
                        String.format(java.util.Locale.US, "%.2fm", primarySpeed.distanceMeters)
                    }
                    NeutralTag(
                        text = String.format(java.util.Locale.US, "最速 %.1f km/h（%s）", primarySpeed.pbMaxKmh, distLabel),
                        accent = true,
                        modifier = if (playerSpeeds.size > 1) {
                            Modifier.clickable { showSpeedDetails = !showSpeedDetails }
                        } else {
                            Modifier
                        }
                    )
                }
            }

            // 複数距離の自己ベスト一覧（タップ展開）
            val playerSpeedList = remember(speedGunSummaries, player.id) {
                speedGunSummaries
                    .filter { it.playerId == player.id && it.pbMaxKmh > 0.0 }
                    .sortedBy { it.distanceMeters }
            }
            if (showSpeedDetails && playerSpeedList.size > 1) {
                FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "球速自己ベスト（距離別・身体計測）",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        playerSpeedList.forEach { s ->
                            val estInit = s.pbInitialEstKmh.takeIf { it > 0.0 }
                                ?: com.example.baseballscoresheet.data.PracticeToolsLogic
                                    .estimateInitialPitchSpeedKmh(s.pbMaxKmh, s.distanceMeters, isRubberBall = s.isRubberBall)
                            val estSuffix = estInit?.let {
                                String.format(java.util.Locale.US, " / 初速約%.1f", it)
                            }.orEmpty()
                            val medianInit = s.latestMedianInitialEstKmh.takeIf { it > 0.0 }
                                ?: com.example.baseballscoresheet.data.PracticeToolsLogic
                                    .estimateInitialPitchSpeedKmh(s.latestAvgKmh, s.distanceMeters, isRubberBall = s.isRubberBall)
                            val medianInitSuffix = medianInit?.let {
                                String.format(java.util.Locale.US, "(初速約%.1f)", it)
                            }.orEmpty()
                            val avgPart = if (s.latestAvgKmh > 0.0) {
                                String.format(java.util.Locale.US, " ・ 中央 %.1f%s", s.latestAvgKmh, medianInitSuffix)
                            } else {
                                ""
                            }
                            Text(
                                text = String.format(
                                    java.util.Locale.US,
                                    "%.1fm: 最速 %.1f%s%s km/h",
                                    s.distanceMeters,
                                    s.pbMaxKmh,
                                    avgPart,
                                    estSuffix
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // タブ切替
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        Text(
                            text = "能力＆獲得バッジ",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = {
                        Text(
                            text = "特能図鑑",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }

            if (selectedTab == 0) {
                val selectedGhostPeriod = remember(ghostPeriodName) {
                    com.example.baseballscoresheet.data.GrowthGhostPeriod.entries.find { it.name == ghostPeriodName }
                        ?: com.example.baseballscoresheet.data.GrowthGhostPeriod.NONE
                }
                AbilityOverviewSection(
                    profile = profile,
                    showNegativeAbilities = showNegativeAbilities,
                    selectedGhostPeriod = selectedGhostPeriod,
                    pastRadarResolver = pastRadarResolver,
                    onSelectGhostPeriod = { ghostPeriodName = it.name },
                    onBadgeClick = { inspectedBadge = it },
                    onShareCardClick = { showShareDialog = true }
                )
            } else {
                BadgeEncyclopediaSection(
                    badges = if (showNegativeAbilities) profile.badges + profile.negativeBadges else profile.badges,
                    selectedCategoryKey = selectedCategoryKey,
                    onSelectCategoryKey = { selectedCategoryKey = it },
                    onBadgeClick = { inspectedBadge = it }
                )
            }
        }
    }

    inspectedBadge?.let { badge ->
        BadgeDetailDialog(
            badge = badge,
            onDismiss = { inspectedBadge = null }
        )
    }

    if (showShareDialog) {
        PlayerCardShareDialog(
            profile = profile,
            teamName = teamName,
            periodLabel = periodLabel,
            conditionLabel = conditionLabel,
            onDismiss = { showShareDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AbilityOverviewSection(
    profile: PlayerAbilityProfile,
    showNegativeAbilities: Boolean,
    selectedGhostPeriod: com.example.baseballscoresheet.data.GrowthGhostPeriod,
    pastRadarResolver: ((com.example.baseballscoresheet.data.GrowthGhostPeriod) -> com.example.baseballscoresheet.data.PlayerRadarParams?)?,
    onSelectGhostPeriod: (com.example.baseballscoresheet.data.GrowthGhostPeriod) -> Unit,
    onBadgeClick: (EvaluatedSpecialBadge) -> Unit,
    onShareCardClick: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        // 6角形レーダーチャートカード（成長ゴースト重ね比較統合）
        val ghostComparison = if (pastRadarResolver != null) {
            val cutoffDate = remember(selectedGhostPeriod) {
                com.example.baseballscoresheet.data.GrowthGhostCalculator.computeCutoffDate(selectedGhostPeriod)
            }
            val pastRadar = remember(profile.player.id, selectedGhostPeriod, pastRadarResolver) {
                pastRadarResolver(selectedGhostPeriod)
            }
            remember(selectedGhostPeriod, profile.radar, pastRadar, cutoffDate) {
                com.example.baseballscoresheet.data.GrowthGhostCalculator.compare(
                    period = selectedGhostPeriod,
                    currentRadar = profile.radar,
                    pastRadar = pastRadar,
                    cutoffDate = cutoffDate
                )
            }
        } else {
            null
        }

        FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(AppSpacing.lg)) {
                val radarProgress = com.example.baseballscoresheet.ui.components.rememberEnterProgress(
                    key = profile.player.id,
                    durationMillis = com.example.baseballscoresheet.ui.components.UiAnimationHelper.DURATION_RADAR_MS
                )
                PlayerAbilityRadarChart(
                    radar = profile.radar,
                    animationProgress = radarProgress,
                    ghostRadar = if (selectedGhostPeriod != com.example.baseballscoresheet.data.GrowthGhostPeriod.NONE) {
                        ghostComparison?.pastRadar
                    } else {
                        null
                    }
                )
                if (ghostComparison != null) {
                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                    Text(
                        text = "成長ゴースト比較（過去を破線で重ね表示）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        com.example.baseballscoresheet.data.GrowthGhostPeriod.entries.forEach { p ->
                            androidx.compose.material3.FilterChip(
                                selected = selectedGhostPeriod == p,
                                onClick = { onSelectGhostPeriod(p) },
                                label = { Text(p.label) }
                            )
                        }
                    }
                    if (selectedGhostPeriod != com.example.baseballscoresheet.data.GrowthGhostPeriod.NONE) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = ghostComparison.summaryText(profile.radar.isPitcherAxis),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = if (ghostComparison.hasData) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
                if (profile.radar.isLowSample) {
                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        val sampleLabel = "参考値（打席数少・実打席 ${profile.radar.samplePlateAppearances}）：サンプルが少ないため、下位打線基準で補正した暫定評価です。"
                        Text(
                            text = sampleLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm)
                        )
                    }
                }
            }
        }

        // 獲得済み特殊能力バッジ
        SectionLabel(
            title = "獲得した特殊能力（${profile.unlockedBadges.size}個）"
        )
        if (profile.unlockedBadges.isEmpty()) {
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "この条件ではまだ特殊能力を獲得していません。試合や練習を重ねてバッジを集めよう！",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(AppSpacing.lg)
                )
            }
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                profile.unlockedBadges.forEach { badge ->
                    SpecialBadgeChip(
                        badge = badge,
                        onClick = { onBadgeClick(badge) }
                    )
                }
            }
        }

        // 改善したい課題（オプトイン表示：デフォルト非表示）
        if (showNegativeAbilities) {
            SectionLabel(
                title = "改善したい課題（${profile.unlockedNegativeBadges.size}個）"
            )
            if (profile.unlockedNegativeBadges.isEmpty()) {
                FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "現在、該当する課題（マイナス能力）はありません。このまま良い調子を維持しよう！",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(AppSpacing.lg)
                    )
                }
            } else {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    profile.unlockedNegativeBadges.forEach { badge ->
                        SpecialBadgeChip(
                            badge = badge,
                            onClick = { onBadgeClick(badge) }
                        )
                    }
                }
            }
        }

        // 次の目標ヒント
        if (profile.nextGoalHints.isNotEmpty()) {
            SectionLabel(title = "次の目標ヒント")
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(AppSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    profile.nextGoalHints.forEachIndexed { idx, goal ->
                        if (idx > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onBadgeClick(goal) }
                                .padding(vertical = AppSpacing.xs),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.TipsAndUpdates,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                            ) {
                                Text(
                                    text = goal.nextHint ?: goal.definition.conditionSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                LinearProgressIndicator(
                                    progress = { goal.progressRatio.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )
                            }
                            TierColorDot(tier = goal.definition.tier)
                        }
                    }
                }
            }
        }

        // 選手カード共有ボタン
        Button(
            onClick = onShareCardClick,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Outlined.Share,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Text("選手カードを共有")
        }
    }
}

@Composable
private fun BadgeEncyclopediaSection(
    badges: List<EvaluatedSpecialBadge>,
    selectedCategoryKey: String,
    onSelectCategoryKey: (String) -> Unit,
    onBadgeClick: (EvaluatedSpecialBadge) -> Unit
) {
    val filteredBadges = remember(badges, selectedCategoryKey) {
        val list = if (selectedCategoryKey == "ALL") {
            badges
        } else {
            badges.filter { it.definition.category.name == selectedCategoryKey }
        }
        list.sortedWith(
            compareByDescending<EvaluatedSpecialBadge> { it.isUnlocked }
                .thenByDescending { it.progressRatio }
                .thenBy { it.definition.tier.rank }
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = selectedCategoryKey == "ALL",
                onClick = { onSelectCategoryKey("ALL") },
                label = { Text("すべて") }
            )
            SpecialBadgeCategory.entries.forEach { cat ->
                val unlockedCount = badges.count { it.definition.category == cat && it.isUnlocked }
                val chipLabel = if (unlockedCount > 0) "${cat.label} ($unlockedCount)" else cat.label
                FilterChip(
                    selected = selectedCategoryKey == cat.name,
                    onClick = { onSelectCategoryKey(cat.name) },
                    label = { Text(chipLabel) }
                )
            }
        }

        filteredBadges.forEach { badge ->
            EncyclopediaBadgeRow(
                badge = badge,
                onClick = { onBadgeClick(badge) }
            )
        }
    }
}

@Composable
private fun EncyclopediaBadgeRow(
    badge: EvaluatedSpecialBadge,
    onClick: () -> Unit
) {
    val def = badge.definition
    val isDark = com.example.baseballscoresheet.theme.LocalIsDarkTheme.current
    val (bg, fg, border) = if (badge.isUnlocked) {
        badgeColors(def, isDark = isDark)
    } else {
        Triple(
            MaterialTheme.colorScheme.surfaceContainerLowest,
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.outlineVariant
        )
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (badge.isUnlocked) bg.copy(alpha = 0.45f) else bg,
        border = BorderStroke(1.dp, border)
    ) {
        Column(
            modifier = Modifier.padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    TierColorDot(tier = def.tier)
                    Text(
                        text = def.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (badge.isUnlocked) MaterialTheme.colorScheme.onSurface else fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (badge.isUnlocked) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = fg,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (def.isNegative) "該当中" else "獲得済",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = fg
                        )
                    }
                } else {
                    Text(
                        text = "${(badge.progressRatio * 100f).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = def.conditionSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!badge.isUnlocked) {
                LinearProgressIndicator(
                    progress = { badge.progressRatio.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
                badge.nextHint?.let { hint ->
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun SpecialBadgeChip(
    badge: EvaluatedSpecialBadge,
    onClick: () -> Unit
) {
    val (bg, fg, border) = badgeColors(
        badge.definition,
        isDark = com.example.baseballscoresheet.theme.LocalIsDarkTheme.current
    )
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Text(
            text = badge.definition.name,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs)
        )
    }
}

@Composable
private fun TierColorDot(
    tier: BadgeTier,
    isNegative: Boolean = false
) {
    val isDark = com.example.baseballscoresheet.theme.LocalIsDarkTheme.current
    val (bg, _, border) = if (isNegative) {
        negativeBadgeColors(isDark = isDark)
    } else {
        tierColors(tier, isDark = isDark)
    }
    Surface(
        modifier = Modifier.size(10.dp),
        shape = CircleShape,
        color = bg,
        border = BorderStroke(1.5.dp, border)
    ) {}
}

private fun badgeColors(
    def: com.example.baseballscoresheet.data.SpecialBadgeDefinition,
    isDark: Boolean = false
): Triple<Color, Color, Color> =
    if (def.isNegative) negativeBadgeColors(isDark) else tierColors(def.tier, isDark)

private fun negativeBadgeColors(isDark: Boolean = false): Triple<Color, Color, Color> = if (isDark) {
    Triple(Color(0xFF3D161A), Color(0xFFFCA5A5), Color(0xFFF87171))
} else {
    Triple(Color(0xFFFEE2E2), Color(0xFFB91C1C), Color(0xFFEF4444))
}

private fun tierColors(tier: BadgeTier, isDark: Boolean = false): Triple<Color, Color, Color> = if (isDark) {
    when (tier) {
        BadgeTier.GOLD -> Triple(Color(0xFF3B280A), Color(0xFFFCD34D), Color(0xFFFBBF24))
        BadgeTier.SILVER -> Triple(Color(0xFF0C2D48), Color(0xFF7DD3FC), Color(0xFF38BDF8))
        BadgeTier.BRONZE -> Triple(Color(0xFF2E1065), Color(0xFFD8B4FE), Color(0xFFC084FC))
    }
} else {
    when (tier) {
        BadgeTier.GOLD -> Triple(Color(0xFFFEF3C7), Color(0xFF92400E), Color(0xFFF59E0B))
        BadgeTier.SILVER -> Triple(Color(0xFFE0F2FE), Color(0xFF075985), Color(0xFF38BDF8))
        BadgeTier.BRONZE -> Triple(Color(0xFFF3E8FF), Color(0xFF6B21A8), Color(0xFFC084FC))
    }
}

@Composable
private fun BadgeDetailDialog(
    badge: EvaluatedSpecialBadge,
    onDismiss: () -> Unit
) {
    val def = badge.definition
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                TierColorDot(tier = def.tier, isNegative = def.isNegative)
                Text(text = def.name)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                Text(
                    text = def.description,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (def.isNegative && def.improvementAdvice.isNotBlank()) {
                    val isDarkAdvice = com.example.baseballscoresheet.theme.LocalIsDarkTheme.current
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isDarkAdvice) Color(0xFF3D161A) else Color(0xFFFEF2F2),
                        border = BorderStroke(1.dp, if (isDarkAdvice) Color(0xFF7F1D1D) else Color(0xFFFECACA))
                    ) {
                        Text(
                            text = "改善のヒント: ${def.improvementAdvice}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = if (isDarkAdvice) Color(0xFFFCA5A5) else Color(0xFF991B1B),
                            modifier = Modifier.padding(AppSpacing.sm)
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "カテゴリ: ${def.category.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (def.isNegative) "該当条件: ${def.conditionSummary}" else "獲得条件: ${def.conditionSummary}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (badge.isUnlocked) {
                    Text(
                        text = if (def.isNegative) "ステータス: 改善ポイント（該当中）" else "ステータス: 獲得済み",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (def.isNegative) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                } else {
                    badge.nextHint?.let { hint ->
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("閉じる")
            }
        }
    )
}

@Composable
private fun PlayerCardShareDialog(
    profile: PlayerAbilityProfile,
    teamName: String,
    periodLabel: String,
    conditionLabel: String?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isRendering by remember { mutableStateOf(true) }
    var isSharing by remember { mutableStateOf(false) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(profile, teamName, periodLabel, conditionLabel) {
        isRendering = true
        zoomScale = 1f
        panOffset = Offset.Zero
        val rendered = withContext(Dispatchers.Default) {
            PlayerCardImageExporter.renderPlayerCardBitmap(
                profile = profile,
                teamName = teamName,
                periodLabel = periodLabel,
                conditionLabel = conditionLabel
            )
        }
        if (rendered == null) {
            AppToast.show("画像生成に失敗しました（メモリ不足）")
        }
        previewBitmap = rendered
        isRendering = false
    }

    DisposableEffect(Unit) {
        onDispose {
            previewBitmap = null
        }
    }

    ShareFullScreenDialogScaffold(
        title = "選手カード共有",
        subtitle = "${profile.player.name}（$periodLabel）",
        onDismiss = onDismiss,
        actions = {
            if (zoomScale > 1.01f) {
                TextButton(
                    onClick = {
                        zoomScale = 1f
                        panOffset = Offset.Zero
                    }
                ) {
                    Text("ズーム解除")
                }
            }
        },
        bottomBar = {
            ShareBottomActionBar(
                secondaryLabel = "PNG保存",
                secondaryIcon = Icons.Outlined.Download,
                secondaryEnabled = !isRendering && !isSharing && previewBitmap != null,
                onSecondaryClick = {
                    val bmp = previewBitmap ?: return@ShareBottomActionBar
                    if (isSharing) return@ShareBottomActionBar
                    isSharing = true
                    coroutineScope.launch {
                        try {
                            when (PlayerCardImageExporter.savePlayerCardToGallery(context, profile, bmp)) {
                                com.example.baseballscoresheet.ui.share.ShareFileHelper.GallerySaveOutcome.SavedToGallery ->
                                    AppToast.show("ギャラリーに選手カードを保存しました")
                                com.example.baseballscoresheet.ui.share.ShareFileHelper.GallerySaveOutcome.SharedFallback ->
                                    Unit
                                com.example.baseballscoresheet.ui.share.ShareFileHelper.GallerySaveOutcome.Failed ->
                                    AppToast.show("画像の保存に失敗しました")
                            }
                        } finally {
                            isSharing = false
                        }
                    }
                },
                primaryLabel = if (isSharing) "処理中..." else "画像を共有",
                primaryIcon = Icons.Outlined.Share,
                primaryEnabled = !isRendering && !isSharing && previewBitmap != null,
                onPrimaryClick = {
                    val bmp = previewBitmap ?: return@ShareBottomActionBar
                    if (isSharing) return@ShareBottomActionBar
                    isSharing = true
                    val ok = PlayerCardImageExporter.sharePlayerCardBitmap(context, profile, bmp)
                    isSharing = false
                    if (!ok) {
                        AppToast.show("画像の共有に失敗しました")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .pointerInput(profile.player.id) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (zoomScale * zoom).coerceIn(1f, 3f)
                        zoomScale = nextScale
                        panOffset = if (nextScale > 1f) {
                            val maxOffsetX = (size.width * (nextScale - 1f)) / 2f
                            val maxOffsetY = (size.height * (nextScale - 1f)) / 2f
                            Offset(
                                x = (panOffset.x + pan.x).coerceIn(-maxOffsetX, maxOffsetX),
                                y = (panOffset.y + pan.y).coerceIn(-maxOffsetY, maxOffsetY)
                            )
                        } else {
                            Offset.Zero
                        }
                    }
                },
            contentAlignment = Alignment.TopCenter
        ) {
            val bmp = previewBitmap
            if (isRendering || bmp == null) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState(), enabled = zoomScale <= 1.01f)
                        .padding(AppSpacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    Text(
                        text = "下記の内容がPNG画像として共有されます（ピンチで拡大可能）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Card(
                        modifier = Modifier
                            .widthIn(max = 520.dp)
                            .fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "${profile.player.name} 選手カード",
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(bmp.width.coerceAtLeast(1).toFloat() / bmp.height.coerceAtLeast(1).toFloat())
                                .graphicsLayer(
                                    scaleX = zoomScale,
                                    scaleY = zoomScale,
                                    translationX = panOffset.x,
                                    translationY = panOffset.y
                                )
                        )
                    }
                }
            }
        }
    }
}
