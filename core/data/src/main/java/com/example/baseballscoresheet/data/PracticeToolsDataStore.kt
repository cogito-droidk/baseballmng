package com.example.baseballscoresheet.data

import kotlin.math.abs
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class PracticeToolsDataStore(
    private val store: JsonFileStore,
    private val ioDispatcher: CoroutineDispatcher
) {
    private val mutex = Mutex()
    private val dataFile = store.file("practice_tools.json")

    private val _data = MutableStateFlow(PracticeToolsData())
    val data: StateFlow<PracticeToolsData> = _data.asStateFlow()

    fun loadAll() {
        val loaded = store.readObject<PracticeToolsData>(dataFile) ?: PracticeToolsData()
        val migrated = PracticeToolsLogic.migrateLegacyRecordsIfNeeded(loaded)
        _data.value = migrated
        if (loaded.speedGunRecords.isNotEmpty() || loaded.baseRunningRecords.isNotEmpty()) {
            store.writeObject(dataFile, migrated)
        }
    }

    suspend fun saveSpeedGunSession(
        playerId: Long,
        distanceMeters: Double,
        sessionSpeedsKmh: List<Double>,
        measuredAt: Long = System.currentTimeMillis(),
        isRubberBall: Boolean = true
    ): Boolean = withContext(ioDispatcher) {
        if (playerId <= 0L || sessionSpeedsKmh.isEmpty()) return@withContext false
        mutex.withLock {
            val current = _data.value
            val updatedSummaries = PracticeToolsLogic.upsertSpeedGunSummary(
                existing = current.speedGunSummaries,
                playerId = playerId,
                distanceMeters = distanceMeters,
                sessionSpeedsKmh = sessionSpeedsKmh,
                measuredAt = measuredAt,
                isRubberBall = isRubberBall
            )
            if (updatedSummaries === current.speedGunSummaries) return@withLock false
            val updated = current.copy(speedGunSummaries = updatedSummaries)
            val ok = store.writeObject(dataFile, updated)
            if (ok) {
                _data.value = updated
            }
            ok
        }
    }

    suspend fun updateSpeedGunPersonalBest(
        playerId: Long,
        distanceMeters: Double,
        newPbMaxKmh: Double,
        clearPreviousPb: Boolean = false
    ): Boolean = withContext(ioDispatcher) {
        if (playerId <= 0L) return@withContext false
        mutex.withLock {
            val current = _data.value
            val updatedSummaries = PracticeToolsLogic.updateSpeedGunPersonalBest(
                existing = current.speedGunSummaries,
                playerId = playerId,
                distanceMeters = distanceMeters,
                newPbMaxKmh = newPbMaxKmh,
                clearPreviousPb = clearPreviousPb
            )
            if (updatedSummaries == current.speedGunSummaries) return@withLock true
            val updated = current.copy(speedGunSummaries = updatedSummaries)
            val ok = store.writeObject(dataFile, updated)
            if (ok) {
                _data.value = updated
            }
            ok
        }
    }

    suspend fun saveBaseRunningSession(
        playerId: Long,
        baseLengthMeters: Double,
        baseCount: Int,
        sessionMillis: List<Long>,
        measuredAt: Long = System.currentTimeMillis()
    ): Boolean = withContext(ioDispatcher) {
        if (playerId <= 0L || sessionMillis.isEmpty()) return@withContext false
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
            if (updatedSummaries === current.baseRunningSummaries) return@withLock false
            val updated = current.copy(baseRunningSummaries = updatedSummaries)
            val ok = store.writeObject(dataFile, updated)
            if (ok) {
                _data.value = updated
            }
            ok
        }
    }

    suspend fun deleteSpeedGunSummary(
        playerId: Long,
        distanceMeters: Double
    ): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _data.value
            val remaining = current.speedGunSummaries.filterNot {
                it.playerId == playerId && abs(it.distanceMeters - distanceMeters) < 0.01
            }
            if (remaining.size == current.speedGunSummaries.size) return@withLock true
            val updated = current.copy(speedGunSummaries = remaining)
            val ok = store.writeObject(dataFile, updated)
            if (ok) {
                _data.value = updated
            }
            ok
        }
    }

    suspend fun deleteBaseRunningSummary(
        playerId: Long,
        baseLengthMeters: Double,
        baseCount: Int
    ): Boolean = withContext(ioDispatcher) {
        val drillType = PracticeToolsLogic.buildBaseRunningDrillType(baseLengthMeters, baseCount)
        mutex.withLock {
            val current = _data.value
            val remaining = current.baseRunningSummaries.filterNot {
                it.playerId == playerId && (
                    it.drillType == drillType || (
                        it.baseCount == baseCount &&
                            abs(it.baseLengthMeters - baseLengthMeters) < 0.01
                        )
                    )
            }
            if (remaining.size == current.baseRunningSummaries.size) return@withLock true
            val updated = current.copy(baseRunningSummaries = remaining)
            val ok = store.writeObject(dataFile, updated)
            if (ok) {
                _data.value = updated
            }
            ok
        }
    }

    suspend fun deleteSummariesForPlayer(playerId: Long): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _data.value
            val speedRem = current.speedGunSummaries.filterNot { it.playerId == playerId }
            val runRem = current.baseRunningSummaries.filterNot { it.playerId == playerId }
            val formRem = current.formCheckRecords.filterNot { it.playerId == playerId }
            val unchanged = speedRem.size == current.speedGunSummaries.size &&
                runRem.size == current.baseRunningSummaries.size &&
                formRem.size == current.formCheckRecords.size
            if (unchanged) return@withLock true
            val updated = current.copy(
                speedGunSummaries = speedRem,
                baseRunningSummaries = runRem,
                formCheckRecords = formRem
            )
            val ok = store.writeObject(dataFile, updated)
            if (ok) {
                _data.value = updated
            }
            ok
        }
    }

    suspend fun updateSettings(settings: PracticeToolsSettings): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _data.value
            if (current.settings == settings) return@withLock true
            val updated = current.copy(settings = settings)
            val ok = store.writeObject(dataFile, updated)
            if (ok) {
                _data.value = updated
            }
            ok
        }
    }

    suspend fun saveFormCheckRecord(record: FormCheckRecord): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _data.value
            val updatedRecords = FormCheckAnalyzer.upsertRecord(current.formCheckRecords, record)
            val updated = current.copy(formCheckRecords = updatedRecords)
            val ok = store.writeObject(dataFile, updated)
            if (ok) {
                _data.value = updated
            }
            ok
        }
    }

    suspend fun deleteFormCheckRecord(recordId: Long): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _data.value
            val remaining = current.formCheckRecords.filterNot { it.id == recordId }
            if (remaining.size == current.formCheckRecords.size) return@withLock true
            val updated = current.copy(formCheckRecords = remaining)
            val ok = store.writeObject(dataFile, updated)
            if (ok) {
                _data.value = updated
            }
            ok
        }
    }

    suspend fun replaceFromBackup(newData: PracticeToolsData): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            val migrated = PracticeToolsLogic.migrateLegacyRecordsIfNeeded(newData)
            val ok = store.writeObject(dataFile, migrated)
            if (ok) {
                _data.value = migrated
            }
            ok
        }
    }
}
