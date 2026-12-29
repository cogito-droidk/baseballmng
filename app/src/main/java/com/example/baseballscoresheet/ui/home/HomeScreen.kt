package com.example.baseballscoresheet.ui.home

import android.content.Intent
import android.net.Uri
import com.example.baseballscoresheet.ui.components.AppToast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.Assignment
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.MenuBook
import com.example.baseballscoresheet.ui.icons.outlined.BarChart
import com.example.baseballscoresheet.ui.icons.outlined.CalendarToday
import com.example.baseballscoresheet.ui.icons.outlined.DirectionsCar
import com.example.baseballscoresheet.ui.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Close
import com.example.baseballscoresheet.ui.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Settings
import com.example.baseballscoresheet.ui.icons.outlined.SportsBaseball
import com.example.baseballscoresheet.ui.icons.outlined.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import com.example.baseballscoresheet.*
import com.example.baseballscoresheet.R
import com.example.baseballscoresheet.data.*
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.theme.LocalRefinedUi
import com.example.baseballscoresheet.ui.components.AppWindowWidthClass
import com.example.baseballscoresheet.ui.components.ClampFontScale
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.components.ResponsiveContentContainer
import com.example.baseballscoresheet.ui.components.ResponsiveMaxWidth
import com.example.baseballscoresheet.ui.components.ResponsiveWindowPolicy
import com.example.baseballscoresheet.ui.components.SectionLabel

data class HomeSummary(
    val teamName: String = "マイチーム",
    val playerCount: Int = 0,
    val coachCount: Int = 0,
    val totalGames: Int = 0,
    val activeGameCount: Int = 0,
    val latestActiveGameId: Long? = null,
    val latestGameDate: String? = null,
    val umpireInProgressLabel: String? = null,
    val practicePlanCount: Int = 0,
    val latestPracticeDate: String? = null,
    val lineupPlanCount: Int = 0,
    val attendanceRecordCount: Int = 0,
    val latestAttendanceDate: String? = null,
    val dispatchPlanCount: Int = 0,
    val latestDispatchDate: String? = null,
    val drillNoteCount: Int = 0,
    val statsPeriodLabel: String = StatsPeriodFilter.THIS_FISCAL_YEAR.label,
    val statsSummaryText: String? = null,
    val statsRecordText: String? = null,
    val statsAvgText: String? = null,
    val statsEraText: String? = null
) {
    val shouldShowInitialSetupGuide: Boolean
        get() = playerCount == 0 && totalGames == 0
}

