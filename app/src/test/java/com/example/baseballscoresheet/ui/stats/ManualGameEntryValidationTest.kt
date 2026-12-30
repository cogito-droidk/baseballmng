package com.example.baseballscoresheet.ui.stats

import com.example.baseballscoresheet.data.ManualBatterLine
import com.example.baseballscoresheet.data.ManualPitcherLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualGameEntryValidationTest {

    @Test
    fun validateManualBatterLines_detectsContradictionAndIgnoresValidLines() {
        val valid = ManualBatterLine(
            playerId = 1L,
            pa = 4,
            walks = 1,
            hbp = 0,
            singles = 2,
            sacHits = 1
        ) // 4 >= 1+0+1+0+2 = 4 -> OK
        val invalid = ManualBatterLine(
            playerId = 2L,
            pa = 2,
            walks = 1,
            hbp = 1,
            singles = 1,
            doubles = 1
        ) // required = 1+1+0+0+2 = 4 > 2 -> NG

        val issues = validateManualBatterLines(
            lines = listOf(valid, invalid),
            playerNames = mapOf(1L to "山田", 2L to "佐藤")
        )
        assertEquals(1, issues.size)
        assertEquals(2L, issues[0].playerId)
        assertEquals("佐藤", issues[0].playerName)
        assertEquals(2, issues[0].currentPa)
        assertEquals(4, issues[0].requiredPa.toInt())

        assertTrue(validateManualBatterLines(listOf(valid)).isEmpty())
    }

    @Test
    fun autoCorrectManualBatterLines_raisesOnlyInvalidPa() {
        val valid = ManualBatterLine(playerId = 1L, pa = 5, singles = 2, walks = 1)
        val invalid = ManualBatterLine(playerId = 2L, pa = 1, walks = 1, hbp = 1, homeRuns = 1, sacFlies = 1)

        val corrected = autoCorrectManualBatterLines(listOf(valid, invalid))
        assertEquals(5, corrected[0].pa)
        assertEquals(4, corrected[1].pa) // 1+1+0+1+1 = 4
    }

    @Test
    fun validateAndAutoCorrect_includesStrikeoutsInRequiredPa() {
        val line = ManualBatterLine(playerId = 3L, pa = 4, singles = 2, strikeouts = 3)
        val issues = validateManualBatterLines(listOf(line), mapOf(3L to "鈴木"))
        assertEquals(1, issues.size)
        assertEquals(5, issues[0].requiredPa.toInt())

        val corrected = autoCorrectManualBatterLines(listOf(line))
        assertEquals(5, corrected.single().pa)
    }

    @Test
    fun isValidManualLines_rejectsNegativeAndInconsistentValues() {
        assertEquals(false, isValidManualBatterLine(ManualBatterLine(playerId = 1L, pa = -1)))
        assertEquals(false, isValidManualBatterLine(ManualBatterLine(playerId = 1L, pa = 1, singles = 2)))
        assertEquals(true, isValidManualBatterLine(ManualBatterLine(playerId = 1L, pa = 3, singles = 1, doubles = 1, walks = 1)))
        assertEquals(false, isValidManualPitcherLine(ManualPitcherLine(playerId = 1L, runsAllowed = 1, earnedRuns = 2)))
        assertEquals(false, isValidManualPitcherLine(ManualPitcherLine(playerId = 1L, outsRecorded = -1)))
        assertEquals(true, isValidManualPitcherLine(ManualPitcherLine(playerId = 1L, outsRecorded = 3, runsAllowed = 2, earnedRuns = 1)))
    }

    @Test
    fun validateAndAutoCorrect_usesLongWithoutOverflow() {
        val huge = ManualBatterLine(
            playerId = 9L,
            pa = 10,
            walks = Int.MAX_VALUE,
            hbp = 5
        )
        val issues = validateManualBatterLines(listOf(huge))
        assertEquals(1, issues.size)
        assertEquals(Int.MAX_VALUE.toLong() + 5L, issues.single().requiredPa)

        val corrected = autoCorrectManualBatterLines(listOf(huge))
        assertEquals(Int.MAX_VALUE, corrected.single().pa)
    }

    @Test
    fun saveManualGameToRepository_clearsOutcomeOverridesWhenGameCountPromotedFromZeroToOne() =
        kotlinx.coroutines.runBlocking {
            val dir = java.nio.file.Files.createTempDirectory("manual_game_promote").toFile()
            try {
                val repo = com.example.baseballscoresheet.data.DefaultDataRepository(
                    baseDir = dir,
                    migrationStore = com.example.baseballscoresheet.data.InMemoryPracticeMigrationStore(version = 4)
                )
                repo.awaitInitialized()
                val myTeam = repo.teams.value.first { it.isMyTeam }
                val oppTeam = com.example.baseballscoresheet.data.Team(
                    id = 500L, name = "相手テスト", abbreviation = "相", isMyTeam = false
                )
                repo.insertTeam(oppTeam)
                val existing = com.example.baseballscoresheet.data.Game(
                    id = 600L,
                    date = "2026-05-01",
                    homeTeamId = myTeam.id,
                    visitorTeamId = oppTeam.id,
                    location = "",
                    memo = "",
                    isFinished = true,
                    manualStats = com.example.baseballscoresheet.data.ManualGameStats(
                        gameCountOverride = 0,
                        winsOverride = 1,
                        lossesOverride = 0,
                        drawsOverride = 0
                    )
                )
                repo.insertGame(existing)
                val ok = saveManualGameToRepository(
                    repository = repo,
                    myTeam = myTeam,
                    date = "2026-05-01",
                    opponentTeamId = oppTeam.id,
                    newOpponentName = "",
                    myTeamScore = 5,
                    opponentScore = 2,
                    gameType = com.example.baseballscoresheet.data.StatsGameTypeFilter.REGULAR,
                    memo = "",
                    batterLines = emptyList(),
                    pitcherLines = emptyList(),
                    editGameId = existing.id
                )
                assertTrue(ok)
                val saved = repo.games.value.first { it.id == existing.id }
                assertEquals(1, saved.manualStats?.gameCountOverride)
                assertEquals(null, saved.manualStats?.winsOverride)
                assertEquals(null, saved.manualStats?.lossesOverride)
                assertEquals(null, saved.manualStats?.drawsOverride)
            } finally {
                dir.deleteRecursively()
            }
        }
}
