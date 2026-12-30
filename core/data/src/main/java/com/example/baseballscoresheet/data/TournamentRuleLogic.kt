package com.example.baseballscoresheet.data

/**
 * 試合作成画面（GameSetup）で扱う試合ルール設定の純粋状態モデル。
 */
data class GameSetupRuleState(
    val maxInnings: Int = TournamentRuleConfig.DEFAULT_MAX_INNINGS,
    val durationMinutes: Int = TournamentRuleConfig.DEFAULT_DURATION_MINUTES,
    val noNewInningMinutes: Int? = null,
    val pitchLimitWarning: Int = TournamentRuleConfig.DEFAULT_PITCH_LIMIT_WARNING,
    val pitchLimitMax: Int = TournamentRuleConfig.DEFAULT_PITCH_LIMIT_MAX,
    val changeRule5RunsEnabled: Boolean = false,
    val changeRuleRunsLimit: Int? = null,
    val batterAroundChangeEnabled: Boolean = false,
    val battingOrderRule: TournamentBattingOrderRule = TournamentBattingOrderRule.STANDARD,
    val ballFormat: TournamentBallFormat = TournamentBallFormat.STANDARD,
    val tieBreakerDefault: TournamentTieBreakerDefault = TournamentTieBreakerDefault.NONE,
    val mercyRules: List<MercyRuleCondition> = emptyList()
) {
    val effectiveChangeRuleRunsLimit: Int?
        get() = changeRuleRunsLimit?.takeIf { it > 0 } ?: if (changeRule5RunsEnabled) 5 else null

    fun toRuleConfig(tournamentName: String = ""): TournamentRuleConfig {
        val runsLimit = effectiveChangeRuleRunsLimit
        return TournamentRuleConfig(
            tournamentName = tournamentName.trim(),
            maxInnings = maxInnings,
            durationMinutes = durationMinutes,
            noNewInningMinutes = noNewInningMinutes,
            pitchLimitWarning = pitchLimitWarning,
            pitchLimitMax = pitchLimitMax,
            changeRule5RunsEnabled = runsLimit == 5,
            changeRuleRunsLimit = runsLimit,
            batterAroundChangeEnabled = batterAroundChangeEnabled,
            battingOrderRule = battingOrderRule,
            ballFormat = ballFormat,
            tieBreakerDefault = tieBreakerDefault,
            mercyRules = mercyRules
        )
    }
}

/**
 * 大会マスタのルール正規化・プリセット生成・GameSetup 自動反映・一覧同期を行う純粋ロジック。
 */
object TournamentRuleLogic {

    private val RUNS_LIMIT_REGEX = Regex("(\\d+)点(?:で)?(?:交代|チェンジ|打ち切り)")
    private val CALLED_GAME_REGEX = Regex("\\d+点差|コールド")

    /**
     * ルール設定の境界値を安全に正規化する。
     */
    fun sanitize(config: TournamentRuleConfig): TournamentRuleConfig {
        val trimmedName = config.tournamentName.trim()
        val innings = config.maxInnings.coerceIn(
            TournamentRuleConfig.MIN_INNINGS,
            TournamentRuleConfig.MAX_INNINGS
        )
        val duration = config.durationMinutes.coerceIn(
            TournamentRuleConfig.MIN_DURATION_MINUTES,
            TournamentRuleConfig.MAX_DURATION_MINUTES
        )
        val noNewInning = config.noNewInningMinutes
            ?.takeIf { it > 0 }
            ?.coerceIn(TournamentRuleConfig.MIN_NO_NEW_INNING_MINUTES, duration)
        val (warningPitch, maxPitch) = normalizePitchLimits(config.pitchLimitWarning, config.pitchLimitMax)
        val runsLimit = config.effectiveChangeRuleRunsLimit
            ?.coerceIn(1, TournamentRuleConfig.MAX_CHANGE_RULE_RUNS)

        return config.copy(
            tournamentName = trimmedName,
            maxInnings = innings,
            durationMinutes = duration,
            noNewInningMinutes = noNewInning,
            pitchLimitWarning = warningPitch,
            pitchLimitMax = maxPitch,
            changeRuleRunsLimit = runsLimit,
            changeRule5RunsEnabled = runsLimit == 5
        )
    }

