package com.example.baseballscoresheet.ui.setup

import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.ui.PositionUtils
import com.example.baseballscoresheet.ui.toPositionShort
import kotlinx.serialization.Serializable
import java.util.concurrent.atomic.AtomicLong

private val subStepIdCounter = AtomicLong(0L)

private fun nextSubStepId(): Long {
    val now = System.currentTimeMillis()
    while (true) {
        val prev = subStepIdCounter.get()
        val next = maxOf(now, prev + 1L)
        if (subStepIdCounter.compareAndSet(prev, next)) return next
    }
}

@Serializable
data class SubStep(
    val id: Long = nextSubStepId(),
    val inning: String,
    val description: String,
    val targetBattingOrder: Int? = null,
    val playerId: Long? = null,
    val outPlayerId: Long? = null,
    val inPlayerId: Long? = null
)

data class SubAssignment(
    val playerName: String,
    val fromPos: String,
    val toPos: String,
    val targetBattingOrder: Int? = null,
    val playerId: Long? = null
)

data class InningCell(
    val inningLabel: String,
    val positionShort: String,
    val positionFull: String,
    val isStarter: Boolean,
    val isChangedFromPrev: Boolean
)

data class PlayerInningRow(
    val player: Player,
    val initialBattingOrder: Int,
    val isDhPitcher: Boolean,
    val isResting: Boolean,
    val cells: List<InningCell>,
    val activeInningCount: Int
)

object LineupSubstitutionLogic {

    private val firstNumberRegex = Regex("""\d+""")

    fun inningSortValue(inningStr: String): Double {
        val base = firstNumberRegex.find(inningStr)?.value?.toDoubleOrNull() ?: 0.0
        return when {
            inningStr.contains("裏") -> base + 0.5
            else -> base
        }
    }

    fun inningNumber(inningStr: String): Int? {
        if (inningStr == "スタメン") return null
        return firstNumberRegex.find(inningStr)?.value?.toIntOrNull()
    }

    /**
     * SubStep の description から (選手名, 変更前守備略称, 変更後守備略称) のリストを抽出する。
     */
    fun parseSubStepAssignments(description: String): List<SubAssignment> {
        val results = mutableListOf<SubAssignment>()
        val leadingPrefixRegex = Regex("""^(?:守備ローテーション|守備変更|投手交代|交代)\s*[:：]\s*""")

        fun cleanName(raw: String): String {
            var s = raw.trim()
            while (leadingPrefixRegex.containsMatchIn(s)) {
                s = leadingPrefixRegex.replaceFirst(s, "").trim()
            }
            return s
        }

        // 形式1: "山田(兄) (遊→投)" のように選手名内の括弧も保持できるよう末尾の (N番) タグを除去してから分割
        val trailingOrderTagRegex = Regex("""\s*[(\uFF08](\d+)番[)\uFF09]\s*$""")
        val descriptionOrderTag = trailingOrderTagRegex.find(description)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val bodyWithoutOrderTag = description.replace(trailingOrderTagRegex, "").trim()
        val trailingBracketRegex = Regex("""^(.*?)\s*[(\uFF08]([^→)\uFF09]*)→\s*([^)\uFF09\s]+)[)\uFF09]\s*$""")
        val segments = bodyWithoutOrderTag.split(Regex("""[➡↔]"""))
        for ((segIdx, segment) in segments.withIndex()) {
            val segOrderTag = trailingOrderTagRegex.find(segment)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: if (segIdx == segments.lastIndex) descriptionOrderTag else null
            val segBody = segment.replace(trailingOrderTagRegex, "").trim()
            val match = trailingBracketRegex.matchEntire(segBody) ?: continue
            val name = cleanName(match.groupValues[1])
            val fromPos = match.groupValues[2].trim()
            val toPos = match.groupValues[3].trim()
            if (name.isNotEmpty() && toPos.isNotEmpty()) {
                results.add(SubAssignment(name, fromPos, toPos, targetBattingOrder = segOrderTag))
            }
        }

        if (results.isEmpty()) {
            // 形式2: "山田 太郎: 投 → 遊" / "交代: 山田 太郎：投 → 遊"
            val bodyWithoutPrefix = cleanName(bodyWithoutOrderTag)
            val regexColon = Regex("""([^\s:：]+(?:\s+[^\s:：]+)*)\s*[:：]\s*([^→]+)→\s*([^\s\(\)]+)""")
            val matches = regexColon.findAll(bodyWithoutPrefix).toList()
            for ((matchIdx, match) in matches.withIndex()) {
                val segOrderTag = if (matchIdx == matches.lastIndex) descriptionOrderTag else null
                val name = cleanName(match.groupValues[1])
                val fromPos = match.groupValues[2].trim()
                val toPos = match.groupValues[3].trim()
                if (name.isNotEmpty() && toPos.isNotEmpty()) {
                    results.add(SubAssignment(name, fromPos, toPos, targetBattingOrder = segOrderTag))
                }
            }
        }
        return results
    }

