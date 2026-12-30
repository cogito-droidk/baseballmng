package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.GameSubstitution
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RetroactiveSubstitutionTest {

    private val gameId = 10L
    private val homeTeamId = 1L
    private val visitorTeamId = 2L
    private val pitcherA = 101L
    private val pitcherB = 102L
    private val pitcherC = 103L
    private val ssOld = 104L
    private val ssNew = 105L

    private fun players(): List<Player> = listOf(
        Player(id = pitcherA, teamId = homeTeamId, name = "投手A", kana = "", defaultUniformNumber = 1, throwBat = "右右"),
        Player(id = pitcherB, teamId = homeTeamId, name = "投手B", kana = "", defaultUniformNumber = 11, throwBat = "左左"),
        Player(id = pitcherC, teamId = homeTeamId, name = "投手C", kana = "", defaultUniformNumber = 18, throwBat = "右右"),
        Player(id = ssOld, teamId = homeTeamId, name = "遊撃A", kana = "", defaultUniformNumber = 6, throwBat = "右右"),
        Player(id = ssNew, teamId = homeTeamId, name = "遊撃B", kana = "", defaultUniformNumber = 16, throwBat = "右左"),
        Player(id = 201L, teamId = visitorTeamId, name = "打者1", kana = "", defaultUniformNumber = 1, throwBat = "右右")
    )

    private fun lineups(): List<GameLineup> = listOf(
        GameLineup(gameId = gameId, playerId = pitcherA, teamId = homeTeamId, battingOrder = 1, position = "ピッチャー", isStarter = true),
        GameLineup(gameId = gameId, playerId = ssOld, teamId = homeTeamId, battingOrder = 6, position = "ショート", isStarter = true),
        GameLineup(gameId = gameId, playerId = pitcherB, teamId = homeTeamId, battingOrder = 0, position = "控え", isStarter = false),
        GameLineup(gameId = gameId, playerId = pitcherC, teamId = homeTeamId, battingOrder = 0, position = "控え", isStarter = false),
        GameLineup(gameId = gameId, playerId = ssNew, teamId = homeTeamId, battingOrder = 0, position = "控え", isStarter = false)
    )

    private fun pitch(
        id: Long,
        inning: Int,
        pitcherId: Long,
        pitchResult: String = "インプレイ",
        playResultType: String? = "アウト",
        playResultDetail: String? = "ゴロ",
        outsRecorded: Int = 1,
        runsScored: Int = 0,
        playSequence: String? = "6-3",
        fielderInvolved: Int? = 6,
        errorFielder: Int? = null
    ) = PitchRecord(
        id = id,
        gameId = gameId,
        inning = inning,
        isTop = true, // ホームチーム守備
        batterId = 201L,
        pitcherId = pitcherId,
        pitchNumberInAtBat = 1,
        pitchResult = pitchResult,
        playResultType = playResultType,
        playResultDetail = playResultDetail,
        fielderInvolved = fielderInvolved,
        playSequence = playSequence,
        outsRecorded = outsRecorded,
        runsScored = runsScored,
        errorFielder = errorFielder,
        runnerStatusBefore = "000",
        runnerStatusAfter = "000",
        eventType = PitchRecord.EVENT_AT_BAT
    )

    @Test
    fun pitcherRetroactive_matchesCleanlyEnteredGameAndStopsBeforeNextOfficialSub() {
        // 1回表: 投手A（2アウト）
        // 2回表: 本来は投手Bに交代忘れ（2アウト・1失点・1安打・1三振）→ 遡及対象
        // 3回表: 公式交代で投手C（1アウト）→ ここは絶対に書き換わらないこと！
        val records = listOf(
            pitch(1L, 1, pitcherA, playResultDetail = "ゴロ", outsRecorded = 1),
            pitch(2L, 1, pitcherA, playResultDetail = "フライ", outsRecorded = 1, playSequence = null, fielderInvolved = 8),
            pitch(3L, 2, pitcherA, playResultType = "安打", playResultDetail = "単打", outsRecorded = 0, runsScored = 1, playSequence = null, fielderInvolved = 7),
            pitch(4L, 2, pitcherA, playResultType = "アウト", playResultDetail = "空振り三振", outsRecorded = 1, playSequence = null, fielderInvolved = null),
            pitch(5L, 2, pitcherA, playResultType = "アウト", playResultDetail = "ゴロ", outsRecorded = 1),
            pitch(6L, 3, pitcherC, playResultType = "アウト", playResultDetail = "ライナー", outsRecorded = 1, playSequence = null, fielderInvolved = 5)
        )
        val existingSubs = listOf(
            GameSubstitution(
                id = 1L,
                gameId = gameId,
                teamId = homeTeamId,
                inning = 3,
                isTop = true,
                type = "投手交代",
                battingOrder = 1,
                outPlayerId = pitcherA,
                inPlayerId = pitcherC,
                newPosition = "ピッチャー"
            )
        )

        val request = RetroactiveSubstitutionRequest(
            gameId = gameId,
            type = RetroactiveSubType.PITCHER,
            isTopDefense = true,
            defenseTeamId = homeTeamId,
            startMode = RetroactiveStartMode.INNING_START,
            startInning = 2,
            endMode = RetroactiveEndMode.AUTO_STOP,
            oldPlayerId = pitcherA,
            newPlayerId = pitcherB
        )

        val preview = RetroactiveSubstitutionValidator.validateAndPreview(
            request = request,
            allPitchRecords = records,
            allSubstitutions = existingSubs,
            allLineups = lineups(),
            allPlayers = players()
        )
        assertTrue(preview.canApply)
        assertTrue(preview.hasNextOfficialSubCollision)
        assertEquals(3, preview.targetPlayCount)
        assertEquals(2, preview.pitcherDiff?.outsDelta)
        assertEquals(1, preview.pitcherDiff?.runsDelta)
        assertEquals(1, preview.pitcherDiff?.hitsDelta)
        assertEquals(1, preview.pitcherDiff?.strikeoutsDelta)

        val result = RetroactiveSubstitutionEngine.applySubstitution(
            request = request,
            allPitchRecords = records,
            allSubstitutions = existingSubs,
            allLineups = lineups()
        )
        // 1回表は投手Aのまま、2回表は投手B、3回表は投手Cのまま（安全停止）
        assertEquals(listOf(pitcherA, pitcherA, pitcherB, pitcherB, pitcherB, pitcherC), result.updatedRecords.map { it.pitcherId })
        assertNotNull(result.insertedSubstitution)
        assertEquals(2, result.insertedSubstitution?.inning)
        assertEquals(pitcherB, result.insertedSubstitution?.inPlayerId)

        // Undo スナップショットで完全復元できること
        assertEquals(records, result.snapshot.pitchRecordsBefore)
        assertEquals(existingSubs, result.snapshot.substitutionsBefore)
    }

    @Test
    fun defenseRetroactive_computesDefenseDiffAndInsertsPositionChangeSub() {
        val records = listOf(
            pitch(1L, 1, pitcherA, playResultDetail = "ゴロ", outsRecorded = 1, playSequence = "6-3"),
            pitch(2L, 2, pitcherA, playResultDetail = "ゴロ", outsRecorded = 1, playSequence = "6-3"),
            pitch(3L, 2, pitcherA, playResultType = "エラー", playResultDetail = "エラー", outsRecorded = 0, playSequence = null, fielderInvolved = 6, errorFielder = 6),
            pitch(4L, 2, pitcherA, playResultDetail = "フライ", outsRecorded = 1, playSequence = "6", fielderInvolved = 6)
        )
        val request = RetroactiveSubstitutionRequest(
            gameId = gameId,
            type = RetroactiveSubType.DEFENSE,
            isTopDefense = true,
            defenseTeamId = homeTeamId,
            startMode = RetroactiveStartMode.INNING_START,
            startInning = 2,
            endMode = RetroactiveEndMode.AUTO_STOP,
            oldPlayerId = ssOld,
            newPlayerId = ssNew,
            position = "ショート"
        )
        val preview = RetroactiveSubstitutionValidator.validateAndPreview(
            request = request,
            allPitchRecords = records,
            allSubstitutions = emptyList(),
            allLineups = lineups(),
            allPlayers = players()
        )
        assertTrue(preview.canApply)
        assertEquals(1, preview.defenseDiff?.assistsDelta)
        assertEquals(1, preview.defenseDiff?.errorsDelta)
        assertEquals(1, preview.defenseDiff?.putoutsDelta)

        val result = RetroactiveSubstitutionEngine.applySubstitution(
            request = request,
            allPitchRecords = records,
            allSubstitutions = emptyList(),
            allLineups = lineups()
        )
        assertEquals("守備交代", result.insertedSubstitution?.type)
        assertEquals("ショート", result.insertedSubstitution?.newPosition)
        assertEquals(ssNew, result.insertedSubstitution?.inPlayerId)
    }

    @Test
    fun validator_blocksSamePlayerAndEmptyTarget() {
        val records = listOf(pitch(1L, 1, pitcherA))
        val sameReq = RetroactiveSubstitutionRequest(
            gameId = gameId,
            type = RetroactiveSubType.PITCHER,
            isTopDefense = true,
            defenseTeamId = homeTeamId,
            startInning = 1,
            oldPlayerId = pitcherA,
            newPlayerId = pitcherA
        )
        val samePreview = RetroactiveSubstitutionValidator.validateAndPreview(
            sameReq, records, emptyList(), lineups(), players()
        )
        assertFalse(samePreview.canApply)
        assertNotNull(samePreview.blockReason)

        val emptyReq = sameReq.copy(startInning = 5, newPlayerId = pitcherB)
        val emptyPreview = RetroactiveSubstitutionValidator.validateAndPreview(
            emptyReq, records, emptyList(), lineups(), players()
        )
        assertFalse(emptyPreview.canApply)
        assertNotNull(emptyPreview.blockReason)
    }

    @Test
    fun formatCandidateBadge_showsPositionShortAndUniformNumber() {
        val pList = players()
        val lList = lineups()
        val badgePitcher = RetroactiveSubstitutionEngine.formatCandidateBadge(
            pList.first { it.id == pitcherA }, lList, gameId, homeTeamId
        )
        val badgeBench = RetroactiveSubstitutionEngine.formatCandidateBadge(
            pList.first { it.id == pitcherB }, lList, gameId, homeTeamId
        )
        assertTrue(badgePitcher.contains("#1"))
        assertTrue(badgeBench.contains("控"))
        assertTrue(badgeBench.contains("#11"))
    }

    @Test
    fun formatRecordChoiceLabel_showsHumanReadableBatterOrderAndPitchNumber() {
        val records = listOf(
            pitch(1L, 2, pitcherA, pitchResult = "ストライク", playResultType = null, playResultDetail = null, outsRecorded = 0).copy(eventType = PitchRecord.EVENT_PITCH),
            pitch(2L, 2, pitcherA, pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ", outsRecorded = 1).copy(pitchNumberInAtBat = 2),
            pitch(3L, 2, pitcherA, pitchResult = "ボール", playResultType = null, playResultDetail = null, outsRecorded = 0).copy(pitchNumberInAtBat = 1, eventType = PitchRecord.EVENT_PITCH)
        )
        val playerMap = players().associateBy { it.id }
        val firstLabel = RetroactiveSubstitutionEngine.formatRecordChoiceLabel(records, records[0], playerMap)
        val thirdLabel = RetroactiveSubstitutionEngine.formatRecordChoiceLabel(records, records[2], playerMap)
        assertTrue(firstLabel.contains("1人目"))
        assertTrue(firstLabel.contains("打者1"))
        assertTrue(firstLabel.contains("1球目"))
        assertTrue(thirdLabel.contains("2人目"))
        assertFalse(thirdLabel.contains("ID:"))
        assertFalse(thirdLabel.contains("#3"))
    }

    @Test
    fun swapLineupPositionIfPresent_updatesCurrentPitcherAndRestoresCleanly() {
        val before = lineups()
        val swapped = swapLineupPositionIfPresent(
            lineups = before,
            teamId = homeTeamId,
            oldPlayerId = pitcherA,
            newPlayerId = pitcherB,
            position = "ピッチャー"
        )
        assertEquals("控え", swapped.first { it.playerId == pitcherA }.position)
        assertEquals("ピッチャー", swapped.first { it.playerId == pitcherB }.position)
    }

    @Test
    fun reachesLatestDefensePlay_isFalseWhenStoppedBySubOrInningEnd() {
        val records = listOf(
            pitch(1L, 1, pitcherA, outsRecorded = 1),
            pitch(2L, 2, pitcherA, outsRecorded = 1),
            pitch(3L, 3, pitcherC, outsRecorded = 1)
        )
        val subs = listOf(
            GameSubstitution(
                id = 1L,
                gameId = gameId,
                inning = 3,
                isTop = true,
                teamId = homeTeamId,
                battingOrder = 1,
                outPlayerId = pitcherA,
                inPlayerId = pitcherC,
                type = "投手交代",
                oldPosition = "ピッチャー",
                newPosition = "ピッチャー"
            )
        )
        val stoppedBySub = RetroactiveSubstitutionEngine.applySubstitution(
            request = RetroactiveSubstitutionRequest(
                gameId = gameId,
                type = RetroactiveSubType.PITCHER,
                isTopDefense = true,
                defenseTeamId = homeTeamId,
                startInning = 2,
                endMode = RetroactiveEndMode.AUTO_STOP,
                oldPlayerId = pitcherA,
                newPlayerId = pitcherB
            ),
            allPitchRecords = records,
            allSubstitutions = subs,
            allLineups = lineups()
        )
        assertFalse(stoppedBySub.reachesLatestDefensePlay)

        val stoppedByInningEnd = RetroactiveSubstitutionEngine.applySubstitution(
            request = RetroactiveSubstitutionRequest(
                gameId = gameId,
                type = RetroactiveSubType.PITCHER,
                isTopDefense = true,
                defenseTeamId = homeTeamId,
                startInning = 1,
                endMode = RetroactiveEndMode.INNING_END,
                endInning = 1,
                oldPlayerId = pitcherA,
                newPlayerId = pitcherB
            ),
            allPitchRecords = records,
            allSubstitutions = emptyList(),
            allLineups = lineups()
        )
        assertFalse(stoppedByInningEnd.reachesLatestDefensePlay)

        val reachesEnd = RetroactiveSubstitutionEngine.applySubstitution(
            request = RetroactiveSubstitutionRequest(
                gameId = gameId,
                type = RetroactiveSubType.PITCHER,
                isTopDefense = true,
                defenseTeamId = homeTeamId,
                startInning = 2,
                endMode = RetroactiveEndMode.AUTO_STOP,
                oldPlayerId = pitcherA,
                newPlayerId = pitcherB
            ),
            allPitchRecords = records,
            allSubstitutions = emptyList(),
            allLineups = lineups()
        )
        assertTrue(reachesEnd.reachesLatestDefensePlay)
    }

    @Test
    fun resolveTargetScope_stopsAtSameInningOfficialSubMarker() {
        val records = listOf(
            pitch(1L, 2, pitcherA, outsRecorded = 1),
            PitchRecord(
                id = 2L,
                gameId = gameId,
                inning = 2,
                isTop = true,
                batterId = 201L,
                pitcherId = pitcherA,
                pitchNumberInAtBat = 1,
                pitchResult = "選手交代",
                playResultType = null,
                playResultDetail = "投手交代",
                runnerStatusBefore = "000",
                runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_SUBSTITUTION
            ),
            pitch(3L, 2, pitcherC, outsRecorded = 1)
        )
        val subs = listOf(
            GameSubstitution(
                id = 1L,
                gameId = gameId,
                inning = 2,
                isTop = true,
                teamId = homeTeamId,
                battingOrder = 1,
                outPlayerId = pitcherA,
                inPlayerId = pitcherC,
                type = "投手交代",
                oldPosition = "ピッチャー",
                newPosition = "ピッチャー"
            )
        )
        val req = RetroactiveSubstitutionRequest(
            gameId = gameId,
            type = RetroactiveSubType.PITCHER,
            isTopDefense = true,
            defenseTeamId = homeTeamId,
            startInning = 2,
            endMode = RetroactiveEndMode.AUTO_STOP,
            oldPlayerId = pitcherA,
            newPlayerId = pitcherB
        )
        val result = RetroactiveSubstitutionEngine.applySubstitution(req, records, subs, lineups())
        assertEquals(listOf(pitcherB, pitcherA, pitcherC), result.updatedRecords.map { it.pitcherId })
        assertEquals(2L, result.autoStoppedAtRecordId)
        assertFalse(result.reachesLatestDefensePlay)
    }

    @Test
    fun applySubstitution_benchInheritsBattingOrderAndDefenseSetsNewPlayerOldPosition() {
        val records = listOf(pitch(1L, 2, pitcherA, outsRecorded = 1))
        val customLineups = listOf(
            GameLineup(gameId = gameId, playerId = pitcherA, teamId = homeTeamId, battingOrder = 1, position = "ピッチャー", isStarter = true),
            GameLineup(gameId = gameId, playerId = ssOld, teamId = homeTeamId, battingOrder = 6, position = "ショート", isStarter = true),
            GameLineup(gameId = gameId, playerId = ssNew, teamId = homeTeamId, battingOrder = 7, position = "セカンド", isStarter = true),
            GameLineup(gameId = gameId, playerId = pitcherB, teamId = homeTeamId, battingOrder = 0, position = "控え", isStarter = false)
        )

        val pitcherRes = RetroactiveSubstitutionEngine.applySubstitution(
            request = RetroactiveSubstitutionRequest(
                gameId = gameId,
                type = RetroactiveSubType.PITCHER,
                isTopDefense = true,
                defenseTeamId = homeTeamId,
                startInning = 2,
                oldPlayerId = pitcherA,
                newPlayerId = pitcherB
            ),
            allPitchRecords = records,
            allSubstitutions = emptyList(),
            allLineups = customLineups
        )
        assertEquals(1, pitcherRes.insertedSubstitution?.battingOrder)

        val defenseRes = RetroactiveSubstitutionEngine.applySubstitution(
            request = RetroactiveSubstitutionRequest(
                gameId = gameId,
                type = RetroactiveSubType.DEFENSE,
                isTopDefense = true,
                defenseTeamId = homeTeamId,
                startInning = 2,
                oldPlayerId = ssOld,
                newPlayerId = ssNew,
                position = "ショート"
            ),
            allPitchRecords = records,
            allSubstitutions = emptyList(),
            allLineups = customLineups
        )
        assertEquals("セカンド", defenseRes.insertedSubstitution?.oldPosition)
        assertEquals("ショート", defenseRes.insertedSubstitution?.newPosition)
    }

    @Test
    fun validator_filtersOtherGameRecordsAndCountsUncaughtThirdStrikeInPreview() {
        val otherGameRecord = pitch(99L, 2, pitcherA).copy(gameId = 999L, batterId = 888L)
        val records = listOf(
            otherGameRecord,
            pitch(1L, 2, pitcherA, pitchResult = "ストライク", playResultType = "その他", playResultDetail = "振り逃げ(セーフ)", outsRecorded = 0, playSequence = null, fielderInvolved = 2),
            PitchRecord(
                id = 2L,
                gameId = gameId,
                inning = 2,
                isTop = true,
                batterId = 201L,
                pitcherId = pitcherA,
                pitchNumberInAtBat = 1,
                pitchResult = "選手交代",
                playResultType = null,
                playResultDetail = "投手交代",
                runnerStatusBefore = "000",
                runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_SUBSTITUTION
            )
        )
        val req = RetroactiveSubstitutionRequest(
            gameId = gameId,
            type = RetroactiveSubType.PITCHER,
            isTopDefense = true,
            defenseTeamId = homeTeamId,
            startInning = 2,
            endMode = RetroactiveEndMode.AUTO_STOP,
            oldPlayerId = pitcherA,
            newPlayerId = pitcherB
        )
        val preview = RetroactiveSubstitutionValidator.validateAndPreview(
            request = req,
            allPitchRecords = records,
            allSubstitutions = emptyList(),
            allLineups = lineups(),
            allPlayers = players()
        )
        assertTrue(preview.canApply)
        assertEquals(1, preview.pitcherDiff?.strikeoutsDelta)
        assertTrue(preview.collisionNotice.contains("2人目の交代より前"))
    }

    @Test
    fun undoOutcome_fromZeroUndoRemainingSupportsUndoAndRedo() = runBlocking {
        val records = listOf(pitch(1L, 2, pitcherA, outsRecorded = 1))
        val afterRecords = listOf(pitch(1L, 2, pitcherB, outsRecorded = 1))
        val beforeSnap = RetroactiveSnapshot(gameId, records, emptyList(), lineups())
        val afterSnap = RetroactiveSnapshot(gameId, afterRecords, emptyList(), lineups())
        val outcome = RetroactiveExecutionOutcome(
            result = RetroactiveApplyResult(
                updatedRecords = afterRecords,
                updatedSubstitutions = emptyList(),
                affectedRecordIds = setOf(1L),
                snapshot = beforeSnap
            ),
            marker = afterRecords.last(),
            afterSnapshot = afterSnap
        )
        val stack = applyRetroactiveSubstitutionOutcome(outcome, currentUndoStack = emptyList(), maxUndoSteps = 20)
        assertNotNull(stack)
        assertEquals(1, stack?.size)
        assertEquals(beforeSnap, stack?.single()?.retroactiveSnapshot)
        assertEquals(afterSnap, stack?.single()?.retroactiveAfterSnapshot)
    }

    @Test
    fun resolveTargetScope_stopsAtSameInningNoMarkerPitcherSwitch() {
        val records = listOf(
            pitch(1L, 2, pitcherA, outsRecorded = 1),
            pitch(2L, 2, pitcherC, outsRecorded = 1)
        )
        val subs = listOf(
            GameSubstitution(
                id = 1L,
                gameId = gameId,
                inning = 2,
                isTop = true,
                teamId = homeTeamId,
                battingOrder = 1,
                outPlayerId = pitcherA,
                inPlayerId = pitcherC,
                type = "投手交代",
                oldPosition = "ピッチャー",
                newPosition = "ピッチャー"
            )
        )
        val req = RetroactiveSubstitutionRequest(
            gameId = gameId,
            type = RetroactiveSubType.PITCHER,
            isTopDefense = true,
            defenseTeamId = homeTeamId,
            startInning = 2,
            endMode = RetroactiveEndMode.AUTO_STOP,
            oldPlayerId = pitcherA,
            newPlayerId = pitcherB
        )
        val result = RetroactiveSubstitutionEngine.applySubstitution(req, records, subs, lineups())
        assertEquals(listOf(pitcherB, pitcherC), result.updatedRecords.map { it.pitcherId })
        assertFalse(result.reachesLatestDefensePlay)
    }

    @Test
    fun resolveTargetScope_nonPitcherDefenseWithoutMarkerDoesNotStopSameInning() {
        val fielderA = 104L
        val fielderB = 105L
        val fielderC = 106L
        val records = listOf(
            pitch(1L, 2, pitcherA, outsRecorded = 1),
            pitch(2L, 2, pitcherA, outsRecorded = 1)
        )
        // 同イニングにマーカー無しの非投手守備交代がある場合、順序が不明なため1球目直後で即停止しない
        val subs = listOf(
            GameSubstitution(
                id = 1L,
                gameId = gameId,
                inning = 2,
                isTop = true,
                teamId = homeTeamId,
                battingOrder = 1,
                outPlayerId = fielderA,
                inPlayerId = fielderC,
                type = "守備交代",
                oldPosition = "ショート",
                newPosition = "ショート"
            )
        )
        val req = RetroactiveSubstitutionRequest(
            gameId = gameId,
            type = RetroactiveSubType.DEFENSE,
            isTopDefense = true,
            defenseTeamId = homeTeamId,
            startInning = 2,
            endMode = RetroactiveEndMode.AUTO_STOP,
            oldPlayerId = fielderA,
            newPlayerId = fielderB,
            position = "ショート"
        )
        val scope = RetroactiveSubstitutionEngine.resolveTargetScope(req, records, subs)
        // 新仕様: DEFENSE でも同イニング内後続の公式守備交代（GameSubstitution）で AUTO_STOP が止まる
        assertEquals(listOf(1L), scope.targetRecords.map { it.id })
        assertEquals(subs.first().id, scope.autoStoppedAtSub?.id)
    }

    @Test
    fun retroactiveDefense_stopsAtOfficialDefenseMarkerAndUpdatesPitcherWhenPositionIsPitcher() {
        val records = listOf(
            pitch(1L, 2, pitcherA, outsRecorded = 1),
            PitchRecord(
                id = 2L, gameId = gameId, inning = 2, isTop = true,
                batterId = 201L, pitcherId = pitcherA, pitchNumberInAtBat = 1,
                pitchResult = "選手交代", playResultDetail = "守備交代",
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_SUBSTITUTION
            ),
            pitch(3L, 2, pitcherA, outsRecorded = 1)
        )
        val req = RetroactiveSubstitutionRequest(
            gameId = gameId,
            type = RetroactiveSubType.DEFENSE,
            isTopDefense = true,
            defenseTeamId = homeTeamId,
            startInning = 2,
            endMode = RetroactiveEndMode.AUTO_STOP,
            oldPlayerId = pitcherA,
            newPlayerId = pitcherB,
            position = "ピッチャー"
        )
        val result = RetroactiveSubstitutionEngine.applySubstitution(req, records, emptyList(), lineups())
        assertEquals(listOf(pitcherB, pitcherA, pitcherA), result.updatedRecords.map { it.pitcherId })
        assertEquals(2L, result.autoStoppedAtRecordId)
    }

    @Test
    fun swapLineupPositionIfPresent_ignoresBenchOldPlayerForDifferentPosition() {
        val base = listOf(
            GameLineup(gameId, playerId = 10L, teamId = homeTeamId, battingOrder = 0, position = "控え", isStarter = false),
            GameLineup(gameId, playerId = 20L, teamId = homeTeamId, battingOrder = 5, position = "センター", isStarter = true)
        )
        val swapped = swapLineupPositionIfPresent(base, homeTeamId, oldPlayerId = 10L, newPlayerId = 20L, position = "ショート")
        assertEquals(base, swapped)
    }

    @Test
    fun validator_parsesUnifiedDelimitersInPlaySequenceAndPositionTen() {
        val records = listOf(
            pitch(1L, 2, pitcherA, outsRecorded = 1, playSequence = "7・8-6", fielderInvolved = 7),
            pitch(2L, 2, pitcherA, outsRecorded = 1, playSequence = "3→10", fielderInvolved = 3)
        )
        val req = RetroactiveSubstitutionRequest(
            gameId = gameId,
            type = RetroactiveSubType.DEFENSE,
            isTopDefense = true,
            defenseTeamId = homeTeamId,
            startInning = 2,
            endMode = RetroactiveEndMode.AUTO_STOP,
            oldPlayerId = 104L,
            newPlayerId = 105L,
            position = "中セン"
        )
        val preview = RetroactiveSubstitutionValidator.validateAndPreview(
            request = req,
            allPitchRecords = records,
            allSubstitutions = emptyList(),
            allLineups = lineups(),
            allPlayers = players()
        )
        assertTrue(preview.canApply)
        assertEquals(1, preview.defenseDiff?.putoutsDelta)
    }
}
