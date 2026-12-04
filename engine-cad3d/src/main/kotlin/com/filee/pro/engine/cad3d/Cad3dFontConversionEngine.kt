package com.filee.pro.engine.cad3d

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

class Cad3dFontConversionEngine : ConversionEngine {

    private val meshFormats = setOf("OBJ", "STL", "PLY", "OFF")
    private val fontInputFormats = setOf("TTF", "OTF", "WOFF")
    private val fontOutputFormats = setOf("TTF", "OTF", "WOFF", "JSON", "TXT", "PNG")
    private val dxfOutputs = setOf("SVG", "PNG", "JPG", "WEBP", "PDF", "OBJ", "GEOJSON")

    override val descriptor: EngineDescriptor = EngineDescriptor(
        id = EngineIds.CAD3D,
        nameFa = "موتور CAD، مدل سه‌بعدی و فونت",
        descriptionFa = "تبدیل نقشه‌های DXF متنی، تبدیل مش‌های سه‌بعدی (OBJ/STL/PLY/OFF) و تبدیل فونت TTF/OTF/WOFF1",
        categories = listOf(FormatCategory.CAD, FormatCategory.MODEL_3D, FormatCategory.FONT),
        libraryName = "Filee CAD3D & SFNT/WOFF Engine (Kotlin)",
        libraryVersion = "1.0.0",
        licenseSpdx = "Apache-2.0",
        status = EngineRuntimeStatus.READY,
        supportedInputFormats = (meshFormats + fontInputFormats + "DXF").toList(),
        supportedOutputFormats = (meshFormats + fontOutputFormats + dxfOutputs).distinct(),
        limitationsFa = "فرمت اختصاصی DWG و فشرده‌سازی Brotli در WOFF2 نیازمند ابزارهای دسکتاپ هستند."
    )

    override fun supports(
        input: FormatDescriptor,
        target: FormatDescriptor,
        options: ConversionOptions
    ): Boolean {
        return when {
            input.id == "DXF" -> target.id in dxfOutputs
            input.id in meshFormats -> target.id in meshFormats
            input.id in fontInputFormats -> target.id in fontOutputFormats
            else -> false
        }
    }

    override suspend fun convert(
        request: ConversionRequest,
        onProgress: suspend (ConversionProgress) -> Unit
    ): ConversionResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        try {
            val input = request.inputs.firstOrNull()
                ?: return@withContext ConversionResult.Failure("NO_INPUT", "فایل ورودی CAD/3D/فونت انتخاب نشده است.")
            val target = request.targetFormat
            val outFile = File(request.outputDir, "${request.outputBaseName}.${target.extension}")

            onProgress(ConversionProgress(25, "در حال پردازش ${input.format.id}..."))

            val summary = when {
                input.format.id == "DXF" && target.id in dxfOutputs -> {
                    val entities = DxfCadConverter.parseAsciiDxf(input.file.readText(StandardCharsets.UTF_8))
                    if (entities.isEmpty()) {
                        return@withContext ConversionResult.Failure(
                            "EMPTY_DXF",
                            "هیچ عنصر هندسی معتبری در بخش ENTITIES فایل DXF یافت نشد."
                        )
                    }
                    onProgress(ConversionProgress(70, "در حال خروجی گرفتن به ${target.id}..."))
                    when (target.id) {
                        "SVG" -> outFile.writeText(DxfCadConverter.toSvg(entities), StandardCharsets.UTF_8)
                        "PNG", "JPG", "WEBP" -> DxfCadConverter.writeBitmap(entities, target.id, request.options.quality, outFile)
                        "PDF" -> DxfCadConverter.writePdf(entities, request.options.pdfPageSize, outFile)
                        "OBJ" -> outFile.writeText(DxfCadConverter.toObjWireframe(entities), StandardCharsets.UTF_8)
                        "GEOJSON" -> outFile.writeText(DxfCadConverter.toGeoJson(entities), StandardCharsets.UTF_8)
                        else -> error("Unsupported DXF target ${target.id}")
                    }
                    "نقشه DXF با ${entities.size} عنصر هندسی به ${target.id} تبدیل شد."
                }

                input.format.id in meshFormats && target.id in meshFormats -> {
                    val mesh = Mesh3dConverter.parse(input.format.id, input.file)
                    onProgress(ConversionProgress(70, "در حال بازنویسی مش سه‌بعدی به ${target.id}..."))
                    Mesh3dConverter.write(target.id, mesh, outFile)
                    "مدل سه‌بعدی (${mesh.vertices.size} رأس و ${mesh.faces.size} وجه) به ${target.id} تبدیل شد."
                }

                input.format.id in fontInputFormats && target.id in fontOutputFormats -> {
                    val bytes = input.file.readBytes()
                    onProgress(ConversionProgress(70, "در حال پردازش جداول فونت به ${target.id}..."))
                    when (target.id) {
                        "WOFF" -> {
                            val sfnt = FontConverter.normalizeSfntBytes(bytes)
                            outFile.writeBytes(FontConverter.sfntToWoff(sfnt))
                        }
                        "TTF", "OTF" -> {
                            outFile.writeBytes(FontConverter.normalizeSfntBytes(bytes))
                        }
                        "JSON" -> {
                            val meta = FontConverter.inspectFont(bytes)
                            outFile.writeText(FontConverter.toJson(meta), StandardCharsets.UTF_8)
                        }
                        "TXT" -> {
                            val meta = FontConverter.inspectFont(bytes)
                            outFile.writeText(FontConverter.toTextReport(meta), StandardCharsets.UTF_8)
                        }
                        "PNG" -> FontConverter.renderSpecimenPng(input.file, bytes, outFile)
                        else -> error("Unsupported font target ${target.id}")
                    }
                    "فونت ${input.format.id} با موفقیت به ${target.id} تبدیل شد."
                }

                else -> return@withContext ConversionResult.Failure(
                    "UNSUPPORTED_CAD3D_ROUTE",
                    "تبدیل ${input.format.id} به ${target.id} پشتیبانی نمی‌شود."
                )
            }

            onProgress(ConversionProgress(100, "تکمیل شد"))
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
                summaryFa = summary
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            ConversionResult.Failure(
                errorCode = "CAD3D_CONVERSION_ERROR",
                messageFa = t.message ?: "خطا در پردازش فایل CAD/3D یا فونت.",
                cause = t
            )
        }
    }
}
