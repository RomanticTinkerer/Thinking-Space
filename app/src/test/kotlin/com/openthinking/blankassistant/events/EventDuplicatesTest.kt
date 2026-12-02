package com.openthinking.blankassistant.events

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EventDuplicatesTest {
    private val start = 1_000_000L
    private val end = start + 3_600_000L

    private fun candidate(title: String, from: Long = start, to: Long = end, allDay: Boolean = false) =
        CalendarEvent(title, from, to, allDay, null, "")

    private fun existing(title: String, from: Long = start, to: Long = end, allDay: Boolean = false) =
        ExistingEvent(title, from, to, allDay)

    @Test fun exactMatchIsDuplicate() {
        assertTrue(isDuplicate(candidate("Team sync"), listOf(existing("Team sync"))))
    }

    @Test fun caseAndWhitespaceAreIgnored() {
        assertTrue(isDuplicate(candidate("  Team   Sync "), listOf(existing("team sync"))))
    }

    @Test fun differentTitleIsNotDuplicate() {
        assertFalse(isDuplicate(candidate("Team sync"), listOf(existing("Team lunch"))))
    }

    @Test fun nonOverlappingTimeIsNotDuplicate() {
        assertFalse(isDuplicate(candidate("Team sync"), listOf(existing("Team sync", end + 1, end + 3_600_000L))))
    }

    @Test fun allDayMatchIsDuplicate() {
        val dayStart = 86_400_000L
        val dayEnd = dayStart + 86_400_000L
        assertTrue(
            isDuplicate(
                candidate("Diwali", dayStart, dayEnd, allDay = true),
                listOf(existing("Diwali", dayStart, dayEnd, allDay = true)),
            ),
        )
    }

    @Test fun allDayAndTimedAreNotDuplicates() {
        assertFalse(
            isDuplicate(
                candidate("Diwali", start, end, allDay = true),
                listOf(existing("Diwali", start, end, allDay = false)),
            ),
        )
    }
}
