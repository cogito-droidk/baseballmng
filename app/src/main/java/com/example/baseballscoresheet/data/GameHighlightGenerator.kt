package com.example.baseballscoresheet.data

import com.example.baseballscoresheet.ui.score.BatterGameStats
import com.example.baseballscoresheet.ui.score.GameStateReducer
import com.example.baseballscoresheet.ui.score.LiveGameState
import com.example.baseballscoresheet.ui.score.PitcherGameStats

/**
 * 試合ハイライト・LINE速報テキストにおける選手名のプライバシー表記モード。
 */
enum class PlayerNamePrivacyMode(val label: String) {
    FULL_NAME("フルネーム"),
    SURNAME_ONLY("姓のみ"),
    INITIAL("イニシャル"),
    UNIFORM_NUMBER_ONLY("背番号のみ")
}

/**
 * ハイライトの対象チーム範囲。
 */
enum class HighlightTeamScope(val label: String) {
    ALL_TEAMS("両チーム"),
    MY_TEAM_ONLY("自チームのみ")
}

/**
 * 試合ハイライトテキスト生成オプション。
 */
data class GameHighlightOptions(
    val privacyMode: PlayerNamePrivacyMode = PlayerNamePrivacyMode.FULL_NAME,
    val teamScope: HighlightTeamScope = HighlightTeamScope.ALL_TEAMS,
    val includeScoreboard: Boolean = true,
    val includeKeyMoments: Boolean = true,
    val includePlayerHighlights: Boolean = true,
    val includePitchingSummary: Boolean = true
)

/**
 * 試合の見どころ1件分。
 */
data class HighlightKeyMoment(
    val inning: Int,
    val isTop: Boolean,
    val tag: String,
    val description: String,
    val priority: Int,
    val sequenceOrder: Int
)

/**
 * 自動生成された試合ハイライト結果。
 */
data class GameHighlightResult(
    val summaryLines: List<String>,
    val scoreboardLines: List<String>,
    val keyMoments: List<HighlightKeyMoment>,
    val battingHighlights: List<String>,
    val pitchingHighlights: List<String>,
    val fullText: String
)

/**
 * 記録済みスコアデータから、LINEグループ等へそのまま貼り付けられる
 * 試合速報・ハイライトテキストを自動生成する純粋ロジック。
 *
 * 打席・安打・盗塁・投球数等の判定はすべて [PlayClassification] を単一ソースとして参照する。
 */
object GameHighlightGenerator {

    private val SPACE_SPLIT_REGEX = Regex("""[\s\u3000]+""")
    private val TIME_HHMM_REGEX = Regex("""^(\d{1,2}):(\d{2})$""")

    /**
     * プライバシー設定に応じて選手名をフォーマットする。
     */
    fun formatPlayerName(
        player: Player?,
        mode: PlayerNamePrivacyMode,
        fallbackLabel: String = "選手"
    ): String {
        if (player == null) return fallbackLabel
        val trimmedName = player.name.trim()
        return when (mode) {
            PlayerNamePrivacyMode.FULL_NAME -> {
                trimmedName.ifEmpty { fallbackLabel }
            }
            PlayerNamePrivacyMode.SURNAME_ONLY -> {
                if (trimmedName.isEmpty()) {
                    fallbackLabel
                } else {
                    val parts = trimmedName.split(SPACE_SPLIT_REGEX).filter { it.isNotEmpty() }
                    when {
                        parts.size >= 2 -> parts.first()
                        trimmedName.length >= 4 -> trimmedName.take(2)
                        else -> trimmedName
                    }
                }
            }
            PlayerNamePrivacyMode.INITIAL -> {
                formatAsInitial(player, fallbackLabel)
            }
            PlayerNamePrivacyMode.UNIFORM_NUMBER_ONLY -> {
                if (player.hasUniformNumber) "#${player.defaultUniformNumber}" else fallbackLabel
            }
        }
    }

