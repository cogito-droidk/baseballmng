package com.example.baseballscoresheet.ui.setup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LineupOcrParserTest {

    private fun box(text: String, x: Float, y: Float, w: Float = 80f, h: Float = 24f): OcrTextBox {
        return OcrTextBox(text = text, left = x, top = y, right = x + w, bottom = y + h)
    }

    @Test
    fun standardCommercialSheet_orderPositionNameNumber() {
        // 市販複写式メンバー表: 打順 | 位置 | 氏名 | 背番号
        val boxes = mutableListOf(
            box("打順", 20f, 100f), box("位置", 120f, 100f), box("氏名", 240f, 100f), box("背番号", 420f, 100f)
        )
        val rows = listOf(
            listOf("1", "遊", "鈴木 太郎", "6"),
            listOf("2", "二", "佐藤 一郎", "4"),
            listOf("3", "捕", "田中 健太", "2"),
            listOf("4", "投", "高橋 龍斗", "1"),
            listOf("5", "一", "伊藤 蒼生", "3"),
            listOf("6", "左", "渡辺 蓮", "7"),
            listOf("7", "右", "中村 陽向", "9"),
            listOf("8", "中", "小林 朝日", "8"),
            listOf("9", "三", "加藤 湊", "5")
        )
        rows.forEachIndexed { idx, cols ->
            val y = 140f + idx * 40f
            boxes.add(box(cols[0], 20f, y))
            boxes.add(box(cols[1], 120f, y))
            boxes.add(box(cols[2], 240f, y))
            boxes.add(box(cols[3], 420f, y))
        }

        val result = LineupOcrParser.parse(boxes, expectedStarterCount = 9)
        assertTrue(result.isCountMatched)
        assertEquals(9, result.detectedTableRowCount)
        assertEquals(9, result.importedStarterCount)
        assertEquals("ショート", result.rows[0].position)
        assertEquals("鈴木 太郎", result.rows[0].name)
        assertEquals(6, result.rows[0].uniformNumber)
        assertEquals("サード", result.rows[8].position)
        assertTrue(result.feedbackMessage.contains("一致OK"))
    }

    @Test
    fun excelTemplate_orderPositionNumberNameRemarks_withNumericPositions() {
        // Excelテンプレ: 打順 | 守備 | 背番号 | 氏名 | 備考（守備が数字 1..9）
        val boxes = mutableListOf(
            box("大会名：春季大会", 20f, 20f),
            box("打順", 20f, 80f), box("守備", 100f, 80f), box("背番号", 180f, 80f), box("氏名", 280f, 80f), box("備考", 440f, 80f)
        )
        val rows = listOf(
            listOf("1", "6", "5", "鈴木 太郎", "主将"),
            listOf("2", "4", "10", "佐藤 一郎", ""),
            listOf("3", "2", "2", "田中 健太", ""),
            listOf("4", "1", "1", "高橋 龍斗", "先発"),
            listOf("5", "3", "3", "伊藤 蒼生", ""),
            listOf("6", "7", "8", "渡辺 蓮", ""),
            listOf("7", "9", "9", "中村 陽向", ""),
            listOf("8", "8", "7", "小林 朝日", ""),
            listOf("9", "5", "6", "加藤 湊", "")
        )
        rows.forEachIndexed { idx, cols ->
            val y = 120f + idx * 40f
            boxes.add(box(cols[0], 20f, y))
            boxes.add(box(cols[1], 100f, y))
            boxes.add(box(cols[2], 180f, y))
            boxes.add(box(cols[3], 280f, y))
            if (cols[4].isNotBlank()) boxes.add(box(cols[4], 440f, y))
        }
        // 下部の監督行は除外されること
        boxes.add(box("監督", 20f, 520f))
        boxes.add(box("山田 監督", 120f, 520f))

        val result = LineupOcrParser.parse(boxes, expectedStarterCount = 9)
        assertTrue(result.isCountMatched)
        assertEquals(9, result.importedStarterCount)
        assertEquals("ショート", result.rows[0].position)
        assertEquals(5, result.rows[0].uniformNumber)
        assertEquals("鈴木 太郎", result.rows[0].name)
        assertEquals("ピッチャー", result.rows[3].position)
        assertTrue(result.rows.none { it.name.contains("山田") })
    }

    @Test
    fun auxiliaryColumns_furiganaThrowBatGradeAndReserveSection() {
        // 補助列混在型: 打順 | 守備位置 | 氏名 | ふりがな | 背番号 | 投打 | 学年 ＋ 控え選手
        val boxes = mutableListOf(
            box("打順", 10f, 60f), box("守備位置", 80f, 60f), box("氏名", 180f, 60f),
            box("ふりがな", 300f, 60f), box("背番号", 420f, 60f), box("投打", 500f, 60f), box("学年", 580f, 60f)
        )
        val starters = listOf(
            listOf("①", "SS", "山田 太郎", "やまだ たろう", "10", "右・右", "6年"),
            listOf("②", "2B", "佐々木 健", "ささき けん", "4", "右・左", "6年")
        )
        starters.forEachIndexed { idx, cols ->
            val y = 100f + idx * 40f
            boxes.add(box(cols[0], 10f, y))
            boxes.add(box(cols[1], 80f, y))
            boxes.add(box(cols[2], 180f, y))
            boxes.add(box(cols[3], 300f, y))
            boxes.add(box(cols[4], 420f, y))
            boxes.add(box(cols[5], 500f, y))
            boxes.add(box(cols[6], 580f, y))
        }
        // 控えセクション
        boxes.add(box("控え選手", 10f, 220f))
        boxes.add(box("11", 10f, 260f))
        boxes.add(box("斉藤 陸", 120f, 260f))

        val result = LineupOcrParser.parse(boxes, expectedStarterCount = 2)
        assertTrue(result.isCountMatched)
        assertEquals(2, result.importedStarterCount)
        assertEquals(1, result.importedReserveCount)
        assertEquals("ショート", result.rows[0].position)
        assertEquals("山田 太郎", result.rows[0].name)
        assertEquals(10, result.rows[0].uniformNumber)
        assertEquals("セカンド", result.rows[1].position)
        assertTrue(result.rows[2].isReserve)
        assertEquals("斉藤 陸", result.rows[2].name)
        assertEquals(11, result.rows[2].uniformNumber)
    }

    @Test
    fun headerlessBoard_parsesHeuristically() {
        // ヘッダなし手書きボード: 1 遊 鈴木太郎 #6
        val boxes = listOf(
            box("1", 20f, 100f), box("遊", 80f, 100f), box("鈴木太郎", 160f, 100f), box("#6", 300f, 100f),
            box("2", 20f, 140f), box("中", 80f, 140f), box("佐藤次郎", 160f, 140f), box("#8", 300f, 140f)
        )
        val result = LineupOcrParser.parse(boxes, expectedStarterCount = 2)
        assertTrue(result.isCountMatched)
        assertEquals(2, result.importedStarterCount)
        assertEquals("ショート", result.rows[0].position)
        assertEquals("鈴木太郎", result.rows[0].name)
        assertEquals(6, result.rows[0].uniformNumber)
        assertEquals("センター", result.rows[1].position)
    }

    @Test
    fun missingNameRow_reportsMismatchFeedbackAndWarning() {
        val boxes = listOf(
            box("打順", 20f, 60f), box("守備", 100f, 60f), box("氏名", 200f, 60f), box("背番号", 340f, 60f),
            box("1", 20f, 100f), box("投", 100f, 100f), box("鈴木 太郎", 200f, 100f), box("1", 340f, 100f),
            // 2番は名前が読み取れず欠損
            box("2", 20f, 140f), box("捕", 100f, 140f), box("2", 340f, 140f)
        )
        val result = LineupOcrParser.parse(boxes, expectedStarterCount = 2)
        assertFalse(result.isCountMatched)
        assertEquals(2, result.detectedTableRowCount)
        assertEquals(1, result.importedStarterCount)
        assertTrue(result.feedbackMessage.contains("2行検出"))
        assertTrue(result.detailWarnings.any { it.contains("2番") && it.contains("名前") })
    }

    @Test
    fun normalizePosition_doesNotFallbackMultiDigitNumberToPosition() {
        assertEquals("", LineupOcrParser.normalizePosition("10", allowNumeric = true))
        assertEquals("", LineupOcrParser.normalizePosition("23", allowNumeric = true))
        assertEquals("ピッチャー", LineupOcrParser.normalizePosition("1", allowNumeric = true))
    }

    @Test
    fun reserveSection_keepsReservePlayerRowContainingCaptainKeyword() {
        val boxes = listOf(
            box("打順", 10f, 60f), box("守備", 80f, 60f), box("氏名", 160f, 60f), box("背番号", 300f, 60f),
            box("1", 10f, 100f), box("投", 80f, 100f), box("鈴木 太郎", 160f, 100f), box("1", 300f, 100f),
            box("控え選手", 10f, 160f),
            box("12", 10f, 200f), box("山田 次郎", 100f, 200f), box("主将", 240f, 200f),
            // 名前・背番号のないスタッフ行は引き続き除外されること
            box("監督", 10f, 240f), box("高橋監督", 100f, 240f)
        )

        val result = LineupOcrParser.parse(boxes, expectedStarterCount = 1)
        assertEquals(1, result.importedStarterCount)
        assertEquals(1, result.importedReserveCount)
        val reserve = result.rows.first { it.isReserve }
        assertEquals("山田 次郎", reserve.name)
        assertEquals(12, reserve.uniformNumber)
    }

    @Test
    fun parseBattingOrder_supportsUpTo20AndCircledNumbers() {
        assertEquals(11, LineupOcrParser.parseBattingOrder("11"))
        assertEquals(15, LineupOcrParser.parseBattingOrder("15番"))
        assertEquals(11, LineupOcrParser.parseBattingOrder("⑪"))
        assertEquals(15, LineupOcrParser.parseBattingOrder("⑮"))
        assertEquals(16, LineupOcrParser.parseBattingOrder("16"))
        assertEquals(20, LineupOcrParser.parseBattingOrder("20番"))
        assertNull(LineupOcrParser.parseBattingOrder("21"))
    }

    @Test
    fun parseUniformNumber_supportsCaseInsensitivePrefixes() {
        assertEquals(34, LineupOcrParser.parseUniformNumber("no.34"))
        assertEquals(9, LineupOcrParser.parseUniformNumber("NO9"))
        assertEquals(7, LineupOcrParser.parseUniformNumber(" # 7 "))
        assertEquals(12, LineupOcrParser.parseUniformNumber("№12"))
    }

    @Test
    fun normalizePosition_matchesCompositePositionsBeforeSimpleMatches() {
        assertEquals("レフトセンター", LineupOcrParser.normalizePosition("レフトセンター"))
        assertEquals("レフトセンター", LineupOcrParser.normalizePosition("左中"))
        assertEquals("ライトセンター", LineupOcrParser.normalizePosition("ライトセンター"))
        assertEquals("ライトセンター", LineupOcrParser.normalizePosition("右中"))
        assertEquals("中セン", LineupOcrParser.normalizePosition("中セン"))
        assertEquals("第1遊撃手", LineupOcrParser.normalizePosition("第1遊撃手"))
        assertEquals("第1遊撃手", LineupOcrParser.normalizePosition("一遊"))
        assertEquals("第2遊撃手", LineupOcrParser.normalizePosition("遊2"))
    }

    @Test
    fun normalizePosition_recognizesCompositeDigitAndKanjiWhenAllowNumericIsFalse() {
        assertEquals("ショート", LineupOcrParser.normalizePosition("6(遊)", allowNumeric = false))
        assertEquals("ピッチャー", LineupOcrParser.normalizePosition("1投", allowNumeric = false))
        assertEquals("キャッチャー", LineupOcrParser.normalizePosition("2捕", allowNumeric = false))
        assertEquals("", LineupOcrParser.normalizePosition("6", allowNumeric = false))
    }

    @Test
    fun parseRows_doesNotConsumeSpaceSeparatedDigitPositionAsUniformNumber() {
        val boxes = listOf(
            box("1", 0f, 0f, 20f),
            box("6", 30f, 0f, 20f),
            box("遊", 55f, 0f, 25f),
            box("12", 90f, 0f, 30f),
            box("山田太郎", 130f, 0f, 90f)
        )
        val parsed = LineupOcrParser.parse(boxes)
        assertEquals(1, parsed.rows.size)
        val row = parsed.rows.first()
        assertEquals("ショート", row.position)
        assertEquals(12, row.uniformNumber)
    }

    @Test
    fun parseBattingOrder_supportsCircledAndSuffixOnly() {
        assertEquals(1, LineupOcrParser.parseBattingOrder("1番"))
        assertEquals(2, LineupOcrParser.parseBattingOrder("2."))
        assertEquals(16, LineupOcrParser.parseBattingOrder("⑯"))
        assertEquals(20, LineupOcrParser.parseBattingOrder("⑳"))
    }

    @Test
    fun normalizePosition_rejectsNonPositionNoiseStrings() {
        assertEquals("", LineupOcrParser.normalizePosition("二塁打"))
        assertEquals("", LineupOcrParser.normalizePosition("三塁側"))
        assertEquals("", LineupOcrParser.normalizePosition("一塁ランナー"))
        assertEquals("", LineupOcrParser.normalizePosition("DHベンチ"))
        assertEquals("ＤＨ", LineupOcrParser.normalizePosition("DH"))
        assertEquals("セカンド", LineupOcrParser.normalizePosition("二塁手"))
    }

    @Test
    fun normalizePosition_requiresDigitAndKanjiAgreement() {
        assertEquals("", LineupOcrParser.normalizePosition("1 捕"))
        assertEquals("ピッチャー", LineupOcrParser.normalizePosition("1 投"))
    }

    @Test
    fun normalizePosition_supportsBracketedAliasPairs() {
        assertEquals("ＤＨ", LineupOcrParser.normalizePosition("DH(指名打者)"))
        assertEquals("ＤＨ", LineupOcrParser.normalizePosition("指(DH)"))
        assertEquals("ピッチャー", LineupOcrParser.normalizePosition("P(投)"))
        assertEquals("ショート", LineupOcrParser.normalizePosition("SS(遊)"))
        // 矛盾する括弧併記は空文字を返す
        assertEquals("", LineupOcrParser.normalizePosition("1(捕)"))
        assertEquals("", LineupOcrParser.normalizePosition("8(右)"))
        assertEquals("", LineupOcrParser.normalizePosition("投(DH)"))
    }

    @Test
    fun parse_doesNotSwitchToReserveOnInlineChangeWord() {
        val boxes = listOf(
            OcrTextBox("打順", 0f, 0f, 40f, 20f),
            OcrTextBox("位置", 50f, 0f, 90f, 20f),
            OcrTextBox("背番号", 100f, 0f, 140f, 20f),
            OcrTextBox("選手名", 150f, 0f, 220f, 20f),
            OcrTextBox("1", 0f, 30f, 40f, 50f),
            OcrTextBox("投", 50f, 30f, 90f, 50f),
            OcrTextBox("10", 100f, 30f, 140f, 50f),
            OcrTextBox("山田太郎", 150f, 30f, 220f, 50f),
            OcrTextBox("交代", 230f, 30f, 270f, 50f),
            OcrTextBox("2", 0f, 60f, 40f, 80f),
            OcrTextBox("捕", 50f, 60f, 90f, 80f),
            OcrTextBox("2", 100f, 60f, 140f, 80f),
            OcrTextBox("佐藤次郎", 150f, 60f, 220f, 80f)
        )
        val result = LineupOcrParser.parse(boxes, expectedStarterCount = 2)
        assertEquals(2, result.importedStarterCount)
        assertEquals(0, result.importedReserveCount)
    }

    @Test
    fun handwrittenSheet_withGridNoiseTiltAndPunctuationInPosition() {
        val boxes = mutableListOf(
            box("湘南ジャガーズ", 150f, 30f, 200f, 28f),
            box("監督：", 60f, 70f, 70f, 24f),
            box("鈴木", 160f, 70f, 60f, 24f),
            box("一二三", 240f, 70f, 80f, 24f),
            box("打順", 20f, 120f, 50f, 24f),
            box("背番号", 100f, 122f, 65f, 24f),
            box("守備", 190f, 124f, 55f, 24f),
            box("名前", 310f, 126f, 80f, 24f)
        )
        val rows = listOf(
            listOf("1", "2", "投手", "佐々木", "健介"),
            listOf("2", "10", "一", "佐伯", "小次郎"),
            listOf("3", "5", "左", "吉野", "周"),
            listOf("4", "7", "三", "田中", "章造"),
            listOf("5", "9", "中", "三森", "アキラ"),
            listOf("6", "1", "右.", "林", "一"),
            listOf("7", "3", "遊.", "石井", "巧"),
            listOf("8", "6", "二", "高橋", "一樹"),
            listOf("9", "11", "捕", "藤平", "小雪")
        )
        rows.forEachIndexed { idx, cols ->
            val baseY = 170f + idx * 70f
            // 罫線ノイズとわずかな傾きを再現
            boxes.add(box("|", 75f, baseY, 6f, 28f))
            boxes.add(box(cols[0], 25f, baseY, 30f, 26f))
            boxes.add(box(cols[1], 110f, baseY + 4f, 35f, 26f))
            boxes.add(box(cols[2], 200f, baseY + 8f, 45f, if (cols[2] == "一") 10f else 26f))
            boxes.add(box(cols[3], 290f, baseY + 14f, 65f, 28f))
            boxes.add(box(cols[4], 375f, baseY + 18f, 65f, 28f))
            boxes.add(box("-", 265f, baseY + 12f, 12f, 6f))
        }

        val result = LineupOcrParser.parse(boxes, expectedStarterCount = 9)
        assertTrue(result.isCountMatched)
        assertEquals(9, result.importedStarterCount)
        assertEquals("ピッチャー", result.rows[0].position)
        assertEquals("ファースト", result.rows[1].position)
        assertEquals("ライト", result.rows[5].position)
        assertEquals("林 一", result.rows[5].name)
        assertEquals("ショート", result.rows[6].position)
        assertEquals("藤平 小雪", result.rows[8].name)
    }

    @Test
    fun partialHeader_onlyPositionAndNameDetected_recoversOrderAndNumber() {
        val boxes = listOf(
            box("守備", 180f, 100f, 60f, 24f),
            box("名前", 310f, 100f, 80f, 24f),
            box("1", 20f, 150f, 30f, 24f),
            box("2", 100f, 150f, 30f, 24f),
            box("投手", 180f, 150f, 60f, 24f),
            box("佐々木 健介", 290f, 150f, 120f, 24f),
            box("2", 20f, 200f, 30f, 24f),
            box("10", 100f, 200f, 35f, 24f),
            box("一", 180f, 200f, 40f, 12f),
            box("佐伯 小次郎", 290f, 200f, 120f, 24f)
        )
        val result = LineupOcrParser.parse(boxes, expectedStarterCount = 2)
        assertEquals(2, result.importedStarterCount)
        assertEquals(1, result.rows[0].battingOrder)
        assertEquals(2, result.rows[0].uniformNumber)
        assertEquals("ピッチャー", result.rows[0].position)
        assertEquals(2, result.rows[1].battingOrder)
        assertEquals(10, result.rows[1].uniformNumber)
        assertEquals("ファースト", result.rows[1].position)
    }
}

