package com.openthinking.blankassistant.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class LegacyMetaTest {

    private val prefs: Map<String, Any?> = mapOf(
        "cap:Screenshot1" to "hello",
        "pin:Screenshot1" to true,
        "rem:Screenshot1" to 1_700_000_000_000L,
        "ocr5:Screenshot1" to "some text",
        "ocr4:Screenshot1" to "stale text",
        "app:Screenshot1" to "com.example.app",
        "tr:Screenshot1" to "",
        "done:Screenshot1" to setOf("buy milk", "call mum"),
        "ocr5:Screenshot2" to "",
        "ocr4:Screenshot3" to "only stale",
        "pin:Screenshot4" to "yes", // wrong type
        "cap:Screenshot4" to 42, // wrong type
        "rem:Screenshot4" to "soon", // wrong type
        "what:Screenshot4" to "unknown key",
        "nocolon" to "ignored",
    )

    @Test
    fun prefsBecomeRows() {
        val rows = LegacyMeta.toRows(prefs)
        assertEquals(
            MemoryRow(
                base = "Screenshot1",
                caption = "hello",
                pinned = true,
                remindAt = 1_700_000_000_000L,
                ocr = "some text",
                app = "com.example.app",
                transcript = "",
                done = setOf("buy milk", "call mum"),
            ),
            rows["Screenshot1"],
        )
        assertEquals(MemoryRow("Screenshot2", ocr = ""), rows["Screenshot2"])
        assertFalse("stale OCR alone makes no row", "Screenshot3" in rows)
        assertFalse("wrong types and unknown keys make no row", "Screenshot4" in rows)
        assertEquals(2, rows.size)
    }

    @Test
    fun emptyOcrIsNotNull() {
        val rows = LegacyMeta.toRows(prefs)
        assertEquals("", rows.getValue("Screenshot2").ocr)
        assertNull(rows.getValue("Screenshot2").transcript)
    }

    @Test
    fun roundTrip() {
        val rows = LegacyMeta.toRows(prefs)
        val map = LegacyMeta.toMap(rows.values)
        assertFalse(map.keys.any { it.startsWith("ocr4:") })
        assertEquals("", map["ocr5:Screenshot2"])
        assertEquals(rows, LegacyMeta.toRows(map))
    }

    @Test
    fun mergeFillsOnlyMissing() {
        val local = MemoryRow("S", caption = "mine", ocr = "", done = setOf("a"))
        val backup = MemoryRow("S", caption = "theirs", pinned = true, remindAt = 5L, ocr = "text", app = "pkg", transcript = "hi", done = setOf("b"))
        assertEquals(
            MemoryRow("S", caption = "mine", pinned = true, remindAt = 5L, ocr = "", app = "pkg", transcript = "hi", done = setOf("a", "b")),
            LegacyMeta.merge(local, backup),
        )
        assertEquals(backup, LegacyMeta.merge(null, backup))
    }
}
