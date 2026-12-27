package com.example.baseballscoresheet.ui.stats

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.data.StatsFilterConfig
import com.example.baseballscoresheet.data.StatsGameTypeFilter
import com.example.baseballscoresheet.data.StatsPeriodFilter
import com.example.baseballscoresheet.data.TeamSeason
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class SprayBallResult(val label: String) {
    SINGLE("単打"),
    EXTRA_BASE("長打"),
    HOME_RUN("本塁打"),
    OUT("凡打")
}

enum class SprayZone(val label: String) {
    LEFT("左"),
    CENTER("中"),
    RIGHT("右")
}

data class SprayPoint(
    val recordId: Long,
    val batterId: Long,
    val x: Float,
    val y: Float,
    val zone: SprayZone,
    val result: SprayBallResult,
    val isHit: Boolean,
    val detail: String
)

data class SprayZoneStat(
    val zone: SprayZone,
    val count: Int,
    val hits: Int,
    val sharePercent: Int,
    val hitRatePercent: Int?
)

data class SprayChartData(
    val points: List<SprayPoint>,
    val left: SprayZoneStat,
    val center: SprayZoneStat,
    val right: SprayZoneStat,
    val totalCount: Int,
    val hitCount: Int,
    val totalHitRatePercent: Int?
) {
    val zoneStats: List<SprayZoneStat>
        get() = listOf(left, center, right)
}

internal const val SPRAY_HOME_X = 0.50f
internal const val SPRAY_HOME_Y = 0.90f
internal const val SPRAY_OUTFIELD_RADIUS = 0.78f

/**
 * StatsFilterConfig（期間・種別・大会・部門・直近N試合）でスコアシート試合を絞り込む純粋関数。
 * スプレーチャート（#38）・スプリット成績（#40）で共用する。
 */
fun filterScoreGamesForStats(
    games: List<Game>,
    myTeamId: Long?,
    filter: StatsFilterConfig,
    currentSeason: TeamSeason? = null,
    nowCalendar: Calendar = Calendar.getInstance()
): List<Game> {
    val (startDate, endDate) = resolveDateRange(filter, currentSeason, nowCalendar)
    val baseFiltered = games
        .asSequence()
        .filter { it.isScoreSheetGame && it.isFinished }
        .filter { game ->
            if (myTeamId == null) true
            else game.homeTeamId == myTeamId || game.visitorTeamId == myTeamId
        }
        .filter { game ->
            when (filter.gameType) {
                StatsGameTypeFilter.ALL -> true
                StatsGameTypeFilter.REGULAR -> !game.isTeeBall && !game.isTossBall
                StatsGameTypeFilter.TEE_BALL -> game.isTeeBall
                StatsGameTypeFilter.TOSS_BALL -> game.isTossBall
            }
        }
        .filter { game ->
            filter.tournamentName.isBlank() || game.tournamentName.trim() == filter.tournamentName.trim()
        }
        .filter { game ->
            startDate == null || game.date >= startDate
        }
        .filter { game ->
            endDate == null || game.date <= endDate
        }
        .toList()

    val byDivision = SeasonLogic.filterGamesByDivision(baseFiltered, filter.divisionId)
        .sortedWith(compareByDescending<Game> { it.date }.thenByDescending { it.id })

    val limit = filter.recentGamesLimit
    return if (limit != null && limit > 0) byDivision.take(limit) else byDivision
}

