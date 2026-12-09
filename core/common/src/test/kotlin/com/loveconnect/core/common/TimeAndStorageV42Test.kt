package com.loveconnect.core.common

import com.loveconnect.core.common.model.SfxSoundPack
import com.loveconnect.core.common.model.VaultScope
import com.loveconnect.core.common.storage.VaultStorageCalculator
import com.loveconnect.core.common.storage.VaultStorageItemSnapshot
import com.loveconnect.core.common.time.LoveTimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class TimeAndStorageV42Test {

    @Test
    fun formatHourMinute_handlesMidnightNoonAndAfternoonIn12hAnd24h() {
        assertEquals("12:00 AM", LoveTimeFormatter.formatHourMinute(0, 0, use24Hour = false))
        assertEquals("12:05 AM", LoveTimeFormatter.formatHourMinute(0, 5, use24Hour = false))
        assertEquals("9:30 AM", LoveTimeFormatter.formatHourMinute(9, 30, use24Hour = false))
        assertEquals("12:00 PM", LoveTimeFormatter.formatHourMinute(12, 0, use24Hour = false))
        assertEquals("7:45 PM", LoveTimeFormatter.formatHourMinute(19, 45, use24Hour = false))
        assertEquals("11:59 PM", LoveTimeFormatter.formatHourMinute(23, 59, use24Hour = false))

        assertEquals("00:00", LoveTimeFormatter.formatHourMinute(0, 0, use24Hour = true))
        assertEquals("09:30", LoveTimeFormatter.formatHourMinute(9, 30, use24Hour = true))
        assertEquals("19:45", LoveTimeFormatter.formatHourMinute(19, 45, use24Hour = true))
    }

    @Test
    fun formatStoredTimeLabel_convertsBetween24hAnd12hCleanly() {
        assertEquals("7:30 PM", LoveTimeFormatter.formatStoredTimeLabel("19:30", use24Hour = false))
        assertEquals("19:30", LoveTimeFormatter.formatStoredTimeLabel("7:30 PM", use24Hour = true))
        assertEquals("12:15 AM", LoveTimeFormatter.formatStoredTimeLabel("00:15", use24Hour = false))
        assertEquals("00:15", LoveTimeFormatter.formatStoredTimeLabel("12:15 AM", use24Hour = true))
        assertEquals("All day", LoveTimeFormatter.formatStoredTimeLabel("All day", use24Hour = false))
    }

    @Test
    fun formatEpochTime_usesPreferredClock() {
        val epoch = Instant.parse("2026-12-09T21:05:00Z").toEpochMilli()
        assertEquals("9:05 PM", LoveTimeFormatter.formatEpochTime(epoch, use24Hour = false, zoneId = ZoneOffset.UTC))
        assertEquals("21:05", LoveTimeFormatter.formatEpochTime(epoch, use24Hour = true, zoneId = ZoneOffset.UTC))
    }

    @Test
    fun vaultStorageSummary_computesAccuratePerScopeAndMediaBreakdown() {
        val items = listOf(
            VaultStorageItemSnapshot(VaultScope.SHARED, "image/jpeg", 500_000L, isCloudBacked = true),
            VaultStorageItemSnapshot(VaultScope.SHARED, "image/gif", 1_500_000L, isCloudBacked = true),
            VaultStorageItemSnapshot(VaultScope.PRIVATE_MINE, "video/mp4", 8_000_000L, isCloudBacked = false),
            VaultStorageItemSnapshot(VaultScope.FOR_PARTNER, "image/png", 2_000_000L, isCloudBacked = true),
        )
        val summary = VaultStorageCalculator.summarize(items, localCacheBytes = 12_000_000L)
        assertEquals(4, summary.totalItems)
        assertEquals(12_000_000L, summary.totalBytes)
        assertEquals(2, summary.photoCount)
        assertEquals(1, summary.videoCount)
        assertEquals(1, summary.gifCount)
        assertEquals(2, summary.sharedItems)
        assertEquals(2_000_000L, summary.sharedBytes)
        assertEquals(1, summary.privateItems)
        assertEquals(8_000_000L, summary.privateBytes)
        assertEquals(1, summary.forPartnerItems)
        assertEquals(2_000_000L, summary.forPartnerBytes)
        assertEquals(3, summary.cloudBackedItems)
        assertEquals("11.44 MB", VaultStorageCalculator.formatBytes(summary.totalBytes))
        assertEquals("512 B", VaultStorageCalculator.formatBytes(512L))
        assertEquals("2.0 KB", VaultStorageCalculator.formatBytes(2048L))
    }

    @Test
    fun sfxPacksIncludePlayfulPop() {
        assertTrue(SfxSoundPack.entries.any { it == SfxSoundPack.PLAYFUL_POP })
    }
}