    /**
     * 指定イニング時点（交代反映後）の実効ラインナップを算出する。
     */
    fun computeEffectiveLineups(
        starterLineups: List<GameLineup>,
        subSteps: List<SubStep>,
        targetInning: String,
        teamPlayers: List<Player>,
        simGameId: Long,
        teamId: Long,
        isTeeBall: Boolean,
        isTossBall: Boolean
    ): List<GameLineup> {
        if (targetInning == "スタメン") {
            return starterLineups.map { it.copy() }
        }

        val targetSortValue = inningSortValue(targetInning)
        val effectiveMap = starterLineups.associate { it.playerId to it.copy() }.toMutableMap()

        val pastSteps = subSteps
            .filter { step ->
                if (inningNumber(step.inning) == null) return@filter false
                inningSortValue(step.inning) <= targetSortValue
            }
            .sortedWith(compareBy<SubStep> { inningSortValue(it.inning) }.thenBy { it.id })

        val targetPositions = when {
            isTeeBall -> PositionUtils.teeBallPositions
            isTossBall -> PositionUtils.tossBallPositions
            else -> PositionUtils.selectionList
        }

        for (step in pastSteps) {
            val assignments = parseSubStepAssignments(step.description)

            val outAssignments = mutableListOf<Pair<Player, String>>()
            val inAssignments = mutableListOf<Triple<Player, String, Int?>>()
            val regularAssignments = mutableListOf<Pair<Player, String>>()

            for ((assignIdx, assign) in assignments.withIndex()) {
                val resolvedPlayerId = assign.playerId ?: when {
                    assignments.size == 2 && (step.outPlayerId != null || step.inPlayerId != null) ->
                        if (assignIdx == 0) step.outPlayerId else (step.inPlayerId ?: step.playerId)
                    assignments.size == 1 -> step.playerId
                    else -> null
                }
                val playerObj = (resolvedPlayerId?.let { id -> teamPlayers.find { it.id == id } })
                    ?: teamPlayers.find { it.name == assign.playerName }
                    ?: continue
                val rawNewPos = assign.toPos
                val newPosFull = targetPositions.find { it.toPositionShort() == rawNewPos }
                    ?: when (rawNewPos) {
                        "控" -> "控え"
                        "休" -> "休み"
                        else -> rawNewPos
                    }

                val currentLineup = effectiveMap[playerObj.id]
                val wasStarter = currentLineup?.isStarter == true
                val isGoingToBench = (newPosFull == "控え" || newPosFull == "休み")

                if (wasStarter && isGoingToBench) {
                    outAssignments.add(Pair(playerObj, newPosFull))
                } else if (!wasStarter && !isGoingToBench) {
                    val explicitOrder = assign.targetBattingOrder
                        ?: step.targetBattingOrder
                    inAssignments.add(Triple(playerObj, newPosFull, explicitOrder))
                } else {
                    regularAssignments.add(Pair(playerObj, newPosFull))
                }
            }

            // 退いた選手と入った選手の打順を引き継ぐ（explicitOrder 指定のある入場選手を先に該当打順の退場選手とペアリング）
            val remainingOuts = outAssignments.toMutableList()
            val remainingIns = inAssignments.toMutableList()
            val paired = mutableListOf<Pair<Pair<Player, String>, Triple<Player, String, Int?>>>()

            val explicitIns = remainingIns.filter { it.third != null }
            for (inEntry in explicitIns) {
                val order = inEntry.third ?: continue
                val outIdx = remainingOuts.indexOfFirst { (outP, _) -> effectiveMap[outP.id]?.battingOrder == order }
                if (outIdx >= 0) {
                    val outEntry = remainingOuts.removeAt(outIdx)
                    remainingIns.remove(inEntry)
                    paired.add(outEntry to inEntry)
                }
            }
            val fallbackPairCount = minOf(remainingOuts.size, remainingIns.size)
            repeat(fallbackPairCount) {
                paired.add(remainingOuts.removeAt(0) to remainingIns.removeAt(0))
            }

            for ((outEntry, inEntry) in paired) {
                val (outP, outNewPos) = outEntry
                val (inP, inNewPos, explicitOrder) = inEntry

                val outLineup = effectiveMap[outP.id]
                val inheritedOrder = explicitOrder ?: outLineup?.battingOrder ?: 0

                effectiveMap[inP.id] = (effectiveMap[inP.id] ?: GameLineup(
                    gameId = simGameId,
                    playerId = inP.id,
                    teamId = teamId,
                    battingOrder = inheritedOrder,
                    position = inNewPos,
                    isStarter = true
                )).copy(
                    battingOrder = inheritedOrder,
                    position = inNewPos,
                    isStarter = true
                )

                effectiveMap[outP.id] = (effectiveMap[outP.id] ?: GameLineup(
                    gameId = simGameId,
                    playerId = outP.id,
                    teamId = teamId,
                    battingOrder = 0,
                    position = outNewPos,
                    isStarter = false
                )).copy(
                    battingOrder = 0,
                    position = outNewPos,
                    isStarter = false
                )
            }

            // ペアにならなかった退いた選手
            for ((outP, outNewPos) in remainingOuts) {
                effectiveMap[outP.id] = (effectiveMap[outP.id] ?: GameLineup(
                    gameId = simGameId,
                    playerId = outP.id,
                    teamId = teamId,
                    battingOrder = 0,
                    position = outNewPos,
                    isStarter = false
                )).copy(
                    battingOrder = 0,
                    position = outNewPos,
                    isStarter = false
                )
            }

            // ペアにならなかった入る選手（空き枠投入時も対象打順を保持）
            for ((inP, inNewPos, explicitOrder) in remainingIns) {
                val existingOrder = effectiveMap[inP.id]?.battingOrder ?: 0
                val restoredOrder = explicitOrder ?: existingOrder
                effectiveMap[inP.id] = (effectiveMap[inP.id] ?: GameLineup(
                    gameId = simGameId,
                    playerId = inP.id,
                    teamId = teamId,
                    battingOrder = restoredOrder,
                    position = inNewPos,
                    isStarter = true
                )).copy(
                    battingOrder = restoredOrder,
                    position = inNewPos,
                    isStarter = true
                )
            }

            // スタメン同士の守備位置変更など通常の割り当て
            for ((p, newPosFull) in regularAssignments) {
                val current = effectiveMap[p.id]
                if (current != null) {
                    effectiveMap[p.id] = current.copy(
                        position = newPosFull,
                        isStarter = (newPosFull != "控え" && newPosFull != "休み")
                    )
                }
            }
        }

        return effectiveMap.values.toList()
    }