internal fun buildHomeSummary(
    teams: List<Team>,
    players: List<Player>,
    coaches: List<Coach>,
    games: List<Game>,
    umpireState: UmpireSavedState?,
    practicePlans: List<PracticePlan>,
    lineupPlans: List<LineupPlan>,
    drillNotes: List<DrillNote>,
    attendanceRecords: List<AttendanceRecord> = emptyList(),
    dispatchPlans: List<DispatchPlan> = emptyList(),
    pitchRecords: List<PitchRecord> = emptyList(),
    appSettings: AppSettings = AppSettings(),
    teamSeasons: List<TeamSeason> = emptyList()
): HomeSummary {
    val myTeam = teams.find { it.isMyTeam } ?: teams.firstOrNull()
    val myTeamId = myTeam?.id
    val myPlayers = if (myTeamId != null) {
        players.filter { it.teamId == myTeamId && !it.isTemporary }
    } else {
        emptyList()
    }
    val myCoaches = if (myTeamId != null) {
        coaches.filter { it.teamId == myTeamId }
    } else {
        emptyList()
    }

    val scoreGames = games.filter { it.isScoreSheetGame }
    val activeScoreGames = scoreGames.filter { !it.isFinished }
    val activeGames = activeScoreGames.size
    val latestActiveGameId = activeScoreGames.maxByOrNull { "${it.date}_${it.id}" }?.id
    val latestGame = scoreGames.maxByOrNull { "${it.date}_${it.id}" }
    val latestPractice = practicePlans.maxByOrNull { "${it.date}_${it.id}" }
    val latestAttendance = attendanceRecords.maxByOrNull { "${it.date}_${it.id}" }
    val latestDispatch = dispatchPlans.maxByOrNull { "${it.date}_${it.id}" }

    val umpireLabel = umpireState?.let { st ->
        val hasProgress = st.inning > 1 ||
            !st.isTopInning ||
            st.balls > 0 ||
            st.strikes > 0 ||
            st.outs > 0 ||
            st.visitorInningScores.any { it > 0 } ||
            st.homeInningScores.any { it > 0 }
        if (hasProgress) {
            val half = if (st.isTopInning) "表" else "裏"
            "${st.inning}回${half} 進行中"
        } else {
            null
        }
    }

    val periodFilter = StatsPeriodFilter.fromKey(appSettings.defaultStatsPeriod)
    val periodLabel = if (periodFilter == StatsPeriodFilter.CUSTOM &&
        (appSettings.defaultStatsCustomStart.isNotBlank() || appSettings.defaultStatsCustomEnd.isNotBlank())
    ) {
        "${appSettings.defaultStatsCustomStart.ifBlank { "..." }}〜${appSettings.defaultStatsCustomEnd.ifBlank { "..." }}"
    } else {
        periodFilter.label
    }
    val currentSeason = SeasonLogic.resolveCurrentSeason(teamSeasons, myTeamId)
    val statsSnap = StatsCalculator.calculate(
        teams = teams,
        players = players,
        games = games,
        pitchRecords = pitchRecords,
        filter = StatsFilterConfig(
            period = periodFilter,
            customStartDate = appSettings.defaultStatsCustomStart,
            customEndDate = appSettings.defaultStatsCustomEnd
        ),
        currentSeason = currentSeason
    )
    val hasRecord = statsSnap.record.games > 0 ||
        statsSnap.record.wins > 0 ||
        statsSnap.record.losses > 0 ||
        statsSnap.record.draws > 0
    val hasIndividualStats = statsSnap.batters.isNotEmpty() || statsSnap.pitchers.isNotEmpty()
    val statsText = if (statsSnap.filteredGameCount > 0 || hasRecord || hasIndividualStats) {
        val rec = statsSnap.record
        val parts = mutableListOf<String>()
        if (hasRecord) {
            parts.add("${rec.wins}勝${rec.losses}敗${if (rec.draws > 0) "${rec.draws}分" else ""}")
        }
        statsSnap.teamBatting.avg?.let { parts.add("打率 ${StatsFormatter.rate3(it)}") }
        statsSnap.teamPitching.era?.let { parts.add("防御率 ${StatsFormatter.decimal2(it)}") }
        if (!hasRecord) {
            val memberParts = mutableListOf<String>()
            if (statsSnap.batters.isNotEmpty()) memberParts.add("打撃${statsSnap.batters.size}名")
            if (statsSnap.pitchers.isNotEmpty()) memberParts.add("投手${statsSnap.pitchers.size}名")
            if (memberParts.isNotEmpty()) {
                parts.add(memberParts.joinToString("/"))
            }
        }
        parts.joinToString(" ・ ").takeIf { it.isNotBlank() }
    } else {
        null
    }

    val statsRecordText = if (hasRecord) {
        val rec = statsSnap.record
        "${rec.wins}勝${rec.losses}敗${if (rec.draws > 0) "${rec.draws}分" else ""}"
    } else null
    val statsAvgText = statsSnap.teamBatting.avg?.let { StatsFormatter.rate3(it) }
    val statsEraText = statsSnap.teamPitching.era?.let { StatsFormatter.decimal2(it) }

    return HomeSummary(
        teamName = myTeam?.name?.ifBlank { "マイチーム" } ?: "マイチーム",
        playerCount = myPlayers.size,
        coachCount = myCoaches.size,
        totalGames = scoreGames.size,
        activeGameCount = activeGames,
        latestActiveGameId = latestActiveGameId,
        latestGameDate = latestGame?.date?.takeIf { it.isNotBlank() },
        umpireInProgressLabel = umpireLabel,
        practicePlanCount = practicePlans.size,
        latestPracticeDate = latestPractice?.date?.takeIf { it.isNotBlank() },
        lineupPlanCount = lineupPlans.size,
        attendanceRecordCount = attendanceRecords.size,
        latestAttendanceDate = latestAttendance?.date?.takeIf { it.isNotBlank() },
        dispatchPlanCount = dispatchPlans.size,
        latestDispatchDate = latestDispatch?.date?.takeIf { it.isNotBlank() },
        drillNoteCount = drillNotes.size,
        statsPeriodLabel = periodLabel,
        statsSummaryText = statsText,
        statsRecordText = statsRecordText,
        statsAvgText = statsAvgText,
        statsEraText = statsEraText
    )
}

