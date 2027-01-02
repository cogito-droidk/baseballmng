package com.example.baseballscoresheet.ui.setup

import android.content.Context
import com.example.baseballscoresheet.ui.components.AppToast
import androidx.compose.runtime.snapshots.SnapshotStateList
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.data.SeasonPlayer
import com.example.baseballscoresheet.data.withSeason

internal fun resolveSimulatorTeamPlayers(
    allPlayers: List<Player>,
    selectedTeamId: Long?,
    planSeasonId: Long?,
    allSeasonPlayers: List<SeasonPlayer>,
    simulatorLineups: List<GameLineup>,
    selectedDivisionFilterId: Long?
): List<Player> {
    val spMap = if (planSeasonId != null) {
        allSeasonPlayers.filter { it.seasonId == planSeasonId }.associateBy { it.playerId }
    } else {
        emptyMap()
    }
    val starterPlayerIds = simulatorLineups.filter { it.isStarter }.map { it.playerId }.toSet()
    val resolved = allPlayers
        .filter { it.teamId == selectedTeamId }
        .map { p ->
            if (planSeasonId != null) {
                SeasonLogic.resolvePlayerForSeason(p, planSeasonId, spMap[p.id])
            } else {
                p
            }
        }
    val activeOrUsed = resolved.filter { it.isActive || it.id in starterPlayerIds }
    val baseList = activeOrUsed.ifEmpty { resolved }
    val filteredBase = if (selectedDivisionFilterId != null) {
        baseList.filter { p ->
            p.id in starterPlayerIds || SeasonLogic.playerBelongsToDivision(p, selectedDivisionFilterId)
        }
    } else {
        baseList
    }
    // allPlayers に存在しない助っ人（負ID または guestDisplayName 指定）を仮想 Player として合成し常に残す
    val knownIds = resolved.map { it.id }.toSet()
    val syntheticGuests = simulatorLineups
        .filter { it.playerId !in knownIds && (it.playerId < 0L || it.guestDisplayName.isNotBlank()) }
        .distinctBy { it.playerId }
        .map { lineup ->
            Player(
                id = lineup.playerId,
                teamId = selectedTeamId ?: lineup.teamId,
                name = lineup.guestDisplayName.takeIf { it.isNotBlank() } ?: "助っ人",
                kana = "",
                defaultUniformNumber = lineup.uniformNumber ?: Player.UNIFORM_NUMBER_NONE,
                throwBat = "右投右打",
                defaultPosition = lineup.position,
                isActive = true,
                isTemporary = true
            )
        }
    return filteredBase + syntheticGuests
}

internal fun syncSimulatorLineupsFromDb(
    tid: Long,
    simGameId: Long,
    allLineups: List<GameLineup>,
    allPlayers: List<Player>,
    positions: List<String>,
    simulatorLineups: SnapshotStateList<GameLineup>,
    onUseDhDetected: (Boolean) -> Unit
) {
    val dbLineups = allLineups.filter { it.gameId == simGameId && it.teamId == tid }
    simulatorLineups.clear()
    if (dbLineups.isNotEmpty()) {
        simulatorLineups.addAll(dbLineups)
        onUseDhDetected(dbLineups.any { it.isStarter && it.position == "ＤＨ" })
    }

    val allTeamPlayers = allPlayers.filter { it.teamId == tid }
    val registeredIds = simulatorLineups.map { it.playerId }.toSet()
    allTeamPlayers.filter { it.id !in registeredIds }.forEach { player ->
        simulatorLineups.add(
            GameLineup(
                gameId = simGameId,
                playerId = player.id,
                teamId = tid,
                battingOrder = 0,
                position = "控え",
                isStarter = false
            )
        )
    }

    // スタメンが未保存の初回のみ得意ポジションで自動割り当て（全員未設定で保存済みの場合は維持）
    if (dbLineups.isEmpty() && simulatorLineups.none { it.isStarter } && allTeamPlayers.isNotEmpty()) {
        val assignedIds = mutableSetOf<Long>()
        positions.forEachIndexed { idx, pos ->
            val matchPlayer = allTeamPlayers.find { player ->
                player.id !in assignedIds && player.defaultPosition.split(",").map { it.trim() }.contains(pos)
            } ?: allTeamPlayers.find { it.id !in assignedIds }

            if (matchPlayer != null) {
                assignedIds.add(matchPlayer.id)
                val pIdx = simulatorLineups.indexOfFirst { it.playerId == matchPlayer.id }
                if (pIdx != -1) {
                    simulatorLineups[pIdx] = simulatorLineups[pIdx].copy(
                        battingOrder = idx + 1,
                        position = pos,
                        isStarter = true
                    )
                }
            }
        }
    }
}

