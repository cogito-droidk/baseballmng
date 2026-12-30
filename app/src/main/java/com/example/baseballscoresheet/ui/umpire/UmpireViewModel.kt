package com.example.baseballscoresheet.ui.umpire

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.example.baseballscoresheet.data.GameQuickMemo
import com.example.baseballscoresheet.data.TournamentRuleConfig
import com.example.baseballscoresheet.data.UmpireGameHistory
import com.example.baseballscoresheet.data.UmpireSavedState
import com.example.baseballscoresheet.data.PitcherStateSerializable
import com.example.baseballscoresheet.data.SnapshotSerializable

data class PitcherState(
    val uniformNumber: String = "",
    val pitchCount: Int = 0
)

class UmpireViewModel : ViewModel() {
    data class Snapshot(
        val strikes: Int,
        val balls: Int,
        val outs: Int,
        val batterNumber: Int,
        val isTopInning: Boolean,
        val isHomeBattingFirst: Boolean,
        val visitorPitchers: List<PitcherState>,
        val visitorCurrentPitcherIndex: Int,
        val homePitchers: List<PitcherState>,
        val homeCurrentPitcherIndex: Int,
        val visitorInningScores: List<Int>,
        val homeInningScores: List<Int>,
        val inning: Int,
        val isVibrationEnabled: Boolean,
        val changeRuleText: String,
        val maxInningReached: Int,
        val maxIsTopReached: Boolean,
        val quickMemos: List<GameQuickMemo>? = null
    )

    var strikes by mutableStateOf(0)
    var balls by mutableStateOf(0)
    var outs by mutableStateOf(0)

    private var _batterNumber = mutableStateOf(1)
    /** 現在の半イニング（表または裏）における打者人数（1始まり、攻守交代で1にリセット） */
    var batterNumber: Int
        get() = _batterNumber.value
        set(value) {
            _batterNumber.value = value.coerceAtLeast(1)
        }
    
    private var _isTopInning = mutableStateOf(true)
    var isTopInning: Boolean
        get() = _isTopInning.value
        set(value) {
            _isTopInning.value = value
            updateMaxReached()
        }

    var isHomeBattingFirst by mutableStateOf(false)

    private var _inning = mutableStateOf(1)
    var inning: Int
        get() = _inning.value
        set(value) {
            _inning.value = value
            updateMaxReached()
        }

    var maxInningReached by mutableStateOf(1)
    var maxIsTopReached by mutableStateOf(true)

    fun updateMaxReached() {
        if (inning > maxInningReached) {
            maxInningReached = inning
            maxIsTopReached = isTopInning
        } else if (inning == maxInningReached) {
            if (maxIsTopReached && !isTopInning) {
                maxIsTopReached = false
            }
        }
    }

    var visitorPitchers by mutableStateOf(listOf(PitcherState()))
    var visitorCurrentPitcherIndex by mutableStateOf(0)

    var homePitchers by mutableStateOf(listOf(PitcherState()))
    var homeCurrentPitcherIndex by mutableStateOf(0)

    // イニング毎の得点 (初期値は15イニング分を0で初期化。手動のイニング追加等で超える場合は自動拡張可能にする)
    var visitorInningScores by mutableStateOf(List(15) { 0 })
    var homeInningScores by mutableStateOf(List(15) { 0 })

    val visitorScore: Int
        get() = visitorInningScores.sum()

    val homeScore: Int
        get() = homeInningScores.sum()

    // 設定項目
    var isMuted by mutableStateOf(true)
    var isVibrationEnabled by mutableStateOf(true)
    var pitchLimit1 by mutableStateOf(TournamentRuleConfig.DEFAULT_PITCH_LIMIT_WARNING)
    var pitchLimit2 by mutableStateOf(TournamentRuleConfig.DEFAULT_PITCH_LIMIT_MAX)
    private val notifiedLimit1Keys = mutableSetOf<String>()
    private val notifiedLimit2Keys = mutableSetOf<String>()
    var maxInnings by mutableStateOf(7) // 追加：最大イニング数
    var changeRuleText by mutableStateOf("") // 追加：攻守交代ルール
    var isSimpleScoreMode by mutableStateOf(false) // 簡易スコアモード（得点・イニング・タイマーに集中）
    var hasCheckedRestoreSaved by mutableStateOf(false)
    var defaultMutedApplied by mutableStateOf(false)
    var selectedTournamentRuleName by mutableStateOf<String?>(null)
    var lastAnnouncedInning by mutableStateOf(0)
    var registeredHistoryIds by mutableStateOf<Set<Long>>(emptySet())

