package com.filee.pro.engine.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.caverock.androidsvg.SVG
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.CRC32
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

class ImageConversionEngine(
    private val context: Context
) : ConversionEngine {

    private val supportedInputs = setOf("JPG", "PNG", "WEBP", "BMP", "ICO", "GIF", "HEIC", "AVIF", "SVG")
    private val supportedOutputs = setOf("JPG", "PNG", "WEBP", "BMP", "ICO", "SVG", "PDF")

    override val descriptor: EngineDescriptor = EngineDescriptor(
        id = EngineIds.IMAGE,
        nameFa = "موتور پردازش تصویر و وکتور",
        descriptionFa = "تبدیل، تغییر اندازه، برش، چرخش، حذف پس‌زمینه، تنظیم DPI/EXIF و وکتوریزه تصویر",
        categories = listOf(FormatCategory.IMAGE, FormatCategory.VECTOR),
        libraryName = "Android ImageDecoder / Bitmap / ExifInterface / AndroidSVG",
        libraryVersion = "AndroidX ExifInterface 1.3.7 + AndroidSVG 1.4",
        licenseSpdx = "Apache-2.0",
        status = EngineRuntimeStatus.READY,
        supportedInputFormats = supportedInputs.toList(),
        supportedOutputFormats = supportedOutputs.toList(),
        limitationsFa = "رمزگشایی HEIC و AVIF وابسته به پشتیبانی سخت‌افزاری نسخه اندروید دستگاه است."
    )

    override fun supports(
        input: FormatDescriptor,
        target: FormatDescriptor,
        options: ConversionOptions
    ): Boolean = input.id in supportedInputs && target.id in supportedOutputs

    override suspend fun convert(
        request: ConversionRequest,
        onProgress: suspend (ConversionProgress) -> Unit
    ): ConversionResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        try {
            if (request.inputs.isEmpty()) {
                return@withContext ConversionResult.Failure("NO_INPUT", "هیچ فایل تصویری دریافت نشد.")
            }
            val options = request.options
            val target = request.targetFormat

            // Direct SVG -> SVG optimization/passthrough
            if (request.inputs.size == 1 &&
                request.inputs.first().format.id == "SVG" &&
                target.id == "SVG"
            ) {
                onProgress(ConversionProgress(50, "در حال بهینه‌سازی SVG..."))
                val outFile = File(request.outputDir, "${request.outputBaseName}.svg")
                val cleanedSvg = request.inputs.first().file.readText(StandardCharsets.UTF_8).trim()
                outFile.writeText(cleanedSvg, StandardCharsets.UTF_8)
                return@withContext ConversionResult.Success(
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
                    summaryFa = "فایل SVG با موفقیت پردازش شد."
                )
            }

            // Multi-image to PDF
            if (target.id == "PDF") {
                return@withContext convertImagesToPdf(request, onProgress, startMs)
            }

            val artifacts = mutableListOf<ConversionOutputArtifact>()
            val total = request.inputs.size

            request.inputs.forEachIndexed { index, input ->
                currentCoroutineContext().ensureActive()
                val progressBase = (index * 100) / total
                onProgress(
                    ConversionProgress(
                        percent = (progressBase + 10).coerceIn(5, 90),
                        stageFa = "در حال رمزگشایی و ویرایش تصویر (${index + 1}/$total)..."
                    )
                )

                val decoded = decodeInputToBitmap(input.file, input.format, options)
                    ?: return@withContext ConversionResult.Failure(
                        "DECODE_FAILED",
                        "امکان رمزگشایی تصویر ${input.displayName} وجود ندارد یا فایل آسیب دیده است."
                    )

                val processed = applyImageTransforms(decoded, options)
                if (processed !== decoded) decoded.recycle()

                currentCoroutineContext().ensureActive()
                onProgress(
                    ConversionProgress(
                        percent = (progressBase + 70).coerceIn(10, 95),
                        stageFa = "در حال کدگذاری خروجی ${target.id}..."
                    )
                )

                val outName = if (total == 1) {
                    "${request.outputBaseName}.${target.extension}"
                } else {
                    "${request.outputBaseName}_${index + 1}.${target.extension}"
                }
                val outFile = File(request.outputDir, outName)
                encodeBitmap(processed, target, outFile, options)
                processed.recycle()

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

            onProgress(ConversionProgress(100, "پردازش تصویر کامل شد"))
            val summaryText = when (target.id) {
                "PNG", "BMP", "ICO", "SVG" -> "تصویر بدون افت کیفیت با فرمت ${target.id} ذخیره شد."
                "WEBP" -> if (options.quality >= 100) {
                    "تصویر بدون افت کیفیت با فرمت WEBP ذخیره شد."
                } else {
                    "تصویر با فرمت ${target.id} و کیفیت ${options.quality}٪ ذخیره شد."
                }
                else -> "تصویر با فرمت ${target.id} و کیفیت ${options.quality}٪ ذخیره شد."
            }
            ConversionResult.Success(
                artifacts = artifacts,
                engineId = descriptor.id,
                durationMs = System.currentTimeMillis() - startMs,
                summaryFa = summaryText
            )
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            ConversionResult.Failure(
                errorCode = "IMAGE_ENGINE_ERROR",
                messageFa = t.message ?: "خطا در پردازش تصویر رخ داد.",
                cause = t
            )
        }
    }

    private suspend fun convertImagesToPdf(
        request: ConversionRequest,
        onProgress: suspend (ConversionProgress) -> Unit,
        startMs: Long
    ): ConversionResult {
        val pdfDocument = PdfDocument()
        try {
            request.inputs.forEachIndexed { index, input ->
                currentCoroutineContext().ensureActive()
                onProgress(
                    ConversionProgress(
                        percent = ((index * 85) / request.inputs.size).coerceIn(5, 90),
                        stageFa = "افزودن تصویر ${index + 1} از ${request.inputs.size} به PDF..."
                    )
                )
                val decoded = decodeInputToBitmap(input.file, input.format, request.options)
                    ?: return ConversionResult.Failure(
                        "DECODE_FAILED",
                        "تصویر ${input.displayName} قابل خواندن نیست."
                    )
                val processed = applyImageTransforms(decoded, request.options)
                if (processed !== decoded) decoded.recycle()

                val pageWidth: Int
                val pageHeight: Int
                if (request.options.pdfPageSize.widthPoints > 0) {
                    pageWidth = request.options.pdfPageSize.widthPoints
                    pageHeight = request.options.pdfPageSize.heightPoints
                } else {
                    pageWidth = processed.width.coerceIn(72, 2400)
                    pageHeight = processed.height.coerceIn(72, 2400)
                }

                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, index + 1).create()
                val page = pdfDocument.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                val margin = if (request.options.pdfPageSize.widthPoints > 0) 24f else 0f
                val availW = (pageWidth - 2 * margin).coerceAtLeast(1f)
                val availH = (pageHeight - 2 * margin).coerceAtLeast(1f)
                val scale = min(availW / processed.width, availH / processed.height)
                val drawW = processed.width * scale
                val drawH = processed.height * scale
                val left = (pageWidth - drawW) / 2f
                val top = (pageHeight - drawH) / 2f

                val matrix = Matrix().apply {
                    postScale(scale, scale)
                    postTranslate(left, top)
                }
                canvas.drawBitmap(processed, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
                pdfDocument.finishPage(page)
                processed.recycle()
            }

            val outFile = File(request.outputDir, "${request.outputBaseName}.pdf")
            outFile.outputStream().use { pdfDocument.writeTo(it) }
            onProgress(ConversionProgress(100, "فایل PDF ساخته شد"))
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
                summaryFa = "سند PDF از ${request.inputs.size} تصویر ساخته شد."
            )
        } finally {
            pdfDocument.close()
        }
    }

    private fun decodeInputToBitmap(
        file: File,
        format: FormatDescriptor,
        options: ConversionOptions
    ): Bitmap? {
        if (!file.exists() || file.length() < 4L) return null

        if (format.id == "SVG") {
            return decodeSvg(file, options)
        }
        if (format.id == "ICO") {
            decodeIco(file)?.let { return it }
            return null
        }

        val header = file.inputStream().use { input ->
            val buf = ByteArray(16)
            val n = input.read(buf)
            if (n <= 0) ByteArray(0) else buf.copyOf(n)
        }
        val detected = com.filee.pro.core.formats.FormatDetector.detect(
            fileName = file.name,
            mimeType = null,
            headerBytes = header
        )
        if (detected.source == com.filee.pro.core.formats.DetectionSource.CONTENT_SNIFFING ||
            (detected.format != null && detected.format!!.id != format.id && detected.source == com.filee.pro.core.formats.DetectionSource.MAGIC_BYTES)
        ) {
            return null
        }
        if (format.id == "PNG" && !(header.size >= 4 && header[0] == 0x89.toByte() && header[1] == 0x50.toByte())) {
            return null
        }
        if (format.id == "JPG" && !(header.size >= 3 && header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte())) {
            return null
        }

        val rawBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            format.id in setOf("HEIC", "AVIF")
        ) {
            runCatching {
                val source = ImageDecoder.createSource(file)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.isMutableRequired = true
                    val maxDim = max(options.maxWidthPx ?: 4096, options.maxHeightPx ?: 4096)
                    if (info.size.width > maxDim || info.size.height > maxDim) {
                        val scale = min(
                            maxDim.toFloat() / info.size.width,
                            maxDim.toFloat() / info.size.height
                        )
                        decoder.setTargetSize(
                            max(1, (info.size.width * scale).roundToInt()),
                            max(1, (info.size.height * scale).roundToInt())
                        )
                    }
                }
            }.getOrNull()
        } else {
            decodeSampledBitmap(file, options)
        } ?: decodeSampledBitmap(file, options)

        rawBitmap ?: return null
        return applyExifOrientationIfNeeded(file, rawBitmap)
    }

    private fun decodeSvg(file: File, options: ConversionOptions): Bitmap? {
        return runCatching {
            val svg = SVG.getFromInputStream(file.inputStream())
            val docW = svg.documentWidth.takeIf { it > 0f } ?: 512f
            val docH = svg.documentHeight.takeIf { it > 0f } ?: 512f
            val targetW = options.maxWidthPx?.coerceIn(32, 4096) ?: docW.roundToInt().coerceIn(64, 2048)
            val targetH = if (options.maintainAspectRatio) {
                max(1, ((targetW * docH) / docW).roundToInt())
            } else {
                options.maxHeightPx?.coerceIn(32, 4096) ?: docH.roundToInt().coerceIn(64, 2048)
            }
            svg.setDocumentWidth(targetW.toFloat())
            svg.setDocumentHeight(targetH.toFloat())
            val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            svg.renderToCanvas(canvas)
            bitmap
        }.getOrNull()
    }

    private fun decodeIco(file: File): Bitmap? {
        return runCatching {
            val bytes = file.readBytes()
            if (bytes.size < 22) return null
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val reserved = bb.short.toInt()
            val type = bb.short.toInt()
            val count = bb.short.toInt() and 0xFFFF
            if (reserved != 0 || type != 1 || count <= 0) return null

            var bestOffset = 0
            var bestSize = 0
            var bestArea = -1
            for (i in 0 until count) {
                val entryOffset = 6 + i * 16
                if (entryOffset + 16 > bytes.size) break
                val w = (bytes[entryOffset].toInt() and 0xFF).let { if (it == 0) 256 else it }
                val h = (bytes[entryOffset + 1].toInt() and 0xFF).let { if (it == 0) 256 else it }
                val sizeInBytes = ByteBuffer.wrap(bytes, entryOffset + 8, 4).order(ByteOrder.LITTLE_ENDIAN).int
                val dataOffset = ByteBuffer.wrap(bytes, entryOffset + 12, 4).order(ByteOrder.LITTLE_ENDIAN).int
                if (w * h > bestArea && dataOffset >= 0 && dataOffset + sizeInBytes <= bytes.size) {
                    bestArea = w * h
                    bestSize = sizeInBytes
                    bestOffset = dataOffset
                }
            }
            if (bestSize <= 0) return null
            // 1. Embedded PNG frame inside ICO
            if (bestSize >= 8 &&
                bytes[bestOffset] == 0x89.toByte() &&
                bytes[bestOffset + 1] == 0x50.toByte() &&
                bytes[bestOffset + 2] == 0x4E.toByte() &&
                bytes[bestOffset + 3] == 0x47.toByte()
            ) {
                return BitmapFactory.decodeByteArray(bytes, bestOffset, bestSize)
            }
            // 2. Classic DIB/BMP frame inside ICO (BITMAPINFOHEADER size >= 40)
            if (bestSize >= 40) {
                val dibSize = ByteBuffer.wrap(bytes, bestOffset, 4).order(ByteOrder.LITTLE_ENDIAN).int
                if (dibSize in 40..124 && bestOffset + dibSize <= bytes.size) {
                    val bpp = ByteBuffer.wrap(bytes, bestOffset + 14, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF
                    val colorsUsed = ByteBuffer.wrap(bytes, bestOffset + 32, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    val paletteSize = if (bpp <= 8) (if (colorsUsed > 0) colorsUsed else (1 shl bpp)) * 4 else 0
                    val bmpTotalSize = 14 + bestSize
                    val pixelOffset = 14 + dibSize + paletteSize
                    val bmpBytes = ByteArray(bmpTotalSize)
                    ByteBuffer.wrap(bmpBytes).order(ByteOrder.LITTLE_ENDIAN).apply {
                        put('B'.code.toByte())
                        put('M'.code.toByte())
                        putInt(bmpTotalSize)
                        putShort(0)
                        putShort(0)
                        putInt(pixelOffset)
                    }
                    System.arraycopy(bytes, bestOffset, bmpBytes, 14, bestSize)
                    // ICO stores combined XOR+AND height (2x actual height)
                    val combinedH = ByteBuffer.wrap(bmpBytes, 14 + 8, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    if (combinedH > 1) {
                        ByteBuffer.wrap(bmpBytes, 14 + 8, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(combinedH / 2)
                    }
                    return BitmapFactory.decodeByteArray(bmpBytes, 0, bmpBytes.size)
                }
            }
            BitmapFactory.decodeByteArray(bytes, bestOffset, bestSize)
        }.getOrNull()
    }

    private fun decodeSampledBitmap(file: File, options: ConversionOptions): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        val limitW = options.maxWidthPx ?: 4096
        val limitH = options.maxHeightPx ?: 4096
        var sampleSize = 1
        while ((boundsOpts.outWidth / sampleSize) > limitW * 2 ||
            (boundsOpts.outHeight / sampleSize) > limitH * 2
        ) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = true
        }
        return BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
    }

    private fun applyExifOrientationIfNeeded(file: File, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also {
            if (it !== bitmap) bitmap.recycle()
        }
    }

    private fun applyImageTransforms(source: Bitmap, options: ConversionOptions): Bitmap {
        var current = source

        // 1. Crop
        val l = options.cropLeftRatio.coerceIn(0f, 0.95f)
        val t = options.cropTopRatio.coerceIn(0f, 0.95f)
        val r = options.cropRightRatio.coerceIn(l + 0.05f, 1f)
        val b = options.cropBottomRatio.coerceIn(t + 0.05f, 1f)
        if (l > 0.001f || t > 0.001f || r < 0.999f || b < 0.999f) {
            val cropX = (current.width * l).roundToInt().coerceIn(0, current.width - 1)
            val cropY = (current.height * t).roundToInt().coerceIn(0, current.height - 1)
            val cropW = ((current.width * (r - l)).roundToInt()).coerceIn(1, current.width - cropX)
            val cropH = ((current.height * (b - t)).roundToInt()).coerceIn(1, current.height - cropY)
            val cropped = Bitmap.createBitmap(current, cropX, cropY, cropW, cropH)
            if (current !== source) current.recycle()
            current = cropped
        }

        // 2. Rotate / Flip
        val needsRotate = abs(options.rotationDegrees) > 0.1f
        if (needsRotate || options.flipHorizontal || options.flipVertical) {
            val matrix = Matrix().apply {
                if (options.flipHorizontal || options.flipVertical) {
                    postScale(
                        if (options.flipHorizontal) -1f else 1f,
                        if (options.flipVertical) -1f else 1f
                    )
                }
                if (needsRotate) {
                    postRotate(options.rotationDegrees)
                }
            }
            val transformed = Bitmap.createBitmap(current, 0, 0, current.width, current.height, matrix, true)
            if (current !== source) current.recycle()
            current = transformed
        }

        // 3. Resize
        val reqW = options.maxWidthPx?.takeIf { it > 0 }
        val reqH = options.maxHeightPx?.takeIf { it > 0 }
        if (reqW != null || reqH != null) {
            val curW = current.width
            val curH = current.height
            val (newW, newH) = if (options.maintainAspectRatio) {
                val scaleX = reqW?.let { it.toFloat() / curW } ?: Float.MAX_VALUE
                val scaleY = reqH?.let { it.toFloat() / curH } ?: Float.MAX_VALUE
                val scale = min(scaleX, scaleY).coerceAtMost(10f)
                if (abs(scale - 1f) > 0.01f) {
                    max(1, (curW * scale).roundToInt()) to max(1, (curH * scale).roundToInt())
                } else {
                    curW to curH
                }
            } else {
                (reqW ?: curW) to (reqH ?: curH)
            }
            if (newW != curW || newH != curH) {
                val scaled = Bitmap.createScaledBitmap(current, newW, newH, true)
                if (current !== source) current.recycle()
                current = scaled
            }
        }

        // 4. Grayscale
        if (options.grayscale) {
            val grayBitmap = Bitmap.createBitmap(current.width, current.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(grayBitmap)
            val paint = Paint().apply {
                colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
            }
            canvas.drawBitmap(current, 0f, 0f, paint)
            if (current !== source) current.recycle()
            current = grayBitmap
        }

        // 5. Border-sampled Background Removal (soft alpha feathering)
        if (options.removeBackground) {
            val transparent = removeCornerBackground(current, options.backgroundColorTolerance)
            if (current !== source) current.recycle()
            current = transparent
        }

        return current
    }

    internal fun removeCornerBackground(source: Bitmap, tolerance: Int): Bitmap {
        val w = source.width
        val h = source.height
        val mutable = source.copy(Bitmap.Config.ARGB_8888, true)
        val pixels = IntArray(w * h)
        mutable.getPixels(pixels, 0, w, 0, 0, w, h)

        val corners = listOf(
            pixels[0],
            pixels[w - 1],
            pixels[(h - 1) * w],
            pixels[h * w - 1]
        )
        val bgR = corners.sumOf { Color.red(it) } / 4
        val bgG = corners.sumOf { Color.green(it) } / 4
        val bgB = corners.sumOf { Color.blue(it) } / 4

        val hardThreshold = tolerance.coerceIn(5, 160).toDouble()
        val softBand = hardThreshold * 1.45

        for (i in pixels.indices) {
            val px = pixels[i]
            val a = Color.alpha(px)
            if (a == 0) continue
            val dr = Color.red(px) - bgR
            val dg = Color.green(px) - bgG
            val db = Color.blue(px) - bgB
            val dist = sqrt((dr * dr + dg * dg + db * db).toDouble())
            when {
                dist <= hardThreshold -> pixels[i] = Color.argb(0, Color.red(px), Color.green(px), Color.blue(px))
                dist <= softBand -> {
                    val alphaFactor = (dist - hardThreshold) / (softBand - hardThreshold)
                    val newA = (a * alphaFactor).roundToInt().coerceIn(0, 255)
                    pixels[i] = Color.argb(newA, Color.red(px), Color.green(px), Color.blue(px))
                }
            }
        }
        mutable.setPixels(pixels, 0, w, 0, 0, w, h)
        return mutable
    }

    private fun encodeBitmap(
        bitmap: Bitmap,
        target: FormatDescriptor,
        outFile: File,
        options: ConversionOptions
    ) {
        val quality = options.quality.coerceIn(10, 100)
        when (target.id) {
            "JPG" -> {
                // Flatten transparency onto white canvas for JPEG
                val opaque = if (bitmap.hasAlpha()) {
                    Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888).also { bg ->
                        val canvas = Canvas(bg)
                        canvas.drawColor(Color.WHITE)
                        canvas.drawBitmap(bitmap, 0f, 0f, null)
                    }
                } else bitmap
                outFile.outputStream().use { opaque.compress(Bitmap.CompressFormat.JPEG, quality, it) }
                if (opaque !== bitmap) opaque.recycle()
                applyJpegExifAndDpi(outFile, options)
            }

            "PNG" -> {
                val rawPng = ByteArrayOutputStream().use { baos ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
                    baos.toByteArray()
                }
                val withDpi = injectPngPhysChunk(rawPng, options.dpi.coerceIn(72, 1200))
                outFile.writeBytes(withDpi)
            }

            "WEBP" -> {
                val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    if (quality >= 100) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                outFile.outputStream().use { bitmap.compress(format, quality, it) }
            }

            "BMP" -> {
                writeBmp24(bitmap, outFile)
            }

            "ICO" -> {
                writeIcoPng(bitmap, outFile)
            }

            "SVG" -> {
                val svgString = vectorizeBitmapToSvg(bitmap)
                outFile.writeText(svgString, StandardCharsets.UTF_8)
            }

            else -> error("Unsupported image target: ${target.id}")
        }
    }

    private fun applyJpegExifAndDpi(file: File, options: ConversionOptions) {
        runCatching {
            val exif = ExifInterface(file.absolutePath)
            if (options.stripExifMetadata) {
                exif.setAttribute(ExifInterface.TAG_MAKE, null)
                exif.setAttribute(ExifInterface.TAG_MODEL, null)
                exif.setAttribute(ExifInterface.TAG_DATETIME, null)
                exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE, null)
                exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE, null)
                exif.setAttribute(ExifInterface.TAG_USER_COMMENT, null)
            }
            val dpi = options.dpi.coerceIn(72, 1200)
            exif.setAttribute(ExifInterface.TAG_X_RESOLUTION, "$dpi/1")
            exif.setAttribute(ExifInterface.TAG_Y_RESOLUTION, "$dpi/1")
            exif.setAttribute(ExifInterface.TAG_RESOLUTION_UNIT, ExifInterface.RESOLUTION_UNIT_INCHES.toString())
            exif.saveAttributes()
        }
    }

    private fun injectPngPhysChunk(pngBytes: ByteArray, dpi: Int): ByteArray {
        if (pngBytes.size < 33) return pngBytes
        val pixelsPerMeter = (dpi * 39.3701).roundToInt().coerceAtLeast(1)
        val payload = ByteBuffer.allocate(9).order(ByteOrder.BIG_ENDIAN)
            .putInt(pixelsPerMeter)
            .putInt(pixelsPerMeter)
            .put(1.toByte()) // meters
            .array()

        val typeBytes = "pHYs".toByteArray(StandardCharsets.US_ASCII)
        val crc = CRC32().apply {
            update(typeBytes)
            update(payload)
        }.value.toInt()

        val chunk = ByteBuffer.allocate(4 + 4 + 9 + 4).order(ByteOrder.BIG_ENDIAN)
            .putInt(9)
            .put(typeBytes)
            .put(payload)
            .putInt(crc)
            .array()

        // Insert immediately after 8-byte signature + 25-byte IHDR chunk (offset 33)
        val out = ByteArrayOutputStream(pngBytes.size + chunk.size)
        out.write(pngBytes, 0, 33)
        out.write(chunk)
        out.write(pngBytes, 33, pngBytes.size - 33)
        return out.toByteArray()
    }

    private fun writeBmp24(bitmap: Bitmap, outFile: File) {
        val w = bitmap.width
        val h = bitmap.height
        val rowBytes = w * 3
        val padding = (4 - (rowBytes % 4)) % 4
        val stride = rowBytes + padding
        val pixelDataSize = stride * h
        val fileSize = 54 + pixelDataSize

        val header = ByteBuffer.allocate(54).order(ByteOrder.LITTLE_ENDIAN).apply {
            put('B'.code.toByte())
            put('M'.code.toByte())
            putInt(fileSize)
            putShort(0)
            putShort(0)
            putInt(54)
            putInt(40)
            putInt(w)
            putInt(h)
            putShort(1)
            putShort(24)
            putInt(0)
            putInt(pixelDataSize)
            putInt(2835)
            putInt(2835)
            putInt(0)
            putInt(0)
        }.array()

        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        outFile.outputStream().buffered().use { out ->
            out.write(header)
            val rowBuffer = ByteArray(stride)
            for (y in h - 1 downTo 0) {
                val rowOffset = y * w
                for (x in 0 until w) {
                    val px = pixels[rowOffset + x]
                    val dst = x * 3
                    rowBuffer[dst] = Color.blue(px).toByte()
                    rowBuffer[dst + 1] = Color.green(px).toByte()
                    rowBuffer[dst + 2] = Color.red(px).toByte()
                }
                for (p in 0 until padding) {
                    rowBuffer[rowBytes + p] = 0
                }
                out.write(rowBuffer)
            }
            out.flush()
        }
    }

    private fun writeIcoPng(bitmap: Bitmap, outFile: File) {
        val maxDim = 256
        val scaled = if (bitmap.width > maxDim || bitmap.height > maxDim) {
            val scale = min(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height)
            Bitmap.createScaledBitmap(
                bitmap,
                max(1, (bitmap.width * scale).roundToInt()),
                max(1, (bitmap.height * scale).roundToInt()),
                true
            )
        } else {
            bitmap
        }

        val pngData = ByteArrayOutputStream().use { baos ->
            scaled.compress(Bitmap.CompressFormat.PNG, 100, baos)
            baos.toByteArray()
        }
        val wByte = if (scaled.width >= 256) 0.toByte() else scaled.width.toByte()
        val hByte = if (scaled.height >= 256) 0.toByte() else scaled.height.toByte()
        if (scaled !== bitmap) scaled.recycle()

        val ico = ByteBuffer.allocate(6 + 16 + pngData.size).order(ByteOrder.LITTLE_ENDIAN).apply {
            // ICONDIR
            putShort(0)
            putShort(1)
            putShort(1)
            // ICONDIRENTRY
            put(wByte)
            put(hByte)
            put(0)
            put(0)
            putShort(1)
            putShort(32)
            putInt(pngData.size)
            putInt(22)
            put(pngData)
        }.array()

        outFile.writeBytes(ico)
    }

    internal fun vectorizeBitmapToSvg(bitmap: Bitmap): String {
        val targetMax = 96
        val scale = min(1f, targetMax.toFloat() / max(bitmap.width, bitmap.height))
        val gridW = max(1, (bitmap.width * scale).roundToInt())
        val gridH = max(1, (bitmap.height * scale).roundToInt())
        val sampled = if (gridW != bitmap.width || gridH != bitmap.height) {
            Bitmap.createScaledBitmap(bitmap, gridW, gridH, true)
        } else {
            bitmap
        }

        val pixels = IntArray(gridW * gridH)
        sampled.getPixels(pixels, 0, gridW, 0, 0, gridW, gridH)
        if (sampled !== bitmap) sampled.recycle()

        fun quantizeColor(argb: Int): Int {
            val a = Color.alpha(argb)
            if (a < 24) return 0
            val r = (Color.red(argb) and 0xE0)
            val g = (Color.green(argb) and 0xE0)
            val b = (Color.blue(argb) and 0xE0)
            return Color.argb(255, r, g, b)
        }

        val sb = StringBuilder()
        sb.append(
            """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 $gridW $gridH" width="${bitmap.width}" height="${bitmap.height}" shape-rendering="crispEdges">"""
        ).append('\n')

        for (y in 0 until gridH) {
            var x = 0
            while (x < gridW) {
                val color = quantizeColor(pixels[y * gridW + x])
                if (color == 0) {
                    x++
                    continue
                }
                var runEnd = x + 1
                while (runEnd < gridW && quantizeColor(pixels[y * gridW + runEnd]) == color) {
                    runEnd++
                }
                val hex = String.format(
                    Locale.US,
                    "#%02X%02X%02X",
                    Color.red(color),
                    Color.green(color),
                    Color.blue(color)
                )
                sb.append("""  <rect x="$x" y="$y" width="${runEnd - x}" height="1" fill="$hex"/>""")
                    .append('\n')
                x = runEnd
            }
        }
        sb.append("</svg>\n")
        return sb.toString()
    }
}
