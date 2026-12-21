package ir.cachex.cleaner.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ir.cachex.cleaner.data.model.AppFilter
import ir.cachex.cleaner.data.model.AppSort
import ir.cachex.cleaner.data.model.AppStorageInfo
import ir.cachex.cleaner.data.model.ThemeMode
import ir.cachex.cleaner.ui.MainUiState
import ir.cachex.cleaner.ui.components.AccessibilityHelpDialog
import ir.cachex.cleaner.ui.components.AppStorageCard
import ir.cachex.cleaner.ui.components.BatchClearProgressDialog
import ir.cachex.cleaner.ui.components.BatchClearResultDialog
import ir.cachex.cleaner.ui.components.CleaningSetupBottomSheet
import ir.cachex.cleaner.ui.components.PermissionStatusRow
import ir.cachex.cleaner.ui.components.SearchFilterSortSection
import ir.cachex.cleaner.ui.components.ShizukuGuideBottomSheet
import ir.cachex.cleaner.ui.components.StorageSummaryCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    uiState: MainUiState,
    onOpenUsageAccess: () -> Unit,
    onOpenAccessibilityHelp: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenCacheXAppInfo: () -> Unit,
    onOpenShizukuOptions: () -> Unit,
    onShizukuChipClick: () -> Unit,
    onClearAllClick: () -> Unit,
    onRescanClick: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onFilterChange: (AppFilter) -> Unit,
    onSortChange: (AppSort) -> Unit,
    onClearSingleApp: (AppStorageInfo) -> Unit,
    onOpenAppSettings: (AppStorageInfo) -> Unit,
    onToggleWhitelist: (String) -> Unit,
    onCancelBatchClear: () -> Unit,
    onDismissBatchResult: () -> Unit,
    onDismissCleaningGuide: () -> Unit,
    onDismissAccessibilityHelp: () -> Unit,
    onDismissShizukuOptions: () -> Unit,
    onRequestShizukuPermission: () -> Unit,
    onOpenShizukuApp: () -> Unit,
    onOpenPackageSettingsByName: (String) -> Unit,
    onCycleTheme: () -> Unit,
    onConsumeSnackbar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            onConsumeSnackbar()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "کش‌ایکس",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "مدیریت و پاک‌سازی کش برنامه‌ها",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenShizukuOptions) {
                        Icon(
                            imageVector = Icons.Outlined.Terminal,
                            contentDescription = "تنظیمات اختیاری Shizuku"
                        )
                    }
                    IconButton(
                        onClick = onRescanClick,
                        enabled = !uiState.isScanning
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "اسکن مجدد"
                        )
                    }
                    IconButton(onClick = onCycleTheme) {
                        val themeIcon = when (uiState.themeMode) {
                            ThemeMode.SYSTEM -> Icons.Outlined.BrightnessAuto
                            ThemeMode.DARK -> Icons.Outlined.DarkMode
                            ThemeMode.LIGHT -> Icons.Outlined.LightMode
                        }
                        Icon(
                            imageVector = themeIcon,
                            contentDescription = "تغییر پوسته"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 4.dp,
                bottom = innerPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "permissions_row") {
                PermissionStatusRow(
                    hasUsageAccess = uiState.hasUsageAccess,
                    hasAccessibilityAccess = uiState.hasAccessibilityAccess,
                    shizukuStatus = uiState.shizukuStatus,
                    themeMode = uiState.themeMode,
                    onUsageAccessClick = onOpenUsageAccess,
                    onAccessibilityClick = onOpenAccessibilityHelp,
                    onShizukuChipClick = onShizukuChipClick
                )
            }

            if (!uiState.hasUsageAccess) {
                item(key = "usage_access_banner") {
                    ElevatedCard(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.elevatedCardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "برای مشاهده حجم کش و دیتای برنامه‌ها دسترسی آمار مصرف لازم است",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "روی دکمه زیر بزنید و دسترسی Usage Access را برای «کش‌ایکس» فعال کنید.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = onOpenUsageAccess,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("فعال‌سازی دسترسی آمار مصرف")
                            }
                        }
                    }
                }
            }

            item(key = "summary_card") {
                StorageSummaryCard(
                    deviceStorage = uiState.deviceStorage,
                    totalClearableCacheBytes = uiState.totalClearableCacheBytes,
                    whitelistedCount = uiState.whitelistedPackages.size,
                    isScanning = uiState.isScanning,
                    scanProgress = uiState.scanProgress,
                    scanTotal = uiState.scanTotal,
                    onClearAllClick = onClearAllClick,
                    onRescanClick = onRescanClick
                )
            }

            item(key = "search_filter_sort") {
                SearchFilterSortSection(
                    searchQuery = uiState.searchQuery,
                    selectedFilter = uiState.selectedFilter,
                    selectedSort = uiState.selectedSort,
                    resultCount = uiState.filteredApps.size,
                    onSearchQueryChange = onSearchQueryChange,
                    onFilterChange = onFilterChange,
                    onSortChange = onSortChange
                )
            }

            if (uiState.filteredApps.isEmpty() && !uiState.isScanning) {
                item(key = "empty_state") {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp)
                    ) {
                        Text(
                            text = "برنامه‌ای با این فیلتر پیدا نشد.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(
                    items = uiState.filteredApps,
                    key = { it.packageName }
                ) { app ->
                    AppStorageCard(
                        app = app,
                        themeMode = uiState.themeMode,
                        onClearCacheClick = onClearSingleApp,
                        onOpenSettingsClick = onOpenAppSettings,
                        onToggleWhitelist = onToggleWhitelist
                    )
                }
            }
        }
    }

    uiState.batchClearProgress?.let { progress ->
        BatchClearProgressDialog(
            progress = progress,
            onCancelClick = onCancelBatchClear
        )
    }

    uiState.batchClearSummary?.let { summary ->
        BatchClearResultDialog(
            summary = summary,
            onDismiss = onDismissBatchResult
        )
    }

    if (uiState.showAccessibilityHelpDialog) {
        AccessibilityHelpDialog(
            hasAccessibilityAccess = uiState.hasAccessibilityAccess,
            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
            onOpenCacheXAppInfo = onOpenCacheXAppInfo,
            onDismiss = onDismissAccessibilityHelp
        )
    }

    uiState.cleaningGuidePackage?.let { targetPkg ->
        CleaningSetupBottomSheet(
            targetPackageName = targetPkg,
            onOpenAccessibilityHelp = onOpenAccessibilityHelp,
            onOpenShizukuSetup = onOpenShizukuOptions,
            onOpenAppSettings = onOpenPackageSettingsByName,
            onDismiss = onDismissCleaningGuide
        )
    }

    if (uiState.showShizukuOptionSheet) {
        ShizukuGuideBottomSheet(
            shizukuStatus = uiState.shizukuStatus,
            targetPackageName = "",
            onRequestPermission = onRequestShizukuPermission,
            onOpenShizuku = onOpenShizukuApp,
            onOpenAppSettings = onOpenPackageSettingsByName,
            onDismiss = onDismissShizukuOptions
        )
    }
}
