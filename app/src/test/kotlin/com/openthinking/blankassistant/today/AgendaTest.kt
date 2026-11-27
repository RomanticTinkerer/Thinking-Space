package com.openthinking.blankassistant.today

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class AgendaTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val now = LocalDateTime.of(2026, 11, 7, 12, 0).atZone(zone).toInstant().toEpochMilli()

    private fun hoursBefore(h: Long) = now - h * 3600_000L
    private fun hoursAfter(h: Long) = now + h * 3600_000L
    private fun daysBefore(d: Long) = now - d * 86_400_000L

    @Test fun ordering() {
        val reminders = listOf(
            Entry("r1", "Dentist", hoursBefore(2), Kind.REMINDER),
            Entry("r2", "Call plumber", hoursAfter(5), Kind.REMINDER),
        )
        val todos = listOf(
            Entry("t1", "Buy groceries", hoursBefore(1), Kind.TODO),
            Entry("t2", "Pay electricity", hoursBefore(48), Kind.TODO),
            Entry("t3", "Submit report", hoursAfter(1), Kind.TODO),
            Entry("t4", "Book flight", hoursAfter(3), Kind.TODO),
        )

        val agenda = Agendas.build(reminders, todos, emptySet(), now, zone)

        // Overdue sorted descending (newest first).
        assertEquals(listOf("t1", "r1", "t2"), agenda.overdue.map { it.base })

        // Next sorted ascending (soonest first).
        assertEquals(listOf("t3", "t4", "r2"), agenda.next.map { it.base })
    }

    @Test fun maxCut() {
        val reminders = listOf(
            Entry("r1", "One", hoursAfter(1), Kind.REMINDER),
            Entry("r2", "Two", hoursAfter(2), Kind.REMINDER),
            Entry("r3", "Three", hoursAfter(3), Kind.REMINDER),
            Entry("r4", "Four", hoursAfter(4), Kind.REMINDER),
            Entry("r5", "Five", hoursAfter(5), Kind.REMINDER),
        )

        // Default max is 3.
        val defaultAgenda = Agendas.build(reminders, emptyList(), emptySet(), now, zone)
        assertEquals(3, defaultAgenda.next.size)
        assertEquals(listOf("r1", "r2", "r3"), defaultAgenda.next.map { it.base })

        // Explicit max of 2.
        val cutTwo = Agendas.build(reminders, emptyList(), emptySet(), now, zone, max = 2)
        assertEquals(listOf("r1", "r2"), cutTwo.next.map { it.base })

        // Explicit max of 10 returns all available.
        val cutTen = Agendas.build(reminders, emptyList(), emptySet(), now, zone, max = 10)
        assertEquals(5, cutTen.next.size)
    }

    @Test fun handledDropped() {
        val reminders = listOf(
            Entry("r1", "Water plants", hoursAfter(1), Kind.REMINDER),
            Entry("r2", "Feed cat", hoursAfter(2), Kind.REMINDER),
        )
        val todos = listOf(
            Entry("t1", "Check mail", hoursAfter(3), Kind.TODO),
        )
        val handled = setOf("r1", "t1")

        val agenda = Agendas.build(reminders, todos, handled, now, zone)

        // r1 dropped because handled; t1 kept because handled only applies to reminders; r2 kept.
        assertEquals(listOf("r2", "t1"), agenda.next.map { it.base })
    }

    @Test fun entriesOlderThanSevenDaysExcluded() {
        val sevenDaysMs = 7L * 86_400_000L
        val exactBoundary = now - sevenDaysMs
        val justInside = exactBoundary + 1000L
        val justOutside = exactBoundary - 1L
        val wayOld = daysBefore(10)

        val reminders = listOf(
            Entry("r_inside", "Recent overdue", justInside, Kind.REMINDER),
            Entry("r_boundary", "Boundary overdue", exactBoundary, Kind.REMINDER),
            Entry("r_just_outside", "Just expired", justOutside, Kind.REMINDER),
            Entry("r_way_old", "Way old", wayOld, Kind.REMINDER),
        )

        val agenda = Agendas.build(reminders, emptyList(), emptySet(), now, zone)

        assertEquals(listOf("r_inside", "r_boundary"), agenda.overdue.map { it.base })
    }

    @Test fun entryAtNowGoesToNext() {
        val atNow = Entry("r_now", "Right now", now, Kind.REMINDER)
        val agenda = Agendas.build(listOf(atNow), emptyList(), emptySet(), now, zone)

        assertTrue(agenda.overdue.isEmpty())
        assertEquals(listOf("r_now"), agenda.next.map { it.base })
    }

    @Test fun emptyInputs() {
        val agenda = Agendas.build(emptyList(), emptyList(), emptySet(), now, zone)
        assertTrue(agenda.overdue.isEmpty())
        assertTrue(agenda.next.isEmpty())
    }
}
