package com.example.baseballscoresheet.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class AttendanceDataStore(
    private val store: JsonFileStore,
    private val ioDispatcher: CoroutineDispatcher
) {
    private val mutex = Mutex()
    private val attendanceRecordsFile = store.file("attendance_records.json")
    private val importAliasesFile = store.file("attendance_import_aliases.json")

    private val _attendanceRecords = MutableStateFlow<List<AttendanceRecord>>(emptyList())
    val attendanceRecords: StateFlow<List<AttendanceRecord>> = _attendanceRecords.asStateFlow()

    private val _attendanceImportAliases = MutableStateFlow<List<AttendanceImportAlias>>(emptyList())
    val attendanceImportAliases: StateFlow<List<AttendanceImportAlias>> = _attendanceImportAliases.asStateFlow()

    fun loadAll() {
        _attendanceRecords.value = store.readList(attendanceRecordsFile)
        _attendanceImportAliases.value = store.readList(importAliasesFile)
    }

    suspend fun insertAttendanceRecord(
        record: AttendanceRecord,
        currentMyTeamSeasonId: () -> Long?
    ) = withContext(ioDispatcher) {
        mutex.withLock {
            val existing = _attendanceRecords.value.find { it.id == record.id }
            val resolvedId = if (record.id > 0L) {
                record.id
            } else {
                System.currentTimeMillis().coerceAtLeast((_attendanceRecords.value.maxOfOrNull { it.id } ?: 0L) + 1L)
            }
            val resolvedRecord = record.copy(
                id = resolvedId,
                seasonId = if (existing == null && record.seasonId == null) currentMyTeamSeasonId() else record.seasonId,
                title = record.title.trim(),
                divisionIds = record.divisionIds.distinct().sorted(),
                guestPlayerNames = record.guestPlayerNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
                updatedAt = System.currentTimeMillis()
            )
            val current = _attendanceRecords.value.filter { it.id != resolvedRecord.id } + resolvedRecord
            val sorted = sortRecords(current)
            _attendanceRecords.value = sorted
            store.writeList(attendanceRecordsFile, sorted)
        }
    }

    suspend fun deleteAttendanceRecord(recordId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _attendanceRecords.value.filter { it.id != recordId }
            if (current.size == _attendanceRecords.value.size) return@withLock
            _attendanceRecords.value = current
            store.writeList(attendanceRecordsFile, current)
        }
    }

    suspend fun duplicateAttendanceRecord(recordId: Long, newDate: String): AttendanceRecord? =
        withContext(ioDispatcher) {
            mutex.withLock {
                val source = _attendanceRecords.value.find { it.id == recordId } ?: return@withLock null
                val newId = System.currentTimeMillis().coerceAtLeast(
                    (_attendanceRecords.value.maxOfOrNull { it.id } ?: 0L) + 1L
                )
                val duplicated = source.copy(
                    id = newId,
                    date = newDate.trim().ifEmpty { source.date },
                    title = if (source.title.isBlank()) "" else "${source.title} (コピー)",
                    updatedAt = System.currentTimeMillis()
                )
                val updated = sortRecords(_attendanceRecords.value + duplicated)
                _attendanceRecords.value = updated
                store.writeList(attendanceRecordsFile, updated)
                duplicated
            }
        }

    suspend fun removeDivisionReference(divisionId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            var changed = false
            val updated = _attendanceRecords.value.map { ar ->
                if (divisionId in ar.divisionIds) {
                    changed = true
                    ar.copy(divisionIds = ar.divisionIds.filterNot { it == divisionId })
                } else ar
            }
            if (changed) {
                _attendanceRecords.value = updated
                store.writeList(attendanceRecordsFile, updated)
            }
        }
    }

    suspend fun removeSeasonReference(seasonId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            var changed = false
            val updated = _attendanceRecords.value.map { ar ->
                if (ar.seasonId == seasonId) {
                    changed = true
                    ar.copy(seasonId = null)
                } else ar
            }
            if (changed && store.writeList(attendanceRecordsFile, updated)) {
                _attendanceRecords.value = updated
            }
        }
    }

    suspend fun replaceFromBackup(
        records: List<AttendanceRecord>,
        aliases: List<AttendanceImportAlias> = emptyList()
    ): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            val prevRecords = _attendanceRecords.value
            val prevAliases = _attendanceImportAliases.value
            val sorted = sortRecords(records)
            val sortedAliases = aliases
                .filter { it.normalizedSourceName.isNotBlank() }
                .distinctBy { it.teamId to it.normalizedSourceName }
                .sortedWith(compareBy<AttendanceImportAlias> { it.teamId }.thenBy { it.normalizedSourceName })
            val ok = store.writeList(attendanceRecordsFile, sorted) &&
                store.writeList(importAliasesFile, sortedAliases)
            if (ok) {
                _attendanceRecords.value = sorted
                _attendanceImportAliases.value = sortedAliases
            } else {
                store.writeList(attendanceRecordsFile, prevRecords)
                store.writeList(importAliasesFile, prevAliases)
            }
            ok
        }
    }

    suspend fun upsertAttendanceImportAliases(aliases: List<AttendanceImportAlias>) = withContext(ioDispatcher) {
        if (aliases.isEmpty()) return@withContext
        mutex.withLock {
            val now = System.currentTimeMillis()
            val mergedMap = _attendanceImportAliases.value
                .associateBy { it.teamId to it.normalizedSourceName }
                .toMutableMap()
            aliases.forEach { alias ->
                if (alias.normalizedSourceName.isNotBlank()) {
                    mergedMap[alias.teamId to alias.normalizedSourceName] = alias.copy(updatedAt = now)
                }
            }
            val updated = mergedMap.values
                .sortedWith(compareBy<AttendanceImportAlias> { it.teamId }.thenBy { it.normalizedSourceName })
            _attendanceImportAliases.value = updated
            store.writeList(importAliasesFile, updated)
        }
    }

    private fun sortRecords(records: List<AttendanceRecord>): List<AttendanceRecord> {
        return records.sortedWith(
            compareByDescending<AttendanceRecord> { it.date }
                .thenByDescending { it.updatedAt }
                .thenByDescending { it.id }
        )
    }
}
