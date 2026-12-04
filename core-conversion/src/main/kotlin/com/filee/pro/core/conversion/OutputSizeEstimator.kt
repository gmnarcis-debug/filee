package com.filee.pro.core.conversion

import com.filee.pro.core.engineapi.ArchiveOperation
import com.filee.pro.core.engineapi.ConversionOptions
import com.filee.pro.core.engineapi.PdfOperation
import com.filee.pro.core.formats.FormatCategory
import com.filee.pro.core.formats.FormatDescriptor
import kotlin.math.roundToLong

data class OutputSizeEstimate(
    val minBytes: Long,
    val maxBytes: Long,
    val noteFa: String
)

object OutputSizeEstimator {

    fun estimate(
        inputs: List<Pair<FormatDescriptor?, Long>>,
        targetFormat: FormatDescriptor,
        options: ConversionOptions,
        combineIntoSingle: Boolean
    ): OutputSizeEstimate {
        if (inputs.isEmpty()) {
            return OutputSizeEstimate(
                minBytes = 0L,
                maxBytes = 0L,
                noteFa = "برآورد حجم پس از انتخاب فایل محاسبه می‌شود."
            )
        }

        val totalInputBytes = inputs.sumOf { it.second.coerceAtLeast(0L) }
        val primarySource = inputs.firstOrNull()?.first

        if (totalInputBytes == 0L) {
            return OutputSizeEstimate(
                minBytes = 0L,
                maxBytes = 0L,
                noteFa = "حجم فایل ورودی صفر بایت است."
            )
        }

        if (combineIntoSingle && inputs.size > 1 && targetFormat.id == "PDF") {
            val scale = if (options.compressPdfImages) 0.72 else 0.98
            return rangeAround(
                base = (totalInputBytes * scale).roundToLong().coerceAtLeast(1024L),
                lowFactor = 0.75,
                highFactor = 1.25,
                noteFa = "تخمین تقریبی ادغام چند فایل در یک PDF"
            )
        }

        if (combineIntoSingle && inputs.size > 1 &&
            (targetFormat.category == FormatCategory.ARCHIVE || targetFormat.id == "JAR")
        ) {
            return estimateArchive(totalInputBytes, options, notePrefix = "بایگانی تجمیعی")
        }

        val (minB, maxB, note) = when (targetFormat.category) {
            FormatCategory.IMAGE, FormatCategory.VECTOR -> estimateImage(
                totalInputBytes = totalInputBytes,
                sourceFormat = primarySource,
                targetFormat = targetFormat,
                options = options
            )
            FormatCategory.DOCUMENT,
            FormatCategory.SPREADSHEET,
            FormatCategory.PRESENTATION,
            FormatCategory.MARKUP -> if (targetFormat.id == "PDF") {
                estimatePdf(totalInputBytes, primarySource, options)
            } else {
                Triple(
                    (totalInputBytes * 0.40).roundToLong().coerceAtLeast(256L),
                    (totalInputBytes * 1.45).roundToLong().coerceAtLeast(512L),
                    "حجم خروجی سند به ساختار و فونت‌های متن بستگی دارد."
                )
            }
            FormatCategory.VIDEO -> estimateVideo(totalInputBytes, options)
            FormatCategory.AUDIO -> estimateAudio(totalInputBytes, primarySource, targetFormat, options)
            FormatCategory.ARCHIVE,
            FormatCategory.PACKAGE_DISK -> {
                val est = estimateArchive(totalInputBytes, options, notePrefix = "فشرده‌سازی بایگانی")
                Triple(est.minBytes, est.maxBytes, est.noteFa)
            }
            FormatCategory.DATA,
            FormatCategory.SUBTITLE,
            FormatCategory.EBOOK,
            FormatCategory.GEOSPATIAL,
            FormatCategory.CODE_CONFIG -> Triple(
                (totalInputBytes * 0.65).roundToLong().coerceAtLeast(128L),
                (totalInputBytes * 1.35).roundToLong().coerceAtLeast(256L),
                "تخمین بر اساس تبدیل ساختاری متن و متادیتا"
            )
            FormatCategory.CAD,
            FormatCategory.MODEL_3D,
            FormatCategory.FONT -> Triple(
                (totalInputBytes * 0.50).roundToLong().coerceAtLeast(512L),
                (totalInputBytes * 1.50).roundToLong().coerceAtLeast(1024L),
                "حجم نهایی به پیچیدگی هندسه یا تعداد گلیف‌ها وابسته است."
            )
        }

        val safeMin = minB.coerceAtLeast(64L)
        val safeMax = maxB.coerceAtLeast(safeMin)
        return OutputSizeEstimate(minBytes = safeMin, maxBytes = safeMax, noteFa = note)
    }