    private fun formatAsInitial(player: Player, fallbackLabel: String): String {
        val kanaParts = player.kana.trim().split(SPACE_SPLIT_REGEX).filter { it.isNotEmpty() }
        if (kanaParts.isNotEmpty()) {
            val initials = kanaParts.mapNotNull { part -> kanaCharToRomanInitial(part.first()) }
            if (initials.isNotEmpty()) {
                return initials.joinToString(".") + "."
            }
        }
        val nameParts = player.name.trim().split(SPACE_SPLIT_REGEX).filter { it.isNotEmpty() }
        if (nameParts.isEmpty()) return fallbackLabel

        // かな未設定でも英字名なら英字イニシャルを返す
        val asciiInitials = nameParts.mapNotNull { part ->
            val first = part.first()
            if (first in 'A'..'Z' || first in 'a'..'z') first.uppercaseChar().toString() else null
        }
        if (asciiInitials.size == nameParts.size) {
            return asciiInitials.joinToString(".") + "."
        }

        // 日本語名でかな未設定の場合：各パートの先頭文字（または1文字＋伏字）で匿名化
        return if (nameParts.size >= 2) {
            nameParts.joinToString("・") { it.take(1) }
        } else {
            "${nameParts.first().take(1)}."
        }
    }

    private fun kanaCharToRomanInitial(ch: Char): String? {
        // カタカナをひらがなへ正規化
        val hira = if (ch in '\u30A1'..'\u30F6') (ch.code - 0x60).toChar() else ch
        return when (hira) {
            'あ', 'ぁ' -> "A"
            'い', 'ぃ' -> "I"
            'う', 'ぅ', 'ゔ' -> "U"
            'え', 'ぇ' -> "E"
            'お', 'ぉ' -> "O"
            'か', 'き', 'く', 'け', 'こ' -> "K"
            'が', 'ぎ', 'ぐ', 'げ', 'ご' -> "G"
            'さ', 'し', 'す', 'せ', 'そ' -> "S"
            'ざ', 'じ', 'ず', 'ぜ', 'ぞ' -> "Z"
            'た', 'ち', 'つ', 'て', 'と', 'っ' -> "T"
            'だ', 'ぢ', 'づ', 'で', 'ど' -> "D"
            'な', 'に', 'ぬ', 'ね', 'の', 'ん' -> "N"
            'は', 'ひ', 'へ', 'ほ' -> "H"
            'ふ' -> "F"
            'ば', 'び', 'ぶ', 'べ', 'ぼ' -> "B"
            'ぱ', 'ぴ', 'ぷ', 'ぺ', 'ぽ' -> "P"
            'ま', 'み', 'む', 'め', 'も' -> "M"
            'や', 'ゆ', 'よ', 'ゃ', 'ゅ', 'ょ' -> "Y"
            'ら', 'り', 'る', 'れ', 'ろ' -> "R"
            'わ', 'を', 'ゎ' -> "W"
            else -> if (ch in 'A'..'Z' || ch in 'a'..'z') ch.uppercaseChar().toString() else null
        }
    }

    /**
     * 開始時刻と終了時刻（HH:mm）から試合所要時間を整形する。
     */
    fun formatGameDuration(startTime: String, endTime: String): String? {
        val startMin = parseMinutesOfDay(startTime) ?: return null
        val endMin = parseMinutesOfDay(endTime) ?: return null
        val diff = endMin - startMin
        if (diff <= 0) return null
        val hours = diff / 60
        val minutes = diff % 60
        return when {
            hours > 0 && minutes > 0 -> "${hours}時間${minutes}分"
            hours > 0 -> "${hours}時間"
            else -> "${minutes}分"
        }
    }

    private fun parseMinutesOfDay(raw: String): Int? {
        val match = TIME_HHMM_REGEX.matchEntire(raw.trim()) ?: return null
        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }

    /**
     * 試合データ一式からハイライト・LINE速報テキストを生成する。
     */
    fun generate(
        game: Game,
        visitorTeam: Team?,
        homeTeam: Team?,
        liveState: LiveGameState,
        pitchRecords: List<PitchRecord>,
        allPlayers: List<Player>,
        visitorPitchers: List<Pair<Player, PitcherGameStats>>,
        homePitchers: List<Pair<Player, PitcherGameStats>>,
        options: GameHighlightOptions = GameHighlightOptions()
    ): GameHighlightResult {
        val sortedRecords = pitchRecords.sortedBy { it.id }
        val playerMap = allPlayers.associateBy { it.id }
        val visitorName = visitorTeam?.name?.ifBlank { "先攻" } ?: "先攻"
        val homeName = homeTeam?.name?.ifBlank { "後攻" } ?: "後攻"
        val visitorAbbr = visitorTeam?.abbreviation?.ifBlank { visitorName.take(2) } ?: "先攻"
        val homeAbbr = homeTeam?.abbreviation?.ifBlank { homeName.take(2) } ?: "後攻"
        val totalVisitor = liveState.visitorTotalRuns
        val totalHome = liveState.homeTotalRuns

        val myTeamIsVisitor = visitorTeam?.isMyTeam == true
        val myTeamIsHome = homeTeam?.isMyTeam == true
        val hasMyTeam = myTeamIsVisitor || myTeamIsHome
        val effectiveMyTeamOnly = options.teamScope == HighlightTeamScope.MY_TEAM_ONLY && hasMyTeam

        val summaryLines = buildSummaryLines(
            game = game,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            visitorName = visitorName,
            homeName = homeName,
            totalVisitor = totalVisitor,
            totalHome = totalHome,
            sortedRecords = sortedRecords,
            visitorPitchers = visitorPitchers,
            homePitchers = homePitchers,
            visitorAbbr = visitorAbbr,
            homeAbbr = homeAbbr
        )

        val scoreboardLines = if (options.includeScoreboard) {
            buildScoreboardLines(
                game = game,
                liveState = liveState,
                visitorAbbr = visitorAbbr,
                homeAbbr = homeAbbr
            )
        } else {
            emptyList()
        }

        val keyMoments = if (options.includeKeyMoments) {
            extractKeyMoments(
                game = game,
                sortedRecords = sortedRecords,
                playerMap = playerMap,
                visitorAbbr = visitorAbbr,
                homeAbbr = homeAbbr,
                privacyMode = options.privacyMode,
                myTeamOnly = effectiveMyTeamOnly,
                myTeamIsVisitor = myTeamIsVisitor
            )
        } else {
            emptyList()
        }

        val battingHighlights = if (options.includePlayerHighlights) {
            extractBattingHighlights(
                liveState = liveState,
                allPlayers = allPlayers,
                visitorTeamId = game.visitorTeamId,
                homeTeamId = game.homeTeamId,
                privacyMode = options.privacyMode,
                myTeamOnly = effectiveMyTeamOnly,
                myTeamIsVisitor = myTeamIsVisitor,
                myTeamIsHome = myTeamIsHome
            )
        } else {
            emptyList()
        }

        val pitchingHighlights = if (options.includePitchingSummary) {
            extractPitchingHighlights(
                visitorPitchers = visitorPitchers,
                homePitchers = homePitchers,
                visitorAbbr = visitorAbbr,
                homeAbbr = homeAbbr,
                privacyMode = options.privacyMode,
                myTeamOnly = effectiveMyTeamOnly,
                myTeamIsVisitor = myTeamIsVisitor,
                myTeamIsHome = myTeamIsHome
            )
        } else {
            emptyList()
        }

        val fullText = assembleFullText(
            summaryLines = summaryLines,
            scoreboardLines = scoreboardLines,
            keyMoments = keyMoments,
            battingHighlights = battingHighlights,
            pitchingHighlights = pitchingHighlights
        )

        return GameHighlightResult(
            summaryLines = summaryLines,
            scoreboardLines = scoreboardLines,
            keyMoments = keyMoments,
            battingHighlights = battingHighlights,
            pitchingHighlights = pitchingHighlights,
            fullText = fullText
        )
    }

