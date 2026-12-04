package com.filee.pro.core.domain.conversion

import kotlinx.coroutines.flow.Flow

interface ConversionQueueRepository {
    val jobs: Flow<List<ConversionJob>>
    suspend fun getJob(jobId: String): ConversionJob?
    suspend fun enqueueJobs(jobs: List<ConversionJob>)
    suspend fun updateProgress(
        jobId: String,
        status: JobStatus,
        progressPercent: Int,
        stageFa: String,
        engineId: String? = null
    )
    suspend fun markCompleted(
        jobId: String,
        outputUri: String?,
        outputFilePath: String?,
        outputName: String,
        outputMimeType: String,
        outputSizeBytes: Long,
        stageFa: String,
        engineId: String
    )
    suspend fun markFailed(jobId: String, errorMessageFa: String)
    suspend fun markCancelled(jobId: String)
    suspend fun retryJob(jobId: String)
    suspend fun removeJob(jobId: String)
    suspend fun clearCompleted()
}

interface PresetRepository {
    val presets: Flow<List<PresetDefinition>>
    suspend fun seedBuiltInPresetsIfNeeded()
    suspend fun savePreset(preset: PresetDefinition)
    suspend fun deleteUserPreset(presetId: String)
    suspend fun exportPresetsJson(): String
    suspend fun importPresetsJson(rawJson: String): Result<Int>
}

interface HistoryRepository {
    val history: Flow<List<ConversionHistoryEntry>>
    suspend fun record(entry: ConversionHistoryEntry)
    suspend fun deleteEntry(id: String)
    suspend fun clearAll()
}

interface RecentFilesRepository {
    val recentFiles: Flow<List<RecentFileEntry>>
    suspend fun recordRecent(entry: RecentFileEntry)
    suspend fun clearRecent()
}
