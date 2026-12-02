package com.openthinking.blankassistant.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class BrainTest {
    private val kolkata = ZoneId.of("Asia/Kolkata")
    private val ny = ZoneId.of("America/New_York")

    @Test
    fun parsesCleanReminderWithZoneConversion() {
        val intent = Brain.parseResponse(
            """{"action":"REMINDER","title":"Call mom","when":"2026-12-03 18:30"}""",
            kolkata,
        )
        val expectedAt = LocalDateTime.of(2026, 12, 3, 18, 30).atZone(kolkata).toInstant().toEpochMilli()
        assertEquals(Intent(Action.REMINDER, "Call mom", expectedAt), intent)

        val nyIntent = Brain.parseResponse(
            """{"action":"REMINDER","title":"Call mom","when":"2026-12-03 18:30"}""",
            ny,
        )
        val nyAt = LocalDateTime.of(2026, 12, 3, 18, 30).atZone(ny).toInstant().toEpochMilli()
        assertEquals(nyAt, nyIntent?.at)
    }

    @Test
    fun parsesLenientFencesAndProse() {
        val raw = """
            Here is the result:
            ```json
            { "action": "event", "title": "  Dentist  ", "when": "2026-12-04T10:30" }
            ```
            Done.
        """.trimIndent()
        val expectedAt = LocalDateTime.of(2026, 12, 4, 10, 30).atZone(kolkata).toInstant().toEpochMilli()
        assertEquals(Intent(Action.EVENT, "Dentist", expectedAt), Brain.parseResponse(raw, kolkata))
    }

    @Test
    fun handlesNullAndLiteralNullWhen() {
        assertEquals(
            Intent(Action.TODO, "Buy milk", null),
            Brain.parseResponse("""{"action":"TODO","title":"Buy milk","when":null}""", kolkata),
        )
        assertEquals(
            Intent(Action.NOTE, "Wifi is bluebird", null),
            Brain.parseResponse("""{"action":"NOTE","title":"Wifi is bluebird","when":"null"}""", kolkata),
        )
    }

    @Test
    fun badWhenDropsTimestampButKeepsValidAction() {
        assertEquals(
            Intent(Action.TODO, "File taxes", null),
            Brain.parseResponse("""{"action":"TODO","title":"File taxes","when":"next week"}""", kolkata),
        )
    }

    @Test
    fun returnsNullOnUnparseableOrInvalidFields() {
        assertNull(Brain.parseResponse("", kolkata))
        assertNull(Brain.parseResponse("not json at all", kolkata))
        assertEquals(
            Intent(Action.REMINDER, "Call", null),
            Brain.parseResponse("""{"action":"REMINDER","title":"Call"}""", kolkata),
        )
        assertNull(Brain.parseResponse("""{"action":"REMINDER","title":"Call",""", kolkata))
        assertNull(Brain.parseResponse("""{"action":"UNKNOWN","title":"Test","when":null}""", kolkata))
        assertNull(Brain.parseResponse("""{"action":"NOTE","title":"   ","when":null}""", kolkata))
        assertNull(Brain.parseResponse("""{"action":"NOTE","when":null}""", kolkata))
    }
}