    private fun buildSummaryLines(
        game: Game,
        visitorTeam: Team?,
        homeTeam: Team?,
        visitorName: String,
        homeName: String,
        totalVisitor: Int,
        totalHome: Int,
        sortedRecords: List<PitchRecord>,
        visitorPitchers: List<Pair<Player, PitcherGameStats>>,
        homePitchers: List<Pair<Player, PitcherGameStats>>,
        visitorAbbr: String,
        homeAbbr: String
    ): List<String> = buildList {
        val headerLabel = if (game.isFinished) "⚾【試合結果・ハイライト】" else "⚾【試合速報（途中経過）】"
        add(headerLabel)
        if (game.tournamentName.isNotBlank()) {
            add("🏆 ${game.tournamentName.trim()}")
        }
        val timeRange = buildTimeRangeText(game.startTime, game.endTime)
        val dateLine = if (timeRange.isNotEmpty()) "📅 ${game.date} $timeRange" else "📅 ${game.date}"
        add(dateLine)
        if (game.location.isNotBlank()) {
            add("🏟 ${game.location.trim()}")
        }
        add("─────────────────")
        val endReasonSuffix = if (game.endReason.isNotBlank()) "（${game.endReason}）" else ""
        add("$visitorName $totalVisitor - $totalHome $homeName$endReasonSuffix")

        val outcomeLine = resolveOutcomeLine(
            game = game,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            visitorName = visitorName,
            homeName = homeName,
            totalVisitor = totalVisitor,
            totalHome = totalHome
        )
        if (outcomeLine != null) {
            add(outcomeLine)
        }
        add("─────────────────")

        val visitorPitchTotal = resolveTeamPitchTotal(visitorPitchers, sortedRecords, isVisitorPitching = true)
        val homePitchTotal = resolveTeamPitchTotal(homePitchers, sortedRecords, isVisitorPitching = false)
        if (visitorPitchTotal > 0 || homePitchTotal > 0) {
            add("⏱ 総投球数: $visitorAbbr ${visitorPitchTotal}球 / $homeAbbr ${homePitchTotal}球")
        }
    }

    private fun buildTimeRangeText(startTime: String, endTime: String): String {
        val s = startTime.trim()
        val e = endTime.trim()
        val duration = formatGameDuration(s, e)
        return when {
            s.isNotEmpty() && e.isNotEmpty() && duration != null -> "$s〜$e（$duration）"
            s.isNotEmpty() && e.isNotEmpty() -> "$s〜$e"
            s.isNotEmpty() -> "$s〜"
            e.isNotEmpty() -> "〜$e"
            else -> ""
        }
    }

    private fun resolveOutcomeLine(
        game: Game,
        visitorTeam: Team?,
        homeTeam: Team?,
        visitorName: String,
        homeName: String,
        totalVisitor: Int,
        totalHome: Int
    ): String? {
        if (!game.isFinished) return null
        val myIsVisitor = visitorTeam?.isMyTeam == true
        val myIsHome = homeTeam?.isMyTeam == true
        val reason = game.endReason.trim()
        if (reason == "抽選勝ち" || reason == "抽選負け") {
            return if (reason == "抽選勝ち") "✨ 抽選勝利！" else "試合終了（抽選負け）"
        }
        if (totalVisitor == totalHome) {
            return "🤝 引き分け"
        }
        val visitorWon = totalVisitor > totalHome
        return when {
            myIsVisitor && visitorWon -> "✨ $visitorName 勝利！"
            myIsHome && !visitorWon -> "✨ $homeName 勝利！"
            myIsVisitor && !visitorWon -> "結果: $visitorName 敗戦"
            myIsHome && visitorWon -> "結果: $homeName 敗戦"
            visitorWon -> "✨ $visitorName 勝利"
            else -> "✨ $homeName 勝利"
        }
    }

