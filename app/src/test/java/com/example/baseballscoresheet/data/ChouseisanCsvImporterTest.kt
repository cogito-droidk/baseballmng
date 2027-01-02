package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

class ChouseisanCsvImporterTest {

    private val players = listOf(
        Player(1L, 1L, "山田 太郎", "やまだ たろう", 10, "右投右打", grade = "6年"),
        Player(2L, 1L, "佐藤 次郎", "さとう じろう", 1, "右投左打", grade = "5年"),
        Player(3L, 1L, "田中 花子", "たなか はなこ", 5, "右投右打", grade = "4年"),
        Player(4L, 1L, "田中 一郎", "たなか いちろう", 6, "左投左打", grade = "6年")
    )

    private val coaches = listOf(
        Coach(10L, 1L, "高橋 監督", role = "監督"),
        Coach(11L, 1L, "鈴木 コーチ", role = "コーチ")
    )

    @Test
    fun parseCsv_standardChouseisanShiftJis_filtersDutyRowsAndMatchesGradeNames() {
        val csvText = buildString {
            appendLine("11月出欠表")
            appendLine("")
            appendLine("日程,6年_山田太郎,5年_佐藤,4年_田中,コーチ_鈴木,未登録_ゲスト")
            appendLine("11/28(土) 出欠,○,×,△,○,○")
            appendLine("お手伝い(9:00〜11:00),×,○,×,×,×")
            appendLine("お手伝い(11:00〜12:40),×,×,×,×,×")
            appendLine("11/29(日)出欠,○,○,×,×,△")
            appendLine("駐車場係,×,○,×,×,×")
            appendLine("配車,○,×,×,×,×")
            appendLine("コメント,よろしくお願いします,欠席します,,参加します,体験です")
        }
        val sjisBytes = csvText.toByteArray(Charset.forName("MS932"))

        val result = ChouseisanCsvImporter.parseCsv(
            bytes = sjisBytes,
            defaultYear = 2026,
            eligiblePlayers = players,
            eligibleCoaches = coaches
        )

        assertEquals("Shift_JIS", result.detectedEncoding)
        assertFalse(result.isTransposed)
        assertEquals("11月出欠表", result.eventTitle)
        assertEquals(6, result.events.size)

        // 出欠行のみ既定選択 ON、付随項目は OFF
        assertTrue(result.events[0].selectedByDefault)
        assertEquals("2026-11-28", result.events[0].date)
        assertEquals("出欠", result.events[0].title)

        assertFalse(result.events[1].selectedByDefault) // お手伝い(9:00〜11:00)
        assertFalse(result.events[2].selectedByDefault) // お手伝い(11:00〜12:40)

        assertTrue(result.events[3].selectedByDefault) // 11/29(日)出欠
        assertEquals("2026-11-29", result.events[3].date)
        assertEquals("出欠", result.events[3].title)

        assertFalse(result.events[4].selectedByDefault) // 駐車場係
        assertFalse(result.events[5].selectedByDefault) // 配車

        // 学年_名前 の名寄せ検証（同姓田中でも4年の田中花子に絞られる）
        assertEquals(
            ChouseisanCsvImporter.MemberMapping.PlayerTarget(1L),
            result.members[0].defaultMapping
        )
        assertEquals(
            ChouseisanCsvImporter.MemberMapping.PlayerTarget(2L),
            result.members[1].defaultMapping
        )
        assertEquals(
            ChouseisanCsvImporter.MemberMapping.PlayerTarget(3L),
            result.members[2].defaultMapping
        )
        assertEquals(
            ChouseisanCsvImporter.MemberMapping.CoachTarget(11L),
            result.members[3].defaultMapping
        )
        assertEquals(
            ChouseisanCsvImporter.MemberMapping.Skip,
            result.members[4].defaultMapping
        )
    }

