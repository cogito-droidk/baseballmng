package com.example.baseballscoresheet.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class PracticeToolsDataStore(
    private val store: JsonFileStore,
    private val ioDispatcher: CoroutineDispatcher
) {
    private val mutex = Mutex()
    private val dataFile = store.file("practice_tools.json")

    private val _data = MutableStateFlow(PracticeToolsData())
    val data: StateFlow<PracticeToolsData> = _data.asStateFlow()

    fun loadAll() {
        _data.value = store.readObject<PracticeToolsData>(dataFile) ?: PracticeToolsData()
    }

    suspend fun addSpeedGunRecord(record: SpeedGunRecord) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _data.value
            val nextId = if (record.id > 0L) record.id else {
                (current.speedGunRecords.maxOfOrNull { it.id } ?: 0L) + 1L
            }
            val updatedList = (listOf(record.copy(id = nextId)) + current.speedGunRecords)
                .take(MAX_RECORDS_PER_TOOL)
            val updated = current.copy(speedGunRecords = updatedList)
            if (store.writeObject(dataFile, updated)) {
                _data.value = updated
            }
        }
    }

    suspend fun addBaseRunningRecord(record: BaseRunningRecord) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _data.value
            val nextId = if (record.id > 0L) record.id else {
                (current.baseRunningRecords.maxOfOrNull { it.id } ?: 0L) + 1L
            }
            val updatedList = (listOf(record.copy(id = nextId)) + current.baseRunningRecords)
                .take(MAX_RECORDS_PER_TOOL)
            val updated = current.copy(baseRunningRecords = updatedList)
            if (store.writeObject(dataFile, updated)) {
                _data.value = updated
            }
        }
    }

    suspend fun setApplyRunningSpeedToAbility(playerId: Long, enabled: Boolean) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _data.value
            val updatedIds = if (enabled) {
                current.applyRunningSpeedToAbilityPlayerIds + playerId
            } else {
                current.applyRunningSpeedToAbilityPlayerIds - playerId
            }
            val updated = current.copy(applyRunningSpeedToAbilityPlayerIds = updatedIds)
            if (store.writeObject(dataFile, updated)) {
                _data.value = updated
            }
        }
    }

    suspend fun replaceFromBackup(newData: PracticeToolsData): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            val prev = _data.value
            val ok = store.writeObject(dataFile, newData)
            if (ok) {
                _data.value = newData
            } else {
                store.writeObject(dataFile, prev)
            }
            ok
        }
    }

    private companion object {
        const val MAX_RECORDS_PER_TOOL = 200
    }
}
