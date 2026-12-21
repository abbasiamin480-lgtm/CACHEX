package ir.cachex.cleaner.ui.components

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ir.cachex.cleaner.data.model.AppFilter
import ir.cachex.cleaner.data.model.AppSort
import ir.cachex.cleaner.data.model.DeviceStorageSummary
import ir.cachex.cleaner.data.model.ThemeMode
import ir.cachex.cleaner.domain.ShizukuStatus
import ir.cachex.cleaner.ui.BatchClearProgress
import ir.cachex.cleaner.ui.BatchClearSummary
import ir.cachex.cleaner.ui.theme.CacheXColors
import ir.cachex.cleaner.ui.util.formatStorageSize

@Composable
fun PermissionStatusRow(
    hasUsageAccess: Boolean,
    shizukuStatus: ShizukuStatus,
    themeMode: ThemeMode,
    onUsageAccessClick: () -> Unit,
    onShizukuChipClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val successColor = if (isDark) CacheXColors.SuccessDark else CacheXColors.SuccessLight
    val warningColor = if (isDark) CacheXColors.WarningDark else CacheXColors.WarningLight

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        AssistChip(
            onClick = onUsageAccessClick,
            label = {
                Text(
                    text = if (hasUsageAccess) "آمار مصرف: فعال" else "نیاز به دسترسی آمار",
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = if (hasUsageAccess) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = if (hasUsageAccess) successColor else warningColor,
                    modifier = Modifier.size(16.dp)
                )
            },
            colors = AssistChipDefaults.assistChipColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f)
        )

        val shizukuLabel = when (shizukuStatus) {
            ShizukuStatus.READY_ROOT -> "Shizuku: آماده (Root)"
            ShizukuStatus.READY_SHELL -> "Shizuku: آماده"
            ShizukuStatus.PERMISSION_REQUIRED -> "Shizuku: نیاز به مجوز"
            ShizukuStatus.NOT_RUNNING -> "Shizuku: غیرفعال"
            ShizukuStatus.NOT_INSTALLED -> "Shizuku: نصب نیست"
        }

        AssistChip(
            onClick = onShizukuChipClick,
            label = {
                Text(
                    text = shizukuLabel,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = if (shizukuStatus.isReady) Icons.Outlined.Terminal else Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = if (shizukuStatus.isReady) successColor else warningColor,
                    modifier = Modifier.size(16.dp)
                )
            },
            colors = AssistChipDefaults.assistChipColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun StorageSummaryCard(
    deviceStorage: DeviceStorageSummary,
    totalClearableCacheBytes: Long,
    whitelistedCount: Int,
    isScanning: Boolean,
    scanProgress: Int,
    scanTotal: Int,
    onClearAllClick: () -> Unit,
    onRescanClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 3.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "کش قابل پاک‌سازی",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = formatStorageSize(totalClearableCacheBytes),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (whitelistedCount > 0) {
                        Text(
                            text = "$whitelistedCount برنامه در لیست سفید محفوظ است",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Storage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(
                                text = "فضای آزاد دستگاه",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = formatStorageSize(deviceStorage.freeBytes),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            if (deviceStorage.totalBytes > 0L) {
                Spacer(modifier = Modifier.height(12.dp))
                val usedRatio = (deviceStorage.usedBytes.toFloat() / deviceStorage.totalBytes.toFloat())
                    .coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { usedRatio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            if (isScanning) {
                Spacer(modifier = Modifier.height(12.dp))
                val scanRatio = if (scanTotal > 0) {
                    (scanProgress.toFloat() / scanTotal.toFloat()).coerceIn(0f, 1f)
                } else 0f
                Text(
                    text = if (scanTotal > 0) {
                        "در حال اسکن برنامه‌ها: $scanProgress از $scanTotal"
                    } else {
                        "در حال آماده‌سازی اسکن..."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { scanRatio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onClearAllClick,
                    enabled = !isScanning && totalClearableCacheBytes > 0L,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 12.dp, horizontal = 14.dp),
                    modifier = Modifier.weight(1.4f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CleaningServices,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "پاک کردن همه کش‌ها",
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                OutlinedButton(
                    onClick = onRescanClick,
                    enabled = !isScanning,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 12.dp, horizontal = 14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "اسکن مجدد",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
fun SearchFilterSortSection(
    searchQuery: String,
    selectedFilter: AppFilter,
    selectedSort: AppSort,
    resultCount: Int,
    onSearchQueryChange: (String) -> Unit,
    onFilterChange: (AppFilter) -> Unit,
    onSortChange: (AppSort) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = {
                Text(
                    text = "جستجوی نام برنامه یا پکیج...",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            leadingIcon = {
                Icon(imageVector = Icons.Outlined.Search, contentDescription = null)
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(imageVector = Icons.Outlined.Close, contentDescription = "پاک کردن جستجو")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(AppFilter.entries) { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { onFilterChange(filter) },
                    label = {
                        Text(
                            text = filter.labelFa,
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    shape = RoundedCornerShape(12.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                item {
                    Icon(
                        imageVector = Icons.Outlined.Sort,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                items(AppSort.entries) { sort ->
                    FilterChip(
                        selected = selectedSort == sort,
                        onClick = { onSortChange(sort) },
                        label = {
                            Text(
                                text = sort.labelFa,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        shape = RoundedCornerShape(10.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = "$resultCount برنامه",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun BatchClearProgressDialog(
    progress: BatchClearProgress,
    onCancelClick: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { /* Prevent accidental dismiss while cleaning */ },
        title = {
            Text(
                text = "در حال پاک‌سازی کش برنامه‌ها",
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (progress.isCancelling) {
                        "در حال لغو عملیات..."
                    } else {
                        "برنامه فعلی: ${progress.currentAppName}"
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                val ratio = if (progress.totalCount > 0) {
                    (progress.processedCount.toFloat() / progress.totalCount.toFloat()).coerceIn(0f, 1f)
                } else 0f
                LinearProgressIndicator(
                    progress = { ratio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${progress.processedCount} از ${progress.totalCount}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "آزاد شده: ${formatStorageSize(progress.freedSoFarBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onCancelClick,
                enabled = !progress.isCancelling
            ) {
                Text("لغو")
            }
        }
    )
}

@Composable
fun BatchClearResultDialog(
    summary: BatchClearSummary,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (summary.wasCancelled) "پاک‌سازی متوقف شد" else "پاک‌سازی کش تکمیل شد",
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "فضای واقعی آزاد شده: ${formatStorageSize(summary.freedBytes)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "تعداد برنامه‌های پاک‌شده: ${summary.clearedAppsCount}",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (summary.failedAppsCount > 0) {
                    Text(
                        text = "تعداد برنامه‌های ناموفق: ${summary.failedAppsCount}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("بسیار خب")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShizukuGuideBottomSheet(
    shizukuStatus: ShizukuStatus,
    targetPackageName: String,
    onRequestPermission: () -> Unit,
    onOpenShizuku: () -> Unit,
    onOpenAppSettings: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = "راه‌اندازی پاک‌سازی مستقیم با Shizuku",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))

            val description = when (shizukuStatus) {
                ShizukuStatus.NOT_INSTALLED ->
                    "برنامه Shizuku روی دستگاه نصب نیست. برای پاک‌سازی مستقیم کش بدون حذف اطلاعات (با دستور سیستمی --cache-only)، Shizuku را نصب و فعال کنید یا از بخش تنظیمات برنامه به‌صورت دستی کش را پاک کنید."
                ShizukuStatus.NOT_RUNNING ->
                    "برنامه Shizuku نصب است اما سرویس آن در حال اجرا نیست. وارد Shizuku شوید و سرویس را از طریق Wireless Debugging یا ADB استارت کنید."
                ShizukuStatus.PERMISSION_REQUIRED ->
                    "سرویس Shizuku فعال است! فقط کافی است مجوز دسترسی را به کش‌ایکس بدهید تا پاک‌سازی کش با یک لمس انجام شود."
                ShizukuStatus.READY_SHELL, ShizukuStatus.READY_ROOT ->
                    "سرویس Shizuku متصل و آماده است."
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED) {
                Button(
                    onClick = {
                        onRequestPermission()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("اعطای دسترسی Shizuku")
                }
            } else if (!shizukuStatus.isReady) {
                Button(
                    onClick = {
                        onOpenShizuku()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (shizukuStatus == ShizukuStatus.NOT_INSTALLED) "دریافت Shizuku"
                        else "باز کردن برنامه Shizuku"
                    )
                }
            }

            if (targetPackageName.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        onOpenAppSettings(targetPackageName)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("باز کردن تنظیمات برنامه (پاک‌سازی دستی)")
                }
            }
        }
    }
}
