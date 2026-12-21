package ir.cachex.cleaner.accessibility

import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

object CacheNodeMatcher {

    private val ALLOWED_SETTINGS_PACKAGES = setOf(
        "com.android.settings",
        "com.miui.securitycenter",
        "com.samsung.android.lool",
        "com.oplus.battery",
        "com.coloros.safecenter",
        "com.huawei.systemmanager",
        "com.iqoo.secure",
        "com.vivo.permissionmanager"
    )

    private val STORAGE_KEYWORDS = listOf(
        "storage & cache",
        "storage and cache",
        "storage usage",
        "app storage",
        "storage",
        "محل ذخیره",
        "حافظه و کش",
        "حافظه و حافظه پنهان",
        "فضای ذخیره",
        "فضای ذخیره‌سازی",
        "ذخیره‌سازی",
        "ذخیره سازی",
        "حافظه"
    )

    private val CLEAR_CACHE_KEYWORDS = listOf(
        "clear cache",
        "clear temporary data",
        "پاک کردن کش",
        "پاک کردن حافظه پنهان",
        "پاکسازی حافظه پنهان",
        "پاک‌سازی حافظه پنهان",
        "حذف حافظه پنهان",
        "پاکسازی کش",
        "پاک‌سازی کش",
        "حذف کش",
        "پاک کردن حافظه موقت",
        "حذف حافظه موقت"
    )

    /**
     * Strict safety guard: NEVER allow clicking any node or container whose text/description
     * mentions destructive or non-cache actions.
     */
    private val DANGEROUS_KEYWORDS = listOf(
        "clear data",
        "clear storage",
        "clear all data",
        "delete data",
        "erase data",
        "manage space",
        "manage storage",
        "uninstall",
        "force stop",
        "پاک کردن داده",
        "پاک کردن اطلاعات",
        "حذف داده",
        "حذف اطلاعات",
        "پاک کردن فضای ذخیره",
        "پاکسازی داده",
        "مدیریت فضا",
        "حذف نصب",
        "لغو نصب",
        "توقف اجباری",
        "توقف کامل"
    )

    fun isSettingsWindowPackage(packageName: CharSequence?): Boolean {
        val pkg = packageName?.toString() ?: return false
        return ALLOWED_SETTINGS_PACKAGES.contains(pkg) || pkg.contains("settings", ignoreCase = true)
    }

    sealed interface ActionMatch {
        data class ClickableNode(val node: AccessibilityNodeInfo) : ActionMatch
        data object AlreadyDisabled : ActionMatch
        data object NotFound : ActionMatch
    }

    fun findClearCacheButton(root: AccessibilityNodeInfo?): ActionMatch {
        if (root == null) return ActionMatch.NotFound
        val nodes = collectAllNodes(root)
        var foundDisabled = false

        for (node in nodes) {
            if (!node.isVisibleToUser) continue
            val ownText = extractNodeLabel(node)
            if (ownText.isEmpty()) continue
            if (containsDangerousKeyword(ownText)) continue

            val matchesCache = CLEAR_CACHE_KEYWORDS.any { kw ->
                ownText == kw || ownText.contains(kw)
            }
            if (!matchesCache) continue

            val clickable = findClickableTarget(node) ?: continue
            if (!clickable.isVisibleToUser) continue

            // Re-check entire subtree of the clickable container so we never trigger a dangerous row.
            val containerText = collectSubtreeText(clickable)
            if (containsDangerousKeyword(containerText)) continue

            if (clickable.isEnabled && node.isEnabled) {
                return ActionMatch.ClickableNode(clickable)
            } else {
                foundDisabled = true
            }
        }

        return if (foundDisabled) ActionMatch.AlreadyDisabled else ActionMatch.NotFound
    }

    fun findStorageEntry(root: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (root == null) return null
        val nodes = collectAllNodes(root)

        // Check longer/more-specific keywords first (e.g. "storage & cache" before "storage").
        for (keyword in STORAGE_KEYWORDS) {
            for (node in nodes) {
                if (!node.isVisibleToUser) continue
                val label = extractNodeLabel(node)
                if (label.isEmpty()) continue
                if (containsDangerousKeyword(label)) continue

                val matched = label == keyword || label.startsWith(keyword) || label.contains(keyword)
                if (!matched) continue

                val clickable = findClickableTarget(node) ?: continue
                if (!clickable.isVisibleToUser || !clickable.isEnabled) continue

                val containerText = collectSubtreeText(clickable)
                if (containsDangerousKeyword(containerText)) continue
                // Make sure we don't click "Clear cache" when looking for Storage.
                if (CLEAR_CACHE_KEYWORDS.any { containerText.contains(it) }) continue

                return clickable
            }
        }
        return null
    }

    private fun findClickableTarget(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth <= 3) {
            if (current.isClickable) return current
            current = current.parent
            depth++
        }
        return null
    }

    private fun collectAllNodes(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val result = ArrayList<AccessibilityNodeInfo>(64)
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            result.add(current)
            val count = current.childCount
            for (i in 0 until count) {
                current.getChild(i)?.let { queue.addLast(it) }
            }
        }
        return result
    }

    private fun collectSubtreeText(root: AccessibilityNodeInfo): String {
        val sb = StringBuilder()
        val nodes = collectAllNodes(root)
        for (n in nodes) {
            val t = extractNodeLabel(n)
            if (t.isNotEmpty()) {
                if (sb.isNotEmpty()) sb.append(' ')
                sb.append(t)
            }
        }
        return sb.toString()
    }

    private fun extractNodeLabel(node: AccessibilityNodeInfo): String {
        val text = normalizeText(node.text?.toString())
        val desc = normalizeText(node.contentDescription?.toString())
        return when {
            text.isNotEmpty() && desc.isNotEmpty() && text != desc -> "$text $desc"
            text.isNotEmpty() -> text
            else -> desc
        }
    }

    private fun containsDangerousKeyword(normalizedText: String): Boolean {
        if (normalizedText.isEmpty()) return false
        return DANGEROUS_KEYWORDS.any { dangerous ->
            normalizedText.contains(dangerous)
        }
    }

    fun normalizeText(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw
            .lowercase(Locale.ROOT)
            .replace('\u200c', ' ') // ZWNJ
            .replace('\u200f', ' ') // RLM
            .replace('\u064a', '\u06cc') // Arabic yeh -> Persian yeh
            .replace('\u0643', '\u06a9') // Arabic kaf -> Persian kaf
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
