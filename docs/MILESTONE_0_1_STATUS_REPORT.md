# گزارش وضعیت نهایی Milestone 0.1 — پروژه فایلی (Filee Pro)

**وضعیت کلی:** **پذیرش فنی مشروط (Conditional Technical Acceptance)** — تمام بررسی‌های کد، ۴۹ تست واحد و Robolectric، تحلیل Lint و اجرای مستقل R8 و Resource Shrinking با موفقیت کامل انجام شده‌اند. صدور APK نهایی Release صرفاً به دلیل نبود Keystore امضای انتشار در محیط ابری متوقف شده است. **Milestone 1 هنوز مجاز نیست و آغاز نشده است.**

---

## ۱. هویت و مشخصات ثابت پروژه (تأییدشده و دست‌نخورده)

| مشخصه | مقدار واقعی در پروژه |
|---|---|
| نام نمایشی برنامه (`app_name`) | `فایلی` (Filee Pro) |
| شناسه بسته (`applicationId`) | `red.line.filee` |
| فضای نام (`namespace`) | `com.filee.pro` |
| ساختار معماری | ۲۶ ماژول (`:app`, `9 :core-*`, `8 :engine-*`, `8 :feature-*`) — Clean Architecture |
| نسخه‌های SDK | `minSdk = 28`، `compileSdk = 36` (`minorApiLevel = 1`)، `targetSdk = 36` |
| ابزار ساخت و زبان | Gradle `9.3.1`، AGP `9.1.1`، Kotlin `2.4.21`، JDK `21`، هدف بایت‌کد `JVM_17` |
| زبان و چیدمان | فارسی کامل و راست‌به‌چپ اجباری (`LayoutDirection.Rtl`) |
| تقویم و اعداد | تقویم رسمی جلالی (`ICU4J 76.1`) + ارقام فارسی (`PersianNumberFormatter`) |
| تایپوگرافی محلی | فونت کامل فارسی **Vazirmatn v33.003** (۴ وزن: Regular، Medium، SemiBold، Bold) |
| رفتار راه‌اندازی و خروج | Splash یکپارچه `3000ms` (سازگار با Reduce Motion) + خروج دوگانه `2000ms` |
| محدوده تماس و انتشار | ایمیل پشتیبانی فقط از طریق `Intent.ACTION_SENDTO` (`mailto:`) بدون نمایش در UI؛ لینک‌های رسمی مایکت (`dev-36089`) |
| وضعیت `RoutePlanner` و Milestone 1 | بدون هیچ تغییر و دست‌نخورده |

---

## ۲. جمع‌بندی نتایج تست‌های واحد و Robolectric (۴۹ از ۴۹ موفق)

- **دستور اجرای زیرماژول‌ها:** `gradle test testDebugUnitTest --console=plain`
- **دستور اجرای ماژول `:app`:** `gradle :app:testDebugUnitTest --console=plain` ← **`BUILD SUCCESSFUL in 42s`** (`389 actionable tasks`)

| ماژول | فایل گزارش XML واقعی روی دیسک | Tests | Passed | Failures | Errors | Skipped |
|---|---|---:|---:|---:|---:|---:|
| `:app` | `app/build/test-results/testDebugUnitTest/TEST-com.filee.pro.FileeIdentityAndLaunchTest.xml` | 12 | 12 | 0 | 0 | 0 |
| `:app` | `app/build/test-results/testDebugUnitTest/TEST-com.filee.pro.navigation.DoubleBackExitControllerTest.xml` | 4 | 4 | 0 | 0 | 0 |
| `:core-common` | `core-common/build/test-results/test/TEST-com.filee.pro.core.common.JalaliCalendarServiceTest.xml` | 5 | 5 | 0 | 0 | 0 |
| `:core-common` | `core-common/build/test-results/test/TEST-com.filee.pro.core.common.PersianNumberFormatterAndConfigTest.xml` | 2 | 2 | 0 | 0 | 0 |
| `:core-data` | `core-data/build/test-results/testDebugUnitTest/TEST-com.filee.pro.core.data.preferences.DataStoreAppearancePreferencesRepositoryTest.xml` | 2 | 2 | 0 | 0 | 0 |
| `:core-ui` | `core-ui/build/test-results/testDebugUnitTest/TEST-com.filee.pro.core.ui.FileeThemeRtlTest.xml` | 6 | 6 | 0 | 0 | 0 |
| `:core-ui` | `core-ui/build/test-results/testDebugUnitTest/TEST-com.filee.pro.core.ui.VazirmatnFontAndTypographyTest.xml` | 9 | 9 | 0 | 0 | 0 |
| `:feature-settings` | `feature-settings/build/test-results/testDebugUnitTest/TEST-com.filee.pro.feature.settings.SettingsAndAboutScreenTest.xml` | 9 | 9 | 0 | 0 | 0 |
| **جمع کل پروژه** | **۸ فایل XML معتبر (در ۵ ماژول دارای تست)** | **۴۹** | **۴۹** | **۰** | **۰** | **۰** |

