package com.openthinking.blankassistant.events

import java.util.Locale

/** The few calendar columns needed to spot a duplicate. */
internal data class ExistingEvent(val title: String, val start: Long, val end: Long, val allDay: Boolean)

/** Two events are duplicates when the title matches after normalizing and their times overlap. */
internal fun isDuplicate(candidate: CalendarEvent, existing: List<ExistingEvent>): Boolean = existing.any { other ->
    other.allDay == candidate.allDay &&
        normalizeTitle(other.title) == normalizeTitle(candidate.title) &&
        overlaps(candidate.start, candidate.end, other.start, other.end)
}

internal fun normalizeTitle(title: String): String =
    title.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

private fun overlaps(aStart: Long, aEnd: Long, bStart: Long, bEnd: Long): Boolean {
    val safeAEnd = if (aEnd > aStart) aEnd else aStart + 1
    val safeBEnd = if (bEnd > bStart) bEnd else bStart + 1
    return aStart < safeBEnd && bStart < safeAEnd
}
