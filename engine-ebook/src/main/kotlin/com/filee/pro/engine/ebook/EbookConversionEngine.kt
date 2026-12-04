package com.filee.pro.engine.ebook

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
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
import com.filee.pro.core.engineapi.PdfPageSize
import com.filee.pro.core.formats.EngineIds
import com.filee.pro.core.formats.FormatCategory
import com.filee.pro.core.formats.FormatDescriptor
import com.filee.pro.core.formats.FormatRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.StringReader
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.math.min

private data class EbookChapter(
    val title: String,
    val paragraphs: List<String>
)

private data class EbookModel(
    val title: String,
    val author: String = "نامشخص",
    val language: String = "fa",
    val chapters: List<EbookChapter>
)

class EbookConversionEngine : ConversionEngine {

    private val ebookTextFormats = setOf("EPUB", "FB2", "HTML", "MD", "TXT")
    private val supportedInputs = setOf("EPUB", "FB2", "CBZ", "PDF", "HTML", "MD", "TXT")
    private val supportedOutputs = setOf("EPUB", "FB2", "CBZ", "HTML", "MD", "TXT", "PDF", "PNG", "JPG")

    override val descriptor: EngineDescriptor = EngineDescriptor(
        id = EngineIds.EBOOK,
        nameFa = "موتور کتاب الکترونیک و کمیک",
        descriptionFa = "تبدیل آفلاین EPUB، FB2، CBZ به هم و خروجی PDF، HTML، Markdown و تصویر",
        categories = listOf(FormatCategory.EBOOK, FormatCategory.DOCUMENT, FormatCategory.MARKUP),
        libraryName = "Filee EPUB/FB2/CBZ Engine (Kotlin + ZipFile + PdfRenderer)",
        libraryVersion = "1.0.0",
        licenseSpdx = "Apache-2.0",
        status = EngineRuntimeStatus.READY,
        supportedInputFormats = supportedInputs.toList(),
        supportedOutputFormats = supportedOutputs.toList(),
        limitationsFa = "فرمت‌های رمزگذاری‌شده DRM یا اختصاصی کیندل (MOBI/AZW3) نیازمند ابزار دسکتاپ Calibre هستند."
    )