internal fun computeChangedPlayerIdsInInning(
    isStarterMode: Boolean,
    selectedInningForPreview: String,
    simulatorLineups: List<GameLineup>,
    subSteps: List<SubStep>,
    effectiveLineupsForPreview: List<GameLineup>,
    teamPlayers: List<Player>,
    simGameId: Long,
    teamId: Long,
    isTeeBall: Boolean,
    isTossBall: Boolean
): Set<Long> {
    if (isStarterMode) return emptySet()
    val prevInning = LineupSubstitutionLogic.previousInningLabel(selectedInningForPreview)
    val prevById = LineupSubstitutionLogic.computeEffectiveLineups(
        starterLineups = simulatorLineups,
        subSteps = subSteps,
        targetInning = prevInning,
        teamPlayers = teamPlayers,
        simGameId = simGameId,
        teamId = teamId,
        isTeeBall = isTeeBall,
        isTossBall = isTossBall
    ).associateBy { it.playerId }
    return effectiveLineupsForPreview
        .filter { cur ->
            val prev = prevById[cur.playerId]
            cur.isStarter && (prev?.isStarter != true || prev.position != cur.position)
        }
        .map { it.playerId }
        .toSet()
}

internal fun moveSimulatorLineupItem(
    from: Int,
    to: Int,
    maxBattingOrder: Int,
    simulatorLineups: SnapshotStateList<GameLineup>
) {
    val fromOrder = from + 1
    val toOrder = to + 1
    if (fromOrder !in 1..maxBattingOrder || toOrder !in 1..maxBattingOrder || fromOrder == toOrder) return
    val fromIdx = simulatorLineups.indexOfFirst { it.isStarter && it.battingOrder == fromOrder }
    val toIdx = simulatorLineups.indexOfFirst { it.isStarter && it.battingOrder == toOrder }
    when {
        fromIdx != -1 && toIdx != -1 -> {
            simulatorLineups[fromIdx] = simulatorLineups[fromIdx].copy(battingOrder = toOrder)
            simulatorLineups[toIdx] = simulatorLineups[toIdx].copy(battingOrder = fromOrder)
        }
        fromIdx != -1 -> {
            simulatorLineups[fromIdx] = simulatorLineups[fromIdx].copy(battingOrder = toOrder)
        }
        toIdx != -1 -> {
            simulatorLineups[toIdx] = simulatorLineups[toIdx].copy(battingOrder = fromOrder)
        }
    }
}

internal fun removePlayerFromStarter(
    playerId: Long,
    isStarterMode: Boolean,
    simulatorLineups: SnapshotStateList<GameLineup>,
    effectiveLineupsForPreview: List<GameLineup>,
    onCommitInningEdit: (List<GameLineup>) -> Unit
): Boolean {
    if (isStarterMode) {
        val idx = simulatorLineups.indexOfFirst { it.playerId == playerId && it.isStarter }
        if (idx == -1) return false
        simulatorLineups[idx] = simulatorLineups[idx].copy(
            isStarter = false,
            battingOrder = 0,
            position = "控え"
        )
        return true
    } else {
        val working = effectiveLineupsForPreview.toMutableList()
        val idx = working.indexOfFirst { it.playerId == playerId && it.isStarter }
        if (idx == -1) return false
        working[idx] = working[idx].copy(
            isStarter = false,
            battingOrder = 0,
            position = "控え"
        )
        onCommitInningEdit(working)
        return true
    }
}

