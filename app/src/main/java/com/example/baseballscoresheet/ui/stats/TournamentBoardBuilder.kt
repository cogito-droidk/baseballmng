@file:Suppress("MatchingDeclarationName")
package com.example.baseballscoresheet.ui.stats

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamSeason
import com.example.baseballscoresheet.ui.components.AppToast
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.DeleteConfirmContent
import com.example.baseballscoresheet.ui.components.DeleteConfirmDialog
import com.example.baseballscoresheet.ui.components.NumberStepperRow
import com.example.baseballscoresheet.ui.components.UnsavedChangesDialog
import com.example.baseballscoresheet.ui.icons.outlined.DragHandle
import java.util.UUID

internal fun buildAssembledBoardTeams(
    myBoardTeam: BoardTeam,
    opponentTeams: List<Team>,
    selectedMasterOpponentIds: List<Long>,
    manualTeams: List<BoardTeam>,
    shortNameOverrides: Map<String, String>,
    teamOrderIds: List<String>
): List<BoardTeam> {
    val masterSelected = opponentTeams
        .filter { it.id in selectedMasterOpponentIds }
        .map { opp ->
            val id = "opp_${opp.id}"
            BoardTeam(
                id = id,
                name = opp.name,
                shortName = shortNameOverrides[id]
                    ?: opp.abbreviation.ifBlank { TournamentBoardHelpers.generateShortName(opp.name) },
                isMyTeam = false,
                linkedTeamId = opp.id
            )
        }
    val manualResolved = manualTeams.map { t ->
        t.copy(shortName = shortNameOverrides[t.id] ?: t.shortName)
    }
    val base = listOf(myBoardTeam.copy(shortName = shortNameOverrides[myBoardTeam.id] ?: myBoardTeam.shortName)) +
        masterSelected + manualResolved
    val orderMap = teamOrderIds.withIndex().associate { (idx, id) -> id to idx }
    return base.sortedWith(compareBy { orderMap[it.id] ?: Int.MAX_VALUE })
}

internal fun validateNewManualTeam(
    trimmedName: String,
    myTeam: Team,
    opponentTeams: List<Team>,
    selectedMasterOpponentIds: List<Long>,
    manualTeams: List<BoardTeam>,
    boardType: TournamentBoardType
): String? {
    val normNew = TournamentBoardHelpers.normalizeName(trimmedName)
    val existingNormNames = (
        manualTeams.map { it.name } +
            opponentTeams.filter { it.id in selectedMasterOpponentIds }.map { it.name } +
            listOf(myTeam.name)
        )
        .map { TournamentBoardHelpers.normalizeName(it) }
        .toSet()
    val totalTeamCount = 1 + selectedMasterOpponentIds.size + manualTeams.size
    return when {
        normNew.isEmpty() -> "チーム名を入力してください"
        normNew in existingNormNames -> "同じ名前のチームが既に追加されています"
        boardType == TournamentBoardType.BRACKET && totalTeamCount >= TournamentBracketLogic.MAX_BRACKET_SIZE ->
            "トーナメント表は最大${TournamentBracketLogic.MAX_BRACKET_SIZE}チームまでです"
        else -> null
    }
}

internal fun validateBoardBeforeSave(
    boardType: TournamentBoardType,
    assembledTeams: List<BoardTeam>,
    bracketSize: Int,
    seedTeamIds: List<String>
): String? {
    if (assembledTeams.size < 2) {
        return "参加チームを2チーム以上登録してください。"
    }
    if (boardType == TournamentBoardType.BRACKET && assembledTeams.size > bracketSize) {
        return "山組サイズ（$bracketSize）を超えています。サイズを大きくしてください。"
    }
    val validSeedCount = seedTeamIds.count { id -> assembledTeams.any { it.id == id } }
    if (boardType == TournamentBoardType.BRACKET && validSeedCount > bracketSize / 2) {
        return "シード指定は${bracketSize / 2}チーム以下にしてください（現在: ${validSeedCount}チーム）。"
    }
    return null
}

internal fun buildBoardToSave(
    initialBoard: TournamentBoard?,
    tournamentName: String,
    title: String,
    boardType: TournamentBoardType,
    pointRule: PointRule,
    bracketSize: Int,
    assembledTeams: List<BoardTeam>,
    shortNameOverrides: Map<String, String>,
    seedTeamIds: List<String>,
    selectedSeasonId: Long?
): TournamentBoard {
    val effectiveTournament = tournamentName.trim()
    val effectiveTitle = title.trim().ifEmpty {
        effectiveTournament.ifEmpty { "${boardType.label}" }
    }
    val savedBracketSize = if (boardType == TournamentBoardType.BRACKET) {
        TournamentBracketLogic.effectiveBracketSize(assembledTeams.size, bracketSize)
    } else {
        bracketSize
    }
    val freshMatches = if (boardType == TournamentBoardType.LEAGUE) {
        TournamentBoardHelpers.buildLeagueMatches(assembledTeams)
    } else {
        TournamentBracketLogic.buildInitialBracketMatches(
            teams = assembledTeams,
            bracketSize = savedBracketSize,
            seedTeamIds = seedTeamIds
        )
    }
    val baseBoard = TournamentBoard(
        id = initialBoard?.id ?: UUID.randomUUID().toString(),
        title = effectiveTitle,
        tournamentName = effectiveTournament,
        type = boardType,
        pointRule = pointRule,
        bracketSize = savedBracketSize,
        teams = assembledTeams.map { t ->
            val customShort = shortNameOverrides[t.id]?.trim().orEmpty()
            t.copy(shortName = customShort.ifBlank { TournamentBoardHelpers.generateShortName(t.name) })
        },
        seedTeamIds = seedTeamIds.filter { id -> assembledTeams.any { it.id == id } },
        matches = freshMatches,
        updatedAt = System.currentTimeMillis(),
        seasonId = selectedSeasonId
    )
    return if (initialBoard != null && initialBoard.type == boardType) {
        if (boardType == TournamentBoardType.BRACKET) {
            mergeBracketMatches(baseBoard, initialBoard)
        } else {
            mergeLeagueMatches(baseBoard, initialBoard, freshMatches)
        }
    } else {
        if (baseBoard.type == TournamentBoardType.BRACKET) {
            TournamentBracketLogic.propagateBracketResults(baseBoard)
        } else {
            baseBoard
        }
    }
}

