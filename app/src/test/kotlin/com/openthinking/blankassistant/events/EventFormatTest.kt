package com.openthinking.blankassistant.events

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

class EventFormatTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val now = LocalDateTime.of(2026, 11, 7, 12, 0).atZone(zone).toInstant().toEpochMilli()
    private fun parse(text: String) = EventParser.parse(text, now, zone, dayFirst = true).single()

    @Test fun timedEventKeepsOnlyFutureAlarms() {
        val e = parse("Party\nFri, Nov 7 \u00b7 12:30 PM") // half an hour from now
        assertEquals(listOf("At event time", "15 minutes before"), e.reminderOptions(now, zone).map { it.label })
        assertEquals("At event time", e.reminderOptions(now, zone).default()?.label)
    }

    @Test fun timedEventDefaultsToOneHourBefore() {
        assertEquals("1 hour before", parse("Party\nFri, Nov 14 \u00b7 7:30 PM").reminderOptions(now, zone).default()?.label)
    }

    @Test fun allDayEventRingsAtNine() {
        val o = parse("Diwali\nNov 14, 2026").reminderOptions(now, zone).default()!!
        assertEquals(LocalDateTime.of(2026, 11, 14, 9, 0), java.time.Instant.ofEpochMilli(o.at).atZone(zone).toLocalDateTime())
    }

    @Test fun pastEventHasNoAlarm() {
        assertTrue(parse("Old\nNov 1, 2026\n6 PM").reminderOptions(now, zone).isEmpty())
    }

    @Test fun whenText() {
        assertEquals("Sat, 14 Nov \u00b7 All day", parse("Diwali\nNov 14, 2026").whenText(zone, Locale.ENGLISH))
    }

    @Test fun deadlineTimedEventDefaultsToOneDayBefore() {
        val o = parse("Assignment due\nFri, Nov 14 \u00b7 7:30 PM").reminderOptions(now, zone).default()!!
        assertEquals("1 day before", o.label)
        assertEquals(LocalDateTime.of(2026, 11, 13, 19, 30), java.time.Instant.ofEpochMilli(o.at).atZone(zone).toLocalDateTime())
    }

    @Test fun deadlineAllDayEventDefaultsToNineAmDayBefore() {
        val o = parse("Application deadline\nNov 14, 2026").reminderOptions(now, zone).default()!!
        assertEquals("9 AM the day before", o.label)
        assertEquals(LocalDateTime.of(2026, 11, 13, 9, 0), java.time.Instant.ofEpochMilli(o.at).atZone(zone).toLocalDateTime())
    }

    @Test fun renewalAllDayEventAddsAndPrefersThirtyDaysBefore() {
        val options = parse("Passport renewal\nDec 20, 2026").reminderOptions(now, zone)
        assertTrue(options.any { it.label == "30 days before" })
        val o = options.default()!!
        assertEquals("30 days before", o.label)
        assertEquals(LocalDateTime.of(2026, 11, 20, 9, 0), java.time.Instant.ofEpochMilli(o.at).atZone(zone).toLocalDateTime())
    }

    @Test fun renewalTimedEventAddsAndPrefersThirtyDaysBeforeAtNine() {
        val options = parse("Warranty expires\nDec 20, 2026 \u00b7 6:00 PM").reminderOptions(now, zone)
        assertTrue(options.any { it.label == "30 days before" })
        val o = options.default()!!
        assertEquals("30 days before", o.label)
        assertEquals(LocalDateTime.of(2026, 11, 20, 9, 0), java.time.Instant.ofEpochMilli(o.at).atZone(zone).toLocalDateTime())
    }

    @Test fun whenTextShowsSourceAndLocalTimeWhenZoneDiffers() {
        val text = parse("Call at 3 PM EST\nNov 14, 2026").whenText(zone, Locale.ENGLISH).replace('\u202f', ' ')
        assertEquals("Sat, 14 Nov \u00b7 3:00 PM EST (1:30 AM IST)", text)
    }

    @Test fun whenTextOmitsDuplicateZoneWhenSameAsLocal() {
        val text = parse("Call at 10:30 IST\nNov 14, 2026").whenText(zone, Locale.ENGLISH).replace('\u202f', ' ')
        assertEquals("Sat, 14 Nov \u00b7 10:30 AM", text)
    }

    @Test fun whenTextShowsOffsetZoneAndLocalTime() {
        val text = parse("Sync at 10:30 UTC-4\nNov 14, 2026").whenText(zone, Locale.ENGLISH).replace('\u202f', ' ')
        assertEquals("Sat, 14 Nov \u00b7 10:30 AM UTC-4 (8:00 PM IST)", text)
    }
}
