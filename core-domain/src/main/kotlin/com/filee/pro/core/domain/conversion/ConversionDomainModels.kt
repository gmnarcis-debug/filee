package com.filee.pro.core.domain.conversion

import com.filee.pro.core.formats.FormatCategory
import kotlinx.serialization.Serializable

enum class JobStatus(val labelFa: String) {
    PENDING("در انتظار"),
    RUNNING("در حال پردازش"),
    COMPLETED("تکمیل شد"),
    FAILED("ناموفق"),
    CANCELLED("لغو شد")
}

data class ConversionJob(
    val id: String,
    val batchId: String,
    val inputUris: List<String>,
    val inputName: String,
    val inputFormatId: String,
    val targetFormatId: String,
    val inputSizeBytes: Long,
    val outputUri: String? = null,
    val outputFilePath: String? = null,
    val outputName: String? = null,
    val outputMimeType: String? = null,
    val outputSizeBytes: Long = 0L,
    val status: JobStatus = JobStatus.PENDING,
    val progressPercent: Int = 0,
    val stageFa: String = "آماده شروع",
    val errorMessageFa: String? = null,
    val engineId: String = "",
    val optionsJson: String = "{}",
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Serializable
data class PresetDefinition(
    val id: String,
    val nameFa: String,
    val descriptionFa: String,
    val categoryName: String = FormatCategory.IMAGE.name,
    val inputFormatId: String? = null,
    val targetFormatId: String,
    val optionsJson: String = "{}",
    val isBuiltIn: Boolean = false,
    val createdAtEpochMs: Long = 0L
)

data class ConversionHistoryEntry(
    val id: String,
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
    val status: JobStatus,
    val errorMessageFa: String? = null,
    val engineId: String = "",
    val createdAtEpochMs: Long
) {
    val sizeReductionPercent: Int?
        get() = if (inputSizeBytes > 0L && outputSizeBytes > 0L && status == JobStatus.COMPLETED) {
            (((inputSizeBytes - outputSizeBytes).toDouble() / inputSizeBytes.toDouble()) * 100.0).toInt()
        } else {
            null
        }
}

data class RecentFileEntry(
    val uriString: String,
    val displayName: String,
    val formatId: String,
    val sizeBytes: Long,
    val lastUsedEpochMs: Long
)
