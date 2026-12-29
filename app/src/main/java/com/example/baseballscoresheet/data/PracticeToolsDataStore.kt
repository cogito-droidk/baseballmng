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
        val loaded = store.readObject<PracticeToolsData>(dataFile) ?: PracticeToolsData()
        _data.value = PracticeToolsLogic.migrateLegacyRecordsIfNeeded(loaded)
    }

    suspend fun saveSpeedGunSession(
        playerId: Long,
        distanceMeters: Double,
        sessionSpeedsKmh: List<Double>,
        measuredAt: Long = System.currentTimeMillis()
    ) = withContext(ioDispatcher) {
        if (playerId <= 0L || sessionSpeedsKmh.isEmpty()) return@withContext
        mutex.withLock {
            val current = _data.value
            val updatedSummaries = PracticeToolsLogic.upsertSpeedGunSummary(
                existing = current.speedGunSummaries,
                playerId = playerId,
                distanceMeters = distanceMeters,
                sessionSpeedsKmh = sessionSpeedsKmh,
                measuredAt = measuredAt
            )
            if (updatedSummaries === current.speedGunSummaries) return@withLock
            val updated = current.copy(speedGunSummaries = updatedSummaries)
            if (store.writeObject(dataFile, updated)) {
                _data.value = updated
            }
        }
    }

    suspend fun saveBaseRunningSession(
        playerId: Long,
        baseLengthMeters: Double,
        baseCount: Int,
        sessionMillis: List<Long>,
        measuredAt: Long = System.currentTimeMillis()
    ) = withContext(ioDispatcher) {
        if (playerId <= 0L || sessionMillis.isEmpty()) return@withContext
        mutex.withLock {
            val current = _data.value
            val updatedSummaries = PracticeToolsLogic.upsertBaseRunningSummary(
                existing = current.baseRunningSummaries,
                playerId = playerId,
                baseLengthMeters = baseLengthMeters,
                baseCount = baseCount,
                sessionMillis = sessionMillis,
                measuredAt = measuredAt
            )
            if (updatedSummaries === current.baseRunningSummaries) return@withLock
            val updated = current.copy(baseRunningSummaries = updatedSummaries)
            if (store.writeObject(dataFile, updated)) {
                _data.value = updated
            }
        }
    }

    suspend fun replaceFromBackup(newData: PracticeToolsData): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            val prev = _data.value
            val migrated = PracticeToolsLogic.migrateLegacyRecordsIfNeeded(newData)
            val ok = store.writeObject(dataFile, migrated)
            if (ok) {
                _data.value = migrated
            } else {
                store.writeObject(dataFile, prev)
            }
            ok
        }
    }
}