    private fun resolveTeamPitchTotal(
        pitchers: List<Pair<Player, PitcherGameStats>>,
        sortedRecords: List<PitchRecord>,
        isVisitorPitching: Boolean
    ): Int {
        val fromStats = pitchers.sumOf { it.second.pitchCount }
        if (fromStats > 0) return fromStats
        // 先攻の投手は後攻攻撃時 (isTop == false) に投げる
        return sortedRecords.count { rec ->
            rec.isTop == !isVisitorPitching && PlayClassification.isCountedPitch(rec)
        }
    }

    private fun buildScoreboardLines(
        game: Game,
        liveState: LiveGameState,
        visitorAbbr: String,
        homeAbbr: String
    ): List<String> {
        val maxInn = maxOf(
            liveState.inning,
            liveState.visitorInningScores.size,
            liveState.homeInningScores.size
        ).coerceAtLeast(1)
        val totalVisitor = liveState.visitorTotalRuns
        val totalHome = liveState.homeTotalRuns
        val vStats = liveState.visitorTeamStats
        val hStats = liveState.homeTeamStats

        val headerInnings = (1..maxInn).joinToString(" ") { it.toString() }
        val vLine = (1..maxInn).joinToString(" ") { inn ->
            GameStateReducer.resolveScoreboardCellText(
                inning = inn,
                isTopTeam = true,
                currentInning = liveState.inning,
                currentIsTop = liveState.isTop,
                isGameFinished = game.isFinished,
                score = liveState.visitorInningScores.getOrNull(inn - 1),
                hasTeamBattedInInning = inn in liveState.visitorBattedInnings,
                visitorTotalRuns = totalVisitor,
                homeTotalRuns = totalHome,
                emptyPlaceholder = "-"
            )
        }
        val hLine = (1..maxInn).joinToString(" ") { inn ->
            GameStateReducer.resolveScoreboardCellText(
                inning = inn,
                isTopTeam = false,
                currentInning = liveState.inning,
                currentIsTop = liveState.isTop,
                isGameFinished = game.isFinished,
                score = liveState.homeInningScores.getOrNull(inn - 1),
                hasTeamBattedInInning = inn in liveState.homeBattedInnings,
                visitorTotalRuns = totalVisitor,
                homeTotalRuns = totalHome,
                emptyPlaceholder = "-"
            )
        }
        val vLabel = visitorAbbr.take(2)
        val hLabel = homeAbbr.take(2)
        return listOf(
            "【スコア】",
            "回  : $headerInnings | 計 安 失",
            "$vLabel: $vLine | ${vStats.runs} ${vStats.hits} ${vStats.errors}",
            "$hLabel: $hLine | ${hStats.runs} ${hStats.hits} ${hStats.errors}"
        )
    }

