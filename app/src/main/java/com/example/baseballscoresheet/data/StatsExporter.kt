package com.example.baseballscoresheet.data

enum class StatsExportKind(val label: String, val fileSuffix: String) {
    BATTING_CSV("個人打撃 CSV", "batting"),
    PITCHING_CSV("個人投球 CSV", "pitching"),
    TEAM_SUMMARY_CSV("チーム成績サマリー CSV", "team_summary"),
    SHARE_TEXT("共有用テキスト（LINE等）", "summary")
}

object StatsExporter {

    private const val UTF8_BOM = "\uFEFF"

    fun resolvePlayerLabel(
        playerName: String,
        uniformNumber: Int,
        fallbackIndex: Int,
        anonymizeNames: Boolean
    ): String {
        if (!anonymizeNames) return playerName
        return if (uniformNumber >= 0) "#$uniformNumber" else "選手${fallbackIndex + 1}"
    }

    fun export(
        kind: StatsExportKind,
        snapshot: TeamStatsSnapshot,
        periodLabel: String,
        anonymizeNames: Boolean = false,
        customMetrics: List<CustomStatsMetric> = emptyList(),
        qualifiedBatters: List<BatterStats> = snapshot.batters,
        qualifiedPitchers: List<PitcherStats> = snapshot.pitchers
    ): String = when (kind) {
        StatsExportKind.BATTING_CSV -> exportBattingCsv(snapshot, anonymizeNames, customMetrics, qualifiedBatters)
        StatsExportKind.PITCHING_CSV -> exportPitchingCsv(snapshot, anonymizeNames, customMetrics, qualifiedPitchers)
        StatsExportKind.TEAM_SUMMARY_CSV -> exportTeamSummaryCsv(snapshot, periodLabel, anonymizeNames)
        StatsExportKind.SHARE_TEXT -> exportShareText(snapshot, periodLabel, anonymizeNames, qualifiedBatters)
    }

    fun exportBattingCsv(
        snapshot: TeamStatsSnapshot,
        anonymizeNames: Boolean = false,
        customMetrics: List<CustomStatsMetric> = emptyList(),
        batters: List<BatterStats> = snapshot.batters
    ): String {
        val batterCustom = customMetrics.filter { it.target == CustomMetricTarget.BATTER }
        val sb = StringBuilder(UTF8_BOM)
        val headers = mutableListOf(
            "背番号", "選手名", "試合数", "打席数", "打数", "安打",
            "単打", "二塁打", "三塁打", "本塁打",
            "打率", "出塁率", "長打率", "OPS", "ISO", "BABIP",
            "三振率", "四球", "死球", "四死球", "三振", "BB/K", "PA/K",
            "得点", "打点", "盗塁", "犠打", "犠飛", "RP/G", "RP/PA", "得点圏打率", "球/打席"
        )
        batterCustom.forEach { headers.add(csvEscape(it.name)) }
        sb.appendLine(headers.joinToString(","))
        batters.forEachIndexed { idx, b ->
            val num = if (b.uniformNumber >= 0) b.uniformNumber.toString() else ""
            val idxInSnapshot = snapshot.batters.indexOfFirst { it.playerId == b.playerId }
            val fallbackIdx = if (idxInSnapshot >= 0) idxInSnapshot else idx
            val displayName = resolvePlayerLabel(b.playerName, b.uniformNumber, fallbackIdx, anonymizeNames)
            val cols = mutableListOf(
                num,
                csvEscape(displayName),
                b.games.toString(),
                b.pa.toString(),
                b.ab.toString(),
                b.hits.toString(),
                b.singles.toString(),
                b.doubles.toString(),
                b.triples.toString(),
                b.homeRuns.toString(),
                StatsFormatter.rate3(b.avg),
                StatsFormatter.rate3(b.obp),
                StatsFormatter.rate3(b.slg),
                StatsFormatter.rate3(b.ops),
                StatsFormatter.rate3(b.iso),
                StatsFormatter.rate3(b.babip),
                StatsFormatter.rate3(b.kRate),
                b.walks.toString(),
                b.hbp.toString(),
                b.bbAndHbp.toString(),
                b.strikeouts.toString(),
                StatsFormatter.decimal2(b.bbPerK),
                StatsFormatter.decimal1(b.paPerK),
                b.runs.toString(),
                b.rbi.toString(),
                b.stolenBases.toString(),
                b.sacHits.toString(),
                b.sacFlies.toString(),
                StatsFormatter.decimal1(b.rpPerGame),
                StatsFormatter.rate3(b.rpPerPa),
                StatsFormatter.rate3(b.rispAvg),
                StatsFormatter.decimal2(b.pitchesPerPa)
            )
            batterCustom.forEach { m ->
                val v = CustomMetricEvaluator.evaluateBatter(m.formula, b)
                cols.add(csvEscape(CustomMetricEvaluator.formatValue(v, m.format)))
            }
            sb.appendLine(cols.joinToString(","))
        }
        return sb.toString()
    }

