package com.loveconnect.core.common.time

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.ceil

enum class GpsPausePreset(val minutes: Int, val label: String) {
    MINUTES_30(30, "30 min"),
    HOUR_1(60, "1 hour"),
    HOURS_2(120, "2 hours"),
    HOURS_4(240, "4 hours"),
    UNTIL_MIDNIGHT(-1, "Until midnight");

    companion object {
        fun fromMinutes(minutes: Int): GpsPausePreset =
            entries.firstOrNull { it.minutes == minutes } ?: HOUR_1
    }
}

object GpsPausePolicy {
    const val DEFAULT_PAUSE_MINUTES = 60

    fun computeResumeAtEpochMs(
        nowEpochMs: Long,
        durationMinutes: Int,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long {
        if (durationMinutes == GpsPausePreset.UNTIL_MIDNIGHT.minutes) {
            val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
            val nextMidnight = today.plusDays(1).atTime(LocalTime.MIDNIGHT).atZone(zoneId).toInstant().toEpochMilli()
            return nextMidnight
        }
        val clamped = durationMinutes.coerceIn(5, 24 * 60)
        return nowEpochMs + clamped * 60_000L
    }

    fun isPauseActive(pauseResumeAtEpochMs: Long, nowEpochMs: Long): Boolean =
        pauseResumeAtEpochMs > nowEpochMs

    fun remainingMillis(pauseResumeAtEpochMs: Long, nowEpochMs: Long): Long =
        (pauseResumeAtEpochMs - nowEpochMs).coerceAtLeast(0L)

    fun formatRemainingCountdown(pauseResumeAtEpochMs: Long, nowEpochMs: Long): String {
        val remMs = remainingMillis(pauseResumeAtEpochMs, nowEpochMs)
        if (remMs <= 0L) return "Resuming now"
        val totalMins = ceil(remMs / 60_000.0).toLong().coerceAtLeast(1L)
        val hours = totalMins / 60
        val mins = totalMins % 60
        return when {
            hours > 0 && mins > 0 -> "Resumes in ${hours}h ${mins}m"
            hours > 0 -> "Resumes in ${hours}h"
            else -> "Resumes in ${mins}m"
        }
    }
}
