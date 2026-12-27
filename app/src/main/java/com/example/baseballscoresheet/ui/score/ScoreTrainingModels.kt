package com.example.baseballscoresheet.ui.score

import android.content.Context
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.ui.components.TermHelpTab

/**
 * スコア入力トレーニング（ミニ疑似試合）用の軽量データモデル。
 * 本番の GameDataStore / DataRepository には一切書き込まない。
 */
data class TrainingRunnerState(
    val runner1: String? = null,
    val runner2: String? = null,
    val runner3: String? = null
) {
    val hasRunners: Boolean
        get() = runner1 != null || runner2 != null || runner3 != null

    val runnerCount: Int
        get() = listOfNotNull(runner1, runner2, runner3).size

    /** 例: "000", "100", "101", "111" */
    val statusCode: String
        get() = buildString {
            append(if (runner1 != null) '1' else '0')
            append(if (runner2 != null) '1' else '0')
            append(if (runner3 != null) '1' else '0')
        }

    fun describe(): String {
        val bases = buildList {
            if (runner1 != null) add("1塁")
            if (runner2 != null) add("2塁")
            if (runner3 != null) add("3塁")
        }
        return if (bases.isEmpty()) "走者なし" else "${bases.joinToString("・")}"
    }

    fun toDummyPlayer(base: Int): Player? {
        val name = when (base) {
            1 -> runner1
            2 -> runner2
            3 -> runner3
            else -> null
        } ?: return null
        return Player(
            id = 9_000L + base,
            teamId = 9_000L,
            name = name,
            kana = "",
            defaultUniformNumber = when (base) {
                1 -> 6
                2 -> 4
                else -> 8
            },
            throwBat = "右右",
            isTemporary = true
        )
    }

    companion object {
        fun fromCode(code: String): TrainingRunnerState = TrainingRunnerState(
            runner1 = if (code.getOrNull(0) == '1') "走者1" else null,
            runner2 = if (code.getOrNull(1) == '1') "走者2" else null,
            runner3 = if (code.getOrNull(2) == '1') "走者3" else null
        )
    }
}

data class TrainingGameState(
    val inning: Int = 1,
    val isTop: Boolean = true,
    val outs: Int = 0,
    val balls: Int = 0,
    val strikes: Int = 0,
    val visitorTeamName: String = "イーグルス",
    val homeTeamName: String = "スターズ",
    val visitorScore: Int = 0,
    val homeScore: Int = 0,
    val runners: TrainingRunnerState = TrainingRunnerState(),
    val currentBatter: String = "1番 佐藤",
    val currentPitcher: String = "田中（先発）",
    val pitcherPitchCount: Int = 0,
    val lastSummary: String = "試合開始"
)

enum class TrainingInputKind(val label: String) {
    PITCH("投球・三振"),
    AT_BAT("打撃結果"),
    RUNNER("走塁イベント"),
    SUBSTITUTION("選手交代")
}

enum class TrainingSubstitutionType(val label: String) {
    PITCHER_CHANGE("投手交代"),
    PINCH_HITTER("代打"),
    PINCH_RUNNER("代走")
}

/**
 * ユーザーの操作入力を正規化した判定対象データ。
 */
data class TrainingPlayAttempt(
    val kind: TrainingInputKind,
    val resultDetail: String,
    val outsDelta: Int,
    val runsDelta: Int,
    val runnersAfterCode: String,
    val fielders: List<Int> = emptyList(),
    val substitutionType: TrainingSubstitutionType? = null,
    val displayLabel: String = resultDetail
)

/**
 * 各プレーの正解条件。
 * - 基本は「resultDetail・outsDelta・runsDelta・runnersAfterCode」で判定する。
 * - [requireFielders] が true の重要プレー（併殺・送りバント・挟殺等）のみ守備番号経路も照合する。
 */
data class TrainingExpectedPlay(
    val kind: TrainingInputKind,
    val acceptedDetails: Set<String>,
    val primaryDetail: String,
    val outsDelta: Int,
    val runsDelta: Int,
    val runnersAfterCode: String,
    val expectedFielders: List<Int> = emptyList(),
    val requireFielders: Boolean = false,
    val substitutionType: TrainingSubstitutionType? = null,
    val notation: String,
    val explanation: String,
    val hint: String,
    val helpTab: TermHelpTab = TermHelpTab.BATTING
)

data class TrainingScenarioPlay(
    val playNumber: Int,
    val commentary: String,
    val batterLabel: String,
    val pitcherLabel: String,
    val expected: TrainingExpectedPlay,
    val stateAfter: TrainingGameState
)

data class TrainingScenario(
    val id: String,
    val number: Int,
    val title: String,
    val theme: String,
    val difficultyLabel: String,
    val estimatedMinutes: Int,
    val initialState: TrainingGameState,
    val plays: List<TrainingScenarioPlay>
) {
    val totalPlays: Int get() = plays.size
}

data class TrainingEvalResult(
    val isCorrect: Boolean,
    val diffs: List<String>,
    val userSummary: String,
    val expectedSummary: String,
    val notation: String,
    val explanation: String,
    val hint: String
)

data class TrainingCompletedPlayRecord(
    val playNumber: Int,
    val resultLabel: String,
    val notation: String,
    val explanation: String,
    val revealedByAnswer: Boolean
)

/**
 * 完走済みシナリオIDのみを保存する軽量プリファレンスストア。
 * 本番の GameDataStore / DataRepository には一切依存・書き込みしない。
 */
object ScoreTrainingProgressStore {
    private const val PREFS_NAME = "score_training_progress"
    private const val KEY_COMPLETED_IDS = "completed_scenario_ids"

    fun loadCompletedIds(context: Context): Set<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getStringSet(KEY_COMPLETED_IDS, emptySet())?.toSet() ?: emptySet()
    }

    fun markCompleted(context: Context, scenarioId: String): Set<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val updated = (prefs.getStringSet(KEY_COMPLETED_IDS, emptySet()) ?: emptySet())
            .toMutableSet()
            .apply { add(scenarioId) }
        prefs.edit().putStringSet(KEY_COMPLETED_IDS, updated).apply()
        return updated
    }
}