    @Test
    fun parseCsv_transposedUtf8WithBom_autoDetectsTransposedAndBuildsRecords() {
        val csvText = buildString {
            appendLine("メンバー,11/28(土) 出欠,11/29(日) 配車,11/30(月) 練習試合,コメント")
            appendLine("6年_山田太郎,○,○,×,メモ1")
            appendLine("5年_佐藤次郎,×,×,○,メモ2")
        }
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val bytes = bom + csvText.toByteArray(Charsets.UTF_8)

        val existing = listOf(
            AttendanceRecord(
                id = 50L,
                teamId = 1L,
                seasonId = 100L,
                date = "2026-11-28",
                title = "出欠",
                playerStatuses = mapOf(3L to AttendanceStatus.PRESENT),
                playerNotes = mapOf(1L to "既存メモ")
            )
        )

        val result = ChouseisanCsvImporter.parseCsv(
            bytes = bytes,
            defaultYear = 2026,
            eligiblePlayers = players,
            eligibleCoaches = coaches,
            existingRecords = existing
        )

        assertEquals("UTF-8", result.detectedEncoding)
        assertTrue(result.isTransposed)
        assertEquals(3, result.events.size)
        assertTrue(result.events[0].selectedByDefault)
        assertFalse(result.events[1].selectedByDefault) // 日付ありでも「配車」は既定 OFF
        assertTrue(result.events[2].selectedByDefault)
        assertEquals(50L, result.events[0].matchedExistingRecordId)

        val selectedIndices = result.events.filter { it.selectedByDefault }.map { it.index }.toSet()
        val mappings = result.members.associate { it.index to it.defaultMapping }
        val built = ChouseisanCsvImporter.buildRecordsToSave(
            parseResult = result,
            selectedEventIndices = selectedIndices,
            memberMappings = mappings,
            teamId = 1L,
            seasonId = 100L,
            divisionIds = listOf(10L),
            existingRecords = existing
        )

        assertEquals(2, built.size)
        // 既存レコードは上書きマージされ、既存メモや他選手の状態を維持
        val updated = built[0]
        assertEquals(50L, updated.id)
        assertEquals(AttendanceStatus.PRESENT, updated.playerStatuses[1L])
        assertEquals(AttendanceStatus.ABSENT, updated.playerStatuses[2L])
        assertEquals(AttendanceStatus.PRESENT, updated.playerStatuses[3L])
        assertEquals("既存メモ", updated.playerNotes[1L])

        // 新規レコード
        val created = built[1]
        assertEquals(0L, created.id)
        assertEquals("2026-11-30", created.date)
        assertEquals("練習試合", created.title)
        assertEquals(listOf(10L), created.divisionIds)
        assertEquals(AttendanceStatus.ABSENT, created.playerStatuses[1L])
        assertEquals(AttendanceStatus.PRESENT, created.playerStatuses[2L])
    }

    @Test
    fun parseCsvRows_handlesQuotedNewlinesAndEscapedQuotes() {
        val text = "日程,\"山田\"\"太郎\"\"\"\n\"11/28(土)\n出欠\",○"
        val rows = ChouseisanCsvImporter.parseCsvRows(text)
        assertEquals(2, rows.size)
        assertEquals("山田\"太郎\"", rows[0][1])
        assertEquals("11/28(土)\n出欠", rows[1][0])
    }

    @Test
    fun parseStatusSymbol_treatsTriangleAsPresentAndBlankAsUndecided() {
        assertEquals(AttendanceStatus.PRESENT, ChouseisanCsvImporter.parseStatusSymbol("○"))
        assertEquals(AttendanceStatus.PRESENT, ChouseisanCsvImporter.parseStatusSymbol("△"))
        assertEquals(AttendanceStatus.PRESENT, ChouseisanCsvImporter.parseStatusSymbol("▲"))
        assertEquals(AttendanceStatus.ABSENT, ChouseisanCsvImporter.parseStatusSymbol("×"))
        assertEquals(AttendanceStatus.UNDECIDED, ChouseisanCsvImporter.parseStatusSymbol(""))
        assertEquals(AttendanceStatus.UNDECIDED, ChouseisanCsvImporter.parseStatusSymbol("-"))
    }

