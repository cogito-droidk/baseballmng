package com.example.baseballscoresheet.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class UmpireDataStore(
    private val store: JsonFileStore,
    private val ioDispatcher: CoroutineDispatcher
) {
    private val mutex = Mutex()
    private val umpireStateFile = store.file("umpire_state.json")
    private val umpireHistoriesFile = store.file("umpire_histories.json")

    private val _umpireState = MutableStateFlow<UmpireSavedState?>(null)
    val umpireState: StateFlow<UmpireSavedState?> = _umpireState.asStateFlow()

    private val _umpireHistories = MutableStateFlow<List<UmpireGameHistory>>(emptyList())
    val umpireHistories: StateFlow<List<UmpireGameHistory>> = _umpireHistories.asStateFlow()

    fun loadAll() {
        _umpireState.value = store.readObject(umpireStateFile)
        _umpireHistories.value = store.readList(umpireHistoriesFile)
    }

    suspend fun saveUmpireState(state: UmpireSavedState) = withContext(ioDispatcher) {
        mutex.withLock {
            _umpireState.value = state
            store.writeObject(umpireStateFile, state)
        }
    }

    suspend fun clearUmpireState() = withContext(ioDispatcher) {
        mutex.withLock {
            _umpireState.value = null
            store.writeObject<UmpireSavedState>(umpireStateFile, null)
        }
    }

    suspend fun getUmpireState(): UmpireSavedState? = withContext(ioDispatcher) {
        mutex.withLock {
            store.readObject(umpireStateFile)
        }
    }

    suspend fun insertUmpireHistory(history: UmpireGameHistory) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _umpireHistories.value.filter { it.id != history.id } + history
            val sorted = current.sortedByDescending { it.recordedAt }
            _umpireHistories.value = sorted
            store.writeList(umpireHistoriesFile, sorted)
        }
    }

    suspend fun deleteUmpireHistory(historyId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _umpireHistories.value.filter { it.id != historyId }
            if (current.size == _umpireHistories.value.size) return@withLock
            _umpireHistories.value = current
            store.writeList(umpireHistoriesFile, current)
        }
    }

    suspend fun replaceFromBackup(state: UmpireSavedState?, histories: List<UmpireGameHistory>): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            val prevState = _umpireState.value
            val prevHistories = _umpireHistories.value
            val sorted = histories.sortedByDescending { it.recordedAt }
            val ok = store.writeObject(umpireStateFile, state) &&
                store.writeList(umpireHistoriesFile, sorted)
            if (ok) {
                _umpireState.value = state
                _umpireHistories.value = sorted
            } else {
                store.writeObject(umpireStateFile, prevState)
                store.writeList(umpireHistoriesFile, prevHistories)
            }
            ok
        }
    }
}