    // チーム名（自チームは登録済みの自チーム名を既定とし、任意に編集可能）
    var defaultHomeTeamName by mutableStateOf("")
    var defaultHomeTeamAbbr by mutableStateOf("")
    var homeTeamName by mutableStateOf("")
    var visitorTeamName by mutableStateOf("")

    fun applyDefaultHomeTeam(name: String, abbreviation: String) {
        defaultHomeTeamName = name
        defaultHomeTeamAbbr = abbreviation
        if (homeTeamName.isBlank() && name.isNotBlank()) {
            homeTeamName = name
        }
    }

    fun effectiveHomeTeamName(): String = homeTeamName.ifBlank { defaultHomeTeamName.ifBlank { "自チーム" } }
    fun effectiveVisitorTeamName(): String = visitorTeamName.ifBlank { "相手チーム" }

    fun effectiveHomeShortLabel(): String {
        val current = homeTeamName.trim()
        return when {
            current.isBlank() -> "自"
            current == defaultHomeTeamName && defaultHomeTeamAbbr.isNotBlank() -> defaultHomeTeamAbbr.take(3)
            else -> current.take(3)
        }
    }

    fun effectiveVisitorShortLabel(): String {
        val current = visitorTeamName.trim()
        return if (current.isBlank()) "相" else current.take(3)
    }

    val isVisitorBatting: Boolean
        get() = if (isTopInning) !isHomeBattingFirst else isHomeBattingFirst

    val isVisitorPitching: Boolean
        get() = !isVisitorBatting

    val isHomePitching: Boolean
        get() = !isVisitorPitching

    val currentVisitorPitcher: PitcherState
        get() = visitorPitchers.getOrNull(visitorCurrentPitcherIndex) ?: PitcherState()

    val currentHomePitcher: PitcherState
        get() = homePitchers.getOrNull(homeCurrentPitcherIndex) ?: PitcherState()

    var visitorPitchCount: Int
        get() = currentVisitorPitcher.pitchCount
        set(value) {
            val current = visitorPitchers.toMutableList()
            val index = visitorCurrentPitcherIndex
            if (index in current.indices) {
                current[index] = current[index].copy(pitchCount = value)
                visitorPitchers = current
            }
        }

    var homePitchCount: Int
        get() = currentHomePitcher.pitchCount
        set(value) {
            val current = homePitchers.toMutableList()
            val index = homeCurrentPitcherIndex
            if (index in current.indices) {
                current[index] = current[index].copy(pitchCount = value)
                homePitchers = current
            }
        }

    fun incrementPitchCount(): Int? {
        val pitcherKey: String
        val newCount = if (isHomePitching) {
            pitcherKey = "H:$homeCurrentPitcherIndex"
            homePitchCount++
            homePitchCount
        } else {
            pitcherKey = "V:$visitorCurrentPitcherIndex"
            visitorPitchCount++
            visitorPitchCount
        }
        return when {
            pitchLimit2 > 0 && newCount >= pitchLimit2 && notifiedLimit2Keys.add(pitcherKey) -> {
                notifiedLimit1Keys.add(pitcherKey)
                newCount
            }
            pitchLimit1 > 0 && newCount >= pitchLimit1 && notifiedLimit1Keys.add(pitcherKey) -> newCount
            else -> null
        }
    }

    fun handleOut(incrementPitch: Boolean = true): Int? {
        saveHistory()
        val warningLimit = if (incrementPitch) incrementPitchCount() else null
        if (outs < 2) {
            outs++
            if (incrementPitch) {
                batterNumber++
                strikes = 0
                balls = 0
            }
        } else {
            outs = 0
            strikes = 0
            balls = 0
            batterNumber = 1
            if (isTopInning) {
                isTopInning = false
            } else {
                isTopInning = true
                inning++
            }
        }
        return warningLimit
    }

    fun handleNextBatter(): Int? {
        saveHistory()
        val warningLimit = incrementPitchCount()
        strikes = 0
        balls = 0
        batterNumber++
        return warningLimit
    }

    /** 現在イニング（表／裏の攻撃中チーム）の得点を返す */
    fun currentHalfInningScore(): Int {
        val idx = (inning - 1).coerceAtLeast(0)
        return if (isVisitorBatting) {
            visitorInningScores.getOrNull(idx) ?: 0
        } else {
            homeInningScores.getOrNull(idx) ?: 0
        }
    }