    /**
     * プリセットから大会ルールを生成する。
     * tournamentName が空の場合はプリセットの既定大会名を使用する。
     */
    fun createRuleFromPreset(
        preset: TournamentRulePreset,
        tournamentName: String = preset.defaultTournamentName
    ): TournamentRuleConfig {
        val resolvedName = tournamentName.trim().ifEmpty { preset.defaultTournamentName }
        return sanitize(preset.rule.copy(tournamentName = resolvedName))
    }

    /**
     * 大会名に紐づくルールを検索する（前後空白を無視して完全一致）。
     */
    fun findRuleForTournament(
        rules: List<TournamentRuleConfig>,
        tournamentName: String
    ): TournamentRuleConfig? {
        val target = tournamentName.trim()
        if (target.isEmpty()) return null
        return rules.firstOrNull { it.tournamentName.trim() == target }?.let(::sanitize)
    }

    /**
     * 大会ルール一式を GameSetupRuleState へ自動反映する。
     */
    fun applyTournamentRule(rule: TournamentRuleConfig): GameSetupRuleState {
        val safe = sanitize(rule)
        return GameSetupRuleState(
            maxInnings = safe.maxInnings,
            durationMinutes = safe.durationMinutes,
            noNewInningMinutes = safe.noNewInningMinutes,
            pitchLimitWarning = safe.pitchLimitWarning,
            pitchLimitMax = safe.pitchLimitMax,
            changeRule5RunsEnabled = safe.changeRule5RunsEnabled,
            changeRuleRunsLimit = safe.effectiveChangeRuleRunsLimit,
            batterAroundChangeEnabled = safe.batterAroundChangeEnabled,
            battingOrderRule = safe.battingOrderRule,
            ballFormat = safe.ballFormat,
            tieBreakerDefault = safe.tieBreakerDefault,
            mercyRules = safe.mercyRules
        )
    }

    /**
     * 既存の GamePreset（審判・共通プリセット）を GameSetupRuleState へ反映する。
     * 大会ルール固有の項目（打順ルール・球種・タイブレーク等）は現在値を維持する。
     */
    fun applyLegacyPreset(
        current: GameSetupRuleState,
        preset: GamePreset
    ): GameSetupRuleState {
        val cleanedRuleText = preset.changeRuleText
            .replace(Regex("コールド(?:なし|無し)"), "")
        val hasChangeKeyword = listOf("交代", "チェンジ", "打ち切り").any { cleanedRuleText.contains(it) }
        val parsedRunsLimit = if (CALLED_GAME_REGEX.containsMatchIn(cleanedRuleText) && !hasChangeKeyword) {
            null
        } else {
            RUNS_LIMIT_REGEX.find(cleanedRuleText)
                ?.groupValues
                ?.getOrNull(1)
                ?.toIntOrNull()
                ?.takeIf { it > 0 }
                ?.coerceIn(1, TournamentRuleConfig.MAX_CHANGE_RULE_RUNS)
        }
        val batterAround = preset.changeRuleText.contains("打者一巡")
        val safe = sanitize(
            current.toRuleConfig().copy(
                maxInnings = preset.maxInnings,
                durationMinutes = preset.durationMinutes,
                pitchLimitWarning = preset.pitchLimit1,
                pitchLimitMax = preset.pitchLimit2,
                changeRuleRunsLimit = parsedRunsLimit,
                changeRule5RunsEnabled = parsedRunsLimit == 5,
                batterAroundChangeEnabled = batterAround
            )
        )
        return applyTournamentRule(safe)
    }

