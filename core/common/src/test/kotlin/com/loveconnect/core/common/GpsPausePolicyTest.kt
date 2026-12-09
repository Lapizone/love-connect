package com.loveconnect.core.common

import com.loveconnect.core.common.model.GeofenceEvaluator
import com.loveconnect.core.common.model.SavedGeofence
import com.loveconnect.core.common.time.GpsPausePolicy
import com.loveconnect.core.common.time.GpsPausePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class GpsPausePolicyTest {

    @Test
    fun defaultPauseDurationIsExactlyOneHour() {
        assertEquals(60, GpsPausePolicy.DEFAULT_PAUSE_MINUTES)
        val now = 1_700_000_000_000L
        val resumeAt = GpsPausePolicy.computeResumeAtEpochMs(now, GpsPausePolicy.DEFAULT_PAUSE_MINUTES)
        assertEquals(now + 3_600_000L, resumeAt)
        assertTrue(GpsPausePolicy.isPauseActive(resumeAt, now + 1000L))
        assertFalse(GpsPausePolicy.isPauseActive(resumeAt, resumeAt))
    }

    @Test
    fun untilMidnightResolvesToNextLocalMidnight() {
        val zone = ZoneId.of("Asia/Manila")
        val now = ZonedDateTime.of(2026, 12, 9, 21, 30, 0, 0, zone).toInstant().toEpochMilli()
        val resumeAt = GpsPausePolicy.computeResumeAtEpochMs(now, GpsPausePreset.UNTIL_MIDNIGHT.minutes, zone)
        val expected = ZonedDateTime.of(2026, 12, 10, 0, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expected, resumeAt)
        assertEquals("Resumes in 2h 30m", GpsPausePolicy.formatRemainingCountdown(resumeAt, now))
    }

    @Test
    fun countdownFormattingHandlesHoursMinutesAndExpiry() {
        val now = 1_700_000_000_000L
        assertEquals("Resumes in 1h", GpsPausePolicy.formatRemainingCountdown(now + 3_600_000L, now))
        assertEquals("Resumes in 45m", GpsPausePolicy.formatRemainingCountdown(now + 45 * 60_000L, now))
        assertEquals("Resuming now", GpsPausePolicy.formatRemainingCountdown(now, now))
    }

    @Test
    fun geofenceEvaluatorMatchesWithinRadiusAndIgnoresDisabledOrFar() {
        val home = SavedGeofence("home", "Home", 14.5995, 120.9842, radiusMeters = 150f, notifyPartnerOnArrival = true)
        val workMuted = SavedGeofence("work", "Work", 14.5547, 121.0244, radiusMeters = 150f, notifyPartnerOnArrival = false)
        assertNotNull(GeofenceEvaluator.findArrivedGeofence(14.5998, 120.9843, listOf(home, workMuted)))
        assertNull(GeofenceEvaluator.findArrivedGeofence(14.5547, 121.0244, listOf(home, workMuted)))
        assertNull(GeofenceEvaluator.findArrivedGeofence(14.1153, 120.9621, listOf(home, workMuted)))
    }
}