    @Test
    fun parseCsv_prioritizesSavedAliasesAndFallbacksWhenTargetMissing() {
        val csvText = buildString {
            appendLine("日程,5年_たろうくん,6年_山田太郎,未登録_スキップ")
            appendLine("11/28(土) 出欠,△,○,×")
        }
        val savedAliases = listOf(
            // 5年_たろうくん は手動で佐藤次郎(id=2L)へ紐づけた記憶
            AttendanceImportAlias(
                teamId = 1L,
                normalizedSourceName = ChouseisanCsvImporter.normalizeAliasKey("5年_たろうくん"),
                targetType = AttendanceImportAliasTargetType.PLAYER,
                targetId = 2L
            ),
            // 存在しない選手ID(999L)のエイリアスは通常名寄せ（山田太郎=1L）へフォールバック
            AttendanceImportAlias(
                teamId = 1L,
                normalizedSourceName = ChouseisanCsvImporter.normalizeAliasKey("6年_山田太郎"),
                targetType = AttendanceImportAliasTargetType.PLAYER,
                targetId = 999L
            )
        )

        val result = ChouseisanCsvImporter.parseCsv(
            bytes = csvText.toByteArray(Charsets.UTF_8),
            defaultYear = 2026,
            eligiblePlayers = players,
            eligibleCoaches = coaches,
            savedAliases = savedAliases
        )

        assertEquals(
            ChouseisanCsvImporter.MemberMapping.PlayerTarget(2L),
            result.members[0].defaultMapping
        )
        assertEquals(
            ChouseisanCsvImporter.MatchConfidence.SAVED_ALIAS,
            result.members[0].confidence
        )
        assertEquals(
            ChouseisanCsvImporter.MemberMapping.PlayerTarget(1L),
            result.members[1].defaultMapping
        )
        assertEquals(
            ChouseisanCsvImporter.MatchConfidence.EXACT_PLAYER,
            result.members[1].confidence
        )
        // △ が参加として読み込まれている
        assertEquals(AttendanceStatus.PRESENT, result.events[0].statusesByColumn[0])

        val mappings = mapOf(
            0 to ChouseisanCsvImporter.MemberMapping.PlayerTarget(2L),
            1 to ChouseisanCsvImporter.MemberMapping.PlayerTarget(1L),
            2 to ChouseisanCsvImporter.MemberMapping.Skip
        )
        val aliasesToSave = ChouseisanCsvImporter.buildAliasesToSave(result, mappings, teamId = 1L)
        assertEquals(2, aliasesToSave.size)
        assertEquals("5年_たろうくん", aliasesToSave[0].normalizedSourceName)
        assertEquals(2L, aliasesToSave[0].targetId)
    }

    @Test
    fun buildRecordsToSave_appendsCommentsToNotesOnlyForTriangleStatus() {
        // 標準向き: 6年_山田太郎は○(コメント有), 5年_佐藤次郎は△(コメント有), コーチ_鈴木は△(コメント有)
        val csvText = buildString {
            appendLine("日程,6年_山田太郎,5年_佐藤次郎,コーチ_鈴木")
            appendLine("11/28(土) 出欠,○,△,△")
            appendLine("コメント,朝から参加,10時頃合流します,午後から遅れて参加")
        }
        val result = ChouseisanCsvImporter.parseCsv(
            bytes = csvText.toByteArray(Charsets.UTF_8),
            defaultYear = 2026,
            eligiblePlayers = players,
            eligibleCoaches = coaches
        )
        val existing = listOf(
            AttendanceRecord(
                id = 80L,
                teamId = 1L,
                date = "2026-11-28",
                title = "出欠",
                playerNotes = mapOf(2L to "既存メモ")
            )
        )
        val built = ChouseisanCsvImporter.buildRecordsToSave(
            parseResult = result,
            selectedEventIndices = setOf(0),
            memberMappings = emptyMap(),
            teamId = 1L,
            seasonId = null,
            divisionIds = emptyList(),
            existingRecords = existing
        )

        assertEquals(1, built.size)
        val saved = built.first()
        // ○の山田太郎にはコメント追記されない
        assertEquals(null, saved.playerNotes[1L])
        // △の佐藤次郎には既存メモに " / " で追記される
        assertEquals("既存メモ / 10時頃合流します", saved.playerNotes[2L])
        // △の鈴木コーチには coachNotes へ追記される
        assertEquals("午後から遅れて参加", saved.coachNotes[11L])

        // 同じコメントを再度マージしても重複追記されないこと
        val builtAgain = ChouseisanCsvImporter.buildRecordsToSave(
            parseResult = result,
            selectedEventIndices = setOf(0),
            memberMappings = emptyMap(),
            teamId = 1L,
            seasonId = null,
            divisionIds = emptyList(),
            existingRecords = listOf(saved)
        )
        assertEquals("既存メモ / 10時頃合流します", builtAgain.first().playerNotes[2L])
        assertEquals("午後から遅れて参加", builtAgain.first().coachNotes[11L])
    }

