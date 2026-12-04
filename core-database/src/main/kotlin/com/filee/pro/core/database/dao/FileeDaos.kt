package com.filee.pro.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.filee.pro.core.database.entity.ConversionJobEntity
import com.filee.pro.core.database.entity.HistoryEntity
import com.filee.pro.core.database.entity.PresetEntity
import com.filee.pro.core.database.entity.RecentFileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface QueueDao {
    @Query("SELECT * FROM conversion_queue ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<ConversionJobEntity>>

    @Query("SELECT * FROM conversion_queue WHERE id = :jobId LIMIT 1")
    suspend fun getById(jobId: String): ConversionJobEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ConversionJobEntity>)

    @Query(
        """
        UPDATE conversion_queue 
        SET statusName = :statusName, 
            progressPercent = :progressPercent, 
            stageFa = :stageFa, 
            engineId = COALESCE(:engineId, engineId),
            updatedAtEpochMs = :updatedAtEpochMs
        WHERE id = :jobId AND (:statusName != 'RUNNING' OR statusName != 'CANCELLED')
        """
    )
    suspend fun updateProgress(
        jobId: String,
        statusName: String,
        progressPercent: Int,
        stageFa: String,
        engineId: String?,
        updatedAtEpochMs: Long
    )

    @Query(
        """
        UPDATE conversion_queue
        SET statusName = :statusName,
            progressPercent = 100,
            outputUri = :outputUri,
            outputFilePath = :outputFilePath,
            outputName = :outputName,
            outputMimeType = :outputMimeType,
            outputSizeBytes = :outputSizeBytes,
            stageFa = :stageFa,
            engineId = :engineId,
            errorMessageFa = NULL,
            updatedAtEpochMs = :updatedAtEpochMs
        WHERE id = :jobId AND statusName != 'CANCELLED'
        """
    )
    suspend fun markCompleted(
        jobId: String,
        statusName: String,
        outputUri: String?,
        outputFilePath: String?,
        outputName: String,
        outputMimeType: String,
        outputSizeBytes: Long,
        stageFa: String,
        engineId: String,
        updatedAtEpochMs: Long
    )

    @Query(
        """
        UPDATE conversion_queue
        SET statusName = :statusName,
            errorMessageFa = :errorMessageFa,
            stageFa = :stageFa,
            updatedAtEpochMs = :updatedAtEpochMs
        WHERE id = :jobId
        """
    )
    suspend fun markTerminalError(
        jobId: String,
        statusName: String,
        errorMessageFa: String?,
        stageFa: String,
        updatedAtEpochMs: Long
    )

    @Query("DELETE FROM conversion_queue WHERE id = :jobId")
    suspend fun deleteById(jobId: String)

    @Query("DELETE FROM conversion_queue WHERE statusName IN ('COMPLETED', 'FAILED', 'CANCELLED')")
    suspend fun clearTerminal()
}

@Dao
interface PresetDao {
    @Query("SELECT * FROM presets ORDER BY isBuiltIn DESC, createdAtEpochMs DESC")
    fun observeAll(): Flow<List<PresetEntity>>

    @Query("SELECT COUNT(*) FROM presets WHERE isBuiltIn = 1")
    suspend fun countBuiltIn(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<PresetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: PresetEntity)

    @Query("DELETE FROM presets WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteUserPreset(id: String)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM conversion_history ORDER BY createdAtEpochMs DESC LIMIT 200")
    fun observeAll(): Flow<List<HistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: HistoryEntity)

    @Query("DELETE FROM conversion_history WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM conversion_history")
    suspend fun clearAll()
}

@Dao
interface RecentFileDao {
    @Query("SELECT * FROM recent_files ORDER BY lastUsedEpochMs DESC LIMIT 20")
    fun observeRecent(): Flow<List<RecentFileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: RecentFileEntity)

    @Query("DELETE FROM recent_files")
    suspend fun clearAll()
}