    /**
     * 大会ルールを登録または更新し、savedTournaments にも整合的に追加する。
     * oldTournamentName が指定された場合はリネームも同時に行う。
     */
    fun upsertTournamentRule(
        settings: AppSettings,
        rule: TournamentRuleConfig,
        oldTournamentName: String? = null
    ): AppSettings {
        val sanitized = sanitize(rule)
        if (sanitized.tournamentName.isEmpty()) return settings

        val trimmedOld = oldTournamentName?.trim()?.takeIf { it.isNotEmpty() }
        val updatedTournaments = if (trimmedOld != null && trimmedOld != sanitized.tournamentName) {
            val replaced = settings.savedTournaments.map { name ->
                if (name.trim() == trimmedOld) sanitized.tournamentName else name.trim()
            }
            (if (sanitized.tournamentName in replaced) replaced else replaced + sanitized.tournamentName)
                .filter { it.isNotEmpty() }
                .distinct()
        } else {
            (settings.savedTournaments.map { it.trim() } + sanitized.tournamentName)
                .filter { it.isNotEmpty() }
                .distinct()
        }

        val filteredRules = settings.tournamentRules.filterNot { existing ->
            val key = existing.tournamentName.trim()
            key == sanitized.tournamentName || (trimmedOld != null && key == trimmedOld)
        }
        val updatedRules = (filteredRules + sanitized)
            .distinctBy { it.tournamentName.trim() }

        return settings.copy(
            savedTournaments = updatedTournaments,
            tournamentRules = updatedRules
        )
    }

