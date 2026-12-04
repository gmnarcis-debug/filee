package com.filee.pro.core.formats

import java.util.Locale

object EngineIds {
    const val IMAGE: String = "engine-image"
    const val PDF: String = "engine-pdf"
    const val MEDIA: String = "engine-media"
    const val DOCUMENTS: String = "engine-documents"
    const val ARCHIVE: String = "engine-archive"
    const val DATA: String = "engine-data"
    const val EBOOK: String = "engine-ebook"
    const val CAD3D: String = "engine-cad3d"
    const val UNSUPPORTED: String = "unsupported-desktop-only"
}

object FormatRegistry {

    val allFormats: List<FormatDescriptor> = listOf(
        // 1. IMAGE
        FormatDescriptor(
            id = "JPG",
            extension = "jpg",
            aliases = listOf("jpeg", "jpe"),
            category = FormatCategory.IMAGE,
            displayNameFa = "تصویر JPEG",
            mimeTypes = listOf("image/jpeg"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.IMAGE
        ),
        FormatDescriptor(
            id = "PNG",
            extension = "png",
            category = FormatCategory.IMAGE,
            displayNameFa = "تصویر PNG (شفاف)",
            mimeTypes = listOf("image/png"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.IMAGE
        ),
        FormatDescriptor(
            id = "WEBP",
            extension = "webp",
            category = FormatCategory.IMAGE,
            displayNameFa = "تصویر WebP",
            mimeTypes = listOf("image/webp"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.IMAGE
        ),
        FormatDescriptor(
            id = "BMP",
            extension = "bmp",
            aliases = listOf("dib"),
            category = FormatCategory.IMAGE,
            displayNameFa = "تصویر BMP",
            mimeTypes = listOf("image/bmp", "image/x-ms-bmp"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.IMAGE
        ),
        FormatDescriptor(
            id = "ICO",
            extension = "ico",
            category = FormatCategory.IMAGE,
            displayNameFa = "آیکون ICO",
            mimeTypes = listOf("image/x-icon", "image/vnd.microsoft.icon"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.IMAGE
        ),
        FormatDescriptor(
            id = "GIF",
            extension = "gif",
            category = FormatCategory.IMAGE,
            displayNameFa = "تصویر GIF",
            mimeTypes = listOf("image/gif"),
            canRead = true,
            canWrite = false,
            supportLevel = SupportLevel.READ_ONLY,
            engineId = EngineIds.IMAGE,
            noteFa = "خواندن و تبدیل به سایر تصاویر و PDF پشتیبانی می‌شود"
        ),
        FormatDescriptor(
            id = "HEIC",
            extension = "heic",
            aliases = listOf("heif"),
            category = FormatCategory.IMAGE,
            displayNameFa = "تصویر HEIC / HEIF",
            mimeTypes = listOf("image/heic", "image/heif"),
            canRead = true,
            canWrite = false,
            supportLevel = SupportLevel.HARDWARE_DEPENDENT,
            engineId = EngineIds.IMAGE,
            noteFa = "رمزگشایی توسط ImageDecoder اندروید ۹+؛ تبدیل به JPG/PNG/WEBP/PDF"
        ),
        FormatDescriptor(
            id = "AVIF",
            extension = "avif",
            category = FormatCategory.IMAGE,
            displayNameFa = "تصویر AVIF",
            mimeTypes = listOf("image/avif"),
            canRead = true,
            canWrite = false,
            supportLevel = SupportLevel.HARDWARE_DEPENDENT,
            engineId = EngineIds.IMAGE,
            noteFa = "وابسته به پشتیبانی کدک AV1 در نسخه اندروید دستگاه"
        ),

        // 2. DOCUMENT
        FormatDescriptor(
            id = "PDF",
            extension = "pdf",
            category = FormatCategory.DOCUMENT,
            displayNameFa = "سند PDF",
            mimeTypes = listOf("application/pdf"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.PDF
        ),
        FormatDescriptor(
            id = "DOCX",
            extension = "docx",
            category = FormatCategory.DOCUMENT,
            displayNameFa = "سند Word (DOCX)",
            mimeTypes = listOf("application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.DOCUMENTS,
            noteFa = "خواندن و ساخت سند استاندارد OOXML؛ چیدمان‌های پیچیده جدول/تصویر ساده‌سازی می‌شوند"
        ),
        FormatDescriptor(
            id = "TXT",
            extension = "txt",
            aliases = listOf("text", "log"),
            category = FormatCategory.DOCUMENT,
            displayNameFa = "متن ساده (TXT)",
            mimeTypes = listOf("text/plain"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.DOCUMENTS
        ),
        FormatDescriptor(
            id = "RTF",
            extension = "rtf",
            category = FormatCategory.DOCUMENT,
            displayNameFa = "متن قالب‌بندی‌شده (RTF)",
            mimeTypes = listOf("application/rtf", "text/rtf"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.DOCUMENTS
        ),
        FormatDescriptor(
            id = "DOC",
            extension = "doc",
            category = FormatCategory.DOCUMENT,
            displayNameFa = "سند قدیمی Word (DOC)",
            mimeTypes = listOf("application/msword"),
            canRead = false,
            canWrite = false,
            supportLevel = SupportLevel.DESKTOP_ONLY,
            engineId = EngineIds.UNSUPPORTED,
            noteFa = "فرمت باینری قدیمی DOC نیازمند موتور LibreOffice دسکتاپ است"
        ),

        // 3. SPREADSHEET
        FormatDescriptor(
            id = "XLSX",
            extension = "xlsx",
            category = FormatCategory.SPREADSHEET,
            displayNameFa = "صفحه‌گسترده Excel (XLSX)",
            mimeTypes = listOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.DOCUMENTS
        ),
        FormatDescriptor(
            id = "CSV",
            extension = "csv",
            category = FormatCategory.SPREADSHEET,
            displayNameFa = "جدول CSV",
            mimeTypes = listOf("text/csv", "application/csv"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.DATA
        ),
        FormatDescriptor(
            id = "TSV",
            extension = "tsv",
            category = FormatCategory.SPREADSHEET,
            displayNameFa = "جدول TSV",
            mimeTypes = listOf("text/tab-separated-values"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.DATA
        ),

        // 4. PRESENTATION
        FormatDescriptor(
            id = "PPTX",
            extension = "pptx",
            category = FormatCategory.PRESENTATION,
            displayNameFa = "ارائه پاورپوینت (PPTX)",
            mimeTypes = listOf("application/vnd.openxmlformats-officedocument.presentationml.presentation"),
            canRead = true,
            canWrite = false,
            supportLevel = SupportLevel.READ_ONLY,
            engineId = EngineIds.DOCUMENTS,
            noteFa = "استخراج اسلایدها و متن به PDF، HTML، Markdown و TXT"
        ),

        // 5. VIDEO
        FormatDescriptor(
            id = "MP4",
            extension = "mp4",
            aliases = listOf("m4v"),
            category = FormatCategory.VIDEO,
            displayNameFa = "ویدیو MP4",
            mimeTypes = listOf("video/mp4"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.HARDWARE_DEPENDENT,
            engineId = EngineIds.MEDIA
        ),
        FormatDescriptor(
            id = "WEBM",
            extension = "webm",
            category = FormatCategory.VIDEO,
            displayNameFa = "ویدیو WebM",
            mimeTypes = listOf("video/webm"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.HARDWARE_DEPENDENT,
            engineId = EngineIds.MEDIA
        ),
        FormatDescriptor(
            id = "THREE_GP",
            extension = "3gp",
            category = FormatCategory.VIDEO,
            displayNameFa = "ویدیو 3GP",
            mimeTypes = listOf("video/3gpp"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.HARDWARE_DEPENDENT,
            engineId = EngineIds.MEDIA
        ),
        FormatDescriptor(
            id = "MKV",
            extension = "mkv",
            category = FormatCategory.VIDEO,
            displayNameFa = "ویدیو MKV",
            mimeTypes = listOf("video/x-matroska"),
            canRead = true,
            canWrite = false,
            supportLevel = SupportLevel.HARDWARE_DEPENDENT,
            engineId = EngineIds.MEDIA,
            noteFa = "خواندن و تبدیل به MP4/WebM، استخراج صدا و فریم"
        ),
        FormatDescriptor(
            id = "MOV",
            extension = "mov",
            category = FormatCategory.VIDEO,
            displayNameFa = "ویدیو QuickTime (MOV)",
            mimeTypes = listOf("video/quicktime"),
            canRead = true,
            canWrite = false,
            supportLevel = SupportLevel.HARDWARE_DEPENDENT,
            engineId = EngineIds.MEDIA
        ),
        FormatDescriptor(
            id = "AVI",
            extension = "avi",
            category = FormatCategory.VIDEO,
            displayNameFa = "ویدیو AVI",
            mimeTypes = listOf("video/x-msvideo"),
            canRead = true,
            canWrite = false,
            supportLevel = SupportLevel.HARDWARE_DEPENDENT,
            engineId = EngineIds.MEDIA
        ),

        // 6. AUDIO
        FormatDescriptor(
            id = "M4A",
            extension = "m4a",
            aliases = listOf("aac"),
            category = FormatCategory.AUDIO,
            displayNameFa = "صوت AAC / M4A",
            mimeTypes = listOf("audio/mp4", "audio/aac", "audio/x-m4a"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.HARDWARE_DEPENDENT,
            engineId = EngineIds.MEDIA
        ),
        FormatDescriptor(
            id = "WAV",
            extension = "wav",
            category = FormatCategory.AUDIO,
            displayNameFa = "صوت بدون افت WAV",
            mimeTypes = listOf("audio/wav", "audio/x-wav"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.MEDIA
        ),
        FormatDescriptor(
            id = "MP3",
            extension = "mp3",
            category = FormatCategory.AUDIO,
            displayNameFa = "صوت MP3",
            mimeTypes = listOf("audio/mpeg"),
            canRead = true,
            canWrite = false,
            supportLevel = SupportLevel.READ_ONLY,
            engineId = EngineIds.MEDIA,
            noteFa = "رمزگشایی کامل؛ خروجی صوتی به فرمت استاندارد M4A/AAC یا WAV انجام می‌شود"
        ),
        FormatDescriptor(
            id = "FLAC",
            extension = "flac",
            category = FormatCategory.AUDIO,
            displayNameFa = "صوت FLAC",
            mimeTypes = listOf("audio/flac"),
            canRead = true,
            canWrite = false,
            supportLevel = SupportLevel.HARDWARE_DEPENDENT,
            engineId = EngineIds.MEDIA
        ),
        FormatDescriptor(
            id = "OGG",
            extension = "ogg",
            aliases = listOf("opus", "oga"),
            category = FormatCategory.AUDIO,
            displayNameFa = "صوت OGG / Opus",
            mimeTypes = listOf("audio/ogg", "audio/opus"),
            canRead = true,
            canWrite = false,
            supportLevel = SupportLevel.HARDWARE_DEPENDENT,
            engineId = EngineIds.MEDIA
        ),

        // 7. SUBTITLE
        FormatDescriptor(
            id = "SRT",
            extension = "srt",
            category = FormatCategory.SUBTITLE,
            displayNameFa = "زیرنویس SubRip (SRT)",
            mimeTypes = listOf("application/x-subrip", "text/plain"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.MEDIA
        ),
        FormatDescriptor(
            id = "VTT",
            extension = "vtt",
            category = FormatCategory.SUBTITLE,
            displayNameFa = "زیرنویس وب WebVTT",
            mimeTypes = listOf("text/vtt"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.MEDIA
        ),
        FormatDescriptor(
            id = "ASS",
            extension = "ass",
            aliases = listOf("ssa"),
            category = FormatCategory.SUBTITLE,
            displayNameFa = "زیرنویس پیشرفته ASS/SSA",
            mimeTypes = listOf("text/x-ssa"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.MEDIA
        ),
        FormatDescriptor(
            id = "LRC",
            extension = "lrc",
            category = FormatCategory.SUBTITLE,
            displayNameFa = "متن همگام موسیقی LRC",
            mimeTypes = listOf("text/plain"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.MEDIA
        ),

        // 8. ARCHIVE
        FormatDescriptor(
            id = "ZIP",
            extension = "zip",
            category = FormatCategory.ARCHIVE,
            displayNameFa = "بایگانی ZIP",
            mimeTypes = listOf("application/zip"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.ARCHIVE
        ),
        FormatDescriptor(
            id = "TAR",
            extension = "tar",
            category = FormatCategory.ARCHIVE,
            displayNameFa = "بایگانی TAR",
            mimeTypes = listOf("application/x-tar"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.ARCHIVE
        ),
        FormatDescriptor(
            id = "TAR_GZ",
            extension = "tar.gz",
            aliases = listOf("tgz"),
            category = FormatCategory.ARCHIVE,
            displayNameFa = "بایگانی فشرده TAR.GZ",
            mimeTypes = listOf("application/gzip", "application/x-gzip"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.ARCHIVE
        ),
        FormatDescriptor(
            id = "GZ",
            extension = "gz",
            aliases = listOf("gzip"),
            category = FormatCategory.ARCHIVE,
            displayNameFa = "فایل فشرده GZIP",
            mimeTypes = listOf("application/gzip"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.ARCHIVE
        ),
        FormatDescriptor(
            id = "TAR_BZ2",
            extension = "tar.bz2",
            aliases = listOf("tbz2", "tbz"),
            category = FormatCategory.ARCHIVE,
            displayNameFa = "بایگانی TAR.BZ2",
            mimeTypes = listOf("application/x-bzip2"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.ARCHIVE
        ),
        FormatDescriptor(
            id = "TAR_XZ",
            extension = "tar.xz",
            aliases = listOf("txz"),
            category = FormatCategory.ARCHIVE,
            displayNameFa = "بایگانی TAR.XZ",
            mimeTypes = listOf("application/x-xz"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.ARCHIVE
        ),
        FormatDescriptor(
            id = "SEVEN_Z",
            extension = "7z",
            category = FormatCategory.ARCHIVE,
            displayNameFa = "بایگانی 7-Zip",
            mimeTypes = listOf("application/x-7z-compressed"),
            canRead = true,
            canWrite = false,
            supportLevel = SupportLevel.READ_ONLY,
            engineId = EngineIds.ARCHIVE,
            noteFa = "استخراج و تبدیل به ZIP/TAR/TGZ پشتیبانی می‌شود"
        ),
        FormatDescriptor(
            id = "RAR",
            extension = "rar",
            category = FormatCategory.ARCHIVE,
            displayNameFa = "بایگانی RAR",
            mimeTypes = listOf("application/vnd.rar", "application/x-rar-compressed"),
            canRead = false,
            canWrite = false,
            supportLevel = SupportLevel.DESKTOP_ONLY,
            engineId = EngineIds.UNSUPPORTED,
            noteFa = "بایگانی اختصاصی RAR نیازمند کتابخانه غیرآزاد یا دسکتاپ است"
        ),

        // 9. EBOOK
        FormatDescriptor(
            id = "EPUB",
            extension = "epub",
            category = FormatCategory.EBOOK,
            displayNameFa = "کتاب الکترونیک EPUB",
            mimeTypes = listOf("application/epub+zip"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.EBOOK
        ),
        FormatDescriptor(
            id = "FB2",
            extension = "fb2",
            category = FormatCategory.EBOOK,
            displayNameFa = "کتاب FictionBook (FB2)",
            mimeTypes = listOf("application/x-fictionbook+xml", "text/xml"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.EBOOK
        ),
        FormatDescriptor(
            id = "CBZ",
            extension = "cbz",
            category = FormatCategory.EBOOK,
            displayNameFa = "کمیک‌بوک CBZ",
            mimeTypes = listOf("application/vnd.comicbook+zip"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.EBOOK
        ),
        FormatDescriptor(
            id = "MOBI",
            extension = "mobi",
            aliases = listOf("azw3"),
            category = FormatCategory.EBOOK,
            displayNameFa = "کتاب کیندل MOBI/AZW3",
            mimeTypes = listOf("application/x-mobipocket-ebook"),
            canRead = false,
            canWrite = false,
            supportLevel = SupportLevel.DESKTOP_ONLY,
            engineId = EngineIds.UNSUPPORTED,
            noteFa = "نیازمند موتور Calibre در نسخه دسکتاپ"
        ),

        // 10. DATA
        FormatDescriptor(
            id = "JSON",
            extension = "json",
            category = FormatCategory.DATA,
            displayNameFa = "داده JSON",
            mimeTypes = listOf("application/json"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.DATA
        ),
        FormatDescriptor(
            id = "YAML",
            extension = "yaml",
            aliases = listOf("yml"),
            category = FormatCategory.DATA,
            displayNameFa = "داده YAML",
            mimeTypes = listOf("application/x-yaml", "text/yaml"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.DATA
        ),
        FormatDescriptor(
            id = "XML",
            extension = "xml",
            category = FormatCategory.DATA,
            displayNameFa = "داده XML",
            mimeTypes = listOf("application/xml", "text/xml"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.DATA
        ),
        FormatDescriptor(
            id = "NDJSON",
            extension = "ndjson",
            aliases = listOf("jsonl"),
            category = FormatCategory.DATA,
            displayNameFa = "داده خطی NDJSON",
            mimeTypes = listOf("application/x-ndjson"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.DATA
        ),

        // 11. MARKUP
        FormatDescriptor(
            id = "MD",
            extension = "md",
            aliases = listOf("markdown"),
            category = FormatCategory.MARKUP,
            displayNameFa = "نشانه‌گذاری Markdown",
            mimeTypes = listOf("text/markdown"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.DOCUMENTS
        ),
        FormatDescriptor(
            id = "HTML",
            extension = "html",
            aliases = listOf("htm"),
            category = FormatCategory.MARKUP,
            displayNameFa = "صفحه وب HTML",
            mimeTypes = listOf("text/html"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.DOCUMENTS
        ),

        // 12. VECTOR
        FormatDescriptor(
            id = "SVG",
            extension = "svg",
            category = FormatCategory.VECTOR,
            displayNameFa = "گرافیک برداری SVG",
            mimeTypes = listOf("image/svg+xml"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.IMAGE
        ),

        // 13. CAD
        FormatDescriptor(
            id = "DXF",
            extension = "dxf",
            category = FormatCategory.CAD,
            displayNameFa = "نقشه مهندسی DXF",
            mimeTypes = listOf("image/vnd.dxf", "application/dxf"),
            canRead = true,
            canWrite = false,
            supportLevel = SupportLevel.READ_ONLY,
            engineId = EngineIds.CAD3D,
            noteFa = "پشتیبانی از DXF متنی و تبدیل به SVG، تصویر، PDF، OBJ و GeoJSON"
        ),
        FormatDescriptor(
            id = "DWG",
            extension = "dwg",
            category = FormatCategory.CAD,
            displayNameFa = "نقشه اختصاصی DWG",
            mimeTypes = listOf("image/vnd.dwg"),
            canRead = false,
            canWrite = false,
            supportLevel = SupportLevel.DESKTOP_ONLY,
            engineId = EngineIds.UNSUPPORTED,
            noteFa = "فرمت باینری اختصاصی DWG نیازمند نرم‌افزارهای دسکتاپ است"
        ),

        // 14. MODEL_3D
        FormatDescriptor(
            id = "OBJ",
            extension = "obj",
            category = FormatCategory.MODEL_3D,
            displayNameFa = "مدل سه‌بعدی OBJ",
            mimeTypes = listOf("model/obj", "text/plain"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.CAD3D
        ),
        FormatDescriptor(
            id = "STL",
            extension = "stl",
            category = FormatCategory.MODEL_3D,
            displayNameFa = "مدل پرینت سه‌بعدی STL",
            mimeTypes = listOf("model/stl"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.CAD3D
        ),
        FormatDescriptor(
            id = "PLY",
            extension = "ply",
            category = FormatCategory.MODEL_3D,
            displayNameFa = "مش سه‌بعدی PLY",
            mimeTypes = listOf("application/x-ply"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.CAD3D
        ),
        FormatDescriptor(
            id = "OFF",
            extension = "off",
            category = FormatCategory.MODEL_3D,
            displayNameFa = "مدل چندوجهی OFF",
            mimeTypes = listOf("application/x-off"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.CAD3D
        ),

        // 15. FONT
        FormatDescriptor(
            id = "TTF",
            extension = "ttf",
            category = FormatCategory.FONT,
            displayNameFa = "فونت TrueType (TTF)",
            mimeTypes = listOf("font/ttf", "application/x-font-ttf"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.CAD3D
        ),
        FormatDescriptor(
            id = "OTF",
            extension = "otf",
            category = FormatCategory.FONT,
            displayNameFa = "فونت OpenType (OTF)",
            mimeTypes = listOf("font/otf", "application/x-font-opentype"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.CAD3D
        ),
        FormatDescriptor(
            id = "WOFF",
            extension = "woff",
            category = FormatCategory.FONT,
            displayNameFa = "فونت وب WOFF1",
            mimeTypes = listOf("font/woff"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.CAD3D
        ),
        FormatDescriptor(
            id = "WOFF2",
            extension = "woff2",
            category = FormatCategory.FONT,
            displayNameFa = "فونت وب WOFF2",
            mimeTypes = listOf("font/woff2"),
            canRead = false,
            canWrite = false,
            supportLevel = SupportLevel.DESKTOP_ONLY,
            engineId = EngineIds.UNSUPPORTED,
            noteFa = "فشرده‌سازی Brotli WOFF2 نیازمند ابزار دسکتاپ است"
        ),

        // 16. GEOSPATIAL
        FormatDescriptor(
            id = "GEOJSON",
            extension = "geojson",
            category = FormatCategory.GEOSPATIAL,
            displayNameFa = "داده نقشه GeoJSON",
            mimeTypes = listOf("application/geo+json"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.DATA
        ),
        FormatDescriptor(
            id = "GPX",
            extension = "gpx",
            category = FormatCategory.GEOSPATIAL,
            displayNameFa = "مسیر GPS (GPX)",
            mimeTypes = listOf("application/gpx+xml"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.DATA
        ),
        FormatDescriptor(
            id = "KML",
            extension = "kml",
            category = FormatCategory.GEOSPATIAL,
            displayNameFa = "نقشه KML",
            mimeTypes = listOf("application/vnd.google-earth.kml+xml"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.DATA
        ),
        FormatDescriptor(
            id = "WKT",
            extension = "wkt",
            category = FormatCategory.GEOSPATIAL,
            displayNameFa = "هندسه متنی WKT",
            mimeTypes = listOf("text/plain"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.DATA
        ),

        // 17. CODE_CONFIG
        FormatDescriptor(
            id = "PROPERTIES",
            extension = "properties",
            category = FormatCategory.CODE_CONFIG,
            displayNameFa = "فایل تنظیمات Properties",
            mimeTypes = listOf("text/x-java-properties", "text/plain"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.DATA
        ),
        FormatDescriptor(
            id = "INI",
            extension = "ini",
            aliases = listOf("cfg", "conf"),
            category = FormatCategory.CODE_CONFIG,
            displayNameFa = "پیکربندی INI",
            mimeTypes = listOf("text/plain"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.DATA
        ),
        FormatDescriptor(
            id = "TOML",
            extension = "toml",
            category = FormatCategory.CODE_CONFIG,
            displayNameFa = "پیکربندی TOML",
            mimeTypes = listOf("application/toml", "text/plain"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.DATA
        ),

        // 18. PACKAGE_DISK
        FormatDescriptor(
            id = "JAR",
            extension = "jar",
            category = FormatCategory.PACKAGE_DISK,
            displayNameFa = "بسته جاوا JAR",
            mimeTypes = listOf("application/java-archive"),
            canRead = true,
            canWrite = true,
            supportLevel = SupportLevel.FULL_OFFLINE,
            engineId = EngineIds.ARCHIVE
        )
    )

    private val byIdMap: Map<String, FormatDescriptor> = allFormats.associateBy { it.id.uppercase(Locale.US) }

    private val byExtensionMap: Map<String, FormatDescriptor> = buildMap {
        for (format in allFormats) {
            for (ext in format.allExtensions) {
                put(ext.lowercase(Locale.US), format)
            }
        }
    }

    fun findById(id: String): FormatDescriptor? = byIdMap[id.uppercase(Locale.US)]

    fun findByExtension(extOrFileName: String): FormatDescriptor? {
        val cleaned = extOrFileName.trim().lowercase(Locale.US)
        val afterSlash = cleaned.substringAfterLast('/')
        if (afterSlash.endsWith(".tar.gz")) return findById("TAR_GZ")
        if (afterSlash.endsWith(".tar.bz2")) return findById("TAR_BZ2")
        if (afterSlash.endsWith(".tar.xz")) return findById("TAR_XZ")
        val ext = afterSlash.substringAfterLast('.', afterSlash)
        return byExtensionMap[ext]
    }

    fun findByMimeType(mimeType: String?): FormatDescriptor? {
        if (mimeType.isNullOrBlank()) return null
        val normalized = mimeType.substringBefore(';').trim().lowercase(Locale.US)
        if (normalized == "text/plain" || normalized == "application/octet-stream") return null
        return allFormats.firstOrNull { format ->
            format.mimeTypes.any { it.equals(normalized, ignoreCase = true) }
        }
    }

    fun byCategory(category: FormatCategory): List<FormatDescriptor> =
        allFormats.filter { it.category == category }

    fun search(query: String): List<FormatDescriptor> {
        val q = query.trim().lowercase(Locale.US)
        if (q.isEmpty()) return allFormats
        return allFormats.filter { format ->
            format.id.lowercase(Locale.US).contains(q) ||
                format.extension.lowercase(Locale.US).contains(q) ||
                format.displayNameFa.lowercase(Locale.US).contains(q) ||
                format.category.titleFa.lowercase(Locale.US).contains(q) ||
                format.aliases.any { it.lowercase(Locale.US).contains(q) }
        }
    }
}
