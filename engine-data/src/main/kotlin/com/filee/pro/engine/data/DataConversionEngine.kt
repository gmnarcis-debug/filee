package com.filee.pro.engine.data

import com.filee.pro.core.engineapi.ConversionEngine
import com.filee.pro.core.engineapi.ConversionOptions
import com.filee.pro.core.engineapi.ConversionOutputArtifact
import com.filee.pro.core.engineapi.ConversionProgress
import com.filee.pro.core.engineapi.ConversionRequest
import com.filee.pro.core.engineapi.ConversionResult
import com.filee.pro.core.engineapi.EngineDescriptor
import com.filee.pro.core.engineapi.EngineRuntimeStatus
import com.filee.pro.core.formats.EngineIds
import com.filee.pro.core.formats.FormatCategory
import com.filee.pro.core.formats.FormatDescriptor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.StandardCharsets

class DataConversionEngine : ConversionEngine {

    private val structuredFormats = setOf(
        "JSON", "CSV", "TSV", "XML", "YAML", "NDJSON", "PROPERTIES", "INI", "TOML"
    )
    private val geoFormats = setOf("GEOJSON", "GPX", "KML", "WKT", "CSV")

    override val descriptor: EngineDescriptor = EngineDescriptor(
        id = EngineIds.DATA,
        nameFa = "موتور داده‌های ساختاریافته و مکانی",
        descriptionFa = "تبدیل دقیق بین JSON، YAML، XML، CSV، TSV، NDJSON، TOML، INI، GeoJSON، GPX، KML و WKT",
        categories = listOf(FormatCategory.DATA, FormatCategory.GEOSPATIAL, FormatCategory.CODE_CONFIG),
        libraryName = "Kotlinx Serialization + SnakeYAML (SafeConstructor)",
        libraryVersion = "1.7.3 + 2.4",
        licenseSpdx = "Apache-2.0",
        status = EngineRuntimeStatus.READY,
        supportedInputFormats = (structuredFormats + geoFormats).toList(),
        supportedOutputFormats = (structuredFormats + geoFormats).toList()
    )

    override fun supports(
        input: FormatDescriptor,
        target: FormatDescriptor,
        options: ConversionOptions
    ): Boolean {
        val isStructured = input.id in structuredFormats && target.id in structuredFormats
        val isGeo = input.id in geoFormats && target.id in geoFormats &&
            !(input.id == "CSV" && target.id == "CSV")
        return isStructured || isGeo
    }

    override suspend fun convert(
        request: ConversionRequest,
        onProgress: suspend (ConversionProgress) -> Unit
    ): ConversionResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        try {
            val input = request.inputs.firstOrNull()
                ?: return@withContext ConversionResult.Failure("NO_INPUT", "فایل داده انتخاب نشده است.")
            val target = request.targetFormat

            onProgress(ConversionProgress(30, "در حال تحلیل داده‌های ${input.format.id}..."))
            val raw = input.file.readText(StandardCharsets.UTF_8)
            val isGeoConversion = (input.format.id in setOf("GEOJSON", "GPX", "KML", "WKT") ||
                target.id in setOf("GEOJSON", "GPX", "KML", "WKT"))

            val delimiter = request.options.csvDelimiter.firstOrNull() ?: ','
            val converted = if (isGeoConversion) {
                GeospatialConverter.convert(raw, input.format.id, target.id)
            } else {
                StructuredDataConverter.convert(
                    rawText = raw,
                    sourceFormatId = input.format.id,
                    targetFormatId = target.id,
                    pretty = request.options.prettyJson,
                    csvDelimiter = delimiter
                )
            }

            onProgress(ConversionProgress(80, "در حال ذخیره خروجی ${target.id}..."))
            val outFile = File(request.outputDir, "${request.outputBaseName}.${target.extension}")
            outFile.writeText(converted, StandardCharsets.UTF_8)
            onProgress(ConversionProgress(100, "تبدیل داده تکمیل شد"))

            ConversionResult.Success(
                artifacts = listOf(
                    ConversionOutputArtifact(
                        file = outFile,
                        displayName = outFile.name,
                        format = target,
                        sizeBytes = outFile.length(),
                        mimeType = target.primaryMimeType
                    )
                ),
                engineId = descriptor.id,
                durationMs = System.currentTimeMillis() - startMs,
                summaryFa = "داده با موفقیت از ${input.format.id} به ${target.id} تبدیل شد."
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            ConversionResult.Failure(
                errorCode = "DATA_CONVERSION_ERROR",
                messageFa = t.message ?: "ساختار فایل ورودی برای تبدیل به ${request.targetFormat.id} معتبر نیست.",
                cause = t
            )
        }
    }
}