internal fun clearAllStarters(
    simulatorLineups: SnapshotStateList<GameLineup>
) {
    for (i in simulatorLineups.indices) {
        val item = simulatorLineups[i]
        if (item.isStarter) {
            simulatorLineups[i] = item.copy(
                isStarter = false,
                battingOrder = 0,
                position = "控え"
            )
        }
    }
}

internal fun commitSimulatorInningEdit(
    selectedInningForPreview: String,
    nextLineups: List<GameLineup>,
    simulatorLineups: List<GameLineup>,
    subSteps: SnapshotStateList<SubStep>,
    teamPlayers: List<Player>,
    simGameId: Long,
    teamId: Long,
    isTeeBall: Boolean,
    isTossBall: Boolean,
    maxBattingOrder: Int,
    useDH: Boolean
) {
    if (selectedInningForPreview == "スタメン") return
    val prevInning = LineupSubstitutionLogic.previousInningLabel(selectedInningForPreview)
    val prevLineups = LineupSubstitutionLogic.computeEffectiveLineups(
        starterLineups = simulatorLineups,
        subSteps = subSteps.toList(),
        targetInning = prevInning,
        teamPlayers = teamPlayers,
        simGameId = simGameId,
        teamId = teamId,
        isTeeBall = isTeeBall,
        isTossBall = isTossBall
    )
    val newSteps = LineupSubstitutionLogic.generateSubStepsFromDiff(
        inningLabel = selectedInningForPreview,
        prevLineups = prevLineups,
        nextLineups = nextLineups,
        teamPlayers = teamPlayers,
        maxBattingOrder = maxBattingOrder,
        useDH = useDH
    )
    subSteps.removeAll { it.inning == selectedInningForPreview }
    subSteps.addAll(newSteps)
}

internal fun toggleSimulatorPlayerRest(
    context: Context,
    playerId: Long,
    isStarterMode: Boolean,
    simulatorLineups: SnapshotStateList<GameLineup>
) {
    if (!isStarterMode) {
        AppToast.show("欠席（休み）の設定は「スタメン」選択時に行ってください。")
        return
    }
    val idx = simulatorLineups.indexOfFirst { it.playerId == playerId }
    if (idx != -1) {
        val current = simulatorLineups[idx]
        val newPos = if (current.position == "休み") "控え" else "休み"
        simulatorLineups[idx] = current.copy(
            position = newPos,
            isStarter = false,
            battingOrder = 0
        )
    }
    AppToast.show(if (simulatorLineups.find { it.playerId == playerId }?.position == "休み") "休み（欠席）に設定しました" else "控えに戻しました")
}