    fun exportPitchingCsv(
        snapshot: TeamStatsSnapshot,
        anonymizeNames: Boolean = false,
        customMetrics: List<CustomStatsMetric> = emptyList(),
        pitchers: List<PitcherStats> = snapshot.pitchers
    ): String {
        val pitcherCustom = customMetrics.filter { it.target == CustomMetricTarget.PITCHER }
        val base = snapshot.teamPitching.baseInnings
        val isEarnedBasis = snapshot.teamPitching.eraRunBasis == EraRunBasis.EARNED_RUNS
        val sb = StringBuilder(UTF8_BOM)
        val headers = mutableListOf(
            "背番号", "選手名", "登板", "投球回", "投球数",
            "防御率(${base}回換算・${if (isEarnedBasis) "自責" else "失点"})", "WHIP", "奪三振率", "与四球率", "与四死球率(${base}回換算)",
            "失点", "自責点", "被安打", "奪三振", "与四球", "与死球",
            "K/BB", "K-BB%", "OPW", "奪三振アウト率", "球/回", "ストライク率"
        )
        pitcherCustom.forEach { headers.add(csvEscape(it.name)) }
        sb.appendLine(headers.joinToString(","))
        pitchers.forEachIndexed { idx, p ->
            val num = if (p.uniformNumber >= 0) p.uniformNumber.toString() else ""
            val idxInSnapshot = snapshot.pitchers.indexOfFirst { it.playerId == p.playerId }
            val fallbackIdx = if (idxInSnapshot >= 0) idxInSnapshot else idx
            val displayName = resolvePlayerLabel(p.playerName, p.uniformNumber, fallbackIdx, anonymizeNames)
            val cols = mutableListOf(
                num,
                csvEscape(displayName),
                p.games.toString(),
                p.inningsDisplay,
                p.pitchCount.toString(),
                StatsFormatter.decimal2(p.era),
                StatsFormatter.decimal2(p.whip),
                StatsFormatter.decimal2(p.kPerBase),
                StatsFormatter.decimal2(p.bbPerBase),
                StatsFormatter.decimal1(p.bbHbpPerBase),
                p.runsAllowed.toString(),
                p.earnedRuns.toString(),
                p.hitsAllowed.toString(),
                p.strikeouts.toString(),
                p.walks.toString(),
                p.hbp.toString(),
                StatsFormatter.decimal2(p.kPerBb),
                StatsFormatter.percent1(p.kMinusBbPct),
                StatsFormatter.decimal1(p.opw),
                StatsFormatter.percent1(p.kOutRate),
                StatsFormatter.decimal1(p.pitchesPerInning),
                StatsFormatter.percent1(p.strikeRate)
            )
            pitcherCustom.forEach { m ->
                val v = CustomMetricEvaluator.evaluatePitcher(m.formula, p)
                cols.add(csvEscape(CustomMetricEvaluator.formatValue(v, m.format)))
            }
            sb.appendLine(cols.joinToString(","))
        }
        return sb.toString()
    }

    fun exportTeamSummaryCsv(
        snapshot: TeamStatsSnapshot,
        periodLabel: String,
        anonymizeNames: Boolean = false
    ): String {
        val rec = snapshot.record
        val bat = snapshot.teamBatting
        val pit = snapshot.teamPitching
        val teamLabel = if (anonymizeNames) "自チーム" else (snapshot.myTeam?.name ?: "自チーム")
        val sb = StringBuilder(UTF8_BOM)
        sb.appendLine("項目,値")
        sb.appendLine("チーム名,${csvEscape(teamLabel)}")
        sb.appendLine("対象期間,${csvEscape(periodLabel)}")
        sb.appendLine("試合数,${rec.games}")
        sb.appendLine("勝,${rec.wins}")
        sb.appendLine("敗,${rec.losses}")
        sb.appendLine("分,${rec.draws}")
        sb.appendLine("勝率,${StatsFormatter.rate3(rec.winPct)}")
        sb.appendLine("総得点,${rec.runsScored}")
        sb.appendLine("総失点,${rec.runsAllowed}")
        sb.appendLine("チーム打率,${StatsFormatter.rate3(bat.avg)}")
        sb.appendLine("チーム出塁率,${StatsFormatter.rate3(bat.obp)}")
        sb.appendLine("チームOPS,${StatsFormatter.rate3(bat.ops)}")
        sb.appendLine("チーム盗塁,${bat.stolenBases}")
        val eraBasisShort = if (pit.eraRunBasis == EraRunBasis.EARNED_RUNS) "自責" else "失点"
        sb.appendLine("チーム防御率(${pit.baseInnings}回換算・$eraBasisShort),${StatsFormatter.decimal2(pit.era)}")
        sb.appendLine("チームWHIP,${StatsFormatter.decimal2(pit.whip)}")
        sb.appendLine("チーム総投球数,${pit.pitchCount}")
        sb.appendLine("チーム奪三振,${pit.strikeouts}")
        sb.appendLine("チームK/BB,${StatsFormatter.decimal2(pit.kPerBb)}")
        return sb.toString()
    }

