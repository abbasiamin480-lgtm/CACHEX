package ir.cachex.cleaner

import ir.cachex.cleaner.accessibility.CacheNodeMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CacheNodeMatcherTest {

    @Test
    fun normalizeText_handlesZwnjAndArabicVariants() {
        assertEquals(
            "پاک سازی حافظه پنهان",
            CacheNodeMatcher.normalizeText("پاک\u200cسازی حافظه پنهان")
        )
        assertEquals(
            "ذخیره سازی",
            CacheNodeMatcher.normalizeText("ذخيره\u200cسازي")
        )
    }

    @Test
    fun isSettingsWindowPackage_acceptsKnownSettingsAndRejectsOthers() {
        assertTrue(CacheNodeMatcher.isSettingsWindowPackage("com.android.settings"))
        assertTrue(CacheNodeMatcher.isSettingsWindowPackage("com.miui.securitycenter"))
        assertTrue(CacheNodeMatcher.isSettingsWindowPackage("com.samsung.android.lool"))
        assertFalse(CacheNodeMatcher.isSettingsWindowPackage("ir.cachex.cleaner"))
        assertFalse(CacheNodeMatcher.isSettingsWindowPackage("com.whatsapp"))
    }
}
