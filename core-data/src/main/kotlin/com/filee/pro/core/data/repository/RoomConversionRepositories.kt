package com.filee.pro.core.data.repository

import com.filee.pro.core.database.dao.HistoryDao
import com.filee.pro.core.database.dao.PresetDao
import com.filee.pro.core.database.dao.QueueDao
import com.filee.pro.core.database.dao.RecentFileDao
import com.filee.pro.core.database.entity.ConversionJobEntity
import com.filee.pro.core.database.entity.HistoryEntity
import com.filee.pro.core.database.entity.PresetEntity
import com.filee.pro.core.database.entity.RecentFileEntity
import com.filee.pro.core.domain.conversion.ConversionHistoryEntry
import com.filee.pro.core.domain.conversion.ConversionJob
import com.filee.pro.core.domain.conversion.ConversionQueueRepository
import com.filee.pro.core.domain.conversion.HistoryRepository
import com.filee.pro.core.domain.conversion.JobStatus
import com.filee.pro.core.domain.conversion.PresetDefinition
import com.filee.pro.core.domain.conversion.PresetRepository
import com.filee.pro.core.domain.conversion.RecentFileEntry
import com.filee.pro.core.domain.conversion.RecentFilesRepository
import com.filee.pro.core.engineapi.ConversionOptions
import com.filee.pro.core.engineapi.PdfOperation
import com.filee.pro.core.engineapi.PdfPageSize
import com.filee.pro.core.formats.FormatCategory
import com.filee.pro.core.formats.FormatRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

class RoomQueueRepository(
    private val queueDao: QueueDao
) : ConversionQueueRepository {

    override val jobs: Flow<List<ConversionJob>> = queueDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    override suspend fun getJob(jobId: String): ConversionJob? =
        queueDao.getById(jobId)?.toDomain()

    override suspend fun enqueueJobs(jobs: List<ConversionJob>) {
        queueDao.insertAll(jobs.map { it.toEntity() })
    }

    override suspend fun updateProgress(
        jobId: String,
        status: JobStatus,
        progressPercent: Int,
        stageFa: String,
        engineId: String?
    ) {
        queueDao.updateProgress(
            jobId = jobId,
            statusName = status.name,
            progressPercent = progressPercent.coerceIn(0, 100),
            stageFa = stageFa,
            engineId = engineId,
            updatedAtEpochMs = System.currentTimeMillis()
        )
    }

    override suspend fun markCompleted(
        jobId: String,
        outputUri: String?,
        outputFilePath: String?,
        outputName: String,
        outputMimeType: String,
        outputSizeBytes: Long,
        stageFa: String,
        engineId: String
    ) {
        queueDao.markCompleted(
            jobId = jobId,
            statusName = JobStatus.COMPLETED.name,
            outputUri = outputUri,
            outputFilePath = outputFilePath,
            outputName = outputName,
            outputMimeType = outputMimeType,
            outputSizeBytes = outputSizeBytes,
            stageFa = stageFa,
            engineId = engineId,
            updatedAtEpochMs = System.currentTimeMillis()
        )
    }

    override suspend fun markFailed(jobId: String, errorMessageFa: String) {
        queueDao.markTerminalError(
            jobId = jobId,
            statusName = JobStatus.FAILED.name,
            errorMessageFa = errorMessageFa,
            stageFa = "خطا در تبدیل",
            updatedAtEpochMs = System.currentTimeMillis()
        )
    }

    override suspend fun markCancelled(jobId: String) {
        queueDao.markTerminalError(
            jobId = jobId,
            statusName = JobStatus.CANCELLED.name,
            errorMessageFa = "تبدیل توسط کاربر لغو شد.",
            stageFa = "لغو شد",
            updatedAtEpochMs = System.currentTimeMillis()
        )
    }

    override suspend fun retryJob(jobId: String) {
        queueDao.updateProgress(
            jobId = jobId,
            statusName = JobStatus.PENDING.name,
            progressPercent = 0,
            stageFa = "آماده اجرای مجدد",
            engineId = null,
            updatedAtEpochMs = System.currentTimeMillis()
        )
    }

    override suspend fun removeJob(jobId: String) {
        queueDao.deleteById(jobId)
    }

    override suspend fun clearCompleted() {
        queueDao.clearTerminal()
    }
}

@Serializable
private data class PresetsExportBundle(
    val schemaVersion: Int = 1,
    val presets: List<PresetDefinition>
)

