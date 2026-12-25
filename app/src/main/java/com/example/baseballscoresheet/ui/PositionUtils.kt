package com.example.baseballscoresheet.ui

import androidx.compose.ui.graphics.Color

/**
 * 野球ゲーム風の守備ポジション4区分（投手・捕手・内野・外野＋その他）
 * - 投手: 赤／ピンク系
 * - 捕手: 青／水色系
 * - 内野: 黄系
 * - 外野: 緑系
 * - その他（控え・休み・DH等）: ニュートラル（グレー系）
 */
enum class PositionCategory(
    val label: String,
    val shortLabel: String,
    val accentColor: Color,
    val lightBgColor: Color,
    val darkBgColor: Color,
    val lightTextColor: Color,
    val darkTextColor: Color
) {
    PITCHER(
        label = "投手",
        shortLabel = "投",
        accentColor = Color(0xFFFF8A9B),
        lightBgColor = Color(0xFFFFD6DC),
        darkBgColor = Color(0xFF5C232B),
        lightTextColor = Color(0xFFB71C1C),
        darkTextColor = Color(0xFFFFB3BE)
    ),
    CATCHER(
        label = "捕手",
        shortLabel = "捕",
        accentColor = Color(0xFF64B5F6),
        lightBgColor = Color(0xFFBBDEFB),
        darkBgColor = Color(0xFF1A3A5C),
        lightTextColor = Color(0xFF0D47A1),
        darkTextColor = Color(0xFF90CAF9)
    ),
    INFIELD(
        label = "内野",
        shortLabel = "内",
        accentColor = Color(0xFFFFD54F),
        lightBgColor = Color(0xFFFFF59D),
        darkBgColor = Color(0xFF544714),
        lightTextColor = Color(0xFF795500),
        darkTextColor = Color(0xFFFFE082)
    ),
    OUTFIELD(
        label = "外野",
        shortLabel = "外",
        accentColor = Color(0xFF81C784),
        lightBgColor = Color(0xFFC8E6C9),
        darkBgColor = Color(0xFF1E4620),
        lightTextColor = Color(0xFF1B5E20),
        darkTextColor = Color(0xFFA5D6A7)
    ),
    OTHER(
        label = "その他",
        shortLabel = "他",
        accentColor = Color(0xFFE0E0E0),
        lightBgColor = Color(0xFFEEEEEE),
        darkBgColor = Color(0xFF3A3A3A),
        lightTextColor = Color(0xFF424242),
        darkTextColor = Color(0xFFE0E0E0)
    );

    fun bgColor(isDark: Boolean): Color = if (isDark) darkBgColor else lightBgColor
    fun textColor(isDark: Boolean): Color = if (isDark) darkTextColor else lightTextColor
}

/**
 * 守備ポジション表示ユーティリティ
 * - 内部データはカタカナ/名称（既存データとの互換性を維持）
 * - UI 表示は漢字（正式名称 or 一文字・二文字略称）
 */
object PositionUtils {

    /** カタカナ・内部キー → 漢字正式名称 */
    val toJapanese: Map<String, String> = mapOf(
        "ピッチャー"  to "投手",
        "キャッチャー" to "捕手",
        "ファースト"  to "一塁手",
        "セカンド"   to "二塁手",
        "サード"     to "三塁手",
        "ショート"   to "遊撃手",
        "レフト"     to "左翼手",
        "センター"   to "中堅手",
        "ライト"     to "右翼手",
        "ＤＨ"       to "指名打者",
        "DH"        to "指名打者",
        // Tボール（ティーボール）用
        "本塁手"     to "捕手",
        "第1遊撃手"  to "第1遊撃手",
        "第2遊撃手"  to "第2遊撃手",
        "レフトセンター" to "左中堅手",
        "左中堅手"   to "左中堅手",
        "ライトセンター" to "右中堅手",
        "右中堅手"   to "右中堅手",
        // トスボール用
        "中セン"     to "中センター",
        "中センター" to "中センター"
    )

    /** カタカナ・内部キー → 漢字略称（一覧・カード表示用） */
    val toShort: Map<String, String> = mapOf(
        "ピッチャー"  to "投",
        "キャッチャー" to "捕",
        "ファースト"  to "一",
        "セカンド"   to "二",
        "サード"     to "三",
        "ショート"   to "遊",
        "レフト"     to "左",
        "センター"   to "中",
        "ライト"     to "右",
        "ＤＨ"       to "DH",
        "DH"        to "DH",
        "控え"       to "控",
        "休み"       to "休",
        // Tボール（ティーボール）用
        "本塁手"     to "捕",
        "第1遊撃手"  to "一遊",
        "第2遊撃手"  to "二遊",
        "レフトセンター" to "左中",
        "左中堅手"   to "左中",
        "ライトセンター" to "右中",
        "右中堅手"   to "右中",
        // トスボール用
        "中セン"     to "中セン",
        "中センター" to "中セン"
    )

    /** ポジションのソート優先順位 */
    val positionOrder = listOf(
        "ピッチャー",
        "キャッチャー", "本塁手",
        "ファースト", "セカンド", "サード", "ショート", "第1遊撃手", "第2遊撃手",
        "レフト", "レフトセンター", "中セン", "中センター", "センター", "ライトセンター", "ライト",
        "ＤＨ", "DH",
        "控え",
        "休み"
    )

