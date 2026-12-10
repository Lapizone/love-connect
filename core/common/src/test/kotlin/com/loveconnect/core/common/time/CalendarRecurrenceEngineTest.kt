package com.loveconnect.core.common.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CalendarRecurrenceEngineTest {

    @Test
    fun `birthdays recur every year and compute age cleanly including Feb 29 clamping`() {
        val bday = CalendarEventSnapshot(
            id = "b1",
            title = "Alex's Birthday",
            dateIso = "2002-12-11",
            category = CalendarRecurrenceEngine.CATEGORY_BIRTHDAY,
        )
        val dec10 = LocalDate.of(2026, 12, 10)
        val dec11 = LocalDate.of(2026, 12, 11)
        assertTrue(CalendarRecurrenceEngine.occursOnDate(bday, dec11))
        assertTrue(CalendarRecurrenceEngine.occursOnDate(bday, LocalDate.of(2027, 12, 11)))
        assertFalse(CalendarRecurrenceEngine.occursOnDate(bday, dec10))
        assertEquals(24, CalendarRecurrenceEngine.turningAgeOn(bday, dec11))
        assertEquals(1L, CalendarRecurrenceEngine.daysUntilNext(bday, dec10))

        // Leap day birthday clamps to Feb 28 in non-leap year 2026
        val leapBday = CalendarEventSnapshot(
            id = "b2",
            title = "Leap Friend",
            dateIso = "2000-02-29",
            category = CalendarRecurrenceEngine.CATEGORY_BIRTHDAY,
        )
        assertTrue(CalendarRecurrenceEngine.occursOnDate(leapBday, LocalDate.of(2026, 2, 28)))
        assertNull(CalendarRecurrenceEngine.turningAgeOn(bday.copy(dateIso = "2026-12-11"), dec11))
    }

    @Test
    fun `activeUsBannerEvents shows tomorrow and today events persistently and hides day after`() {
        val today = LocalDate.of(2026, 12, 10)
        val events = listOf(
            CalendarEventSnapshot("e_past", "Yesterday dinner", "2026-12-09", "19:00", "DATE_NIGHT"),
            CalendarEventSnapshot("e_today", "Movie night", "2026-12-10", "20:00", "DATE_NIGHT"),
            CalendarEventSnapshot("e_tom_bday", "Jordan's Birthday", "2002-12-11", "", "BIRTHDAY"),
            CalendarEventSnapshot("e_later", "Next week trip", "2026-12-15", "09:00", "SHARED_EVENT"),
        )
        val active = CalendarRecurrenceEngine.activeUsBannerEvents(events, today)
        assertEquals(2, active.size)
        assertEquals("e_today", active[0].id)
        assertTrue(active[0].isToday)
        assertEquals("e_tom_bday", active[1].id)
        assertFalse(active[1].isToday)
        assertTrue(active[1].isBirthday)
        assertEquals(24, active[1].turningAge)

        // On Dec 12 (day after birthday), birthday is no longer active in Us banner
        val after = CalendarRecurrenceEngine.activeUsBannerEvents(events, LocalDate.of(2026, 12, 12))
        assertTrue(after.isEmpty())
    }

    @Test
    fun `buildSettingsBirthdaySnapshots generates stable recurring snapshots only for valid dates`() {
        val snaps = CalendarRecurrenceEngine.buildSettingsBirthdaySnapshots(
            myName = "Alex",
            myBirthdayIso = "2001-05-14",
            partnerName = "Sam",
            partnerBirthdayIso = "2002-12-11",
        )
        assertEquals(2, snaps.size)
        assertEquals("settings_bday_me", snaps[0].id)
        assertEquals("Alex's Birthday", snaps[0].title)
        assertEquals(CalendarRecurrenceEngine.CATEGORY_BIRTHDAY, snaps[0].category)
        assertEquals("settings_bday_partner", snaps[1].id)
        assertEquals("Sam's Birthday", snaps[1].title)

        val partial = CalendarRecurrenceEngine.buildSettingsBirthdaySnapshots(
            myName = "Alex",
            myBirthdayIso = "",
            partnerName = "Sam",
            partnerBirthdayIso = "not-a-date",
        )
        assertTrue(partial.isEmpty())
    }
}
