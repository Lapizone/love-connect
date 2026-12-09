package com.loveconnect.core.common.time

import java.time.LocalDate
import java.time.Period
import java.time.YearMonth
import java.time.temporal.ChronoUnit

enum class MonthEndPolicy {
    /** If anniversary is the 31st, February's monthsary lands on Feb 28 (or Feb 29 in leap years). */
    LAST_DAY_OF_MONTH,
    /** If anniversary is the 31st and a month has fewer days, land on the 1st of the following month. */
    FIRST_OF_NEXT_MONTH,
}

data class RelationshipDuration(
    val years: Int,
    val months: Int,
    val days: Int,
    val totalDays: Long,
    val completedMonthsaries: Long,
)

data class UpcomingMilestone(
    val title: String,
    val date: LocalDate,
    val daysRemaining: Long,
    val kind: MilestoneKind,
)

enum class MilestoneKind {
    MONTHSARY,
    ANNIVERSARY,
    DAY_COUNT,
    CUSTOM,
}

object MonthsaryCalculator {

    private val DAY_MILESTONES = listOf(50L, 100L, 200L, 300L, 500L, 750L, 1000L, 1500L, 2000L, 3000L, 5000L)

    fun durationBetween(startDate: LocalDate, today: LocalDate): RelationshipDuration {
        if (today.isBefore(startDate)) {
            return RelationshipDuration(0, 0, 0, 0, 0)
        }
        val period = Period.between(startDate, today)
        val totalDays = ChronoUnit.DAYS.between(startDate, today)
        val completedMonths = period.years.toLong() * 12L + period.months.toLong()
        return RelationshipDuration(
            years = period.years,
            months = period.months,
            days = period.days,
            totalDays = totalDays,
            completedMonthsaries = completedMonths,
        )
    }

    fun monthsaryDateForOffset(
        startDate: LocalDate,
        monthsOffset: Long,
        policy: MonthEndPolicy = MonthEndPolicy.LAST_DAY_OF_MONTH,
    ): LocalDate {
        require(monthsOffset >= 0) { "monthsOffset must be non-negative" }
        val targetYm = YearMonth.from(startDate).plusMonths(monthsOffset)
        val desiredDay = startDate.dayOfMonth
        val lastDay = targetYm.lengthOfMonth()
        return when {
            desiredDay <= lastDay -> targetYm.atDay(desiredDay)
            policy == MonthEndPolicy.LAST_DAY_OF_MONTH -> targetYm.atEndOfMonth()
            else -> targetYm.plusMonths(1).atDay(1)
        }
    }

    fun nextMonthsary(
        startDate: LocalDate,
        today: LocalDate,
        policy: MonthEndPolicy = MonthEndPolicy.LAST_DAY_OF_MONTH,
    ): UpcomingMilestone {
        val approxMonths = maxOf(1L, ChronoUnit.MONTHS.between(YearMonth.from(startDate).atDay(1), YearMonth.from(today).atDay(1)))
        var offset = maxOf(1L, approxMonths - 1L)
        while (true) {
            val candidate = monthsaryDateForOffset(startDate, offset, policy)
            if (!candidate.isBefore(today)) {
                val isAnniversary = offset % 12L == 0L
                val title = if (isAnniversary) {
                    val yr = offset / 12L
                    "${ordinal(yr)} Anniversary"
                } else {
                    "${ordinal(offset)} Monthsary"
                }
                return UpcomingMilestone(
                    title = title,
                    date = candidate,
                    daysRemaining = ChronoUnit.DAYS.between(today, candidate),
                    kind = if (isAnniversary) MilestoneKind.ANNIVERSARY else MilestoneKind.MONTHSARY,
                )
            }
            offset++
        }
    }

    fun nextAnniversary(
        startDate: LocalDate,
        today: LocalDate,
        policy: MonthEndPolicy = MonthEndPolicy.LAST_DAY_OF_MONTH,
    ): UpcomingMilestone {
        var yearOffset = maxOf(1L, (today.year - startDate.year).toLong())
        while (true) {
            val candidate = monthsaryDateForOffset(startDate, yearOffset * 12L, policy)
            if (!candidate.isBefore(today)) {
                return UpcomingMilestone(
                    title = "${ordinal(yearOffset)} Anniversary",
                    date = candidate,
                    daysRemaining = ChronoUnit.DAYS.between(today, candidate),
                    kind = MilestoneKind.ANNIVERSARY,
                )
            }
            yearOffset++
        }
    }

    fun upcomingMilestones(
        startDate: LocalDate,
        today: LocalDate,
        policy: MonthEndPolicy = MonthEndPolicy.LAST_DAY_OF_MONTH,
        limit: Int = 5,
    ): List<UpcomingMilestone> {
        val items = mutableListOf<UpcomingMilestone>()
        val nextM = nextMonthsary(startDate, today, policy)
        val nextA = nextAnniversary(startDate, today, policy)
        items += nextM
        if (nextA.date != nextM.date) {
            items += nextA
        }

        val currentTotalDays = ChronoUnit.DAYS.between(startDate, today)
        DAY_MILESTONES
            .filter { it >= currentTotalDays }
            .take(3)
            .forEach { targetDays ->
                val date = startDate.plusDays(targetDays)
                items += UpcomingMilestone(
                    title = "$targetDays Days Together",
                    date = date,
                    daysRemaining = ChronoUnit.DAYS.between(today, date),
                    kind = MilestoneKind.DAY_COUNT,
                )
            }

        return items.sortedBy { it.date }.take(limit)
    }

    private fun ordinal(n: Long): String {
        val mod100 = n % 100
        val suffix = if (mod100 in 11..13) {
            "th"
        } else {
            when (n % 10) {
                1L -> "st"
                2L -> "nd"
                3L -> "rd"
                else -> "th"
            }
        }
        return "$n$suffix"
    }
}
