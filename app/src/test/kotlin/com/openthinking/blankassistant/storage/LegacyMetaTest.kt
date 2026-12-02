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
        "kept:Screenshot1" to setOf("check mail"),
        "dis:Screenshot1" to setOf("not a task"),
        "hand:Screenshot1" to 1_700_000_100_000L,
        "rep:Screenshot1" to "WEEKLY",
        "vlt:Screenshot1" to true,
        "tag:Screenshot1" to linkedSetOf("1|Sam", "0| taxes ", "0|sam", "0|a|b", "0|", "nobar"),
        "ocr5:Screenshot2" to "",
        "ocr4:Screenshot3" to "only stale",
        "pin:Screenshot4" to "yes", // wrong type
        "cap:Screenshot4" to 42, // wrong type
        "rem:Screenshot4" to "soon", // wrong type
        "hand:Screenshot4" to "yes", // wrong type
        "rep:Screenshot4" to 7, // wrong type
        "tag:Screenshot4" to "1|Sam", // wrong type
        "vlt:Screenshot4" to "yes", // wrong type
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
                kept = setOf("check mail"),
                dismissed = setOf("not a task"),
                handledAt = 1_700_000_100_000L,
                repeat = "WEEKLY",
                tags = setOf(Tag("Sam", Tag.PERSON), Tag("taxes"), Tag("a|b")),
                vault = true,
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
        assertEquals(setOf("check mail"), map["kept:Screenshot1"])
        assertEquals(setOf("not a task"), map["dis:Screenshot1"])
        assertEquals(setOf("1|Sam", "0|taxes", "0|a|b"), map["tag:Screenshot1"])
        assertEquals(true, map["vlt:Screenshot1"])
        assertFalse("not vaulted leaves no key", "vlt:Screenshot2" in map)
        assertEquals(rows, LegacyMeta.toRows(map))
    }

    @Test
    fun mergeFillsOnlyMissing() {
        val local = MemoryRow("S", caption = "mine", ocr = "", done = setOf("a"), kept = setOf("k1"), dismissed = setOf("d1"))
        val backup = MemoryRow("S", caption = "theirs", pinned = true, remindAt = 5L, ocr = "text", app = "pkg", transcript = "hi", done = setOf("b"), kept = setOf("k2"), dismissed = setOf("d2"))
        assertEquals(
            MemoryRow("S", caption = "mine", pinned = true, remindAt = 5L, ocr = "", app = "pkg", transcript = "hi", done = setOf("a", "b"), kept = setOf("k1", "k2"), dismissed = setOf("d1", "d2")),
            LegacyMeta.merge(local, backup),
        )
        assertEquals(backup, LegacyMeta.merge(null, backup))
    }

    @Test
    fun handledAndRepeatLocalWins() {
        val backup = MemoryRow("S", handledAt = 9L, repeat = "YEARLY")
        assertEquals(backup, LegacyMeta.merge(MemoryRow("S"), backup))
        val local = MemoryRow("S", handledAt = 3L, repeat = "DAILY")
        assertEquals(local, LegacyMeta.merge(local, backup))
        assertEquals(local, LegacyMeta.merge(local, MemoryRow("S")))
    }

    @Test
    fun handledReminderStaysDoneAndOneTimeStaysOneTime() {
        val backup = MemoryRow("S", remindAt = 5L, repeat = "DAILY@5")
        assertEquals(0L, LegacyMeta.merge(MemoryRow("S", handledAt = 3L), backup).remindAt)
        assertNull(LegacyMeta.merge(MemoryRow("S", remindAt = 7L), backup).repeat)
    }

    @Test
    fun tagsJoinAndLocalWins() {
        val local = MemoryRow("S", tags = setOf(Tag("Sam", Tag.PERSON), Tag("work")))
        val backup = MemoryRow("S", tags = setOf(Tag("sam"), Tag("Taxes"), Tag("WORK", Tag.PERSON)))
        assertEquals(setOf(Tag("Sam", Tag.PERSON), Tag("work"), Tag("Taxes")), LegacyMeta.merge(local, backup).tags)
        assertEquals(backup.tags, LegacyMeta.merge(MemoryRow("S"), backup).tags)
    }

    @Test
    fun vaultFlagSticks() {
        assertEquals(true, LegacyMeta.merge(MemoryRow("S"), MemoryRow("S", vault = true)).vault)
        assertEquals(true, LegacyMeta.merge(MemoryRow("S", vault = true), MemoryRow("S")).vault)
        assertEquals(false, LegacyMeta.merge(MemoryRow("S"), MemoryRow("S")).vault)
    }
}
