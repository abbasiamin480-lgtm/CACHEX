package ir.cachex.cleaner.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo

class CacheCleanerAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        AccessibilityCleanController.attachService(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!AccessibilityCleanController.state.value.isRunning) return
        val pkg = event?.packageName ?: rootInActiveWindow?.packageName
        if (CacheNodeMatcher.isSettingsWindowPackage(pkg)) {
            AccessibilityCleanController.onSettingsWindowEvent()
        }
    }

    override fun onInterrupt() {
        AccessibilityCleanController.cancel()
    }

    override fun onDestroy() {
        super.onDestroy()
        AccessibilityCleanController.detachService(this)
    }

    fun safeSettingsRoot(): AccessibilityNodeInfo? {
        val active = rootInActiveWindow
        if (active != null && CacheNodeMatcher.isSettingsWindowPackage(active.packageName)) {
            return active
        }
        val windowRoot = windows?.firstOrNull { window ->
            val root = window.root
            root != null && CacheNodeMatcher.isSettingsWindowPackage(root.packageName)
        }?.root
        return windowRoot
    }

    companion object {
        fun isEnabled(context: Context): Boolean {
            if (AccessibilityCleanController.isServiceAttached()) return true

            val expectedComponent = ComponentName(
                context,
                CacheCleanerAccessibilityService::class.java
            ).flattenToString()

            val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            if (am != null) {
                val enabledServices = runCatching {
                    am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                }.getOrDefault(emptyList())
                val foundInManager = enabledServices.any { info ->
                    val id = info.id ?: ""
                    id == expectedComponent ||
                        id.endsWith("/${CacheCleanerAccessibilityService::class.java.name}") ||
                        id.endsWith("/.accessibility.CacheCleanerAccessibilityService")
                }
                if (foundInManager) return true
            }

            val enabledSetting = runCatching {
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                )
            }.getOrNull() ?: return false

            return enabledSetting.split(':').any { entry ->
                entry.equals(expectedComponent, ignoreCase = true) ||
                    entry.endsWith("/${CacheCleanerAccessibilityService::class.java.name}", ignoreCase = true)
            }
        }
    }
}
