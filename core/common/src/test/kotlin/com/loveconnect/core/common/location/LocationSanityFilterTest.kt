package com.loveconnect.core.common.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationSanityFilterTest {

    private val homeLat = 14.5995
    private val homeLng = 120.9842

    @Test
    fun `rejects coarse indoor cell-tower jump while sleeping`() {
        val filter = LocationSanityFilter()
        val anchor = filter.evaluate(
            LocationFixSample(homeLat, homeLng, accuracyMeters = 12f, speedMps = 0f, timestampMs = 1_000L),
        )
        assertTrue(anchor.accept)

        // 500m away with 90m cell-tower accuracy while sleeping -> must reject
        val cellJump = filter.evaluate(
            LocationFixSample(homeLat + 0.0045, homeLng + 0.0045, accuracyMeters = 90f, speedMps = 0f, timestampMs = 46_000L),
        )
        assertFalse(cellJump.accept)
        assertEquals("coarse_fallback", cellJump.reason)
        assertEquals(homeLat, cellJump.effectiveLatitude, 1e-6)
    }

    @Test
    fun `holds single wifi bounce in hysteresis and rejects when next fix returns home`() {
        val filter = LocationSanityFilter()
        assertTrue(
            filter.evaluate(
                LocationFixSample(homeLat, homeLng, accuracyMeters = 10f, speedMps = 0.1f, timestampMs = 1_000L),
            ).accept,
        )

        // Single 250m Wi-Fi bounce at 35m accuracy -> held in hysteresis
        val bounce = filter.evaluate(
            LocationFixSample(homeLat + 0.0022, homeLng, accuracyMeters = 35f, speedMps = 0f, timestampMs = 46_000L),
        )
        assertFalse(bounce.accept)
        assertEquals("hysteresis_pending", bounce.reason)

        // Next fix returns home -> stays anchored at home
        val backHome = filter.evaluate(
            LocationFixSample(homeLat + 0.00005, homeLng, accuracyMeters = 11f, speedMps = 0f, timestampMs = 91_000L),
        )
        assertTrue(backHome.accept)
        assertEquals(homeLat + 0.00005, backHome.effectiveLatitude, 1e-6)
    }

    @Test
    fun `accepts genuine movement after two consistent fixes`() {
        val filter = LocationSanityFilter()
        assertTrue(
            filter.evaluate(
                LocationFixSample(homeLat, homeLng, accuracyMeters = 10f, speedMps = 0f, timestampMs = 1_000L),
            ).accept,
        )

        val moveLat = homeLat + 0.0020 // ~220m away
        val moveLng = homeLng + 0.0010
        val firstMove = filter.evaluate(
            LocationFixSample(moveLat, moveLng, accuracyMeters = 30f, speedMps = 4.5f, timestampMs = 20_000L),
        )
        assertFalse(firstMove.accept)
        assertEquals("hysteresis_pending", firstMove.reason)

        val secondMove = filter.evaluate(
            LocationFixSample(moveLat + 0.0001, moveLng + 0.0001, accuracyMeters = 15f, speedMps = 4.2f, timestampMs = 24_000L),
        )
        assertTrue(secondMove.accept)
        assertEquals("confirmed_move", secondMove.reason)
        assertEquals(moveLat + 0.0001, secondMove.effectiveLatitude, 1e-6)
    }

    @Test
    fun `pins small stationary jitter without wandering`() {
        val filter = LocationSanityFilter()
        assertTrue(
            filter.evaluate(
                LocationFixSample(homeLat, homeLng, accuracyMeters = 12f, speedMps = 0f, timestampMs = 1_000L),
            ).accept,
        )

        // 10m drift with 25m accuracy while stationary -> pinned to anchor
        val jitter = filter.evaluate(
            LocationFixSample(homeLat + 0.00008, homeLng + 0.00005, accuracyMeters = 25f, speedMps = 0.2f, timestampMs = 46_000L),
        )
        assertTrue(jitter.accept)
        assertEquals("stationary_pin", jitter.reason)
        assertEquals(homeLat, jitter.effectiveLatitude, 1e-6)
        assertEquals(homeLng, jitter.effectiveLongitude, 1e-6)
    }
}