class RoomPresetRepository(
    private val presetDao: PresetDao
) : PresetRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    override val presets: Flow<List<PresetDefinition>> = presetDao.observeAll().map { entities ->
        entities.map { it.toDomain() }
    }

    override suspend fun seedBuiltInPresetsIfNeeded() {
        if (presetDao.countBuiltIn() > 0) return
        val now = 1_700_000_000_000L
        val defaults = listOf(
            PresetDefinition(
                id = "builtin_img_webp_90",
                nameFa = "بهینه‌سازی وب (WebP کیفیت ۹۰٪)",
                descriptionFa = "کاهش چشمگیر حجم تصاویر برای وب و پیام‌رسان‌ها با حفظ شفافیت و جزئیات",
                categoryName = FormatCategory.IMAGE.name,
                inputFormatId = "PNG",
                targetFormatId = "WEBP",
                optionsJson = ConversionOptions(quality = 90, maxWidthPx = 1920).toJsonString(),
                isBuiltIn = true,
                createdAtEpochMs = now
            ),
            PresetDefinition(
                id = "builtin_img_bg_remove",
                nameFa = "حذف پس‌زمینه ساده و خروجی PNG شفاف",
                descriptionFa = "شفاف‌سازی پس‌زمینه‌های روشن یا یک‌دست برای لوگوها و اسناد اسکن‌شده",
                categoryName = FormatCategory.IMAGE.name,
                inputFormatId = "JPG",
                targetFormatId = "PNG",
                optionsJson = ConversionOptions(removeBackground = true, backgroundColorTolerance = 40).toJsonString(),
                isBuiltIn = true,
                createdAtEpochMs = now + 1
            ),
            PresetDefinition(
                id = "builtin_img_to_a4_pdf",
                nameFa = "تبدیل تصاویر به PDF استاندارد A4",
                descriptionFa = "چینش خودکار عکس‌ها یا صفحات اسکن‌شده درون سند PDF با حاشیه استاندارد",
                categoryName = FormatCategory.DOCUMENT.name,
                inputFormatId = "JPG",
                targetFormatId = "PDF",
                optionsJson = ConversionOptions(pdfPageSize = PdfPageSize.A4, dpi = 150).toJsonString(),
                isBuiltIn = true,
                createdAtEpochMs = now + 2
            ),
            PresetDefinition(
                id = "builtin_pdf_compress",
                nameFa = "فشرده‌سازی و کاهش حجم PDF",
                descriptionFa = "بازسازی جریان‌های PDF و کاهش رزولوشن تصاویر داخلی برای ارسال سریع‌تر",
                categoryName = FormatCategory.DOCUMENT.name,
                inputFormatId = "PDF",
                targetFormatId = "PDF",
                optionsJson = ConversionOptions(
                    pdfOperation = PdfOperation.CONVERT_OR_COMPRESS,
                    compressPdfImages = true,
                    quality = 75
                ).toJsonString(),
                isBuiltIn = true,
                createdAtEpochMs = now + 3
            ),
            PresetDefinition(
                id = "builtin_video_720p_mp4",
                nameFa = "تبدیل ویدیو به MP4 سبک (۷۲۰p)",
                descriptionFa = "مناسب اشتراک‌گذاری سریع ویدیو با کدک سخت‌افزاری H.264 و صدای AAC",
                categoryName = FormatCategory.VIDEO.name,
                inputFormatId = "MP4",
                targetFormatId = "MP4",
                optionsJson = ConversionOptions(
                    targetVideoHeightPx = 720,
                    videoBitrateKbps = 2000,
                    audioBitrateKbps = 128
                ).toJsonString(),
                isBuiltIn = true,
                createdAtEpochMs = now + 4
            ),
            PresetDefinition(
                id = "builtin_sub_srt_to_vtt",
                nameFa = "تبدیل زیرنویس SRT به WebVTT",
                descriptionFa = "آماده‌سازی زیرنویس فارسی برای پخش‌کننده‌های مدرن وب و HTML5",
                categoryName = FormatCategory.SUBTITLE.name,
                inputFormatId = "SRT",
                targetFormatId = "VTT",
                optionsJson = ConversionOptions().toJsonString(),
                isBuiltIn = true,
                createdAtEpochMs = now + 5
            ),
            PresetDefinition(
                id = "builtin_data_csv_to_xlsx",
                nameFa = "تبدیل جدول CSV به اکسل (XLSX)",
                descriptionFa = "ساخت مستقیم کارپوشه اکسل بدون نیاز به اینترنت و با پشتیبانی از UTF-8 فارسی",
                categoryName = FormatCategory.SPREADSHEET.name,
                inputFormatId = "CSV",
                targetFormatId = "XLSX",
                optionsJson = ConversionOptions().toJsonString(),
                isBuiltIn = true,
                createdAtEpochMs = now + 6
            ),
            PresetDefinition(
                id = "builtin_archive_zip",
                nameFa = "بسته‌بندی و فشرده‌سازی با فرمت ZIP",
                descriptionFa = "ایجاد فایل بایگانی سازگار با تمام سیستم‌ها از یک یا چند فایل هم‌زمان",
                categoryName = FormatCategory.ARCHIVE.name,
                inputFormatId = null,
                targetFormatId = "ZIP",
                optionsJson = ConversionOptions(compressionLevel = 6).toJsonString(),
                isBuiltIn = true,
                createdAtEpochMs = now + 7
            )
        )
        presetDao.upsertAll(defaults.map { it.toEntity() })
    }

    override suspend fun savePreset(preset: PresetDefinition) {
        require(preset.nameFa.isNotBlank()) { "نام پریست نمی‌تواند خالی باشد." }
        require(FormatRegistry.findById(preset.targetFormatId) != null) {
            "فرمت مقصد پریست (${preset.targetFormatId}) معتبر نیست."
        }
        val finalized = preset.copy(
            id = preset.id.ifBlank { "user_${UUID.randomUUID()}" },
            createdAtEpochMs = if (preset.createdAtEpochMs == 0L) System.currentTimeMillis() else preset.createdAtEpochMs
        )
        presetDao.upsert(finalized.toEntity())
    }

    override suspend fun deleteUserPreset(presetId: String) {
        presetDao.deleteUserPreset(presetId)
    }

    override suspend fun exportPresetsJson(): String {
        val current = presetDao.observeAll().first().map { it.toDomain() }
        return json.encodeToString(PresetsExportBundle(presets = current))
    }

    override suspend fun importPresetsJson(rawJson: String): Result<Int> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "فایل JSON خالی است." }
        val importedList: List<PresetDefinition> = if (trimmed.startsWith("[")) {
            json.decodeFromString<List<PresetDefinition>>(trimmed)
        } else {
            json.decodeFromString<PresetsExportBundle>(trimmed).presets
        }
        require(importedList.isNotEmpty()) { "هیچ پریستی در فایل انتخاب‌شده یافت نشد." }

        val validEntities = importedList.mapIndexed { idx, item ->
            require(item.nameFa.isNotBlank()) { "پریست شماره ${idx + 1} دارای نام معتبر نیست." }
            require(FormatRegistry.findById(item.targetFormatId) != null) {
                "فرمت مقصد '${item.targetFormatId}' در فایلی پشتیبانی نمی‌شود."
            }
            // Validate options JSON safely
            val normalizedOptions = ConversionOptions.fromJsonString(item.optionsJson).toJsonString()
            PresetDefinition(
                id = if (item.id.startsWith("user_")) item.id else "user_${UUID.randomUUID()}",
                nameFa = item.nameFa.trim(),
                descriptionFa = item.descriptionFa.trim(),
                categoryName = item.categoryName,
                inputFormatId = item.inputFormatId?.takeIf { FormatRegistry.findById(it) != null },
                targetFormatId = item.targetFormatId.uppercase(),
                optionsJson = normalizedOptions,
                isBuiltIn = false,
                createdAtEpochMs = System.currentTimeMillis() + idx
            ).toEntity()
        }
        presetDao.upsertAll(validEntities)
        validEntities.size
    }
}

