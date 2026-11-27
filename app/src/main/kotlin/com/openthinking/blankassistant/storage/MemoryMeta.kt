package com.openthinking.blankassistant.storage

import android.content.Context

/**
 * Per-screenshot extras that MediaStore has no place for: a text note, a pin, a reminder time, the OCR text and the voice note's transcript.
 * Keyed by the screenshot's base name (`Screenshot<N>`), which is unique inside the album.
 */
class MemoryMeta(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("memory_meta", Context.MODE_PRIVATE)

    init {
        // Text from older readers is poorer. Drop it so those screenshots get scanned again.
        // Bump the "ocr5:" key whenever the reader gets better.
        prefs.all.keys.filter { it.startsWith("ocr") && !it.startsWith("ocr5:") }.takeIf { it.isNotEmpty() }
            ?.let { old -> prefs.edit().apply { old.forEach(::remove) }.apply() }
    }

    fun caption(base: String): String = prefs.getString("cap:$base", "").orEmpty()

    fun setCaption(base: String, text: String) = prefs.edit().apply {
        if (text.isBlank()) remove("cap:$base") else putString("cap:$base", text)
    }.apply()

    fun pinned(base: String): Boolean = prefs.getBoolean("pin:$base", false)

    fun setPinned(base: String, pinned: Boolean) = prefs.edit().apply {
        if (pinned) putBoolean("pin:$base", true) else remove("pin:$base")
    }.apply()

    /** Epoch millis of the pending reminder, or 0. */
    fun reminderAt(base: String): Long = prefs.getLong("rem:$base", 0L)

    fun setReminderAt(base: String, at: Long) = prefs.edit().apply {
        if (at > 0L) putLong("rem:$base", at) else remove("rem:$base")
    }.apply()

    /** All pending reminders: base name to scheduled epoch millis. */
    fun reminders(): Map<String, Long> = prefs.all
        .filterKeys { it.startsWith("rem:") }
        .mapNotNull { (k, v) ->
            val at = (v as? Number)?.toLong() ?: return@mapNotNull null
            if (at > 0L) k.removePrefix("rem:") to at else null
        }.toMap()

    /** Text OCR found in the image. null = not scanned yet, "" = scanned and nothing found. */
    fun ocr(base: String): String? = prefs.getString("ocr5:$base", null)

    fun setOcr(base: String, text: String) = prefs.edit().putString("ocr5:$base", text).apply()

    /** Forget all OCR text, so the gallery reads every screenshot again. */
    fun clearOcr() = prefs.edit().apply { prefs.all.keys.filter { it.startsWith("ocr5:") }.forEach(::remove) }.apply()

    /** What the voice note says. null = not transcribed yet, "" = transcribed and silent. */
    /** Package name of the app the screenshot was taken in ("" when unknown). */
    fun app(base: String): String = prefs.getString("app:$base", "").orEmpty()

    fun setApp(base: String, pkg: String) = prefs.edit().putString("app:$base", pkg).apply()

    fun transcript(base: String): String? = prefs.getString("tr:$base", null)

    fun setTranscript(base: String, text: String) = prefs.edit().putString("tr:$base", text).apply()

    fun clearTranscript(base: String) = prefs.edit().remove("tr:$base").apply()

    /** To-dos ticked off. The to-dos themselves are found in the text each time (see Todos), so only this is stored. */
    fun doneTodos(base: String): Set<String> = prefs.getStringSet("done:$base", null).orEmpty()

    fun setTodoDone(base: String, item: String, done: Boolean) {
        val now = if (done) doneTodos(base) + item else doneTodos(base) - item
        prefs.edit().apply { if (now.isEmpty()) remove("done:$base") else putStringSet("done:$base", now) }.apply()
    }

    fun forget(base: String) = prefs.edit()
        .remove("cap:$base").remove("pin:$base").remove("rem:$base").remove("ocr5:$base").remove("app:$base").remove("tr:$base")
        .remove("done:$base").apply()
}
