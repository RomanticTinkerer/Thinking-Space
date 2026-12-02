package com.openthinking.blankassistant.reminder

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId

class QuietTest {
    private val zone = ZoneId.of("Asia/Kolkata")

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0, z: ZoneId = zone) =
        LocalDateTime.of(year, month, day, hour, minute).atZone(z).toInstant().toEpochMilli()

    @Test fun wrapMidnightLateNightShiftsToNextDay() {
        // 23:30 with 22:00-07:00 gives 07:00 next day
        val input = at(2026, 11, 7, 23, 30)
        val expected = at(2026, 11, 8, 7, 0)
        assertEquals(expected, Quiet.shift(input, 22 * 60, 7 * 60, zone))
    }

    @Test fun wrapMidnightEarlyMorningShiftsToSameDay() {
        // 02:00 with 22:00-07:00 gives 07:00 the same day
        val input = at(2026, 11, 7, 2, 0)
        val expected = at(2026, 11, 7, 7, 0)
        assertEquals(expected, Quiet.shift(input, 22 * 60, 7 * 60, zone))
    }

    @Test fun beforeWindowUnchanged() {
        // 21:59 unchanged
        val input = at(2026, 11, 7, 21, 59)
        assertEquals(input, Quiet.shift(input, 22 * 60, 7 * 60, zone))
    }

    @Test fun endIsExclusiveUnchanged() {
        // 07:00 unchanged (end is exclusive)
        val input = at(2026, 11, 7, 7, 0)
        assertEquals(input, Quiet.shift(input, 22 * 60, 7 * 60, zone))
    }

    @Test fun nonWrappingWindow() {
        // 13:00 to 14:00
        val start = 13 * 60
        val end = 14 * 60
        val inside = at(2026, 11, 7, 13, 30)
        val expected = at(2026, 11, 7, 14, 0)
        assertEquals(expected, Quiet.shift(inside, start, end, zone))

        val before = at(2026, 11, 7, 12, 59)
        assertEquals(before, Quiet.shift(before, start, end, zone))

        val atEnd = at(2026, 11, 7, 14, 0)
        assertEquals(atEnd, Quiet.shift(atEnd, start, end, zone))
    }

    @Test fun startEqualsEndNoQuietHours() {
        val input = at(2026, 11, 7, 13, 30)
        assertEquals(input, Quiet.shift(input, 13 * 60, 13 * 60, zone))
    }

    @Test fun dstDayInNewYork() {
        val ny = ZoneId.of("America/New_York")
        // Clocks spring forward on 8 Mar 2026 (2am to 3am).
        // 23:30 on 7 Mar shifts to 07:00 on 8 Mar EDT.
        val springEve = at(2026, 3, 7, 23, 30, z = ny)
        val springExpected = at(2026, 3, 8, 7, 0, z = ny)
        assertEquals(springExpected, Quiet.shift(springEve, 22 * 60, 7 * 60, ny))

        // 01:30 on 8 Mar shifts to 07:00 on 8 Mar EDT.
        val springMorning = at(2026, 3, 8, 1, 30, z = ny)
        assertEquals(springExpected, Quiet.shift(springMorning, 22 * 60, 7 * 60, ny))

        // Clocks fall back on 1 Nov 2026 (2am to 1am).
        // 23:30 on 31 Oct shifts to 07:00 on 1 Nov EST.
        val fallEve = at(2026, 10, 31, 23, 30, z = ny)
        val fallExpected = at(2026, 11, 1, 7, 0, z = ny)
        assertEquals(fallExpected, Quiet.shift(fallEve, 22 * 60, 7 * 60, ny))
    }

    @Test fun fallBackOverlapEndsAfterAt() {
        val ny = ZoneId.of("America/New_York")
        // 01:10 happens twice on 1 Nov 2026. The second one (EST) must shift to 01:30 EST, not back to 01:30 EDT.
        val input = OffsetDateTime.parse("2026-11-01T01:10-05:00").toInstant().toEpochMilli()
        val expected = OffsetDateTime.parse("2026-11-01T01:30-05:00").toInstant().toEpochMilli()
        assertEquals(expected, Quiet.shift(input, 22 * 60, 90, ny))
    }
}