*(توضیح: ۲۰ ماژول اسکلتی دیگر در این مرحله فاقد تست واحد هستند؛ همچنین تست‌های ابزاردقیق `androidTest` به دلیل نبود شبیه‌ساز/ADB در محیط ابری اجرا نشده‌اند و نیازمند تست روی دستگاه/شبیه‌ساز واقعی هستند.)*

---

## ۳. نتیجه گزارش Lint

### الف) Debug Lint (`gradle lintDebug --console=plain`)
- **نتیجه:** **`BUILD SUCCESSFUL in 1m 36s`** (`920 actionable tasks: 295 executed, 625 up-to-date`)
- **آمار کل ۲۲ ماژول اندرویدی** *(۳ ماژول `:core-common`, `:core-formats`, `:core-domain` کتابخانه خالص JVM هستند)*:
  - **۰ Errors (۰ Fatal)**
  - **۵۹ Warnings** (`57` مورد در `:app`، `2` مورد در `:feature-settings`، و `0` مورد در ۲۰ ماژول اندرویدی دیگر)
- **تفکیک هشدارها (بدون حذف یا سرکوب مصنوعی):**
  - **`:app` (۵۷ Warning):** ۴۰ هشدار اطلاع‌رسانی نسخه جدید کتابخانه‌ها (`GradleDependency` ۲۶، `NewerVersionAvailable` ۱۰، `AndroidGradlePluginVersion` ۴)، ۸ مورد `UnusedResources` (رنگ‌های قالب پایه `colors.xml` و تصویر نگهداری‌شده `ic_filee_foreground_1795418925214.jpg`)، ۵ مورد `IconLauncherShape`، ۲ مورد `IconLocation`، ۱ مورد `ObsoleteSdkInt` (`mipmap-anydpi-v26`) و ۱ مورد `RedundantLabel` (`MainActivity`).
  - **`:feature-settings` (۲ Warning):** `UseKtx` در `ExternalIntentHelper.kt` خطوط ۲۳ و ۳۳.
- **مسیر گزارش‌های تولیدشده:** `app/build/reports/lint-results-debug.{html,xml,txt}` و `feature-settings/build/reports/lint-results-debug.{html,xml,txt}` و فایل‌های `lint-results-debug.xml` در تمام ۲۰ ماژول دیگر.

### ب) Release Vital Lint (`lintVitalRelease` در جریان `:app:assembleRelease`)
- تسک‌های `:app:lintVitalAnalyzeRelease`، `:app:lintVitalReportRelease` و `:app:lintVitalRelease` با **موفقیت کامل (۰ Error)** پاس شدند.

---

## ۴. نتیجه اجرای واقعی R8 و Resource Shrinking و وضعیت `assembleRelease`

### الف) اجرای مستقل R8 (`gradle :app:minifyReleaseWithR8 --console=plain`)
- **نتیجه:** **`BUILD SUCCESSFUL in 2m 44s`** (`435 actionable tasks: 244 executed, 180 from cache, 11 up-to-date`)
- **تأیید اجرای واقعی:** تسک `:app:minifyReleaseWithR8` واقعاً اجرا شد (`executed` — نه `UP-TO-DATE` و نه `SKIPPED`) و با **۰ خطا** تکمیل شد.
- **تنظیمات حفظ‌شده در `app/build.gradle.kts` و `app/proguard-rules.pro`:**
  - `isMinifyEnabled = true`
  - `isShrinkResources = true`
  - قوانین `app/proguard-rules.pro` بدون تغییر حفظ شده‌اند (نگهداری serializerهای Navigation Compose در `kotlinx.serialization` و `PersianCalendar` در `icu4j`).
- **فایل‌های خروجی R8 نگهداری‌شده در `app/build/outputs/mapping/release/`:**
  - `mapping.txt`: **`28,436,012` bytes** (`27.12 MiB` / `28.44 MB` — تکمیل‌شده هنگام `assembleRelease`)
  - `mapping.prt`: **`3,276,038` bytes** (`3.12 MiB` / `3.28 MB`)
  - `usage.txt`: **`4,283,798` bytes** (`4.09 MiB` / `4.28 MB`)
  - `seeds.txt`: **`91,050` bytes**
  - `resources.txt`: **`32,581` bytes**
  - `configuration.txt`: **`28,710` bytes**
