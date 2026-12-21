package ir.cachex.cleaner

import ir.cachex.cleaner.ui.util.formatStorageSize
import org.junit.Assert.assertEquals
import org.junit.Test

class StorageCalculationTest {

    @Test
    fun formatStorageSize_formatsUnitsAccurately() {
        assertEquals("0 B", formatStorageSize(0L))
        assertEquals("512 B", formatStorageSize(512L))
        assertEquals("1 KB", formatStorageSize(1024L))
        assertEquals("125.0 MB", formatStorageSize(125L * 1024L * 1024L))
        assertEquals("1.50 GB", formatStorageSize((1.5 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun storageStatsMath_excludesCacheFromDataAndPreservesTotal() {
        val appBytes = 40_000_000L
        val rawDataBytes = 150_000_000L // Android StorageStats.dataBytes includes cacheBytes
        val cacheBytes = 35_000_000L

        val actualData = maxOf(0L, rawDataBytes - cacheBytes)
        val total = appBytes + rawDataBytes

        assertEquals(115_000_000L, actualData)
        assertEquals(190_000_000L, total)
        assertEquals(appBytes + actualData + cacheBytes, total)
    }

    @Test
    fun storageStatsMath_clampsNegativeDataToZero() {
        val rawDataBytes = 10_000L
        val cacheBytes = 25_000L
        assertEquals(0L, maxOf(0L, rawDataBytes - cacheBytes))
    }
}