    /** 現在イニング（表／裏の攻撃中チーム）の得点を増減する（0未満にはならない） */
    fun adjustCurrentInningScore(delta: Int) {
        if (delta == 0) return
        val idx = (inning - 1).coerceAtLeast(0)
        val currentList = if (isVisitorBatting) visitorInningScores else homeInningScores
        val currentVal = currentList.getOrNull(idx) ?: 0
        val newVal = (currentVal + delta).coerceAtLeast(0)
        if (newVal == currentVal) return

        saveHistory()
        val updated = currentList.toMutableList()
        while (updated.size <= idx) {
            updated.add(0)
        }
        updated[idx] = newVal
        if (isVisitorBatting) {
            visitorInningScores = updated
        } else {
            homeInningScores = updated
        }
    }

    /** 表→裏→次イニング表へ進める（簡易スコアモード・チェンジ時のイニング進行用） */
    fun advanceHalfInning() {
        saveHistory()
        outs = 0
        strikes = 0
        balls = 0
        batterNumber = 1
        if (isTopInning) {
            isTopInning = false
        } else {
            isTopInning = true
            inning++
        }
    }
    
    var startTimeHour by mutableStateOf<Int?>(null)
    var startTimeMinute by mutableStateOf<Int?>(null)
    var durationMinutes by mutableStateOf(90)
    var isLocked by mutableStateOf(false)

    var announced10Min by mutableStateOf(false)
    var announced5Min by mutableStateOf(false)
    var announcedEnd by mutableStateOf(false)

    // 試合中のクイック振り返りメモ
    var quickMemos by mutableStateOf<List<GameQuickMemo>>(emptyList())

    fun addQuickMemo(
        tag: String,
        playerId: Long? = null,
        playerName: String = "",
        note: String = "",
        inningOverride: Int = inning,
        isTopOverride: Boolean = isTopInning,
        nowMillis: Long = System.currentTimeMillis()
    ): GameQuickMemo {
        val nextId = nowMillis.coerceAtLeast((quickMemos.maxOfOrNull { it.id } ?: 0L) + 1L)
        val memo = GameQuickMemo(
            id = nextId,
            inning = inningOverride.coerceAtLeast(1),
            isTopInning = isTopOverride,
            tag = tag.trim().ifEmpty { "その他" },
            playerId = playerId,
            playerName = playerName.trim(),
            note = note.trim(),
            createdAt = nowMillis
        )
        quickMemos = quickMemos + memo
        return memo
    }

    fun updateQuickMemo(updated: GameQuickMemo) {
        quickMemos = quickMemos.map {
            if (it.id == updated.id) {
                updated.copy(
                    tag = updated.tag.trim().ifEmpty { "その他" },
                    playerName = updated.playerName.trim(),
                    note = updated.note.trim()
                )
            } else {
                it
            }
        }
    }

    fun deleteQuickMemo(memoId: Long) {
        quickMemos = quickMemos.filterNot { it.id == memoId }
    }

    private val history = mutableListOf<Snapshot>()

    private fun takeSnapshot(includeQuickMemos: Boolean = false): Snapshot {
        return Snapshot(
            strikes = strikes,
            balls = balls,
            outs = outs,
            batterNumber = batterNumber,
            isTopInning = isTopInning,
            isHomeBattingFirst = isHomeBattingFirst,
            visitorPitchers = visitorPitchers.toList(),
            visitorCurrentPitcherIndex = visitorCurrentPitcherIndex,
            homePitchers = homePitchers.toList(),
            homeCurrentPitcherIndex = homeCurrentPitcherIndex,
            visitorInningScores = visitorInningScores.toList(),
            homeInningScores = homeInningScores.toList(),
            inning = inning,
            isVibrationEnabled = isVibrationEnabled,
            changeRuleText = changeRuleText,
            maxInningReached = maxInningReached,
            maxIsTopReached = maxIsTopReached,
            quickMemos = if (includeQuickMemos) quickMemos.toList() else null
        )
    }

    fun saveHistory(includeQuickMemos: Boolean = false) {
        history.add(takeSnapshot(includeQuickMemos))
        if (history.size > 100) {
            history.removeAt(0)
        }
    }

