# فایلی (Filee Pro)

اپلیکیشن بومی اندروید برای مدیریت و تبدیل آفلاین فایل‌ها با رابط کاربری راست‌به‌چپ فارسی، تقویم رسمی جلالی و معماری چندماژوله Clean Architecture.

## مشخصات فنی پایه (Milestone 0 / 0.1)

- **شناسه بسته (`applicationId`):** `red.line.filee`
- **فضای نام (`namespace`):** `com.filee.pro`
- **حداقل نسخه اندروید:** API 28 (Android 9)
- **نسخه هدف و کامپایل:** API 36 (`targetSdk = 36`, `compileSdk = 36.1`)
- **ابزار ساخت:** Gradle 9.3.1، AGP 9.1.1، Kotlin 2.4.21، JDK 21 (بایت‌کد JVM 17)
- **رابط کاربری:** Jetpack Compose، Material Design 3، چیدمان اجباری RTL و تایپوگرافی کامل **Vazirmatn v33.003** (اوزان Regular، Medium، SemiBold، Bold)
- **پوسته و تنظیمات:** ذخیره ماندگار پوسته (خودکار / روشن / تاریک) و رنگ پویا (غیرفعال به‌صورت پیش‌فرض) با `DataStore Preferences`، هماهنگی System Bars با تم، و نمایش اطلاعات توسعه‌دهنده و مجوزهای متن‌باز

## ساختار ۲۶ ماژولی

- **`:app`**: نقطه ورود (`MainActivity`)، ناوبری type-safe، اسپلش یکپارچه ۳۰۰۰ میلی‌ثانیه‌ای (سازگار با Reduce Motion)، و کنترل خروج دوگانه ۲۰۰۰ میلی‌ثانیه‌ای.
- **`:core-*` (۹ ماژول)**: `core-common`, `core-formats`, `core-engine-api`, `core-domain`, `core-storage`, `core-database`, `core-ui`, `core-conversion`, `core-data`
- **`:engine-*` (۸ ماژول)**: `engine-image`, `engine-pdf`, `engine-media`, `engine-documents`, `engine-archive`, `engine-data`, `engine-ebook`, `engine-cad3d` (بستر آماده برای فازهای بعدی)
- **`:feature-*` (۸ ماژول)**: `feature-home`, `feature-settings` (فعال در نسخه پایه)، و ماژول‌های `feature-file-picker`, `feature-convert`, `feature-queue`, `feature-presets`, `feature-history`, `feature-engines` (آماده برای فازهای بعدی)

## دستورات ساخت و آزمون

```bash
# بیلد نسخه Debug
gradle assembleDebug

# اجرای آزمون‌های واحد و Robolectric
gradle test testDebugUnitTest

# اجرای Lint
gradle lintDebug
```

## مجوزها و منابع متن‌باز

- فونت **Vazirmatn v33.003**: تحت مجوز `SIL Open Font License 1.1`
- کتابخانه **ICU4J**: تحت مجوز `Unicode License v3 / ICU`
- **AndroidX / Jetpack Compose / Kotlin / Coroutines / Serialization**: تحت مجوز `Apache License 2.0`

## توسعه‌دهنده

- **تیم نرم‌افزاری ردلاین سافت البرز** — مدیر فنی و محصول: **مهندس مهدی رضایی**
- صفحه رسمی توسعه‌دهنده در مایکت: `https://myket.ir/developer/dev-36089`