    fun exportShareText(
        snapshot: TeamStatsSnapshot,
        periodLabel: String,
        anonymizeNames: Boolean = false,
        qualifiedBatters: List<BatterStats> = snapshot.batters
    ): String {
        val teamName = if (anonymizeNames) "自チーム" else (snapshot.myTeam?.name ?: "自チーム")
        val rec = snapshot.record
        val bat = snapshot.teamBatting
        val pit = snapshot.teamPitching
        val diffSign = if (rec.runDiff > 0) "+" else ""

        return buildString {
            appendLine("⚾ $teamName 成績まとめ（$periodLabel）")
            appendLine("━━━━━━━━━━━━━━━━")
            appendLine("■ チーム戦績（${rec.games}試合）")
            appendLine("${rec.wins}勝 ${rec.losses}敗 ${rec.draws}分（勝率 ${StatsFormatter.rate3(rec.winPct)}）")
            appendLine("得点 ${rec.runsScored} / 失点 ${rec.runsAllowed}（得失点差 $diffSign${rec.runDiff}）")
            appendLine()
            appendLine("■ チーム打撃")
            appendLine("打率 ${StatsFormatter.rate3(bat.avg)} / 出塁率 ${StatsFormatter.rate3(bat.obp)} / OPS ${StatsFormatter.rate3(bat.ops)}")
            appendLine("安打 ${bat.hits}（本${bat.homeRuns}） / 四死球 ${bat.bbAndHbp} / 三振 ${bat.strikeouts} / 盗塁 ${bat.stolenBases}")
            appendLine()
            appendLine("■ チーム投球（${pit.baseInnings}回換算・${pit.eraRunBasis.label}）")
            appendLine("防御率 ${StatsFormatter.decimal2(pit.era)} / WHIP ${StatsFormatter.decimal2(pit.whip)} / K/BB ${StatsFormatter.decimal2(pit.kPerBb)}")
            appendLine("投球回 ${pit.inningsDisplay} / 奪三振 ${pit.strikeouts} / 与四死球 ${pit.bbAndHbp}" +
                if (pit.pitchCount > 0) " / 総球数 ${pit.pitchCount}球" else "")

            val topBatters = qualifiedBatters
                .filter { it.ab > 0 }
                .sortedByDescending { it.avg ?: -1.0 }
                .take(3)
            if (topBatters.isNotEmpty()) {
                appendLine()
                appendLine("■ 打率トップ")
                topBatters.forEachIndexed { rankIdx, b ->
                    val idxInSnapshot = snapshot.batters.indexOfFirst { it.playerId == b.playerId }
                    val fallbackIdx = if (idxInSnapshot >= 0) idxInSnapshot else rankIdx
                    val nameLabel = resolvePlayerLabel(b.playerName, b.uniformNumber, fallbackIdx, anonymizeNames)
                    appendLine("${rankIdx + 1}. $nameLabel: ${StatsFormatter.rate3(b.avg)}（${b.hits}/${b.ab}, OPS ${StatsFormatter.rate3(b.ops)}）")
                }
            }
        }.trimEnd()
    }

    internal fun csvEscape(value: String): String {
        val firstMeaningful = value.firstOrNull { ch ->
            !(ch.isWhitespace() || Character.isSpaceChar(ch) || ch.isISOControl() ||
                Character.getType(ch) == Character.FORMAT.toInt())
        }
        val isDangerous = (value.isNotEmpty() && value[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) ||
            (firstMeaningful != null && firstMeaningful in charArrayOf('=', '+', '-', '@'))
        val neutralized = if (isDangerous) "'$value" else value
        return if (neutralized.contains(",") || neutralized.contains("\"") || neutralized.contains("\n") || neutralized.contains("\r")) {
            "\"${neutralized.replace("\"", "\"\"")}\""
        } else {
            neutralized
        }
    }
}