    @Test
    fun buildRecordsToSave_transposedOrientationAppendsTriangleComment() {
        val csvText = buildString {
            appendLine("メンバー,11/28(土) 出欠,コメント")
            appendLine("6年_山田太郎,▲,早退の可能性あり")
            appendLine("5年_佐藤次郎,×,体調不良")
        }
        val result = ChouseisanCsvImporter.parseCsv(
            bytes = csvText.toByteArray(Charsets.UTF_8),
            defaultYear = 2026,
            eligiblePlayers = players,
            eligibleCoaches = coaches
        )
        assertTrue(result.isTransposed)
        val built = ChouseisanCsvImporter.buildRecordsToSave(
            parseResult = result,
            selectedEventIndices = setOf(0),
            memberMappings = emptyMap(),
            teamId = 1L,
            seasonId = null,
            divisionIds = emptyList(),
            existingRecords = emptyList()
        )
        val saved = built.first()
        assertEquals(AttendanceStatus.PRESENT, saved.playerStatuses[1L])
        assertEquals("早退の可能性あり", saved.playerNotes[1L])
        assertEquals(AttendanceStatus.ABSENT, saved.playerStatuses[2L])
        assertEquals(null, saved.playerNotes[2L])
    }

    @Test
    fun buildRecordsToSave_preventsDuplicateExistingIdAndFiltersByTeamId() {
        val csvText = buildString {
            appendLine("日程,6年_山田太郎")
            appendLine("11/28(土) 午前練習,○")
            appendLine("11/28(土) 午後試合,×")
        }
        val result = ChouseisanCsvImporter.parseCsv(
            bytes = csvText.toByteArray(Charsets.UTF_8),
            defaultYear = 2026,
            eligiblePlayers = players,
            eligibleCoaches = coaches
        )
        val existing = listOf(
            // 別チームの同日レコードはマッチしないこと
            AttendanceRecord(id = 99L, teamId = 2L, date = "2026-11-28", title = "午前練習"),
            // 自チームの同日レコード（タイトル違い1件のみ）→ CSV側が同日2件のためフォールバックしない
            AttendanceRecord(id = 50L, teamId = 1L, date = "2026-11-28", title = "既存イベント")
        )

        val built = ChouseisanCsvImporter.buildRecordsToSave(
            parseResult = result,
            selectedEventIndices = setOf(0, 1),
            memberMappings = emptyMap(),
            teamId = 1L,
            seasonId = null,
            divisionIds = emptyList(),
            existingRecords = existing
        )

        assertEquals(2, built.size)
        assertEquals(0L, built[0].id)
        assertEquals(0L, built[1].id)

        // 同名イベントが2行あっても同じ既存IDが2回使われないこと
        val dupCsv = buildString {
            appendLine("日程,6年_山田太郎")
            appendLine("11/28(土) 午前練習,○")
            appendLine("11/28(土) 午前練習,×")
        }
        val dupResult = ChouseisanCsvImporter.parseCsv(
            bytes = dupCsv.toByteArray(Charsets.UTF_8),
            defaultYear = 2026,
            eligiblePlayers = players,
            eligibleCoaches = coaches
        )
        val sameTeamExisting = listOf(
            AttendanceRecord(id = 60L, teamId = 1L, date = "2026-11-28", title = "午前練習")
        )
        val dupBuilt = ChouseisanCsvImporter.buildRecordsToSave(
            parseResult = dupResult,
            selectedEventIndices = setOf(0, 1),
            memberMappings = emptyMap(),
            teamId = 1L,
            seasonId = null,
            divisionIds = emptyList(),
            existingRecords = sameTeamExisting
        )
        assertEquals(2, dupBuilt.size)
        assertEquals(60L, dupBuilt[0].id)
        assertEquals(0L, dupBuilt[1].id)
    }

