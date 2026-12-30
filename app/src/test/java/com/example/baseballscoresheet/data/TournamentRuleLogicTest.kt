package com.example.baseballscoresheet.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TournamentRuleLogicTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun presets_containStandardYouthTemplatesAndValidRules() {
        assertTrue(TournamentRulePresets.ALL.size >= 4)
        val ids = TournamentRulePresets.ALL.map { it.id }
        assertEquals("Preset IDs must be unique", ids.size, ids.distinct().size)

        val gakudo = TournamentRulePresets.findById("all_japan_gakudo")
        assertNotNull(gakudo)
        val gakudoRule = requireNotNull(gakudo).rule
        assertEquals(6, gakudoRule.maxInnings)
        assertEquals(70, gakudoRule.pitchLimitMax)
        assertEquals(60, gakudoRule.pitchLimitWarning)
        assertEquals(TournamentTieBreakerDefault.NO_OUT_FIRST_SECOND, gakudoRule.tieBreakerDefault)

        val lowerGrade = TournamentRulePresets.findById("lower_grade_5runs")
        assertNotNull(lowerGrade)
        val lowerRule = requireNotNull(lowerGrade).rule
        assertEquals(5, lowerRule.maxInnings)
        assertTrue(lowerRule.changeRule5RunsEnabled)
        assertEquals(TournamentBattingOrderRule.ALL_BAT, lowerRule.battingOrderRule)

        val teeBall = TournamentRulePresets.findById("tee_ball_tournament")
        assertNotNull(teeBall)
        assertEquals(TournamentBallFormat.TEE_BALL, requireNotNull(teeBall).rule.ballFormat)

        val tossBall = TournamentRulePresets.findById("toss_ball_tournament")
        assertNotNull(tossBall)
        assertEquals(TournamentBallFormat.TOSS_BALL, requireNotNull(tossBall).rule.ballFormat)
    }

    @Test
    fun createRuleFromPreset_usesCustomNameOrDefaultName() {
        val preset = requireNotNull(TournamentRulePresets.findById("all_japan_gakudo"))

        val custom = TournamentRuleLogic.createRuleFromPreset(preset, "  春季市民大会  ")
        assertEquals("春季市民大会", custom.tournamentName)
        assertEquals(6, custom.maxInnings)
        assertEquals(80, custom.noNewInningMinutes)

        val fallback = TournamentRuleLogic.createRuleFromPreset(preset, "   ")
        assertEquals(preset.defaultTournamentName, fallback.tournamentName)
    }

    @Test
    fun sanitize_clampsOutOfRangeValuesSafely() {
        val dirty = TournamentRuleConfig(
            tournamentName = "  テスト大会  ",
            maxInnings = 99,
            durationMinutes = 5,
            noNewInningMinutes = 50,
            pitchLimitWarning = 90,
            pitchLimitMax = 70
        )
        val clean = TournamentRuleLogic.sanitize(dirty)
        assertEquals("テスト大会", clean.tournamentName)
        assertEquals(TournamentRuleConfig.MAX_INNINGS, clean.maxInnings)
        assertEquals(TournamentRuleConfig.MIN_DURATION_MINUTES, clean.durationMinutes)
        assertEquals(TournamentRuleConfig.MIN_DURATION_MINUTES, clean.noNewInningMinutes)
        assertEquals(70, clean.pitchLimitWarning)
        assertEquals(70, clean.pitchLimitMax)

        val zeroNoNew = TournamentRuleLogic.sanitize(
            TournamentRuleConfig(tournamentName = "A", noNewInningMinutes = 0, pitchLimitMax = -5)
        )
        assertNull(zeroNoNew.noNewInningMinutes)
        assertEquals(0, zeroNoNew.pitchLimitMax)
    }

    @Test
    fun applyTournamentRule_mapsAllFieldsToGameSetupRuleState() {
        val rule = TournamentRuleConfig(
            tournamentName = "秋季低学年杯",
            maxInnings = 5,
            durationMinutes = 70,
            noNewInningMinutes = 60,
            pitchLimitWarning = 45,
            pitchLimitMax = 55,
            changeRule5RunsEnabled = true,
            battingOrderRule = TournamentBattingOrderRule.ALL_BAT,
            ballFormat = TournamentBallFormat.TOSS_BALL,
            tieBreakerDefault = TournamentTieBreakerDefault.ONE_OUT_BASES_LOADED
        )

        val applied = TournamentRuleLogic.applyTournamentRule(rule)
        assertEquals(5, applied.maxInnings)
        assertEquals(70, applied.durationMinutes)
        assertEquals(60, applied.noNewInningMinutes)
        assertEquals(45, applied.pitchLimitWarning)
        assertEquals(55, applied.pitchLimitMax)
        assertTrue(applied.changeRule5RunsEnabled)
        assertEquals(TournamentBattingOrderRule.ALL_BAT, applied.battingOrderRule)
        assertEquals(TournamentBallFormat.TOSS_BALL, applied.ballFormat)
        assertEquals(2, applied.ballFormat.formatType)
        assertEquals(TournamentTieBreakerDefault.ONE_OUT_BASES_LOADED, applied.tieBreakerDefault)
    }

    @Test
    fun applyLegacyPreset_preservesTournamentSpecificFields() {
        val initial = GameSetupRuleState(
            maxInnings = 6,
            durationMinutes = 80,
            noNewInningMinutes = 70,
            pitchLimitWarning = 60,
            pitchLimitMax = 70,
            changeRule5RunsEnabled = false,
            battingOrderRule = TournamentBattingOrderRule.DH,
            ballFormat = TournamentBallFormat.STANDARD,
            tieBreakerDefault = TournamentTieBreakerDefault.NO_OUT_FIRST_SECOND
        )
        val preset = GamePreset(
            id = 1L,
            name = "小学生 (低学年)",
            durationMinutes = 60,
            pitchLimit1 = 40,
            pitchLimit2 = 50,
            maxInnings = 5,
            changeRuleText = "3アウト (または5点交代)",
            isSystemPreset = true
        )

        val updated = TournamentRuleLogic.applyLegacyPreset(initial, preset)
        assertEquals(5, updated.maxInnings)
        assertEquals(60, updated.durationMinutes)
        assertEquals(60, updated.noNewInningMinutes) // durationMinutes に収まるようクランプ
        assertEquals(40, updated.pitchLimitWarning)
        assertEquals(50, updated.pitchLimitMax)
        assertTrue(updated.changeRule5RunsEnabled)
        assertEquals(TournamentBattingOrderRule.DH, updated.battingOrderRule)
        assertEquals(TournamentTieBreakerDefault.NO_OUT_FIRST_SECOND, updated.tieBreakerDefault)
    }

    @Test
    fun applyLegacyPreset_doesNotParseColdScoreAsChangeRuleRunsLimit() {
        val preset = GamePreset(
            id = 99L,
            name = "低学年コールド",
            durationMinutes = 60,
            pitchLimit1 = 40,
            pitchLimit2 = 50,
            maxInnings = 5,
            changeRuleText = "3回10点コールド・打者一巡交代",
            isSystemPreset = false
        )
        val updated = TournamentRuleLogic.applyLegacyPreset(GameSetupRuleState(), preset)
        assertNull(updated.effectiveChangeRuleRunsLimit)
        assertTrue(updated.batterAroundChangeEnabled)
    }

    @Test
    fun findRuleForTournament_matchesTrimmedNameAndReturnsNullOtherwise() {
        val rules = listOf(
            TournamentRuleConfig(tournamentName = "春季大会", maxInnings = 6),
            TournamentRuleConfig(tournamentName = "低学年大会", maxInnings = 5)
        )
        assertEquals(6, TournamentRuleLogic.findRuleForTournament(rules, " 春季大会 ")?.maxInnings)
        assertNull(TournamentRuleLogic.findRuleForTournament(rules, "夏季大会"))
        assertNull(TournamentRuleLogic.findRuleForTournament(rules, "   "))
    }

    @Test
    fun upsertRenameClearRemove_keepsSavedTournamentsAndRulesConsistent() {
        val base = AppSettings(savedTournaments = listOf("春季大会"))
        val rule = TournamentRuleConfig(
            tournamentName = "春季大会",
            maxInnings = 6,
            durationMinutes = 80,
            noNewInningMinutes = 70,
            pitchLimitWarning = 55,
            pitchLimitMax = 65
        )

        val afterUpsert = TournamentRuleLogic.upsertTournamentRule(base, rule)
        assertEquals(listOf("春季大会"), afterUpsert.savedTournaments)
        assertEquals(1, afterUpsert.tournamentRules.size)
        assertEquals(6, afterUpsert.tournamentRules.first().maxInnings)

        // 新規大会名をルールと一緒に追加すると savedTournaments にも自動登録される
        val rule2 = TournamentRuleConfig(tournamentName = "秋季大会", maxInnings = 5, changeRule5RunsEnabled = true)
        val afterSecond = TournamentRuleLogic.upsertTournamentRule(afterUpsert, rule2)
        assertEquals(listOf("春季大会", "秋季大会"), afterSecond.savedTournaments)
        assertEquals(2, afterSecond.tournamentRules.size)

        // 大会名変更でルールも追従
        val afterRename = TournamentRuleLogic.renameTournament(afterSecond, "春季大会", "市長杯")
        assertEquals(listOf("市長杯", "秋季大会"), afterRename.savedTournaments)
        assertNotNull(TournamentRuleLogic.findRuleForTournament(afterRename.tournamentRules, "市長杯"))
        assertNull(TournamentRuleLogic.findRuleForTournament(afterRename.tournamentRules, "春季大会"))

        // ルールのみ解除（大会名は残る）
        val afterClear = TournamentRuleLogic.clearTournamentRule(afterRename, "市長杯")
        assertEquals(listOf("市長杯", "秋季大会"), afterClear.savedTournaments)
        assertNull(TournamentRuleLogic.findRuleForTournament(afterClear.tournamentRules, "市長杯"))
        assertNotNull(TournamentRuleLogic.findRuleForTournament(afterClear.tournamentRules, "秋季大会"))

        // 大会ごと削除（ルールも削除）
        val afterRemove = TournamentRuleLogic.removeTournament(afterClear, "秋季大会")
        assertEquals(listOf("市長杯"), afterRemove.savedTournaments)
        assertTrue(afterRemove.tournamentRules.isEmpty())
    }

    @Test
    fun formatRuleSummary_includesConfiguredHighlights() {
        val rule = TournamentRuleConfig(
            tournamentName = "低学年Tボール",
            maxInnings = 5,
            durationMinutes = 60,
            noNewInningMinutes = 50,
            pitchLimitWarning = 40,
            pitchLimitMax = 50,
            changeRule5RunsEnabled = true,
            battingOrderRule = TournamentBattingOrderRule.ALL_BAT,
            ballFormat = TournamentBallFormat.TEE_BALL,
            tieBreakerDefault = TournamentTieBreakerDefault.NO_OUT_FIRST_SECOND
        )
        val summary = TournamentRuleLogic.formatRuleSummary(rule)
        assertTrue(summary.contains("Tボール"))
        assertTrue(summary.contains("5回"))
        assertTrue(summary.contains("60分(新回50分)"))
        assertTrue(summary.contains("球数40/50"))
        assertTrue(summary.contains("5点交代"))
        assertTrue(summary.contains("全員打ち"))
        assertTrue(summary.contains("TB:無死一・二塁"))
    }

    @Test
    fun legacyJsonCompatibility_decodesOldAppSettingsAndGameWithoutNewFields() {
        // tournamentRules が存在しない旧 AppSettings JSON
        val legacySettingsJson = """
            {
              "themeMode": "DARK",
              "defaultSheetInnings": 6,
              "savedTournaments": ["春季大会", "市民リーグ"]
            }
        """.trimIndent()
        val decodedSettings = json.decodeFromString<AppSettings>(legacySettingsJson)
        assertEquals(ThemeMode.DARK, decodedSettings.themeMode)
        assertEquals(6, decodedSettings.defaultSheetInnings)
        assertEquals(listOf("春季大会", "市民リーグ"), decodedSettings.savedTournaments)
        assertTrue(decodedSettings.tournamentRules.isEmpty())

        // noNewInningMinutes / battingOrderRule / tieBreakerDefault が存在しない旧 Game JSON
        val legacyGameJson = """
            {
              "id": 100,
              "date": "2026-04-01",
              "homeTeamId": 1,
              "visitorTeamId": 2,
              "location": "中央小学校",
              "memo": "",
              "tournamentName": "春季大会",
              "maxInnings": 6,
              "durationMinutes": 80,
              "changeRule5RunsEnabled": false,
              "pitchLimitWarning": 60,
              "pitchLimitMax": 70
            }
        """.trimIndent()
        val decodedGame = json.decodeFromString<Game>(legacyGameJson)
        assertEquals("春季大会", decodedGame.tournamentName)
        assertEquals(6, decodedGame.maxInnings)
        assertNull(decodedGame.noNewInningMinutes)
        assertEquals(TournamentBattingOrderRule.STANDARD, decodedGame.battingOrderRule)
        assertEquals(TournamentTieBreakerDefault.NONE, decodedGame.tieBreakerDefault)

        // 最小限の TournamentRuleConfig JSON もデフォルト補完される
        val minimalRuleJson = """{"tournamentName":"ミニ大会"}"""
        val decodedRule = json.decodeFromString<TournamentRuleConfig>(minimalRuleJson)
        assertEquals("ミニ大会", decodedRule.tournamentName)
        assertEquals(TournamentRuleConfig.DEFAULT_MAX_INNINGS, decodedRule.maxInnings)
        assertEquals(TournamentRuleConfig.DEFAULT_DURATION_MINUTES, decodedRule.durationMinutes)
        assertNull(decodedRule.noNewInningMinutes)
        assertFalse(decodedRule.changeRule5RunsEnabled)
        assertEquals(TournamentBattingOrderRule.STANDARD, decodedRule.battingOrderRule)
        assertEquals(TournamentBallFormat.STANDARD, decodedRule.ballFormat)
        assertEquals(TournamentTieBreakerDefault.NONE, decodedRule.tieBreakerDefault)

        // ラウンドトリップ（AppSettings + tournamentRules）
        val roundTripSource = AppSettings(
            savedTournaments = listOf("全日本学童大会"),
            tournamentRules = listOf(requireNotNull(TournamentRulePresets.findById("all_japan_gakudo")).rule)
        )
        val encoded = json.encodeToString(roundTripSource)
        val roundTripped = json.decodeFromString<AppSettings>(encoded)
        assertEquals(roundTripSource, roundTripped)
    }

    @Test
    fun changeRuleRunsLimit_and_batterAroundChange_workWithBackwardCompatibility() {
        // 旧データ互換: changeRule5RunsEnabled=true かつ changeRuleRunsLimit=null -> 5点交代扱い
        val legacy5Runs = TournamentRuleConfig(
            tournamentName = "旧低学年杯",
            changeRule5RunsEnabled = true,
            changeRuleRunsLimit = null
        )
        assertEquals(5, legacy5Runs.effectiveChangeRuleRunsLimit)
        val sanitizedLegacy = TournamentRuleLogic.sanitize(legacy5Runs)
        assertEquals(5, sanitizedLegacy.changeRuleRunsLimit)
        assertTrue(sanitizedLegacy.changeRule5RunsEnabled)
        assertEquals("5点交代", TournamentRuleLogic.formatChangeRuleText(sanitizedLegacy))

        // 任意点数（3点交代）＋打者一巡交代
        val customRule = TournamentRuleConfig(
            tournamentName = "独自ルール杯",
            changeRuleRunsLimit = 3,
            batterAroundChangeEnabled = true
        )
        val sanitizedCustom = TournamentRuleLogic.sanitize(customRule)
        assertEquals(3, sanitizedCustom.changeRuleRunsLimit)
        assertFalse(sanitizedCustom.changeRule5RunsEnabled)
        assertTrue(sanitizedCustom.batterAroundChangeEnabled)
        assertEquals("3点交代・打者一巡交代", TournamentRuleLogic.formatChangeRuleText(sanitizedCustom))
        val summary = TournamentRuleLogic.formatRuleSummary(sanitizedCustom)
        assertTrue(summary.contains("3点交代"))
        assertTrue(summary.contains("打者一巡交代"))

        // GameSetupRuleState への反映
        val applied = TournamentRuleLogic.applyTournamentRule(sanitizedCustom)
        assertEquals(3, applied.changeRuleRunsLimit)
        assertEquals(3, applied.effectiveChangeRuleRunsLimit)
        assertTrue(applied.batterAroundChangeEnabled)

        // 打者一巡のみ
        val batterAroundOnly = TournamentRuleConfig(
            tournamentName = "一巡杯",
            batterAroundChangeEnabled = true
        )
        assertEquals("打者一巡交代", TournamentRuleLogic.formatChangeRuleText(batterAroundOnly))

        // 上限クランプ（20点超 -> 20点）
        val overLimit = TournamentRuleLogic.sanitize(
            TournamentRuleConfig(tournamentName = "上限テスト", changeRuleRunsLimit = 50)
        )
        assertEquals(TournamentRuleConfig.MAX_CHANGE_RULE_RUNS, overLimit.changeRuleRunsLimit)

        // 旧 Game JSON の後方互換（changeRule5RunsEnabled=true, changeRuleRunsLimitなし）
        val legacyGame5RunsJson = """
            {
              "id": 101,
              "date": "2026-04-02",
              "homeTeamId": 1,
              "visitorTeamId": 2,
              "location": "市民球場",
              "memo": "",
              "changeRule5RunsEnabled": true
            }
        """.trimIndent()
        val decodedLegacyGame = json.decodeFromString<Game>(legacyGame5RunsJson)
        assertEquals(5, decodedLegacyGame.effectiveChangeRuleRunsLimit)
        assertFalse(decodedLegacyGame.batterAroundChangeEnabled)
    }

    @Test
    fun sanitize_zeroMaxPitchForcesWarningToZero() {
        val sanitized = TournamentRuleLogic.sanitize(
            TournamentRuleConfig(
                tournamentName = "無制限大会",
                pitchLimitWarning = 50,
                pitchLimitMax = 0
            )
        )
        assertEquals(0, sanitized.pitchLimitMax)
        assertEquals(0, sanitized.pitchLimitWarning)
    }

    @Test
    fun applyLegacyPreset_doesNotParseColdRuleAsChangeRuleRunsLimit() {
        val base = GameSetupRuleState()
        val coldPreset = GamePreset(
            id = 1L,
            name = "コールドあり",
            durationMinutes = 90,
            pitchLimit1 = 60,
            pitchLimit2 = 70,
            maxInnings = 7,
            changeRuleText = "5回7点差コールド"
        )
        val appliedCold = TournamentRuleLogic.applyLegacyPreset(base, coldPreset)
        assertNull(appliedCold.changeRuleRunsLimit)

        val changePreset = coldPreset.copy(changeRuleText = "3アウト (または5点交代)")
        val appliedChange = TournamentRuleLogic.applyLegacyPreset(base, changePreset)
        assertEquals(5, appliedChange.changeRuleRunsLimit)

        val mixedPreset = coldPreset.copy(changeRuleText = "7点差コールド / 5点打ち切り")
        assertEquals(5, TournamentRuleLogic.applyLegacyPreset(base, mixedPreset).changeRuleRunsLimit)

        val noColdPreset = coldPreset.copy(changeRuleText = "コールドなし・5点打ち切り")
        assertEquals(5, TournamentRuleLogic.applyLegacyPreset(base, noColdPreset).changeRuleRunsLimit)
    }

    @Test
    fun normalizePitchLimits_and_evaluatePitchLimitState_guardZeroAndClamp() {
        assertEquals(0 to 0, TournamentRuleLogic.normalizePitchLimits(60, 0))
        assertEquals(50 to 50, TournamentRuleLogic.normalizePitchLimits(70, 50))
        assertEquals(60 to 70, TournamentRuleLogic.normalizePitchLimits(60, 70))

        // 上限 0（無制限）のとき 0球・100球いずれも通知しない
        assertEquals(PitchLimitState.NONE, TournamentRuleLogic.evaluatePitchLimitState(0, 0, 0))
        assertEquals(PitchLimitState.NONE, TournamentRuleLogic.evaluatePitchLimitState(100, 60, 0))

        // 通常の警告・上限判定
        assertEquals(PitchLimitState.NONE, TournamentRuleLogic.evaluatePitchLimitState(59, 60, 70))
        assertEquals(PitchLimitState.WARNING, TournamentRuleLogic.evaluatePitchLimitState(60, 60, 70))
        assertEquals(PitchLimitState.MAX_REACHED, TournamentRuleLogic.evaluatePitchLimitState(70, 60, 70))
    }

    @Test
    fun calculateRemainingMinutes_and_crossedRemainingThreshold_workAcrossMidnight() {
        assertEquals(30, TournamentRuleLogic.calculateRemainingMinutes("15:30", 15 * 60))
        assertEquals(0, TournamentRuleLogic.calculateRemainingMinutes("14:00", 15 * 60))
        assertEquals(30, TournamentRuleLogic.calculateRemainingMinutes("00:10", 23 * 60 + 40))
        assertNull(TournamentRuleLogic.calculateRemainingMinutes("invalid", 600))

        assertTrue(TournamentRuleLogic.crossedRemainingThreshold(11, 10, 10))
        assertFalse(TournamentRuleLogic.crossedRemainingThreshold(10, 9, 10))
        assertFalse(TournamentRuleLogic.crossedRemainingThreshold(null, 10, 10))
    }
}