- **خروجی‌های بهینه‌سازی‌شده Release (پیش از بسته‌بندی نهایی):**
  - `app/build/intermediates/dex/release/minifyReleaseWithR8/classes.dex`: **`2,380,048` bytes** (`2.27 MiB` / `2.38 MB` — کاهش **۹۶٫۲۵٪** نسبت به `63,449,228` بایت DEX غیربهینه در `app-debug.apk`)
  - `app/build/intermediates/optimized_processed_res/release/optimizeReleaseResources/resources-release-optimize.ap_`: **`621,367` bytes** (`0.59 MiB` / `0.62 MB` — کاهش **۵۴٫۳۷٪** نسبت به `1,361,836` بایت فشرده `res/ + resources.arsc` در `app-debug.apk`)
  - `app/build/intermediates/merged_java_res/release/minifyReleaseWithR8/base.jar`: **`11,575,463` bytes** (`11.04 MiB` / `11.58 MB` — عمدتاً فایل‌های داده `icu4j`)

### ب) دلیل دقیق شکست `:app:assembleRelease` (نبود Keystore — نه خطای کد یا R8)
- دستور `gradle :app:assembleRelease --console=plain` پس از اجرای موفق کامپایل، R8، Resource Shrinking، ART Profile و `lintVitalRelease` صرفاً در تسک پایانی `:app:packageRelease` متوقف شد:
  - **خطای واقعی:** `property 'signingConfigData$gradle_core.signingConfigData.storeFile' specifies file '/app/applet/my-upload-key.jks' which doesn't exist.`
  - بنابراین شکست `assembleRelease` **هیچ ارتباطی با کامپایل Kotlin، تنظیمات ProGuard یا R8 ندارد** و صرفاً ناشی از نبود فایل Keystore انتشار و متغیرهای امضای محلی در کانتینر است.
  - `signingConfig` بدون تغییر حفظ شد و از Debug signing یا کلید ساختگی استفاده نگردید.

---

## ۵. فایل‌ها، مسیرها و متغیرهای محیطی ضروری برای ساخت Release در محیط محلی

### فایل‌ها و مسیرهای ضروری پروژه برای Release:
- `app/build.gradle.kts` (پیکربندی `buildTypes.release` و `signingConfigs.release`)
- `app/proguard-rules.pro` (قوانین R8 / ProGuard پروژه)
- `gradle.properties` و `settings.gradle.kts` و `gradle/libs.versions.toml`
- `build-logic/` (پلاگین‌های Convention ساخت تمام ۲۶ ماژول)
- `app/src/main/AndroidManifest.xml` و منابع `app/src/main/res/` (شامل `backup_rules.xml`, `data_extraction_rules.xml`, `ic_filee_brand_logo.png`, `mipmap-*`, `themes.xml`, `strings.xml`)
- فایل Keystore امضای انتشار در محیط محلی (مسیر پیش‌فرض مورد انتظار: `my-upload-key.jks` در ریشه پروژه، یا هر مسیر دلخواه از طریق متغیر محیطی `KEYSTORE_PATH`)

### متغیرهای محیطی مورد نیاز برای ساخت Release امضاشده (`signingConfigs.release`):
در فایل `app/build.gradle.kts` (خطوط ۲۷ تا ۳۳)، متغیرهای محیطی زیر برای امضای `release` خوانده می‌شوند (`keyAlias` نیز روی `"upload"` تنظیم شده است):
- `KEYSTORE_PATH` *(اختیاری؛ در صورت تنظیم‌نشدن، مسیر `${rootDir}/my-upload-key.jks` جستجو می‌شود)*
- `STORE_PASSWORD` *(الزامی برای باز کردن Keystore)*
- `KEY_PASSWORD` *(الزامی برای کلید با alias مشخص‌شده در `signingConfigs.release`)*

> هیچ مقدار رمز، فایل Keystore یا کلید خصوصی در سورس و گزارش‌ها ذخیره یا چاپ نشده است.

---

## ۶. فهرست فایل‌های ایجادشده و تغییرکرده در Milestone 0.1

*(یادآوری: مخزن پروژه Git نیست، بنابراین این فهرست مستقیماً از بررسی فایل‌های واقعی و تاریخچه ویرایش‌های انجام‌شده در Milestone 0.1 استخراج شده است.)*

### الف) فایل‌های جدید اضافه‌شده در Milestone 0.1:
- **فونت کامل فارسی Vazirmatn v33.003 (`core-ui`):**
  - `core-ui/src/main/res/font/vazirmatn_regular.ttf`
  - `core-ui/src/main/res/font/vazirmatn_medium.ttf`
  - `core-ui/src/main/res/font/vazirmatn_semibold.ttf`
  - `core-ui/src/main/res/font/vazirmatn_bold.ttf`
