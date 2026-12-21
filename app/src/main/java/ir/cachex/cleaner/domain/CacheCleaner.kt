package ir.cachex.cleaner.domain

import kotlinx.coroutines.flow.StateFlow

enum class ShizukuStatus {
    NOT_INSTALLED,
    NOT_RUNNING,
    PERMISSION_REQUIRED,
    READY_SHELL,
    READY_ROOT;

    val isReady: Boolean
        get() = this == READY_SHELL || this == READY_ROOT
}

sealed interface ClearCacheResult {
    data class Success(val note: String? = null) : ClearCacheResult
    data class ShizukuUnavailable(val status: ShizukuStatus) : ClearCacheResult
    data class UnsupportedDevice(val reason: String) : ClearCacheResult
    data class Failed(val message: String) : ClearCacheResult
}

/**
 * Abstraction for privileged cache-clearing operations.
 * Implementations must strictly preserve app data and only purge caches.
 */
interface CacheCleaner {
    val status: StateFlow<ShizukuStatus>
    val supportsCacheOnly: StateFlow<Boolean?>

    fun refreshStatus()
    fun requestPermission()
    suspend fun ensureConnected(): Boolean
    suspend fun clearAppCache(packageName: String): ClearCacheResult
    suspend fun trimCaches(desiredFreeBytes: Long): ClearCacheResult
    fun dispose()
}