    private fun estimateImage(
        totalInputBytes: Long,
        sourceFormat: FormatDescriptor?,
        targetFormat: FormatDescriptor,
        options: ConversionOptions
    ): Triple<Long, Long, String> {
        val resizeFactor = when (options.maxWidthPx) {
            null -> 1.0
            in 1..850 -> 0.42
            in 851..1200 -> 0.62
            else -> 0.85
        }
        val cropAreaFactor = (
            (options.cropRightRatio - options.cropLeftRatio).coerceIn(0.1f, 1f) *
                (options.cropBottomRatio - options.cropTopRatio).coerceIn(0.1f, 1f)
            ).toDouble()

        val qFactor = (options.quality.coerceIn(10, 100) / 100.0)
        return when (targetFormat.id) {
            "BMP" -> Triple(
                (totalInputBytes * resizeFactor * cropAreaFactor * 2.2).roundToLong(),
                (totalInputBytes * resizeFactor * cropAreaFactor * 4.5).roundToLong(),
                "فرمت BMP بدون فشرده‌سازی است و معمولاً حجم بیشتری دارد."
            )
            "SVG" -> Triple(
                (totalInputBytes * 0.25).roundToLong(),
                (totalInputBytes * 1.25).roundToLong(),
                "حجم SVG به تعداد مسیرهای برداری بستگی دارد."
            )
            "PNG", "ICO" -> {
                val baseFactor = if (sourceFormat?.id in setOf("JPG", "WEBP")) 1.35 else 0.92
                val est = (totalInputBytes * baseFactor * resizeFactor * cropAreaFactor).roundToLong()
                Triple(
                    (est * 0.70).roundToLong(),
                    (est * 1.25).roundToLong(),
                    "خروجی بدون افت کیفیت (Lossless)؛ تغییر ابعاد بیشترین اثر را روی حجم دارد."
                )
            }
            "WEBP" -> {
                val factor = (0.28 + 0.55 * qFactor) * resizeFactor * cropAreaFactor
                val est = (totalInputBytes * factor).roundToLong()
                Triple(
                    (est * 0.72).roundToLong(),
                    (est * 1.18).roundToLong(),
                    "برآورد WebP متناسب با کیفیت و تغییر ابعاد انتخاب‌شده"
                )
            }
            else -> {
                val factor = (0.32 + 0.65 * qFactor) * resizeFactor * cropAreaFactor
                val est = (totalInputBytes * factor).roundToLong()
                Triple(
                    (est * 0.72).roundToLong(),
                    (est * 1.20).roundToLong(),
                    "تخمین بر اساس ضریب کیفیت و تغییر اندازه تصویر"
                )
            }
        }
    }

    private fun estimatePdf(
        totalInputBytes: Long,
        sourceFormat: FormatDescriptor?,
        options: ConversionOptions
    ): Triple<Long, Long, String> {
        return when {
            sourceFormat?.id == "PDF" && options.pdfOperation == PdfOperation.SPLIT_PAGES -> Triple(
                (totalInputBytes * 0.20).roundToLong(),
                (totalInputBytes * 0.85).roundToLong(),
                "حجم بر اساس محدوده صفحات انتخابی کاهش می‌یابد."
            )
            sourceFormat?.id == "PDF" && options.pdfOperation == PdfOperation.ROTATE_90 -> Triple(
                (totalInputBytes * 0.92).roundToLong(),
                (totalInputBytes * 1.08).roundToLong(),
                "چرخش متادیتای صفحه تقریباً هم‌حجم فایل اصلی است."
            )
            sourceFormat?.id == "PDF" && options.compressPdfImages -> Triple(
                (totalInputBytes * 0.45).roundToLong(),
                (totalInputBytes * 0.95).roundToLong(),
                "در صورت عدم کاهش حجم، فایل اصلی حفظ خواهد شد."
            )
            sourceFormat?.category == FormatCategory.IMAGE -> Triple(
                (totalInputBytes * 0.70).roundToLong(),
                (totalInputBytes * 1.25).roundToLong(),
                "بسته‌بندی تصویر در قالب صفحه PDF"
            )
            else -> Triple(
                (totalInputBytes * 0.75).roundToLong(),
                (totalInputBytes * 1.20).roundToLong(),
                "برآورد تقریبی تولید سند PDF"
            )
        }
    }