    private fun extractKeyMoments(
        game: Game,
        sortedRecords: List<PitchRecord>,
        playerMap: Map<Long, Player>,
        visitorAbbr: String,
        homeAbbr: String,
        privacyMode: PlayerNamePrivacyMode,
        myTeamOnly: Boolean,
        myTeamIsVisitor: Boolean
    ): List<HighlightKeyMoment> {
        val candidates = mutableListOf<HighlightKeyMoment>()
        val lastScoringRecordId = sortedRecords.lastOrNull { it.runsScored > 0 }?.id

        var vScore = 0
        var hScore = 0
        var seq = 0

        for (rec in sortedRecords) {
            val isOffenseMyTeam = if (rec.isTop) myTeamIsVisitor else !myTeamIsVisitor
            val teamLabel = if (rec.isTop) visitorAbbr else homeAbbr
            val halfLabel = "${rec.inning}回${if (rec.isTop) "表" else "裏"}"
            val batter = playerMap[rec.batterId]
            val batterName = formatPlayerName(batter, privacyMode)

            if (rec.runsScored > 0) {
                val vBefore = vScore
                val hBefore = hScore
                if (rec.isTop) vScore += rec.runsScored else hScore += rec.runsScored
                val vAfter = vScore
                val hAfter = hScore

                val offBefore = if (rec.isTop) vBefore else hBefore
                val defBefore = if (rec.isTop) hBefore else vBefore
                val offAfter = if (rec.isTop) vAfter else hAfter
                val defAfter = if (rec.isTop) hAfter else vAfter

                if (!myTeamOnly || isOffenseMyTeam) {
                    val isWalkOff = game.isFinished &&
                        !rec.isTop &&
                        rec.id == lastScoringRecordId &&
                        (game.endReason == "サヨナラ" || (offBefore <= defBefore && offAfter > defAfter && rec.inning >= game.maxInnings))
                    val isFirstScore = vBefore == 0 && hBefore == 0
                    val isComeback = offBefore < defBefore && offAfter > defAfter
                    val isGoAhead = offBefore == defBefore && offBefore > 0 && offAfter > defAfter
                    val isTie = offBefore < defBefore && offAfter == defAfter
                    val isHomeRun = isHomeRunDetail(rec.playResultDetail)
                    val isExtraBase = isExtraBaseHitDetail(rec.playResultDetail)

                    val (tag, priority) = when {
                        isWalkOff -> "サヨナラ" to 100
                        isComeback -> "逆転" to 90
                        isGoAhead -> "勝ち越し" to 85
                        isFirstScore -> "先制" to 80
                        isTie -> "同点" to 75
                        isHomeRun -> "本塁打" to 70
                        isExtraBase || rec.runsScored >= 2 -> "追加点" to 60
                        else -> null to 0
                    }

                    if (tag != null) {
                        val playPhrase = describeScoringPlay(rec, batterName)
                        val scoreText = "$vAfter-$hAfter"
                        val runsSuffix = if (rec.runsScored >= 2) "（${rec.runsScored}点・$scoreText）" else "（$scoreText）"
                        candidates.add(
                            HighlightKeyMoment(
                                inning = rec.inning,
                                isTop = rec.isTop,
                                tag = tag,
                                description = "${halfLabel}【$tag】$teamLabel $playPhrase$runsSuffix",
                                priority = priority,
                                sequenceOrder = seq++
                            )
                        )
                    }
                }
            } else if (!myTeamOnly || isOffenseMyTeam) {
                // 無得点プレーでも長打や好走塁（盗塁）を補助ハイライト候補に
                val stolenRunner = rec.runnerMovements
                    .firstOrNull { PlayClassification.isStolenBaseMovement(rec, it) }
                when {
                    isTripleDetail(rec.playResultDetail) -> {
                        candidates.add(
                            HighlightKeyMoment(
                                inning = rec.inning,
                                isTop = rec.isTop,
                                tag = "長打",
                                description = "${halfLabel}【長打】$teamLabel ${batterName}が三塁打",
                                priority = 40,
                                sequenceOrder = seq++
                            )
                        )
                    }
                    rec.playResultDetail == "重盗" -> {
                        candidates.add(
                            HighlightKeyMoment(
                                inning = rec.inning,
                                isTop = rec.isTop,
                                tag = "好走塁",
                                description = "${halfLabel}【好走塁】$teamLabel 重盗成功",
                                priority = 35,
                                sequenceOrder = seq++
                            )
                        )
                    }
                    stolenRunner != null && stolenRunner.toBase == 3 -> {
                        val runnerName = formatPlayerName(playerMap[stolenRunner.playerId], privacyMode)
                        candidates.add(
                            HighlightKeyMoment(
                                inning = rec.inning,
                                isTop = rec.isTop,
                                tag = "好走塁",
                                description = "${halfLabel}【好走塁】$teamLabel ${runnerName}が三盗成功",
                                priority = 30,
                                sequenceOrder = seq++
                            )
                        )
                    }
                }
            }
        }

        // 優先度上位を最大6件選出し、読みやすい時系列順に戻す
        return candidates
            .sortedWith(compareByDescending<HighlightKeyMoment> { it.priority }.thenBy { it.sequenceOrder })
            .take(6)
            .sortedBy { it.sequenceOrder }
    }

