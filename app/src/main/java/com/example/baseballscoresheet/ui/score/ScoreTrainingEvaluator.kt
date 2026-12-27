package com.example.baseballscoresheet.ui.score

/**
 * スコア入力トレーニングの判定エンジン（純粋関数・Android 非依存）。
 * - 基本は「打席結果種別・アウト数変化・得点変化・最終走者配置」で柔軟に判定する。
 * - 併殺打・送りバント・エラー・挟殺など [TrainingExpectedPlay.requireFielders] が true の
 *   重要プレーのみ守備番号経路も照合する。
 */
object ScoreTrainingEvaluator {

    fun evaluatePlay(
        expected: TrainingExpectedPlay,
        attempt: TrainingPlayAttempt
    ): TrainingEvalResult {
        val diffs = mutableListOf<String>()

        val resultMatched = when {
            expected.kind == TrainingInputKind.SUBSTITUTION ->
                attempt.kind == TrainingInputKind.SUBSTITUTION &&
                    attempt.substitutionType == expected.substitutionType
            else ->
                attempt.resultDetail in expected.acceptedDetails
        }

        if (!resultMatched) {
            diffs.add("結果種別: あなた=${attempt.displayLabel} / 正解=${expected.primaryDetail}")
        }

        if (attempt.outsDelta != expected.outsDelta) {
            diffs.add("アウト変化: あなた=+${attempt.outsDelta} / 正解=+${expected.outsDelta}")
        }

        if (attempt.runsDelta != expected.runsDelta) {
            diffs.add("得点変化: あなた=+${attempt.runsDelta}点 / 正解=+${expected.runsDelta}点")
        }

        if (attempt.runnersAfterCode != expected.runnersAfterCode) {
            val userRunners = TrainingRunnerState.fromCode(attempt.runnersAfterCode).describe()
            val expectedRunners = TrainingRunnerState.fromCode(expected.runnersAfterCode).describe()
            diffs.add("最終走者: あなた=$userRunners / 正解=$expectedRunners")
        }

        if (expected.requireFielders && expected.expectedFielders.isNotEmpty()) {
            if (attempt.fielders != expected.expectedFielders) {
                val userRoute = if (attempt.fielders.isEmpty()) "未入力" else attempt.fielders.joinToString("-")
                val expectedRoute = expected.expectedFielders.joinToString("-")
                diffs.add("守備経路: あなた=$userRoute / 正解=$expectedRoute")
            }
        }

        val userSummary = buildString {
            append(attempt.displayLabel)
            if (attempt.fielders.isNotEmpty()) append("(${attempt.fielders.joinToString("-")})")
            append(" / アウト+${attempt.outsDelta}")
            if (attempt.runsDelta > 0) append(" / 得点+${attempt.runsDelta}")
            append(" / ${TrainingRunnerState.fromCode(attempt.runnersAfterCode).describe()}")
        }

        val expectedSummary = buildString {
            append(expected.primaryDetail)
            if (expected.requireFielders && expected.expectedFielders.isNotEmpty()) {
                append("(${expected.expectedFielders.joinToString("-")})")
            }
            append(" / アウト+${expected.outsDelta}")
            if (expected.runsDelta > 0) append(" / 得点+${expected.runsDelta}")
            append(" / ${TrainingRunnerState.fromCode(expected.runnersAfterCode).describe()}")
        }

        return TrainingEvalResult(
            isCorrect = diffs.isEmpty(),
            diffs = diffs,
            userSummary = userSummary,
            expectedSummary = expectedSummary,
            notation = expected.notation,
            explanation = expected.explanation,
            hint = expected.hint
        )
    }

    /**
     * PlayResultBottomSheet の入力値を判定用データへ変換する。
     */
    fun buildAttemptFromPlayResult(
        input: PlayResultInput,
        currentState: TrainingGameState
    ): TrainingPlayAttempt {
        val runners = currentState.runners
        val hasR1 = runners.runner1 != null
        val hasR2 = runners.runner2 != null
        val hasR3 = runners.runner3 != null

        var outsDelta = if (input.batterDest == 0) 1 else 0
        var runsDelta = if (input.batterDest == 4) 1 else 0
        var afterR1 = input.batterDest == 1
        var afterR2 = input.batterDest == 2
        var afterR3 = input.batterDest == 3

        fun applyRunner(exists: Boolean, fromBase: Int, destOrNull: Int?) {
            if (!exists) return
            val dest = destOrNull ?: fromBase
            when (dest) {
                0 -> outsDelta += 1
                1 -> afterR1 = true
                2 -> afterR2 = true
                3 -> afterR3 = true
                4 -> runsDelta += 1
            }
        }

        applyRunner(hasR1, 1, input.runner1Dest)
        applyRunner(hasR2, 2, input.runner2Dest)
        applyRunner(hasR3, 3, input.runner3Dest)

        val runnersAfterCode = if (currentState.outs + outsDelta >= 3) {
            "000"
        } else {
            buildString {
                append(if (afterR1) '1' else '0')
                append(if (afterR2) '1' else '0')
                append(if (afterR3) '1' else '0')
            }
        }

        val effectiveFielders = if (input.selectedFielders.isNotEmpty()) {
            input.selectedFielders
        } else {
            listOfNotNull(input.errorFielder)
        }

        return TrainingPlayAttempt(
            kind = TrainingInputKind.AT_BAT,
            resultDetail = input.detail,
            outsDelta = outsDelta,
            runsDelta = runsDelta,
            runnersAfterCode = runnersAfterCode,
            fielders = effectiveFielders,
            displayLabel = input.detail
        )
    }