    private fun estimateVideo(
        totalInputBytes: Long,
        options: ConversionOptions
    ): Triple<Long, Long, String> {
        val heightFactor = when (options.targetVideoHeightPx) {
            480 -> 0.45
            720 -> 0.70
            1080 -> 0.95
            else -> 0.92
        }
        val audioFactor = if (options.preserveAudio) 1.0 else 0.88
        val est = (totalInputBytes * heightFactor * audioFactor).roundToLong()
        return Triple(
            (est * 0.70).roundToLong(),
            (est * 1.25).roundToLong(),
            "حجم نهایی ویدیو به نرخ بیت و مدت‌زمان کلیپ وابسته است."
        )
    }

    private fun estimateAudio(
        totalInputBytes: Long,
        sourceFormat: FormatDescriptor?,
        targetFormat: FormatDescriptor,
        options: ConversionOptions
    ): Triple<Long, Long, String> {
        return when {
            targetFormat.id == "WAV" && sourceFormat?.id != "WAV" -> Triple(
                (totalInputBytes * 3.5).roundToLong(),
                (totalInputBytes * 8.5).roundToLong(),
                "فرمت WAV غیرفشرده (PCM) است و حجم بیشتری نسبت به صدای فشرده دارد."
            )
            sourceFormat?.category == FormatCategory.VIDEO -> Triple(
                (totalInputBytes * 0.08).roundToLong(),
                (totalInputBytes * 0.22).roundToLong(),
                "استخراج جریان صدا معمولاً حجم بسیار کمتری از فایل ویدیو دارد."
            )
            else -> {
                val bitrateScale = (options.audioBitrateKbps.coerceIn(64, 320) / 192.0)
                val est = (totalInputBytes * bitrateScale).roundToLong()
                Triple(
                    (est * 0.75).roundToLong(),
                    (est * 1.25).roundToLong(),
                    "تخمین بر اساس نرخ بیت صدای خروجی"
                )
            }
        }
    }

    private fun estimateArchive(
        totalInputBytes: Long,
        options: ConversionOptions,
        notePrefix: String
    ): OutputSizeEstimate {
        if (options.archiveOperation == ArchiveOperation.EXTRACT_ARCHIVE) {
            return OutputSizeEstimate(
                minBytes = (totalInputBytes * 1.05).roundToLong().coerceAtLeast(128L),
                maxBytes = (totalInputBytes * 2.80).roundToLong().coerceAtLeast(256L),
                noteFa = "استخراج بایگانی بسته به نرخ فشردگی اولیه حجم بیشتری دارد."
            )
        }
        val level = options.compressionLevel.coerceIn(1, 9)
        val ratio = 0.92 - ((level - 1) * 0.045)
        return rangeAround(
            base = (totalInputBytes * ratio).roundToLong().coerceAtLeast(256L),
            lowFactor = 0.65,
            highFactor = 1.15,
            noteFa = "$notePrefix با سطح فشرده‌سازی $level"
        )
    }

    private fun rangeAround(
        base: Long,
        lowFactor: Double,
        highFactor: Double,
        noteFa: String
    ): OutputSizeEstimate {
        val minB = (base * lowFactor).roundToLong().coerceAtLeast(64L)
        val maxB = (base * highFactor).roundToLong().coerceAtLeast(minB)
        return OutputSizeEstimate(minBytes = minB, maxBytes = maxB, noteFa = noteFa)
    }
}