    @Test
    fun parseCsv_yearRolloverFromDecemberToJanuaryIncrementsYear() {
        val csvText = buildString {
            appendLine("日程,6年_山田太郎")
            appendLine("12/20(日) 練習,○")
            appendLine("1/10(日) 初練習,○")
            appendLine("1月17日(日) 練習試合,×")
        }
        val result = ChouseisanCsvImporter.parseCsv(
            bytes = csvText.toByteArray(Charsets.UTF_8),
            defaultYear = 2026,
            eligiblePlayers = players,
            eligibleCoaches = coaches
        )

        assertEquals(3, result.events.size)
        assertEquals("2026-12-20", result.events[0].date)
        assertEquals("2027-01-10", result.events[1].date)
        assertEquals("2027-01-17", result.events[2].date)
    }

    @Test
    fun splitGradeAndName_doesNotMisidentifyTwoDigitUniformNumberAsGrade() {
        val (grade10, name10, _) = ChouseisanCsvImporter.splitGradeAndName("10_山田")
        val (grade23, name23, _) = ChouseisanCsvImporter.splitGradeAndName("23_佐藤")
        val (grade6, name6, _) = ChouseisanCsvImporter.splitGradeAndName("6_田中")

        assertEquals(null, grade10)
        assertEquals("山田", name10)
        assertEquals(null, grade23)
        assertEquals("佐藤", name23)
        assertEquals("6年", grade6)
        assertEquals("田中", name6)
    }

    @Test
    fun buildRecordsToSave_removesGuestWhenMarkedAbsent() {
        val csvText = buildString {
            appendLine("日程,体験ゲスト")
            appendLine("11/28(土) 練習,×")
        }
        val result = ChouseisanCsvImporter.parseCsv(
            bytes = csvText.toByteArray(Charsets.UTF_8),
            defaultYear = 2026,
            eligiblePlayers = players,
            eligibleCoaches = coaches
        )
        val existing = listOf(
            AttendanceRecord(
                id = 70L,
                teamId = 1L,
                date = "2026-11-28",
                title = "練習",
                guestPlayerNames = listOf("体験ゲスト", "別ゲスト")
            )
        )
        val built = ChouseisanCsvImporter.buildRecordsToSave(
            parseResult = result,
            selectedEventIndices = setOf(0),
            memberMappings = mapOf(0 to ChouseisanCsvImporter.MemberMapping.GuestTarget("体験ゲスト")),
            teamId = 1L,
            seasonId = null,
            divisionIds = emptyList(),
            existingRecords = existing
        )

        assertEquals(1, built.size)
        assertEquals(listOf("別ゲスト"), built.first().guestPlayerNames)
    }

    @Test
    fun parseCsv_rejectsInvalidCalendarDates() {
        val csvText = buildString {
            appendLine("日程,山田")
            appendLine("2026/02/29(日) 練習,○")
            appendLine("2026/09/31(木) 練習,○")
            appendLine("2024/02/29(木) うるう年練習,○")
        }
        val result = ChouseisanCsvImporter.parseCsv(
            bytes = csvText.toByteArray(Charsets.UTF_8),
            defaultYear = 2026,
            eligiblePlayers = players,
            eligibleCoaches = coaches
        )
        assertEquals(3, result.events.size)
        assertFalse(result.events[0].hasExplicitDate)
        assertFalse(result.events[1].hasExplicitDate)
        assertTrue(result.events[2].hasExplicitDate)
        assertEquals("2024-02-29", result.events[2].date)
    }

