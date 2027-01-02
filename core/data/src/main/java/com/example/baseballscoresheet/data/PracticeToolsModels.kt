package com.example.baseballscoresheet.data

import kotlinx.serialization.Serializable

/** 簡易スピードガンの計測履歴（#123）。 */
@Serializable
data class SpeedGunRecord(
    val id: Long = 0L,
    val playerId: Long? = null,
    val distanceMeters: Double = 16.0,
    val elapsedNanos: Long = 0L,
    val speedKmh: Double = 0.0,
    val measuredAt: Long = 0L
)

/** 走塁ストップウォッチの計測履歴（#124）。 */
@Serializable
data class BaseRunningRecord(
    val id: Long = 0L,
    val playerId: Long? = null,
    val baseLengthMeters: Double = 23.0,
    val baseCount: Int = 1,
    val elapsedMillis: Long = 0L,
    val speedMps: Double = 0.0,
    val speedKmh: Double = 0.0,
    val measuredAt: Long = 0L
)

/** 球速セッション1回分の計測値スナップショット（最新3回保持）。 */
@Serializable
data class SpeedGunSessionEntry(
    val measuredAt: Long = 0L,
    val speedsKmh: List<Double> = emptyList(),
    val medianKmh: Double = 0.0,
    val maxKmh: Double = 0.0,
    val medianInitialEstKmh: Double = 0.0,
    val maxInitialEstKmh: Double = 0.0,
    val isRubberBall: Boolean = true
)

/** 走塁セッション1回分の計測値スナップショット（最新3回保持）。 */
@Serializable
data class BaseRunningSessionEntry(
    val measuredAt: Long = 0L,
    val timesMillis: List<Long> = emptyList(),
    val avgMillis: Long = 0L,
    val bestMillis: Long = 0L
)

/** 練習ツールのユーザー設定（次回起動時も保持）。 */
@Serializable
data class PracticeToolsSettings(
    val speedPresetName: String = PitchDistancePreset.ELEMENTARY.name,
    val speedCustomDistanceText: String = "16.0",
    val speedIsRubberBall: Boolean = true,
    val speedMeasureModeName: String = "TWO_TAP",
    val speedSoundStopEnabled: Boolean = false,
    val speedSoundSensitivityName: String = "MEDIUM",
    val speedIsPitcherSide: Boolean = true,
    val speedVibrationEnabled: Boolean = true,
    val speedTtsEnabled: Boolean = false,
    val speedVolumeKeyEnabled: Boolean = false,
    val runBasePresetName: String = BaseLengthPreset.ELEMENTARY.name,
    val runCourseName: String = BaseCourse.TO_FIRST.name,
    val runVolumeKeyEnabled: Boolean = false,
    val runVibrationEnabled: Boolean = true
)

/** 簡易スピードガン 1選手×距離ごとの最新＋自己ベストサマリー（Batch 21軽量化）。 */
@Serializable
data class SpeedGunSummary(
    val playerId: Long = 0L,
    val distanceMeters: Double = 16.0,
    val latestAvgKmh: Double = 0.0,
    val latestMaxKmh: Double = 0.0,
    val latestDate: Long = 0L,
    val pbMaxKmh: Double = 0.0,
    val sampleCount: Int = 0,
    val previousPbMaxKmh: Double = 0.0,
    val isRubberBall: Boolean = true,
    val latestInitialEstKmh: Double = 0.0,
    val pbInitialEstKmh: Double = 0.0,
    val latestMedianInitialEstKmh: Double = 0.0,
    val recentSessions: List<SpeedGunSessionEntry> = emptyList()
)

/** 走塁ストップウォッチ 1選手×条件ごとの最新＋自己ベストサマリー（Batch 21軽量化）。 */
@Serializable
data class BaseRunningSummary(
    val playerId: Long = 0L,
    val drillType: String = "",
    val baseLengthMeters: Double = 23.0,
    val baseCount: Int = 1,
    val latestAvgMillis: Long = 0L,
    val latestBestMillis: Long = 0L,
    val latestBestMps: Double = 0.0,
    val latestDate: Long = 0L,
    val pbBestMillis: Long = 0L,
    val pbBestMps: Double = 0.0,
    val sampleCount: Int = 0,
    val recentSessions: List<BaseRunningSessionEntry> = emptyList()
)

/** 練習ツール全体の永続データ（旧ログ互換フィールド維持）。 */
@Serializable
data class PracticeToolsData(
    val speedGunRecords: List<SpeedGunRecord> = emptyList(),
    val baseRunningRecords: List<BaseRunningRecord> = emptyList(),
    val speedGunSummaries: List<SpeedGunSummary> = emptyList(),
    val baseRunningSummaries: List<BaseRunningSummary> = emptyList(),
    val settings: PracticeToolsSettings = PracticeToolsSettings(),
    val formCheckRecords: List<FormCheckRecord> = emptyList()
)

enum class PitchDistancePreset(val label: String, val shortLabel: String, val meters: Double?) {
    LOW_GRADE("低学年 14.0m", "14m", 14.0),
    ELEMENTARY("学童標準 16.0m", "16m", 16.0),
    JUNIOR_HIGH("中学・一般 18.44m", "18.44m", 18.44),
    CUSTOM("任意距離", "任意", null)
}

enum class BaseLengthPreset(val label: String, val shortLabel: String, val meters: Double, val loopMeters: Double) {
    LOW_GRADE("低学年 21m（一周84m）", "21m", 21.0, 84.0),
    ELEMENTARY("学童 23m（一周92m）", "23m", 23.0, 92.0),
    GENERAL("一般 27.43m（一周109.7m）", "27.43m", 27.43, 109.72)
}

enum class BaseCourse(val label: String, val shortLabel: String, val baseCount: Int) {
    TO_FIRST("一塁かけぬけ", "一塁", 1),
    TO_SECOND("二塁まで", "二塁", 2),
    FULL_LAP("ベース一周", "一周", 4)
}

enum class DecibelMode(val label: String, val distanceGuide: String, val defaultTargetDb: Int) {
    SOLO("1人で測る", "約1m（バット約1本半）", 80),
    GROUP("みんなで測る", "約2〜3m（バット3〜4本）", 85)
}

enum class DecibelGameMode(val label: String, val durationSeconds: Int?) {
    KEEP_3S("3秒キープ", 3),
    CHALLENGE_10S("10秒勝負", 10),
    FREE("フリー", null)
}

data class DecibelSustainedResult(
    val sustainedAvgDb: Int = 0,
    val sustainedSeconds: Double = 0.0,
    val isValid: Boolean = false
)

data class DecibelLevel(
    val minDb: Int,
    val maxDb: Int,
    val rangeLabel: String,
    val metaphor: String
)

data class BaseRunningMetrics(
    val distanceMeters: Double,
    val speedMps: Double,
    val speedKmh: Double
)

data class DecibelReading(
    val db: Int,
    val isClipping: Boolean,
    val level: DecibelLevel
)

enum class PracticeToolTab(val label: String) {
    SPEED_GUN("球速"),
    STOPWATCH("走塁"),
    DECIBEL("声出し"),
    FORM_CHECK("フォーム")
}
