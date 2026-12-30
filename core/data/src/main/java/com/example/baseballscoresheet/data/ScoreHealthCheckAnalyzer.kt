package com.example.baseballscoresheet.data

/**
 * 試合詳細の1タップ「スコア健康診断（入力ミス・漏れパトロール）」（#126）の純Kotlin診断エンジン。
 * 破壊的な自動書き換えは行わず、既存の修正導線へ安全に誘導するための指摘一覧を返す。
 */
enum class HealthCheckSeverity {
    CRITICAL, // 要修正
    WARNING,  // 確認推奨
    OK        // 問題なし
}

enum class HealthCheckTarget {
    PENDING_PLAY,
    RETROACTIVE_SUB,
    ZERO_PITCH_AT_BAT,
    INNING_CONSISTENCY
}

data class HealthCheckItem(
    val id: String,
    val severity: HealthCheckSeverity,
    val title: String,
    val detail: String,
    val target: HealthCheckTarget,
    val targetInning: Int? = null,
    val targetRecordId: Long? = null
)

data class ScoreHealthReport(
    val healthScorePercent: Int,
    val items: List<HealthCheckItem>
) {
    val criticalCount: Int get() = items.count { it.severity == HealthCheckSeverity.CRITICAL }
    val warningCount: Int get() = items.count { it.severity == HealthCheckSeverity.WARNING }
    val issueCount: Int get() = criticalCount + warningCount
    val isAllClear: Boolean get() = issueCount == 0
}

object ScoreHealthCheckAnalyzer {
    private const val CRITICAL_PENALTY = 25
    private const val WARNING_PENALTY = 10

