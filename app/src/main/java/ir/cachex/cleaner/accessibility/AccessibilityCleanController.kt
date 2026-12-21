package ir.cachex.cleaner.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.accessibility.AccessibilityNodeInfo
import ir.cachex.cleaner.MainActivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class CleanTarget(
    val packageName: String,
    val appName: String,
    val beforeCacheBytes: Long
)

enum class CleanStep {
    IDLE,
    OPENING_APP_INFO,
    LOOKING_FOR_STORAGE,
    LOOKING_FOR_CLEAR_CACHE,
    NAVIGATING_BACK
}

data class AccessibilityCleanState(
    val isRunning: Boolean = false,
    val isCancelling: Boolean = false,
    val currentPackage: String? = null,
    val currentAppName: String = "",
    val processedCount: Int = 0,
    val totalCount: Int = 0,
    val step: CleanStep = CleanStep.IDLE
)

data class AccessibilityCleanResult(
    val targets: List<CleanTarget>,
    val attemptedPackages: List<String>,
    val clickedClearCount: Int,
    val wasCancelled: Boolean
)

object AccessibilityCleanController {

    private const val STEP_TIMEOUT_MS = 2800L
    private const val POLL_INTERVAL_MS = 180L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(AccessibilityCleanState())
    val state: StateFlow<AccessibilityCleanState> = _state.asStateFlow()

    private val _results = MutableSharedFlow<AccessibilityCleanResult>(extraBufferCapacity = 4)
    val results: SharedFlow<AccessibilityCleanResult> = _results.asSharedFlow()

    @Volatile
    private var serviceRef: CacheCleanerAccessibilityService? = null

    @Volatile
    private var activeJob: Job? = null

    @Volatile
    private var windowPulseSignal: CompletableDeferred<Unit>? = null

    fun attachService(service: CacheCleanerAccessibilityService) {
        serviceRef = service
    }

    fun detachService(service: CacheCleanerAccessibilityService) {
        if (serviceRef === service) {
            serviceRef = null
        }
        if (_state.value.isRunning) {
            cancel()
        }
    }

    fun isServiceAttached(): Boolean = serviceRef != null

    fun onSettingsWindowEvent() {
        windowPulseSignal?.complete(Unit)
    }

    fun startCleaning(targets: List<CleanTarget>): Boolean {
        val service = serviceRef ?: return false
        if (targets.isEmpty() || _state.value.isRunning) return false

        activeJob?.cancel()
        activeJob = scope.launch {
            runQueue(service, targets)
        }
        return true
    }

    fun cancel() {
        if (!_state.value.isRunning) return
        _state.value = _state.value.copy(isCancelling = true)
        windowPulseSignal?.complete(Unit)
        activeJob?.cancel()
    }

    private suspend fun runQueue(
        service: CacheCleanerAccessibilityService,
        targets: List<CleanTarget>
    ) {
        val attempted = mutableListOf<String>()
        var clickedClearCount = 0
        var wasCancelled = false

        try {
            for ((index, target) in targets.withIndex()) {
                if (_state.value.isCancelling) {
                    wasCancelled = true
                    break
                }

                _state.value = AccessibilityCleanState(
                    isRunning = true,
                    isCancelling = false,
                    currentPackage = target.packageName,
                    currentAppName = target.appName,
                    processedCount = index,
                    totalCount = targets.size,
                    step = CleanStep.OPENING_APP_INFO
                )

                CleanProgressNotification.showProgress(
                    context = service,
                    currentIndex = index,
                    totalCount = targets.size,
                    appName = target.appName
                )

                attempted.add(target.packageName)

                val launched = openAppDetails(service, target.packageName)
                if (!launched) continue

                delay(320L)
                if (_state.value.isCancelling) {
                    wasCancelled = true
                    break
                }

                val outcome = processSingleApp(service)
                if (outcome.clickedClear) {
                    clickedClearCount++
                }

                if (_state.value.isCancelling) {
                    wasCancelled = true
                    break
                }

                if (outcome.enteredStorageSubScreen) {
                    _state.value = _state.value.copy(step = CleanStep.NAVIGATING_BACK)
                    service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                    delay(220L)
                }

                _state.value = _state.value.copy(processedCount = index + 1)
            }
        } catch (_: kotlinx.coroutines.CancellationException) {
            wasCancelled = true
        } finally {
            CleanProgressNotification.cancel(service)
            _state.value = AccessibilityCleanState()

            returnToCacheX(service)

            _results.tryEmit(
                AccessibilityCleanResult(
                    targets = targets,
                    attemptedPackages = attempted,
                    clickedClearCount = clickedClearCount,
                    wasCancelled = wasCancelled
                )
            )
        }
    }