    /**
     * 大会名を変更し、紐づくルール定義の大会名も追従させる。
     */
    fun renameTournament(
        settings: AppSettings,
        oldName: String,
        newName: String
    ): AppSettings {
        val trimmedOld = oldName.trim()
        val trimmedNew = newName.trim()
        if (trimmedOld.isEmpty() || trimmedNew.isEmpty() || trimmedOld == trimmedNew) {
            return settings
        }

        val updatedTournaments = settings.savedTournaments
            .map { name -> if (name.trim() == trimmedOld) trimmedNew else name.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

        val hasNewRuleAlready = settings.tournamentRules.any { it.tournamentName.trim() == trimmedNew }
        val updatedRules = settings.tournamentRules.mapNotNull { rule ->
            val key = rule.tournamentName.trim()
            when {
                key == trimmedOld && hasNewRuleAlready -> null
                key == trimmedOld -> rule.copy(tournamentName = trimmedNew)
                else -> rule
            }
        }.distinctBy { it.tournamentName.trim() }

        return settings.copy(
            savedTournaments = updatedTournaments,
            tournamentRules = updatedRules
        )
    }

    /**
     * 大会マスタから大会を削除し、紐づくルール定義も併せて削除する。
     */
    fun removeTournament(
        settings: AppSettings,
        tournamentName: String
    ): AppSettings {
        val target = tournamentName.trim()
        if (target.isEmpty()) return settings
        return settings.copy(
            savedTournaments = settings.savedTournaments.filterNot { it.trim() == target },
            tournamentRules = settings.tournamentRules.filterNot { it.tournamentName.trim() == target }
        )
    }

    /**
     * 大会名は残しつつ、紐づくルール設定だけを解除する。
     */
    fun clearTournamentRule(
        settings: AppSettings,
        tournamentName: String
    ): AppSettings {
        val target = tournamentName.trim()
        if (target.isEmpty()) return settings
        return settings.copy(
            tournamentRules = settings.tournamentRules.filterNot { it.tournamentName.trim() == target }
        )
    }

    /**
     * ルール一式の簡潔な1行サマリー文字列を生成する。
     */
    fun formatRuleSummary(rule: TournamentRuleConfig): String {
        val safe = sanitize(rule)
        val parts = mutableListOf<String>()
        if (safe.ballFormat != TournamentBallFormat.STANDARD) {
            parts.add(safe.ballFormat.shortLabel)
        }
        parts.add("${safe.maxInnings}回")
        val timePart = if (safe.noNewInningMinutes != null) {
            "${safe.durationMinutes}分(新回${safe.noNewInningMinutes}分)"
        } else {
            "${safe.durationMinutes}分"
        }
        parts.add(timePart)
        if (safe.pitchLimitMax > 0) {
            parts.add("球数${safe.pitchLimitWarning}/${safe.pitchLimitMax}")
        } else if (safe.ballFormat == TournamentBallFormat.STANDARD) {
            parts.add("球数制限なし")
        }
        safe.effectiveChangeRuleRunsLimit?.let { limit ->
            parts.add("${limit}点交代")
        }
        if (safe.batterAroundChangeEnabled) {
            parts.add("打者一巡交代")
        }
        if (safe.battingOrderRule != TournamentBattingOrderRule.STANDARD) {
            parts.add(safe.battingOrderRule.shortLabel)
        }
        if (safe.tieBreakerDefault != TournamentTieBreakerDefault.NONE) {
            parts.add("TB:${safe.tieBreakerDefault.shortLabel}")
        }
        if (safe.mercyRules.isNotEmpty()) {
            val mercyText = safe.mercyRules
                .sortedBy { it.inning }
                .joinToString("/") { "${it.inning}回${it.runDiff}差" }
            parts.add("コールド:$mercyText")
        }
        return parts.joinToString(" ・ ")
    }

    /**
     * 審判モード等で使用する攻守交代ルールの簡潔な表示テキストを生成する。
     */
    fun formatChangeRuleText(rule: TournamentRuleConfig): String {
        val safe = sanitize(rule)
        val parts = mutableListOf<String>()
        safe.effectiveChangeRuleRunsLimit?.let { limit ->
            parts.add("${limit}点交代")
        }
        if (safe.batterAroundChangeEnabled) {
            parts.add("打者一巡交代")
        }
        return parts.joinToString("・")
    }

    /**
     * GameSetupRuleState の簡潔な1行サマリー文字列を生成する。
     */
    fun formatRuleSummary(state: GameSetupRuleState): String =
        formatRuleSummary(state.toRuleConfig())

    /**
     * 現在のイニング・表裏・スコア・規定イニング・コールド規定からコールド状態を判定する（#129）。
     * 最終回以降や未設定時は null を返す。
     */
    fun evaluateMercyRule(
        inning: Int,
        isTop: Boolean,
        outs: Int,
        visitorScore: Int,
        homeScore: Int,
        myTeamIsHome: Boolean,
        maxInnings: Int,
        mercyRules: List<MercyRuleCondition>
    ): MercyRuleEvaluation? {
        if (mercyRules.isEmpty() || inning >= maxInnings) return null
        val sortedRules = mercyRules
            .filter { it.inning in 1 until maxInnings && it.runDiff > 0 }
            .sortedBy { it.inning }
        if (sortedRules.isEmpty()) return null

        val arrivedRule = sortedRules
            .filter { it.inning <= inning }
            .minByOrNull { it.runDiff }
        val activeRule = arrivedRule ?: sortedRules.firstOrNull { it.inning > inning } ?: return null
        val targetInning = activeRule.inning
        val targetDiff = activeRule.runDiff

        val visitorLead = visitorScore - homeScore
        val homeLead = homeScore - visitorScore
        val myLead = if (myTeamIsHome) homeLead else visitorLead

        val isTopEnded = isTop && outs >= 3
        val isBottomEnded = !isTop && outs >= 3

        val isCalledNow = arrivedRule != null && when {
            isTop && homeLead >= arrivedRule.runDiff && isTopEnded -> true
            !isTop && homeLead >= arrivedRule.runDiff -> true // サヨナラコールド成立
            !isTop && visitorLead >= arrivedRule.runDiff && isBottomEnded -> true
            else -> false
        }
        if (isCalledNow) {
            return MercyRuleEvaluation(
                state = MercyRuleState.CALLED,
                targetInning = arrivedRule.inning,
                targetRunDiff = arrivedRule.runDiff,
                runsNeeded = 0,
                label = "点差コールド成立"
            )
        }

        val isPendingEnd = arrivedRule != null &&
            (isTop || outs < 3) &&
            visitorLead >= arrivedRule.runDiff
        if (isPendingEnd) {
            val runsToAvoid = (visitorLead - arrivedRule.runDiff + 1).coerceAtLeast(1)
            val label = if (myTeamIsHome) {
                "${inning}回裏で${runsToAvoid}点返さないとコールド"
            } else {
                "${inning}回裏終了でコールド圏内"
            }
            return MercyRuleEvaluation(
                state = MercyRuleState.PENDING_HALF_END,
                targetInning = arrivedRule.inning,
                targetRunDiff = arrivedRule.runDiff,
                runsNeeded = if (myTeamIsHome) runsToAvoid else 0,
                label = label
            )
        }

        return if (myLead >= 0) {
            val label = if (myLead >= targetDiff) {
                "コールド圏内（${targetInning}回〜 ${targetDiff}点差）"
            } else {
                val needed = (targetDiff - myLead).coerceAtLeast(1)
                "あと${needed}点で${targetInning}回コールド"
            }
            val needed = (targetDiff - myLead).coerceAtLeast(0)
            MercyRuleEvaluation(
                state = MercyRuleState.LEADING_APPROACHING,
                targetInning = targetInning,
                targetRunDiff = targetDiff,
                runsNeeded = needed,
                label = label
            )
        } else {
            val oppLead = -myLead
            val label = if (oppLead >= targetDiff) {
                "コールド圏内（${targetInning}回〜 ${targetDiff}点差）"
            } else {
                val allowed = (targetDiff - oppLead).coerceAtLeast(1)
                "あと${allowed}点失うと${targetInning}回コールド"
            }
            val allowed = (targetDiff - oppLead).coerceAtLeast(0)
            MercyRuleEvaluation(
                state = MercyRuleState.TRAILING_DANGER,
                targetInning = targetInning,
                targetRunDiff = targetDiff,
                runsNeeded = allowed,
                label = label
            )
        }
    }

    /**
     * 警告球数・上限球数を安全な範囲（0..MAX_PITCH_LIMIT）へ正規化する。
     * 上限が 0（無制限）のときは警告も 0 とし、警告 > 上限 の場合は警告を上限へ丸める。
     */
    fun normalizePitchLimits(warning: Int, max: Int): Pair<Int, Int> {
        val safeMax = max.coerceIn(0, TournamentRuleConfig.MAX_PITCH_LIMIT)
        val rawWarning = warning.coerceIn(0, TournamentRuleConfig.MAX_PITCH_LIMIT)
        val safeWarning = when {
            safeMax == 0 -> 0
            rawWarning > safeMax -> safeMax
            else -> rawWarning
        }
        return safeWarning to safeMax
    }

    /**
     * 現在の投球数と制限設定から球数アラート状態を判定する。
     * 上限・警告ともに 0 以下の場合は無効（通知しない）。
     */
    fun evaluatePitchLimitState(
        pitchCount: Int,
        warning: Int,
        max: Int
    ): PitchLimitState {
        val (safeWarning, safeMax) = normalizePitchLimits(warning, max)
        return when {
            safeMax > 0 && pitchCount >= safeMax -> PitchLimitState.MAX_REACHED
            safeWarning > 0 && pitchCount >= safeWarning -> PitchLimitState.WARNING
            else -> PitchLimitState.NONE
        }
    }

    /**
     * "HH:mm" 形式の終了予定時刻と現在分（0..1439）から残り分数（最小0）を計算する。
     * 日跨ぎ（12時間以上の負差）を自動補正する。不正な形式の場合は null を返す。
     */
    fun calculateRemainingMinutes(scheduledEndTime: String, nowMinutes: Int): Int? {
        val parts = scheduledEndTime.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        val endMin = h * 60 + m
        val adjustedEnd = if (endMin < nowMinutes && (nowMinutes - endMin) > 720) {
            endMin + 1440
        } else {
            endMin
        }
        return (adjustedEnd - nowMinutes).coerceAtLeast(0)
    }

    /**
     * 残り時間が指定しきい値を上→下へ通過した瞬間かどうかを判定する。
     */
    fun crossedRemainingThreshold(
        prevMinutes: Int?,
        currentMinutes: Int?,
        thresholdMinutes: Int
    ): Boolean = prevMinutes != null && currentMinutes != null &&
        prevMinutes > thresholdMinutes && currentMinutes <= thresholdMinutes
}

enum class PitchLimitState {
    NONE,
    WARNING,
    MAX_REACHED
}

enum class MercyRuleState {
    LEADING_APPROACHING,
    PENDING_HALF_END,
    TRAILING_DANGER,
    CALLED
}

data class MercyRuleEvaluation(
    val state: MercyRuleState,
    val targetInning: Int,
    val targetRunDiff: Int,
    val runsNeeded: Int,
    val label: String
)
