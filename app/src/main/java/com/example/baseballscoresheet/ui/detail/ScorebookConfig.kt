package com.example.baseballscoresheet.ui.detail

import com.example.baseballscoresheet.data.AppSettings
import com.example.baseballscoresheet.data.ScorebookSymbols

object ScorebookConfig {
    var defaultSheetInnings: Int = AppSettings.DEFAULT_SHEET_INNINGS
        private set

    var symbols: ScorebookSymbols = ScorebookSymbols()
        private set

    val ballSymbol: String get() = symbols.ball
    val strikeSymbol: String get() = symbols.calledStrike
    val swingStrikeSymbol: String get() = symbols.swingingStrike
    val foulSymbol: String get() = symbols.foul
    val walkSymbol: String get() = symbols.walk
    val hitByPitchSymbol: String get() = symbols.hitByPitch
    val singleHitSymbol: String get() = symbols.singleHit
    val doubleHitSymbol: String get() = symbols.doubleHit
    val tripleHitSymbol: String get() = symbols.tripleHit
    val homeRunSymbol: String get() = symbols.homeRun

    fun apply(settings: AppSettings) {
        defaultSheetInnings = settings.defaultSheetInnings.coerceIn(1, 15)
        symbols = settings.scorebookSymbols
    }

    fun resetToDefault() {
        apply(AppSettings())
    }
}
