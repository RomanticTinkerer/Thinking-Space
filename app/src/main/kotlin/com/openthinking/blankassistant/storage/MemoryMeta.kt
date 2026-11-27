package com.openthinking.blankassistant.storage

import android.content.Context
import android.database.Cursor

/**
 * Per-screenshot extras that MediaStore has no place for: a text note, a pin, a reminder time, the OCR text and the voice note's transcript.
 * Keyed by the screenshot's base name (`Screenshot<N>`), which is unique inside the album. Stored in [MemoryDb].
 */
class MemoryMeta(context: Context) {
    private val db = MemoryDb.get(context)

    private fun <T> read(base: String, col: String, get: (Cursor) -> T): T? =
        db.rawQuery("SELECT $col FROM memory WHERE base=?", arrayOf(base))
            .use { c -> if (c.moveToFirst() && !c.isNull(0)) get(c) else null }

    // col is always one of our own column names, never user input.
    private fun write(base: String, col: String, value: Any?) = db.execSQL(
        "INSERT INTO memory(base, $col) VALUES(?,?) ON CONFLICT(base) DO UPDATE SET $col=excluded.$col",
        arrayOf(base, value),
    )

    fun caption(base: String): String = read(base, "caption") { it.getString(0) }.orEmpty()

    fun setCaption(base: String, text: String) = write(base, "caption", text.ifBlank { null })

    fun pinned(base: String): Boolean = read(base, "pinned") { it.getInt(0) != 0 } ?: false

    fun setPinned(base: String, pinned: Boolean) = write(base, "pinned", if (pinned) 1 else 0)

    /** Epoch millis of the pending reminder, or 0. */
    fun reminderAt(base: String): Long = read(base, "remind_at") { it.getLong(0) } ?: 0L

    fun setReminderAt(base: String, at: Long) = write(base, "remind_at", at.coerceAtLeast(0L))

    /** All pending reminders: base name to scheduled epoch millis. */
    fun reminders(): Map<String, Long> = db.rawQuery("SELECT base, remind_at FROM memory WHERE remind_at > 0", null).use { c ->
        buildMap { while (c.moveToNext()) put(c.getString(0), c.getLong(1)) }
    }

    /** Text OCR found in the image. null = not scanned yet, "" = scanned and nothing found. */
    fun ocr(base: String): String? = read(base, "ocr") { it.getString(0) }

    fun setOcr(base: String, text: String) = write(base, "ocr", text)

    /** Forget all OCR text, so the gallery reads every screenshot again. */
    fun clearOcr() = db.execSQL("UPDATE memory SET ocr = NULL")

    fun setApp(base: String, pkg: String) = write(base, "app", pkg)

    /** What the voice note says. null = not transcribed yet, "" = transcribed and silent. */
    fun transcript(base: String): String? = read(base, "transcript") { it.getString(0) }

    fun setTranscript(base: String, text: String) = write(base, "transcript", text)

    fun clearTranscript(base: String) = write(base, "transcript", null)

    /** To-dos ticked off. The to-dos themselves are found in the text each time (see Todos), so only this is stored. */
    fun doneTodos(base: String): Set<String> = db.rawQuery("SELECT item FROM todo_done WHERE base=?", arrayOf(base)).use { c ->
        buildSet { while (c.moveToNext()) add(c.getString(0)) }
    }

    fun setTodoDone(base: String, item: String, done: Boolean) = db.execSQL(
        if (done) "INSERT OR IGNORE INTO todo_done(base, item) VALUES(?,?)" else "DELETE FROM todo_done WHERE base=? AND item=?",
        arrayOf(base, item),
    )

    fun forget(base: String) {
        db.beginTransaction()
        try {
            db.execSQL("DELETE FROM memory WHERE base=?", arrayOf(base))
            db.execSQL("DELETE FROM todo_done WHERE base=?", arrayOf(base))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** Everything at once, one query per table, for screens that show every memory. */
    fun all(): Map<String, MemoryRow> {
        val done = HashMap<String, MutableSet<String>>()
        db.rawQuery("SELECT base, item FROM todo_done", null).use { c ->
            while (c.moveToNext()) done.getOrPut(c.getString(0)) { mutableSetOf() }.add(c.getString(1))
        }
        val rows = HashMap<String, MemoryRow>()
        db.rawQuery("SELECT base, caption, pinned, remind_at, ocr, app, transcript FROM memory", null).use { c ->
            fun str(i: Int) = if (c.isNull(i)) null else c.getString(i)
            while (c.moveToNext()) {
                val base = c.getString(0)
                rows[base] = MemoryRow(base, str(1), c.getInt(2) != 0, c.getLong(3), str(4), str(5), str(6), done[base].orEmpty())
            }
        }
        // Ticks can exist without a memory row (ticking does not create one).
        done.forEach { (base, items) -> rows.getOrPut(base) { MemoryRow(base, done = items) } }
        return rows
    }

    /** Everything in the old prefs key layout, which backups still use. */
    fun exportLegacyMap(): Map<String, Any> = LegacyMeta.toMap(all().values)

    /** Merges old-layout entries (from a backup) in, filling only what is missing here. See [LegacyMeta.merge]. */
    fun mergeLegacy(map: Map<String, *>) {
        db.beginTransaction()
        try {
            val local = all()
            LegacyMeta.toRows(map).values.forEach { db.putRow(LegacyMeta.merge(local[it.base], it)) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
