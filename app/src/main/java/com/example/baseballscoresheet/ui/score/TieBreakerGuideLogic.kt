package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.data.TournamentTieBreakerDefault

/**
 * タイブレーク開始方式のプリセット（#51）。
 */
enum class TieBreakerPreset(
    val label: String,
    val memoLabel: String,
    val description: String,
    val initialOuts: Int,
    val runnerBases: List<Int>
) {
    NO_OUT_FIRST_SECOND(
        label = "無死一・二塁（標準）",
        memoLabel = "無死一・二塁",
        description = "継続打順で直前の2打者を二塁・一塁へ自動配置します。",
        initialOuts = 0,
        runnerBases = listOf(2, 1)
    ),
    ONE_OUT_BASES_LOADED(
        label = "一死満塁",
        memoLabel = "一死満塁",
        description = "継続打順で直前の3打者を三塁・二塁・一塁へ配置し、1アウトにします。",
        initialOuts = 1,
        runnerBases = listOf(3, 2, 1)
    ),
    CUSTOM_ORDER(
        label = "任意打順開始",
        memoLabel = "タイブレーク(任意打順)",
        description = "大会ルールに合わせて開始打順を選び、その直前の打者を自動配置します。",
        initialOuts = 0,
        runnerBases = listOf(2, 1)
    );

    fun toLegacyMode(): TieBreakerMode = when (this) {
        NO_OUT_FIRST_SECOND, CUSTOM_ORDER -> TieBreakerMode.NO_OUT_FIRST_SECOND
        ONE_OUT_BASES_LOADED -> TieBreakerMode.ONE_OUT_BASES_LOADED
    }
}

/**
 * タイブレーク配置プレビュー用の1走者情報。
 */
data class TieBreakerRunnerPlacement(
    val base: Int,
    val playerId: Long,
    val battingOrder: Int
)

/**
 * タイブレーク開始ガイド・自動走者配置の純粋ロジック（#51）。
 */
object TieBreakerGuideLogic {

    /**
     * 大会マスタ（#50）の既定タイブレーク設定をシートの初期選択方式へ変換する。
     */
    fun defaultPresetForTournament(
        tieBreakerDefault: TournamentTieBreakerDefault
    ): TieBreakerPreset = when (tieBreakerDefault) {
        TournamentTieBreakerDefault.ONE_OUT_BASES_LOADED -> TieBreakerPreset.ONE_OUT_BASES_LOADED
        TournamentTieBreakerDefault.NO_OUT_FIRST_SECOND -> TieBreakerPreset.NO_OUT_FIRST_SECOND
        TournamentTieBreakerDefault.NONE -> TieBreakerPreset.NO_OUT_FIRST_SECOND
    }

    /**
     * 規定イニング裏終了時点で同点となり、延長戦（新イニング表・0死・走者なし）に入った直後に
     * タイブレーク案内シートを自動表示すべきか判定する。
     */
    fun shouldAutoPromptRegulationTie(
        inning: Int,
        isTop: Boolean,
        outs: Int,
        hasAnyRunner: Boolean,
        visitorRuns: Int,
        homeRuns: Int,
        maxInnings: Int,
        alreadyPromptedInnings: Set<Int>,
        pitchRecordsInCurrentHalf: List<PitchRecord>
    ): Boolean {
        if (maxInnings <= 0) return false
        if (inning <= maxInnings) return false
        if (!isTop) return false
        if (outs != 0 || hasAnyRunner) return false
        if (visitorRuns != homeRuns) return false
        if (inning in alreadyPromptedInnings) return false
        // 既にこのハーフイニングにタイブレーク配置や打席進行がある場合は出さない
        val hasProgress = pitchRecordsInCurrentHalf.any { rec ->
            PlayClassification.isTieBreakerRecord(rec) ||
                PlayClassification.isPlateAppearance(rec) ||
                rec.eventType == PitchRecord.EVENT_PITCH
        }
        return !hasProgress
    }