    /**
     * 指定イニングの直前のイニングラベルを返す（"1回" -> "スタメン"、"3回" -> "2回"）。
     */
    fun previousInningLabel(inningLabel: String): String {
        val num = inningNumber(inningLabel) ?: return "スタメン"
        return if (num <= 1) "スタメン" else "${num - 1}回"
    }

    /**
     * 前イニングのラインナップと編集後のラインナップの差分から、
     * 該当イニングの SubStep リストを自動生成する。
     * 差分がなければ空リストを返す（元に戻した場合に不要なステップが残らない）。
     */
    fun generateSubStepsFromDiff(
        inningLabel: String,
        prevLineups: List<GameLineup>,
        nextLineups: List<GameLineup>,
        teamPlayers: List<Player>,
        maxBattingOrder: Int,
        useDH: Boolean,
        baseId: Long = System.currentTimeMillis()
    ): List<SubStep> {
        val playerById = teamPlayers.associateBy { it.id }
        val prevById = prevLineups.associateBy { it.playerId }
        val nextById = nextLineups.associateBy { it.playerId }

        val generated = mutableListOf<SubStep>()
        val handledPlayerIds = mutableSetOf<Long>()
        var idOffset = 0L

        fun nextStepId(): Long = baseId + (idOffset++)

        // 1. 打順枠（1..maxBattingOrder）および DH 投手枠（battingOrder == 0）の選手交代をペア検出
        val slotOrders = (1..maxBattingOrder).toMutableList()
        if (useDH) {
            slotOrders.add(0)
        }

        for (order in slotOrders) {
            val prevSlot = prevLineups.find { it.isStarter && it.battingOrder == order }
            val nextSlot = nextLineups.find { it.isStarter && it.battingOrder == order }

            if (prevSlot?.playerId == nextSlot?.playerId) continue

            val outgoingSlot = prevSlot?.takeUnless { nextById[it.playerId]?.isStarter == true }
            val incomingSlot = nextSlot?.takeUnless { prevById[it.playerId]?.isStarter == true }

            if (outgoingSlot != null && incomingSlot != null) {
                val outPlayer = playerById[outgoingSlot.playerId]
                val inPlayer = playerById[incomingSlot.playerId]
                if (outPlayer != null && inPlayer != null) {
                    val outPosShort = outgoingSlot.position.toPositionShort()
                    val inPosShort = incomingSlot.position.toPositionShort()
                    val prefix = if (outPosShort == "投" || inPosShort == "投") "投手交代:" else "交代:"
                    val outDest = nextById[outgoingSlot.playerId]?.position?.toPositionShort()
                        ?.takeIf { it == "控" || it == "休" } ?: "控"
                    val desc = "$prefix ${outPlayer.name} ($outPosShort→$outDest) ➡ ${inPlayer.name} (控→$inPosShort)"
                    generated.add(
                        SubStep(
                            id = nextStepId(),
                            inning = inningLabel,
                            description = desc,
                            playerId = inPlayer.id,
                            outPlayerId = outgoingSlot.playerId,
                            inPlayerId = incomingSlot.playerId
                        )
                    )
                    handledPlayerIds.add(outgoingSlot.playerId)
                    handledPlayerIds.add(incomingSlot.playerId)
                }
            } else if (outgoingSlot != null) {
                val outPlayer = playerById[outgoingSlot.playerId]
                if (outPlayer != null) {
                    val outPosShort = outgoingSlot.position.toPositionShort()
                    val outDest = nextById[outgoingSlot.playerId]?.position?.toPositionShort() ?: "控"
                    generated.add(
                        SubStep(
                            id = nextStepId(),
                            inning = inningLabel,
                            description = "${outPlayer.name}: $outPosShort → $outDest"
                        )
                    )
                    handledPlayerIds.add(outgoingSlot.playerId)
                }
            } else if (incomingSlot != null) {
                val inPlayer = playerById[incomingSlot.playerId]
                if (inPlayer != null) {
                    val inPosShort = incomingSlot.position.toPositionShort()
                    val orderSuffix = if (incomingSlot.battingOrder > 0) " (${incomingSlot.battingOrder}番)" else ""
                    generated.add(
                        SubStep(
                            id = nextStepId(),
                            inning = inningLabel,
                            description = "${inPlayer.name}: 控 → $inPosShort$orderSuffix",
                            targetBattingOrder = incomingSlot.battingOrder.takeIf { it > 0 },
                            playerId = inPlayer.id
                        )
                    )
                    handledPlayerIds.add(incomingSlot.playerId)
                }
            }
        }

        // 2. スタメン同士の守備位置変更（打順は変わらない）
        val positionChanges = mutableListOf<Triple<Player, String, String>>()
        for (player in teamPlayers) {
            if (player.id in handledPlayerIds) continue
            val prev = prevById[player.id]
            val next = nextById[player.id]
            val prevPos = prev?.position?.toPositionShort() ?: "控"
            val nextPos = next?.position?.toPositionShort() ?: "控"
            if (prevPos != nextPos && prev?.isStarter == true && next?.isStarter == true) {
                positionChanges.add(Triple(player, prevPos, nextPos))
            }
        }

        if (positionChanges.isNotEmpty()) {
            val involvesPitcher = positionChanges.any { it.second == "投" || it.third == "投" }
            val desc = when (positionChanges.size) {
                1 -> {
                    val (p, fromPos, toPos) = positionChanges[0]
                    val prefix = if (involvesPitcher) "投手交代:" else "守備変更:"
                    "$prefix ${p.name} ($fromPos→$toPos)"
                }
                2 -> {
                    val (p1, f1, t1) = positionChanges[0]
                    val (p2, f2, t2) = positionChanges[1]
                    val prefix = if (involvesPitcher) "投手交代:" else "守備変更:"
                    val sep = if (f1 == t2 && f2 == t1) "↔" else "➡"
                    "$prefix ${p1.name} ($f1→$t1) $sep ${p2.name} ($f2→$t2)"
                }
                else -> {
                    val prefix = if (involvesPitcher) "投手交代:" else "守備ローテーション:"
                    val parts = positionChanges.map { (p, f, t) -> "${p.name} ($f→$t)" }
                    "$prefix ${parts.joinToString(" ➡ ")}"
                }
            }
            generated.add(SubStep(id = nextStepId(), inning = inningLabel, description = desc))
        }

        return generated
    }

