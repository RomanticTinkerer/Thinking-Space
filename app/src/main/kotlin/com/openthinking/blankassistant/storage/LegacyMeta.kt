package com.openthinking.blankassistant.storage

/** Everything stored for one memory. null ocr/transcript = not done yet, "" = done and empty. */
data class MemoryRow(
    val base: String,
    val caption: String? = null,
    val pinned: Boolean = false,
    val remindAt: Long = 0L,
    val ocr: String? = null,
    val app: String? = null,
    val transcript: String? = null,
    val done: Set<String> = emptySet(),
    val kept: Set<String> = emptySet(),
    val dismissed: Set<String> = emptySet(),
    val handledAt: Long = 0L,
    val repeat: String? = null,
    val tags: Set<Tag> = emptySet(),
    /** In the private vault instead of MediaStore. */
    val vault: Boolean = false,
)

/** A label on a memory. [kind] is [PLAIN] or [PERSON]. */
data class Tag(val name: String, val kind: Int = PLAIN) {
    companion object {
        const val PLAIN = 0
        const val PERSON = 1

        /** [extra] added to [tags], skipping names already there in any case, so the first spelling and kind win. */
        fun union(tags: Set<Tag>, extra: Collection<Tag>): Set<Tag> = extra.fold(tags) { acc, t ->
            if (acc.any { it.name.equals(t.name, ignoreCase = true) }) acc else acc + t
        }
    }
}

/**
 * The old SharedPreferences layout ("<prefix>:<base>" keys), kept for the one-time import and for backups,
 * whose JSON still uses these keys so old and new backups restore both ways.
 */
object LegacyMeta {
    /** Turns prefs-style entries into rows. Unknown keys, wrong value types and OCR from older readers (not "ocr5:") are dropped. */
    fun toRows(map: Map<String, *>): Map<String, MemoryRow> {
        val rows = HashMap<String, MemoryRow>()
        for ((key, v) in map) {
            val colon = key.indexOf(':')
            if (colon == -1) continue
            val base = key.substring(colon + 1)
            val r = rows[base] ?: MemoryRow(base)
            rows[base] = when (key.substring(0, colon)) {
                "cap" -> (v as? String)?.let { r.copy(caption = it) }
                "pin" -> (v as? Boolean)?.let { r.copy(pinned = it) }
                "rem" -> (v as? Number)?.let { r.copy(remindAt = it.toLong()) }
                "ocr5" -> (v as? String)?.let { r.copy(ocr = it) }
                "app" -> (v as? String)?.let { r.copy(app = it) }
                "tr" -> (v as? String)?.let { r.copy(transcript = it) }
                "done" -> (v as? Set<*>)?.let { s -> r.copy(done = s.filterIsInstance<String>().toSet()) }
                "kept" -> (v as? Set<*>)?.let { s -> r.copy(kept = s.filterIsInstance<String>().toSet()) }
                "dis" -> (v as? Set<*>)?.let { s -> r.copy(dismissed = s.filterIsInstance<String>().toSet()) }
                "hand" -> (v as? Number)?.let { r.copy(handledAt = it.toLong()) }
                "rep" -> (v as? String)?.let { r.copy(repeat = it) }
                "vlt" -> (v as? Boolean)?.let { r.copy(vault = it) }
                // "1|Sam" = person Sam, "0|taxes" = plain tag. Split at the first bar, so names may contain one.
                "tag" -> (v as? Set<*>)?.let { s ->
                    val parsed = s.filterIsInstance<String>().mapNotNull { e ->
                        val name = e.substringAfter('|', "").trim()
                        if (name.isEmpty()) null else Tag(name, if (e.substringBefore('|') == "1") Tag.PERSON else Tag.PLAIN)
                    }
                    r.copy(tags = Tag.union(emptySet(), parsed)).takeIf { it.tags.isNotEmpty() }
                }
                else -> null
            } ?: continue
        }
        return rows
    }

    /** Rows back to prefs-style entries, leaving out default values the way the old prefs did. */
    fun toMap(rows: Collection<MemoryRow>): Map<String, Any> {
        val map = HashMap<String, Any>()
        for (r in rows) {
            val b = r.base
            r.caption?.takeIf { it.isNotBlank() }?.let { map["cap:$b"] = it }
            if (r.pinned) map["pin:$b"] = true
            if (r.remindAt > 0L) map["rem:$b"] = r.remindAt
            r.ocr?.let { map["ocr5:$b"] = it }
            r.app?.let { map["app:$b"] = it }
            r.transcript?.let { map["tr:$b"] = it }
            if (r.done.isNotEmpty()) map["done:$b"] = r.done
            if (r.kept.isNotEmpty()) map["kept:$b"] = r.kept
            if (r.dismissed.isNotEmpty()) map["dis:$b"] = r.dismissed
            if (r.handledAt > 0L) map["hand:$b"] = r.handledAt
            r.repeat?.let { map["rep:$b"] = it }
            if (r.vault) map["vlt:$b"] = true
            if (r.tags.isNotEmpty()) map["tag:$b"] = r.tags.mapTo(LinkedHashSet()) { "${it.kind}|${it.name}" }
        }
        return map
    }

    /**
     * Restore rule: local values win, the backup only fills what is missing here. Ticked to-dos are joined.
     * A reminder handled here is not brought back, and a one-time reminder here does not pick up the backup's repeat.
     * Tags are joined too; on a name both sides have (in any case) the local spelling and kind win.
     */
    fun merge(local: MemoryRow?, incoming: MemoryRow): MemoryRow {
        if (local == null) return incoming
        val takeReminder = local.remindAt <= 0L && local.handledAt <= 0L // the backup's time and rule travel together
        return local.copy(
            caption = local.caption?.takeIf { it.isNotBlank() } ?: incoming.caption,
            pinned = local.pinned || incoming.pinned,
            remindAt = if (takeReminder) incoming.remindAt else local.remindAt,
            ocr = local.ocr ?: incoming.ocr,
            app = local.app?.takeIf { it.isNotEmpty() } ?: incoming.app,
            transcript = local.transcript ?: incoming.transcript,
            done = local.done + incoming.done,
            kept = local.kept + (incoming.kept - local.dismissed), // what this phone decided wins
            dismissed = local.dismissed + (incoming.dismissed - local.kept),
            handledAt = if (local.handledAt > 0L) local.handledAt else incoming.handledAt,
            repeat = local.repeat ?: incoming.repeat.takeIf { takeReminder },
            tags = Tag.union(local.tags, incoming.tags),
            vault = local.vault || incoming.vault, // Backup only passes the flag on for memories it put in the vault
        )
    }
}