    private fun describeScoringPlay(rec: PitchRecord, batterName: String): String {
        val detail = rec.playResultDetail.orEmpty()
        return when {
            isHomeRunDetail(detail) -> "${batterName}の${detail}"
            PlayClassification.isHit(rec) -> {
                val hitWord = when (detail) {
                    "二塁打", "エンタイトル二塁打" -> "タイムリー二塁打"
                    "三塁打" -> "タイムリー三塁打"
                    else -> "タイムリー安打"
                }
                "${batterName}の$hitWord"
            }
            PlayClassification.isSacFly(rec) -> "${batterName}の犠牲フライ"
            PlayClassification.isSacHit(rec) -> "${batterName}のスクイズ・犠打"
            PlayClassification.isWalkOrHbp(rec) -> "${batterName}の押し出し$detail"
            PlayClassification.isWildPitchRecord(rec) -> "暴投の間に生還"
            PlayClassification.isPassedBallRecord(rec) -> "捕逸の間に生還"
            rec.runnerMovements.any { PlayClassification.isStolenBaseMovement(rec, it) && it.toBase == 4 } -> {
                "ホームスチールで生還"
            }
            detail.isNotBlank() -> "${batterName}の${detail}で得点"
            else -> "得点"
        }
    }

    private fun extractBattingHighlights(
        liveState: LiveGameState,
        allPlayers: List<Player>,
        visitorTeamId: Long,
        homeTeamId: Long,
        privacyMode: PlayerNamePrivacyMode,
        myTeamOnly: Boolean,
        myTeamIsVisitor: Boolean,
        myTeamIsHome: Boolean
    ): List<String> {
        val playerMap = allPlayers.associateBy { it.id }
        val targetTeamId = when {
            !myTeamOnly -> null
            myTeamIsVisitor -> visitorTeamId
            myTeamIsHome -> homeTeamId
            else -> null
        }

        data class ScoredBatter(
            val player: Player,
            val stats: BatterGameStats,
            val score: Int
        )

        val eligible = liveState.batterStatsMap.values.mapNotNull { st ->
            val player = playerMap[st.playerId] ?: return@mapNotNull null
            if (targetTeamId != null && player.teamId != targetTeamId) return@mapNotNull null
            val impact = st.homeRuns * 6 + st.triples * 3 + st.doubles * 2 +
                st.hits * 2 + st.rbi * 2 + st.stolenBases * 2
            val isNotable = st.homeRuns > 0 || st.hits >= 2 || st.rbi >= 2 ||
                st.stolenBases >= 2 || (st.hits >= 1 && st.rbi >= 1)
            if (!isNotable && impact <= 0) return@mapNotNull null
            ScoredBatter(player, st, if (isNotable) impact + 10 else impact)
        }

        val notable = eligible.filter { it.score >= 10 }
        val pool = if (notable.isNotEmpty()) notable else eligible
        val limit = if (notable.isNotEmpty()) 5 else 3
        val selected = pool
            .sortedWith(
                compareByDescending<ScoredBatter> { it.score }
                    .thenByDescending { it.stats.hits }
                    .thenByDescending { it.stats.rbi }
                    .thenBy { it.player.id }
            )
            .take(limit)

        return selected.map { (player, st, _) ->
            val name = formatPlayerName(player, privacyMode)
            val details = buildList {
                if (st.atBats > 0 || st.hits > 0) {
                    val extraParts = buildList {
                        if (st.homeRuns > 0) add("本塁打${st.homeRuns}")
                        if (st.triples > 0) add("三塁打${st.triples}")
                        if (st.doubles > 0) add("二塁打${st.doubles}")
                    }
                    val extraText = if (extraParts.isNotEmpty()) "（${extraParts.joinToString("・")}）" else ""
                    add("${st.atBats}打数${st.hits}安打$extraText")
                }
                if (st.rbi > 0) add("${st.rbi}打点")
                if (st.stolenBases > 0) add("${st.stolenBases}盗塁")
                val walksTotal = st.walks + st.hbp
                if (st.hits == 0 && walksTotal > 0) add("${walksTotal}四死球")
            }
            "・$name：${details.joinToString(" ")}"
        }
    }

