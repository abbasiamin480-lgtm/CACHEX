package ir.cachex.cleaner.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import ir.cachex.cleaner.domain.CacheCleaner
import ir.cachex.cleaner.domain.ClearCacheResult
import ir.cachex.cleaner.domain.ShizukuStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

class ShizukuCacheCleaner(
    private val context: Context
) : CacheCleaner {

    private val _status = MutableStateFlow(ShizukuStatus.NOT_RUNNING)
    override val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    private val _supportsCacheOnly = MutableStateFlow<Boolean?>(null)
    override val supportsCacheOnly: StateFlow<Boolean?> = _supportsCacheOnly.asStateFlow()

    private val bindMutex = Mutex()

    @Volatile
    private var shellService: ICacheShellService? = null

    @Volatile
    private var pendingServiceDeferred: CompletableDeferred<ICacheShellService?>? = null

    private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(context.packageName, CacheShellUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("cache_shell")
            .version(1)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val stub = service?.let { ICacheShellService.Stub.asInterface(it) }
            shellService = stub
            pendingServiceDeferred?.complete(stub)
            if (stub != null) {
                runCatching {
                    _supportsCacheOnly.value = stub.supportsCacheOnly()
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            shellService = null
            pendingServiceDeferred?.complete(null)
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatus()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        shellService = null
        _supportsCacheOnly.value = null
        refreshStatus()
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == SHIZUKU_PERMISSION_REQUEST_CODE) {
                refreshStatus()
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    bindServiceIfNeededAsync()
                }
            }
        }

    init {
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionResultListener)
        refreshStatus()
    }

    override fun refreshStatus() {
        val next = computeCurrentStatus()
        _status.value = next
        if (next.isReady && shellService == null) {
            bindServiceIfNeededAsync()
        }
    }

    private fun computeCurrentStatus(): ShizukuStatus {
        val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!binderAlive) {
            return if (isShizukuInstalled()) {
                ShizukuStatus.NOT_RUNNING
            } else {
                ShizukuStatus.NOT_INSTALLED
            }
        }

        if (Shizuku.isPreV11()) {
            return ShizukuStatus.NOT_RUNNING
        }

        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

        if (!granted) {
            return ShizukuStatus.PERMISSION_REQUIRED
        }

        val uid = runCatching { Shizuku.getUid() }.getOrDefault(-1)
        return if (uid == 0) ShizukuStatus.READY_ROOT else ShizukuStatus.READY_SHELL
    }

    private fun isShizukuInstalled(): Boolean {
        return try {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        } catch (_: Throwable) {
            false
        }
    }

    override fun requestPermission() {
        refreshStatus()
        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) return
        if (Shizuku.isPreV11()) return
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            runCatching {
                Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST_CODE)
            }
        }
    }

    private fun bindServiceIfNeededAsync() {
        if (shellService?.asBinder()?.isBinderAlive == true) return
        runCatching {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
        }
    }

    override suspend fun ensureConnected(): Boolean = withContext(Dispatchers.IO) {
        refreshStatus()
        if (!_status.value.isReady) return@withContext false

        shellService?.let { existing ->
            if (existing.asBinder().isBinderAlive) {
                if (_supportsCacheOnly.value == null) {
                    _supportsCacheOnly.value = runCatching { existing.supportsCacheOnly() }.getOrNull()
                }
                return@withContext true
            }
        }

        bindMutex.withLock {
            shellService?.let { existing ->
                if (existing.asBinder().isBinderAlive) return@withLock true
            }
            val deferred = CompletableDeferred<ICacheShellService?>()
            pendingServiceDeferred = deferred
            val bindInitiated = runCatching {
                Shizuku.bindUserService(userServiceArgs, serviceConnection)
                true
            }.getOrDefault(false)

            if (!bindInitiated) {
                pendingServiceDeferred = null
                return@withLock false
            }

            val connected = withTimeoutOrNull(5000L) {
                deferred.await()
            }
            pendingServiceDeferred = null
            connected != null
        }
    }

    override suspend fun clearAppCache(packageName: String): ClearCacheResult =
        withContext(Dispatchers.IO) {
            refreshStatus()
            val currentStatus = _status.value
            if (!currentStatus.isReady) {
                return@withContext ClearCacheResult.ShizukuUnavailable(currentStatus)
            }

            if (!ensureConnected()) {
                return@withContext ClearCacheResult.Failed("اتصال به سرویس Shizuku برقرار نشد.")
            }

            val service = shellService
                ?: return@withContext ClearCacheResult.Failed("سرویس Shizuku در دسترس نیست.")

            try {
                val supported = service.supportsCacheOnly()
                _supportsCacheOnly.value = supported
                if (!supported) {
                    return@withContext ClearCacheResult.UnsupportedDevice(
                        "دستگاه شما از پرچم --cache-only پشتیبانی نمی‌کند؛ برای محافظت از اطلاعات برنامه، عملیات لغو شد."
                    )
                }

                val code = service.clearAppCache(packageName)
                if (code == 0) {
                    ClearCacheResult.Success()
                } else {
                    val err = service.lastError?.takeIf { it.isNotBlank() }
                        ?: "پاک‌سازی کش انجام نشد (کد $code)."
                    if (code == -3) {
                        ClearCacheResult.UnsupportedDevice(err)
                    } else {
                        ClearCacheResult.Failed(err)
                    }
                }
            } catch (t: Throwable) {
                shellService = null
                ClearCacheResult.Failed(t.message ?: "خطای ارتباط با سرویس Shizuku")
            }
        }

    override suspend fun trimCaches(desiredFreeBytes: Long): ClearCacheResult =
        withContext(Dispatchers.IO) {
            refreshStatus()
            val currentStatus = _status.value
            if (!currentStatus.isReady) {
                return@withContext ClearCacheResult.ShizukuUnavailable(currentStatus)
            }

            if (!ensureConnected()) {
                return@withContext ClearCacheResult.Failed("اتصال به سرویس Shizuku برقرار نشد.")
            }

            val service = shellService
                ?: return@withContext ClearCacheResult.Failed("سرویس Shizuku در دسترس نیست.")

            try {
                val code = service.trimCaches(desiredFreeBytes)
                if (code == 0) {
                    ClearCacheResult.Success()
                } else {
                    val err = service.lastError?.takeIf { it.isNotBlank() }
                        ?: "اجرای trim-caches ناموفق بود (کد $code)."
                    ClearCacheResult.Failed(err)
                }
            } catch (t: Throwable) {
                shellService = null
                ClearCacheResult.Failed(t.message ?: "خطای ارتباط با سرویس Shizuku")
            }
        }

    override fun dispose() {
        runCatching { Shizuku.removeBinderReceivedListener(binderReceivedListener) }
        runCatching { Shizuku.removeBinderDeadListener(binderDeadListener) }
        runCatching { Shizuku.removeRequestPermissionResultListener(permissionResultListener) }
        runCatching { Shizuku.unbindUserService(userServiceArgs, serviceConnection, true) }
        shellService = null
    }

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.manager"
        private const val SHIZUKU_PERMISSION_REQUEST_CODE = 2048
    }
}
