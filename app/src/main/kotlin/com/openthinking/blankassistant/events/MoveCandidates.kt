package com.openthinking.blankassistant.events

import android.content.Context
import com.openthinking.blankassistant.storage.MemoryMeta
import java.time.Instant
import java.time.ZoneId

/** Memories with a reminder still ahead, as things a "moved to 4:30" message could be about. Call off the main thread. */
object MoveCandidates {
    fun load(context: Context): List<Candidate> {
        val meta = MemoryMeta(context)
        val now = System.currentTimeMillis()
        return meta.reminders().filterValues { it > now }.map { (base, at) ->
            val text = (meta.caption(base) + "\n" + meta.ocr(base).orEmpty()).trim().take(300)
            Candidate(base, text, Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDateTime())
        }
    }
}
