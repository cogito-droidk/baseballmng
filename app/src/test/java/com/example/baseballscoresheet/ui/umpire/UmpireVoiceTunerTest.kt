package com.example.baseballscoresheet.ui.umpire

import com.example.baseballscoresheet.data.UmpireVoiceStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UmpireVoiceTunerTest {

    @Test
    fun classifyCall_detectsStrikeoutStrikeBallFoulAndAnnouncement() {
        assertEquals(UmpireCallTone.STRIKEOUT, UmpireVoiceTuner.classifyCall("ストライク！！！バッターアウト！！"))
        assertEquals(UmpireCallTone.STRIKE, UmpireVoiceTuner.classifyCall("ストライク！"))
        assertEquals(UmpireCallTone.WALK, UmpireVoiceTuner.classifyCall("フォアボール！"))
        assertEquals(UmpireCallTone.BALL, UmpireVoiceTuner.classifyCall("ボール！"))
        assertEquals(UmpireCallTone.FOUL, UmpireVoiceTuner.classifyCall("ファウルボール！"))
        assertEquals(UmpireCallTone.ANNOUNCEMENT, UmpireVoiceTuner.classifyCall("試合終了まで、あと5分です"))
    }

    @Test
    fun resolveSpeechParams_energeticUsesLowerFirmPitchForStrikeout() {
        val strikeout = UmpireVoiceTuner.resolveSpeechParams("ストライク！！！バッターアウト！！", UmpireVoiceStyle.ENERGETIC)
        val ball = UmpireVoiceTuner.resolveSpeechParams("ボール！", UmpireVoiceStyle.ENERGETIC)
        val fastStrike = UmpireVoiceTuner.resolveSpeechParams("ストライク！", UmpireVoiceStyle.FAST)
        val energeticStrike = UmpireVoiceTuner.resolveSpeechParams("ストライク！", UmpireVoiceStyle.ENERGETIC)

        assertTrue(strikeout.pitch < ball.pitch)
        assertTrue(strikeout.pitch < 1.0f)
        assertTrue(fastStrike.speechRate > energeticStrike.speechRate)
    }

    @Test
    fun classifyCall_prioritizesAnnouncementsFoulAndInfieldFlyProperly() {
        assertEquals(UmpireCallTone.ANNOUNCEMENT, UmpireVoiceTuner.classifyCall("プレイボール！"))
        assertEquals(UmpireCallTone.ANNOUNCEMENT, UmpireVoiceTuner.classifyCall("ゲームセット！"))
        assertEquals(UmpireCallTone.ANNOUNCEMENT, UmpireVoiceTuner.classifyCall("デッドボール！"))
        assertEquals(UmpireCallTone.ANNOUNCEMENT, UmpireVoiceTuner.classifyCall("チェンジ！"))
        assertEquals(UmpireCallTone.ANNOUNCEMENT, UmpireVoiceTuner.classifyCall("1ボール、2ストライク"))
        assertEquals(UmpireCallTone.OUT, UmpireVoiceTuner.classifyCall("インフィールドフライ、バッターアウト！"))
        assertEquals(UmpireCallTone.STRIKEOUT, UmpireVoiceTuner.classifyCall("ストライクスリー！アウト！"))
        assertEquals(UmpireCallTone.FOUL, UmpireVoiceTuner.classifyCall("ファウル、2ストライク"))
    }
}
