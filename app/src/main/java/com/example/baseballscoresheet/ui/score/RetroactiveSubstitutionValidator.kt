package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.GameSubstitution
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.Player
import java.util.Locale

data class PitcherDiffPreview(
    val pitchCountDelta: Int,
    val outsDelta: Int,
    val runsDelta: Int,
    val hitsDelta: Int,
    val strikeoutsDelta: Int,
    val walksHbpDelta: Int
) {
    val inningsDeltaText: String
        get() {
            val whole = outsDelta / 3
            val rem = outsDelta % 3
            return if (rem == 0) "${whole}回" else "${whole}回${rem}/3"
        }
}

data class DefenseDiffPreview(
    val putoutsDelta: Int,
    val assistsDelta: Int,
    val errorsDelta: Int
)

data class AffectedPlayPreview(
    val recordId: Long,
    val inningLabel: String,
    val batterLabel: String,
    val resultLabel: String,
    val pitchNumber: Int
)

data class RetroactiveValidationPreview(
    val canApply: Boolean,
    val blockReason: String? = null,
    val targetPlayCount: Int = 0,
    val targetAtBatCount: Int = 0,
    val targetPitchCount: Int = 0,
    val hasNextOfficialSubCollision: Boolean = false,
    val collisionNotice: String = "",
    val substitutionLinePosition: String = "",
    val undoSnapshotReady: Boolean = true,
    val pitcherDiff: PitcherDiffPreview? = null,
    val defenseDiff: DefenseDiffPreview? = null,
    val affectedPlays: List<AffectedPlayPreview> = emptyList()
)

/**
 * 遡及修正の適用前3重整合性チェック＆成績差分プレビュー（純粋関数）。
 */
object RetroactiveSubstitutionValidator {

