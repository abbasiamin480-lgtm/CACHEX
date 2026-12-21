# CacheX (کش‌ایکس)

اپلیکیشن نیتیو اندروید برای مشاهده دقیق حجم کش و دیتای برنامه‌ها و پاک‌سازی امن کش با **Kotlin**، **Jetpack Compose**، **Material 3** و رابط کاربری کامل **راست‌به‌چپ (RTL)** فارسی.

A native Android app built with **Kotlin**, **Jetpack Compose**, and **Material 3** (full RTL Persian UI with Light/Dark themes) to inspect app storage usage and safely clear app caches without deleting user data.

---

## امکانات اصلی | Key Features

- **رابط کاربری فارسی و راست‌به‌چپ (RTL):** طراحی مدرن Material 3 با پشتیبانی از تم روشن، تاریک و خودکار سیستم.
- **صفحه شروع و انتظار (Splash & Waiting Screen):** یکپارچه با AndroidX `core-splashscreen` (اندروید ۱۲+) همراه با صفحه انتظار اختصاصی حین بررسی دسترسی‌ها و اسکن اولیه.
- **محاسبه دقیق کش و دیتا (`StorageStatsManager`):**
  - `Cache = cacheBytes`
  - `Data = maxOf(0L, dataBytes - cacheBytes)` (تفکیک دقیق کش از دیتای کاربر)
  - `Total = appBytes + dataBytes`
- **بروزرسانی تکی فوری:** پس از پاک‌سازی کش یک برنامه (چه از طریق Shizuku و چه از صفحه تنظیمات اندروید)، فقط آمار همان برنامه بلافاصله بروزرسانی می‌شود.
- **پاک‌سازی مستقیم و دسته‌جمعی با Shizuku:**
  - اجرای امن از طریق `UserService` (AIDL) و بررسی پشتیبانی دستگاه از `--cache-only` پیش از اجرا (`pm help`).
  - **تضمین حفظ اطلاعات:** هرگز دستور `pm clear` بدون پرچم `--cache-only` اجرا نمی‌شود.
  - پشتیبانی از پاک‌سازی یکجا با نوار پیشرفت، دکمه لغو و گزارش فضای واقعی آزادشده.
- **لیست سفید (Whitelist) با DataStore:** مستثنی کردن برنامه‌های دلخواه از پاک‌سازی دسته‌جمعی.
- **جستجو، فیلتر و مرتب‌سازی:** فیلتر برنامه‌های کاربر، سیستمی، کش بالای ۱۰۰ مگابایت، لیست سفید و مرتب‌سازی بر اساس بیشترین کش، بیشترین دیتا یا نام برنامه.

---

## پیش‌نیازها و دسترسی‌ها | Permissions & Setup

1. **دسترسی آمار مصرف (`Usage Access`):**
   - برای خواندن حجم کش، دیتا و حجم کل برنامه‌ها از طریق `StorageStatsManager` لازم است.
   - از طریق چیپ وضعیت بالای صفحه یا مسیر `Settings -> Apps -> Special app access -> Usage access` فعال می‌شود.

2. **سرویس Shizuku (اختیاری برای پاک‌سازی مستقیم):**
   - برنامه بدون Shizuku نیز کاملاً قابل استفاده است (مشاهده حجم‌ها، فیلتر، لیست سفید و باز کردن صفحه تنظیمات هر برنامه).
   - برای پاک‌سازی مستقیم با یک لمس:
     1. برنامه **Shizuku** را نصب و سرویس آن را (از طریق Wireless Debugging یا ADB) فعال کنید.
     2. روی چیپ **Shizuku** در بالای برنامه بزنید و مجوز دسترسی را تایید کنید.

---

## بیلد و اجرا | Build Instructions

1. پروژه را در **Android Studio** باز کنید (یا با Android SDK 35 تنظیم‌شده در `local.properties` بیلد بگیرید).
2. برای بیلد خط فرمان:
   ```bash
   ./gradlew assembleDebug
   ```
   یا در ویندوز:
   ```powershell
   .\gradlew.bat assembleDebug
   ```

---

## پشته فنی | Tech Stack

- **Language:** Kotlin (`JVM 17`)
- **UI:** Jetpack Compose, Material 3, AndroidX Core SplashScreen (`1.2.0`)
- **Architecture:** MVVM (`ViewModel`, `StateFlow`, Repository pattern, `CacheCleaner` interface)
- **Persistence:** Jetpack DataStore Preferences
- **Privileged Shell Integration:** Shizuku API & Provider (`13.1.5`) via AIDL `UserService`
