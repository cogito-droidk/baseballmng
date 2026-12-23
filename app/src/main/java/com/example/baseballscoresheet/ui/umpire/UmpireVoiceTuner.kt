package com.example.baseballscoresheet.ui.umpire

import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import com.example.baseballscoresheet.data.UmpireVoiceStyle
import java.util.Locale

enum class UmpireCallTone {
    STRIKE,
    STRIKEOUT,
    BALL,
    WALK,
    FOUL,
    OUT,
    ANNOUNCEMENT
}

data class UmpireSpeechParams(
    val text: String,
    val pitch: Float,
    val speechRate: Float,
    val tone: UmpireCallTone
)

data class JapaneseVoiceOption(
    val name: String,
    val label: String
)

/**
 * 審判モードの音声（TTS）をコール種別ごとにチューニングし、
 * 熱を帯びたはっきりした発声に整えるヘルパー。
 */
object UmpireVoiceTuner {

    fun classifyCall(text: String): UmpireCallTone {
        val isCountReadout = text.contains("ボール") && text.contains("ストライク")
        val isInfieldFly = text.contains("インフィールドフライ")
        return when {
            text.contains("プレイボール") ||
                text.contains("ゲームセット") ||
                text.contains("デッドボール") ||
                text.contains("チェンジ") ||
                isCountReadout -> UmpireCallTone.ANNOUNCEMENT
            isInfieldFly -> UmpireCallTone.OUT
            text.contains("バッターアウト") ||
                text.contains("三振") ||
                (text.contains("ストライクスリー") && text.contains("アウト")) -> UmpireCallTone.STRIKEOUT
            text.contains("ファウル") -> UmpireCallTone.FOUL
            text.contains("フォアボール") || text.contains("四球") -> UmpireCallTone.WALK
            text.contains("ストライク") -> UmpireCallTone.STRIKE
            text.contains("アウト") -> UmpireCallTone.OUT
            text.contains("ボール") -> UmpireCallTone.BALL
            else -> UmpireCallTone.ANNOUNCEMENT
        }
    }

    fun resolveSpeechParams(
        rawText: String,
        style: UmpireVoiceStyle
    ): UmpireSpeechParams {
        val tone = classifyCall(rawText)
        val formattedText = formatForEmphasis(rawText, tone, style)

        val (basePitch, baseRate) = when (style) {
            UmpireVoiceStyle.ENERGETIC -> when (tone) {
                UmpireCallTone.STRIKEOUT -> 0.82f to 1.02f
                UmpireCallTone.STRIKE -> 0.86f to 1.06f
                UmpireCallTone.OUT -> 0.84f to 1.04f
                UmpireCallTone.FOUL -> 0.96f to 1.12f
                UmpireCallTone.BALL -> 0.94f to 1.00f
                UmpireCallTone.WALK -> 0.92f to 0.98f
                UmpireCallTone.ANNOUNCEMENT -> 0.98f to 1.02f
            }
            UmpireVoiceStyle.CALM -> when (tone) {
                UmpireCallTone.STRIKEOUT, UmpireCallTone.OUT -> 0.94f to 0.98f
                else -> 1.00f to 0.98f
            }
            UmpireVoiceStyle.FAST -> when (tone) {
                UmpireCallTone.STRIKEOUT -> 0.85f to 1.16f
                UmpireCallTone.STRIKE -> 0.88f to 1.20f
                UmpireCallTone.OUT -> 0.86f to 1.18f
                UmpireCallTone.FOUL -> 0.96f to 1.24f
                UmpireCallTone.BALL -> 0.95f to 1.14f
                UmpireCallTone.WALK -> 0.93f to 1.12f
                UmpireCallTone.ANNOUNCEMENT -> 1.00f to 1.15f
            }
        }

        return UmpireSpeechParams(
            text = formattedText,
            pitch = basePitch,
            speechRate = baseRate,
            tone = tone
        )
    }

    private fun formatForEmphasis(
        rawText: String,
        tone: UmpireCallTone,
        style: UmpireVoiceStyle
    ): String {
        if (style == UmpireVoiceStyle.CALM) return rawText
        return when (tone) {
            UmpireCallTone.STRIKEOUT -> rawText.replace("！！！", "！ ").replace("！！", "！")
            else -> rawText
        }
    }

    /**
     * 端末で利用可能な日本語 TTS ボイス一覧を返す。
     */
    fun getAvailableJapaneseVoices(tts: TextToSpeech?): List<JapaneseVoiceOption> {
        val voices = try {
            tts?.voices.orEmpty()
        } catch (_: Exception) {
            emptySet()
        }
        val jaVoices = voices
            .filter { it.locale?.language == Locale.JAPANESE.language }
            .sortedWith(
                compareBy<Voice> { it.isNetworkConnectionRequired }
                    .thenByDescending { it.quality }
                    .thenBy { it.name }
            )

        return jaVoices.mapIndexed { idx, v ->
            val tag = buildString {
                append("日本語ボイス ${idx + 1}")
                if (v.isNetworkConnectionRequired) append("（オンライン）")
                else if (v.quality >= Voice.QUALITY_HIGH) append("（高音質）")
            }
            JapaneseVoiceOption(name = v.name, label = tag)
        }
    }

    /**
     * 指定されたボイス名、または自動選択の最適日本語ボイスを TTS に適用する。
     */
    fun applyPreferredVoice(tts: TextToSpeech?, preferredVoiceName: String) {
        if (tts == null) return
        runCatching {
            tts.language = Locale.JAPANESE
        }
        val voices = try {
            tts.voices.orEmpty()
        } catch (_: Exception) {
            emptySet()
        }
        if (voices.isEmpty()) return

        val matched = if (preferredVoiceName.isNotBlank()) {
            voices.firstOrNull { it.name == preferredVoiceName }
        } else {
            voices
                .filter { it.locale?.language == Locale.JAPANESE.language && !it.isNetworkConnectionRequired }
                .maxByOrNull { it.quality }
        }
        if (matched != null) {
            try {
                tts.voice = matched
            } catch (_: Exception) {
                // デフォルトボイスにフォールバック
            }
        }
    }
}
