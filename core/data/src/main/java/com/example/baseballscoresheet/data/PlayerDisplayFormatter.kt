package com.example.baseballscoresheet.data

/**
 * 選手名・背番号の表示フォーマットを統一する純粋ヘルパー。
 * 背番号未設定（UNIFORM_NUMBER_NONE / 負数）で "#-1" が出ないようにガードする。
 */
object PlayerDisplayFormatter {

    fun formatWithNumber(player: Player): String =
        if (player.hasUniformNumber) {
            "#${player.uniformNumberDisplay} ${player.name}"
        } else {
            player.name
        }

    fun formatWithNumber(name: String, uniformNumber: Int): String =
        if (uniformNumber >= 0 && uniformNumber != Player.UNIFORM_NUMBER_NONE) {
            "#$uniformNumber $name"
        } else {
            name
        }

    fun formatShort(player: Player): String =
        if (player.hasUniformNumber) {
            "#${player.uniformNumberDisplay}"
        } else {
            player.name.take(3)
        }
}
