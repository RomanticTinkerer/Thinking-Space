package com.openthinking.blankassistant.reminder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class RepeatTest {
    private val zone = ZoneId.of("Asia/Kolkata")

    private fun at(year: Int, month: Int, day: Int, hour: Int = 9, z: ZoneId = zone) =
        LocalDateTime.of(year, month, day, hour, 0).atZone(z).toInstant().toEpochMilli()

    @Test fun daily() {
        val start = at(2026, 11, 7)
        assertEquals(at(2026, 11, 8), Repeat.next(start, Rule.DAILY, zone, start)) // strictly after now
        assertEquals(start, Repeat.next(start, Rule.DAILY, zone, start - 1)) // not due yet, so it is the next one
    }

    @Test fun weekly() {
        val start = at(2026, 11, 7)
        assertEquals(at(2026, 11, 14), Repeat.next(start, Rule.WEEKLY, zone, start))
    }

    @Test fun monthlyKeepsTheOriginalDay() {
        val start = at(2026, 1, 31)
        val feb = Repeat.next(start, Rule.MONTHLY, zone, start)
        assertEquals(at(2026, 2, 28), feb)
        val mar = Repeat.next(start, Rule.MONTHLY, zone, feb)
        assertEquals(at(2026, 3, 31), mar)
        assertEquals(at(2026, 4, 30), Repeat.next(start, Rule.MONTHLY, zone, mar))
    }

    @Test fun yearlyFromLeapDay() {
        val start = at(2028, 2, 29)
        assertEquals(at(2029, 2, 28), Repeat.next(start, Rule.YEARLY, zone, start))
        assertEquals(at(2032, 2, 29), Repeat.next(start, Rule.YEARLY, zone, at(2031, 3, 1)))
    }

    @Test fun farPastJumpsToFirstFutureOne() {
        assertEquals(at(2026, 11, 8), Repeat.next(at(2016, 1, 1), Rule.DAILY, zone, at(2026, 11, 7, 12)))
    }

    @Test fun dstKeepsLocalTime() {
        val ny = ZoneId.of("America/New_York")
        // Clocks go forward on 8 Mar 2026 and back on 1 Nov 2026.
        val spring = at(2026, 3, 7, z = ny)
        assertEquals(at(2026, 3, 8, z = ny), Repeat.next(spring, Rule.DAILY, ny, spring))
        val autumn = at(2026, 10, 31, z = ny)
        assertEquals(at(2026, 11, 1, z = ny), Repeat.next(autumn, Rule.DAILY, ny, autumn))
    }

    @Test fun parseNames() {
        assertEquals(Rule.WEEKLY, Repeat.parse("WEEKLY"))
        assertEquals(Rule.MONTHLY, Repeat.parse("monthly"))
        assertEquals(Rule.MONTHLY, Repeat.parse("MONTHLY@1769817600000")) // stored with the series start
        assertNull(Repeat.parse(null))
        assertNull(Repeat.parse("hourly"))
    }
}