private fun resolveDateRange(
    filter: StatsFilterConfig,
    currentSeason: TeamSeason?,
    now: Calendar
): Pair<String?, String?> {
    val year = now.get(Calendar.YEAR)
    val month = now.get(Calendar.MONTH) + 1
    return when (filter.period) {
        StatsPeriodFilter.ALL -> null to null
        StatsPeriodFilter.THIS_YEAR -> "$year-01-01" to "$year-12-31"
        StatsPeriodFilter.THIS_MONTH -> {
            val lastDay = now.getActualMaximum(Calendar.DAY_OF_MONTH)
            String.format(Locale.US, "%04d-%02d-01", year, month) to
                String.format(Locale.US, "%04d-%02d-%02d", year, month, lastDay)
        }
        StatsPeriodFilter.LAST_MONTH -> {
            val prev = (now.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
            val py = prev.get(Calendar.YEAR)
            val pm = prev.get(Calendar.MONTH) + 1
            val lastDay = prev.getActualMaximum(Calendar.DAY_OF_MONTH)
            String.format(Locale.US, "%04d-%02d-01", py, pm) to
                String.format(Locale.US, "%04d-%02d-%02d", py, pm, lastDay)
        }
        StatsPeriodFilter.THIS_FISCAL_YEAR -> {
            val sm = currentSeason?.startYearMonth?.takeIf { it.isNotBlank() }
            val em = currentSeason?.endYearMonth?.takeIf { it.isNotBlank() }
            if (sm != null && em != null) {
                "$sm-01" to "$em-31"
            } else {
                val fyStart = if (month >= 4) year else year - 1
                "$fyStart-04-01" to "${fyStart + 1}-03-31"
            }
        }
        StatsPeriodFilter.CUSTOM -> {
            filter.customStartDate.ifBlank { null } to filter.customEndDate.ifBlank { null }
        }
    }
}

/**
 * 記録リストから打球方向スプレーチャート用データを算出する純粋関数。
 */
fun calculateSprayChart(
    records: List<PitchRecord>,
    playerId: Long? = null,
    hitsOnly: Boolean = false
): SprayChartData {
    val points = records
        .asSequence()
        .filter { playerId == null || it.batterId == playerId }
        .filter { PlayClassification.isPlateAppearance(it) }
        .mapNotNull { rec -> toSprayPoint(rec) }
        .filter { !hitsOnly || it.isHit }
        .sortedBy { it.recordId }
        .toList()

    val total = points.size
    val totalHits = points.count { it.isHit }
    val leftStat = buildZoneStat(SprayZone.LEFT, points, total)
    val centerStat = buildZoneStat(SprayZone.CENTER, points, total)
    val rightStat = buildZoneStat(SprayZone.RIGHT, points, total)

    return SprayChartData(
        points = points,
        left = leftStat,
        center = centerStat,
        right = rightStat,
        totalCount = total,
        hitCount = totalHits,
        totalHitRatePercent = if (total > 0) ((totalHits * 100.0) / total).roundToInt() else null
    )
}

private fun buildZoneStat(zone: SprayZone, allPoints: List<SprayPoint>, total: Int): SprayZoneStat {
    val zonePoints = allPoints.filter { it.zone == zone }
    val count = zonePoints.size
    val hits = zonePoints.count { it.isHit }
    return SprayZoneStat(
        zone = zone,
        count = count,
        hits = hits,
        sharePercent = if (total > 0) ((count * 100.0) / total).roundToInt() else 0,
        hitRatePercent = if (count > 0) ((hits * 100.0) / count).roundToInt() else null
    )
}

private fun toSprayPoint(record: PitchRecord): SprayPoint? {
    val fielder = record.fielderInvolved ?: return null
    if (fielder !in 1..9) return null

    val detail = record.playResultDetail.orEmpty()
    if (detail in PlayClassification.WALK_AND_HBP_DETAILS ||
        detail in PlayClassification.STRIKEOUT_DETAILS ||
        PlayClassification.isInterference(record)
    ) {
        return null
    }

    val isHit = PlayClassification.isHit(record)
    val result = if (isHit) classifySprayResult(detail) else SprayBallResult.OUT
    val zone = resolveSprayZone(fielder)

    val (baseAngleDeg, baseDist) = resolveBasePolar(fielder, result, record.hitLocation)
    val hashA = deterministicFraction(record.id, 31L) - 0.5f
    val hashB = deterministicFraction(record.id, 97L) - 0.5f

    val angleDeg = (baseAngleDeg + hashA * 11f).coerceIn(48f, 132f)
    val dist = (baseDist + hashB * 0.12f).coerceIn(0.14f, 0.96f) * SPRAY_OUTFIELD_RADIUS
    val rad = angleDeg * (PI / 180.0)

    val x = (SPRAY_HOME_X - (cos(rad) * dist).toFloat()).coerceIn(0.06f, 0.94f)
    val y = (SPRAY_HOME_Y - (sin(rad) * dist).toFloat()).coerceIn(0.06f, 0.88f)

    return SprayPoint(
        recordId = record.id,
        batterId = record.batterId,
        x = x,
        y = y,
        zone = zone,
        result = result,
        isHit = isHit,
        detail = detail.ifBlank { result.label }
    )
}

private fun classifySprayResult(detail: String): SprayBallResult = when (detail) {
    "本塁打", "ランニング本塁打" -> SprayBallResult.HOME_RUN
    "二塁打", "エンタイトル二塁打", "三塁打" -> SprayBallResult.EXTRA_BASE
    "単打" -> SprayBallResult.SINGLE
    else -> SprayBallResult.OUT
}

private fun resolveSprayZone(fielder: Int): SprayZone = when (fielder) {
    5, 6, 7 -> SprayZone.LEFT
    3, 4, 9 -> SprayZone.RIGHT
    else -> SprayZone.CENTER
}

/**
 * 角度（度: 45=レフト線, 90=センター, 135=ライト線）と距離比率（0..1）を返す。
 */
private fun resolveBasePolar(
    fielder: Int,
    result: SprayBallResult,
    hitLocation: String?
): Pair<Float, Float> {
    val baseAngle = when (fielder) {
        7 -> 58f
        5 -> 56f
        6 -> 74f
        8 -> 90f
        1 -> 90f
        2 -> 90f
        4 -> 106f
        3 -> 124f
        9 -> 122f
        else -> 90f
    }
    val adjustedAngle = when (hitLocation) {
        PitchRecord.HIT_LOC_LINE -> if (baseAngle < 90f) baseAngle - 7f else if (baseAngle > 90f) baseAngle + 7f else baseAngle
        PitchRecord.HIT_LOC_GAP -> if (baseAngle < 90f) baseAngle + 8f else if (baseAngle > 90f) baseAngle - 8f else baseAngle
        else -> baseAngle
    }
    val isOutfield = fielder in setOf(7, 8, 9)
    val baseDist = when (result) {
        SprayBallResult.HOME_RUN -> 0.94f
        SprayBallResult.EXTRA_BASE -> 0.80f
        SprayBallResult.SINGLE -> if (isOutfield) 0.60f else 0.36f
        SprayBallResult.OUT -> if (isOutfield) 0.66f else 0.32f
    }
    val adjustedDist = when (hitLocation) {
        PitchRecord.HIT_LOC_OVER -> (baseDist + 0.14f).coerceAtMost(0.95f)
        PitchRecord.HIT_LOC_FRONT -> (baseDist - 0.12f).coerceAtLeast(0.18f)
        else -> baseDist
    }
    return adjustedAngle to adjustedDist
}

private fun deterministicFraction(seed: Long, salt: Long): Float {
    val mixed = ((seed * 1103515245L + salt * 12345L) xor (seed ushr 3)) and 0x7FFF_FFFFL
    return (mixed % 1000L) / 1000f
}

/**
 * PNG 共有用に打球方向スプレーチャートを静止完了状態（progress=1f）で Bitmap 描画する。
 */
fun renderSprayChartBitmap(
    data: SprayChartData,
    title: String,
    subtitle: String
): Bitmap {
    val width = 1080
    val height = 1080
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.WHITE)

    val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1B5E20")
    }
    canvas.drawRect(0f, 0f, width.toFloat(), 150f, headerPaint)

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 44f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    canvas.drawText(title, 48f, 70f, titlePaint)

    val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D8E8D8")
        textSize = 26f
    }
    canvas.drawText(subtitle, 48f, 118f, subPaint)

    val chartSize = 780f
    val chartLeft = (width - chartSize) / 2f
    val chartTop = 210f
    val homeX = chartLeft + SPRAY_HOME_X * chartSize
    val homeY = chartTop + SPRAY_HOME_Y * chartSize
    val radius = SPRAY_OUTFIELD_RADIUS * chartSize

    val turfPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E8F5E9")
        style = Paint.Style.FILL
    }
    val arcRect = RectF(homeX - radius, homeY - radius, homeX + radius, homeY + radius)
    canvas.drawArc(arcRect, -135f, 90f, true, turfPaint)

    val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#668F6B")
        strokeWidth = 3f
        style = Paint.Style.STROKE
    }
    canvas.drawArc(arcRect, -135f, 90f, true, linePaint)

    val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#88A88C")
        strokeWidth = 2.5f
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(12f, 10f), 0f)
    }
    listOf(75.0, 105.0).forEach { deg ->
        val rad = deg * (PI / 180.0)
        canvas.drawLine(
            homeX,
            homeY,
            homeX - (cos(rad) * radius).toFloat(),
            homeY - (sin(rad) * radius).toFloat(),
            dashPaint
        )
    }

    val infieldDist = radius * 0.34f
    val diamond = Path().apply {
        moveTo(homeX, homeY)
        lineTo(homeX + infieldDist * 0.71f, homeY - infieldDist * 0.71f)
        lineTo(homeX, homeY - infieldDist * 1.42f)
        lineTo(homeX - infieldDist * 0.71f, homeY - infieldDist * 0.71f)
        close()
    }
    canvas.drawPath(diamond, linePaint)

    data.points.forEach { p ->
        val px = chartLeft + p.x * chartSize
        val py = chartTop + p.y * chartSize
        val color = sprayResultHexColor(p.result)
        val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            alpha = 90
            strokeWidth = 3f
        }
        canvas.drawLine(homeX, homeY, px, py, rayPaint)
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        }
        val dotR = when (p.result) {
            SprayBallResult.HOME_RUN -> 14f
            SprayBallResult.EXTRA_BASE -> 11f
            SprayBallResult.SINGLE -> 9f
            SprayBallResult.OUT -> 7f
        }
        canvas.drawCircle(px, py, dotR, dotPaint)
    }

    val zoneLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1A1C1A")
        textSize = 28f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val xs = listOf(width * 0.24f, width * 0.50f, width * 0.76f)
    data.zoneStats.zip(xs).forEach { (stat, lx) ->
        canvas.drawText(
            "${stat.zone.label} ${stat.sharePercent}% (${stat.count})",
            lx,
            195f,
            zoneLabelPaint
        )
    }

    val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#5A615A")
        textSize = 24f
        textAlign = Paint.Align.CENTER
    }
    val totalRate = data.totalHitRatePercent?.let { "$it%" } ?: "-"
    canvas.drawText(
        "打球数 ${data.totalCount} / 安打 ${data.hitCount} / 安打率 $totalRate",
        width / 2f,
        1020f,
        footerPaint
    )

    return bitmap
}

internal fun sprayResultHexColor(result: SprayBallResult): Int = when (result) {
    SprayBallResult.HOME_RUN -> Color.parseColor("#D32F2F")
    SprayBallResult.EXTRA_BASE -> Color.parseColor("#F57C00")
    SprayBallResult.SINGLE -> Color.parseColor("#2E7D32")
    SprayBallResult.OUT -> Color.parseColor("#78909C")
}
