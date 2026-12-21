package ir.cachex.cleaner.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ir.cachex.cleaner.accessibility.AccessibilityCleanController
import ir.cachex.cleaner.accessibility.AccessibilityCleanResult
import ir.cachex.cleaner.accessibility.CacheCleanerAccessibilityService
import ir.cachex.cleaner.accessibility.CleanTarget
import ir.cachex.cleaner.data.model.AppFilter
import ir.cachex.cleaner.data.model.AppSort
import ir.cachex.cleaner.data.model.AppStorageInfo
import ir.cachex.cleaner.data.model.DeviceStorageSummary
import ir.cachex.cleaner.data.model.ThemeMode
import ir.cachex.cleaner.data.repository.AppStorageRepository
import ir.cachex.cleaner.data.repository.PreferencesRepository
import ir.cachex.cleaner.domain.CacheCleaner
import ir.cachex.cleaner.domain.ClearCacheResult
import ir.cachex.cleaner.domain.ShizukuStatus
import ir.cachex.cleaner.shizuku.ShizukuCacheCleaner
import ir.cachex.cleaner.ui.util.formatStorageSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BatchClearProgress(
    val currentAppName: String,
    val processedCount: Int,
    val totalCount: Int,
    val freedSoFarBytes: Long,
    val isCancelling: Boolean = false,
    val isAccessibilityMode: Boolean = false
)

data class BatchClearSummary(
    val freedBytes: Long,
    val clearedAppsCount: Int,
    val failedAppsCount: Int,
    val wasCancelled: Boolean
)