    fun analyze(
        game: Game,
        lineups: List<GameLineup>,
        pitchRecords: List<PitchRecord>,
        dismissedIds: Set<String> = emptySet()
    ): ScoreHealthReport {
        val records = pitchRecords.filter { it.gameId == game.id }
        val gameLineups = lineups.filter { it.gameId == game.id }
        val items = mutableListOf<HealthCheckItem>()

        // 1. 保留（?）マーク残件
        val pendingRecords = records.filter {
            it.isPending || it.playResultType == "?" || it.playResultDetail?.contains("?") == true
        }
        if (pendingRecords.isNotEmpty()) {
            val first = pendingRecords.first()
            items.add(
                HealthCheckItem(
                    id = "pending_marks",
                    severity = HealthCheckSeverity.CRITICAL,
                    title = "要修正：保留（?）マーク ${pendingRecords.size}件",
                    detail = "${first.inning}回${if (first.isTop) "表" else "裏"} ほか、あとで確認の記録が残っています",
                    target = HealthCheckTarget.PENDING_PLAY,
                    targetInning = first.inning,
                    targetRecordId = first.id
                )
            )
        } else {
            items.add(
                HealthCheckItem(
                    id = "pending_marks_ok",
                    severity = HealthCheckSeverity.OK,
                    title = "問題なし：保留（?）マーク残件",
                    detail = "未確定のプレーはありません",
                    target = HealthCheckTarget.PENDING_PLAY
                )
            )
        }

        // 2. 投手球数上限超えによる交代忘れ疑い
        if (game.pitchLimitMax > 0) {
            val pitchesByPitcher = records
                .filter { it.pitcherId > 0L && PlayClassification.isCountedPitch(it) }
                .groupBy { it.pitcherId }
                .mapValues { (_, list) -> list.size }
            val overLimitList = pitchesByPitcher.entries
                .filter { it.value > game.pitchLimitMax }
                .sortedByDescending { it.value }
            if (overLimitList.isNotEmpty()) {
                val maxRec = overLimitList.first()
                val title = if (overLimitList.size == 1) {
                    "確認推奨：投手交代忘れの可能性"
                } else {
                    "確認推奨：投手交代忘れの可能性（${overLimitList.size}名）"
                }
                val detail = if (overLimitList.size == 1) {
                    "上限 ${game.pitchLimitMax}球 に対して ${maxRec.value}球 記録されています"
                } else {
                    "上限 ${game.pitchLimitMax}球 超過が ${overLimitList.size}名（最多 ${maxRec.value}球）記録されています"
                }
                items.add(
                    HealthCheckItem(
                        id = "pitch_limit_${maxRec.key}",
                        severity = HealthCheckSeverity.WARNING,
                        title = title,
                        detail = detail,
                        target = HealthCheckTarget.RETROACTIVE_SUB
                    )
                )
            } else {
                items.add(
                    HealthCheckItem(
                        id = "pitch_limit_ok",
                        severity = HealthCheckSeverity.OK,
                        title = "問題なし：投手球数上限",
                        detail = "全投手が上限 ${game.pitchLimitMax}球 以内に収まっています",
                        target = HealthCheckTarget.RETROACTIVE_SUB
                    )
                )
            }
        }

        // 3. 球数 0球 の打席（簡易入力で許容される場合があるため確認推奨）
        val zeroPitchAtBats = records.filter {
            PlayClassification.isPlateAppearance(it) &&
                !PlayClassification.isPitchSupplementRecord(it) &&
                it.pitchResult == "インプレイ" &&
                it.pitchNumberInAtBat == 0
        }
        if (zeroPitchAtBats.isNotEmpty()) {
            val first = zeroPitchAtBats.first()
            items.add(
                HealthCheckItem(
                    id = "zero_pitch_ab",
                    severity = HealthCheckSeverity.WARNING,
                    title = "確認推奨：球数 0球 の打席 ${zeroPitchAtBats.size}件",
                    detail = "${first.inning}回${if (first.isTop) "表" else "裏"} など（簡易入力時は「OK」でスキップ可）",
                    target = HealthCheckTarget.ZERO_PITCH_AT_BAT,
                    targetInning = first.inning,
                    targetRecordId = first.id
                )
            )
        } else {
            items.add(
                HealthCheckItem(
                    id = "zero_pitch_ab_ok",
                    severity = HealthCheckSeverity.OK,
                    title = "問題なし：0球打席チェック",
                    detail = "球数未入力のインプレイ打席はありません",
                    target = HealthCheckTarget.ZERO_PITCH_AT_BAT
                )
            )
        }

        // 4. 打順連続性チェック（助っ人守備による7〜8人打順は正常扱い #127）
        val teamIds = listOf(game.visitorTeamId, game.homeTeamId).distinct()
        var orderIssue: String? = null
        for (teamId in teamIds) {
            val activeOrders = GuestFielderHelper.activeBattingLineup(gameLineups, teamId)
                .map { it.battingOrder }
            if (activeOrders.isNotEmpty()) {
                val expected = (1..activeOrders.size).toList()
                if (activeOrders != expected) {
                    orderIssue = if (activeOrders.size !in 7..9) {
                        "打順に抜け・重複があります（$activeOrders）"
                    } else {
                        "打順番号に欠番があります（$activeOrders）"
                    }
                    break
                }
            }
        }
        if (orderIssue != null) {
            items.add(
                HealthCheckItem(
                    id = "batting_order_gap",
                    severity = HealthCheckSeverity.WARNING,
                    title = "確認推奨：打順の連続性",
                    detail = orderIssue,
                    target = HealthCheckTarget.INNING_CONSISTENCY
                )
            )
        } else {
            items.add(
                HealthCheckItem(
                    id = "consistency_ok",
                    severity = HealthCheckSeverity.OK,
                    title = "問題なし：打順・記録整合性",
                    detail = "助っ人守備による7〜8人打順は正常扱いとしています",
                    target = HealthCheckTarget.INNING_CONSISTENCY
                )
            )
        }

        val activeItems = items.filterNot { it.id in dismissedIds }
        val penalty = activeItems.sumOf {
            when (it.severity) {
                HealthCheckSeverity.CRITICAL -> CRITICAL_PENALTY
                HealthCheckSeverity.WARNING -> WARNING_PENALTY
                HealthCheckSeverity.OK -> 0
            }
        }
        val score = (100 - penalty).coerceIn(0, 100)
        return ScoreHealthReport(
            healthScorePercent = score,
            items = activeItems
        )
    }
}