@Composable
fun HomeScreen(
    repository: DataRepository,
    onItemClick: (NavKey) -> Unit,
    modifier: Modifier = Modifier
) {
    val teams by repository.teams.collectAsState()
    val players by repository.players.collectAsState()
    val coaches by repository.coaches.collectAsState()
    val games by repository.games.collectAsState()
    val pitchRecords by repository.pitchRecords.collectAsState()
    val appSettings by repository.appSettings.collectAsState()
    val umpireState by repository.umpireState.collectAsState()
    val practicePlans by repository.practicePlans.collectAsState()
    val lineupPlans by repository.lineupPlans.collectAsState()
    val attendanceRecords by repository.attendanceRecords.collectAsState()
    val dispatchPlans by repository.dispatchPlans.collectAsState()
    val drillNotes by repository.drillNotes.collectAsState()
    val teamSeasons by repository.teamSeasons.collectAsState()

    val summary = remember(
        teams, players, coaches, games, pitchRecords, appSettings, umpireState, practicePlans, lineupPlans, attendanceRecords, dispatchPlans, drillNotes, teamSeasons
    ) {
        buildHomeSummary(
            teams = teams,
            players = players,
            coaches = coaches,
            games = games,
            umpireState = umpireState,
            practicePlans = practicePlans,
            lineupPlans = lineupPlans,
            drillNotes = drillNotes,
            attendanceRecords = attendanceRecords,
            dispatchPlans = dispatchPlans,
            pitchRecords = pitchRecords,
            appSettings = appSettings,
            teamSeasons = teamSeasons
        )
    }

    val context = LocalContext.current
    val homeScope = rememberCoroutineScope()
    var availableUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }

    LaunchedEffect(appSettings.autoCheckAppUpdate) {
        if (!appSettings.autoCheckAppUpdate) {
            availableUpdate = null
            return@LaunchedEffect
        }
        when (val result = AppUpdateChecker.checkForUpdate(context)) {
            is AppUpdateCheckResult.UpdateAvailable -> {
                availableUpdate = if (AppUpdateChecker.isVersionDismissed(context, result.info.latestVersion)) {
                    null
                } else {
                    result.info
                }
            }
            else -> {
                availableUpdate = null
            }
        }
    }

    HomeScreenContent(
        summary = summary,
        onItemClick = onItemClick,
        showAutoBackupPrompt = AutoBackupLogic.shouldShowSetupPrompt(appSettings),
        onDismissAutoBackupPrompt = { homeScope.launch { repository.dismissAutoBackupPrompt() } },
        availableUpdate = availableUpdate,
        onOpenUpdate = { info ->
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(info.releaseUrl))
                context.startActivity(intent)
            }.onFailure {
                AppToast.show("ブラウザを開けませんでした")
            }
        },
        onDismissUpdate = { info ->
            AppUpdateChecker.dismissVersion(context, info.latestVersion)
            availableUpdate = null
        },
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreenContent(
    summary: HomeSummary,
    onItemClick: (NavKey) -> Unit,
    showAutoBackupPrompt: Boolean = false,
    onDismissAutoBackupPrompt: () -> Unit = {},
    availableUpdate: AppUpdateInfo? = null,
    onOpenUpdate: (AppUpdateInfo) -> Unit = {},
    onDismissUpdate: (AppUpdateInfo) -> Unit = {},
    modifier: Modifier = Modifier
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_app_brand_mark),
                            contentDescription = "ベボマネ",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        if (summary.teamName.isNotBlank()) {
                            Text(
                                text = summary.teamName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { onItemClick(Settings) }) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "アプリ設定"
                        )
                    }
                }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val refined = LocalRefinedUi.current
            val isCompactHeight = maxHeight < 680.dp
            val fontScale = LocalDensity.current.fontScale
            val effectiveHeightDp = maxHeight.value / fontScale.coerceAtLeast(1.0f)
            val isSpaciousRefined = refined && !isCompactHeight && effectiveHeightDp >= 640f
            val stackCompactTools = maxWidth.value / fontScale.coerceAtLeast(1.0f) < (if (refined) 270f else 300f)
            val isExpandedWidth = ResponsiveWindowPolicy.resolveWindowWidthClass(maxWidth.value.toInt()) ==
                AppWindowWidthClass.EXPANDED
            val verticalGap = when {
                isSpaciousRefined -> 12.dp
                refined && isCompactHeight -> 6.dp
                refined -> 8.dp
                isCompactHeight -> AppSpacing.sm
                else -> AppSpacing.md
            }
            val cardPadding = when {
                isSpaciousRefined -> 14.dp
                refined && isCompactHeight -> 8.dp
                refined -> 10.dp
                isCompactHeight -> AppSpacing.md
                else -> AppSpacing.lg
            }
            val heroVerticalPadding = when {
                isSpaciousRefined -> 20.dp
                refined && isCompactHeight -> 10.dp
                refined -> 14.dp
                else -> cardPadding
            }
            val prepCellVerticalPadding = when {
                isSpaciousRefined -> 18.dp
                refined && isCompactHeight -> 9.dp
                refined -> 12.dp
                else -> cardPadding
            }
            var isSetupGuideDismissed by rememberSaveable { mutableStateOf(false) }
            var isAutoBackupPromptLater by rememberSaveable { mutableStateOf(false) }

            val gameSection: @Composable () -> Unit = {
                // ── 試合セクション（最重要アクションを一番大きく） ──
                SectionLabel(title = "試合")

                if (refined) {
                    ClampFontScale(maxFontScale = 1.12f) {
                        PrimaryFeatureCard(
                            title = "スコア記録",
                            metricText = buildString {
                                if (summary.totalGames == 0) {
                                    append("まだ記録された試合はありません")
                                } else {
                                    append("記録済み ${summary.totalGames}試合")
                                    summary.latestGameDate?.let { append(" ・ 最新 $it") }
                                }
                            },
                            statusTag = if (summary.activeGameCount > 0) "記録中 ${summary.activeGameCount}試合" else null,
                            icon = Icons.Outlined.EditNote,
                            contentPadding = heroVerticalPadding,
                            spacious = isSpaciousRefined,
                            onClick = { onItemClick(ScoreMode) }
                        )
                    }
                } else {
                    PrimaryFeatureCard(
                        title = "スコア記録",
                        metricText = buildString {
                            if (summary.totalGames == 0) {
                                append("まだ記録された試合はありません")
                            } else {
                                append("記録済み ${summary.totalGames}試合")
                                summary.latestGameDate?.let { append(" ・ 最新 $it") }
                            }
                        },
                        statusTag = if (summary.activeGameCount > 0) "記録中 ${summary.activeGameCount}試合" else null,
                        icon = Icons.Outlined.EditNote,
                        contentPadding = heroVerticalPadding,
                        onClick = { onItemClick(ScoreMode) }
                    )
                }

                SecondaryActionCard(
                    title = "試合カウント・審判",
                    subtitle = summary.umpireInProgressLabel ?: "BSOカウント・投球数・試合時間",
                    statusTag = if (summary.umpireInProgressLabel != null) "進行中" else null,
                    icon = Icons.Outlined.Timer,
                    contentPadding = cardPadding,
                    spaciousIcon = isSpaciousRefined,
                    onClick = { onItemClick(UmpireMode(true)) }
                )

                val hasStructuredStats = summary.statsRecordText != null ||
                    summary.statsAvgText != null ||
                    summary.statsEraText != null
                if (refined && hasStructuredStats) {
                    ClampFontScale(maxFontScale = 1.12f) {
                        RefinedTeamStatsCard(
                            periodLabel = summary.statsPeriodLabel,
                            recordText = summary.statsRecordText ?: "-",
                            avgText = summary.statsAvgText ?: "-",
                            eraText = summary.statsEraText ?: "-",
                            contentPadding = cardPadding,
                            spacious = isSpaciousRefined,
                            onClick = { onItemClick(TeamStats) }
                        )
                    }
                } else {
                    SecondaryActionCard(
                        title = "チーム・個人成績",
                        subtitle = summary.statsSummaryText ?: "勝敗・チーム打率・個人成績・簡易登録・CSV取込",
                        statusTag = if (summary.statsSummaryText != null) summary.statsPeriodLabel else null,
                        icon = Icons.Outlined.BarChart,
                        highlightSubtitle = summary.statsSummaryText != null,
                        contentPadding = cardPadding,
                        spaciousIcon = isSpaciousRefined,
                        onClick = { onItemClick(TeamStats) }
                    )
                }
            }

            val prepAndTeamSection: @Composable () -> Unit = {
                // ── 準備・練習セクション（スリムな2列） ──
                SectionLabel(title = "準備・練習")

                if (refined) {
                    ClampFontScale(maxFontScale = 1.10f) {
                        RefinedPrepGridCard(
                            summary = summary,
                            contentPadding = prepCellVerticalPadding,
                            spacious = isSpaciousRefined,
                            stackVertical = stackCompactTools,
                            onItemClick = onItemClick
                        )
                    }
                } else if (stackCompactTools) {
                    CompactToolCard(
                        title = "出欠管理",
                        subMetric = summary.latestAttendanceDate?.let { "最新 $it" } ?: "練習・試合の出欠",
                        icon = Icons.AutoMirrored.Outlined.FactCheck,
                        contentPadding = cardPadding,
                        onClick = { onItemClick(AttendanceList) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    CompactToolCard(
                        title = "練習メニュー",
                        subMetric = summary.latestPracticeDate?.let { "最新 $it" } ?: "タイムテーブル作成",
                        icon = Icons.Outlined.CalendarToday,
                        contentPadding = cardPadding,
                        onClick = { onItemClick(PracticePlanList) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    CompactToolCard(
                        title = "スタメン検討",
                        subMetric = "打順・守備プラン",
                        icon = Icons.AutoMirrored.Outlined.Assignment,
                        contentPadding = cardPadding,
                        onClick = { onItemClick(LineupPlanList) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    CompactToolCard(
                        title = "配車設定",
                        subMetric = summary.latestDispatchDate?.let { "最新 $it" } ?: "車両・配車表共有",
                        icon = Icons.Outlined.DirectionsCar,
                        contentPadding = cardPadding,
                        onClick = { onItemClick(DispatchPlanList) },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        CompactToolCard(
                            title = "出欠管理",
                            subMetric = summary.latestAttendanceDate?.let { "最新 $it" } ?: "練習・試合の出欠",
                            icon = Icons.AutoMirrored.Outlined.FactCheck,
                            contentPadding = cardPadding,
                            onClick = { onItemClick(AttendanceList) },
                            modifier = Modifier.weight(1f)
                        )
                        CompactToolCard(
                            title = "練習メニュー",
                            subMetric = summary.latestPracticeDate?.let { "最新 $it" } ?: "タイムテーブル作成",
                            icon = Icons.Outlined.CalendarToday,
                            contentPadding = cardPadding,
                            onClick = { onItemClick(PracticePlanList) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        CompactToolCard(
                            title = "スタメン検討",
                            subMetric = "打順・守備プラン",
                            icon = Icons.AutoMirrored.Outlined.Assignment,
                            contentPadding = cardPadding,
                            onClick = { onItemClick(LineupPlanList) },
                            modifier = Modifier.weight(1f)
                        )
                        CompactToolCard(
                            title = "配車設定",
                            subMetric = summary.latestDispatchDate?.let { "最新 $it" } ?: "車両・配車表共有",
                            icon = Icons.Outlined.DirectionsCar,
                            contentPadding = cardPadding,
                            onClick = { onItemClick(DispatchPlanList) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (!refined) {
                    SecondaryActionCard(
                        title = "練習ドリルノート",
                        subtitle = if (summary.drillNoteCount > 0) {
                            "登録済み ${summary.drillNoteCount}件"
                        } else {
                            "練習メモ・動画リンクをストック"
                        },
                        statusTag = null,
                        icon = Icons.AutoMirrored.Outlined.MenuBook,
                        contentPadding = cardPadding,
                        onClick = { onItemClick(DrillNoteList) }
                    )

                    SecondaryActionCard(
                        title = "野球ルール図解",
                        subtitle = "アニメーションでルール・連係・審判を理解",
                        statusTag = null,
                        icon = Icons.Outlined.SportsBaseball,
                        contentPadding = cardPadding,
                        onClick = { onItemClick(RuleGuide) }
                    )
                }

                // ── チーム管理セクション（カードにせず軽い線区切りリスト行） ──
                SectionLabel(title = "チーム管理")

                if (refined) {
                    FlatSectionCard(
                        onClick = { onItemClick(TeamManager) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.lg, vertical = cardPadding),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Groups,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(if (isSpaciousRefined) 20.dp else 18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "チーム・メンバー管理",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "選手 ${summary.playerCount}名 ・ 指導者 ${summary.coachCount}名",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onItemClick(TeamManager) }
                                .padding(vertical = cardPadding),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Groups,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "チーム・メンバー管理",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "選手 ${summary.playerCount}名 ・ 指導者 ${summary.coachCount}名",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }

            ResponsiveContentContainer(
                maxWidth = if (isExpandedWidth) ResponsiveMaxWidth.Dashboard else ResponsiveMaxWidth.List
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(verticalGap)
                ) {
                    availableUpdate?.let { updateInfo ->
                        AppUpdateBannerCard(
                            updateInfo = updateInfo,
                            onOpenClick = { onOpenUpdate(updateInfo) },
                            onDismissClick = { onDismissUpdate(updateInfo) }
                        )
                    }

                    if (summary.shouldShowInitialSetupGuide && !isSetupGuideDismissed) {
                        InitialSetupGuideCard(
                            onRegisterTeamClick = { onItemClick(TeamManager) },
                            onRestoreBackupClick = { onItemClick(Settings) },
                            onDismiss = { isSetupGuideDismissed = true }
                        )
                    }

                    if (showAutoBackupPrompt && !summary.shouldShowInitialSetupGuide && !isAutoBackupPromptLater) {
                        AutoBackupPromptCard(
                            onSetupClick = { onItemClick(Settings) },
                            onLaterClick = { isAutoBackupPromptLater = true },
                            onNeverClick = onDismissAutoBackupPrompt
                        )
                    }

                    if (isExpandedWidth) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.lg),
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(
                                modifier = Modifier.weight(0.52f),
                                verticalArrangement = Arrangement.spacedBy(verticalGap)
                            ) {
                                gameSection()
                            }
                            Column(
                                modifier = Modifier.weight(0.48f),
                                verticalArrangement = Arrangement.spacedBy(verticalGap)
                            ) {
                                prepAndTeamSection()
                            }
                        }
                    } else {
                        gameSection()
                        prepAndTeamSection()
                    }
                }
            }
        }
    }
}

@Composable
private fun AppUpdateBannerCard(
    updateInfo: AppUpdateInfo,
    onOpenClick: () -> Unit,
    onDismissClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = AppSpacing.md, top = AppSpacing.sm, bottom = AppSpacing.sm, end = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "新しいバージョン v${updateInfo.latestVersion} が公開されています",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (updateInfo.summary.isNotBlank()) {
                    Text(
                        text = updateInfo.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            TextButton(
                onClick = onOpenClick,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "開く",
                    fontWeight = FontWeight.SemiBold
                )
            }
            IconButton(
                onClick = onDismissClick,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "アップデート通知を閉じる",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun InitialSetupGuideCard(
    onRegisterTeamClick: () -> Unit,
    onRestoreBackupClick: () -> Unit,
    onDismiss: () -> Unit
) {
    FlatSectionCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Groups,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "はじめに",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "ガイドを閉じる",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Text(
                text = "まずは自チーム名と選手を登録すると、スコア記録・出欠・スタメン検討がすぐ使えます。他端末からデータを引き継ぐ場合はバックアップ復元をご利用ください。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Button(
                    onClick = onRegisterTeamClick,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Groups,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                    Text("自チーム・選手を登録する")
                }
                OutlinedButton(
                    onClick = onRestoreBackupClick,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                    Text("アプリ設定からバックアップ復元")
                }
            }
        }
    }
}

@Composable
private fun PrimaryFeatureCard(
    title: String,
    metricText: String,
    statusTag: String?,
    icon: ImageVector,
    contentPadding: androidx.compose.ui.unit.Dp = AppSpacing.lg,
    spacious: Boolean = false,
    onClick: () -> Unit
) {
    val refined = LocalRefinedUi.current
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (refined) Modifier.heightIn(min = if (spacious) 78.dp else 48.dp) else Modifier),
        shape = RoundedCornerShape(if (refined) 16.dp else 12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primary
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        if (refined) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.lg, vertical = contentPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (spacious) 14.dp else AppSpacing.md)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(if (spacious) 28.dp else 24.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(if (spacious) 4.dp else 2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        Text(
                            text = title,
                            style = if (spacious) {
                                MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp)
                            } else {
                                MaterialTheme.typography.titleMedium
                            },
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (statusTag != null && spacious) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.42f)
                                )
                            ) {
                                Text(
                                    text = statusTag,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(
                                        horizontal = AppSpacing.sm,
                                        vertical = 3.dp
                                    )
                                )
                            }
                        }
                    }
                    Text(
                        text = metricText,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (statusTag != null && !spacious) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.4f)
                        )
                    ) {
                        Text(
                            text = statusTag,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(
                                horizontal = AppSpacing.sm,
                                vertical = 2.dp
                            )
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(if (spacious) 22.dp else 20.dp)
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                    if (statusTag != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.4f)
                            )
                        ) {
                            Text(
                                text = statusTag,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(
                                    horizontal = AppSpacing.sm,
                                    vertical = AppSpacing.xs
                                )
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Text(
                            text = metricText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RefinedTeamStatsCard(
    periodLabel: String,
    recordText: String,
    avgText: String,
    eraText: String,
    contentPadding: androidx.compose.ui.unit.Dp,
    spacious: Boolean = false,
    onClick: () -> Unit
) {
    val dividerHeight = if (spacious) 34.dp else 26.dp
    val numericBaseSize = if (spacious) 22.sp else 17.sp
    val recordBaseSize = if (spacious) 19.sp else 15.sp
    FlatSectionCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg, vertical = contentPadding),
            verticalArrangement = Arrangement.spacedBy(if (spacious) 10.dp else AppSpacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Outlined.BarChart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(if (spacious) 18.dp else 16.dp)
                )
                Text(
                    text = "チーム・個人成績",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                NeutralTag(text = periodLabel, accent = true)
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (spacious) 2.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatCell(
                    label = "戦績",
                    value = recordText,
                    baseFontSize = recordBaseSize,
                    minFontSize = 11.sp,
                    emphasizeDigits = true,
                    modifier = Modifier.weight(1.25f)
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(dividerHeight)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
                StatCell(
                    label = "打率",
                    value = avgText,
                    baseFontSize = numericBaseSize,
                    minFontSize = 13.sp,
                    modifier = Modifier.weight(0.88f)
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(dividerHeight)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
                StatCell(
                    label = "防御率",
                    value = eraText,
                    baseFontSize = numericBaseSize,
                    minFontSize = 13.sp,
                    modifier = Modifier.weight(0.88f)
                )
            }
        }
    }
}

@Composable
private fun StatCell(
    label: String,
    value: String,
    baseFontSize: TextUnit = 15.sp,
    minFontSize: TextUnit = 11.sp,
    emphasizeDigits: Boolean = false,
    modifier: Modifier = Modifier
) {
    var fontSize by remember(value, baseFontSize) { mutableStateOf(baseFontSize) }
    val displayText = remember(value, fontSize, emphasizeDigits) {
        if (!emphasizeDigits) {
            null
        } else {
            val unitSize = (fontSize.value * 0.62f).coerceAtLeast(9f).sp
            buildAnnotatedString {
                value.forEach { ch ->
                    if (ch.isDigit() || ch == '.') {
                        append(ch)
                    } else {
                        withStyle(
                            SpanStyle(
                                fontSize = unitSize,
                                fontWeight = FontWeight.SemiBold
                            )
                        ) {
                            append(ch)
                        }
                    }
                }
            }
        }
    }
    Column(
        modifier = modifier.padding(horizontal = AppSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
        val valueStyle = MaterialTheme.typography.titleLarge.copy(
            fontSize = fontSize,
            lineHeight = (fontSize.value * 1.15f).sp,
            fontFeatureSettings = "tnum"
        )
        if (displayText != null) {
            Text(
                text = displayText,
                style = valueStyle,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { result ->
                    if (result.hasVisualOverflow && fontSize.value > minFontSize.value) {
                        fontSize = (fontSize.value - 1f).coerceAtLeast(minFontSize.value).sp
                    }
                }
            )
        } else {
            Text(
                text = value,
                style = valueStyle,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { result ->
                    if (result.hasVisualOverflow && fontSize.value > minFontSize.value) {
                        fontSize = (fontSize.value - 1f).coerceAtLeast(minFontSize.value).sp
                    }
                }
            )
        }
    }
}

@Composable
private fun RefinedPrepGridCard(
    summary: HomeSummary,
    contentPadding: androidx.compose.ui.unit.Dp,
    spacious: Boolean = false,
    stackVertical: Boolean,
    onItemClick: (NavKey) -> Unit
) {
    val items = listOf(
        Triple(
            "出欠管理",
            summary.latestAttendanceDate?.let { "最新 $it" } ?: "練習・試合の出欠",
            Icons.AutoMirrored.Outlined.FactCheck to (AttendanceList as NavKey)
        ),
        Triple(
            "練習メニュー",
            summary.latestPracticeDate?.let { "最新 $it" } ?: "タイムテーブル作成",
            Icons.Outlined.CalendarToday to (PracticePlanList as NavKey)
        ),
        Triple(
            "スタメン検討",
            "打順・守備プラン",
            Icons.AutoMirrored.Outlined.Assignment to (LineupPlanList as NavKey)
        ),
        Triple(
            "配車設定",
            summary.latestDispatchDate?.let { "最新 $it" } ?: "車両・配車表共有",
            Icons.Outlined.DirectionsCar to (DispatchPlanList as NavKey)
        ),
        Triple(
            "練習ドリルノート",
            if (summary.drillNoteCount > 0) "登録済み ${summary.drillNoteCount}件" else "メモ・動画ストック",
            Icons.AutoMirrored.Outlined.MenuBook to (DrillNoteList as NavKey)
        ),
        Triple(
            "野球ルール図解",
            "ルール・連係・審判",
            Icons.Outlined.SportsBaseball to (RuleGuide as NavKey)
        )
    )
    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        if (stackVertical) {
            items.forEachIndexed { idx, (title, sub, pair) ->
                RefinedPrepCell(
                    title = title,
                    subMetric = sub,
                    icon = pair.first,
                    verticalPadding = contentPadding,
                    spacious = spacious,
                    onClick = { onItemClick(pair.second) },
                    modifier = Modifier.fillMaxWidth()
                )
                if (idx < items.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        } else {
            val rows = items.chunked(2)
            rows.forEachIndexed { rowIdx, rowItems ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rowItems.forEachIndexed { colIdx, (title, sub, pair) ->
                        RefinedPrepCell(
                            title = title,
                            subMetric = sub,
                            icon = pair.first,
                            verticalPadding = contentPadding,
                            spacious = spacious,
                            onClick = { onItemClick(pair.second) },
                            modifier = Modifier.weight(1f)
                        )
                        if (colIdx == 0) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.outlineVariant)
                            )
                        }
                    }
                }
                if (rowIdx < rows.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

@Composable
private fun RefinedPrepCell(
    title: String,
    subMetric: String,
    icon: ImageVector,
    verticalPadding: androidx.compose.ui.unit.Dp,
    spacious: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .heightIn(min = if (spacious) 66.dp else 48.dp)
            .clickable(onClick = onClick)
            .padding(
                horizontal = if (spacious) 14.dp else AppSpacing.md,
                vertical = verticalPadding
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (spacious) 10.dp else AppSpacing.sm)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(if (spacious) 20.dp else 16.dp)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(if (spacious) 2.dp else 1.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (spacious) FontWeight.SemiBold else FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subMetric,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SecondaryActionCard(
    title: String,
    subtitle: String,
    statusTag: String?,
    icon: ImageVector,
    highlightSubtitle: Boolean = false,
    contentPadding: androidx.compose.ui.unit.Dp = AppSpacing.lg,
    spaciousIcon: Boolean = false,
    onClick: () -> Unit
) {
    val refined = LocalRefinedUi.current
    FlatSectionCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (refined) Modifier.heightIn(min = if (spaciousIcon) 62.dp else 48.dp) else Modifier)
                .padding(horizontal = AppSpacing.lg, vertical = contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(if (refined && !spaciousIcon) 18.dp else 22.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(if (refined) 1.dp else 2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    Text(
                        text = title,
                        style = if (highlightSubtitle) {
                            MaterialTheme.typography.labelLarge
                        } else {
                            MaterialTheme.typography.titleMedium
                        },
                        fontWeight = FontWeight.Medium,
                        color = if (highlightSubtitle) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = if (refined) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (statusTag != null) {
                        NeutralTag(text = statusTag, accent = true)
                    }
                }
                val baseSubtitleStyle = if (highlightSubtitle) {
                    MaterialTheme.typography.titleMedium
                } else {
                    MaterialTheme.typography.bodySmall
                }
                Text(
                    text = subtitle,
                    style = if (refined) {
                        baseSubtitleStyle.copy(fontFeatureSettings = "tnum")
                    } else {
                        baseSubtitleStyle
                    },
                    fontWeight = if (highlightSubtitle) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (highlightSubtitle) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = if (refined) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(if (refined) 18.dp else 20.dp)
            )
        }
    }
}

@Composable
private fun CompactToolCard(
    title: String,
    subMetric: String,
    icon: ImageVector,
    contentPadding: androidx.compose.ui.unit.Dp = AppSpacing.md,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FlatSectionCard(
        onClick = onClick,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subMetric,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private val PreviewSampleSummary = HomeSummary(
    teamName = "グリーンズ少年野球団",
    playerCount = 14,
    coachCount = 3,
    totalGames = 12,
    activeGameCount = 1,
    latestGameDate = "2026-11-28",
    umpireInProgressLabel = "3回表 進行中",
    statsPeriodLabel = "今年度",
    statsRecordText = "15勝14敗2分",
    statsAvgText = ".255",
    statsEraText = "8.26",
    practicePlanCount = 8,
    latestPracticeDate = "2026-12-06",
    lineupPlanCount = 4,
    drillNoteCount = 15
)

@Preview(showBackground = true)
@Composable
private fun HomeScreenLightPreview() {
    BaseballScoreSheetTheme(darkTheme = false) {
        HomeScreenContent(summary = PreviewSampleSummary, onItemClick = {})
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenDarkPreview() {
    BaseballScoreSheetTheme(darkTheme = true) {
        HomeScreenContent(summary = PreviewSampleSummary, onItemClick = {})
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenFirstLaunchPreview() {
    BaseballScoreSheetTheme(darkTheme = false) {
        HomeScreenContent(summary = HomeSummary(), onItemClick = {})
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun HomeScreenRefinedStandardPreview() {
    BaseballScoreSheetTheme(darkTheme = true, useRefinedUi = true) {
        HomeScreenContent(summary = PreviewSampleSummary, onItemClick = {})
    }
}

@Preview(showBackground = true, widthDp = 360, fontScale = 1.15f)
@Composable
private fun HomeScreenRefinedCompactPreview() {
    BaseballScoreSheetTheme(darkTheme = false, useRefinedUi = true) {
        HomeScreenContent(summary = PreviewSampleSummary, onItemClick = {})
    }
}