class RoomHistoryRepository(
    private val historyDao: HistoryDao
) : HistoryRepository {

    override val history: Flow<List<ConversionHistoryEntry>> = historyDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    override suspend fun record(entry: ConversionHistoryEntry) {
        historyDao.insert(entry.toEntity())
    }

    override suspend fun deleteEntry(id: String) {
        historyDao.deleteById(id)
    }

    override suspend fun clearAll() {
        historyDao.clearAll()
    }
}

class RoomRecentFilesRepository(
    private val recentFileDao: RecentFileDao
) : RecentFilesRepository {

    override val recentFiles: Flow<List<RecentFileEntry>> = recentFileDao.observeRecent().map { list ->
        list.map {
            RecentFileEntry(
                uriString = it.uriString,
                displayName = it.displayName,
                formatId = it.formatId,
                sizeBytes = it.sizeBytes,
                lastUsedEpochMs = it.lastUsedEpochMs
            )
        }
    }

    override suspend fun recordRecent(entry: RecentFileEntry) {
        recentFileDao.upsert(
            RecentFileEntity(
                uriString = entry.uriString,
                displayName = entry.displayName,
                formatId = entry.formatId,
                sizeBytes = entry.sizeBytes,
                lastUsedEpochMs = entry.lastUsedEpochMs
            )
        )
    }

    override suspend fun clearRecent() {
        recentFileDao.clearAll()
    }
}