    override fun supports(
        input: FormatDescriptor,
        target: FormatDescriptor,
        options: ConversionOptions
    ): Boolean {
        return when (input.id) {
            "EPUB", "FB2" -> target.id in setOf("EPUB", "FB2", "HTML", "MD", "TXT", "PDF")
            "CBZ" -> target.id in setOf("PDF", "PNG", "JPG")
            "PDF" -> target.id == "CBZ"
            "HTML", "MD", "TXT" -> target.id in setOf("EPUB", "FB2")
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
                ?: return@withContext ConversionResult.Failure("NO_INPUT", "فایل کتاب ورودی ارسال نشده است.")
            val target = request.targetFormat

            return@withContext when {
                input.format.id == "PDF" && target.id == "CBZ" ->
                    pdfToCbz(input.file, request, onProgress, startMs)

                input.format.id == "CBZ" && target.id in setOf("PDF", "PNG", "JPG") ->
                    convertCbz(input.file, target, request, onProgress, startMs)

                input.format.id in ebookTextFormats && target.id in (ebookTextFormats + "PDF") ->
                    convertStructuredEbook(input.file, input.displayName, input.format.id, target, request, onProgress, startMs)

                else -> ConversionResult.Failure(
                    "UNSUPPORTED_EBOOK_ROUTE",
                    "مسیر تبدیل ${input.format.id} به ${target.id} در موتور کتاب پشتیبانی نمی‌شود."
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (ze: ZipException) {
            ConversionResult.Failure(
                errorCode = "CORRUPT_EBOOK_ARCHIVE",
                messageFa = "ساختار ZIP فایل کتاب الکترونیک آسیب دیده یا معتبر نیست.",
                cause = ze
            )
        } catch (t: Throwable) {
            ConversionResult.Failure(
                errorCode = "EBOOK_CONVERSION_ERROR",
                messageFa = t.message ?: "خطا در پردازش یا تبدیل کتاب الکترونیک.",
                cause = t
            )
        }
    }

    private suspend fun convertStructuredEbook(
        inputFile: File,
        displayName: String,
        sourceId: String,
        target: FormatDescriptor,
        request: ConversionRequest,
        onProgress: suspend (ConversionProgress) -> Unit,
        startMs: Long
    ): ConversionResult {
        onProgress(ConversionProgress(20, "در حال خواندن ساختار کتاب $sourceId..."))
        val defaultTitle = displayName.substringBeforeLast('.').ifBlank { "کتاب فایلی" }
        val model = when (sourceId) {
            "EPUB" -> readEpub(inputFile, defaultTitle)
            "FB2" -> readFb2(inputFile.readText(StandardCharsets.UTF_8), defaultTitle)
            "HTML" -> readHtmlAsBook(inputFile.readText(StandardCharsets.UTF_8), defaultTitle)
            "MD" -> readMarkdownAsBook(inputFile.readText(StandardCharsets.UTF_8), defaultTitle)
            "TXT" -> readPlainTextAsBook(inputFile.readText(StandardCharsets.UTF_8), defaultTitle)
            else -> error("Unsupported ebook input $sourceId")
        }

        if (model.chapters.isEmpty() || model.chapters.all { it.paragraphs.isEmpty() }) {
            return ConversionResult.Failure("EMPTY_EBOOK", "محتوای متنی معتبری در کتاب یافت نشد.")
        }

        onProgress(ConversionProgress(65, "در حال تولید کتاب خروجی ${target.id}..."))
        val outFile = File(request.outputDir, "${request.outputBaseName}.${target.extension}")
        when (target.id) {
            "EPUB" -> writeEpub(model, outFile)
            "FB2" -> outFile.writeText(writeFb2(model), StandardCharsets.UTF_8)
            "HTML" -> outFile.writeText(writeHtmlBook(model), StandardCharsets.UTF_8)
            "MD" -> outFile.writeText(writeMarkdownBook(model), StandardCharsets.UTF_8)
            "TXT" -> outFile.writeText(writePlainTextBook(model), StandardCharsets.UTF_8)
            "PDF" -> writeBookPdf(model, outFile, request.options.pdfPageSize)
            else -> error("Unsupported ebook target ${target.id}")
        }

        onProgress(ConversionProgress(100, "تبدیل کتاب کامل شد"))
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
            summaryFa = "کتاب «${model.title}» (${model.chapters.size} فصل) به ${target.id} تبدیل شد."
        )
    }

    private suspend fun pdfToCbz(
        pdfFile: File,
        request: ConversionRequest,
        onProgress: suspend (ConversionProgress) -> Unit,
        startMs: Long
    ): ConversionResult {
        val cbzFormat = FormatRegistry.findById("CBZ")
            ?: return ConversionResult.Failure("FORMAT_ERROR", "فرمت CBZ در رجیستری یافت نشد.")
        val outFile = File(request.outputDir, "${request.outputBaseName}.cbz")
        val dpi = request.options.pdfRenderDpi.coerceIn(72, 240)
        val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
        pfd.use { descriptorFd ->
            PdfRenderer(descriptorFd).use { renderer ->
                val count = renderer.pageCount
                if (count <= 0) {
                    return ConversionResult.Failure("EMPTY_PDF", "فایل PDF بدون صفحه است.")
                }
                ZipOutputStream(outFile.outputStream().buffered()).use { zos ->
                    for (index in 0 until count) {
                        currentCoroutineContext().ensureActive()
                        renderer.openPage(index).use { page ->
                            val w = ((page.width / 72f) * dpi).toInt().coerceAtLeast(120)
                            val h = ((page.height / 72f) * dpi).toInt().coerceAtLeast(160)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            try {
                                bmp.eraseColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                val entryName = String.format(Locale.US, "page_%04d.png", index + 1)
                                zos.putNextEntry(ZipEntry(entryName))
                                val bos = ByteArrayOutputStream()
                                bmp.compress(Bitmap.CompressFormat.PNG, 100, bos)
                                zos.write(bos.toByteArray())
                                zos.closeEntry()
                            } finally {
                                bmp.recycle()
                            }
                        }
                        val pct = 15 + ((index + 1) * 80 / count)
                        onProgress(ConversionProgress(pct, "رندر صفحه ${index + 1} از $count در CBZ..."))
                    }
                }
            }
        }
        onProgress(ConversionProgress(100, "فایل CBZ ساخته شد"))
        return ConversionResult.Success(
            artifacts = listOf(
                ConversionOutputArtifact(
                    file = outFile,
                    displayName = outFile.name,
                    format = cbzFormat,
                    sizeBytes = outFile.length(),
                    mimeType = cbzFormat.primaryMimeType
                )
            ),
            engineId = descriptor.id,
            durationMs = System.currentTimeMillis() - startMs,
            summaryFa = "فایل PDF به کتاب کمیک CBZ تبدیل شد."
        )
    }

    private suspend fun convertCbz(
        cbzFile: File,
        target: FormatDescriptor,
        request: ConversionRequest,
        onProgress: suspend (ConversionProgress) -> Unit,
        startMs: Long
    ): ConversionResult {
        val imageExts = setOf("png", "jpg", "jpeg", "webp", "bmp", "gif")
        val decodedImages = mutableListOf<Pair<String, ByteArray>>()
        ZipFile(cbzFile).use { zip ->
            val entries = zip.entries().asSequence()
                .filter { !it.isDirectory }
                .filter { entry ->
                    val name = safeZipEntryName(entry.name) ?: return@filter false
                    name.substringAfterLast('.', "").lowercase(Locale.US) in imageExts
                }
                .sortedBy { it.name.lowercase(Locale.US) }
                .take(500)
                .toList()
            var totalCbzBytes = 0L
            for (entry in entries) {
                currentCoroutineContext().ensureActive()
                val bytes = zip.getInputStream(entry).use { it.readBytes() }
                totalCbzBytes += bytes.size
                if (totalCbzBytes > 256L * 1024L * 1024L) {
                    throw IOException("حجم استخراج‌شده از فایل CBZ از حد مجاز امنیتی فراتر رفت.")
                }
                decodedImages.add(entry.name to bytes)
            }
        }

        if (decodedImages.isEmpty()) {
            return ConversionResult.Failure("EMPTY_CBZ", "هیچ تصویر معتبری در فایل CBZ یافت نشد.")
        }

        if (target.id == "PDF") {
            val outPdf = File(request.outputDir, "${request.outputBaseName}.pdf")
            val pdfPages = mutableListOf<PdfBitmapPage>()
            decodedImages.forEachIndexed { idx, (_, bytes) ->
                currentCoroutineContext().ensureActive()
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@forEachIndexed
                try {
                    val pageW = bmp.width.coerceIn(200, 2400)
                    val pageH = bmp.height.coerceIn(200, 3200)
                    val pageBmp = Bitmap.createBitmap(pageW, pageH, Bitmap.Config.ARGB_8888)
                    val jpeg = try {
                        val canvas = Canvas(pageBmp)
                        canvas.drawColor(Color.WHITE)
                        val scale = min(pageW.toFloat() / bmp.width, pageH.toFloat() / bmp.height)
                        val destW = (bmp.width * scale)
                        val destH = (bmp.height * scale)
                        val left = (pageW - destW) / 2f
                        val top = (pageH - destH) / 2f
                        val dest = android.graphics.RectF(left, top, left + destW, top + destH)
                        canvas.drawBitmap(bmp, null, dest, Paint(Paint.FILTER_BITMAP_FLAG))
                        ByteArrayOutputStream().use { bos ->
                            pageBmp.compress(Bitmap.CompressFormat.JPEG, 90, bos)
                            bos.toByteArray()
                        }
                    } finally {
                        pageBmp.recycle()
                    }
                    pdfPages.add(PdfBitmapPage(jpeg, pageW, pageH, pageW, pageH))
                } finally {
                    bmp.recycle()
                }
                val pct = 20 + ((idx + 1) * 75 / decodedImages.size)
                onProgress(ConversionProgress(pct, "ساخت صفحه PDF ${idx + 1} از ${decodedImages.size}..."))
            }
            if (pdfPages.isEmpty()) {
                return ConversionResult.Failure("DECODE_ERROR", "تصاویر داخل CBZ قابل رمزگشایی نبودند.")
            }
            writeMultiImagePdf14(pdfPages, outPdf)
            onProgress(ConversionProgress(100, "تکمیل شد"))
            return ConversionResult.Success(
                artifacts = listOf(
                    ConversionOutputArtifact(
                        file = outPdf,
                        displayName = outPdf.name,
                        format = target,
                        sizeBytes = outPdf.length(),
                        mimeType = target.primaryMimeType
                    )
                ),
                engineId = descriptor.id,
                durationMs = System.currentTimeMillis() - startMs,
                summaryFa = "کمیک CBZ با ${pdfPages.size} تصویر به PDF تبدیل شد."
            )
        }

        // CBZ -> PNG / JPG (multi-artifact)
        val artifacts = mutableListOf<ConversionOutputArtifact>()
        val compressFmt = if (target.id == "JPG") Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG
        val quality = request.options.quality.coerceIn(10, 100)
        decodedImages.forEachIndexed { idx, (_, bytes) ->
            currentCoroutineContext().ensureActive()
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@forEachIndexed
            try {
                val outName = "${request.outputBaseName}_page_${idx + 1}.${target.extension}"
                val outFile = File(request.outputDir, outName)
                outFile.outputStream().use { out ->
                    if (compressFmt == Bitmap.CompressFormat.JPEG) {
                        val rgb = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
                        val c = android.graphics.Canvas(rgb)
                        c.drawColor(Color.WHITE)
                        c.drawBitmap(bmp, 0f, 0f, null)
                        rgb.compress(compressFmt, quality, out)
                        rgb.recycle()
                    } else {
                        bmp.compress(compressFmt, 100, out)
                    }
                }
                artifacts.add(
                    ConversionOutputArtifact(
                        file = outFile,
                        displayName = outName,
                        format = target,
                        sizeBytes = outFile.length(),
                        mimeType = target.primaryMimeType
                    )
                )
            } finally {
                bmp.recycle()
            }
            val pct = 15 + ((idx + 1) * 80 / decodedImages.size)
            onProgress(ConversionProgress(pct, "استخراج تصویر ${idx + 1} از ${decodedImages.size}..."))
        }

        if (artifacts.isEmpty()) {
            return ConversionResult.Failure("DECODE_ERROR", "تصاویر داخل CBZ قابل رمزگشایی نبودند.")
        }

        onProgress(ConversionProgress(100, "تصاویر کمیک استخراج شدند"))
        return ConversionResult.Success(
            artifacts = artifacts,
            engineId = descriptor.id,
            durationMs = System.currentTimeMillis() - startMs,
            summaryFa = "${artifacts.size} صفحه تصویر از CBZ با فرمت ${target.id} استخراج شد."
        )
    }

    private fun readEpub(epubFile: File, fallbackTitle: String): EbookModel {
        ZipFile(epubFile).use { zip ->
            val entryMap = zip.entries().asSequence()
                .filter { !it.isDirectory }
                .mapNotNull { entry -> safeZipEntryName(entry.name)?.let { it to entry } }
                .toMap()

            val containerXml = entryMap["META-INF/container.xml"]?.let {
                zip.getInputStream(it).bufferedReader(StandardCharsets.UTF_8).readText()
            }
            val opfPath = containerXml?.let { extractOpfPath(it) }
                ?: entryMap.keys.firstOrNull { it.endsWith(".opf", ignoreCase = true) }

            var title = fallbackTitle
            var author = "نامشخص"
            var language = "fa"
            val spinePaths = mutableListOf<String>()

            if (opfPath != null && entryMap.containsKey(opfPath)) {
                val opfXml = zip.getInputStream(entryMap.getValue(opfPath)).bufferedReader(StandardCharsets.UTF_8).readText()
                val opfDir = opfPath.substringBeforeLast('/', "")
                val parsedOpf = parseOpf(opfXml)
                if (parsedOpf.title.isNotBlank()) title = parsedOpf.title
                if (parsedOpf.author.isNotBlank()) author = parsedOpf.author
                if (parsedOpf.language.isNotBlank()) language = parsedOpf.language
                for (href in parsedOpf.spineHrefs) {
                    val rawPath = href.substringBefore('#')
                    val decodedHref = runCatching { URLDecoder.decode(rawPath, "UTF-8") }.getOrDefault(rawPath)
                    val resolved = if (opfDir.isEmpty()) decodedHref else "$opfDir/$decodedHref"
                    val clean = safeZipEntryName(resolved)
                    if (clean != null && entryMap.containsKey(clean)) {
                        spinePaths.add(clean)
                    }
                }
            }

            if (spinePaths.isEmpty()) {
                spinePaths.addAll(
                    entryMap.keys.filter {
                        val lower = it.lowercase(Locale.US)
                        lower.endsWith(".xhtml") || lower.endsWith(".html") || lower.endsWith(".htm")
                    }.sorted()
                )
            }

            val chapters = spinePaths.mapIndexedNotNull { idx, path ->
                val raw = zip.getInputStream(entryMap.getValue(path)).bufferedReader(StandardCharsets.UTF_8).readText()
                val parsed = parseHtmlToChapter(raw, "فصل ${idx + 1}")
                if (parsed.paragraphs.isEmpty()) null else parsed
            }
            return EbookModel(title = title, author = author, language = language, chapters = chapters)
        }
    }

    private fun extractOpfPath(containerXml: String): String? {
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(StringReader(containerXml))
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name.equals("rootfile", ignoreCase = true)) {
                val path = parser.getAttributeValue(null, "full-path")
                if (!path.isNullOrBlank()) return safeZipEntryName(path)
            }
            event = parser.next()
        }
        return null
    }