    /**
     * 打順リストと開始打者インデックスから、自動配置する走者一覧をラップアラウンド込みで算出する。
     *
     * @param bases 配置する塁（例: `listOf(2, 1)` または `listOf(3, 2, 1)`）
     * @param startBatterIndex タイブレーク先頭打者の0始まりインデックス
     */
    fun computePlacements(
        activeOrder: List<GameLineup>,
        startBatterIndex: Int,
        bases: List<Int>
    ): List<TieBreakerRunnerPlacement> {
        if (activeOrder.isEmpty()) return emptyList()
        val orderSize = activeOrder.size
        val safeStart = startBatterIndex.coerceIn(0, activeOrder.lastIndex)
        val sortedBases = bases.distinct().filter { it in 1..3 }.sortedDescending()

        return sortedBases.mapIndexedNotNull { idx, base ->
            // 例: bases=[2, 1] -> idx=0(2塁)=直前2番目(offset=2), idx=1(1塁)=直前1番目(offset=1)
            val offset = sortedBases.size - idx
            if (offset > orderSize) return@mapIndexedNotNull null
            val runnerIdx = ((safeStart - offset) % orderSize + orderSize) % orderSize
            val lineup = activeOrder[runnerIdx]
            val orderNum = if (lineup.battingOrder > 0) lineup.battingOrder else (runnerIdx + 1)
            TieBreakerRunnerPlacement(
                base = base,
                playerId = lineup.playerId,
                battingOrder = orderNum
            )
        }
    }

    /**
     * `TieBreakerPreset` と開始打者インデックスから、`RunnerMovement` リストを生成する。
     * すべての自動配置走者に `cause = "TB"` と `isTieBreakerRunner = true` を設定する。
     */
    fun buildRunnerMovements(
        preset: TieBreakerPreset,
        activeOrder: List<GameLineup>,
        currentBatterIndex: Int,
        customStartBatterIndex: Int? = null,
        customBases: List<Int>? = null
    ): List<RunnerMovement> {
        val startIdx = if (preset == TieBreakerPreset.CUSTOM_ORDER && customStartBatterIndex != null) {
            customStartBatterIndex
        } else {
            currentBatterIndex
        }
        val bases = if (preset == TieBreakerPreset.CUSTOM_ORDER && !customBases.isNullOrEmpty()) {
            customBases
        } else {
            preset.runnerBases
        }
        return computePlacements(activeOrder, startIdx, bases).map { placement ->
            RunnerMovement(
                playerId = placement.playerId,
                fromBase = 0,
                toBase = placement.base,
                isOut = false,
                cause = "TB",
                isTieBreakerRunner = true
            )
        }
    }

    /**
     * タイブレーク開始イベント用の [PitchRecord] を構築する。
     */
    fun buildTieBreakerPitchRecord(
        id: Long,
        gameId: Long,
        inning: Int,
        isTop: Boolean,
        batterId: Long,
        pitcherId: Long,
        battingOrderNumber: Int?,
        preset: TieBreakerPreset,
        movements: List<RunnerMovement>,
        initialOuts: Int = preset.initialOuts,
        runnerStatusBefore: String = "000"
    ): PitchRecord {
        val a1 = movements.any { it.toBase == 1 }
        val a2 = movements.any { it.toBase == 2 }
        val a3 = movements.any { it.toBase == 3 }
        val bits = "${if (a1) "1" else "0"}${if (a2) "1" else "0"}${if (a3) "1" else "0"}"
        val memoLabel = if (initialOuts >= 1 && !preset.memoLabel.contains("一死")) {
            "一死・${preset.memoLabel}"
        } else {
            preset.memoLabel
        }
        return PitchRecord(
            id = id,
            gameId = gameId,
            inning = inning,
            isTop = isTop,
            batterId = batterId,
            pitcherId = pitcherId,
            pitchNumberInAtBat = 0,
            pitchResult = "走塁イベント",
            playResultType = "その他",
            playResultDetail = "タイブレーク配置",
            outsBefore = initialOuts.coerceIn(0, 2),
            outsRecorded = 0,
            rbi = 0,
            runsScored = 0,
            runnerStatusBefore = runnerStatusBefore,
            runnerStatusAfter = bits,
            eventType = PitchRecord.EVENT_RUNNER,
            battingOrder = battingOrderNumber,
            runnerMovements = movements,
            isPitchCounted = false,
            isEarnedRun = false,
            memo = memoLabel
        )
    }
}