    private fun extractPitchingHighlights(
        visitorPitchers: List<Pair<Player, PitcherGameStats>>,
        homePitchers: List<Pair<Player, PitcherGameStats>>,
        visitorAbbr: String,
        homeAbbr: String,
        privacyMode: PlayerNamePrivacyMode,
        myTeamOnly: Boolean,
        myTeamIsVisitor: Boolean,
        myTeamIsHome: Boolean
    ): List<String> = buildList {
        val groups = buildList {
            if (!myTeamOnly || myTeamIsVisitor) {
                add(visitorAbbr to visitorPitchers)
            }
            if (!myTeamOnly || myTeamIsHome) {
                add(homeAbbr to homePitchers)
            }
        }

        groups.forEach { (teamLabel, pitchers) ->
            val active = pitchers.filter { it.second.pitchCount > 0 || it.second.outsRecorded > 0 }
            active.forEachIndexed { index, (player, st) ->
                val name = formatPlayerName(player, privacyMode)
                val isRelief = index > 0
                val badge = when {
                    isRelief && st.outsRecorded >= 3 && st.runsAllowed == 0 -> "【無失点リリーフ】"
                    !isRelief && st.outsRecorded >= 6 && st.runsAllowed == 0 -> "【無失点好投】"
                    st.strikeouts >= 4 -> "【好投】"
                    else -> ""
                }
                val statsParts = buildList {
                    add("${st.inningsPitchedDisplay}回")
                    if (st.runsAllowed == 0) add("無失点") else add("${st.runsAllowed}失点")
                    if (st.strikeouts > 0) add("${st.strikeouts}奪三振")
                    if (st.pitchCount > 0) add("${st.pitchCount}球")
                }
                val prefix = if (groups.size > 1) "[$teamLabel] " else ""
                add("・$prefix$name$badge：${statsParts.joinToString(" ")}")
            }
        }
    }

    private fun assembleFullText(
        summaryLines: List<String>,
        scoreboardLines: List<String>,
        keyMoments: List<HighlightKeyMoment>,
        battingHighlights: List<String>,
        pitchingHighlights: List<String>
    ): String {
        val sections = buildList {
            add(summaryLines.joinToString("\n"))
            if (scoreboardLines.isNotEmpty()) {
                add(scoreboardLines.joinToString("\n"))
            }
            if (keyMoments.isNotEmpty()) {
                val lines = listOf("【見どころ】") + keyMoments.map { "・${it.description}" }
                add(lines.joinToString("\n"))
            }
            if (battingHighlights.isNotEmpty()) {
                val lines = listOf("【個人ハイライト（打撃）】") + battingHighlights
                add(lines.joinToString("\n"))
            }
            if (pitchingHighlights.isNotEmpty()) {
                val lines = listOf("【投手リレー・成績】") + pitchingHighlights
                add(lines.joinToString("\n"))
            }
        }
        return sections.joinToString("\n\n")
    }

    private fun isHomeRunDetail(detail: String?): Boolean =
        detail == "本塁打" || detail == "ランニング本塁打"

    private fun isTripleDetail(detail: String?): Boolean =
        detail == "三塁打"

    private fun isExtraBaseHitDetail(detail: String?): Boolean =
        detail == "二塁打" || detail == "エンタイトル二塁打" || detail == "三塁打" || isHomeRunDetail(detail)
}