data class MainUiState(
    val isSplashBootstrapped: Boolean = false,
    val showSplashOverlay: Boolean = true,
    val splashStatusMessage: String = "در حال بررسی دسترسی‌ها...",
    val hasUsageAccess: Boolean = false,
    val hasAccessibilityAccess: Boolean = false,
    val shizukuStatus: ShizukuStatus = ShizukuStatus.NOT_RUNNING,
    val supportsCacheOnly: Boolean? = null,
    val deviceStorage: DeviceStorageSummary = DeviceStorageSummary(),
    val allApps: List<AppStorageInfo> = emptyList(),
    val filteredApps: List<AppStorageInfo> = emptyList(),
    val totalClearableCacheBytes: Long = 0L,
    val totalAllCacheBytes: Long = 0L,
    val isScanning: Boolean = false,
    val scanProgress: Int = 0,
    val scanTotal: Int = 0,
    val searchQuery: String = "",
    val selectedFilter: AppFilter = AppFilter.ALL,
    val selectedSort: AppSort = AppSort.LARGEST_CACHE,
    val whitelistedPackages: Set<String> = emptySet(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val batchClearProgress: BatchClearProgress? = null,
    val batchClearSummary: BatchClearSummary? = null,
    val cleaningGuidePackage: String? = null,
    val showAccessibilityHelpDialog: Boolean = false,
    val showShizukuOptionSheet: Boolean = false,
    val snackbarMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val preferencesRepository = PreferencesRepository(application)
    private val storageRepository = AppStorageRepository(application)
    private val cacheCleaner: CacheCleaner = ShizukuCacheCleaner(application)

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var scanJob: Job? = null
    private var batchClearJob: Job? = null

    init {
        observePreferencesAndServices()
        initializeStartup()
    }

    private fun observePreferencesAndServices() {
        viewModelScope.launch {
            preferencesRepository.themeMode.collectLatest { mode ->
                _uiState.update { it.copy(themeMode = mode) }
            }
        }

        viewModelScope.launch {
            preferencesRepository.whitelistedPackages.collectLatest { whitelist ->
                _uiState.update { current ->
                    val updatedApps = current.allApps.map { app ->
                        app.copy(isWhitelisted = whitelist.contains(app.packageName))
                    }
                    recomputeDerivedState(
                        current.copy(
                            whitelistedPackages = whitelist,
                            allApps = updatedApps
                        )
                    )
                }
            }
        }

        viewModelScope.launch {
            cacheCleaner.status.collectLatest { status ->
                _uiState.update { it.copy(shizukuStatus = status) }
            }
        }

        viewModelScope.launch {
            cacheCleaner.supportsCacheOnly.collectLatest { supported ->
                _uiState.update { it.copy(supportsCacheOnly = supported) }
            }
        }

        viewModelScope.launch {
            AccessibilityCleanController.state.collectLatest { accessState ->
                if (accessState.isRunning) {
                    _uiState.update { current ->
                        current.copy(
                            batchClearProgress = BatchClearProgress(
                                currentAppName = accessState.currentAppName,
                                processedCount = accessState.processedCount,
                                totalCount = accessState.totalCount,
                                freedSoFarBytes = 0L,
                                isCancelling = accessState.isCancelling,
                                isAccessibilityMode = true
                            )
                        )
                    }
                }
            }
        }

        viewModelScope.launch {
            AccessibilityCleanController.results.collect { result ->
                handleAccessibilityCleanResult(result)
            }
        }
    }

    private fun initializeStartup() {
        viewModelScope.launch {
            val startTimeMs = System.currentTimeMillis()
            val initialWhitelist = preferencesRepository.whitelistedPackages.first()
            val initialTheme = preferencesRepository.themeMode.first()
            val usageGranted = storageRepository.hasUsageStatsPermission()
            val accessibilityEnabled = CacheCleanerAccessibilityService.isEnabled(getApplication())
            val storageSummary = storageRepository.getDeviceStorageSummary()
            cacheCleaner.refreshStatus()

            _uiState.update {
                it.copy(
                    isSplashBootstrapped = true,
                    themeMode = initialTheme,
                    whitelistedPackages = initialWhitelist,
                    hasUsageAccess = usageGranted,
                    hasAccessibilityAccess = accessibilityEnabled,
                    deviceStorage = storageSummary,
                    splashStatusMessage = if (usageGranted) {
                        "در حال اسکن حافظه برنامه‌ها..."
                    } else {
                        "در حال آماده‌سازی لیست برنامه‌ها..."
                    }
                )
            }

            runScanInternal(initialWhitelist)

            val elapsed = System.currentTimeMillis() - startTimeMs
            if (elapsed < MIN_SPLASH_DURATION_MS) {
                delay(MIN_SPLASH_DURATION_MS - elapsed)
            }

            _uiState.update { it.copy(showSplashOverlay = false) }
        }
    }

    fun onResumeRefresh() {
        val prevUsage = _uiState.value.hasUsageAccess
        val nowUsage = storageRepository.hasUsageStatsPermission()
        val nowAccessibility = CacheCleanerAccessibilityService.isEnabled(getApplication())
        val storageSummary = storageRepository.getDeviceStorageSummary()
        cacheCleaner.refreshStatus()

        _uiState.update {
            it.copy(
                hasUsageAccess = nowUsage,
                hasAccessibilityAccess = nowAccessibility,
                deviceStorage = storageSummary
            )
        }

        if (!prevUsage && nowUsage && !_uiState.value.isScanning) {
            rescanApps()
        }
    }

    fun rescanApps() {
        if (scanJob?.isActive == true) return
        scanJob = viewModelScope.launch {
            runScanInternal(_uiState.value.whitelistedPackages)
        }
    }

    private suspend fun runScanInternal(whitelist: Set<String>) {
        val usageGranted = storageRepository.hasUsageStatsPermission()
        val accessibilityEnabled = CacheCleanerAccessibilityService.isEnabled(getApplication())
        val storageSummary = storageRepository.getDeviceStorageSummary()

        _uiState.update {
            it.copy(
                hasUsageAccess = usageGranted,
                hasAccessibilityAccess = accessibilityEnabled,
                deviceStorage = storageSummary,
                isScanning = true,
                scanProgress = 0,
                scanTotal = 0
            )
        }

        val scanned = storageRepository.scanAllApps(whitelist) { done, total ->
            _uiState.update { state ->
                state.copy(scanProgress = done, scanTotal = total)
            }
        }

        _uiState.update { current ->
            recomputeDerivedState(
                current.copy(
                    allApps = scanned,
                    isScanning = false,
                    deviceStorage = storageRepository.getDeviceStorageSummary()
                )
            )
        }
    }

    fun refreshSingleApp(packageName: String) {
        viewModelScope.launch {
            refreshSingleAppSuspend(packageName)
        }
    }

    private suspend fun refreshSingleAppSuspend(packageName: String): AppStorageInfo? {
        val isWhitelisted = _uiState.value.whitelistedPackages.contains(packageName)
        val updated = storageRepository.querySingleApp(packageName, isWhitelisted)
        val storageSummary = storageRepository.getDeviceStorageSummary()

        _uiState.update { current ->
            val nextList = if (updated != null) {
                current.allApps.map { if (it.packageName == packageName) updated else it }
            } else {
                current.allApps.filterNot { it.packageName == packageName }
            }
            recomputeDerivedState(
                current.copy(
                    allApps = nextList,
                    deviceStorage = storageSummary
                )
            )
        }
        return updated
    }

    fun clearSingleAppCache(app: AppStorageInfo) {
        if (app.isClearing || _uiState.value.batchClearProgress != null) return

        viewModelScope.launch {
            // 1. Prefer silent Shizuku mode if user already configured it.
            if (_uiState.value.shizukuStatus.isReady) {
                clearSingleAppWithShizuku(app)
                return@launch
            }

            // 2. Otherwise use built-in AccessibilityService automatic cleaner (no root/Shizuku needed).
            if (CacheCleanerAccessibilityService.isEnabled(getApplication()) &&
                AccessibilityCleanController.isServiceAttached()
            ) {
                val started = AccessibilityCleanController.startCleaning(
                    listOf(
                        CleanTarget(
                            packageName = app.packageName,
                            appName = app.appName,
                            beforeCacheBytes = app.cacheBytes
                        )
                    )
                )
                if (started) return@launch
            }

            // 3. Neither is ready: guide user with Accessibility as primary recommended 1-tap option.
            _uiState.update { it.copy(cleaningGuidePackage = app.packageName) }
        }
    }

    private suspend fun clearSingleAppWithShizuku(app: AppStorageInfo) {
        setAppClearing(app.packageName, true)
        val beforeCache = app.cacheBytes
        val result = cacheCleaner.clearAppCache(app.packageName)
        val refreshed = refreshSingleAppSuspend(app.packageName)
        setAppClearing(app.packageName, false)

        when (result) {
            is ClearCacheResult.Success -> {
                val afterCache = refreshed?.cacheBytes ?: 0L
                val freed = maxOf(0L, beforeCache - afterCache)
                val msg = if (freed > 0L) {
                    "کش ${app.appName} پاک شد (${formatStorageSize(freed)} آزاد شد)"
                } else {
                    "کش ${app.appName} پاک‌سازی شد"
                }
                _uiState.update { it.copy(snackbarMessage = msg) }
            }
            is ClearCacheResult.ShizukuUnavailable -> {
                if (CacheCleanerAccessibilityService.isEnabled(getApplication()) &&
                    AccessibilityCleanController.isServiceAttached()
                ) {
                    AccessibilityCleanController.startCleaning(
                        listOf(CleanTarget(app.packageName, app.appName, app.cacheBytes))
                    )
                } else {
                    _uiState.update { it.copy(cleaningGuidePackage = app.packageName) }
                }
            }
            is ClearCacheResult.UnsupportedDevice -> {
                _uiState.update { it.copy(snackbarMessage = result.reason) }
            }
            is ClearCacheResult.Failed -> {
                _uiState.update { it.copy(snackbarMessage = result.message) }
            }
        }
    }

    fun clearAllCaches() {
        if (_uiState.value.batchClearProgress != null || _uiState.value.isScanning) return

        val candidates = _uiState.value.allApps
            .filter { !it.isWhitelisted && it.cacheBytes > 0L }
            .sortedByDescending { it.cacheBytes }

        if (candidates.isEmpty()) {
            _uiState.update {
                it.copy(snackbarMessage = "کش قابل پاک‌سازی (خارج از لیست سفید) یافت نشد.")
            }
            return
        }

        // 1. If Shizuku is active & granted, run silent Shizuku batch cleaning.
        if (_uiState.value.shizukuStatus.isReady) {
            runShizukuBatchClear(candidates)
            return
        }

        // 2. Primary rootless/Shizuku-free path: AccessibilityService automatic queue.
        if (CacheCleanerAccessibilityService.isEnabled(getApplication()) &&
            AccessibilityCleanController.isServiceAttached()
        ) {
            val targets = candidates.map {
                CleanTarget(
                    packageName = it.packageName,
                    appName = it.appName,
                    beforeCacheBytes = it.cacheBytes
                )
            }
            AccessibilityCleanController.startCleaning(targets)
            return
        }

        // 3. Neither ready -> show Cleaning Setup sheet recommending Accessibility.
        _uiState.update { it.copy(cleaningGuidePackage = "") }
    }

    private fun runShizukuBatchClear(candidates: List<AppStorageInfo>) {
        batchClearJob = viewModelScope.launch {
            val connected = cacheCleaner.ensureConnected()
            if (!connected) {
                if (CacheCleanerAccessibilityService.isEnabled(getApplication()) &&
                    AccessibilityCleanController.isServiceAttached()
                ) {
                    AccessibilityCleanController.startCleaning(
                        candidates.map { CleanTarget(it.packageName, it.appName, it.cacheBytes) }
                    )
                } else {
                    _uiState.update { it.copy(cleaningGuidePackage = "") }
                }
                return@launch
            }

            val supportsCacheOnly = _uiState.value.supportsCacheOnly == true
            if (!supportsCacheOnly) {
                if (_uiState.value.whitelistedPackages.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            batchClearProgress = BatchClearProgress(
                                currentAppName = "بهینه‌سازی یکپارچه کش سیستم...",
                                processedCount = 0,
                                totalCount = 1,
                                freedSoFarBytes = 0L
                            )
                        )
                    }
                    val beforeTotal = _uiState.value.totalAllCacheBytes
                    val trimResult = cacheCleaner.trimCaches(999_999_999_999L)
                    runScanInternal(_uiState.value.whitelistedPackages)
                    val afterTotal = _uiState.value.totalAllCacheBytes
                    val freed = maxOf(0L, beforeTotal - afterTotal)

                    _uiState.update { state ->
                        state.copy(
                            batchClearProgress = null,
                            batchClearSummary = if (trimResult is ClearCacheResult.Success) {
                                BatchClearSummary(
                                    freedBytes = freed,
                                    clearedAppsCount = candidates.size,
                                    failedAppsCount = 0,
                                    wasCancelled = false
                                )
                            } else {
                                null
                            },
                            snackbarMessage = (trimResult as? ClearCacheResult.Failed)?.message
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            snackbarMessage = "دستگاه از --cache-only پشتیبانی نمی‌کند و با وجود لیست سفید، پاک‌سازی دسته‌جمعی انجام نشد."
                        )
                    }
                }
                return@launch
            }

            var totalFreed = 0L
            var clearedCount = 0
            var failedCount = 0
            var wasCancelled = false

            _uiState.update {
                it.copy(
                    batchClearProgress = BatchClearProgress(
                        currentAppName = candidates.first().appName,
                        processedCount = 0,
                        totalCount = candidates.size,
                        freedSoFarBytes = 0L
                    )
                )
            }

            try {
                for ((index, app) in candidates.withIndex()) {
                    _uiState.update { state ->
                        state.copy(
                            batchClearProgress = state.batchClearProgress?.copy(
                                currentAppName = app.appName,
                                processedCount = index,
                                freedSoFarBytes = totalFreed
                            )
                        )
                    }

                    val beforeCache = app.cacheBytes
                    when (cacheCleaner.clearAppCache(app.packageName)) {
                        is ClearCacheResult.Success -> {
                            clearedCount++
                            val updated = refreshSingleAppSuspend(app.packageName)
                            val afterCache = updated?.cacheBytes ?: 0L
                            totalFreed += maxOf(0L, beforeCache - afterCache)
                        }
                        is ClearCacheResult.UnsupportedDevice -> {
                            failedCount += (candidates.size - index)
                            break
                        }
                        else -> {
                            failedCount++
                        }
                    }

                    _uiState.update { state ->
                        state.copy(
                            batchClearProgress = state.batchClearProgress?.copy(
                                processedCount = index + 1,
                                freedSoFarBytes = totalFreed
                            )
                        )
                    }
                }
            } catch (_: CancellationException) {
                wasCancelled = true
            } finally {
                _uiState.update {
                    it.copy(
                        batchClearProgress = null,
                        batchClearSummary = BatchClearSummary(
                            freedBytes = totalFreed,
                            clearedAppsCount = clearedCount,
                            failedAppsCount = failedCount,
                            wasCancelled = wasCancelled
                        )
                    )
                }
            }
        }
    }

    private suspend fun handleAccessibilityCleanResult(result: AccessibilityCleanResult) {
        val targetMap = result.targets.associateBy { it.packageName }
        var totalFreed = 0L

        for (pkg in result.attemptedPackages) {
            val before = targetMap[pkg]?.beforeCacheBytes ?: 0L
            val updated = refreshSingleAppSuspend(pkg)
            val after = updated?.cacheBytes ?: 0L
            totalFreed += maxOf(0L, before - after)
        }

        if (result.targets.size == 1) {
            val appName = result.targets.first().appName
            val msg = when {
                result.wasCancelled -> "پاک‌سازی $appName لغو شد."
                totalFreed > 0L -> "کش $appName پاک شد (${formatStorageSize(totalFreed)} آزاد شد)"
                else -> "پاک‌سازی کش $appName انجام شد"
            }
            _uiState.update {
                it.copy(
                    batchClearProgress = null,
                    snackbarMessage = msg
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    batchClearProgress = null,
                    batchClearSummary = BatchClearSummary(
                        freedBytes = totalFreed,
                        clearedAppsCount = result.clickedClearCount,
                        failedAppsCount = maxOf(0, result.attemptedPackages.size - result.clickedClearCount),
                        wasCancelled = result.wasCancelled
                    )
                )
            }
        }
    }

    fun cancelBatchClear() {
        _uiState.update { state ->
            state.copy(
                batchClearProgress = state.batchClearProgress?.copy(isCancelling = true)
            )
        }
        if (AccessibilityCleanController.state.value.isRunning) {
            AccessibilityCleanController.cancel()
        } else {
            batchClearJob?.cancel()
        }
    }

    fun dismissBatchResult() {
        _uiState.update { it.copy(batchClearSummary = null) }
    }

    fun dismissCleaningGuide() {
        _uiState.update { it.copy(cleaningGuidePackage = null) }
    }

    fun openAccessibilityHelp() {
        _uiState.update { it.copy(showAccessibilityHelpDialog = true) }
    }

    fun dismissAccessibilityHelp() {
        _uiState.update { it.copy(showAccessibilityHelpDialog = false) }
    }

    fun openShizukuOptionSheet() {
        _uiState.update { it.copy(showShizukuOptionSheet = true) }
    }

    fun dismissShizukuOptionSheet() {
        _uiState.update { it.copy(showShizukuOptionSheet = false) }
    }

    fun requestShizukuPermission() {
        cacheCleaner.requestPermission()
    }

    fun toggleWhitelist(packageName: String) {
        viewModelScope.launch {
            preferencesRepository.toggleWhitelist(packageName)
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { current ->
            recomputeDerivedState(current.copy(searchQuery = query))
        }
    }

    fun updateFilter(filter: AppFilter) {
        _uiState.update { current ->
            recomputeDerivedState(current.copy(selectedFilter = filter))
        }
    }

    fun updateSort(sort: AppSort) {
        _uiState.update { current ->
            recomputeDerivedState(current.copy(selectedSort = sort))
        }
    }

    fun cycleThemeMode() {
        val next = when (_uiState.value.themeMode) {
            ThemeMode.SYSTEM -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.LIGHT
            ThemeMode.LIGHT -> ThemeMode.SYSTEM
        }
        viewModelScope.launch {
            preferencesRepository.setThemeMode(next)
        }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun setAppClearing(packageName: String, clearing: Boolean) {
        _uiState.update { current ->
            val updated = current.allApps.map {
                if (it.packageName == packageName) it.copy(isClearing = clearing) else it
            }
            recomputeDerivedState(current.copy(allApps = updated))
        }
    }

    private fun recomputeDerivedState(state: MainUiState): MainUiState {
        val query = state.searchQuery.trim().lowercase()
        val filtered = state.allApps.asSequence()
            .filter { app ->
                when (state.selectedFilter) {
                    AppFilter.ALL -> true
                    AppFilter.USER -> !app.isSystemApp
                    AppFilter.SYSTEM -> app.isSystemApp
                    AppFilter.LARGE_CACHE -> app.cacheBytes >= LARGE_CACHE_THRESHOLD_BYTES
                    AppFilter.WHITELISTED -> app.isWhitelisted
                }
            }
            .filter { app ->
                if (query.isEmpty()) true
                else app.appName.lowercase().contains(query) || app.packageName.lowercase().contains(query)
            }
            .sortedWith(
                when (state.selectedSort) {
                    AppSort.LARGEST_CACHE -> compareByDescending<AppStorageInfo> { it.cacheBytes }
                        .thenByDescending { it.totalBytes }
                    AppSort.LARGEST_DATA -> compareByDescending<AppStorageInfo> { it.dataBytes }
                        .thenByDescending { it.cacheBytes }
                    AppSort.NAME -> compareBy<AppStorageInfo> { it.appName.lowercase() }
                }
            )
            .toList()

        val clearableTotal = state.allApps.sumOf { if (!it.isWhitelisted) it.cacheBytes else 0L }
        val allCacheTotal = state.allApps.sumOf { it.cacheBytes }

        return state.copy(
            filteredApps = filtered,
            totalClearableCacheBytes = clearableTotal,
            totalAllCacheBytes = allCacheTotal
        )
    }

    override fun onCleared() {
        super.onCleared()
        cacheCleaner.dispose()
    }

    companion object {
        private const val MIN_SPLASH_DURATION_MS = 1100L
        private const val LARGE_CACHE_THRESHOLD_BYTES = 100L * 1024L * 1024L
    }
}