    @Test
    fun parseStatusSymbol_doesNotMisclassifyPositiveParticipationWordsAsAbsent() {
        assertEquals(AttendanceStatus.PRESENT, ChouseisanCsvImporter.parseStatusSymbol("参加できます"))
        assertEquals(AttendanceStatus.PRESENT, ChouseisanCsvImporter.parseStatusSymbol("出席出来ます"))
        assertEquals(AttendanceStatus.PRESENT, ChouseisanCsvImporter.parseStatusSymbol("参加(遅刻なし)"))
        assertEquals(AttendanceStatus.ABSENT, ChouseisanCsvImporter.parseStatusSymbol("参加できません"))
        assertEquals(AttendanceStatus.ABSENT, ChouseisanCsvImporter.parseStatusSymbol("出席出来ない"))
        assertEquals(AttendanceStatus.ABSENT, ChouseisanCsvImporter.parseStatusSymbol("参加なし"))
        assertEquals(AttendanceStatus.ABSENT, ChouseisanCsvImporter.parseStatusSymbol("参加できず"))
        assertEquals(AttendanceStatus.ABSENT, ChouseisanCsvImporter.parseStatusSymbol("参加できなさそう"))
        assertEquals(AttendanceStatus.ABSENT, ChouseisanCsvImporter.parseStatusSymbol("参加しない"))
        assertEquals(AttendanceStatus.ABSENT, ChouseisanCsvImporter.parseStatusSymbol("参加しません"))
        assertEquals(AttendanceStatus.ABSENT, ChouseisanCsvImporter.parseStatusSymbol("参加せず"))
        assertEquals(AttendanceStatus.ABSENT, ChouseisanCsvImporter.parseStatusSymbol("参加むり"))
    }

    @Test
    fun parseStatusSymbol_treatsPartialAttendanceAsPresent_andWarnsUnclosedQuote() {
        assertEquals(AttendanceStatus.PRESENT, ChouseisanCsvImporter.parseStatusSymbol("午前欠席・午後参加"))
        assertEquals(AttendanceStatus.PRESENT, ChouseisanCsvImporter.parseStatusSymbol("参加（午前欠）"))

        val unclosedCsv = "日程,山田\n5/1,\"○".toByteArray(Charsets.UTF_8)
        val parsed = ChouseisanCsvImporter.parseCsv(
            bytes = unclosedCsv,
            eligiblePlayers = emptyList(),
            eligibleCoaches = emptyList()
        )
        assertTrue(parsed.warnings.any { it.contains("引用符") })
    }

    @Test
    fun parseStatusSymbol_prioritizesUndecidedOverPartialParticipation() {
        assertEquals(AttendanceStatus.UNDECIDED, ChouseisanCsvImporter.parseStatusSymbol("参加予定（午前・午後とも未定）"))
        assertEquals(AttendanceStatus.UNDECIDED, ChouseisanCsvImporter.parseStatusSymbol("参加（午前・午後・調整中）"))
    }

    @Test
    fun parseStatusSymbol_prioritizesExplicitAbsentPrefixOverUndecided() {
        assertEquals(AttendanceStatus.ABSENT, ChouseisanCsvImporter.parseStatusSymbol("参加不可（詳細未定）"))
        assertEquals(AttendanceStatus.ABSENT, ChouseisanCsvImporter.parseStatusSymbol("出席NG（調整中）"))
        assertEquals(AttendanceStatus.ABSENT, ChouseisanCsvImporter.parseStatusSymbol("参加出来ません（調整中）"))
        assertEquals(AttendanceStatus.ABSENT, ChouseisanCsvImporter.parseStatusSymbol("参加できない（未定）"))
        assertEquals(AttendanceStatus.ABSENT, ChouseisanCsvImporter.parseStatusSymbol("出席出来ません（未定）"))
        assertEquals(AttendanceStatus.ABSENT, ChouseisanCsvImporter.parseStatusSymbol("出席できない（未定）"))
    }

    @Test
    fun parseCsv_handlesBomAndBlankLinesSafely() {
        val csv = "\uFEFF練習日程\n\n日程,6/1(土),6/2(日)\n\n山田太郎,○,×\n\n"
        val result = ChouseisanCsvImporter.parseCsv(
            bytes = csv.toByteArray(Charsets.UTF_8),
            defaultYear = 2026,
            eligiblePlayers = listOf(
                Player(id = 1L, teamId = 10L, name = "山田太郎", kana = "", defaultUniformNumber = 1, throwBat = "右投右打", defaultPosition = "投手")
            ),
            eligibleCoaches = emptyList()
        )
        assertTrue(result.events.isNotEmpty())
        assertTrue(result.members.any { it.rawName == "山田太郎" })
    }
}
