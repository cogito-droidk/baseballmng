package com.example.baseballscoresheet

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.ui.home.HomeScreen
import com.example.baseballscoresheet.ui.team.TeamManagerScreen
import com.example.baseballscoresheet.ui.player.PlayerManagerScreen
import com.example.baseballscoresheet.ui.setup.GameSetupScreen
import com.example.baseballscoresheet.ui.setup.LineupPlanListScreen
import com.example.baseballscoresheet.ui.setup.LineupSimulatorScreen
import com.example.baseballscoresheet.ui.score.FastTranscribeScreen
import com.example.baseballscoresheet.ui.score.ScoreEntryScreen
import com.example.baseballscoresheet.ui.score.ScoreModeScreen
import com.example.baseballscoresheet.ui.score.ScoreTrainingScreen
import com.example.baseballscoresheet.ui.score.PositionEditScreen
import com.example.baseballscoresheet.ui.detail.GameDetailScreen
import com.example.baseballscoresheet.ui.umpire.UmpireModeScreen
import com.example.baseballscoresheet.ui.practice.PracticeAnalyticsScreen
import com.example.baseballscoresheet.ui.practice.PracticePlanListScreen
import com.example.baseballscoresheet.ui.practice.PracticePlanEditScreen
import com.example.baseballscoresheet.ui.attendance.AttendanceListScreen
import com.example.baseballscoresheet.ui.attendance.AttendanceEditScreen
import com.example.baseballscoresheet.ui.dispatch.DispatchPlanListScreen
import com.example.baseballscoresheet.ui.dispatch.DispatchPlanEditScreen
import com.example.baseballscoresheet.ui.dispatch.VehicleManagerScreen
import com.example.baseballscoresheet.ui.drill.DrillNoteListScreen
import com.example.baseballscoresheet.ui.drill.DrillNoteDetailScreen
import com.example.baseballscoresheet.ui.drill.DrillNoteEditScreen
import com.example.baseballscoresheet.ui.rules.BaseballRuleGuideScreen
import com.example.baseballscoresheet.ui.settings.SettingsScreen
import com.example.baseballscoresheet.ui.stats.ManualGameEntryScreen
import com.example.baseballscoresheet.ui.stats.StatsImportScreen
import com.example.baseballscoresheet.ui.stats.TeamStatsScreen
import com.example.baseballscoresheet.ui.practicetools.PracticeToolsHubScreen

import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween

@Composable
fun MainNavigation(repository: DataRepository) {
  val backStack = rememberNavBackStack(Home)
  val handleBack: () -> Unit = {
    if (backStack.size > 1) {
      backStack.removeLastOrNull()
    }
  }

  NavDisplay(
    backStack = backStack,
    onBack = handleBack,
    entryDecorators = listOf(
      rememberSaveableStateHolderNavEntryDecorator(),
      rememberViewModelStoreNavEntryDecorator()
    ),
    transitionSpec = {
      val animDuration = 240
      (slideInHorizontally(
        animationSpec = tween(animDuration, easing = FastOutSlowInEasing),
        initialOffsetX = { it }
      ) + fadeIn(animationSpec = tween(180))) togetherWith (slideOutHorizontally(
        animationSpec = tween(animDuration, easing = FastOutSlowInEasing),
        targetOffsetX = { -it / 4 }
      ) + fadeOut(animationSpec = tween(200)))
    },
    popTransitionSpec = {
      val animDuration = 220
      (slideInHorizontally(
        animationSpec = tween(animDuration, easing = FastOutSlowInEasing),
        initialOffsetX = { -it / 4 }
      ) + fadeIn(animationSpec = tween(180))) togetherWith (slideOutHorizontally(
        animationSpec = tween(animDuration, easing = FastOutSlowInEasing),
        targetOffsetX = { it }
      ) + fadeOut(animationSpec = tween(180)))
    },
    predictivePopTransitionSpec = {
      val animDuration = 220
      (slideInHorizontally(
        animationSpec = tween(animDuration, easing = FastOutSlowInEasing),
        initialOffsetX = { -it / 4 }
      ) + fadeIn(animationSpec = tween(180))) togetherWith (slideOutHorizontally(
        animationSpec = tween(animDuration, easing = FastOutSlowInEasing),
        targetOffsetX = { it }
      ) + fadeOut(animationSpec = tween(180)))
    },
    entryProvider =
      entryProvider {
        fun pushUnique(key: NavKey) {
          if (backStack.lastOrNull() != key) backStack.add(key)
        }
        entry<Home> {
          HomeScreen(
            repository = repository,
            onItemClick = { navKey -> pushUnique(navKey) },
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        entry<ScoreMode> {
          ScoreModeScreen(
            repository = repository,
            onItemClick = { navKey -> pushUnique(navKey) },
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        entry<TeamManager> {
          TeamManagerScreen(
            repository = repository,
            onItemClick = { navKey -> pushUnique(navKey) },
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        entry<PlayerManager> { key ->
          PlayerManagerScreen(
            repository = repository,
            teamId = key.teamId,
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        entry<GameSetup> {
          GameSetupScreen(
            repository = repository,
            onNavigateToSimulator = { planId, teamId ->
              pushUnique(LineupSimulator(planId, teamId))
            },
            onNavigateToPlayerManager = { teamId ->
              pushUnique(PlayerManager(teamId))
            },
            onStartGame = { gameId ->
              if (backStack.lastOrNull() is GameSetup) {
                backStack.removeLastOrNull()
              }
              pushUnique(ScoreEntry(gameId))
            },
            onStartFastTranscribe = { gameId ->
              if (backStack.lastOrNull() is GameSetup) {
                backStack.removeLastOrNull()
              }
              pushUnique(FastTranscribe(gameId))
            },
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        entry<ScoreEntry> { key ->
          ScoreEntryScreen(
            repository = repository,
            gameId = key.gameId,
            onNavigateToPositionEdit = { isTop ->
              pushUnique(PositionEdit(key.gameId, isTop))
            },
            onGameFinished = { gameId ->
              if (backStack.lastOrNull() is ScoreEntry) {
                backStack.removeLastOrNull()
              }
              pushUnique(GameDetail(gameId, fromGameFinished = true))
            },
            onSwitchToFastTranscribe = { switchGameId ->
              if (backStack.lastOrNull() is ScoreEntry) {
                backStack.removeLastOrNull()
              }
              pushUnique(FastTranscribe(switchGameId))
            },
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        entry<FastTranscribe> { key ->
          FastTranscribeScreen(
            repository = repository,
            gameId = key.gameId,
            onSwitchToScoreEntry = { switchGameId ->
              if (backStack.lastOrNull() is FastTranscribe) {
                backStack.removeLastOrNull()
              }
              pushUnique(ScoreEntry(switchGameId))
            },
            onGameFinished = { gameId ->
              if (backStack.lastOrNull() is FastTranscribe) {
                backStack.removeLastOrNull()
              }
              pushUnique(GameDetail(gameId, fromGameFinished = true))
            },
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding()
          )
        }
        entry<GameDetail> { key ->
          GameDetailScreen(
            repository = repository,
            gameId = key.gameId,
            fromGameFinished = key.fromGameFinished,
            onBackToHome = {
              if (key.fromGameFinished) {
                while (backStack.size > 1 && backStack.lastOrNull() != ScoreMode) {
                  backStack.removeLastOrNull()
                }
              } else {
                handleBack()
              }
            },
            onNavigateToHome = {
              while (backStack.size > 1) {
                backStack.removeLastOrNull()
              }
            },
            onResumeScoreEntry = { resumeGameId ->
              if (backStack.lastOrNull() is GameDetail) {
                backStack.removeLastOrNull()
              }
              pushUnique(ScoreEntry(resumeGameId))
            },
            onResumeFastTranscribe = { resumeGameId ->
              if (backStack.lastOrNull() is GameDetail) {
                backStack.removeLastOrNull()
              }
              pushUnique(FastTranscribe(resumeGameId))
            },
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        // スタメンプラン一覧（新規）
        entry<LineupPlanList> {
          LineupPlanListScreen(
            repository = repository,
            onNavigateToSimulator = { planId, teamId ->
              pushUnique(LineupSimulator(planId, teamId))
            },
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        // シミュレータ（planId付き）
        entry<LineupSimulator> { key ->
          LineupSimulatorScreen(
            repository = repository,
            planId = key.planId,
            teamId = key.teamId,
            onItemClick = { navKey -> pushUnique(navKey) },
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        entry<PositionEdit> { key ->
          PositionEditScreen(
            repository = repository,
            gameId = key.gameId,
            isTop = key.isTop,
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        entry<UmpireMode> { key ->
          UmpireModeScreen(
            repository = repository,
            defaultMuted = key.defaultMuted,
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        // 練習計画一覧
        entry<PracticePlanList> {
          PracticePlanListScreen(
            repository = repository,
            onNavigateToView = { planId, teamId ->
              pushUnique(PracticePlanEdit(planId = planId, teamId = teamId, isCopy = false, isReadOnly = true))
            },
            onNavigateToEdit = { planId, teamId, isCopy ->
              pushUnique(PracticePlanEdit(planId, teamId, isCopy))
            },
            onNavigateToAnalytics = {
              pushUnique(PracticeAnalytics)
            },
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        // 練習メニュー分布・振り返り
        entry<PracticeAnalytics> {
          PracticeAnalyticsScreen(
            repository = repository,
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        // 練習計画編集・閲覧
        entry<PracticePlanEdit> { key ->
          PracticePlanEditScreen(
            repository = repository,
            planId = key.planId,
            teamId = key.teamId,
            isCopy = key.isCopy,
            initialReadOnly = key.isReadOnly,
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        // 出欠一覧
        entry<AttendanceList> {
          AttendanceListScreen(
            repository = repository,
            onNavigateToEdit = { recordId, teamId, isCopy ->
              pushUnique(AttendanceEdit(recordId, teamId, isCopy))
            },
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        // 出欠編集
        entry<AttendanceEdit> { key ->
          AttendanceEditScreen(
            repository = repository,
            recordId = key.recordId,
            teamId = key.teamId,
            isCopy = key.isCopy,
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        // 配車計画一覧
        entry<DispatchPlanList> {
          DispatchPlanListScreen(
            repository = repository,
            onNavigateToEdit = { planId, teamId, isCopy ->
              pushUnique(DispatchPlanEdit(planId, teamId, isCopy))
            },
            onNavigateToVehicleManager = {
              pushUnique(VehicleManager)
            },
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        // 配車作成・編集
        entry<DispatchPlanEdit> { key ->
          DispatchPlanEditScreen(
            repository = repository,
            planId = key.planId,
            teamId = key.teamId,
            isCopy = key.isCopy,
            onNavigateToVehicleManager = {
              pushUnique(VehicleManager)
            },
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        // 車両マスタ管理
        entry<VehicleManager> {
          VehicleManagerScreen(
            repository = repository,
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        // 指導・ドリルノート一覧
        entry<DrillNoteList> {
          DrillNoteListScreen(
            repository = repository,
            onItemClick = { navKey -> pushUnique(navKey) },
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        // 指導・ドリルノート詳細
        entry<DrillNoteDetail> { key ->
          DrillNoteDetailScreen(
            noteId = key.noteId,
            repository = repository,
            onItemClick = { navKey -> pushUnique(navKey) },
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        // 指導・ドリルノート編集
        entry<DrillNoteEdit> { key ->
          DrillNoteEditScreen(
            noteId = key.noteId,
            repository = repository,
            onItemClick = { navKey -> pushUnique(navKey) },
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        // アプリ設定
        entry<Settings> {
          SettingsScreen(
            repository = repository,
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        // チーム・個人成績
        entry<TeamStats> {
          TeamStatsScreen(
            repository = repository,
            onNavigateToManualEntry = { pushUnique(ManualGameEntry()) },
            onNavigateToManualEdit = { gameId -> pushUnique(ManualGameEntry(editGameId = gameId)) },
            onNavigateToGameDetail = { gameId -> pushUnique(GameDetail(gameId)) },
            onNavigateToImport = { pushUnique(StatsImport) },
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        // 簡易試合・成績登録 / 再編集
        entry<ManualGameEntry> { key ->
          ManualGameEntryScreen(
            repository = repository,
            editGameId = key.editGameId,
            onSaved = handleBack,
            onNavigateToImport = { pushUnique(StatsImport) },
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        // CSV / TSV 成績インポート
        entry<StatsImport> {
          StatsImportScreen(
            repository = repository,
            onImported = handleBack,
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        // 初心者向け野球ルール図解
        entry<RuleGuide> {
          BaseballRuleGuideScreen(
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        // スコア入力トレーニング（完全サンドボックス）
        entry<ScoreTraining> { key ->
          ScoreTrainingScreen(
            scenarioId = key.scenarioId,
            onNavigateToRuleGuide = { pushUnique(RuleGuide) },
            onSwitchScenario = { nextScenarioId ->
              if (backStack.lastOrNull() is ScoreTraining) {
                backStack.removeLastOrNull()
              }
              pushUnique(ScoreTraining(nextScenarioId))
            },
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
        // 練習ツール（#123 簡易スピードガン・#124 走塁ストップウォッチ・#125 声出しデシベル計）
        entry<PracticeToolsHub> { key ->
          PracticeToolsHubScreen(
            repository = repository,
            initialTab = key.initialTab,
            onBack = handleBack,
            modifier = Modifier.safeDrawingPadding().padding(16.dp)
          )
        }
      },
  )
}