internal fun mergeBracketMatches(
    baseBoard: TournamentBoard,
    initialBoard: TournamentBoard
): TournamentBoard {
    var currentBoard = baseBoard
    val rounds = currentBoard.matches.map { it.round }.distinct().sorted()
    for (round in rounds) {
        val prevByPair = initialBoard.matches
            .filter { it.round == round && it.isPlayed && it.teamAId != null && it.teamBId != null }
            .groupBy { setOf(it.teamAId, it.teamBId) }
            .mapValues { it.value.toMutableList() }
        val updatedRoundMatches = currentBoard.matches.map { fm ->
            if (fm.round != round || fm.teamAId == null || fm.teamBId == null) return@map fm
            val queue = prevByPair[setOf(fm.teamAId, fm.teamBId)] ?: return@map fm
            val prev = if (queue.isNotEmpty()) queue.removeAt(0) else return@map fm
            copyMatchResultFromPrevious(fm, prev)
        }
        currentBoard = TournamentBracketLogic.propagateBracketResults(
            currentBoard.copy(matches = updatedRoundMatches)
        )
    }
    return currentBoard
}

internal fun mergeLeagueMatches(
    baseBoard: TournamentBoard,
    initialBoard: TournamentBoard,
    freshMatches: List<BoardMatchResult>
): TournamentBoard {
    val existingByPair = initialBoard.matches
        .filter { it.isPlayed && it.teamAId != null && it.teamBId != null }
        .groupBy { setOf(it.teamAId, it.teamBId) }
        .mapValues { it.value.toMutableList() }
    val mergedLeagueMatches = freshMatches.map { fm ->
        val pairKey = if (fm.teamAId != null && fm.teamBId != null) setOf(fm.teamAId, fm.teamBId) else null
        val queue = pairKey?.let { existingByPair[it] } ?: return@map fm
        val prev = if (queue.isNotEmpty()) queue.removeAt(0) else return@map fm
        copyMatchResultFromPrevious(fm, prev)
    }
    return baseBoard.copy(matches = mergedLeagueMatches)
}

internal fun copyMatchResultFromPrevious(
    target: BoardMatchResult,
    prev: BoardMatchResult
): BoardMatchResult {
    val sameOrder = prev.teamAId == target.teamAId && prev.teamBId == target.teamBId
    return target.copy(
        scoreA = if (sameOrder) prev.scoreA else prev.scoreB,
        scoreB = if (sameOrder) prev.scoreB else prev.scoreA,
        status = when {
            sameOrder -> prev.status
            prev.status == BoardMatchStatus.FORFEIT_A -> BoardMatchStatus.FORFEIT_B
            prev.status == BoardMatchStatus.FORFEIT_B -> BoardMatchStatus.FORFEIT_A
            else -> prev.status
        },
        linkedGameId = prev.linkedGameId
    )
}

internal fun buildBracketSlotHeaders(
    boardType: TournamentBoardType,
    assembledTeams: List<BoardTeam>,
    seedTeamIds: List<String>
): Map<Int, Pair<String, Boolean>> {
    if (boardType != TournamentBoardType.BRACKET) {
        return emptyMap()
    }
    val headers = mutableMapOf<Int, Pair<String, Boolean>>()
    val effectiveByeIds = TournamentBracketLogic.resolveEffectiveByeTeamIds(
        teams = assembledTeams,
        bracketSize = assembledTeams.size,
        seedTeamIds = seedTeamIds
    )
    val nonSeedSlots = assembledTeams.indices.filter { assembledTeams[it].id !in effectiveByeIds }
    var matchNum = 1
    var cursor = 0
    while (cursor < nonSeedSlots.size) {
        val slotA = nonSeedSlots[cursor]
        val slotB = nonSeedSlots.getOrNull(cursor + 1)
        val nameA = assembledTeams[slotA].shortName
        val label = if (slotB != null) {
            "第${matchNum}試合：$nameA vs ${assembledTeams[slotB].shortName}"
        } else {
            "第${matchNum}試合：$nameA（相手未定）"
        }
        headers[slotA] = label to false
        if (slotB != null && slotB > slotA + 1) {
            headers[slotB] = "第${matchNum}試合（対戦相手：$nameA）" to false
        }
        matchNum += 1
        cursor += 2
    }
    assembledTeams.forEachIndexed { idx, t ->
        if (t.id in effectiveByeIds) {
            headers[idx] = "シード（1回戦免除・2回戦から）" to true
        }
    }
    return headers
}
