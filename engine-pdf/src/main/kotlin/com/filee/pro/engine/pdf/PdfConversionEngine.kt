package com.filee.pro.engine.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.filee.pro.core.engineapi.ConversionEngine
import com.filee.pro.core.engineapi.ConversionOptions
import com.filee.pro.core.engineapi.ConversionOutputArtifact
import com.filee.pro.core.engineapi.ConversionProgress
import com.filee.pro.core.engineapi.ConversionRequest
import com.filee.pro.core.engineapi.ConversionResult
import com.filee.pro.core.engineapi.EngineDescriptor
import com.filee.pro.core.engineapi.EngineRuntimeStatus
import com.filee.pro.core.engineapi.PdfOperation
import com.filee.pro.core.formats.EngineIds
import com.filee.pro.core.formats.FormatCategory
import com.filee.pro.core.formats.FormatDescriptor
import com.filee.pro.core.formats.FormatRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class PdfConversionEngine(
    private val context: Context
) : ConversionEngine {

    private val supportedInputs = setOf("PDF", "JPG", "PNG", "WEBP", "BMP", "GIF", "TXT", "MD", "HTML")
    private val supportedOutputs = setOf("PDF", "PNG", "JPG", "WEBP", "TXT", "MD", "HTML")

    override val descriptor: EngineDescriptor = EngineDescriptor(
        id = EngineIds.PDF,
        nameFa = "موتور تخصصی PDF",
        descriptionFa = "تبدیل PDF به تصویر و متن، ساخت PDF از عکس/متن، ادغام، تفکیک صفحات، چرخش و فشرده‌سازی",
        categories = listOf(FormatCategory.DOCUMENT, FormatCategory.IMAGE),
        libraryName = "PDFBox-Android + Android PdfRenderer",
        libraryVersion = "2.0.27.0",
        licenseSpdx = "Apache-2.0",
        status = EngineRuntimeStatus.READY,
        supportedInputFormats = supportedInputs.toList(),
        supportedOutputFormats = supportedOutputs.toList(),
        limitationsFa = "تبدیل مستقیم PDF اسکن‌شده به فایل Word قابل ویرایش بدون OCR دسکتاپ انجام نمی‌شود."
    )

    override fun supports(
        input: FormatDescriptor,
        target: FormatDescriptor,
        options: ConversionOptions
    ): Boolean {
        if (input.id !in supportedInputs || target.id !in supportedOutputs) return false
        if (input.id == "PDF") return target.id in supportedOutputs
        return target.id == "PDF"
    }

    override suspend fun convert(
        request: ConversionRequest,
        onProgress: suspend (ConversionProgress) -> Unit
    ): ConversionResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        ensurePdfBoxInitialized()

        try {
            if (request.inputs.isEmpty()) {
                return@withContext ConversionResult.Failure("NO_INPUT", "فایل ورودی برای موتور PDF ارسال نشد.")
            }

            val firstFormat = request.inputs.first().format
            val target = request.targetFormat

            return@withContext when {
                firstFormat.id == "PDF" && target.id in setOf("PNG", "JPG", "WEBP") ->
                    renderPdfToImages(request, onProgress, startMs)

                firstFormat.id == "PDF" && target.id in setOf("TXT", "MD", "HTML") ->
                    extractTextFromPdf(request, onProgress, startMs)

                firstFormat.id == "PDF" && target.id == "PDF" ->
                    processPdfToPdf(request, onProgress, startMs)

                firstFormat.id in setOf("JPG", "PNG", "WEBP", "BMP", "GIF") && target.id == "PDF" ->
                    imagesToPdfBox(request, onProgress, startMs)

                firstFormat.id in setOf("TXT", "MD", "HTML") && target.id == "PDF" ->
                    textMarkupToPdf(request, onProgress, startMs)

                else -> ConversionResult.Failure(
                    "UNSUPPORTED_ROUTE",
                    "مسیر تبدیل ${firstFormat.id} به ${target.id} توسط موتور PDF پشتیبانی نمی‌شود."
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (ipe: InvalidPasswordException) {
            ConversionResult.Failure(
                errorCode = "PDF_PASSWORD_PROTECTED",
                messageFa = "فایل PDF دارای رمز عبور است؛ بازگشایی آفلاین آن پشتیبانی نمی‌شود.",
                cause = ipe
            )
        } catch (t: Throwable) {
            ConversionResult.Failure(
                errorCode = "PDF_ENGINE_ERROR",
                messageFa = t.message ?: "خطا در پردازش سند PDF رخ داد.",
                cause = t
            )
        }
    }

    private suspend fun imagesToPdfBox(
        request: ConversionRequest,
        onProgress: suspend (ConversionProgress) -> Unit,
        startMs: Long
    ): ConversionResult {
        PDDocument().use { document ->
            val total = request.inputs.size
            request.inputs.forEachIndexed { index, input ->
                currentCoroutineContext().ensureActive()
                onProgress(
                    ConversionProgress(
                        percent = ((index * 85) / total).coerceIn(5, 90),
                        stageFa = "در حال افزودن تصویر ${index + 1} از $total به PDF..."
                    )
                )
                val bitmap = BitmapFactory.decodeFile(input.file.absolutePath)
                    ?: return ConversionResult.Failure(
                        "IMAGE_DECODE_ERROR",
                        "تصویر ${input.displayName} قابل رمزگشایی نیست."
                    )

                val pageRect = when {
                    request.options.pdfPageSize.widthPoints > 0 -> PDRectangle(
                        request.options.pdfPageSize.widthPoints.toFloat(),
                        request.options.pdfPageSize.heightPoints.toFloat()
                    )
                    else -> PDRectangle(
                        bitmap.width.toFloat().coerceIn(72f, 2400f),
                        bitmap.height.toFloat().coerceIn(72f, 2400f)
                    )
                }
                val page = PDPage(pageRect)
                document.addPage(page)

                val qualityNorm = (request.options.quality.coerceIn(20, 100)) / 100f
                val pdImage = if (bitmap.hasAlpha()) {
                    LosslessFactory.createFromImage(document, bitmap)
                } else {
                    JPEGFactory.createFromImage(document, bitmap, qualityNorm)
                }

                val margin = if (request.options.pdfPageSize.widthPoints > 0) 24f else 0f
                val availW = (pageRect.width - 2f * margin).coerceAtLeast(1f)
                val availH = (pageRect.height - 2f * margin).coerceAtLeast(1f)
                val scale = min(availW / bitmap.width, availH / bitmap.height)
                val drawW = bitmap.width * scale
                val drawH = bitmap.height * scale
                val x = (pageRect.width - drawW) / 2f
                val y = (pageRect.height - drawH) / 2f

                PDPageContentStream(document, page).use { cs ->
                    cs.drawImage(pdImage, x, y, drawW, drawH)
                }
                bitmap.recycle()
            }

            onProgress(ConversionProgress(95, "در حال ذخیره سند PDF..."))
            val outFile = File(request.outputDir, "${request.outputBaseName}.pdf")
            document.save(outFile)
            onProgress(ConversionProgress(100, "تکمیل شد"))
            return ConversionResult.Success(
                artifacts = listOf(
                    ConversionOutputArtifact(
                        file = outFile,
                        displayName = outFile.name,
                        format = request.targetFormat,
                        sizeBytes = outFile.length(),
                        mimeType = request.targetFormat.primaryMimeType
                    )
                ),
                engineId = descriptor.id,
                durationMs = System.currentTimeMillis() - startMs,
                summaryFa = "سند PDF با ${request.inputs.size} صفحه ساخته شد."
            )
        }
    }

    private suspend fun renderPdfToImages(
        request: ConversionRequest,
        onProgress: suspend (ConversionProgress) -> Unit,
        startMs: Long
    ): ConversionResult {
        val pdfFile = request.inputs.first().file
        val target = request.targetFormat
        val artifacts = mutableListOf<ConversionOutputArtifact>()

        val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
        pfd.use { descriptorFd ->
            val renderer = try {
                PdfRenderer(descriptorFd)
            } catch (err: Throwable) {
                return ConversionResult.Failure(
                    "PDF_RENDERER_UNAVAILABLE",
                    "رندر صفحه‌های PDF در این محیط اجرا در دسترس نیست: ${err.message ?: err.javaClass.simpleName}",
                    err
                )
            }
            renderer.use { pdfRenderer ->
                val pageCount = pdfRenderer.pageCount
                if (pageCount <= 0) {
                    return ConversionResult.Failure("EMPTY_PDF", "فایل PDF هیچ صفحه‌ای ندارد.")
                }
                val selectedPages = parsePageRange(request.options.pageRangeSpec, pageCount)
                val dpiScale = (request.options.pdfRenderDpi.coerceIn(72, 300) / 72f)
                val quality = request.options.quality.coerceIn(20, 100)

                selectedPages.forEachIndexed { idx, oneBasedPage ->
                    currentCoroutineContext().ensureActive()
                    onProgress(
                        ConversionProgress(
                            percent = ((idx * 90) / selectedPages.size).coerceIn(5, 95),
                            stageFa = "در حال رندر صفحه $oneBasedPage از $pageCount..."
                        )
                    )
                    pdfRenderer.openPage(oneBasedPage - 1).use { page ->
                        val w = (page.width * dpiScale).roundToInt().coerceIn(64, 3200)
                        val h = (page.height * dpiScale).roundToInt().coerceIn(64, 3200)
                        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                        val outFile = File(
                            request.outputDir,
                            "${request.outputBaseName}_p$oneBasedPage.${target.extension}"
                        )
                        outFile.outputStream().use { out ->
                            val compressFormat = when (target.id) {
                                "JPG" -> Bitmap.CompressFormat.JPEG
                                "WEBP" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    Bitmap.CompressFormat.WEBP_LOSSY
                                } else {
                                    @Suppress("DEPRECATION")
                                    Bitmap.CompressFormat.WEBP
                                }
                                else -> Bitmap.CompressFormat.PNG
                            }
                            bitmap.compress(compressFormat, quality, out)
                        }
                        bitmap.recycle()
                        artifacts.add(
                            ConversionOutputArtifact(
                                file = outFile,
                                displayName = outFile.name,
                                format = target,
                                sizeBytes = outFile.length(),
                                mimeType = target.primaryMimeType
                            )
                        )
                    }
                }
            }
        }

        onProgress(ConversionProgress(100, "تبدیل صفحات PDF کامل شد"))
        return ConversionResult.Success(
            artifacts = artifacts,
            engineId = descriptor.id,
            durationMs = System.currentTimeMillis() - startMs,
            summaryFa = "${artifacts.size} صفحه PDF به ${target.id} تبدیل شد."
        )
    }

    private suspend fun extractTextFromPdf(
        request: ConversionRequest,
        onProgress: suspend (ConversionProgress) -> Unit,
        startMs: Long
    ): ConversionResult {
        val pdfFile = request.inputs.first().file
        val target = request.targetFormat
        onProgress(ConversionProgress(20, "در حال استخراج متن از صفحات PDF..."))

        PDDocument.load(pdfFile).use { document ->
            val pageCount = document.numberOfPages
            if (pageCount <= 0) {
                return ConversionResult.Failure("EMPTY_PDF", "این PDF صفحه‌ای برای استخراج ندارد.")
            }
            val selectedPages = parsePageRange(request.options.pageRangeSpec, pageCount)
            val stripper = PDFTextStripper()
            val pageTexts = mutableListOf<Pair<Int, String>>()

            selectedPages.forEachIndexed { idx, oneBased ->
                currentCoroutineContext().ensureActive()
                onProgress(
                    ConversionProgress(
                        percent = (25 + (idx * 65) / selectedPages.size).coerceIn(25, 90),
                        stageFa = "استخراج متن صفحه $oneBased از $pageCount..."
                    )
                )
                stripper.startPage = oneBased
                stripper.endPage = oneBased
                val text = stripper.getText(document).trim()
                pageTexts.add(oneBased to text)
            }

            val outputContent = when (target.id) {
                "TXT" -> pageTexts.joinToString("\n\n--- صفحه بعدی ---\n\n") { (p, txt) ->
                    "صفحه $p:\n$txt"
                }

                "MD" -> buildString {
                    append("# محتوای استخراج‌شده از ").append(request.inputs.first().displayName).append("\n\n")
                    pageTexts.forEach { (p, txt) ->
                        append("## صفحه ").append(p).append("\n\n")
                        append(txt.ifBlank { "_(متن قابل استخراج در این صفحه یافت نشد)_" }).append("\n\n")
                    }
                }

                "HTML" -> buildString {
                    append("<!DOCTYPE html><html lang=\"fa\" dir=\"auto\"><head><meta charset=\"UTF-8\">")
                    append("<title>${escapeHtml(request.inputs.first().displayName)}</title>")
                    append("<style>body{font-family:sans-serif;max-width:860px;margin:2rem auto;line-height:1.7;padding:0 1rem;}section{border-bottom:1px solid #ddd;padding:1rem 0;}</style>")
                    append("</head><body><h1>${escapeHtml(request.inputs.first().displayName)}</h1>")
                    pageTexts.forEach { (p, txt) ->
                        append("<section><h2>صفحه $p</h2><pre style=\"white-space:pre-wrap;font-family:inherit;\">${escapeHtml(txt)}</pre></section>")
                    }
                    append("</body></html>")
                }

                else -> ""
            }

            val outFile = File(request.outputDir, "${request.outputBaseName}.${target.extension}")
            outFile.writeText(outputContent, StandardCharsets.UTF_8)
            onProgress(ConversionProgress(100, "استخراج متن کامل شد"))
            return ConversionResult.Success(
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
                summaryFa = "متن ${pageTexts.size} صفحه با فرمت ${target.id} استخراج شد."
            )
        }
    }

    private suspend fun processPdfToPdf(
        request: ConversionRequest,
        onProgress: suspend (ConversionProgress) -> Unit,
        startMs: Long
    ): ConversionResult {
        val op = when {
            request.inputs.size > 1 || request.options.pdfOperation == PdfOperation.MERGE -> PdfOperation.MERGE
            request.options.pdfOperation != PdfOperation.AUTO -> request.options.pdfOperation
            request.options.pageRangeSpec.isNotBlank() -> PdfOperation.SPLIT_PAGES
            else -> PdfOperation.CONVERT_OR_COMPRESS
        }

        val outFile = File(request.outputDir, "${request.outputBaseName}.pdf")

        when (op) {
            PdfOperation.MERGE -> {
                onProgress(ConversionProgress(30, "در حال ادغام ${request.inputs.size} فایل PDF..."))
                val merger = PDFMergerUtility()
                merger.destinationFileName = outFile.absolutePath
                request.inputs.forEach { input ->
                    merger.addSource(input.file)
                }
                merger.mergeDocuments(null)
            }

            PdfOperation.SPLIT_PAGES -> {
                onProgress(ConversionProgress(30, "در حال استخراج صفحات انتخابی PDF..."))
                PDDocument.load(request.inputs.first().file).use { src ->
                    val pages = parsePageRange(request.options.pageRangeSpec, src.numberOfPages)
                    PDDocument().use { dst ->
                        pages.forEach { oneBased ->
                            dst.importPage(src.getPage(oneBased - 1))
                        }
                        dst.save(outFile)
                    }
                }
            }

            PdfOperation.ROTATE_90 -> {
                onProgress(ConversionProgress(40, "در حال چرخش صفحات PDF..."))
                PDDocument.load(request.inputs.first().file).use { doc ->
                    val pages = parsePageRange(request.options.pageRangeSpec, doc.numberOfPages)
                    pages.forEach { oneBased ->
                        val page = doc.getPage(oneBased - 1)
                        page.rotation = (page.rotation + 90) % 360
                    }
                    doc.save(outFile)
                }
            }

            else -> {
                onProgress(ConversionProgress(35, "در حال فشرده‌سازی جریان‌ها و تصاویر PDF..."))
                PDDocument.load(request.inputs.first().file).use { doc ->
                    doc.documentInformation.producer = "Filee Offline PDF Engine"
                    if (request.options.compressPdfImages) {
                        val qualityNorm = (request.options.quality.coerceIn(30, 95)) / 100f
                        for (i in 0 until doc.numberOfPages) {
                            currentCoroutineContext().ensureActive()
                            val page = doc.getPage(i)
                            val resources = page.resources ?: continue
                            for (name in resources.xObjectNames) {
                                val xObj = runCatching { resources.getXObject(name) }.getOrNull()
                                if (xObj is PDImageXObject && !xObj.isStencil) {
                                    val bmp = runCatching { xObj.image }.getOrNull() ?: continue
                                    val scaled = downscaleIfLarge(bmp, 1600)
                                    val origLen = xObj.cosObject.getLong(COSName.LENGTH, Long.MAX_VALUE)
                                    val replacement = if (scaled.hasAlpha()) {
                                        LosslessFactory.createFromImage(doc, scaled)
                                    } else {
                                        JPEGFactory.createFromImage(doc, scaled, qualityNorm)
                                    }
                                    val newLen = replacement.cosObject.getLong(COSName.LENGTH, Long.MAX_VALUE)
                                    if (scaled !== bmp || newLen < origLen) {
                                        resources.put(name, replacement)
                                    }
                                    if (scaled !== bmp) scaled.recycle()
                                    bmp.recycle()
                                }
                            }
                        }
                    }
                    doc.save(outFile)
                }
            }
        }

        onProgress(ConversionProgress(100, "عملیات PDF کامل شد"))
        val pdfFmt = FormatRegistry.findById("PDF")!!
        return ConversionResult.Success(
            artifacts = listOf(
                ConversionOutputArtifact(
                    file = outFile,
                    displayName = outFile.name,
                    format = pdfFmt,
                    sizeBytes = outFile.length(),
                    mimeType = pdfFmt.primaryMimeType
                )
            ),
            engineId = descriptor.id,
            durationMs = System.currentTimeMillis() - startMs,
            summaryFa = "عملیات '${op.labelFa}' با موفقیت انجام شد."
        )
    }

    private suspend fun textMarkupToPdf(
        request: ConversionRequest,
        onProgress: suspend (ConversionProgress) -> Unit,
        startMs: Long
    ): ConversionResult {
        val input = request.inputs.first()
        var text = input.file.readText(StandardCharsets.UTF_8)
        if (input.format.id == "HTML") {
            text = text
                .replace(Regex("""<style[\s\S]*?</style>""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""<script[\s\S]*?</script>""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""<(br|p|div|li|h[1-6]|tr)[^>]*>""", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("""<[^>]+>"""), "")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .trim()
        } else if (input.format.id == "MD") {
            text = text.replace(Regex("""(?m)^#{1,6}\s+"""), "")
                .replace("**", "")
                .replace("__", "")
        }

        val hasNonAscii = text.any { it.code > 127 }
        val outFile = File(request.outputDir, "${request.outputBaseName}.pdf")
        onProgress(ConversionProgress(40, "در حال صفحه‌بندی و ساخت سند PDF..."))

        if (!hasNonAscii) {
            // Pure ASCII -> searchable text stream via PDFBox Type1 font (great for both Android & tests!)
            PDDocument().use { doc ->
                val pageW = if (request.options.pdfPageSize.widthPoints > 0) request.options.pdfPageSize.widthPoints.toFloat() else 595f
                val pageH = if (request.options.pdfPageSize.heightPoints > 0) request.options.pdfPageSize.heightPoints.toFloat() else 842f
                val margin = 48f
                val fontSize = 11f
                val leading = 16f
                val maxCharsPerLine = ((pageW - 2 * margin) / 6.2f).toInt().coerceAtLeast(30)

                val wrappedLines = wrapLines(text, maxCharsPerLine)
                val linesPerPage = ((pageH - 2 * margin) / leading).toInt().coerceAtLeast(10)
                val chunks = wrappedLines.chunked(linesPerPage).ifEmpty { listOf(listOf("")) }

                chunks.forEach { pageLines ->
                    val page = PDPage(PDRectangle(pageW, pageH))
                    doc.addPage(page)
                    PDPageContentStream(doc, page).use { cs ->
                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA, fontSize)
                        cs.setLeading(leading)
                        cs.newLineAtOffset(margin, pageH - margin - fontSize)
                        pageLines.forEach { line ->
                            cs.showText(line.filter { it.code in 32..126 })
                            cs.newLine()
                        }
                        cs.endText()
                    }
                }
                doc.save(outFile)
            }
        } else {
            // Unicode / Persian RTL -> StaticLayout + Canvas + PDFBox produces a valid PDF with full shaping on both Android and Robolectric
            val ptW = if (request.options.pdfPageSize.widthPoints > 0) request.options.pdfPageSize.widthPoints else 595
            val ptH = if (request.options.pdfPageSize.heightPoints > 0) request.options.pdfPageSize.heightPoints else 842
            val scale = 2
            val pxW = ptW * scale
            val pxH = ptH * scale
            val marginPx = 42 * scale
            val contentW = (pxW - marginPx * 2).coerceAtLeast(120)
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 13f * scale
            }
            val isRtl = text.any { ch ->
                ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' || ch in '\uFB50'..'\uFDFF' || ch in '\uFE70'..'\uFEFF'
            }
            val safeText = text.ifBlank { " " }
            val layout = StaticLayout.Builder
                .obtain(safeText, 0, safeText.length, paint, contentW)
                .setAlignment(if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(4f * scale, 1.15f)
                .build()

            PDDocument().use { pdfDoc ->
                val maxBodyH = pxH - marginPx * 2
                var startLine = 0
                while (startLine < layout.lineCount) {
                    currentCoroutineContext().ensureActive()
                    val pageStartTop = layout.getLineTop(startLine)
                    var endLine = startLine
                    while (endLine < layout.lineCount &&
                        (layout.getLineBottom(endLine) - pageStartTop) <= maxBodyH
                    ) {
                        endLine++
                    }
                    if (endLine == startLine) endLine++

                    val bmp = Bitmap.createBitmap(pxW, pxH, Bitmap.Config.ARGB_8888)
                    try {
                        val canvas = Canvas(bmp)
                        canvas.drawColor(Color.WHITE)
                        canvas.save()
                        canvas.translate(marginPx.toFloat(), marginPx.toFloat() - pageStartTop)
                        canvas.clipRect(0, pageStartTop, contentW, layout.getLineBottom(endLine - 1))
                        layout.draw(canvas)
                        canvas.restore()

                        val page = PDPage(PDRectangle(ptW.toFloat(), ptH.toFloat()))
                        pdfDoc.addPage(page)
                        val pdImage = JPEGFactory.createFromImage(pdfDoc, bmp, 0.90f)
                        PDPageContentStream(pdfDoc, page).use { cs ->
                            cs.drawImage(pdImage, 0f, 0f, ptW.toFloat(), ptH.toFloat())
                        }
                    } finally {
                        bmp.recycle()
                    }
                    startLine = endLine
                }
                pdfDoc.save(outFile)
            }
        }

        onProgress(ConversionProgress(100, "تبدیل به PDF تکمیل شد"))
        val pdfFmt = FormatRegistry.findById("PDF")!!
        return ConversionResult.Success(
            artifacts = listOf(
                ConversionOutputArtifact(
                    file = outFile,
                    displayName = outFile.name,
                    format = pdfFmt,
                    sizeBytes = outFile.length(),
                    mimeType = pdfFmt.primaryMimeType
                )
            ),
            engineId = descriptor.id,
            durationMs = System.currentTimeMillis() - startMs,
            summaryFa = "متن به فایل PDF تبدیل شد."
        )
    }

    private fun downscaleIfLarge(bitmap: Bitmap, maxDim: Int): Bitmap {
        if (bitmap.width <= maxDim && bitmap.height <= maxDim) return bitmap
        val scale = min(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height)
        return Bitmap.createScaledBitmap(
            bitmap,
            max(1, (bitmap.width * scale).roundToInt()),
            max(1, (bitmap.height * scale).roundToInt()),
            true
        )
    }

    private fun ensurePdfBoxInitialized() {
        if (pdfBoxInitialized.compareAndSet(false, true)) {
            PDFBoxResourceLoader.init(context.applicationContext)
        }
    }

    companion object {
        private val pdfBoxInitialized = AtomicBoolean(false)

        fun parsePageRange(spec: String, totalPages: Int): List<Int> {
            if (totalPages <= 0) return emptyList()
            val cleaned = spec.trim()
            if (cleaned.isEmpty()) return (1..totalPages).toList()

            val result = LinkedHashSet<Int>()
            cleaned.split(',', '،', ';').forEach { token ->
                val part = token.trim()
                if (part.isEmpty()) return@forEach
                if (part.contains('-')) {
                    val bounds = part.split('-').mapNotNull { it.trim().toIntOrNull() }
                    if (bounds.size == 2) {
                        val start = bounds[0].coerceIn(1, totalPages)
                        val end = bounds[1].coerceIn(1, totalPages)
                        val lo = min(start, end)
                        val hi = max(start, end)
                        for (p in lo..hi) result.add(p)
                    }
                } else {
                    part.toIntOrNull()?.takeIf { it in 1..totalPages }?.let { result.add(it) }
                }
            }
            return if (result.isEmpty()) (1..totalPages).toList() else result.toList()
        }

        private fun wrapLines(text: String, maxChars: Int): List<String> {
            val out = mutableListOf<String>()
            text.lines().forEach { line ->
                if (line.length <= maxChars) {
                    out.add(line)
                } else {
                    var start = 0
                    while (start < line.length) {
                        val end = min(start + maxChars, line.length)
                        out.add(line.substring(start, end))
                        start = end
                    }
                }
            }
            return out
        }

        private fun escapeHtml(input: String): String = input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
    }
}
