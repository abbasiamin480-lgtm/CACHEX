package ir.cachex.cleaner.data.repository

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.storage.StorageManager
import ir.cachex.cleaner.data.model.AppStorageInfo
import ir.cachex.cleaner.data.model.DeviceStorageSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger

class AppStorageRepository(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager
    private val storageStatsManager: StorageStatsManager =
        context.getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager

    fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun getDeviceStorageSummary(): DeviceStorageSummary {
        return try {
            val stat = StatFs(Environment.getDataDirectory().path)
            val total = stat.totalBytes
            val free = stat.availableBytes
            DeviceStorageSummary(
                totalBytes = total,
                freeBytes = free,
                usedBytes = maxOf(0L, total - free)
            )
        } catch (_: Throwable) {
            DeviceStorageSummary()
        }
    }

    suspend fun scanAllApps(
        whitelistedPackages: Set<String>,
        onProgress: (scanned: Int, total: Int) -> Unit
    ): List<AppStorageInfo> = withContext(Dispatchers.IO) {
        val installedApps = packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
        val total = installedApps.size
        if (total == 0) {
            onProgress(0, 0)
            return@withContext emptyList()
        }

        val userHandle = Process.myUserHandle()
        val hasUsageStats = hasUsageStatsPermission()
        val semaphore = Semaphore(permits = 6)
        val completed = AtomicInteger(0)

        onProgress(0, total)

        coroutineScope {
            installedApps.map { appInfo ->
                async {
                    val item = semaphore.withPermit {
                        withTimeoutOrNull(PER_APP_TIMEOUT_MS) {
                            queryAppInfo(
                                appInfo = appInfo,
                                userHandle = userHandle,
                                hasUsageStats = hasUsageStats,
                                isWhitelisted = whitelistedPackages.contains(appInfo.packageName)
                            )
                        }
                    }
                    val done = completed.incrementAndGet()
                    if (done % 5 == 0 || done == total) {
                        onProgress(done, total)
                    }
                    item
                }
            }.awaitAll().filterNotNull()
        }
    }

    suspend fun querySingleApp(
        packageName: String,
        isWhitelisted: Boolean
    ): AppStorageInfo? = withContext(Dispatchers.IO) {
        val appInfo = try {
            packageManager.getApplicationInfo(packageName, PackageManager.GET_META_DATA)
        } catch (_: PackageManager.NameNotFoundException) {
            return@withContext null
        }

        withTimeoutOrNull(PER_APP_TIMEOUT_MS) {
            queryAppInfo(
                appInfo = appInfo,
                userHandle = Process.myUserHandle(),
                hasUsageStats = hasUsageStatsPermission(),
                isWhitelisted = isWhitelisted
            )
        }
    }

    private fun queryAppInfo(
        appInfo: ApplicationInfo,
        userHandle: android.os.UserHandle,
        hasUsageStats: Boolean,
        isWhitelisted: Boolean
    ): AppStorageInfo {
        val label = runCatching {
            packageManager.getApplicationLabel(appInfo).toString()
        }.getOrDefault(appInfo.packageName)

        val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
            (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0

        if (!hasUsageStats) {
            return AppStorageInfo(
                packageName = appInfo.packageName,
                appName = label,
                isSystemApp = isSystem,
                appBytes = 0L,
                dataBytes = 0L,
                cacheBytes = 0L,
                totalBytes = 0L,
                isWhitelisted = isWhitelisted
            )
        }

        return try {
            val uuid = appInfo.storageUuid
            val stats = storageStatsManager.queryStatsForPackage(uuid, appInfo.packageName, userHandle)
            val cacheBytes = stats.cacheBytes
            // StorageStats.dataBytes includes cacheBytes on Android; subtract it for accurate User Data.
            val actualDataBytes = maxOf(0L, stats.dataBytes - cacheBytes)
            val totalBytes = stats.appBytes + stats.dataBytes

            AppStorageInfo(
                packageName = appInfo.packageName,
                appName = label,
                isSystemApp = isSystem,
                appBytes = stats.appBytes,
                dataBytes = actualDataBytes,
                cacheBytes = cacheBytes,
                totalBytes = totalBytes,
                isWhitelisted = isWhitelisted
            )
        } catch (_: Throwable) {
            AppStorageInfo(
                packageName = appInfo.packageName,
                appName = label,
                isSystemApp = isSystem,
                appBytes = 0L,
                dataBytes = 0L,
                cacheBytes = 0L,
                totalBytes = 0L,
                isWhitelisted = isWhitelisted
            )
        }
    }

    companion object {
        private const val PER_APP_TIMEOUT_MS = 1500L
    }
}
