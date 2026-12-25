package com.example.baseballscoresheet.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class PracticeMatchMessageBuilderTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun formatDateWithWeekday_formatsValidIsoDateAndFallsBackOnInvalid() {
        assertEquals("2026年5月10日(日)", PracticeMatchMessageBuilder.formatDateWithWeekday("2026-05-10"))
        assertEquals("2026年5月11日(月)", PracticeMatchMessageBuilder.formatDateWithWeekday("2026-05-11"))
        assertEquals("", PracticeMatchMessageBuilder.formatDateWithWeekday("  "))
        assertEquals("5月中旬", PracticeMatchMessageBuilder.formatDateWithWeekday("5月中旬"))
    }

    @Test
    fun render_allBuiltInTemplates_generateExpectedContent() {
        val settings = PracticeMatchContactSettings(
            defaultGreeting = "いつも大変お世話になっております。",
            defaultSignature = "青葉サンダース 試合担当 佐藤",
            defaultBallRule = "J号球 2球出し",
            defaultUmpireRule = "審判相互（主審ホーム）",
            defaultUniformNote = "試合用ユニフォーム（白）",
            defaultBelongingsNote = "グローブ・バット・水筒・弁当"
        )
        val input = PracticeMatchMessageInput(
            myTeamName = "青葉サンダース",
            opponentTeamName = "緑ヶ丘ベアーズ",
            date = "2026-05-10",
            candidateDatesText = "5/10(日)午前 または 5/17(日)午後",
            startTime = "10:00",
            arrivalTime = "09:00",
            meetingTime = "08:15",
            meetingPlace = "青葉小正門",
            venueName = "河川敷A面",
            venueMemo = "第2駐車場（各チーム5台まで）",
            gameCount = "2試合",
            attendanceSummary = "選手12名・指導者4名",
            dispatchSummary = "配車 2台\n・田中車（運転：田中父） 乗車：太郎・花子",
            extraNote = "雨天時は当日7時に判断します"
        )

        val requestTemplate = PracticeMatchMessageBuilder.builtInTemplateById(
            PracticeMatchTemplateType.OPPONENT_REQUEST.id
        )
        assertNotNull(requestTemplate)
        val requestMsg = PracticeMatchMessageBuilder.render(
            template = requestTemplate ?: error("missing request template"),
            input = input,
            settings = settings
        )
        assertTrue(requestMsg.contains("緑ヶ丘ベアーズ 関係者様"))
        assertTrue(requestMsg.contains("青葉サンダースです。"))
        assertTrue(requestMsg.contains("2026年5月10日(日)"))
        assertTrue(requestMsg.contains("J号球 2球出し"))
        assertTrue(requestMsg.contains("審判相互（主審ホーム）"))
        assertTrue(requestMsg.contains("青葉サンダース 試合担当 佐藤"))

        val scheduleTemplate = PracticeMatchMessageBuilder.builtInTemplateById(
            PracticeMatchTemplateType.OPPONENT_SCHEDULE.id
        )
        val scheduleMsg = PracticeMatchMessageBuilder.render(
            template = scheduleTemplate ?: error("missing schedule template"),
            input = input,
            settings = settings
        )
        assertTrue(scheduleMsg.contains("試合開始予定：10:00"))
        assertTrue(scheduleMsg.contains("5/10(日)午前 または 5/17(日)午後"))

        val finalCheckTemplate = PracticeMatchMessageBuilder.builtInTemplateById(
            PracticeMatchTemplateType.OPPONENT_FINAL_CHECK.id
        )
        val finalCheckMsg = PracticeMatchMessageBuilder.render(
            template = finalCheckTemplate ?: error("missing final check template"),
            input = input,
            settings = settings
        )
        assertTrue(finalCheckMsg.contains("到着予定：09:00"))
        assertTrue(finalCheckMsg.contains("住所/駐車場：第2駐車場（各チーム5台まで）"))
        assertTrue(finalCheckMsg.contains("参加予定：選手12名・指導者4名"))

        val thanksTemplate = PracticeMatchMessageBuilder.builtInTemplateById(
            PracticeMatchTemplateType.OPPONENT_THANKS.id
        )
        val thanksMsg = PracticeMatchMessageBuilder.render(
            template = thanksTemplate ?: error("missing thanks template"),
            input = input,
            settings = settings
        )
        assertTrue(thanksMsg.contains("誠にありがとうございました"))
        assertTrue(thanksMsg.contains("河川敷A面"))

        val parentsTemplate = PracticeMatchMessageBuilder.builtInTemplateById(
            PracticeMatchTemplateType.PARENTS_GUIDE.id
        )
        val parentsMsg = PracticeMatchMessageBuilder.render(
            template = parentsTemplate ?: error("missing parents template"),
            input = input,
            settings = settings
        )
        assertTrue(parentsMsg.contains("【練習試合のご案内】"))
        assertTrue(parentsMsg.contains("集合時間：08:15"))
        assertTrue(parentsMsg.contains("集合場所：青葉小正門"))
        assertTrue(parentsMsg.contains("ユニフォーム：試合用ユニフォーム（白）"))
        assertTrue(parentsMsg.contains("持ち物：グローブ・バット・水筒・弁当"))
        assertTrue(parentsMsg.contains("田中車（運転：田中父）"))
    }

    @Test
    fun render_omitsEmptyOptionalLinesAndEmptyDispatchHeading() {
        val parentsTemplate = PracticeMatchMessageBuilder.builtInTemplateById(
            PracticeMatchTemplateType.PARENTS_GUIDE.id
        ) ?: error("missing parents template")

        val msg = PracticeMatchMessageBuilder.render(
            template = parentsTemplate,
            input = PracticeMatchMessageInput(
                myTeamName = "青葉サンダース",
                opponentTeamName = "緑ヶ丘ベアーズ",
                date = "2026-05-10",
                venueName = "市民球場"
            ),
            settings = PracticeMatchContactSettings()
        )
        assertFalse(msg.contains("■ 住所・駐車場："))
        assertFalse(msg.contains("■ 出欠状況："))
        assertFalse(msg.contains("■ 配車メモ："))
        assertFalse(msg.contains("■ 連絡事項："))
        assertTrue(msg.contains("■ 会場：市民球場"))
    }

    @Test
    fun applyDispatchAndAttendanceAndPractice_insertsMasterDataAccurately() {
        val players = listOf(
            Player(id = 1L, teamId = 1L, name = "山田太郎", kana = "やまだたろう", defaultUniformNumber = 1, throwBat = "右投右打", grade = "6年"),
            Player(id = 2L, teamId = 1L, name = "鈴木次郎", kana = "すずきじろう", defaultUniformNumber = 2, throwBat = "右投左打", grade = "5年"),
            Player(id = 3L, teamId = 1L, name = "佐藤三郎", kana = "さとうさぶろう", defaultUniformNumber = 3, throwBat = "左投左打", grade = "5年")
        )
        val coaches = listOf(
            Coach(id = 10L, teamId = 1L, name = "高橋監督", role = "監督")
        )
        val attendanceRecord = AttendanceRecord(
            id = 100L,
            teamId = 1L,
            date = "2026-05-10",
            title = "練習試合",
            playerStatuses = mapOf(
                1L to AttendanceStatus.PRESENT,
                2L to AttendanceStatus.PRESENT,
                3L to AttendanceStatus.UNDECIDED
            ),
            coachStatuses = mapOf(10L to AttendanceStatus.PRESENT),
            guestPlayerNames = listOf("体験花子")
        )
        val dispatchPlan = DispatchPlan(
            id = 200L,
            teamId = 1L,
            date = "2026-05-10",
            title = "緑ヶ丘戦配車",
            destination = "河川敷A面",
            meetingTime = "08:00",
            meetingPlace = "青葉小正門",
            note = "高速代は後日精算",
            assignments = listOf(
                VehicleAssignment(
                    vehicleId = 1L,
                    vehicleName = "田中車",
                    driverName = "田中父",
                    hasLuggage = true,
                    parkingType = ParkingType.VENUE,
                    parkingMemo = "東口ゲートから入場",
                    playerIds = listOf(1L, 2L),
                    coachIds = listOf(10L)
                )
            ),
            selfArrivalPlayerIds = listOf(3L)
        )
        val practicePlan = PracticePlan(
            id = 300L,
            teamId = 1L,
            date = "2026-05-17",
            title = "午前練習試合",
            startTime = "09:30",
            location = "市民球場"
        )
        val settings = PracticeMatchContactSettings(
            venueNotes = mapOf(
                "河川敷A面" to "住所：〇〇市1-2-3",
                "市民球場" to "北側駐車場を利用"
            )
        )

        val afterDispatch = PracticeMatchMessageBuilder.applyDispatchPlan(
            current = PracticeMatchMessageInput(),
            plan = dispatchPlan,
            playersById = players.associateBy { it.id },
            coachesById = coaches.associateBy { it.id },
            settings = settings
        )
        assertEquals("2026-05-10", afterDispatch.date)
        assertEquals("08:00", afterDispatch.meetingTime)
        assertEquals("青葉小正門", afterDispatch.meetingPlace)
        assertEquals("河川敷A面", afterDispatch.venueName)
        assertTrue(afterDispatch.venueMemo.contains("住所：〇〇市1-2-3"))
        assertTrue(afterDispatch.venueMemo.contains("会場P 東口ゲートから入場"))
        assertTrue(afterDispatch.dispatchSummary.contains("配車 1台"))
        assertTrue(afterDispatch.dispatchSummary.contains("田中車（運転：田中父）"))
        assertTrue(afterDispatch.dispatchSummary.contains("山田太郎・鈴木次郎"))
        assertTrue(afterDispatch.dispatchSummary.contains("現地集合：佐藤三郎"))
        assertTrue(afterDispatch.dispatchSummary.contains("高速代は後日精算"))

        val afterAttendance = PracticeMatchMessageBuilder.applyAttendanceRecord(
            current = afterDispatch,
            record = attendanceRecord,
            players = players,
            seasonPlayers = emptyList(),
            coaches = coaches,
            seasonCoaches = emptyList()
        )
        assertEquals("選手2名・体験1名・指導者1名（未定 選手1名）", afterAttendance.attendanceSummary)

        val afterPractice = PracticeMatchMessageBuilder.applyPracticePlan(
            current = PracticeMatchMessageInput(),
            plan = practicePlan,
            settings = settings
        )
        assertEquals("2026-05-17", afterPractice.date)
        assertEquals("09:30", afterPractice.startTime)
        assertEquals("市民球場", afterPractice.venueName)
        assertEquals("北側駐車場を利用", afterPractice.venueMemo)
    }

    @Test
    fun resolveTemplates_supportsBuiltInOverrideAndCustomAddition() {
        val overrideRequest = PracticeMatchMessageTemplate(
            id = PracticeMatchTemplateType.OPPONENT_REQUEST.id,
            name = "申し込み（自チーム版）",
            audience = MessageAudience.OPPONENT,
            bodyTemplate = "カスタム本文 {{my_team}} vs {{opponent_team}}"
        )
        val rainCancel = PracticeMatchMessageTemplate(
            id = "custom_rain",
            name = "雨天中止連絡",
            audience = MessageAudience.OPPONENT,
            bodyTemplate = "{{opponent_team}} 関係者様\n雨天中止のご連絡です。\n{{signature}}"
        )
        val settings = PracticeMatchContactSettings(
            customTemplates = listOf(overrideRequest, rainCancel)
        )

        val opponentTemplates = PracticeMatchMessageBuilder.resolveTemplates(settings, MessageAudience.OPPONENT)
        assertEquals(5, opponentTemplates.size)
        val first = opponentTemplates.first()
        assertEquals("申し込み（自チーム版）", first.name)
        assertTrue(first.isBuiltInOverride)
        assertEquals("rain", if (opponentTemplates.last().id == "custom_rain") "rain" else "other")

        val rendered = PracticeMatchMessageBuilder.render(
            template = opponentTemplates.last(),
            input = PracticeMatchMessageInput(myTeamName = "青葉", opponentTeamName = "緑ヶ丘")
        )
        assertTrue(rendered.contains("緑ヶ丘 関係者様"))
        assertTrue(rendered.contains("雨天中止のご連絡です。"))
    }

    @Test
    fun jsonBackwardCompatibility_decodesLegacySettingsAndBackupAndPersistsNewSettings() {
        // 旧形式 JSON（practiceMatchContactSettings フィールドが存在しない）
        val legacySettingsJson = """{"themeMode":"DARK","defaultSheetInnings":7,"savedLocations":["市民球場"]}"""
        val decodedSettings = json.decodeFromString<AppSettings>(legacySettingsJson)
        assertEquals(ThemeMode.DARK, decodedSettings.themeMode)
        assertEquals(PracticeMatchContactSettings.DEFAULT_BALL_RULE, decodedSettings.practiceMatchContactSettings.defaultBallRule)
        assertTrue(decodedSettings.practiceMatchContactSettings.customTemplates.isEmpty())

        // 旧形式バックアップ JSON
        val legacyBackupJson = """{"formatVersion":1,"appSettings":{"themeMode":"LIGHT"}}"""
        val decodedBackup = BackupCodec.decode(legacyBackupJson)
        assertNotNull(decodedBackup)
        assertEquals(
            PracticeMatchContactSettings.DEFAULT_UMPIRE_RULE,
            decodedBackup?.appSettings?.practiceMatchContactSettings?.defaultUmpireRule
        )

        // 新形式の往復シリアライズ＆リポジトリ永続化
        val tempDir = Files.createTempDirectory("msg_builder_test").toFile()
        try {
            val repo = DefaultDataRepository(
                baseDir = tempDir,
                ioDispatcher = Dispatchers.Unconfined
            )
            val customSettings = PracticeMatchContactSettings(
                defaultGreeting = "お世話になります。",
                defaultSignature = "青葉サンダース 担当",
                defaultBallRule = "J号球 2球",
                venueNotes = mapOf("河川敷A面" to "駐車5台まで"),
                customTemplates = listOf(
                    PracticeMatchMessageTemplate(
                        id = "custom_1",
                        name = "独自テンプレ",
                        audience = MessageAudience.PARENTS,
                        bodyTemplate = "独自 {{venue}}"
                    )
                )
            )
            runBlocking {
                repo.updatePracticeMatchContactSettings(customSettings)
            }
            val encoded = json.encodeToString(repo.appSettings.value)
            val reDecoded = json.decodeFromString<AppSettings>(encoded)
            assertEquals("お世話になります。", reDecoded.practiceMatchContactSettings.defaultGreeting)
            assertEquals("駐車5台まで", reDecoded.practiceMatchContactSettings.venueNotes["河川敷A面"])
            assertEquals(1, reDecoded.practiceMatchContactSettings.customTemplates.size)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