    private data class SingleAppOutcome(
        val clickedClear: Boolean,
        val enteredStorageSubScreen: Boolean
    )

    private suspend fun processSingleApp(
        service: CacheCleanerAccessibilityService
    ): SingleAppOutcome {
        _state.value = _state.value.copy(step = CleanStep.LOOKING_FOR_STORAGE)

        var enteredStorage = false
        val deadlineFirstStep = System.currentTimeMillis() + STEP_TIMEOUT_MS

        while (System.currentTimeMillis() < deadlineFirstStep) {
            if (_state.value.isCancelling) return SingleAppOutcome(false, enteredStorage)

            val root = service.safeSettingsRoot()
            if (root != null) {
                // Step 1a: If Clear Cache is already directly visible on App Info, click it safely.
                when (val directCache = CacheNodeMatcher.findClearCacheButton(root)) {
                    is CacheNodeMatcher.ActionMatch.ClickableNode -> {
                        val clicked = directCache.node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                        if (clicked) {
                            delay(350L)
                            return SingleAppOutcome(clickedClear = true, enteredStorageSubScreen = false)
                        }
                    }
                    CacheNodeMatcher.ActionMatch.AlreadyDisabled -> {
                        return SingleAppOutcome(clickedClear = false, enteredStorageSubScreen = false)
                    }
                    CacheNodeMatcher.ActionMatch.NotFound -> Unit
                }

                // Step 1b: Otherwise locate and click the Storage entry.
                val storageNode = CacheNodeMatcher.findStorageEntry(root)
                if (storageNode != null) {
                    val clickedStorage = storageNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    if (clickedStorage) {
                        enteredStorage = true
                        break
                    }
                }
            }

            waitForWindowChangeOrTick()
        }

        if (!enteredStorage || _state.value.isCancelling) {
            return SingleAppOutcome(clickedClear = false, enteredStorageSubScreen = enteredStorage)
        }

        // Step 2: Inside Storage sub-screen, find and click ONLY the Clear Cache button.
        _state.value = _state.value.copy(step = CleanStep.LOOKING_FOR_CLEAR_CACHE)
        delay(280L)

        val deadlineSecondStep = System.currentTimeMillis() + STEP_TIMEOUT_MS
        while (System.currentTimeMillis() < deadlineSecondStep) {
            if (_state.value.isCancelling) return SingleAppOutcome(false, enteredStorage)

            val root = service.safeSettingsRoot()
            if (root != null) {
                when (val cacheMatch = CacheNodeMatcher.findClearCacheButton(root)) {
                    is CacheNodeMatcher.ActionMatch.ClickableNode -> {
                        val clicked = cacheMatch.node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                        if (clicked) {
                            delay(360L)
                            return SingleAppOutcome(clickedClear = true, enteredStorageSubScreen = true)
                        }
                    }
                    CacheNodeMatcher.ActionMatch.AlreadyDisabled -> {
                        return SingleAppOutcome(clickedClear = false, enteredStorageSubScreen = true)
                    }
                    CacheNodeMatcher.ActionMatch.NotFound -> Unit
                }
            }

            waitForWindowChangeOrTick()
        }

        return SingleAppOutcome(clickedClear = false, enteredStorageSubScreen = true)
    }

    private suspend fun waitForWindowChangeOrTick() {
        val signal = CompletableDeferred<Unit>()
        windowPulseSignal = signal
        withTimeoutOrNull(POLL_INTERVAL_MS) {
            signal.await()
        }
        windowPulseSignal = null
    }

    private fun openAppDetails(
        service: CacheCleanerAccessibilityService,
        packageName: String
    ): Boolean {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName")
        ).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
        }
        return runCatching {
            service.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun returnToCacheX(service: CacheCleanerAccessibilityService) {
        val intent = Intent(service, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }
        runCatching {
            service.startActivity(intent)
        }
    }
}
