package com.filee.pro.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.filee.pro.core.ui.components.BidiFormatChip
import com.filee.pro.core.ui.components.FiloSurfaceCard

internal data class OpenSourceNotice(
    val name: String,
    val authorOrProject: String,
    val licenseBadge: String,
    val summaryFa: String
)

internal val FILEE_OPEN_SOURCE_NOTICES: List<OpenSourceNotice> = listOf(
    OpenSourceNotice(
        name = "Vazirmatn Font Family (v33.003)",
        authorOrProject = "صابر راستی‌کردار (Saber Rastikerdar)",
        licenseBadge = "SIL OFL 1.1",
        summaryFa = "فونت رسمی رابط کاربری فارسی و اعداد در تمام وزن‌ها تحت مجوز آزاد فونت SIL Open Font License 1.1."
    ),
    OpenSourceNotice(
        name = "ICU4J (v76.1)",
        authorOrProject = "Unicode Consortium",
        licenseBadge = "Unicode-3.0",
        summaryFa = "موتور رسمی محاسبه تقویم جلالی و بومی‌سازی تاریخ‌ها تحت مجوز Unicode License v3 / ICU."
    ),
    OpenSourceNotice(
        name = "AndroidX Media3 Transformer (v1.9.0)",
        authorOrProject = "The Android Open Source Project",
        licenseBadge = "Apache 2.0",
        summaryFa = "موتور بازرمزگذاری و تبدیل آفلاین ویدیو و صدا با بهره‌گیری از کدک‌های سخت‌افزاری MediaCodec."
    ),
    OpenSourceNotice(
        name = "PDFBox-Android (v2.0.27.0)",
        authorOrProject = "Tom Roush / Apache PDFBox",
        licenseBadge = "Apache 2.0",
        summaryFa = "پردازش، استخراج متن، ادغام، تقسیم و ویرایش آفلاین فایل‌های PDF."
    ),
    OpenSourceNotice(
        name = "AndroidSVG (v1.4)",
        authorOrProject = "Paul LeBeau (BigBadaboom)",
        licenseBadge = "Apache 2.0",
        summaryFa = "رندر برداری SVG به تصاویر پیکسلی و اسناد آفلاین."
    ),
    OpenSourceNotice(
        name = "Apache Commons Compress (v1.27.1)",
        authorOrProject = "The Apache Software Foundation",
        licenseBadge = "Apache 2.0",
        summaryFa = "ساخت و استخراج آرشیوهای ZIP، TAR، GZIP، BZIP2 و فرمت‌های فشرده."
    ),
    OpenSourceNotice(
        name = "Tukaani XZ for Java (v1.10)",
        authorOrProject = "Tukaani Project",
        licenseBadge = "0BSD / Public Domain",
        summaryFa = "فشرده‌سازی و استخراج جریان‌های XZ / LZMA در آرشیوهای آفلاین."
    ),
    OpenSourceNotice(
        name = "SnakeYAML (v2.4)",
        authorOrProject = "SnakeYAML Project",
        licenseBadge = "Apache 2.0",
        summaryFa = "تجزیه و تولید ساختاریافته فایل‌های YAML در موتور داده‌ها."
    ),
    OpenSourceNotice(
        name = "Jetpack Compose, Material 3, Room, DataStore & WorkManager",
        authorOrProject = "The Android Open Source Project",
        licenseBadge = "Apache 2.0",
        summaryFa = "کتابخانه‌های رابط کاربری Compose، ناوبری، پایگاه‌داده Room، SplashScreen و مدیریت صف WorkManager."
    ),
    OpenSourceNotice(
        name = "Kotlin, Coroutines & Kotlinx Serialization",
        authorOrProject = "JetBrains s.r.o.",
        licenseBadge = "Apache 2.0",
        summaryFa = "زبان کاتلین و کتابخانه‌های هم‌زمانی و سریال‌سازی نوع‌امن."
    ),
    OpenSourceNotice(
        name = "Robolectric & JUnit 4 (Test Tooling)",
        authorOrProject = "Robolectric / JUnit Team",
        licenseBadge = "MIT / EPL 1.0",
        summaryFa = "ابزارهای اجرای آزمون‌های خودکار واحد و رابط کاربری در محیط توسعه."
    )
)

@Composable
internal fun OpenSourceLicensesDialog(
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("licenses_dialog"),
        title = {
            Text(
                text = stringResource(R.string.settings_licenses_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .testTag("licenses_list"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(FILEE_OPEN_SOURCE_NOTICES) { notice ->
                    FiloSurfaceCard(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        contentPadding = 12.dp
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = notice.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = notice.authorOrProject,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            BidiFormatChip(
                                label = notice.licenseBadge,
                                accessibilityLabel = "مجوز ${notice.licenseBadge}"
                            )
                            Text(
                                text = notice.summaryFa,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("licenses_close_button")
            ) {
                Text(stringResource(R.string.settings_licenses_close))
            }
        }
    )
}
