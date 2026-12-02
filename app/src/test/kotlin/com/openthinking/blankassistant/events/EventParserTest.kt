package com.openthinking.blankassistant.events

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class EventParserTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val now = LocalDateTime.of(2026, 11, 7, 12, 0).atZone(zone).toInstant().toEpochMilli()
    private fun parse(text: String) = EventParser.parse(text, now, zone, dayFirst = true)
    private fun CalendarEvent.startTime() = java.time.Instant.ofEpochMilli(start).atZone(zone).toLocalDateTime()

    @Test fun dateTimeAndLocation() {
        val e = parse("Birthday Party at Priya's\nFri, Nov 14 \u00b7 7:30 PM\nWhere: 12 Park Street").single()
        assertEquals("Birthday Party at Priya's", e.title)
        assertEquals(LocalDateTime.of(2026, 11, 14, 19, 30), e.startTime())
        assertEquals("12 Park Street", e.location)
    }

    @Test fun timeRangeInheritsPm() {
        val e = parse("Tech Talk\nSaturday, 22 November 2026\n7-9 PM").single()
        assertEquals(2 * 60 * 60 * 1000L, e.end - e.start)
    }

    @Test fun scheduleGivesOneEventPerTime() {
        assertEquals(3, parse("Day 1\nDec 3, 2026\n9:00 AM Registration\n10:00 AM Keynote\n12:30 PM Lunch").size)
    }

    @Test fun dateWithoutTimeIsAllDay() = assertTrue(parse("Hackathon\nNov 14 - 16").single().allDay)

    @Test fun lonelyTimeIsNotAnEvent() = assertTrue(parse("call the bank 5:30 PM").isEmpty())

    @Test fun syllabusKeepsEveryDate() {
        val text = (1..15).joinToString("\n") { "Quiz $it due Dec $it, 2026" }
        assertEquals(15, parse(text).size)
    }

    @Test fun estConvertsToLocalZone() {
        val e = parse("Call at 3 PM EST\nNov 14, 2026").single()
        assertEquals("Call", e.title)
        assertEquals(LocalDateTime.of(2026, 11, 15, 1, 30), e.startTime())
        assertEquals(ZoneId.of("America/New_York"), e.sourceZone)
        assertEquals("EST", e.sourceZoneLabel)
    }

    @Test fun istParsesAndConvertsFromDifferentLocalZone() {
        val local = parse("Standup 10:30 IST\nNov 14, 2026").single()
        assertEquals(LocalDateTime.of(2026, 11, 14, 10, 30), local.startTime())

        val ny = ZoneId.of("America/New_York")
        val remote = EventParser.parse("Standup 10:30 IST\nNov 14, 2026", now, ny, dayFirst = true).single()
        assertEquals(LocalDateTime.of(2026, 11, 14, 0, 0), Instant.ofEpochMilli(remote.start).atZone(ny).toLocalDateTime())
    }

    @Test fun gmtPlusOffsetConverts() {
        val utc = ZoneId.of("UTC")
        val e = EventParser.parse("Sync at 10:30 GMT+5:30\nNov 14, 2026", now, utc, dayFirst = true).single()
        assertEquals(LocalDateTime.of(2026, 11, 14, 5, 0), Instant.ofEpochMilli(e.start).atZone(utc).toLocalDateTime())
    }

    @Test fun utcMinusOffsetConverts() {
        val e = parse("Sync at 10:30 UTC-4\nNov 14, 2026").single()
        assertEquals(LocalDateTime.of(2026, 11, 14, 20, 0), e.startTime())
    }

    @Test fun timeWithoutZoneIsUnchanged() {
        val e = parse("Call at 3 PM\nNov 14, 2026").single()
        assertEquals(LocalDateTime.of(2026, 11, 14, 15, 0), e.startTime())
        assertNull(e.sourceZone)
    }

    @Test fun wordsContainingZoneLettersAreNotZones() {
        val best = parse("Call at 3 PM BEST\nNov 14, 2026").single()
        assertEquals(LocalDateTime.of(2026, 11, 14, 15, 0), best.startTime())
        assertNull(best.sourceZone)

        val estimate = parse("Call at 3 PM ESTIMATE\nNov 14, 2026").single()
        assertEquals(LocalDateTime.of(2026, 11, 14, 15, 0), estimate.startTime())
        assertNull(estimate.sourceZone)
    }
}