internal fun handleSimulatorPlayerTap(
    context: Context,
    playerId: Long,
    fromField: Boolean,
    selectedInningForPreview: String,
    selectedPlayerId: Long?,
    selectedFromField: Boolean,
    simulatorLineups: SnapshotStateList<GameLineup>,
    effectiveLineupsForPreview: List<GameLineup>,
    isTeeBall: Boolean,
    isTossBall: Boolean,
    useDH: Boolean,
    onSelectionChange: (Long?, Boolean) -> Unit,
    onCommitInningEdit: (List<GameLineup>) -> Unit
) {
    val isStarterMode = selectedInningForPreview == "スタメン"
    val currentList = if (isStarterMode) simulatorLineups.toList() else effectiveLineupsForPreview
    if (currentList.none { it.playerId == playerId }) return

    if (selectedPlayerId == null) {
        onSelectionChange(playerId, fromField)
        return
    }
    if (selectedPlayerId == playerId) {
        onSelectionChange(null, false)
        return
    }

    if (isStarterMode) {
        val idx1 = simulatorLineups.indexOfFirst { it.playerId == selectedPlayerId }
        val idx2 = simulatorLineups.indexOfFirst { it.playerId == playerId }
        if (idx1 != -1 && idx2 != -1) {
            val l1 = simulatorLineups[idx1]
            val l2 = simulatorLineups[idx2]
            if (l1.isStarter && l2.isStarter) {
                val isFieldSwap = selectedFromField && fromField
                val isDhPitcherInvolved = !isTeeBall && !isTossBall && useDH && (l1.position == "ピッチャー" || l2.position == "ピッチャー")
                if (isFieldSwap && !isDhPitcherInvolved) {
                    simulatorLineups[idx1] = l1.copy(position = l2.position)
                    simulatorLineups[idx2] = l2.copy(position = l1.position)
                    AppToast.show("守備位置を入れ替えました")
                } else {
                    simulatorLineups[idx1] = l1.copy(battingOrder = l2.battingOrder, position = l2.position)
                    simulatorLineups[idx2] = l2.copy(battingOrder = l1.battingOrder, position = l1.position)
                    AppToast.show("打順と守備位置を入れ替えました")
                }
            } else if (!l1.isStarter && !l2.isStarter) {
                onSelectionChange(playerId, fromField)
                return
            } else {
                val starterIdx = if (l1.isStarter) idx1 else idx2
                val subIdx = if (l1.isStarter) idx2 else idx1
                val starter = simulatorLineups[starterIdx]
                val sub = simulatorLineups[subIdx]
                if (sub.position == "休み") {
                    AppToast.show("欠席（休み）の選手は交代出場できません")
                    onSelectionChange(null, false)
                    return
                }
                simulatorLineups[subIdx] = sub.copy(
                    battingOrder = starter.battingOrder,
                    position = starter.position,
                    isStarter = true
                )
                simulatorLineups[starterIdx] = starter.copy(
                    battingOrder = 0,
                    position = "控え",
                    isStarter = false
                )
                AppToast.show("選手を交代しました")
            }
            onSelectionChange(null, false)
        }
    } else {
        val working = effectiveLineupsForPreview.toMutableList()
        val idx1 = working.indexOfFirst { it.playerId == selectedPlayerId }
        val idx2 = working.indexOfFirst { it.playerId == playerId }
        if (idx1 != -1 && idx2 != -1) {
            val l1 = working[idx1]
            val l2 = working[idx2]
            if (l1.isStarter && l2.isStarter) {
                val isDhPitcherInvolved = !isTeeBall && !isTossBall && useDH && (l1.position == "ピッチャー" || l2.position == "ピッチャー")
                if (isDhPitcherInvolved) {
                    AppToast.show("DH制の投手と野手の入れ替えは打順が変わるため行えません")
                } else {
                    working[idx1] = l1.copy(position = l2.position)
                    working[idx2] = l2.copy(position = l1.position)
                    onCommitInningEdit(working)
                    AppToast.show("${selectedInningForPreview}の守備位置を入れ替えました")
                }
            } else if (!l1.isStarter && !l2.isStarter) {
                onSelectionChange(playerId, fromField)
                return
            } else {
                val starterIdx = if (l1.isStarter) idx1 else idx2
                val subIdx = if (l1.isStarter) idx2 else idx1
                val starter = working[starterIdx]
                val sub = working[subIdx]
                if (sub.position == "休み") {
                    AppToast.show("欠席（休み）の選手は途中出場できません")
                } else {
                    working[subIdx] = sub.copy(
                        battingOrder = starter.battingOrder,
                        position = starter.position,
                        isStarter = true
                    )
                    working[starterIdx] = starter.copy(
                        battingOrder = 0,
                        position = "控え",
                        isStarter = false
                    )
                    onCommitInningEdit(working)
                    AppToast.show("${selectedInningForPreview}の選手交代を登録しました")
                }
            }
            onSelectionChange(null, false)
        }
    }
}