    fun undo() {
        if (history.isNotEmpty()) {
            val last = history.removeAt(history.lastIndex)
            strikes = last.strikes
            balls = last.balls
            outs = last.outs
            batterNumber = last.batterNumber
            isTopInning = last.isTopInning
            isHomeBattingFirst = last.isHomeBattingFirst
            visitorPitchers = last.visitorPitchers
            visitorCurrentPitcherIndex = last.visitorCurrentPitcherIndex
            homePitchers = last.homePitchers
            homeCurrentPitcherIndex = last.homeCurrentPitcherIndex
            visitorInningScores = last.visitorInningScores
            homeInningScores = last.homeInningScores
            inning = last.inning
            isVibrationEnabled = last.isVibrationEnabled
            changeRuleText = last.changeRuleText
            maxInningReached = last.maxInningReached
            maxIsTopReached = last.maxIsTopReached
            last.quickMemos?.let { quickMemos = it }
        }
    }

    fun updateVisitorPitcherUniformNumber(index: Int, number: String) {
        val current = visitorPitchers.toMutableList()
        if (index in current.indices) {
            current[index] = current[index].copy(uniformNumber = number)
            visitorPitchers = current
        }
    }

    fun updateHomePitcherUniformNumber(index: Int, number: String) {
        val current = homePitchers.toMutableList()
        if (index in current.indices) {
            current[index] = current[index].copy(uniformNumber = number)
            homePitchers = current
        }
    }

    fun selectPrevVisitorPitcher() {
        if (visitorCurrentPitcherIndex > 0) {
            saveHistory()
            visitorCurrentPitcherIndex--
        }
    }

    fun selectNextVisitorPitcher() {
        saveHistory()
        val current = visitorPitchers.toMutableList()
        if (visitorCurrentPitcherIndex == current.size - 1) {
            current.add(PitcherState())
            visitorPitchers = current
        }
        visitorCurrentPitcherIndex++
    }

    fun selectPrevHomePitcher() {
        if (homeCurrentPitcherIndex > 0) {
            saveHistory()
            homeCurrentPitcherIndex--
        }
    }

    fun selectNextHomePitcher() {
        saveHistory()
        val current = homePitchers.toMutableList()
        if (homeCurrentPitcherIndex == current.size - 1) {
            current.add(PitcherState())
            homePitchers = current
        }
        homeCurrentPitcherIndex++
    }

    fun resetAll() {
        saveHistory(includeQuickMemos = true)
        strikes = 0
        balls = 0
        outs = 0
        batterNumber = 1
        
        isTopInning = true
        isHomeBattingFirst = false
        
        visitorPitchers = listOf(PitcherState())
        visitorCurrentPitcherIndex = 0
        homePitchers = listOf(PitcherState())
        homeCurrentPitcherIndex = 0
        
        visitorInningScores = List(15) { 0 }
        homeInningScores = List(15) { 0 }
        inning = 1
        maxInningReached = 1
        maxIsTopReached = true
        
        startTimeHour = null
        startTimeMinute = null
        durationMinutes = 90
        isLocked = false
        maxInnings = 7
        changeRuleText = ""
        homeTeamName = defaultHomeTeamName
        visitorTeamName = ""
        isVibrationEnabled = true
        
        announced10Min = false
        announced5Min = false
        announcedEnd = false
        lastAnnouncedInning = 0
        notifiedLimit1Keys.clear()
        notifiedLimit2Keys.clear()
        visitorPitchers.forEachIndexed { idx, p ->
            if (pitchLimit1 > 0 && p.pitchCount >= pitchLimit1) notifiedLimit1Keys.add("V:$idx")
            if (pitchLimit2 > 0 && p.pitchCount >= pitchLimit2) notifiedLimit2Keys.add("V:$idx")
        }
        homePitchers.forEachIndexed { idx, p ->
            if (pitchLimit1 > 0 && p.pitchCount >= pitchLimit1) notifiedLimit1Keys.add("H:$idx")
            if (pitchLimit2 > 0 && p.pitchCount >= pitchLimit2) notifiedLimit2Keys.add("H:$idx")
        }
        quickMemos = emptyList()
    }

