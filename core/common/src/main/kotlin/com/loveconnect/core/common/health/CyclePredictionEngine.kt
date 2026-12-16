package com.loveconnect.core.common.health

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class CyclePhase(val displayName: String, val partnerCareHint: String) {
    MENSTRUAL(
        displayName = "Menstrual phase",
        partnerCareHint = "Rest, warmth, and gentle comfort go a long way today.",
    ),
    FOLLICULAR(
        displayName = "Follicular phase",
        partnerCareHint = "Energy is gradually climbing. Good days for outings and plans.",
    ),
    OVULATORY(
        displayName = "Fertile window",
        partnerCareHint = "Peak energy window. Review protection preferences if needed.",
    ),
    PILL_ACTIVE(
        displayName = "Hormonal balance",
        partnerCareHint = "Birth control pills suppress ovulation. Stay hydrated and keep the daily pill streak steady.",
    ),
    LUTEAL(
        displayName = "Luteal phase",
        partnerCareHint = "Energy may dip before the next cycle. Extra patience and favorite snacks help.",
    ),
}

enum class ForecastConfidence {
    LOW,
    MEDIUM,
    HIGH,
}

data class CycleForecast(
    val lastPeriodStart: LocalDate,
    val currentCycleDay: Int,
    val phase: CyclePhase,
    val averageCycleLength: Int,
    val averagePeriodLength: Int,
    val cycleVariabilityDays: Double,
    val predictedNextPeriodStart: LocalDate,
    val estimatedOvulationDate: LocalDate?,
    val fertileWindowStart: LocalDate?,
    val fertileWindowEnd: LocalDate?,
    val ovulationSuppressed: Boolean = false,
    val confidence: ForecastConfidence,
    val daysUntilNextPeriod: Long,
    val disclaimer: String = "Informational tracking only. Not a medical or contraceptive guarantee.",
)

/**
 * Pure on-device period & ovulation forecaster.
 * Uses a rolling trimmed window (last 6 cycles) with 2-sigma outlier exclusion so a single
 * unusual cycle does not skew future predictions.
 */
object CyclePredictionEngine {

    private const val DEFAULT_CYCLE_DAYS = 28
    private const val DEFAULT_PERIOD_DAYS = 5
    private const val LUTEAL_PHASE_DAYS = 14
    private const val MIN_VALID_CYCLE = 18
    private const val MAX_VALID_CYCLE = 55
    private const val ROLLING_WINDOW = 6

    fun forecast(
        periodStartDates: List<LocalDate>,
        today: LocalDate,
        loggedPeriodLengths: List<Int> = emptyList(),
        fallbackCycleLength: Int = DEFAULT_CYCLE_DAYS,
        suppressOvulation: Boolean = false,
    ): CycleForecast? {
        val sortedStarts = periodStartDates.distinct().sorted()
        if (sortedStarts.isEmpty()) return null

        val lastStart = sortedStarts.last()
        val rawIntervals = sortedStarts.zipWithNext { a, b ->
            ChronoUnit.DAYS.between(a, b).toInt()
        }.filter { it in MIN_VALID_CYCLE..MAX_VALID_CYCLE }

        val recent = rawIntervals.takeLast(ROLLING_WINDOW)
        val filtered = filterOutliers(recent)

        val avgCycle = if (filtered.isEmpty()) {
            fallbackCycleLength.coerceIn(21, 45)
        } else {
            filtered.average().roundToInt().coerceIn(21, 45)
        }

        val variability = if (filtered.size >= 2) {
            stdDev(filtered)
        } else {
            0.0
        }

        val avgPeriodLen = loggedPeriodLengths
            .filter { it in 2..10 }
            .takeLast(ROLLING_WINDOW)
            .takeIf { it.isNotEmpty() }
            ?.average()
            ?.roundToInt()
            ?: DEFAULT_PERIOD_DAYS

        val predictedNextStart = lastStart.plusDays(avgCycle.toLong())
        val ovulationDate = predictedNextStart.minusDays(LUTEAL_PHASE_DAYS.toLong())
        val fertileStart = ovulationDate.minusDays(5)
        val fertileEnd = ovulationDate.plusDays(1)

        val cycleDay = (ChronoUnit.DAYS.between(lastStart, today).toInt() + 1).coerceAtLeast(1)
        val phase = when {
            cycleDay <= avgPeriodLen -> CyclePhase.MENSTRUAL
            suppressOvulation -> CyclePhase.PILL_ACTIVE
            !today.isBefore(fertileStart) && !today.isAfter(fertileEnd) -> CyclePhase.OVULATORY
            today.isBefore(fertileStart) -> CyclePhase.FOLLICULAR
            else -> CyclePhase.LUTEAL
        }

        val confidence = when {
            filtered.size >= 4 && variability <= 2.5 -> ForecastConfidence.HIGH
            filtered.size >= 2 && variability <= 5.0 -> ForecastConfidence.MEDIUM
            else -> ForecastConfidence.LOW
        }

        return CycleForecast(
            lastPeriodStart = lastStart,
            currentCycleDay = cycleDay,
            phase = phase,
            averageCycleLength = avgCycle,
            averagePeriodLength = avgPeriodLen,
            cycleVariabilityDays = (variability * 10.0).roundToInt() / 10.0,
            predictedNextPeriodStart = predictedNextStart,
            estimatedOvulationDate = if (suppressOvulation) null else ovulationDate,
            fertileWindowStart = if (suppressOvulation) null else fertileStart,
            fertileWindowEnd = if (suppressOvulation) null else fertileEnd,
            ovulationSuppressed = suppressOvulation,
            confidence = confidence,
            daysUntilNextPeriod = ChronoUnit.DAYS.between(today, predictedNextStart),
        )
    }

    private fun filterOutliers(values: List<Int>): List<Int> {
        if (values.size < 4) return values
        val mean = values.average()
        val sd = stdDev(values)
        if (sd == 0.0) return values
        val kept = values.filter { abs(it - mean) <= 2.0 * sd }
        return kept.ifEmpty { values }
    }

    private fun stdDev(values: List<Int>): Double {
        if (values.size < 2) return 0.0
        val mean = values.average()
        val variance = values.sumOf { (it - mean) * (it - mean) } / values.size
        return sqrt(variance)
    }
}