    /**
     * イニング × 選手の守備・出場マトリクス表データを構築する。
     */
    fun buildInningMatrix(
        starterLineups: List<GameLineup>,
        subSteps: List<SubStep>,
        teamPlayers: List<Player>,
        simGameId: Long,
        teamId: Long,
        isTeeBall: Boolean,
        isTossBall: Boolean,
        useDH: Boolean,
        maxInnings: Int = 7,
        hideRestingPlayers: Boolean = true
    ): Pair<List<String>, List<PlayerInningRow>> {
        val highestSubInning = subSteps.mapNotNull { inningNumber(it.inning) }.maxOrNull() ?: 0
        val displayMax = maxOf(maxInnings, highestSubInning).coerceAtMost(15)
        val inningLabels = (1..displayMax).map { "${it}回" }

        // 各イニングの実効ラインナップを事前算出
        val starterById = starterLineups.associateBy { it.playerId }
        val lineupsByInning: List<Map<Long, GameLineup>> = inningLabels.map { label ->
            computeEffectiveLineups(
                starterLineups = starterLineups,
                subSteps = subSteps,
                targetInning = label,
                teamPlayers = teamPlayers,
                simGameId = simGameId,
                teamId = teamId,
                isTeeBall = isTeeBall,
                isTossBall = isTossBall
            ).associateBy { it.playerId }
        }

        // 選手の並び順：スタメン（打順1..N）→ DH投手 → 控え（背番号順）→ 休み（背番号順）
        val sortedPlayers = teamPlayers
            .filter { p ->
                if (!hideRestingPlayers) true
                else starterById[p.id]?.position != "休み"
            }
            .sortedWith(
                compareBy<Player>(
                    { p ->
                        val lp = starterById[p.id]
                        when {
                            lp?.isStarter == true && lp.battingOrder > 0 -> 0
                            lp?.isStarter == true && useDH && lp.position == "ピッチャー" -> 1
                            lp?.position == "休み" -> 3
                            else -> 2
                        }
                    },
                    { p ->
                        val lp = starterById[p.id]
                        if (lp?.isStarter == true && lp.battingOrder > 0) lp.battingOrder else Int.MAX_VALUE
                    },
                    { !it.hasUniformNumber },
                    { if (it.hasUniformNumber) it.defaultUniformNumber else Int.MAX_VALUE },
                    { it.name }
                )
            )

        val rows = sortedPlayers.map { player ->
            val startLp = starterById[player.id]
            val startPosFull = startLp?.position ?: "控え"
            val isResting = startPosFull == "休み"
            val isDhPitcher = useDH && startLp?.isStarter == true && startLp.position == "ピッチャー" && startLp.battingOrder == 0

            var prevPosShort = startPosFull.toPositionShort()
            var activeCount = 0

            val cells = inningLabels.mapIndexed { idx, label ->
                val lp = lineupsByInning[idx][player.id]
                val posFull = lp?.position ?: "控え"
                val posShort = posFull.toPositionShort()
                val isStarter = lp?.isStarter == true
                if (isStarter) activeCount++

                val changed = posShort != prevPosShort
                prevPosShort = posShort

                InningCell(
                    inningLabel = label,
                    positionShort = posShort,
                    positionFull = posFull,
                    isStarter = isStarter,
                    isChangedFromPrev = changed
                )
            }

            PlayerInningRow(
                player = player,
                initialBattingOrder = if (startLp?.isStarter == true) startLp.battingOrder else 0,
                isDhPitcher = isDhPitcher,
                isResting = isResting,
                cells = cells,
                activeInningCount = activeCount
            )
        }

        return Pair(inningLabels, rows)
    }
}
