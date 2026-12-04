package com.filee.pro.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "conversion_queue")
data class ConversionJobEntity(
    @PrimaryKey val id: String,
    val batchId: String,
    val inputUrisSerialized: String,
    val inputName: String,
    val inputFormatId: String,
    val targetFormatId: String,
    val inputSizeBytes: Long,
    val outputUri: String?,
    val outputFilePath: String?,
    val outputName: String?,
    val outputMimeType: String?,
    val outputSizeBytes: Long,
    val statusName: String,
    val progressPercent: Int,
    val stageFa: String,
    val errorMessageFa: String?,
    val engineId: String,
    val optionsJson: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Entity(tableName = "presets")
data class PresetEntity(
    @PrimaryKey val id: String,
    val nameFa: String,
    val descriptionFa: String,
    val categoryName: String,
    val inputFormatId: String?,
    val targetFormatId: String,
    val optionsJson: String,
    val isBuiltIn: Boolean,
    val createdAtEpochMs: Long
)

@Entity(tableName = "conversion_history")
data class HistoryEntity(
    @PrimaryKey val id: String,
    val jobId: String,
    val inputName: String,
    val inputFormatId: String,
    val outputName: String,
    val targetFormatId: String,
    val outputUri: String?,
    val outputFilePath: String?,
    val outputMimeType: String?,
    val inputSizeBytes: Long,
    val outputSizeBytes: Long,
    val statusName: String,
    val errorMessageFa: String?,
    val engineId: String,
    val createdAtEpochMs: Long
)

@Entity(tableName = "recent_files")
data class RecentFileEntity(
    @PrimaryKey val uriString: String,
    val displayName: String,
    val formatId: String,
    val sizeBytes: Long,
    val lastUsedEpochMs: Long
)
