package com.example.baseballscoresheet.ui.stats

import android.content.Context
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * 大会表（リーグ星取表・トーナメント表）の軽量永続化ストア。
 * 既存の GameDataStore / TeamDataStore / 通算成績ロジックには一切書き込まない。
 *
 * ProGuard: TournamentBoard 系はすべて com.example.baseballscoresheet.** 配下の
 * @Serializable クラスであるため app/proguard-rules.pro で自動 -keep 対象。
 */
object TournamentBoardStore {
    private const val PREFS_NAME = "tournament_boards_store"
    private const val KEY_BOARDS_JSON = "boards_json"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val listSerializer = ListSerializer(TournamentBoard.serializer())

    fun loadBoards(context: Context): List<TournamentBoard> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_BOARDS_JSON, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString(listSerializer, raw)
        }.getOrElse { emptyList() }
    }

    fun saveBoards(context: Context, boards: List<TournamentBoard>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val encoded = json.encodeToString(listSerializer, boards)
        prefs.edit().putString(KEY_BOARDS_JSON, encoded).apply()
    }

    fun replaceFromBackup(context: Context, boards: List<TournamentBoard>): Boolean {
        return runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val encoded = json.encodeToString(listSerializer, boards)
            prefs.edit().putString(KEY_BOARDS_JSON, encoded).commit()
        }.getOrDefault(false)
    }

    fun upsertBoard(context: Context, board: TournamentBoard): List<TournamentBoard> {
        val current = loadBoards(context).toMutableList()
        val idx = current.indexOfFirst { it.id == board.id }
        val updated = board.copy(updatedAt = System.currentTimeMillis())
        if (idx >= 0) {
            current[idx] = updated
        } else {
            current.add(0, updated)
        }
        saveBoards(context, current)
        return current
    }

    fun deleteBoard(context: Context, boardId: String): List<TournamentBoard> {
        val updated = loadBoards(context).filterNot { it.id == boardId }
        saveBoards(context, updated)
        return updated
    }
}
