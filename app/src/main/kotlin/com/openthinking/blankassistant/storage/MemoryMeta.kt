package com.openthinking.blankassistant.storage

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteException
import com.openthinking.blankassistant.reminder.Repeat
import com.openthinking.blankassistant.reminder.Rule

/**
 * Per-screenshot extras that MediaStore has no place for: a text note, a pin, a reminder time, the OCR text, the voice note's transcript,
 * when it was marked handled and how its reminder repeats.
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

    /** When it was marked handled (epoch millis), or 0. */
    fun handledAt(base: String): Long = read(base, "handled_at") { it.getLong(0) } ?: 0L

    /** 0 clears it. */
    fun setHandled(base: String, at: Long) = write(base, "handled_at", at.coerceAtLeast(0L))

    /** How the reminder repeats, or null. */
    fun repeat(base: String): Rule? = Repeat.parse(read(base, "repeat") { it.getString(0) })

    /** The first time of the series, which every repeat is counted from (so a monthly 31st comes back after February). */
    fun repeatFrom(base: String): Long? = read(base, "repeat") { it.getString(0) }?.substringAfter('@', "")?.toLongOrNull()

    /** Stored as "MONTHLY@<first time>" so backups carry both in one value. No anchor when [from] is not a real time. */
    fun setRepeat(base: String, rule: Rule?, from: Long) =
        write(base, "repeat", rule?.let { if (from > 0L) "${it.name}@$from" else it.name })

    /** Whether the memory sits in the private vault. Mirrors the files: see CaptureStore.toVault. */
    fun vaulted(base: String): Boolean = read(base, "vault") { it.getInt(0) != 0 } ?: false

    fun setVault(base: String, on: Boolean) = write(base, "vault", if (on) 1 else 0)

    /** All pending reminders: base name to scheduled epoch millis. */
    fun reminders(): Map<String, Long> = db.rawQuery("SELECT base, remind_at FROM memory WHERE remind_at > 0", null).use { c ->
        buildMap { while (c.moveToNext()) put(c.getString(0), c.getLong(1)) }
    }

    /** Text OCR found in the image. null = not scanned yet, "" = scanned and nothing found. */
    fun ocr(base: String): String? = read(base, "ocr") { it.getString(0) }

    /** null means "not read yet", so the background job reads it again. */
    fun setOcr(base: String, text: String?) = write(base, "ocr", text)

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

    fun keptTodos(base: String): Set<String> = db.rawQuery("SELECT item FROM todo_state WHERE base=? AND state=1", arrayOf(base)).use { c ->
        buildSet { while (c.moveToNext()) add(c.getString(0)) }
    }

    fun dismissedTodos(base: String): Set<String> = db.rawQuery("SELECT item FROM todo_state WHERE base=? AND state=2", arrayOf(base)).use { c ->
        buildSet { while (c.moveToNext()) add(c.getString(0)) }
    }

    fun setTodoState(base: String, item: String, state: Int?) {
        if (state == null) {
            db.execSQL("DELETE FROM todo_state WHERE base=? AND item=?", arrayOf(base, item))
        } else {
            db.execSQL("INSERT OR REPLACE INTO todo_state(base, item, state) VALUES(?,?,?)", arrayOf<Any>(base, item, state))
        }
    }

    /** Calendar events this memory added (see AddEventActivity), so moving it can move them too. */
    fun eventIds(base: String): List<Long> = db.rawQuery("SELECT event_id FROM event_link WHERE base=?", arrayOf(base)).use { c ->
        buildList { while (c.moveToNext()) add(c.getLong(0)) }
    }

    fun linkEvent(base: String, id: Long) = db.execSQL("INSERT OR IGNORE INTO event_link(base, event_id) VALUES(?,?)", arrayOf<Any>(base, id))

    fun unlinkEvent(base: String, id: Long) = db.execSQL("DELETE FROM event_link WHERE base=? AND event_id=?", arrayOf<Any>(base, id))

    /** This memory's tags, oldest first. */
    fun tags(base: String): List<Tag> = db.rawQuery("SELECT name, kind FROM tag WHERE base=? ORDER BY rowid", arrayOf(base)).use { c ->
        buildList { while (c.moveToNext()) add(Tag(c.getString(0), c.getInt(1))) }
    }

    /** Adds a tag, trimmed. If the memory already has it in any case, the first spelling stays and only the kind changes. */
    fun addTag(base: String, name: String, kind: Int) {
        val n = name.trim()
        if (n.isEmpty()) return
        val same = tags(base).firstOrNull { it.name.equals(n, ignoreCase = true) }
        if (same == null) {
            db.execSQL("INSERT OR IGNORE INTO tag(base, name, kind) VALUES(?,?,?)", arrayOf<Any>(base, n, kind))
        } else {
            db.execSQL("UPDATE tag SET kind=? WHERE base=? AND name=?", arrayOf<Any>(kind, base, same.name))
        }
    }

    fun removeTag(base: String, name: String) = db.execSQL("DELETE FROM tag WHERE base=? AND name=?", arrayOf(base, name))

    /** Every tag name in use with its kind, most used first, for suggestions. A name that is a person anywhere counts as a person. */
    fun allTagNames(): List<Pair<String, Int>> =
        db.rawQuery("SELECT name, MAX(kind) FROM tag GROUP BY name ORDER BY COUNT(*) DESC, name", null).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0) to c.getInt(1)) }
        }

    fun forget(base: String) {
        db.beginTransaction()
        try {
            db.execSQL("DELETE FROM memory WHERE base=?", arrayOf(base))
            db.execSQL("DELETE FROM todo_done WHERE base=?", arrayOf(base))
            db.execSQL("DELETE FROM todo_state WHERE base=?", arrayOf(base))
            db.execSQL("DELETE FROM event_link WHERE base=?", arrayOf(base))
            db.execSQL("DELETE FROM tag WHERE base=?", arrayOf(base))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** Base names whose caption, OCR or transcript match what the user typed (see [SearchQuery]). Empty for blank input. */
    fun search(input: String): Set<String> {
        val match = SearchQuery.build(input) ?: return emptySet()
        return try {
            db.rawQuery("SELECT base FROM memory WHERE rowid IN (SELECT docid FROM memory_fts WHERE memory_fts MATCH ?)", arrayOf(match))
                .use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }
        } catch (e: SQLiteException) {
            emptySet()
        }
    }

    /** Everything at once, one query per table, for screens that show every memory. */
    fun all(): Map<String, MemoryRow> {
        val done = HashMap<String, MutableSet<String>>()
        db.rawQuery("SELECT base, item FROM todo_done", null).use { c ->
            while (c.moveToNext()) done.getOrPut(c.getString(0)) { mutableSetOf() }.add(c.getString(1))
        }
        val kept = HashMap<String, MutableSet<String>>()
        val dismissed = HashMap<String, MutableSet<String>>()
        db.rawQuery("SELECT base, item, state FROM todo_state", null).use { c ->
            while (c.moveToNext()) {
                val b = c.getString(0)
                val itm = c.getString(1)
                when (c.getInt(2)) {
                    STATE_KEPT -> kept.getOrPut(b) { mutableSetOf() }.add(itm)
                    STATE_DISMISSED -> dismissed.getOrPut(b) { mutableSetOf() }.add(itm)
                }
            }
        }
        val tags = HashMap<String, MutableSet<Tag>>()
        db.rawQuery("SELECT base, name, kind FROM tag ORDER BY rowid", null).use { c ->
            while (c.moveToNext()) tags.getOrPut(c.getString(0)) { linkedSetOf() }.add(Tag(c.getString(1), c.getInt(2)))
        }
        val rows = HashMap<String, MemoryRow>()
        db.rawQuery("SELECT base, caption, pinned, remind_at, ocr, app, transcript, handled_at, repeat, vault FROM memory", null).use { c ->
            fun str(i: Int) = if (c.isNull(i)) null else c.getString(i)
            while (c.moveToNext()) {
                val base = c.getString(0)
                rows[base] = MemoryRow(
                    base,
                    str(1),
                    c.getInt(2) != 0,
                    c.getLong(3),
                    str(4),
                    str(5),
                    str(6),
                    done[base].orEmpty(),
                    kept[base].orEmpty(),
                    dismissed[base].orEmpty(),
                    c.getLong(7),
                    str(8),
                    tags[base].orEmpty(),
                    c.getInt(9) != 0,
                )
            }
        }
        // Ticks, to-do states and tags can exist without a memory row (they do not create one).
        (done.keys + kept.keys + dismissed.keys + tags.keys).forEach { base ->
            rows.getOrPut(base) {
                MemoryRow(
                    base = base,
                    done = done[base].orEmpty(),
                    kept = kept[base].orEmpty(),
                    dismissed = dismissed[base].orEmpty(),
                    tags = tags[base].orEmpty(),
                )
            }
        }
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

    companion object {
        const val STATE_KEPT = 1
        const val STATE_DISMISSED = 2
    }
}
