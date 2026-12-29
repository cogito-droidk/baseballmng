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

        if (request.oldPlayerId <= 0L || request.newPlayerId <= 0L) {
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
                if (posNum != null && rec.errorFielder == posNum) errors += 1
                if (posNum != null && rec.secondaryErrorFielder == posNum) errors += 1
                val seq = rec.playSequence
                    ?.split("-", "→")
                    ?.mapNotNull { it.trim().toIntOrNull() }
                    .orEmpty()
                val outsRecorded = PlayClassification.computeOutsRecorded(rec)
                if (posNum != null && seq.isNotEmpty()) {
                    if (outsRecorded >= 2 && seq.size >= outsRecorded) {
                        putouts += seq.takeLast(outsRecorded).count { it == posNum }
                        assists += seq.dropLast(outsRecorded).count { it == posNum }
                    } else {
                        if (seq.last() == posNum && outsRecorded > 0) putouts += 1
                        assists += seq.dropLast(1).count { it == posNum }
                    }
                } else if (posNum != null && rec.fielderInvolved == posNum && outsRecorded > 0) {
                    putouts += 1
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
        else -> null
    }
}
