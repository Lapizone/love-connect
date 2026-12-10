package com.loveconnect.core.common.time

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

data class CalendarEventSnapshot(
    val id: String,
    val title: String,
    val dateIso: String,
    val timeLabel: String = "",
    val category: String = "SHARED_EVENT",
    val notes: String = "",
)

data class UsBannerEvent(
    val id: String,
    val title: String,
    val date: LocalDate,
    val timeLabel: String,
    val category: String,
    val notes: String,
    val isToday: Boolean,
    val isBirthday: Boolean,
    val turningAge: Int? = null,
)

/**
 * Pure recurring birthday + persistent Us-page event visibility logic:
 *  - Events with category == "BIRTHDAY" recur automatically every year on the same month & day
 *    (clamping Feb 29 -> Feb 28 in non-leap years) and compute "Turns X" when a birth year was given.
 *  - `activeUsBannerEvents()` surfaces ALL events occurring tomorrow (the day before) OR today,
 *    keeping them persistently displayed on the Us page until the end of the event's calendar day!
 */
object CalendarRecurrenceEngine {

    const val CATEGORY_BIRTHDAY = "BIRTHDAY"
    const val CATEGORY_DATE_NIGHT = "DATE_NIGHT"
    const val CATEGORY_MILESTONE = "MILESTONE"
    const val CATEGORY_SHARED_EVENT = "SHARED_EVENT"

    fun isRecurringBirthday(category: String): Boolean =
        category.equals(CATEGORY_BIRTHDAY, ignoreCase = true) ||
            category.equals("BIRTHDAY_YEARLY", ignoreCase = true)

    fun dateInYear(baseDate: LocalDate, year: Int): LocalDate {
        val ym = YearMonth.of(year, baseDate.monthValue)
        val clampedDay = baseDate.dayOfMonth.coerceAtMost(ym.lengthOfMonth())
        return LocalDate.of(year, baseDate.monthValue, clampedDay)
    }

    fun occursOnDate(event: CalendarEventSnapshot, targetDate: LocalDate): Boolean {
        val base = runCatching { LocalDate.parse(event.dateIso) }.getOrNull() ?: return false
        return if (isRecurringBirthday(event.category)) {
            dateInYear(base, targetDate.year) == targetDate
        } else {
            base == targetDate
        }
    }

    fun turningAgeOn(event: CalendarEventSnapshot, targetDate: LocalDate): Int? {
        if (!isRecurringBirthday(event.category)) return null
        val base = runCatching { LocalDate.parse(event.dateIso) }.getOrNull() ?: return null
        val age = targetDate.year - base.year
        return if (age in 1..120) age else null
    }

    fun nextOccurrence(event: CalendarEventSnapshot, today: LocalDate): LocalDate? {
        val base = runCatching { LocalDate.parse(event.dateIso) }.getOrNull() ?: return null
        if (!isRecurringBirthday(event.category)) {
            return if (!base.isBefore(today)) base else null
        }
        val thisYear = dateInYear(base, today.year)
        return if (!thisYear.isBefore(today)) thisYear else dateInYear(base, today.year + 1)
    }

    fun daysUntilNext(event: CalendarEventSnapshot, today: LocalDate): Long? {
        val next = nextOccurrence(event, today) ?: return null
        return ChronoUnit.DAYS.between(today, next)
    }

    /**
     * Converts birthdays configured in Settings into recurring yearly [CalendarEventSnapshot]s
     * so they auto-populate on both Shared Calendar and the Us "Happening & tomorrow" banner!
     */
    fun buildSettingsBirthdaySnapshots(
        myName: String,
        myBirthdayIso: String,
        partnerName: String,
        partnerBirthdayIso: String,
    ): List<CalendarEventSnapshot> = buildList {
        if (myBirthdayIso.isNotBlank() && runCatching { LocalDate.parse(myBirthdayIso) }.isSuccess) {
            val label = myName.trim().split(" ").firstOrNull().orEmpty().ifBlank { "My" }
            add(
                CalendarEventSnapshot(
                    id = "settings_bday_me",
                    title = "$label's Birthday",
                    dateIso = myBirthdayIso.trim(),
                    timeLabel = "",
                    category = CATEGORY_BIRTHDAY,
                    notes = "Auto-synced from Settings",
                ),
            )
        }
        if (partnerBirthdayIso.isNotBlank() && runCatching { LocalDate.parse(partnerBirthdayIso) }.isSuccess) {
            val label = partnerName.trim().split(" ").firstOrNull().orEmpty().ifBlank { "Partner" }
            add(
                CalendarEventSnapshot(
                    id = "settings_bday_partner",
                    title = "$label's Birthday",
                    dateIso = partnerBirthdayIso.trim(),
                    timeLabel = "",
                    category = CATEGORY_BIRTHDAY,
                    notes = "Auto-synced from Settings",
                ),
            )
        }
    }

    /**
     * Returns all calendar events (including recurring yearly birthdays) occurring TOMORROW or TODAY,
     * sorted with Today's active events first and Tomorrow's upcoming events right after.
     */
    fun activeUsBannerEvents(
        events: List<CalendarEventSnapshot>,
        today: LocalDate,
    ): List<UsBannerEvent> {
        val tomorrow = today.plusDays(1)
        return events.mapNotNull { evt ->
            val matchDate = when {
                occursOnDate(evt, today) -> today
                occursOnDate(evt, tomorrow) -> tomorrow
                else -> null
            } ?: return@mapNotNull null
            UsBannerEvent(
                id = evt.id,
                title = evt.title,
                date = matchDate,
                timeLabel = evt.timeLabel,
                category = evt.category,
                notes = evt.notes,
                isToday = matchDate == today,
                isBirthday = isRecurringBirthday(evt.category),
                turningAge = turningAgeOn(evt, matchDate),
            )
        }.sortedWith(compareByDescending<UsBannerEvent> { it.isToday }.thenBy { it.timeLabel.ifBlank { "99:99" } })
    }
}
