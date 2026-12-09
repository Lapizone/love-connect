package com.loveconnect.core.common.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MonthsaryCalculatorTest {

    @Test
    fun `computes exact duration and total days`() {
        val start = LocalDate.of(2025, 1, 15)
        val today = LocalDate.of(2026, 5, 27)
        val d = MonthsaryCalculator.durationBetween(start, today)
        assertEquals(1, d.years)
        assertEquals(4, d.months)
        assertEquals(12, d.days)
        assertEquals(16L, d.completedMonthsaries)
        assertEquals(497L, d.totalDays)
    }

    @Test
    fun `handles month end 31st anniversary across February and leap years`() {
        val start = LocalDate.of(2023, 1, 31)
        // Non-leap Feb 2023 -> Feb 28
        assertEquals(
            LocalDate.of(2023, 2, 28),
            MonthsaryCalculator.monthsaryDateForOffset(start, 1, MonthEndPolicy.LAST_DAY_OF_MONTH),
        )
        // Leap Feb 2024 (13 months later) -> Feb 29
        assertEquals(
            LocalDate.of(2024, 2, 29),
            MonthsaryCalculator.monthsaryDateForOffset(start, 13, MonthEndPolicy.LAST_DAY_OF_MONTH),
        )
        // First-of-next-month policy -> Mar 1
        assertEquals(
            LocalDate.of(2023, 3, 1),
            MonthsaryCalculator.monthsaryDateForOffset(start, 1, MonthEndPolicy.FIRST_OF_NEXT_MONTH),
        )
    }

    @Test
    fun `identifies next monthsary and day milestones cleanly`() {
        val start = LocalDate.of(2026, 9, 1)
        val today = LocalDate.of(2026, 12, 9)
        val nextM = MonthsaryCalculator.nextMonthsary(start, today)
        assertEquals(LocalDate.of(2027, 1, 1), nextM.date)
        assertEquals("4th Monthsary", nextM.title)

        val upcoming = MonthsaryCalculator.upcomingMilestones(start, today)
        assertTrue(upcoming.any { it.title == "100 Days Together" && it.date == LocalDate.of(2026, 12, 10) })
    }
}
