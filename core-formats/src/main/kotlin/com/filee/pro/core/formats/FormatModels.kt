package com.filee.pro.core.formats

enum class FormatCategory(
    val id: String,
    val titleFa: String,
    val descriptionFa: String,
    val order: Int
) {
    IMAGE(
        id = "image",
        titleFa = "تصاویر",
        descriptionFa = "فرمت‌های تصویری پیکسلی و وب",
        order = 1
    ),
    DOCUMENT(
        id = "document",
        titleFa = "اسناد اداری",
        descriptionFa = "فایل‌های PDF، Word، متن ساده و RTF",
        order = 2
    ),
    SPREADSHEET(
        id = "spreadsheet",
        titleFa = "صفحه‌گسترده",
        descriptionFa = "جدول‌ها و داده‌های اکسل و CSV",
        order = 3
    ),
    PRESENTATION(
        id = "presentation",
        titleFa = "ارائه و اسلاید",
        descriptionFa = "اسلایدهای پاورپوینت و استخراج متن/PDF",
        order = 4
    ),
    VIDEO(
        id = "video",
        titleFa = "ویدیو",
        descriptionFa = "تبدیل ویدیو، استخراج فریم و کاهش حجم",
        order = 5
    ),
    AUDIO(
        id = "audio",
        titleFa = "صدا و موسیقی",
        descriptionFa = "تبدیل و فشرده‌سازی فایل‌های صوتی",
        order = 6
    ),
    SUBTITLE(
        id = "subtitle",
        titleFa = "زیرنویس",
        descriptionFa = "تبدیل زیرنویس‌های SRT، VTT، ASS و LRC",
        order = 7
    ),
    ARCHIVE(
        id = "archive",
        titleFa = "بایگانی و فشرده‌سازی",
        descriptionFa = "ZIP، TAR، TGZ، TBZ2، TXZ، GZ و 7Z",
        order = 8
    ),
    EBOOK(
        id = "ebook",
        titleFa = "کتاب الکترونیک",
        descriptionFa = "EPUB، FB2، CBZ و خروجی PDF",
        order = 9
    ),
    DATA(
        id = "data",
        titleFa = "داده‌های ساختاریافته",
        descriptionFa = "JSON، YAML، XML، NDJSON و جدول‌ها",
        order = 10
    ),
    MARKUP(
        id = "markup",
        titleFa = "نشانه‌گذاری و وب",
        descriptionFa = "Markdown، HTML و مستندات متنی",
        order = 11
    ),
    VECTOR(
        id = "vector",
        titleFa = "گرافیک برداری",
        descriptionFa = "SVG، رندر به تصویر/PDF و برداری‌سازی",
        order = 12
    ),
    CAD(
        id = "cad",
        titleFa = "مهندسی و نقشه CAD",
        descriptionFa = "DXF و خروجی برداری یا سه‌بعدی",
        order = 13
    ),
    MODEL_3D(
        id = "model_3d",
        titleFa = "مدل سه‌بعدی",
        descriptionFa = "OBJ، STL، PLY و OFF",
        order = 14
    ),
    FONT(
        id = "font",
        titleFa = "فونت و تایپوگرافی",
        descriptionFa = "TTF، OTF، WOFF و برگه‌نمونه",
        order = 15
    ),
    GEOSPATIAL(
        id = "geospatial",
        titleFa = "داده مکانی و نقشه",
        descriptionFa = "GeoJSON، GPX، KML و WKT",
        order = 16
    ),
    CODE_CONFIG(
        id = "code_config",
        titleFa = "پیکربندی و کد",
        descriptionFa = "TOML، INI، Properties و کانفیگ‌ها",
        order = 17
    ),
    PACKAGE_DISK(
        id = "package_disk",
        titleFa = "بسته‌های اجرایی و ایمیج",
        descriptionFa = "JAR و ایمیج‌های استاندارد",
        order = 18
    )
}

enum class SupportLevel(val labelFa: String) {
    FULL_OFFLINE("آفلاین کامل"),
    READ_ONLY("فقط خواندن / مبدأ"),
    HARDWARE_DEPENDENT("وابسته به سخت‌افزار دستگاه"),
    DESKTOP_ONLY("نیازمند نسخه دسکتاپ")
}

data class FormatDescriptor(
    val id: String,
    val extension: String,
    val aliases: List<String> = emptyList(),
    val category: FormatCategory,
    val displayNameFa: String,
    val mimeTypes: List<String>,
    val canRead: Boolean,
    val canWrite: Boolean,
    val supportLevel: SupportLevel,
    val engineId: String,
    val noteFa: String = ""
) {
    val primaryMimeType: String
        get() = mimeTypes.firstOrNull() ?: "application/octet-stream"

    val allExtensions: List<String>
        get() = listOf(extension) + aliases
}