    /**
     * RunnerEventBottomSheet の入力値を判定用データへ変換する。
     */
    fun buildAttemptFromRunnerEvent(
        input: RunnerEventInput,
        currentState: TrainingGameState
    ): TrainingPlayAttempt {
        val runners = currentState.runners
        val hasR1 = runners.runner1 != null
        val hasR2 = runners.runner2 != null
        val hasR3 = runners.runner3 != null

        var outsDelta = 0
        var runsDelta = 0
        var afterR1 = false
        var afterR2 = false
        var afterR3 = false

        fun applyRunner(exists: Boolean, fromBase: Int, destOrNull: Int?) {
            if (!exists) return
            val dest = destOrNull ?: fromBase
            when (dest) {
                0 -> outsDelta += 1
                1 -> afterR1 = true
                2 -> afterR2 = true
                3 -> afterR3 = true
                4 -> runsDelta += 1
            }
        }

        applyRunner(hasR1, 1, input.runner1Dest)
        applyRunner(hasR2, 2, input.runner2Dest)
        applyRunner(hasR3, 3, input.runner3Dest)

        val runnersAfterCode = if (currentState.outs + outsDelta >= 3) {
            "000"
        } else {
            buildString {
                append(if (afterR1) '1' else '0')
                append(if (afterR2) '1' else '0')
                append(if (afterR3) '1' else '0')
            }
        }

        val parsedFielders = parseFielderSequence(input.playSequence)

        return TrainingPlayAttempt(
            kind = TrainingInputKind.RUNNER,
            resultDetail = input.eventName,
            outsDelta = outsDelta,
            runsDelta = runsDelta,
            runnersAfterCode = runnersAfterCode,
            fielders = parsedFielders,
            displayLabel = input.eventName
        )
    }

    /**
     * 三振選択（空振り三振 / 見逃し三振 / スリーバント失敗）を判定用データへ変換する。
     */
    fun buildAttemptFromStrikeout(
        detail: String,
        currentState: TrainingGameState
    ): TrainingPlayAttempt = TrainingPlayAttempt(
        kind = TrainingInputKind.PITCH,
        resultDetail = detail,
        outsDelta = 1,
        runsDelta = 0,
        runnersAfterCode = currentState.runners.statusCode,
        displayLabel = detail
    )

    /**
     * 選手交代を判定用データへ変換する。
     */
    fun buildAttemptFromSubstitution(
        type: TrainingSubstitutionType,
        currentState: TrainingGameState
    ): TrainingPlayAttempt = TrainingPlayAttempt(
        kind = TrainingInputKind.SUBSTITUTION,
        resultDetail = type.label,
        outsDelta = 0,
        runsDelta = 0,
        runnersAfterCode = currentState.runners.statusCode,
        substitutionType = type,
        displayLabel = type.label
    )

    /**
     * "5-2-5" や "6-4-3" 等の送球経路文字列から守備番号リストを抽出する。
     */
    fun parseFielderSequence(raw: String?): List<Int> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split("-", "→", "・", ".", " ", ",")
            .mapNotNull { token -> token.trim().toIntOrNull()?.takeIf { it in 1..9 } }
    }

    /**
     * 正解条件から整合した疑似入力を生成する（テストの通し検証・答えを見て進む処理の単一ソース）。
     */
    fun createIdealAttempt(expected: TrainingExpectedPlay): TrainingPlayAttempt =
        TrainingPlayAttempt(
            kind = expected.kind,
            resultDetail = expected.primaryDetail,
            outsDelta = expected.outsDelta,
            runsDelta = expected.runsDelta,
            runnersAfterCode = expected.runnersAfterCode,
            fielders = if (expected.requireFielders) expected.expectedFielders else expected.expectedFielders,
            substitutionType = expected.substitutionType,
            displayLabel = expected.primaryDetail
        )
}
