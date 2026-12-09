package com.loveconnect.core.common.time

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Unified 12-hour (AM/PM default) and 24-hour time formatting + WhatsApp-style chat day dividers.
 */
object LoveTimeFormatter {

    private val FMT_12H = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
    private val FMT_24H = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val FMT_FULL_12H = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy · h:mm a", Locale.US)
    private val FMT_FULL_24H = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy · HH:mm", Locale.US)
    private val FMT_DIVIDER_SAME_YEAR = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
    private val FMT_DIVIDER_OTHER_YEAR = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)
    private val STORED_24H_RE = Regex("^(\\d{1,2}):(\\d{2})$")
    private val STORED_12H_RE = Regex("^(\\d{1,2}):(\\d{2})\\s*([AaPp][Mm])$")

    fun formatHourMinute(hour24: Int, minute: Int, use24Hour: Boolean = false): String {
        val h = hour24.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        if (use24Hour) {
            return String.format(Locale.US, "%02d:%02d", h, m)
        }
        val amPm = if (h < 12) "AM" else "PM"
        val h12 = when {
            h == 0 -> 12
            h > 12 -> h - 12
            else -> h
        }
        return String.format(Locale.US, "%d:%02d %s", h12, m, amPm)
    }

    fun formatEpochTime(
        epochMs: Long,
        use24Hour: Boolean = false,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        if (epochMs <= 0L) return ""
        val zdt = Instant.ofEpochMilli(epochMs).atZone(zoneId)
        return zdt.format(if (use24Hour) FMT_24H else FMT_12H)
    }

    /**
     * Full human-readable date and time shown when tapping a chat message bubble
     * (e.g. "Wed, Dec 9, 2026 · 8:15 PM" or "Wed, Dec 9, 2026 · 20:15").
     */
    fun formatFullDateTime(
        epochMs: Long,
        use24Hour: Boolean = false,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        if (epochMs <= 0L) return ""
        val zdt = Instant.ofEpochMilli(epochMs).atZone(zoneId)
        return zdt.format(if (use24Hour) FMT_FULL_24H else FMT_FULL_12H)
    }

    fun localDateForEpoch(
        epochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): LocalDate = Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDate()

    /**
     * WhatsApp-style calendar day divider label:
     *  - "Today" for the current calendar day
     *  - "Yesterday" for the previous calendar day
     *  - "Mon, Dec 7" for earlier dates in the same year
     *  - "Dec 7, 2025" for dates in a previous year
     */
    fun formatChatDayDivider(
        date: LocalDate,
        today: LocalDate = LocalDate.now(),
    ): String = when {
        date == today -> "Today"
        date == today.minusDays(1) -> "Yesterday"
        date.year == today.year -> date.format(FMT_DIVIDER_SAME_YEAR)
        else -> date.format(FMT_DIVIDER_OTHER_YEAR)
    }

    /**
     * Converts a stored time label like "19:30" or "7:30 PM" into the user's preferred 12h or 24h display.
     */
    fun formatStoredTimeLabel(rawLabel: String, use24Hour: Boolean = false): String {
        val trimmed = rawLabel.trim()
        if (trimmed.isEmpty()) return ""

        STORED_24H_RE.matchEntire(trimmed)?.let { m ->
            val h = m.groupValues[1].toIntOrNull() ?: return trimmed
            val min = m.groupValues[2].toIntOrNull() ?: return trimmed
            if (h in 0..23 && min in 0..59) {
                return formatHourMinute(h, min, use24Hour)
            }
        }

        STORED_12H_RE.matchEntire(trimmed)?.let { m ->
            val h12 = m.groupValues[1].toIntOrNull() ?: return trimmed
            val min = m.groupValues[2].toIntOrNull() ?: return trimmed
            val isPm = m.groupValues[3].equals("PM", ignoreCase = true)
            if (h12 in 1..12 && min in 0..59) {
                val h24 = when {
                    !isPm && h12 == 12 -> 0
                    isPm && h12 != 12 -> h12 + 12
                    else -> h12
                }
                return formatHourMinute(h24, min, use24Hour)
            }
        }
        return trimmed
    }

    fun quietHoursWindow(use24Hour: Boolean = false): String =
        if (use24Hour) "23:00 - 07:00" else "11:00 PM - 7:00 AM"
}
