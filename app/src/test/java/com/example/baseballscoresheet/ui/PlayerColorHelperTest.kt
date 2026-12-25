package com.example.baseballscoresheet.ui

import androidx.compose.ui.graphics.Color
import com.example.baseballscoresheet.data.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class PlayerColorHelperTest {

    private fun playerWithPositions(positions: String): Player = Player(
        id = 1L,
        teamId = 1L,
        name = "テスト選手",
        kana = "てすと",
        defaultUniformNumber = 1,
        throwBat = "右投右打",
        defaultPosition = positions
    )

    @Test
    fun getSinglePrimaryColor_returnsWhiteForBlankOrOtherPosition() {
        assertEquals(Color.White, playerWithPositions("").getSinglePrimaryColor())
        assertEquals(Color.White, playerWithPositions("   ,  ").getSinglePrimaryColor())
        assertEquals(Color.White, playerWithPositions("ベンチ").getSinglePrimaryColor())
        assertEquals(Color.White, playerWithPositions("DH").getSinglePrimaryColor())
    }

    @Test
    fun getSinglePrimaryColor_returnsCategoryLightBgColorForEachPositionGroup() {
        assertEquals(PositionCategory.PITCHER.lightBgColor, playerWithPositions("投手").getSinglePrimaryColor())
        assertEquals(PositionCategory.PITCHER.lightBgColor, playerWithPositions("P").getSinglePrimaryColor())
        assertEquals(PositionCategory.CATCHER.lightBgColor, playerWithPositions("捕手").getSinglePrimaryColor())
        assertEquals(PositionCategory.INFIELD.lightBgColor, playerWithPositions("遊撃手").getSinglePrimaryColor())
        assertEquals(PositionCategory.OUTFIELD.lightBgColor, playerWithPositions("中堅手").getSinglePrimaryColor())
    }

    @Test
    fun getSinglePrimaryColor_prioritizesHighestSortedPositionWhenMultipleSpecified() {
        // PositionUtils.positionOrder はカタカナ表記（ピッチャー > キャッチャー > 内野 > 外野）
        assertEquals(
            PositionCategory.PITCHER.lightBgColor,
            playerWithPositions("レフト, ショート, ピッチャー").getSinglePrimaryColor()
        )
        assertEquals(
            PositionCategory.CATCHER.lightBgColor,
            playerWithPositions("センター, キャッチャー").getSinglePrimaryColor()
        )
        assertEquals(
            PositionCategory.INFIELD.lightBgColor,
            playerWithPositions("ライト, セカンド").getSinglePrimaryColor()
        )
    }

    @Test
    fun getMultiColorBrush_handlesEmptySingleAndMultipleDistinctCategories() {
        assertNotNull(playerWithPositions("").getMultiColorBrush())
        assertNotNull(playerWithPositions("DH").getMultiColorBrush())
        // 同一カテゴリ複数（内野のみ -> distinct で1色分岐）
        assertNotNull(playerWithPositions("1B, 2B, SS").getMultiColorBrush())
        // 複数カテゴリ（2色・3色・4色 + 余分な空白・カンマ）
        assertNotNull(playerWithPositions("投手, 捕手").getMultiColorBrush())
        assertNotNull(playerWithPositions("CF, 遊撃手, 投手, ").getMultiColorBrush())
        assertNotNull(playerWithPositions("P, C, 1B, LF, DH").getMultiColorBrush())
    }
}
