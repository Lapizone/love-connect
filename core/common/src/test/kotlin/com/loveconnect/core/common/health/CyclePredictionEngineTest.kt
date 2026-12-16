package com.loveconnect.core.common.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class CyclePredictionEngineTest {

    @Test
    fun `returns null when no cycles logged`() {
        assertNull(CyclePredictionEngine.forecast(emptyList(), LocalDate.of(2026, 12, 9)))
    }

    @Test
    fun `forecasts steady 28 day cycle with high confidence`() {
        val starts = listOf(
            LocalDate.of(2026, 7, 1),
            LocalDate.of(2026, 7, 29),
            LocalDate.of(2026, 8, 26),
            LocalDate.of(2026, 9, 23),
            LocalDate.of(2026, 10, 21),
            LocalDate.of(2026, 11, 18),
        )
        val today = LocalDate.of(2026, 12, 2) // Day 15 -> Ovulation day!
        val forecast = CyclePredictionEngine.forecast(starts, today)
        assertNotNull(forecast)
        requireNotNull(forecast)

        assertEquals(28, forecast.averageCycleLength)
        assertEquals(ForecastConfidence.HIGH, forecast.confidence)
        assertEquals(LocalDate.of(2026, 12, 16), forecast.predictedNextPeriodStart)
        assertEquals(LocalDate.of(2026, 12, 2), forecast.estimatedOvulationDate)
        assertEquals(CyclePhase.OVULATORY, forecast.phase)
    }

    @Test
    fun `filters single statistical outlier cycle cleanly`() {
        // Four 28-day cycles + one 52-day outlier
        val starts = listOf(
            LocalDate.of(2026, 4, 1),
            LocalDate.of(2026, 4, 29),
            LocalDate.of(2026, 5, 27),
            LocalDate.of(2026, 6, 24),
            LocalDate.of(2026, 7, 22),
            LocalDate.of(2026, 9, 12), // 52-day outlier
            LocalDate.of(2026, 10, 10),
        )
        val forecast = CyclePredictionEngine.forecast(starts, LocalDate.of(2026, 10, 12))!!
        // Should stay close to 28-32, not wildly skewed to 40+
        assertEquals(true, forecast.averageCycleLength in 28..33)
        assertEquals(CyclePhase.MENSTRUAL, forecast.phase)
    }

    @Test
    fun `suppresses ovulation and fertile window when on birth control pills`() {
        val starts = listOf(
            LocalDate.of(2026, 10, 21),
            LocalDate.of(2026, 11, 18),
        )
        val ovulationDayInNatural = LocalDate.of(2026, 12, 2)
        val forecast = CyclePredictionEngine.forecast(
            periodStartDates = starts,
            today = ovulationDayInNatural,
            suppressOvulation = true,
        )!!
        assertEquals(true, forecast.ovulationSuppressed)
        assertEquals(CyclePhase.PILL_ACTIVE, forecast.phase)
        assertNull(forecast.estimatedOvulationDate)
        assertNull(forecast.fertileWindowStart)
        assertNull(forecast.fertileWindowEnd)
        assertEquals(LocalDate.of(2026, 12, 16), forecast.predictedNextPeriodStart)
    }
}