private val uriListJson = Json { ignoreUnknownKeys = true }

private fun ConversionJobEntity.toDomain(): ConversionJob {
    val uris = runCatching { uriListJson.decodeFromString<List<String>>(inputUrisSerialized) }
        .getOrElse { inputUrisSerialized.lines().filter { it.isNotBlank() } }
    val status = JobStatus.entries.firstOrNull { it.name == statusName } ?: JobStatus.PENDING
    return ConversionJob(
        id = id,
        batchId = batchId,
        inputUris = uris,
        inputName = inputName,
        inputFormatId = inputFormatId,
        targetFormatId = targetFormatId,
        inputSizeBytes = inputSizeBytes,
        outputUri = outputUri,
        outputFilePath = outputFilePath,
        outputName = outputName,
        outputMimeType = outputMimeType,
        outputSizeBytes = outputSizeBytes,
        status = status,
        progressPercent = progressPercent,
        stageFa = stageFa,
        errorMessageFa = errorMessageFa,
        engineId = engineId,
        optionsJson = optionsJson,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs
    )
}

private fun ConversionJob.toEntity(): ConversionJobEntity = ConversionJobEntity(
    id = id,
    batchId = batchId,
    inputUrisSerialized = uriListJson.encodeToString(inputUris),
    inputName = inputName,
    inputFormatId = inputFormatId,
    targetFormatId = targetFormatId,
    inputSizeBytes = inputSizeBytes,
    outputUri = outputUri,
    outputFilePath = outputFilePath,
    outputName = outputName,
    outputMimeType = outputMimeType,
    outputSizeBytes = outputSizeBytes,
    statusName = status.name,
    progressPercent = progressPercent,
    stageFa = stageFa,
    errorMessageFa = errorMessageFa,
    engineId = engineId,
    optionsJson = optionsJson,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs
)

private fun PresetEntity.toDomain(): PresetDefinition = PresetDefinition(
    id = id,
    nameFa = nameFa,
    descriptionFa = descriptionFa,
    categoryName = categoryName,
    inputFormatId = inputFormatId,
    targetFormatId = targetFormatId,
    optionsJson = optionsJson,
    isBuiltIn = isBuiltIn,
    createdAtEpochMs = createdAtEpochMs
)

private fun PresetDefinition.toEntity(): PresetEntity = PresetEntity(
    id = id,
    nameFa = nameFa,
    descriptionFa = descriptionFa,
    categoryName = categoryName,
    inputFormatId = inputFormatId,
    targetFormatId = targetFormatId,
    optionsJson = optionsJson,
    isBuiltIn = isBuiltIn,
    createdAtEpochMs = createdAtEpochMs
)

private fun HistoryEntity.toDomain(): ConversionHistoryEntry = ConversionHistoryEntry(
    id = id,
    jobId = jobId,
    inputName = inputName,
    inputFormatId = inputFormatId,
    outputName = outputName,
    targetFormatId = targetFormatId,
    outputUri = outputUri,
    outputFilePath = outputFilePath,
    outputMimeType = outputMimeType,
    inputSizeBytes = inputSizeBytes,
    outputSizeBytes = outputSizeBytes,
    status = JobStatus.entries.firstOrNull { it.name == statusName } ?: JobStatus.FAILED,
    errorMessageFa = errorMessageFa,
    engineId = engineId,
    createdAtEpochMs = createdAtEpochMs
)

private fun ConversionHistoryEntry.toEntity(): HistoryEntity = HistoryEntity(
    id = id,
    jobId = jobId,
    inputName = inputName,
    inputFormatId = inputFormatId,
    outputName = outputName,
    targetFormatId = targetFormatId,
    outputUri = outputUri,
    outputFilePath = outputFilePath,
    outputMimeType = outputMimeType,
    inputSizeBytes = inputSizeBytes,
    outputSizeBytes = outputSizeBytes,
    statusName = status.name,
    errorMessageFa = errorMessageFa,
    engineId = engineId,
    createdAtEpochMs = createdAtEpochMs
)
