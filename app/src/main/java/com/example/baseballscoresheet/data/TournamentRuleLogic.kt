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
    val tieBreakerDefault: TournamentTieBreakerDefault = TournamentTieBreakerDefault.NONE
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
            tieBreakerDefault = tieBreakerDefault
        )
    }
}

/**
 * 大会マスタのルール正規化・プリセット生成・GameSetup 自動反映・一覧同期を行う純粋ロジック。
 */
object TournamentRuleLogic {

    private val RUNS_LIMIT_REGEX = Regex("(\\d+)点(?!差)(?:交代|チェンジ|打ち切り)?")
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
        val maxPitch = config.pitchLimitMax.coerceIn(0, TournamentRuleConfig.MAX_PITCH_LIMIT)
        val rawWarning = config.pitchLimitWarning.coerceIn(0, TournamentRuleConfig.MAX_PITCH_LIMIT)
        val warningPitch = when {
            maxPitch == 0 -> 0
            rawWarning > maxPitch -> maxPitch
            else -> rawWarning
        }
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
            tieBreakerDefault = safe.tieBreakerDefault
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
}
