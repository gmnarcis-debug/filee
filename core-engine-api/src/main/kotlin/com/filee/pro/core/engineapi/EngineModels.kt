package com.filee.pro.core.engineapi

import com.filee.pro.core.formats.FormatCategory
import com.filee.pro.core.formats.FormatDescriptor
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

enum class EngineRuntimeStatus(val labelFa: String) {
    READY("آماده و فعال"),
    HARDWARE_DEPENDENT("وابسته به سخت‌افزار دستگاه"),
    LIMITED("پشتیبانی محدود"),
    UNAVAILABLE("غیرفعال")
}

data class EngineDescriptor(
    val id: String,
    val nameFa: String,
    val descriptionFa: String,
    val categories: List<FormatCategory>,
    val libraryName: String,
    val libraryVersion: String,
    val licenseSpdx: String,
    val status: EngineRuntimeStatus,
    val supportedInputFormats: List<String>,
    val supportedOutputFormats: List<String>,
    val limitationsFa: String = ""
)

@Serializable
enum class PdfPageSize(val labelFa: String, val widthPoints: Int, val heightPoints: Int) {
    AUTO("مطابق اندازه ورودی", 0, 0),
    A4("A4 استاندارد", 595, 842),
    LETTER("Letter استاندارد", 612, 792)
}

@Serializable
enum class PdfOperation(val labelFa: String) {
    AUTO("تبدیل خودکار"),
    CONVERT_OR_COMPRESS("فشرده‌سازی و بهینه‌سازی PDF"),
    MERGE("ادغام فایل‌های PDF یا تصاویر"),
    SPLIT_PAGES("تفکیک صفحات انتخابی"),
    ROTATE_90("چرخش ۹۰ درجه صفحات")
}

@Serializable
enum class ArchiveOperation(val labelFa: String) {
    AUTO("تبدیل یا بسته‌بندی خودکار"),
    CREATE_ARCHIVE("ایجاد بایگانی جدید"),
    EXTRACT_ARCHIVE("استخراج فایل‌های داخل بایگانی"),
    CONVERT_ARCHIVE("تبدیل فرمت بایگانی")
}

@Serializable
data class ConversionOptions(
    // Image options
    val quality: Int = 90,
    val maxWidthPx: Int? = null,
    val maxHeightPx: Int? = null,
    val maintainAspectRatio: Boolean = true,
    val rotationDegrees: Float = 0f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val grayscale: Boolean = false,
    val removeBackground: Boolean = false,
    val backgroundColorTolerance: Int = 38,
    val cropLeftRatio: Float = 0f,
    val cropTopRatio: Float = 0f,
    val cropRightRatio: Float = 1f,
    val cropBottomRatio: Float = 1f,
    val dpi: Int = 150,
    val stripExifMetadata: Boolean = false,

    // PDF options
    val pdfOperation: PdfOperation = PdfOperation.AUTO,
    val pageRangeSpec: String = "",
    val pdfPageSize: PdfPageSize = PdfPageSize.A4,
    val pdfRenderDpi: Int = 150,
    val compressPdfImages: Boolean = true,

    // Media options
    val audioBitrateKbps: Int = 192,
    val videoBitrateKbps: Int = 2500,
    val targetVideoHeightPx: Int? = null,
    val preserveAudio: Boolean = true,
    val frameTimestampMs: Long = 1000L,

    // Archive options
    val archiveOperation: ArchiveOperation = ArchiveOperation.AUTO,
    val compressionLevel: Int = 6,

    // Document / Data options
    val csvDelimiter: String = ",",
    val prettyJson: Boolean = true
) {
    fun toJsonString(): String = optionsJson.encodeToString(this)

    companion object {
        private val optionsJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        fun fromJsonString(raw: String?): ConversionOptions {
            if (raw.isNullOrBlank()) return ConversionOptions()
            return runCatching { optionsJson.decodeFromString<ConversionOptions>(raw) }
                .getOrElse { ConversionOptions() }
        }
    }
}

data class ConversionInputFile(
    val file: File,
    val displayName: String,
    val format: FormatDescriptor,
    val sizeBytes: Long
)

data class ConversionRequest(
    val jobId: String,
    val inputs: List<ConversionInputFile>,
    val targetFormat: FormatDescriptor,
    val outputDir: File,
    val outputBaseName: String,
    val options: ConversionOptions = ConversionOptions()
)

data class ConversionProgress(
    val percent: Int,
    val stageFa: String,
    val bytesProcessed: Long = 0L
)

data class ConversionOutputArtifact(
    val file: File,
    val displayName: String,
    val format: FormatDescriptor,
    val sizeBytes: Long,
    val mimeType: String
)

sealed interface ConversionResult {
    data class Success(
        val artifacts: List<ConversionOutputArtifact>,
        val engineId: String,
        val durationMs: Long,
        val summaryFa: String
    ) : ConversionResult

    data class Failure(
        val errorCode: String,
        val messageFa: String,
        val cause: Throwable? = null
    ) : ConversionResult
}

interface ConversionEngine {
    val descriptor: EngineDescriptor

    fun supports(
        input: FormatDescriptor,
        target: FormatDescriptor,
        options: ConversionOptions = ConversionOptions()
    ): Boolean

    suspend fun convert(
        request: ConversionRequest,
        onProgress: suspend (ConversionProgress) -> Unit = {}
    ): ConversionResult
}
