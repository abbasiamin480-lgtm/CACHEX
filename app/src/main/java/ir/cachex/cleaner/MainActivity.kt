package ir.cachex.cleaner

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.cachex.cleaner.data.model.ThemeMode
import ir.cachex.cleaner.domain.ShizukuStatus
import ir.cachex.cleaner.ui.MainViewModel
import ir.cachex.cleaner.ui.screens.DashboardScreen
import ir.cachex.cleaner.ui.screens.SplashWaitingScreen
import ir.cachex.cleaner.ui.theme.CacheXTheme
import ir.cachex.cleaner.ui.util.openAccessibilitySettings
import ir.cachex.cleaner.ui.util.openAppSettings
import ir.cachex.cleaner.ui.util.openShizukuAppOrDownload
import ir.cachex.cleaner.ui.util.openUsageAccessSettings

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        // Hold native Android 12+ splash briefly until DataStore theme & initial permission check bootstrap
        splashScreen.setKeepOnScreenCondition {
            !viewModel.uiState.value.isSplashBootstrapped
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val isDarkTheme = uiState.showSplashOverlay || when (uiState.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> systemDark
            }

            // Keep system bar icon contrast aligned with the splash screen or active light/dark theme
            LaunchedEffect(isDarkTheme) {
                val barStyle = if (isDarkTheme) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) {
                // Proceed with auto-clean regardless of notification permission decision.
                viewModel.clearAllCaches()
            }

            var lastOpenedSettingsPackage by remember { mutableStateOf<String?>(null) }
            val lifecycleOwner = LocalLifecycleOwner.current

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        viewModel.onResumeRefresh()
                        lastOpenedSettingsPackage?.let { pkg ->
                            lastOpenedSettingsPackage = null
                            viewModel.refreshSingleApp(pkg)
                        }
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            CacheXTheme(themeMode = uiState.themeMode) {
                Crossfade(
                    targetState = uiState.showSplashOverlay,
                    animationSpec = tween(durationMillis = 550),
                    label = "splash_to_dashboard"
                ) { showingSplash ->
                    if (showingSplash) {
                        SplashWaitingScreen(
                            statusMessage = uiState.splashStatusMessage,
                            scanProgress = uiState.scanProgress,
                            scanTotal = uiState.scanTotal
                        )
                    } else {
                        DashboardScreen(
                            uiState = uiState,
                            onOpenUsageAccess = { openUsageAccessSettings(this@MainActivity) },
                            onOpenAccessibilityHelp = viewModel::openAccessibilityHelp,
                            onOpenAccessibilitySettings = { openAccessibilitySettings(this@MainActivity) },
                            onOpenCacheXAppInfo = { openAppSettings(this@MainActivity, packageName) },
                            onOpenShizukuOptions = viewModel::openShizukuOptionSheet,
                            onShizukuChipClick = {
                                if (uiState.shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED) {
                                    viewModel.requestShizukuPermission()
                                } else {
                                    viewModel.openShizukuOptionSheet()
                                }
                            },
                            onClearAllClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    uiState.hasAccessibilityAccess &&
                                    !uiState.shizukuStatus.isReady &&
                                    ContextCompat.checkSelfPermission(
                                        this@MainActivity,
                                        Manifest.permission.POST_NOTIFICATIONS
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.clearAllCaches()
                                }
                            },
                            onRescanClick = viewModel::rescanApps,
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            onFilterChange = viewModel::updateFilter,
                            onSortChange = viewModel::updateSort,
                            onClearSingleApp = viewModel::clearSingleAppCache,
                            onOpenAppSettings = { app ->
                                lastOpenedSettingsPackage = app.packageName
                                openAppSettings(this@MainActivity, app.packageName)
                            },
                            onToggleWhitelist = viewModel::toggleWhitelist,
                            onCancelBatchClear = viewModel::cancelBatchClear,
                            onDismissBatchResult = viewModel::dismissBatchResult,
                            onDismissCleaningGuide = viewModel::dismissCleaningGuide,
                            onDismissAccessibilityHelp = viewModel::dismissAccessibilityHelp,
                            onDismissShizukuOptions = viewModel::dismissShizukuOptionSheet,
                            onRequestShizukuPermission = viewModel::requestShizukuPermission,
                            onOpenShizukuApp = { openShizukuAppOrDownload(this@MainActivity) },
                            onOpenPackageSettingsByName = { pkg ->
                                lastOpenedSettingsPackage = pkg
                                openAppSettings(this@MainActivity, pkg)
                            },
                            onCycleTheme = viewModel::cycleThemeMode,
                            onConsumeSnackbar = viewModel::consumeSnackbar
                        )
                    }
                }
            }
        }
    }
}
