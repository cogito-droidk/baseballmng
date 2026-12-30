package com.example.baseballscoresheet.ui.stats

import android.content.Context
import com.example.baseballscoresheet.data.JsonFileStore
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 大会表（リーグ星取表・トーナメント表）の永続化ストア（JsonFileStore ベース）。
 * 既存の GameDataStore / TeamDataStore / 通算成績ロジックには一切書き込まない。
 *
 * - 破損時は JsonFileStore が `.corrupted.<epochMs>` へ退避し、空リスト上書きによる無言全消しを防止する。
 * - 初回読み込み時、JSON ファイル未存在かつ旧 SharedPreferences にデータがある場合は自動マイグレーションする。
 *
 * ProGuard: TournamentBoard 系はすべて com.example.baseballscoresheet.** 配下の
 * @Serializable クラスであるため app/proguard-rules.pro で自動 -keep 対象。
 */
object TournamentBoardStore {
    private const val LEGACY_PREFS_NAME = "tournament_boards_store"
    private const val LEGACY_KEY_BOARDS_JSON = "boards_json"
    private const val BOARDS_FILENAME = "tournament_boards.json"

    private val legacyJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }
    private val listSerializer = ListSerializer(TournamentBoard.serializer())

    private val storeLock = Any()

    @Volatile
    private var cachedStore: JsonFileStore? = null

    private fun storeFor(context: Context): JsonFileStore {
        val baseDir = context.applicationContext.filesDir
        val existing = cachedStore
        if (existing != null && existing.baseDir == baseDir) return existing
        return synchronized(this) {
            val current = cachedStore
            if (current != null && current.baseDir == baseDir) {
                current
            } else {
                JsonFileStore(baseDir).also { cachedStore = it }
            }
        }
    }

    private fun boardsFile(store: JsonFileStore): File = store.file(BOARDS_FILENAME)

    private fun migrateLegacyPrefsIfNeeded(context: Context, store: JsonFileStore) {
        val file = boardsFile(store)
        if (file.exists()) return
        val prefs = context.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(LEGACY_KEY_BOARDS_JSON, null).orEmpty()
        if (raw.isBlank()) return
        val migrated = runCatching { legacyJson.decodeFromString(listSerializer, raw) }.getOrNull() ?: return
        if (store.writeList(file, migrated)) {
            prefs.edit().remove(LEGACY_KEY_BOARDS_JSON).apply()
        }
    }

    fun loadBoards(context: Context): List<TournamentBoard> = synchronized(storeLock) {
        val store = storeFor(context)
        migrateLegacyPrefsIfNeeded(context, store)
        store.readList(boardsFile(store))
    }

    fun saveBoards(context: Context, boards: List<TournamentBoard>): Boolean = synchronized(storeLock) {
        val store = storeFor(context)
        store.writeList(boardsFile(store), boards)
    }

    fun replaceFromBackup(context: Context, boards: List<TournamentBoard>): Boolean = synchronized(storeLock) {
        val store = storeFor(context)
        val written = store.writeList(boardsFile(store), boards)
        if (written) {
            context.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(LEGACY_KEY_BOARDS_JSON)
                .apply()
        }
        written
    }

    fun upsertBoard(context: Context, board: TournamentBoard): List<TournamentBoard> = synchronized(storeLock) {
        val updated = board.copy(updatedAt = System.currentTimeMillis())
        val merged = (listOf(updated) + loadBoards(context))
            .groupBy { it.id }
            .values
            .mapNotNull { group -> group.maxByOrNull { it.updatedAt } }
            .sortedByDescending { it.updatedAt }
        saveBoards(context, merged)
        merged
    }

    fun deleteBoard(context: Context, boardId: String): List<TournamentBoard> = synchronized(storeLock) {
        val updated = loadBoards(context).filterNot { it.id == boardId }
        saveBoards(context, updated)
        updated
    }
}
