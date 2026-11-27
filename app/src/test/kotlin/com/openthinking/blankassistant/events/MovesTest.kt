package com.openthinking.blankassistant.events

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class MovesTest {
    private val today = LocalDate.of(2026, 11, 27) // Friday

    @Test fun pickupMovedToBareTimeInheritsDateAndPm() {
        val candidate = Candidate("1", "School pickup 3 PM", today.atTime(15, 0))
        val move = Moves.find("pickup moved to 4:30", listOf(candidate), today)
        assertNotNull(move)
        assertEquals(candidate, move?.candidate)
        assertEquals(today.atTime(16, 30), move?.newAt)
    }

    @Test fun bareWeekdayKeepsTimeAndAdvancesDay() {
        // Today is Friday Nov 27; candidate is Saturday Nov 28 at 6 PM.
        // "moved to Sunday" moves to next Sunday Nov 29 at 18:00.
        val candidate = Candidate("2", "PS4 Sat 6 PM", today.plusDays(1).atTime(18, 0))
        val move = Moves.find("PS4 moved to Sunday", listOf(candidate), today)
        assertNotNull(move)
        assertEquals(candidate, move?.candidate)
        assertEquals(LocalDateTime.of(2026, 11, 29, 18, 0), move?.newAt)
    }

    @Test fun noSharedSubjectWordsReturnsNull() {
        val candidate = Candidate("1", "School pickup 3 PM", today.atTime(15, 0))
        val move = Moves.find("Dentist moved to 5", listOf(candidate), today)
        assertNull(move)
    }

    @Test fun noCueReturnsNull() {
        val candidate = Candidate("1", "School pickup 3 PM", today.atTime(15, 0))
        val move = Moves.find("pickup at 4:30", listOf(candidate), today)
        assertNull(move)
    }

    @Test fun picksCandidateWithMatchingSubject() {
        val c1 = Candidate("1", "School pickup 3 PM", today.atTime(15, 0))
        val c2 = Candidate("2", "Dentist appointment 5 PM", today.atTime(17, 0))
        val move = Moves.find("dentist rescheduled to tomorrow at 4 PM", listOf(c1, c2), today)
        assertNotNull(move)
        assertEquals(c2, move?.candidate)
        assertEquals(today.plusDays(1).atTime(16, 0), move?.newAt)
    }

    @Test fun tieBreakerPrefersNearestUpcoming() {
        val c1 = Candidate("1", "Team sync", today.plusDays(1).atTime(10, 0))
        val c2 = Candidate("2", "Team retrospective", today.plusDays(3).atTime(10, 0))
        val move = Moves.find("team moved to 11 AM", listOf(c1, c2), today)
        assertNotNull(move)
        assertEquals(c1, move?.candidate)
        assertEquals(today.plusDays(1).atTime(11, 0), move?.newAt)
    }

    @Test fun bareHourWithPmInheritance() {
        val candidate = Candidate("1", "Dentist 3 PM", today.atTime(15, 0))
        val move = Moves.find("Dentist moved to 5", listOf(candidate), today)
        assertNotNull(move)
        assertEquals(today.atTime(17, 0), move?.newAt)
    }

    @Test fun bareTimeTakesTheHalfOfDayNearestTheOldTime() {
        val candidate = Candidate("1", "Standup 11 AM", today.atTime(11, 0))
        assertEquals(today.atTime(13, 30), Moves.find("standup moved to 1:30", listOf(candidate), today)?.newAt)
    }

    @Test fun dayOfMonthIsNotReadAsAnHour() {
        val candidate = Candidate("1", "Dentist 3 PM", today.atTime(15, 0))
        assertEquals(null, Moves.find("dentist moved to 12 Dec", listOf(candidate), today))
    }
}