    private data class ParsedOpf(
        val title: String,
        val author: String,
        val language: String,
        val spineHrefs: List<String>
    )

    private fun parseOpf(opfXml: String): ParsedOpf {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(opfXml))
        var title = ""
        var author = ""
        var language = ""
        val manifest = linkedMapOf<String, String>()
        val spineIds = mutableListOf<String>()
        var currentTag = ""

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name.lowercase(Locale.US)
                    if (currentTag == "item") {
                        val id = parser.getAttributeValue(null, "id").orEmpty()
                        val href = parser.getAttributeValue(null, "href").orEmpty()
                        if (id.isNotBlank() && href.isNotBlank()) manifest[id] = href
                    } else if (currentTag == "itemref") {
                        val idref = parser.getAttributeValue(null, "idref").orEmpty()
                        if (idref.isNotBlank()) spineIds.add(idref)
                    }
                }
                XmlPullParser.TEXT -> {
                    val text = parser.text?.trim().orEmpty()
                    if (text.isNotEmpty()) {
                        when (currentTag) {
                            "title" -> if (title.isEmpty()) title = text
                            "creator" -> if (author.isEmpty()) author = text
                            "language" -> if (language.isEmpty()) language = text
                        }
                    }
                }
                XmlPullParser.END_TAG -> currentTag = ""
            }
            event = parser.next()
        }
        val spineHrefs = spineIds.mapNotNull { manifest[it] }
        return ParsedOpf(title, author, language, spineHrefs)
    }

    private fun readFb2(xml: String, fallbackTitle: String): EbookModel {
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))

        var title = fallbackTitle
        val authorParts = mutableListOf<String>()
        var language = "fa"
        val chapters = mutableListOf<EbookChapter>()

        var inTitleInfo = false
        var inBody = false
        var inSection = false
        var inSectionTitle = false
        var sectionTitle = ""
        var sectionParagraphs = mutableListOf<String>()
        val looseParagraphs = mutableListOf<String>()
        val currentText = StringBuilder()
        var currentTag = ""

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name.lowercase(Locale.US)
                    when (currentTag) {
                        "title-info" -> inTitleInfo = true
                        "body" -> inBody = true
                        "section" -> if (inBody) {
                            inSection = true
                            sectionTitle = ""
                            sectionParagraphs = mutableListOf()
                        }
                        "title" -> if (inSection) inSectionTitle = true
                        "p", "v", "subtitle", "book-title", "lang", "first-name", "last-name" -> currentText.setLength(0)
                    }
                }
                XmlPullParser.TEXT -> {
                    currentText.append(parser.text.orEmpty())
                }
                XmlPullParser.END_TAG -> {
                    val closed = parser.name.lowercase(Locale.US)
                    val value = currentText.toString().trim()
                    when (closed) {
                        "title-info" -> inTitleInfo = false
                        "book-title" -> if (inTitleInfo && value.isNotEmpty()) title = value
                        "lang" -> if (inTitleInfo && value.isNotEmpty()) language = value
                        "first-name", "last-name" -> if (inTitleInfo && value.isNotEmpty()) authorParts.add(value)
                        "title" -> inSectionTitle = false
                        "p", "v", "subtitle" -> {
                            if (value.isNotEmpty()) {
                                if (inSectionTitle) {
                                    sectionTitle = if (sectionTitle.isEmpty()) value else "$sectionTitle $value"
                                } else if (inSection) {
                                    sectionParagraphs.add(value)
                                } else if (inBody) {
                                    looseParagraphs.add(value)
                                }
                            }
                            currentText.setLength(0)
                        }
                        "section" -> if (inSection) {
                            if (sectionParagraphs.isNotEmpty() || sectionTitle.isNotEmpty()) {
                                chapters.add(
                                    EbookChapter(
                                        title = sectionTitle.ifBlank { "فصل ${chapters.size + 1}" },
                                        paragraphs = sectionParagraphs.ifEmpty { listOf(sectionTitle) }
                                    )
                                )
                            }
                            inSection = false
                        }
                        "body" -> inBody = false
                    }
                    currentTag = ""
                }
            }
            event = parser.next()
        }

        if (chapters.isEmpty() && looseParagraphs.isNotEmpty()) {
            chapters.add(EbookChapter(title = title, paragraphs = looseParagraphs))
        }
        return EbookModel(
            title = title,
            author = authorParts.joinToString(" ").ifBlank { "نامشخص" },
            language = language,
            chapters = chapters
        )
    }

    private fun parseHtmlToChapter(html: String, defaultTitle: String): EbookChapter {
        val titleMatch = Regex("""<(?:title|h1|h2)[^>]*>(.*?)</(?:title|h1|h2)>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)
        val title = titleMatch?.groupValues?.get(1)?.let(::stripHtmlTags)?.trim()?.ifBlank { defaultTitle } ?: defaultTitle
        val body = Regex("""<body[^>]*>(.*?)</body>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)?.groupValues?.get(1) ?: html
        val cleaned = body
            .replace(Regex("""<(script|style)[^>]*>.*?</\1>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("""</?(?:p|div|li|br|h[1-6]|tr)[^>]*>""", RegexOption.IGNORE_CASE), "\n")
        val paragraphs = stripHtmlTags(cleaned)
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .let { list ->
                if (list.size > 1 && list.first() == title) list.drop(1) else list
            }
        return EbookChapter(title = title, paragraphs = paragraphs)
    }

    private fun readHtmlAsBook(html: String, fallbackTitle: String): EbookModel {
        val ch = parseHtmlToChapter(html, fallbackTitle)
        val isFa = containsRtlChars(ch.paragraphs.joinToString(" "))
        return EbookModel(
            title = ch.title,
            language = if (isFa) "fa" else "en",
            chapters = listOf(ch)
        )
    }

    private fun readMarkdownAsBook(md: String, fallbackTitle: String): EbookModel {
        val chapters = mutableListOf<EbookChapter>()
        var currentTitle = fallbackTitle
        val currentParagraphs = mutableListOf<String>()
        var bookTitle = fallbackTitle
        var foundH1 = false

        for (rawLine in md.replace("\r\n", "\n").lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("# ") -> {
                    val heading = line.removePrefix("# ").trim()
                    if (!foundH1) {
                        bookTitle = heading
                        currentTitle = heading
                        foundH1 = true
                    } else {
                        if (currentParagraphs.isNotEmpty()) {
                            chapters.add(EbookChapter(currentTitle, currentParagraphs.toList()))
                            currentParagraphs.clear()
                        }
                        currentTitle = heading
                    }
                }
                line.startsWith("## ") -> {
                    if (currentParagraphs.isNotEmpty()) {
                        chapters.add(EbookChapter(currentTitle, currentParagraphs.toList()))
                        currentParagraphs.clear()
                    }
                    currentTitle = line.removePrefix("## ").trim()
                }
                else -> currentParagraphs.add(line.replace(Regex("""[*_`]+"""), ""))
            }
        }
        if (currentParagraphs.isNotEmpty()) {
            chapters.add(EbookChapter(currentTitle, currentParagraphs.toList()))
        }
        val lang = if (containsRtlChars(md)) "fa" else "en"
        return EbookModel(title = bookTitle, language = lang, chapters = chapters)
    }

    private fun readPlainTextAsBook(txt: String, fallbackTitle: String): EbookModel {
        val paragraphs = txt.replace("\r\n", "\n")
            .split(Regex("""\n\s*\n"""))
            .map { it.trim().replace("\n", " ") }
            .filter { it.isNotEmpty() }
            .ifEmpty { txt.lines().map { it.trim() }.filter { it.isNotEmpty() } }
        val lang = if (containsRtlChars(txt)) "fa" else "en"
        return EbookModel(
            title = fallbackTitle,
            language = lang,
            chapters = listOf(EbookChapter(title = fallbackTitle, paragraphs = paragraphs))
        )
    }

    private fun writeEpub(model: EbookModel, outFile: File) {
        val bookId = "urn:uuid:${UUID.randomUUID()}"
        val dirAttr = if (model.language == "fa" || containsRtlChars(model.title)) " dir=\"rtl\"" else ""

        ZipOutputStream(outFile.outputStream().buffered()).use { zos ->
            // 1. Uncompressed mimetype must be first entry per EPUB spec
            val mimeBytes = "application/epub+zip".toByteArray(StandardCharsets.US_ASCII)
            val mimeEntry = ZipEntry("mimetype").apply {
                method = ZipEntry.STORED
                size = mimeBytes.size.toLong()
                compressedSize = mimeBytes.size.toLong()
                crc = CRC32().apply { update(mimeBytes) }.value
            }
            zos.putNextEntry(mimeEntry)
            zos.write(mimeBytes)
            zos.closeEntry()

            // 2. META-INF/container.xml
            writeZipTextEntry(
                zos,
                "META-INF/container.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles>
    <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
  </rootfiles>
</container>
""".trimIndent()
            )

            // 3. Chapter XHTML files
            model.chapters.forEachIndexed { idx, ch ->
                val num = idx + 1
                val bodyHtml = buildString {
                    append("<h1>").append(escapeXml(ch.title)).append("</h1>\n")
                    ch.paragraphs.forEach { p ->
                        append("<p>").append(escapeXml(p)).append("</p>\n")
                    }
                }
                val xhtml = """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml" xml:lang="${escapeXml(model.language)}"$dirAttr>
<head>
  <meta charset="UTF-8"/>
  <title>${escapeXml(ch.title)}</title>
</head>
<body>
$bodyHtml
</body>
</html>
""".trimIndent()
                writeZipTextEntry(zos, "OEBPS/chapter_$num.xhtml", xhtml)
            }

            // 4. OEBPS/toc.ncx
            val navPoints = model.chapters.mapIndexed { idx, ch ->
                val num = idx + 1
                """    <navPoint id="navPoint-$num" playOrder="$num">
      <navLabel><text>${escapeXml(ch.title)}</text></navLabel>
      <content src="chapter_$num.xhtml"/>
    </navPoint>"""
            }.joinToString("\n")
            val ncx = """<?xml version="1.0" encoding="UTF-8"?>
<ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1">
  <head>
    <meta name="dtb:uid" content="$bookId"/>
  </head>
  <docTitle><text>${escapeXml(model.title)}</text></docTitle>
  <navMap>
$navPoints
  </navMap>
</ncx>
""".trimIndent()
            writeZipTextEntry(zos, "OEBPS/toc.ncx", ncx)

            // 5. OEBPS/content.opf
            val manifestItems = model.chapters.indices.joinToString("\n") { idx ->
                val num = idx + 1
                """    <item id="ch$num" href="chapter_$num.xhtml" media-type="application/xhtml+xml"/>"""
            }
            val spineItems = model.chapters.indices.joinToString("\n") { idx ->
                val num = idx + 1
                """    <itemref idref="ch$num"/>"""
            }
            val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" unique-identifier="BookId" version="2.0">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:title>${escapeXml(model.title)}</dc:title>
    <dc:creator>${escapeXml(model.author)}</dc:creator>
    <dc:language>${escapeXml(model.language)}</dc:language>
    <dc:identifier id="BookId">$bookId</dc:identifier>
  </metadata>
  <manifest>
    <item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
$manifestItems
  </manifest>
  <spine toc="ncx">
$spineItems
  </spine>
</package>
""".trimIndent()
            writeZipTextEntry(zos, "OEBPS/content.opf", opf)
        }
    }

    private fun writeFb2(model: EbookModel): String {
        val authorTokens = model.author.trim().split(Regex("""\s+""")).filter { it.isNotEmpty() }
        val firstName = authorTokens.firstOrNull() ?: "Filee"
        val lastName = authorTokens.drop(1).joinToString(" ").ifBlank { "Author" }
        val sections = model.chapters.joinToString("\n") { ch ->
            val paras = ch.paragraphs.joinToString("\n") { "      <p>${escapeXml(it)}</p>" }
            """    <section>
      <title><p>${escapeXml(ch.title)}</p></title>
$paras
    </section>"""
        }
        return """<?xml version="1.0" encoding="UTF-8"?>
<FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0">
  <description>
    <title-info>
      <genre>prose</genre>
      <author>
        <first-name>${escapeXml(firstName)}</first-name>
        <last-name>${escapeXml(lastName)}</last-name>
      </author>
      <book-title>${escapeXml(model.title)}</book-title>
      <lang>${escapeXml(model.language)}</lang>
    </title-info>
  </description>
  <body>
$sections
  </body>
</FictionBook>
""".trimIndent()
    }

    private fun writeHtmlBook(model: EbookModel): String {
        val dir = if (model.language == "fa" || containsRtlChars(model.title)) "rtl" else "ltr"
        val chaptersHtml = model.chapters.joinToString("\n<hr/>\n") { ch ->
            val paras = ch.paragraphs.joinToString("\n") { "  <p>${escapeXml(it)}</p>" }
            "<section>\n  <h2>${escapeXml(ch.title)}</h2>\n$paras\n</section>"
        }
        return """<!DOCTYPE html>
<html lang="${escapeXml(model.language)}" dir="$dir">
<head>
  <meta charset="UTF-8"/>
  <title>${escapeXml(model.title)}</title>
  <style>body{font-family:sans-serif;max-width:740px;margin:24px auto;line-height:1.8;padding:0 16px;}</style>
</head>
<body>
  <h1>${escapeXml(model.title)}</h1>
  <p><em>${escapeXml(model.author)}</em></p>
$chaptersHtml
</body>
</html>
""".trimIndent()
    }

    private fun writeMarkdownBook(model: EbookModel): String = buildString {
        append("# ").append(model.title).append("\n\n")
        if (model.author.isNotBlank() && model.author != "نامشخص") {
            append("*").append(model.author).append("*\n\n")
        }
        model.chapters.forEach { ch ->
            append("## ").append(ch.title).append("\n\n")
            ch.paragraphs.forEach { p ->
                append(p).append("\n\n")
            }
        }
    }.trimEnd() + "\n"

    private fun writePlainTextBook(model: EbookModel): String = buildString {
        append(model.title).append("\n\n")
        model.chapters.forEach { ch ->
            append("=== ").append(ch.title).append(" ===\n\n")
            ch.paragraphs.forEach { p ->
                append(p).append("\n\n")
            }
        }
    }.trimEnd() + "\n"

    private data class PdfBitmapPage(
        val jpegBytes: ByteArray,
        val pxW: Int,
        val pxH: Int,
        val ptW: Int,
        val ptH: Int
    )

    private fun writeBookPdf(model: EbookModel, outFile: File, pageSize: PdfPageSize) {
        val ptW = if (pageSize == PdfPageSize.LETTER) 612 else 595
        val ptH = if (pageSize == PdfPageSize.LETTER) 792 else 842
        val scale = 2
        val pxW = ptW * scale
        val pxH = ptH * scale
        val margin = 42f * scale
        val contentWidth = (pxW - margin * 2).toInt().coerceAtLeast(100)
        val fullText = writePlainTextBook(model)
        val isRtl = containsRtlChars(fullText)

        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 12f * scale
        }
        val alignment = if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
        val layout = StaticLayout.Builder.obtain(fullText, 0, fullText.length, paint, contentWidth)
            .setAlignment(alignment)
            .setLineSpacing(4f * scale, 1.25f)
            .build()

        val pages = mutableListOf<PdfBitmapPage>()
        val usableH = (pxH - margin * 2).toInt()
        var lineIdx = 0
        while (lineIdx < layout.lineCount) {
            val startTop = layout.getLineTop(lineIdx)
            var endLine = lineIdx
            while (endLine < layout.lineCount && (layout.getLineBottom(endLine) - startTop) <= usableH) {
                endLine++
            }
            if (endLine == lineIdx) endLine++
            val bmp = Bitmap.createBitmap(pxW, pxH, Bitmap.Config.ARGB_8888)
            val jpeg = try {
                val canvas = Canvas(bmp)
                canvas.drawColor(Color.WHITE)
                canvas.save()
                canvas.translate(margin, margin - startTop)
                canvas.clipRect(0f, startTop.toFloat(), contentWidth.toFloat(), layout.getLineBottom(endLine - 1).toFloat())
                layout.draw(canvas)
                canvas.restore()
                ByteArrayOutputStream().use { bos ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 90, bos)
                    bos.toByteArray()
                }
            } finally {
                bmp.recycle()
            }
            pages.add(PdfBitmapPage(jpeg, pxW, pxH, ptW, ptH))
            lineIdx = endLine
        }
        writeMultiImagePdf14(pages, outFile)
    }

    private fun writeMultiImagePdf14(pages: List<PdfBitmapPage>, outFile: File) {
        val bos = ByteArrayOutputStream()
        val offsets = ArrayList<Int>()
        fun writeAscii(s: String) = bos.write(s.toByteArray(StandardCharsets.US_ASCII))

        writeAscii("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n")
        val pageObjIds = pages.indices.map { 3 + it * 3 }

        offsets.add(bos.size()) // 1: Catalog
        writeAscii("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")

        offsets.add(bos.size()) // 2: Pages
        val kidsStr = pageObjIds.joinToString(" ") { "$it 0 R" }
        writeAscii("2 0 obj\n<< /Type /Pages /Kids [$kidsStr] /Count ${pages.size} >>\nendobj\n")

        pages.forEachIndexed { idx, pg ->
            val pId = 3 + idx * 3
            val cId = pId + 1
            val iId = pId + 2
            val contentStr = String.format(Locale.US, "q %d 0 0 %d 0 0 cm /Im1 Do Q\n", pg.ptW, pg.ptH)

            offsets.add(bos.size())
            writeAscii("$pId 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${pg.ptW} ${pg.ptH}] /Resources << /XObject << /Im1 $iId 0 R >> >> /Contents $cId 0 R >>\nendobj\n")

            offsets.add(bos.size())
            writeAscii("$cId 0 obj\n<< /Length ${contentStr.length} >>\nstream\n$contentStr\nendstream\nendobj\n")

            offsets.add(bos.size())
            writeAscii("$iId 0 obj\n<< /Type /XObject /Subtype /Image /Width ${pg.pxW} /Height ${pg.pxH} /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${pg.jpegBytes.size} >>\nstream\n")
            bos.write(pg.jpegBytes)
            writeAscii("\nendstream\nendobj\n")
        }

        val totalObjects = 1 + offsets.size
        val xrefOffset = bos.size()
        writeAscii("xref\n0 $totalObjects\n")
        writeAscii("0000000000 65535 f \n")
        for (off in offsets) {
            writeAscii(String.format(Locale.US, "%010d 00000 n \n", off))
        }
        writeAscii("trailer\n<< /Size $totalObjects /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
        outFile.writeBytes(bos.toByteArray())
    }

    private fun writeZipTextEntry(zos: ZipOutputStream, name: String, content: String) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content.toByteArray(StandardCharsets.UTF_8))
        zos.closeEntry()
    }

    private fun safeZipEntryName(rawName: String): String? {
        val normalized = rawName.replace('\\', '/').trimStart('/')
        if (normalized.isEmpty()) return null
        val segments = normalized.split('/')
        if (segments.any { it == ".." || it.isEmpty() || it.contains('\u0000') }) return null
        return segments.joinToString("/")
    }

    private fun stripHtmlTags(raw: String): String {
        return raw.replace(Regex("""<[^>]+>"""), "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
    }

    private fun escapeXml(raw: String): String {
        return raw.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }

    private fun containsRtlChars(text: String): Boolean {
        return text.any { ch ->
            ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' || ch in '\uFB50'..'\uFDFF' || ch in '\uFE70'..'\uFEFF'
        }
    }
}
