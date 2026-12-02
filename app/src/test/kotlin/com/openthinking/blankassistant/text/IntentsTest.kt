package com.openthinking.blankassistant.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class IntentsTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    // Saturday 7 Nov 2026, 12:00 PM
    private val now = LocalDateTime.of(2026, 11, 7, 12, 0).atZone(zone).toInstant().toEpochMilli()

    private fun millis(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0) =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test fun bareEveningHour() {
        val found = Intents.find("remind me to call mom at 6", now, zone)
        assertEquals(Intents.Found(Intents.Kind.REMINDER, "Call mom", millis(2026, 11, 7, 18)), found)
    }

    @Test fun amTimeAlreadyPassedMovesToTomorrow() {
        val found = Intents.find("Remind me to call mom at 6 am.", now, zone)
        assertEquals(Intents.Found(Intents.Kind.REMINDER, "Call mom", millis(2026, 11, 8, 6)), found)
    }

    @Test fun pmTimeToday() {
        val found = Intents.find("Remind me to take medicine at 8:30 pm", now, zone)
        assertEquals(Intents.Found(Intents.Kind.REMINDER, "Take medicine", millis(2026, 11, 7, 20, 30)), found)
    }

    @Test fun tomorrowMorning() {
        val found = Intents.find("remind me tomorrow at 9 to pay rent", now, zone)
        assertEquals(Intents.Found(Intents.Kind.REMINDER, "Pay rent", millis(2026, 11, 8, 9)), found)
    }

    @Test fun weekdayWithoutClockDefaultsToNineAm() {
        val found = Intents.find("call the dentist on Friday", now, zone)
        assertEquals(Intents.Found(Intents.Kind.REMINDER, "Call the dentist", millis(2026, 11, 13, 9)), found)
    }

    @Test fun weekdayWithTime() {
        val found = Intents.find("Dentist appointment on Friday at 2:30 pm", now, zone)
        assertEquals(Intents.Found(Intents.Kind.REMINDER, "Dentist appointment", millis(2026, 11, 13, 14, 30)), found)
    }

    @Test fun relativeDuration() {
        val found = Intents.find("Remind me in 30 minutes to check the oven", now, zone)
        assertNotNull(found)
        assertEquals(Intents.Kind.REMINDER, found!!.kind)
        assertEquals("Check the oven", found.title)
        assertEquals(now + 30 * 60_000L, found.at)
    }

    @Test fun todoWithoutTime() {
        assertEquals(Intents.Found(Intents.Kind.TODO, "Buy milk", null), Intents.find("buy milk", now, zone))
        assertEquals(Intents.Found(Intents.Kind.TODO, "Buy groceries", null), Intents.find("remind me to buy groceries", now, zone))
        assertEquals(Intents.Found(Intents.Kind.TODO, "Need to renew my passport", null), Intents.find("I need to renew my passport", now, zone))
    }

    @Test fun todoWithDueDateBecomesReminder() {
        val found = Intents.find("Buy milk tomorrow", now, zone)
        assertEquals(Intents.Found(Intents.Kind.REMINDER, "Buy milk", millis(2026, 11, 8, 9)), found)
    }

    @Test fun chitchatAndQuestionsReturnNull() {
        assertNull(Intents.find("Just testing the microphone", now, zone))
        assertNull(Intents.find("I had a great lunch with Sam today", now, zone))
        assertNull(Intents.find("What time is the meeting tomorrow?", now, zone))
        assertNull(Intents.find("   ", now, zone))
    }

    @Test fun localTimeCheck() {
        val found = Intents.find("Remind me at 9 am to pay rent", now, zone)!!
        assertEquals(LocalDateTime.of(2026, 11, 8, 9, 0), Instant.ofEpochMilli(found.at!!).atZone(zone).toLocalDateTime())
    }
}
