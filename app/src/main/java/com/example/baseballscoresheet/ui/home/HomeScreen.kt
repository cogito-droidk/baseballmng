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

private data class HomeScopedRecords(
    val games: List<Game>,
    val practicePlans: List<PracticePlan>,
    val attendanceRecords: List<AttendanceRecord>,
    val dispatchPlans: List<DispatchPlan>
)

private fun scopeRecordsToMyTeam(
    myTeamId: Long?,
    games: List<Game>,
    practicePlans: List<PracticePlan>,
    attendanceRecords: List<AttendanceRecord>,
    dispatchPlans: List<DispatchPlan>
): HomeScopedRecords {
    if (myTeamId == null) {
        return HomeScopedRecords(emptyList(), emptyList(), emptyList(), emptyList())
    }
    return HomeScopedRecords(
        games = games.filter { it.homeTeamId == myTeamId || it.visitorTeamId == myTeamId },
        practicePlans = practicePlans.filter { it.teamId == myTeamId },
        attendanceRecords = attendanceRecords.filter { it.teamId == myTeamId },
        dispatchPlans = dispatchPlans.filter { it.teamId == myTeamId }
    )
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

    val scoped = scopeRecordsToMyTeam(myTeamId, games, practicePlans, attendanceRecords, dispatchPlans)
    val scoreGames = scoped.games.filter { it.isScoreSheetGame }
    val activeScoreGames = scoreGames.filter { !it.isFinished }
    val activeGames = activeScoreGames.size
    val latestActiveGameId = activeScoreGames.maxByOrNull { "${it.date}_${it.id}" }?.id
    val latestGame = scoreGames.maxByOrNull { "${it.date}_${it.id}" }
    val latestPractice = scoped.practicePlans.maxByOrNull { "${it.date}_${it.id}" }
    val latestAttendance = scoped.attendanceRecords.maxByOrNull { "${it.date}_${it.id}" }
    val latestDispatch = scoped.dispatchPlans.maxByOrNull { "${it.date}_${it.id}" }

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
    var showWhatsNewVersion by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val currentVersion = com.example.baseballscoresheet.BuildConfig.VERSION_NAME
        val lastSeen = AppUpdateChecker.getLastSeenVersion(context)
        val notes = AppUpdateChecker.currentReleaseNotes(currentVersion)
        if (AppUpdateChecker.shouldShowWhatsNew(lastSeen, currentVersion, notes.isNotEmpty())) {
            showWhatsNewVersion = currentVersion
        } else if (lastSeen.isBlank()) {
            AppUpdateChecker.markVersionSeen(context, currentVersion)
        }
    }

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

    showWhatsNewVersion?.let { ver ->
        val notes = AppUpdateChecker.currentReleaseNotes(ver)
        if (notes.isNotEmpty()) {
            WhatsNewDialog(
                versionName = ver,
                notes = notes,
                onDismiss = {
                    AppUpdateChecker.markVersionSeen(context, ver)
                    showWhatsNewVersion = null
                }
            )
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
internal fun HomeScreenContent(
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
                    icon = com.example.baseballscoresheet.ui.icons.BsoBoardIcon,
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
                    FlatSectionCard(
                        onClick = { onItemClick(PracticeToolsHub()) },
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
                                imageVector = Icons.Outlined.Timer,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(if (isSpaciousRefined) 20.dp else 18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "練習ツール",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "球速・走塁タイム・声出し計測",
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
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onItemClick(PracticeToolsHub()) }
                                .padding(vertical = cardPadding),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Timer,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "練習ツール",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "球速・走塁タイム・声出し計測",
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