    fun restoreState(state: UmpireSavedState) {
        strikes = state.strikes.coerceIn(0, 2)
        balls = state.balls.coerceIn(0, 3)
        outs = state.outs.coerceIn(0, 2)
        batterNumber = state.batterNumber.coerceAtLeast(1)
        isTopInning = state.isTopInning
        isHomeBattingFirst = state.isHomeBattingFirst
        
        visitorPitchers = state.visitorPitchers
            .map { PitcherState(it.uniformNumber, it.pitchCount.coerceAtLeast(0)) }
            .ifEmpty { listOf(PitcherState()) }
        visitorCurrentPitcherIndex = state.visitorCurrentPitcherIndex.coerceIn(0, visitorPitchers.lastIndex)

        homePitchers = state.homePitchers
            .map { PitcherState(it.uniformNumber, it.pitchCount.coerceAtLeast(0)) }
            .ifEmpty { listOf(PitcherState()) }
        homeCurrentPitcherIndex = state.homeCurrentPitcherIndex.coerceIn(0, homePitchers.lastIndex)
        
        visitorInningScores = state.visitorInningScores.map { it.coerceAtLeast(0) }.ifEmpty { List(15) { 0 } }
        homeInningScores = state.homeInningScores.map { it.coerceAtLeast(0) }.ifEmpty { List(15) { 0 } }
        inning = state.inning.coerceAtLeast(1)
        maxInningReached = state.maxInningReached.coerceAtLeast(1)
        maxIsTopReached = state.maxIsTopReached
        isVibrationEnabled = state.isVibrationEnabled
        changeRuleText = state.changeRuleText
        
        isMuted = state.isMuted
        pitchLimit1 = state.pitchLimit1.coerceIn(0, TournamentRuleConfig.MAX_PITCH_LIMIT)
        pitchLimit2 = state.pitchLimit2.coerceIn(0, TournamentRuleConfig.MAX_PITCH_LIMIT)
        maxInnings = state.maxInnings.coerceIn(TournamentRuleConfig.MIN_INNINGS, TournamentRuleConfig.MAX_INNINGS)
        durationMinutes = state.durationMinutes.coerceIn(
            TournamentRuleConfig.MIN_DURATION_MINUTES,
            TournamentRuleConfig.MAX_DURATION_MINUTES
        )
        startTimeHour = state.startTimeHour?.coerceIn(0, 23)
        startTimeMinute = state.startTimeMinute?.coerceIn(0, 59)
        announced10Min = false
        announced5Min = false
        announcedEnd = false
        lastAnnouncedInning = 0
        notifiedLimit1Keys.clear()
        notifiedLimit2Keys.clear()
        visitorPitchers.forEachIndexed { idx, p ->
            if (pitchLimit1 > 0 && p.pitchCount >= pitchLimit1) notifiedLimit1Keys.add("V:$idx")
            if (pitchLimit2 > 0 && p.pitchCount >= pitchLimit2) notifiedLimit2Keys.add("V:$idx")
        }
        homePitchers.forEachIndexed { idx, p ->
            if (pitchLimit1 > 0 && p.pitchCount >= pitchLimit1) notifiedLimit1Keys.add("H:$idx")
            if (pitchLimit2 > 0 && p.pitchCount >= pitchLimit2) notifiedLimit2Keys.add("H:$idx")
        }
        isLocked = state.isLocked
        homeTeamName = state.homeTeamName.ifBlank { defaultHomeTeamName }
        visitorTeamName = state.visitorTeamName
        quickMemos = state.quickMemos
        isSimpleScoreMode = state.isSimpleScoreMode
        
        history.clear()
        history.addAll(state.history.map {
            Snapshot(
                strikes = it.strikes,
                balls = it.balls,
                outs = it.outs,
                batterNumber = it.batterNumber,
                isTopInning = it.isTopInning,
                isHomeBattingFirst = it.isHomeBattingFirst,
                visitorPitchers = it.visitorPitchers.map { p -> PitcherState(p.uniformNumber, p.pitchCount) },
                visitorCurrentPitcherIndex = it.visitorCurrentPitcherIndex,
                homePitchers = it.homePitchers.map { p -> PitcherState(p.uniformNumber, p.pitchCount) },
                homeCurrentPitcherIndex = it.homeCurrentPitcherIndex,
                visitorInningScores = it.visitorInningScores,
                homeInningScores = it.homeInningScores,
                inning = it.inning,
                isVibrationEnabled = it.isVibrationEnabled,
                changeRuleText = it.changeRuleText,
                maxInningReached = it.maxInningReached,
                maxIsTopReached = it.maxIsTopReached,
                quickMemos = it.quickMemos
            )
        })
    }