internal fun handleSimulatorPositionTap(
    context: Context,
    posName: String,
    selectedInningForPreview: String,
    selectedPlayerId: Long?,
    simulatorLineups: SnapshotStateList<GameLineup>,
    effectiveLineupsForPreview: List<GameLineup>,
    isTeeBall: Boolean,
    isTossBall: Boolean,
    useDH: Boolean,
    maxBattingOrder: Int,
    onSelectionChange: (Long?, Boolean) -> Unit,
    onPlayerTapped: (Long, Boolean) -> Unit,
    onCommitInningEdit: (List<GameLineup>) -> Unit
) {
    val isStarterMode = selectedInningForPreview == "スタメン"
    val currentList = if (isStarterMode) simulatorLineups.toList() else effectiveLineupsForPreview
    if (selectedPlayerId == null) {
        val lineupAtPos = currentList.find { it.position == posName && it.isStarter }
        if (lineupAtPos != null) {
            onSelectionChange(lineupAtPos.playerId, true)
        }
        return
    }

    if (isStarterMode) {
        val idx = simulatorLineups.indexOfFirst { it.playerId == selectedPlayerId }
        if (idx == -1) return
        val existingAtPosIdx = simulatorLineups.indexOfFirst { it.position == posName && it.isStarter }
        if (existingAtPosIdx != -1) {
            onPlayerTapped(simulatorLineups[existingAtPosIdx].playerId, true)
        } else {
            val selected = simulatorLineups[idx]
            if (selected.position == "休み") {
                AppToast.show("欠席（休み）の選手は配置できません")
                onSelectionChange(null, false)
                return
            }
            var newOrder = selected.battingOrder
            if (newOrder == 0 && !(!isTeeBall && !isTossBall && useDH && posName == "ピッチャー")) {
                for (o in 1..maxBattingOrder) {
                    if (simulatorLineups.none { it.isStarter && it.battingOrder == o }) {
                        newOrder = o
                        break
                    }
                }
            }
            val resolvedOrder = if (!isTeeBall && !isTossBall && useDH && posName == "ピッチャー") {
                0
            } else if (newOrder == 0) {
                (1..maxBattingOrder).firstOrNull { o ->
                    simulatorLineups.none { it.isStarter && it.battingOrder == o }
                } ?: (simulatorLineups.filter { it.isStarter }.maxOfOrNull { it.battingOrder } ?: maxBattingOrder) + 1
            } else {
                newOrder
            }
            simulatorLineups[idx] = selected.copy(
                position = posName,
                battingOrder = resolvedOrder,
                isStarter = true
            )
            onSelectionChange(null, false)
            AppToast.show("${posName}に配置しました")
        }
    } else {
        val working = effectiveLineupsForPreview.toMutableList()
        val idx = working.indexOfFirst { it.playerId == selectedPlayerId }
        if (idx == -1) return
        val existingAtPosIdx = working.indexOfFirst { it.position == posName && it.isStarter }
        if (existingAtPosIdx != -1) {
            onPlayerTapped(working[existingAtPosIdx].playerId, true)
        } else {
            val selected = working[idx]
            if (selected.position == "休み") {
                AppToast.show("欠席（休み）の選手は配置できません")
                onSelectionChange(null, false)
                return
            }
            var newOrder = selected.battingOrder
            if (newOrder == 0 && !(!isTeeBall && !isTossBall && useDH && posName == "ピッチャー")) {
                for (o in 1..maxBattingOrder) {
                    if (working.none { it.isStarter && it.battingOrder == o }) {
                        newOrder = o
                        break
                    }
                }
            }
            val resolvedOrder = if (!isTeeBall && !isTossBall && useDH && posName == "ピッチャー") {
                0
            } else if (newOrder == 0) {
                (1..maxBattingOrder).firstOrNull { o ->
                    working.none { it.isStarter && it.battingOrder == o }
                } ?: (working.filter { it.isStarter }.maxOfOrNull { it.battingOrder } ?: maxBattingOrder) + 1
            } else {
                newOrder
            }
            working[idx] = selected.copy(
                position = posName,
                battingOrder = resolvedOrder,
                isStarter = true
            )
            onCommitInningEdit(working)
            onSelectionChange(null, false)
            AppToast.show("${selectedInningForPreview}に${posName}へ配置しました")
        }
    }
}