    /** ポジションのリストをソートする */
    fun sortPositions(positions: List<String>): List<String> {
        return positions.sortedBy { pos ->
            val idx = positionOrder.indexOf(pos.trim())
            if (idx == -1) positionOrder.size else idx
        }
    }

    /** カンマ・スラッシュ・中点区切りの複数ポジション文字列を漢字略称で変換 */
    fun multiToShort(positions: String): String {
        val parsed = positions.split(Regex("[,/／・、]")).map { it.trim() }.filter { it.isNotEmpty() }
        val sorted = sortPositions(parsed)
        return sorted.map { toShort[it] ?: it }.joinToString(" ")
    }

    /** カンマ・スラッシュ・中点区切りの複数ポジション文字列を漢字正式名で変換 */
    fun multiToJapanese(positions: String): String {
        val parsed = positions.split(Regex("[,/／・、]")).map { it.trim() }.filter { it.isNotEmpty() }
        val sorted = sortPositions(parsed)
        return sorted.map { toJapanese[it] ?: it }.joinToString(" / ")
    }

    /** 通常野球の守備位置リスト（9名） */
    val standardPositions = listOf(
        "ピッチャー", "キャッチャー", "ファースト", "セカンド",
        "サード", "ショート", "レフト", "センター", "ライト"
    )

    /** ティーボール（Tボール）の守備位置リスト（10名） */
    val teeBallPositions = listOf(
        "キャッチャー", "ファースト", "セカンド", "サード",
        "第1遊撃手", "第2遊撃手",
        "レフト", "レフトセンター", "ライトセンター", "ライト"
    )

    /** トスボールの守備位置リスト（10名：通常9ポジション＋中セン） */
    val tossBallPositions = listOf(
        "ピッチャー", "キャッチャー", "ファースト", "セカンド",
        "サード", "ショート", "レフト", "センター", "ライト", "中セン"
    )

    /** 通常野球の守備位置選択リスト（控えなし）カタカナ */
    val selectionList = listOf(
        "ピッチャー", "キャッチャー", "ファースト", "セカンド",
        "サード", "ショート", "レフト", "センター", "ライト", "ＤＨ"
    )

    /** 守備位置選択リストの漢字表示 */
    val selectionListJapanese = selectionList.map { toJapanese[it] ?: it }

    /** 守備位置名（カタカナ・漢字・略称）から野球ゲーム風4区分を判定 */
    fun getPositionCategory(posName: String): PositionCategory {
        val normalized = buildString(posName.length) {
            for (ch in posName.trim()) {
                when (ch) {
                    in '０'..'９' -> append(('0' + (ch - '０')))
                    in 'Ａ'..'Ｚ' -> append(('A' + (ch - 'Ａ')))
                    in 'ａ'..'ｚ' -> append(('a' + (ch - 'ａ')))
                    else -> append(ch)
                }
            }
        }.uppercase(java.util.Locale.ROOT)
        return when (normalized) {
            "ピッチャー", "投手", "投", "P" -> PositionCategory.PITCHER
            "キャッチャー", "捕手", "捕", "C", "本塁手", "本" -> PositionCategory.CATCHER
            "ファースト", "一塁手", "一", "1B",
            "セカンド", "二塁手", "二", "2B",
            "サード", "三塁手", "三", "3B",
            "ショート", "遊撃手", "遊", "SS",
            "第1遊撃手", "一遊", "遊1",
            "第2遊撃手", "二遊", "遊2",
            "内野", "内野手", "内", "IF" -> PositionCategory.INFIELD
            "レフト", "左翼手", "左", "LF",
            "センター", "中堅手", "中", "CF",
            "ライト", "右翼手", "右", "RF",
            "レフトセンター", "左中", "左中堅手",
            "ライトセンター", "右中", "右中堅手",
            "中セン", "中センター",
            "外野", "外野手", "外", "OF" -> PositionCategory.OUTFIELD
            else -> PositionCategory.OTHER
        }
    }

    /** 守備位置に応じた野球ゲーム風アクセントカラーを取得 */
    fun getPositionColor(posName: String): Color = getPositionCategory(posName).accentColor

    /** 守備位置に応じた野球ゲーム風区分名（投手 / 捕手 / 内野 / 外野 / その他）を取得 */
    fun getPositionCategoryLabel(posName: String): String = getPositionCategory(posName).label

    /** 守備位置に応じた野球ゲーム風区分略称（投 / 捕 / 内 / 外 / 他）を取得 */
    fun getPositionCategoryShortLabel(posName: String): String = getPositionCategory(posName).shortLabel
}

/** String 拡張：カタカナ→漢字正式名 */
fun String.toPositionJapanese(): String = PositionUtils.toJapanese[this] ?: this

/** String 拡張：カタカナ→漢字略称 */
fun String.toPositionShort(): String = PositionUtils.toShort[this] ?: this

/** String 拡張：カンマ区切り複数ポジション→漢字略称スペース区切り（ソート適用） */
fun String.toPositionShortMulti(): String =
    if (this.isBlank()) "—"
    else {
        val parsed = split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val sorted = PositionUtils.sortPositions(parsed)
        sorted.joinToString(" ") { PositionUtils.toShort[it] ?: it }
    }