    fun exportSavedState(): UmpireSavedState {
        return UmpireSavedState(
            strikes = strikes,
            balls = balls,
            outs = outs,
            batterNumber = batterNumber,
            isTopInning = isTopInning,
            isHomeBattingFirst = isHomeBattingFirst,
            visitorPitchers = visitorPitchers.map { PitcherStateSerializable(it.uniformNumber, it.pitchCount) },
            visitorCurrentPitcherIndex = visitorCurrentPitcherIndex,
            homePitchers = homePitchers.map { PitcherStateSerializable(it.uniformNumber, it.pitchCount) },
            homeCurrentPitcherIndex = homeCurrentPitcherIndex,
            visitorInningScores = visitorInningScores,
            homeInningScores = homeInningScores,
            inning = inning,
            isVibrationEnabled = isVibrationEnabled,
            changeRuleText = changeRuleText,
            isMuted = isMuted,
            pitchLimit1 = pitchLimit1,
            pitchLimit2 = pitchLimit2,
            maxInnings = maxInnings,
            durationMinutes = durationMinutes,
            startTimeHour = startTimeHour,
            startTimeMinute = startTimeMinute,
            isLocked = isLocked,
            maxInningReached = maxInningReached,
            maxIsTopReached = maxIsTopReached,
            homeTeamName = homeTeamName,
            visitorTeamName = visitorTeamName,
            quickMemos = quickMemos.toList(),
            isSimpleScoreMode = isSimpleScoreMode,
            history = history.map {
                SnapshotSerializable(
                    strikes = it.strikes,
                    balls = it.balls,
                    outs = it.outs,
                    batterNumber = it.batterNumber,
                    isTopInning = it.isTopInning,
                    isHomeBattingFirst = it.isHomeBattingFirst,
                    visitorPitchers = it.visitorPitchers.map { p -> PitcherStateSerializable(p.uniformNumber, p.pitchCount) },
                    visitorCurrentPitcherIndex = it.visitorCurrentPitcherIndex,
                    homePitchers = it.homePitchers.map { p -> PitcherStateSerializable(p.uniformNumber, p.pitchCount) },
                    homeCurrentPitcherIndex = it.homeCurrentPitcherIndex,
                    visitorInningScores = it.visitorInningScores,
                    homeInningScores = it.homeInningScores,
                    inning = it.inning,
                    isVibrationEnabled = it.isVibrationEnabled,
                    changeRuleText = it.changeRuleText,
                    maxInningReached = it.maxInningReached,
                    maxIsTopReached = it.maxIsTopReached,
                    quickMemos = it.quickMemos
                )
            }
        )
    }

    /** 試合が初期状態から進んでいるか判定する */
    fun hasGameProgress(): Boolean {
        val totalVisitorPitch = visitorPitchers.sumOf { it.pitchCount }
        val totalHomePitch = homePitchers.sumOf { it.pitchCount }
        return strikes > 0 ||
            balls > 0 ||
            outs > 0 ||
            inning > 1 ||
            !isTopInning ||
            totalVisitorPitch > 0 ||
            totalHomePitch > 0 ||
            visitorScore > 0 ||
            homeScore > 0 ||
            quickMemos.isNotEmpty()
    }

    /** 現在の試合カウント状態を振り返り用の履歴データとして出力する */
    fun exportGameHistory(
        title: String = "",
        memo: String = "",
        id: Long = System.currentTimeMillis(),
        recordedAt: Long = id
    ): UmpireGameHistory {
        return UmpireGameHistory(
            id = id,
            recordedAt = recordedAt,
            title = title.trim(),
            memo = memo.trim(),
            isMuted = isMuted,
            isHomeBattingFirst = isHomeBattingFirst,
            inning = inning,
            isTopInning = isTopInning,
            maxInningReached = maxInningReached,
            maxIsTopReached = maxIsTopReached,
            maxInnings = maxInnings,
            visitorInningScores = visitorInningScores.toList(),
            homeInningScores = homeInningScores.toList(),
            visitorPitchers = visitorPitchers.map { PitcherStateSerializable(it.uniformNumber, it.pitchCount) },
            homePitchers = homePitchers.map { PitcherStateSerializable(it.uniformNumber, it.pitchCount) },
            startTimeHour = startTimeHour,
            startTimeMinute = startTimeMinute,
            durationMinutes = durationMinutes,
            changeRuleText = changeRuleText,
            homeTeamName = effectiveHomeTeamName(),
            visitorTeamName = effectiveVisitorTeamName(),
            savedState = exportSavedState(),
            quickMemos = quickMemos.toList()
        )
    }
}