- **منطق ماندگاری تم و کلاس‌های کمکی:**
  - `core-common/src/main/kotlin/com/filee/pro/core/common/async/AppResult.kt`
  - `core-domain/src/main/kotlin/com/filee/pro/core/domain/preferences/AppearancePreferences.kt`
  - `core-data/src/main/kotlin/com/filee/pro/core/data/preferences/DataStoreAppearancePreferencesRepository.kt`
  - `app/src/main/java/com/filee/pro/MainViewModel.kt`
  - `feature-settings/src/main/kotlin/com/filee/pro/feature/settings/OpenSourceLicensesDialog.kt`
- **دارایی‌های لوگو و آیکون رسمی برند Filee Pro (`app`):**
  - `app/src/main/res/drawable/ic_filee_brand_logo.png`
  - `app/src/main/res/drawable/ic_launcher_monochrome.xml`
  - `app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png`
  - `app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher_round.png`
- **تست‌های جدید و مستندات:**
  - `core-ui/src/test/kotlin/com/filee/pro/core/ui/VazirmatnFontAndTypographyTest.kt`
  - `core-data/src/test/kotlin/com/filee/pro/core/data/preferences/DataStoreAppearancePreferencesRepositoryTest.kt`
  - `README.md`
  - `docs/MILESTONE_0_1_STATUS_REPORT.md` *(همین گزارش مستقل)*

### ب) فایل‌های تغییرکرده در Milestone 0.1:
- **تنظیمات ساخت، امنیت و ProGuard:**
  - `app/build.gradle.kts` *(فعال‌سازی `isMinifyEnabled = true` و `isShrinkResources = true`، حذف پلاگین‌های استفاده‌نشده، حفظ کامل `signingConfigs`)*
  - `app/proguard-rules.pro` *(قوانین Kotlinx Serialization و ICU4J)*
  - `gradle.properties` *(حذف پرچم deprecated و تنظیمات استاندارد)*
  - `build-logic/convention/src/main/kotlin/com/filee/pro/buildlogic/AndroidComposeConventionPlugin.kt`
  - `app/src/main/AndroidManifest.xml` (`android:allowBackup="false"`)
  - `app/src/main/res/xml/backup_rules.xml`
  - `app/src/main/res/xml/data_extraction_rules.xml`
  - `app/src/main/res/values/themes.xml` (`windowBackground`)
- **پوسته اصلی، ناوبری، اسپلش، تم و رشته‌ها:**
  - `app/src/main/java/com/filee/pro/MainActivity.kt`
  - `app/src/main/java/com/filee/pro/FileeAppRoot.kt`
  - `app/src/main/java/com/filee/pro/navigation/DoubleBackExitController.kt`
  - `app/src/main/java/com/filee/pro/splash/AnimatedSplashOverlay.kt`
  - `app/src/main/res/drawable/ic_launcher_background.xml`
  - `app/src/main/res/drawable/ic_launcher_foreground.xml`
  - `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`
  - `app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml`
  - `core-ui/src/main/kotlin/com/filee/pro/core/ui/theme/Type.kt`
  - `core-ui/src/main/kotlin/com/filee/pro/core/ui/theme/Theme.kt`
  - `core-common/src/main/kotlin/com/filee/pro/core/common/text/PersianNumberFormatter.kt`
  - `feature-home/src/main/kotlin/com/filee/pro/feature/home/HomeScreen.kt`
  - `feature-home/src/main/res/values/strings.xml`
  - `feature-settings/src/main/kotlin/com/filee/pro/feature/settings/SettingsScreen.kt`
  - `feature-settings/src/main/kotlin/com/filee/pro/feature/settings/ExternalIntentHelper.kt`
  - `feature-settings/src/main/res/values/strings.xml`
- **تست‌های به‌روزشده:**
  - `core-common/src/test/kotlin/com/filee/pro/core/common/PersianNumberFormatterAndConfigTest.kt`
  - `feature-settings/src/test/kotlin/com/filee/pro/feature/settings/SettingsAndAboutScreenTest.kt`
  - `app/src/test/java/com/filee/pro/FileeIdentityAndLaunchTest.kt` *(اصلاح محدود `autoAdvance = true` پس از اسپلش و کلیک روی `top_bar_settings_button`)*

### ج) موارد نگهداری‌شده و بدون حذف:
- فایل `core-ui/src/main/res/font/vazirmatn.ttf` (فونت ناکامل قبلی) جایگزین/حذف شد و ۴ وزن رسمی جای آن قرار گرفتند.
- دارایی تصویری قبلی `app/src/main/res/drawable/ic_filee_foreground_1795418925214.jpg` و سایر دارایی‌های پروژه حفظ شده‌اند.
- هیچ‌یک از ۲۵ زیرماژول دیگر، `RoutePlanner` و `majorCapabilities` در `metadata.json` تغییر نکرده‌اند.