    @Suppress("CyclomaticComplexMethod")
    fun validateAndPreview(
        request: RetroactiveSubstitutionRequest,
        allPitchRecords: List<PitchRecord>,
        allSubstitutions: List<GameSubstitution>,
        allLineups: List<GameLineup>,
        allPlayers: List<Player>
    ): RetroactiveValidationPreview {
        val playerMap = allPlayers.associateBy { it.id }
        val scope = RetroactiveSubstitutionEngine.resolveTargetScope(
            request = request,
            allPitchRecords = allPitchRecords,
            allSubstitutions = allSubstitutions
        )
        val targetRecords = scope.targetRecords

        val collisionNotice = when {
            scope.autoStoppedAtRecord != null -> {
                val r = scope.autoStoppedAtRecord
                val gameRecords = allPitchRecords.filter { it.gameId == request.gameId }
                val ordinal = RetroactiveSubstitutionEngine.computeBatterOrdinalInHalf(gameRecords, r)
                "${r.inning}回${if (r.isTop) "表" else "裏"} ${ordinal}人目の交代より前まで修正します（それ以降の交代はそのまま）。"
            }
            scope.autoStoppedAtSub != null -> {
                val s = scope.autoStoppedAtSub
                "${s.inning}回${if (s.isTop) "表" else "裏"}の交代より前まで修正します（それ以降の交代はそのまま）。"
            }
            else -> "以降の交代との衝突はありません（試合終了／指定範囲末まで修正します）。"
        }

        if (!GameStateReducer.isValidPlayerId(request.oldPlayerId) || !GameStateReducer.isValidPlayerId(request.newPlayerId)) {
            return RetroactiveValidationPreview(
                canApply = false,
                blockReason = "変更前・変更後の選手を選択してください。",
                collisionNotice = collisionNotice
            )
        }
        if (request.oldPlayerId == request.newPlayerId) {
            return RetroactiveValidationPreview(
                canApply = false,
                blockReason = "変更前と変更後が同じ選手です。",
                collisionNotice = collisionNotice
            )
        }
        if (targetRecords.isEmpty()) {
            return RetroactiveValidationPreview(
                canApply = false,
                blockReason = "指定範囲に対象となるプレー記録がありません。",
                collisionNotice = collisionNotice
            )
        }

        val matchingRecords = if (request.type == RetroactiveSubType.PITCHER) {
            targetRecords.filter { it.pitcherId == request.oldPlayerId }
        } else {
            targetRecords
        }

        if (matchingRecords.isEmpty()) {
            return RetroactiveValidationPreview(
                canApply = false,
                blockReason = "変更前選手に紐づく記録が指定範囲内に見つかりませんでした。",
                collisionNotice = collisionNotice
            )
        }

        val atBatCount = matchingRecords.count { PlayClassification.isPlateAppearance(it) }
        val pitchCount = matchingRecords.count { PlayClassification.isCountedPitch(it) }

        val pitcherDiff = if (request.type == RetroactiveSubType.PITCHER) {
            var outs = 0
            var runs = 0
            var hits = 0
            var ks = 0
            var bbHbp = 0
            matchingRecords.forEach { rec ->
                outs += PlayClassification.computeOutsRecorded(rec)
                runs += rec.runsScored
                if (PlayClassification.isHit(rec)) hits += 1
                if (rec.playResultDetail in PlayClassification.STRIKEOUT_DETAILS) ks += 1
                if (rec.playResultDetail in PlayClassification.WALK_AND_HBP_DETAILS) bbHbp += 1
            }
            PitcherDiffPreview(
                pitchCountDelta = pitchCount,
                outsDelta = outs,
                runsDelta = runs,
                hitsDelta = hits,
                strikeoutsDelta = ks,
                walksHbpDelta = bbHbp
            )
        } else {
            null
        }

        val defenseDiff = if (request.type == RetroactiveSubType.DEFENSE) {
            val posNum = positionNameToNumber(request.position)
            var putouts = 0
            var assists = 0
            var errors = 0
            matchingRecords.forEach { rec ->
                if (posNum != null) {
                    val effType = PlayClassification.effectivePlayResultType(rec)
                    val errPos = rec.errorFielder ?: rec.fielderInvolved.takeIf { effType == "エラー" }
                    if (errPos == posNum) errors += 1
                    if (rec.secondaryErrorFielder == posNum) errors += 1
                    val outsRecorded = PlayClassification.computeOutsRecorded(rec)
                    val isDp = rec.playResultDetail == "併殺打" || rec.playResultDetail == "三重殺"
                    val primarySeq = extractFielderNumbers(rec.playSequence)
                    val runnerOutSeq = extractFielderNumbers(rec.runnerOutSequence)
                    val effectiveSeq = if (outsRecorded > 0) {
                        when {
                            primarySeq.isNotEmpty() -> primarySeq
                            runnerOutSeq.isNotEmpty() -> runnerOutSeq
                            else -> emptyList()
                        }
                    } else {
                        emptyList()
                    }
                    when {
                        effectiveSeq.isNotEmpty() -> {
                            val (po, a) = computeDefensePutoutsAssists(
                                seq = effectiveSeq,
                                posNum = posNum,
                                doublePlayLike = isDp || outsRecorded >= 2,
                                outsInPlay = outsRecorded
                            )
                            putouts += po
                            assists += a
                        }
                        outsRecorded > 0 && rec.playResultDetail in PlayClassification.STRIKEOUT_DETAILS -> {
                            if (posNum == 2) putouts += 1
                        }
                        outsRecorded > 0 && rec.playResultDetail == "ゴロ" && rec.fielderInvolved != null -> {
                            if (rec.fielderInvolved == posNum && posNum == 3) {
                                putouts += 1
                            } else {
                                if (rec.fielderInvolved == posNum) assists += 1
                                if (posNum == 3) putouts += 1
                            }
                        }
                        outsRecorded > 0 && rec.fielderInvolved == posNum -> putouts += 1
                    }
                }
            }
            DefenseDiffPreview(putoutsDelta = putouts, assistsDelta = assists, errorsDelta = errors)
        } else {
            null
        }

        val previews = matchingRecords.map { rec ->
            val batterName = playerMap[rec.batterId]?.name ?: "打者"
            val result = rec.playResultDetail ?: rec.pitchResult
            AffectedPlayPreview(
                recordId = rec.id,
                inningLabel = String.format(Locale.US, "%d回%s", rec.inning, if (rec.isTop) "表" else "裏"),
                batterLabel = batterName,
                resultLabel = result,
                pitchNumber = rec.pitchNumberInAtBat
            )
        }

        return RetroactiveValidationPreview(
            canApply = true,
            targetPlayCount = matchingRecords.size,
            targetAtBatCount = atBatCount,
            targetPitchCount = pitchCount,
            hasNextOfficialSubCollision = scope.autoStoppedAtRecord != null || scope.autoStoppedAtSub != null,
            collisionNotice = collisionNotice,
            substitutionLinePosition = scope.insertionPointLabel,
            undoSnapshotReady = true,
            pitcherDiff = pitcherDiff,
            defenseDiff = defenseDiff,
            affectedPlays = previews
        )
    }

    private fun computeDefensePutoutsAssists(
        seq: List<Int>,
        posNum: Int,
        doublePlayLike: Boolean,
        outsInPlay: Int
    ): Pair<Int, Int> {
        if (seq.isEmpty()) return 0 to 0
        var putouts = 0
        var assists = 0
        if (doublePlayLike && seq.size >= 2) {
            if (seq.size == 2) {
                if (seq[0] == posNum) assists += 1
                if (seq[1] == posNum) putouts += 1
                if (outsInPlay >= 2 && seq[0] == posNum) putouts += 1
            } else {
                val pivotIdx = (seq.size - 2).coerceAtLeast(1)
                val outsTarget = outsInPlay.coerceIn(2, seq.size)
                val putoutIndices = seq.indices.toList().takeLast(outsTarget).toSet()
                seq.forEachIndexed { i, f ->
                    if (f == posNum) {
                        if (i in putoutIndices) putouts += 1
                        if (i < seq.lastIndex && (i <= pivotIdx || i < putoutIndices.first())) assists += 1
                    }
                }
            }
        } else if (outsInPlay > 0) {
            if (seq.last() == posNum) putouts += 1
            assists += seq.dropLast(1).count { it == posNum }
        }
        return putouts to assists
    }

    private fun positionNameToNumber(position: String): Int? = when (position) {
        "ピッチャー" -> 1
        "キャッチャー" -> 2
        "ファースト" -> 3
        "セカンド" -> 4
        "サード" -> 5
        "ショート" -> 6
        "レフト" -> 7
        "センター" -> 8
        "ライト" -> 9
        "中セン", "中堅" -> 10
        else -> null
    }
}