internal fun applyUseDhChange(
    checked: Boolean,
    simulatorLineups: SnapshotStateList<GameLineup>,
    maxBattingOrder: Int = 9
) {
    if (checked) {
        val pitcherIdx = simulatorLineups.indexOfFirst { it.isStarter && it.position == "ピッチャー" }
        if (pitcherIdx != -1) {
            val pitcher = simulatorLineups[pitcherIdx]
            if (pitcher.battingOrder != 0) {
                simulatorLineups[pitcherIdx] = pitcher.copy(battingOrder = 0)
            }
        }
    } else {
        val dhIdx = simulatorLineups.indexOfFirst { it.isStarter && it.position == "ＤＨ" }
        if (dhIdx != -1) {
            val dh = simulatorLineups[dhIdx]
            simulatorLineups[dhIdx] = dh.copy(
                isStarter = false,
                position = "控え",
                battingOrder = 0
            )
        }
        val pitcherIdx = simulatorLineups.indexOfFirst { it.isStarter && it.position == "ピッチャー" }
        if (pitcherIdx != -1) {
            val pitcher = simulatorLineups[pitcherIdx]
            if (pitcher.battingOrder == 0) {
                val upperOrder = maxOf(9, maxBattingOrder)
                val vacantOrder = (1..upperOrder).firstOrNull { o ->
                    simulatorLineups.none { it.isStarter && it.battingOrder == o }
                }
                if (vacantOrder != null) {
                    simulatorLineups[pitcherIdx] = pitcher.copy(battingOrder = vacantOrder)
                }
            }
        }
    }
}

private val trailingOrderTagForRemapRegex = Regex("""([(\uFF08])\d+番([)\uFF09])\s*$""")

/**
 * 打順変更（orderedIds のインデックス+1が新打順）に合わせて、既存 SubStep の targetBattingOrder と
 * 末尾の (N番) タグを outPlayerId 基準でリマップする純粋関数。
 */
internal fun remapSubStepsForOrder(
    orderedIds: List<Long>,
    oldStarterOrderByPlayer: Map<Long, Int>,
    steps: List<SubStep>
): List<SubStep> {
    val newOrderByPlayer = orderedIds.mapIndexed { idx, pid -> pid to (idx + 1) }.toMap()
    val newOrderByOldOrder = oldStarterOrderByPlayer.mapNotNull { (pid, oldOrder) ->
        newOrderByPlayer[pid]?.let { newOrder -> oldOrder to newOrder }
    }.toMap()
    return steps.map { step ->
        val outId = step.outPlayerId
        val resolvedNewOrder = when {
            outId != null && outId in newOrderByPlayer -> newOrderByPlayer[outId]
            step.targetBattingOrder != null -> newOrderByOldOrder[step.targetBattingOrder]
            else -> null
        } ?: return@map step
        val updatedDesc = if (trailingOrderTagForRemapRegex.containsMatchIn(step.description)) {
            trailingOrderTagForRemapRegex.replace(step.description, "$1${resolvedNewOrder}番$2")
        } else {
            step.description
        }
        step.copy(targetBattingOrder = resolvedNewOrder, description = updatedDesc)
    }
}

internal fun applyOrderedLineupWithSubStepRemap(
    orderedIds: List<Long>,
    simulatorLineups: SnapshotStateList<GameLineup>,
    subSteps: SnapshotStateList<SubStep>
) {
    val oldStarterOrderByPlayer = simulatorLineups
        .filter { it.isStarter && it.battingOrder > 0 }
        .associate { it.playerId to it.battingOrder }
    orderedIds.forEachIndexed { idx, pid ->
        val targetIdx = simulatorLineups.indexOfFirst { it.isStarter && it.playerId == pid }
        if (targetIdx >= 0) {
            simulatorLineups[targetIdx] = simulatorLineups[targetIdx].copy(battingOrder = idx + 1)
        }
    }
    if (subSteps.isNotEmpty()) {
        val remapped = remapSubStepsForOrder(orderedIds, oldStarterOrderByPlayer, subSteps.toList())
        remapped.forEachIndexed { i, updated ->
            if (subSteps[i] != updated) {
                subSteps[i] = updated
            }
        }
    }
}

