package ir.cachex.cleaner.data.model

enum class ThemeMode {
    SYSTEM,
    DARK,
    LIGHT
}

enum class AppFilter(val labelFa: String) {
    ALL("همه"),
    USER("برنامه‌های کاربر"),
    SYSTEM("سیستمی"),
    LARGE_CACHE("کش بالای ۱۰۰ مگابایت"),
    WHITELISTED("لیست سفید")
}

enum class AppSort(val labelFa: String) {
    LARGEST_CACHE("بیشترین کش"),
    LARGEST_DATA("بیشترین دیتا"),
    NAME("نام برنامه")
}

data class AppStorageInfo(
    val packageName: String,
    val appName: String,
    val isSystemApp: Boolean,
    val appBytes: Long,
    val dataBytes: Long,
    val cacheBytes: Long,
    val totalBytes: Long,
    val isWhitelisted: Boolean = false,
    val isClearing: Boolean = false
)

data class DeviceStorageSummary(
    val totalBytes: Long = 0L,
    val freeBytes: Long = 0L,
    val usedBytes: Long = 0L
)
