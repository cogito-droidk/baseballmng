package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelsAndBackupTest {

    @Test
    fun sortedByRoleAndLabel_ordersByRolePriorityThenGradeDescThenName() {
        val coaches = listOf(
            Coach(id = 1L, teamId = 1L, name = "鈴木", role = "コーチ", label = "2年"),
            Coach(id = 2L, teamId = 1L, name = "佐藤", role = "監督", label = "6年"),
            Coach(id = 3L, teamId = 1L, name = "高橋", role = "外部コーチ", label = "OB"),
            Coach(id = 4L, teamId = 1L, name = "田中", role = "代表", label = ""),
            Coach(id = 5L, teamId = 1L, name = "伊藤", role = "コーチ", label = "4年"),
            Coach(id = 6L, teamId = 1L, name = "渡辺", role = "ヘッドコーチ", label = "5年"),
            Coach(id = 7L, teamId = 1L, name = "山本", role = "コーチ", label = ""),
            Coach(id = 8L, teamId = 1L, name = "中村", role = "背番号コーチ", label = "5年")
        )

        val sorted = coaches.sortedByRoleAndLabel()
        assertEquals(
            listOf("田中", "佐藤", "高橋", "中村", "渡辺", "伊藤", "鈴木", "山本"),
            sorted.map { it.name }
        )
    }

    @Test
    fun playerUniformNumber_distinguishesZeroFromNoneAndSortsRosterCorrectly() {
        val pNone = Player(
            id = 1L,
            teamId = 1L,
            name = "未入団たろう",
            kana = "みにゅうだんたろう",
            defaultUniformNumber = Player.UNIFORM_NUMBER_NONE,
            throwBat = "右投右打",
            grade = Player.GRADE_PRE_ENROLLED,
            excludeFromDefaultPractice = true
        )
        val pZero = Player(
            id = 2L,
            teamId = 1L,
            name = "ゼロ番じろう",
            kana = "ぜろばんじろう",
            defaultUniformNumber = 0,
            throwBat = "右投右打",
            grade = "4年"
        )
        val pTen = Player(
            id = 3L,
            teamId = 1L,
            name = "十番さぶろう",
            kana = "じゅうばんさぶろう",
            defaultUniformNumber = 10,
            throwBat = "右投右打",
            grade = "6年"
        )

        assertFalse(pNone.hasUniformNumber)
        assertEquals("-", pNone.uniformNumberDisplay)
        assertTrue(pZero.hasUniformNumber)
        assertEquals("0", pZero.uniformNumberDisplay)

        val sorted = listOf(pNone, pTen, pZero).sortedForRoster()
        assertEquals(listOf(2L, 3L, 1L), sorted.map { it.id })
    }

    @Test
    fun backupCodec_roundTripsAllFieldsAndRejectsInvalidJson() {
        val original = AppBackupData(
            formatVersion = AppBackupData.CURRENT_FORMAT_VERSION,
            exportedAt = 1700000000000L,
            appSettings = AppSettings(themeMode = ThemeMode.DARK),
            teams = listOf(Team(1L, "桜ヶ丘ファイターズ", "桜丘", isMyTeam = true)),
            players = listOf(
                Player(
                    id = 10L,
                    teamId = 1L,
                    name = "山田 太郎",
                    kana = "やまだ たろう",
                    defaultUniformNumber = Player.UNIFORM_NUMBER_NONE,
                    throwBat = "右投右打",
                    grade = Player.GRADE_PRE_ENROLLED,
                    excludeFromDefaultPractice = true
                )
            ),
            coaches = listOf(
                Coach(id = 20L, teamId = 1L, name = "山田 一郎", role = "外部コーチ", label = "4年の父")
            )
        )

        val encoded = BackupCodec.encode(original)
        val decoded = BackupCodec.decode(encoded)

        assertNotNull(decoded)
        assertEquals(original, decoded)
        assertNull(BackupCodec.decode(""))
        assertNull(BackupCodec.decode("not json"))
        assertNull(BackupCodec.decode("""{"formatVersion": 0}"""))
    }

    @Test
    fun appSettings_defaultsAndLegacyJsonCompatibility() {
        val defaultSettings = AppSettings()
        assertEquals(7, defaultSettings.defaultSheetInnings)
        assertEquals(ScoreInputMode.STANDARD, defaultSettings.scoreInputMode)
        assertEquals("△", defaultSettings.scorebookSymbols.foul)
        assertEquals("SO", defaultSettings.scorebookSymbols.strikeoutSwinging)
        assertEquals("K", defaultSettings.scorebookSymbols.strikeoutLooking)
        assertEquals("B", defaultSettings.scorebookSymbols.walk)
        assertEquals("DB", defaultSettings.scorebookSymbols.hitByPitch)
        assertEquals("ケ", defaultSettings.scorebookSymbols.pickoff)

        val custom = AppBackupData(
            formatVersion = AppBackupData.CURRENT_FORMAT_VERSION,
            exportedAt = 1700000001000L,
            appSettings = AppSettings(
                themeMode = ThemeMode.LIGHT,
                defaultSheetInnings = 12,
                scoreInputMode = ScoreInputMode.DETAIL,
                scorebookSymbols = ScorebookSymbols(
                    foul = "V",
                    walk = "BB",
                    strikeoutSwinging = "K"
                )
            )
        )
        val roundTripped = BackupCodec.decode(BackupCodec.encode(custom))
        assertNotNull(roundTripped)
        assertEquals(custom.appSettings, roundTripped?.appSettings)

        val legacyJson = """{"formatVersion":1,"exportedAt":1700000002000,"appSettings":{"themeMode":"DARK"}}"""
        val legacyDecoded = BackupCodec.decode(legacyJson)
        assertNotNull(legacyDecoded)
        assertEquals(ThemeMode.DARK, legacyDecoded?.appSettings?.themeMode)
        assertEquals(7, legacyDecoded?.appSettings?.defaultSheetInnings)
        assertEquals(ScoreInputMode.STANDARD, legacyDecoded?.appSettings?.scoreInputMode)
        assertEquals(ScorebookSymbols(), legacyDecoded?.appSettings?.scorebookSymbols)
    }

    @Test
    fun scorebookConfig_applyClampsInningsAndSyncsSymbols() {
        val config = com.example.baseballscoresheet.ui.detail.ScorebookConfig
        try {
            config.apply(
                AppSettings(
                    defaultSheetInnings = 99,
                    scorebookSymbols = ScorebookSymbols(
                        foul = "F",
                        walk = "BB",
                        ball = "○"
                    )
                )
            )
            assertEquals(15, config.defaultSheetInnings)
            assertEquals("F", config.foulSymbol)
            assertEquals("BB", config.walkSymbol)
            assertEquals("○", config.ballSymbol)

            config.apply(AppSettings(defaultSheetInnings = 0))
            assertEquals(1, config.defaultSheetInnings)

            config.resetToDefault()
            assertEquals(7, config.defaultSheetInnings)
            assertEquals("△", config.foulSymbol)
            assertEquals("B", config.walkSymbol)
        } finally {
            config.resetToDefault()
        }
    }

    @Test
    fun gameMetaAndPitchRecordExtendedFields_roundTripInBackup() {
        val game = Game(
            id = 100L,
            date = "2026-05-01",
            homeTeamId = 1L,
            visitorTeamId = 2L,
            location = "市民球場",
            memo = "春季大会",
            startTime = "09:00",
            endTime = "10:45",
            tournamentName = "春季大会 2回戦",
            weather = "晴・微風",
            plateUmpire = "佐藤",
            baseUmpires = "鈴木・高橋・田中",
            lineUmpire = "伊藤",
            managerName = "渡辺",
            announcerName = "山本",
            scorerName = "中村"
        )
        val record = PitchRecord(
            id = 200L,
            gameId = 100L,
            inning = 1,
            isTop = true,
            batterId = 10L,
            pitcherId = 20L,
            pitchNumberInAtBat = 1,
            pitchResult = "インプレイ",
            playResultType = "安打",
            playResultDetail = "単打",
            fielderInvolved = 5,
            runnerStatusBefore = "000",
            runnerStatusAfter = "100",
            hitLocation = PitchRecord.HIT_LOC_FRONT,
            isBuntHit = true,
            isEarnedRun = false
        )
        val backup = AppBackupData(
            formatVersion = AppBackupData.CURRENT_FORMAT_VERSION,
            exportedAt = 1700000003000L,
            games = listOf(game),
            pitchRecords = listOf(record)
        )
        val decoded = BackupCodec.decode(BackupCodec.encode(backup))
        assertNotNull(decoded)
        assertEquals(game, decoded?.games?.first())
        assertEquals(record, decoded?.pitchRecords?.first())
    }

    @Test
    fun backupCodec_rejectsNewerFormatVersion() {
        val future = AppBackupData.CURRENT_FORMAT_VERSION + 1
        assertNull(BackupCodec.decode("""{"formatVersion": $future}"""))
    }

    @Test
    fun attendanceImportAliases_roundTripAndLegacyJsonDefaultsToEmpty() {
        val aliases = listOf(
            AttendanceImportAlias(
                teamId = 1L,
                normalizedSourceName = "たろうパパ",
                targetType = AttendanceImportAliasTargetType.COACH,
                targetId = 20L,
                guestName = "",
                updatedAt = 1700000010000L
            ),
            AttendanceImportAlias(
                teamId = 1L,
                normalizedSourceName = "たいけんくん",
                targetType = AttendanceImportAliasTargetType.GUEST,
                targetId = null,
                guestName = "体験 太郎",
                updatedAt = 1700000011000L
            )
        )
        val backup = AppBackupData(
            formatVersion = AppBackupData.CURRENT_FORMAT_VERSION,
            exportedAt = 1700000012000L,
            attendanceImportAliases = aliases
        )
        val decoded = BackupCodec.decode(BackupCodec.encode(backup))
        assertNotNull(decoded)
        assertEquals(aliases, decoded?.attendanceImportAliases)

        val legacyJson = """{"formatVersion":1,"exportedAt":1700000013000,"teams":[]}"""
        val legacyDecoded = BackupCodec.decode(legacyJson)
        assertNotNull(legacyDecoded)
        assertEquals(emptyList<AttendanceImportAlias>(), legacyDecoded?.attendanceImportAliases)
    }

    @Test
    fun teamSeason_periodFieldsRoundTripAndLegacyJsonCompatibility() {
        val seasonWithPeriod = TeamSeason(
            id = 1L,
            teamId = 10L,
            name = "2026年秋季",
            fiscalYear = 2026,
            startYearMonth = "2026-09",
            endYearMonth = "2027-02",
            isCurrent = true,
            createdAt = 1700000020000L
        )
        val seasonWithoutPeriod = TeamSeason(
            id = 2L,
            teamId = 10L,
            name = "2025年度",
            fiscalYear = 2025,
            startYearMonth = null,
            endYearMonth = null,
            isCurrent = false,
            createdAt = 1700000021000L
        )
        val backup = AppBackupData(
            formatVersion = AppBackupData.CURRENT_FORMAT_VERSION,
            exportedAt = 1700000022000L,
            teamSeasons = listOf(seasonWithPeriod, seasonWithoutPeriod)
        )
        val decoded = BackupCodec.decode(BackupCodec.encode(backup))
        assertNotNull(decoded)
        assertEquals(listOf(seasonWithPeriod, seasonWithoutPeriod), decoded?.teamSeasons)

        val legacyJson = """{"formatVersion":1,"exportedAt":1700000023000,"teamSeasons":[{"id":3,"teamId":10,"name":"2024年度","fiscalYear":2024,"isCurrent":false,"createdAt":1700000024000}]}"""
        val legacyDecoded = BackupCodec.decode(legacyJson)
        assertNotNull(legacyDecoded)
        val legacySeason = legacyDecoded?.teamSeasons?.single()
        assertNotNull(legacySeason)
        assertEquals("2024年度", legacySeason?.name)
        assertEquals(2024, legacySeason?.fiscalYear)
        assertNull(legacySeason?.startYearMonth)
        assertNull(legacySeason?.endYearMonth)
    }

    @Test
    fun backupCodec_decodesJsonWithLeadingUtf8Bom() {
        val backup = AppBackupData(
            formatVersion = AppBackupData.CURRENT_FORMAT_VERSION,
            exportedAt = 1700000099000L
        )
        val withBom = "\uFEFF" + BackupCodec.encode(backup)
        val decoded = BackupCodec.decode(withBom)
        assertNotNull(decoded)
        assertEquals(1700000099000L, decoded?.exportedAt)
    }

    @Test
    fun appBackupData_resolvedCategoriesAndIsPartialBackup() {
        val fullNull = AppBackupData(includedCategories = null)
        assertEquals(BackupCategory.entries.toSet(), fullNull.resolvedCategories())
        assertFalse(fullNull.isPartialBackup)

        val fullExplicit = AppBackupData(includedCategories = BackupCategory.entries.map { it.name })
        assertEquals(BackupCategory.entries.toSet(), fullExplicit.resolvedCategories())
        assertFalse(fullExplicit.isPartialBackup)

        val partialWithUnknown = AppBackupData(
            includedCategories = listOf(BackupCategory.SETTINGS.name, "UNKNOWN_FUTURE_CATEGORY")
        )
        assertEquals(setOf(BackupCategory.SETTINGS), partialWithUnknown.resolvedCategories())
        assertTrue(partialWithUnknown.isPartialBackup)
    }

    @Test
    fun appSettings_clampQualificationFactorHandlesEdgeValues() {
        assertEquals(AppSettings.DEFAULT_QUALIFIED_PA_FACTOR, AppSettings.clampQualificationFactor(Double.NaN), 0.0001)
        assertEquals(AppSettings.DEFAULT_QUALIFIED_PA_FACTOR, AppSettings.clampQualificationFactor(Double.POSITIVE_INFINITY), 0.0001)
        assertEquals(AppSettings.DEFAULT_QUALIFIED_PA_FACTOR, AppSettings.clampQualificationFactor(Double.NEGATIVE_INFINITY), 0.0001)
        assertEquals(AppSettings.MIN_QUALIFIED_FACTOR, AppSettings.clampQualificationFactor(0.0), 0.0001)
        assertEquals(AppSettings.MIN_QUALIFIED_FACTOR, AppSettings.clampQualificationFactor(-5.0), 0.0001)
        assertEquals(AppSettings.MAX_QUALIFIED_FACTOR, AppSettings.clampQualificationFactor(9.9), 0.0001)
        assertEquals(2.5, AppSettings.clampQualificationFactor(2.5), 0.0001)
    }

    @Test
    fun rotationStation_getEffectiveCoachNamesPrioritizesListAndSplitsLegacyString() {
        val withList = RotationStation(
            id = "s1",
            title = "トス打撃",
            coachName = "古いコーチ",
            coachNames = listOf("佐藤", "鈴木")
        )
        assertEquals(listOf("佐藤", "鈴木"), withList.getEffectiveCoachNames())

        val withLegacyDelimiters = RotationStation(
            id = "s2",
            title = "ノック",
            coachName = " 田中・高橋、伊藤 ,  "
        )
        assertEquals(listOf("田中", "高橋", "伊藤"), withLegacyDelimiters.getEffectiveCoachNames())

        val empty = RotationStation(id = "s3", title = "休憩")
        assertEquals(emptyList<String>(), empty.getEffectiveCoachNames())
    }

    @Test
    fun teamModels_propertiesAndSortRanksCoverEdgeCases() {
        assertFalse(Team(1L, "自チーム", "自", isMyTeam = true).isSelectableOpponent)
        assertFalse(Team(2L, "相手A", "A", isHiddenFromPicker = true).isSelectableOpponent)
        assertFalse(Team(3L, "CSV取り込み", "CSV").isSelectableOpponent)
        assertTrue(Team(4L, "相手B", "B").isSelectableOpponent)

        assertEquals("A", TeamDivision(1L, 1L, "Aチーム", shortName = " A ").displayShortName)
        assertEquals("Aチーム", TeamDivision(2L, 1L, " Aチーム ", shortName = "  ").displayShortName)

        val withNum = Player(1L, 1L, "太郎", "たろう", 7, "右投右打", grade = "一般")
        assertEquals("#7", withNum.uniformNumberTag)
        assertEquals("背番号 7", withNum.uniformNumberLabel)
        assertEquals("太郎 (#7)", withNum.nameWithUniform)
        assertEquals("7", withNum.uniformBadgeText("?"))
        assertEquals(7, withNum.gradeSortRank())

        val noNum = Player(2L, 1L, "花子", "はなこ", Player.UNIFORM_NUMBER_NONE, "左投左打", grade = "不明")
        assertEquals("", noNum.uniformNumberTag)
        assertEquals("背番号なし", noNum.uniformNumberLabel)
        assertEquals("花子", noNum.nameWithUniform)
        assertEquals("?", noNum.uniformBadgeText("?"))
        assertEquals(8, noNum.gradeSortRank())

        // 助監督 vs 監督、全角学年ラベルのランク確認
        val assistant = Coach(1L, 1L, "A", role = "助監督", label = "６年父")
        val manager = Coach(2L, 1L, "B", role = "監督", label = "幼稚園")
        assertEquals(5, assistant.roleSortRank())
        assertEquals(1, manager.roleSortRank())
        assertEquals(0, assistant.labelGradeSortRank())
        assertEquals(6, manager.labelGradeSortRank())
    }
}