internal fun applyEmptySlotAssignment(
    context: Context,
    order: Int,
    selectedPlayerId: Long?,
    isStarterMode: Boolean,
    isTeeBall: Boolean,
    isTossBall: Boolean = false,
    selectedInningForPreview: String,
    simulatorLineups: SnapshotStateList<GameLineup>,
    effectiveLineupsForPreview: List<GameLineup>,
    onClearSelection: () -> Unit,
    onCommitInningEdit: (List<GameLineup>) -> Unit
) {
    val selectedId = selectedPlayerId ?: return
    val isDhPitcherSlot = !isTeeBall && !isTossBall && order == 0
    if (isStarterMode) {
        val idx = simulatorLineups.indexOfFirst { it.playerId == selectedId }
        if (idx != -1) {
            if (isDhPitcherSlot) {
                val existingPitcherIdx = simulatorLineups.indexOfFirst {
                    it.isStarter && it.position == "ピッチャー" && it.playerId != selectedId
                }
                if (existingPitcherIdx != -1) {
                    simulatorLineups[existingPitcherIdx] = simulatorLineups[existingPitcherIdx].copy(
                        isStarter = false,
                        position = "控え",
                        battingOrder = 0
                    )
                }
            }
            simulatorLineups[idx] = simulatorLineups[idx].copy(
                battingOrder = order,
                isStarter = true,
                position = if (isDhPitcherSlot) {
                    "ピッチャー"
                } else if (simulatorLineups[idx].position == "控え" || simulatorLineups[idx].position == "休み") {
                    "未設定"
                } else {
                    simulatorLineups[idx].position
                }
            )
            onClearSelection()
            AppToast.show(if (isDhPitcherSlot) "投手に配置しました" else "${order}番に配置しました")
        }
    } else {
        val working = effectiveLineupsForPreview.toMutableList()
        val idx = working.indexOfFirst { it.playerId == selectedId }
        if (idx != -1 && working[idx].position != "休み") {
            if (isDhPitcherSlot) {
                val existingPitcherIdx = working.indexOfFirst {
                    it.isStarter && it.position == "ピッチャー" && it.playerId != selectedId
                }
                if (existingPitcherIdx != -1) {
                    working[existingPitcherIdx] = working[existingPitcherIdx].copy(
                        isStarter = false,
                        position = "控え",
                        battingOrder = 0
                    )
                }
            }
            working[idx] = working[idx].copy(
                battingOrder = order,
                isStarter = true,
                position = if (isDhPitcherSlot) {
                    "ピッチャー"
                } else if (working[idx].position == "控え") {
                    "未設定"
                } else {
                    working[idx].position
                }
            )
            onCommitInningEdit(working)
            onClearSelection()
            AppToast.show("${selectedInningForPreview}の${order}番に配置しました")
        }
    }
}

internal enum class PositionSelectionOutcome {
    UPDATED,
    SWAPPED,
    NOT_FOUND
}

internal fun applyPositionSelectionState(
    pos: String,
    targetPlayerId: Long,
    isStarterMode: Boolean,
    simulatorLineups: SnapshotStateList<GameLineup>,
    effectiveLineupsForPreview: List<GameLineup>,
    onCommitInningEdit: (List<GameLineup>) -> Unit
): PositionSelectionOutcome {
    if (isStarterMode) {
        val idx = simulatorLineups.indexOfFirst { it.playerId == targetPlayerId }
        if (idx == -1) return PositionSelectionOutcome.NOT_FOUND
        return when (pos) {
            "控え", "休み" -> {
                simulatorLineups[idx] = simulatorLineups[idx].copy(
                    isStarter = false,
                    position = pos,
                    battingOrder = 0
                )
                PositionSelectionOutcome.UPDATED
            }
            "未設定" -> {
                simulatorLineups[idx] = simulatorLineups[idx].copy(
                    position = "未設定"
                )
                PositionSelectionOutcome.UPDATED
            }
            else -> {
                val oldPos = simulatorLineups[idx].position
                val oldOrder = simulatorLineups[idx].battingOrder
                val existingIdx = simulatorLineups.indexOfFirst {
                    it.position == pos && it.playerId != targetPlayerId && it.isStarter
                }
                if (existingIdx != -1) {
                    val existing = simulatorLineups[existingIdx]
                    val target = simulatorLineups[idx]
                    val targetIsBench = !target.isStarter || oldPos == "控え" || oldPos == "休み"
                    if (targetIsBench) {
                        simulatorLineups[idx] = target.copy(
                            isStarter = true,
                            position = pos,
                            battingOrder = existing.battingOrder
                        )
                        simulatorLineups[existingIdx] = existing.copy(
                            isStarter = false,
                            position = "控え",
                            battingOrder = 0
                        )
                    } else {
                        val swapDhPitcher = (pos == "ピッチャー" && existing.battingOrder == 0) ||
                            (oldPos == "ピッチャー" && oldOrder == 0)
                        simulatorLineups[idx] = target.copy(
                            position = pos,
                            battingOrder = if (swapDhPitcher) existing.battingOrder else oldOrder
                        )
                        simulatorLineups[existingIdx] = existing.copy(
                            position = oldPos,
                            battingOrder = if (swapDhPitcher) oldOrder else existing.battingOrder
                        )
                    }
                    PositionSelectionOutcome.SWAPPED
                } else {
                    simulatorLineups[idx] = simulatorLineups[idx].copy(position = pos)
                    PositionSelectionOutcome.UPDATED
                }
            }
        }
    } else {
        val working = effectiveLineupsForPreview.toMutableList()
        val idx = working.indexOfFirst { it.playerId == targetPlayerId }
        if (idx == -1) return PositionSelectionOutcome.NOT_FOUND
        when (pos) {
            "控え" -> {
                working[idx] = working[idx].copy(
                    isStarter = false,
                    position = "控え",
                    battingOrder = 0
                )
            }
            "未設定" -> {
                working[idx] = working[idx].copy(
                    position = "未設定"
                )
            }
            else -> {
                val oldPos = working[idx].position
                val oldOrder = working[idx].battingOrder
                val existingIdx = working.indexOfFirst {
                    it.position == pos && it.playerId != targetPlayerId && it.isStarter
                }
                if (existingIdx != -1) {
                    val existing = working[existingIdx]
                    val target = working[idx]
                    val targetIsBench = !target.isStarter || oldPos == "控え" || oldPos == "休み"
                    if (targetIsBench) {
                        working[idx] = target.copy(
                            isStarter = true,
                            position = pos,
                            battingOrder = existing.battingOrder
                        )
                        working[existingIdx] = existing.copy(
                            isStarter = false,
                            position = "控え",
                            battingOrder = 0
                        )
                    } else {
                        val swapDhPitcher = (pos == "ピッチャー" && existing.battingOrder == 0) ||
                            (oldPos == "ピッチャー" && oldOrder == 0)
                        working[idx] = target.copy(
                            position = pos,
                            battingOrder = if (swapDhPitcher) existing.battingOrder else oldOrder
                        )
                        working[existingIdx] = existing.copy(
                            position = oldPos,
                            battingOrder = if (swapDhPitcher) oldOrder else existing.battingOrder
                        )
                    }
                } else {
                    working[idx] = working[idx].copy(position = pos)
                }
            }
        }
        onCommitInningEdit(working)
        return PositionSelectionOutcome.UPDATED
    }
}

internal fun applyPositionSelection(
    context: Context,
    pos: String,
    targetPlayerId: Long,
    isStarterMode: Boolean,
    selectedInningForPreview: String,
    simulatorLineups: SnapshotStateList<GameLineup>,
    effectiveLineupsForPreview: List<GameLineup>,
    onCommitInningEdit: (List<GameLineup>) -> Unit
) {
    val outcome = applyPositionSelectionState(
        pos = pos,
        targetPlayerId = targetPlayerId,
        isStarterMode = isStarterMode,
        simulatorLineups = simulatorLineups,
        effectiveLineupsForPreview = effectiveLineupsForPreview,
        onCommitInningEdit = onCommitInningEdit
    )
    if (!isStarterMode && outcome != PositionSelectionOutcome.NOT_FOUND) {
        AppToast.show("${selectedInningForPreview}の守備位置を変更しました")
    } else if (isStarterMode && outcome == PositionSelectionOutcome.SWAPPED) {
        AppToast.show("守備位置を入れ替えました")
    }
}
