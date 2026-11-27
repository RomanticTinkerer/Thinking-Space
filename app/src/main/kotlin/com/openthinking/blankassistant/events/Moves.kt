package com.openthinking.blankassistant.events

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

data class Candidate(val id: String, val text: String, val at: LocalDateTime)
data class Move(val candidate: Candidate, val newAt: LocalDateTime)

object Moves {
    private val I = RegexOption.IGNORE_CASE
    private val CUE = Regex(
        """\b(moved\s+to|pushed\s+to|rescheduled\s+to|postponed\s+to|now\s+at|changed\s+to)\b""", I
    )
    private val RELATIVE = Regex("""\b(day after tomorrow|tomorrow|today)\b""", I)
    private val WEEKDAY = Regex(
        """\b(mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?)\b""", I
    )
    private val BARE_HOUR = Regex("""\b(\d{1,2})(?::(\d{2}))?\s*([ap]\.?m\b)?""", I)
    private val AM_PM = Regex("""\b[ap]\.?m\b""", I)
    private val NEXT = Regex("""\bnext\b""", I)
    private val MONTH = Regex("""\b(?:jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\b|\d(?:st|nd|rd|th)\b""", I)

    private val STOPWORDS = setOf(
        "the", "and", "for", "that", "this", "with", "from", "have", "has", "had",
        "will", "our", "your", "their", "about", "was", "were", "are", "been", "being",
        "what", "when", "where", "which", "who", "all", "any", "both", "each", "few",
        "more", "most", "other", "some", "such", "than", "too", "very", "at", "to", "on"
    )

    fun find(text: String, candidates: List<Candidate>, today: LocalDate): Move? {
        val cueMatch = CUE.find(text) ?: return null
        val before = text.substring(0, cueMatch.range.first)
        val after = text.substring(cueMatch.range.last + 1)

        val subjectWords = words(before)
        if (subjectWords.isEmpty()) return null

        val scored = candidates.mapNotNull { candidate ->
            val overlap = (subjectWords intersect words(candidate.text)).size
            if (overlap >= 1) overlap to candidate else null
        }
        if (scored.isEmpty()) return null

        val maxOverlap = scored.maxOf { it.first }
        val tied = scored.filter { it.first == maxOverlap }.map { it.second }

        val now = today.atStartOfDay()
        val candidate = tied.minWithOrNull(
            compareBy<Candidate> { if (it.at.isBefore(now)) 1 else 0 }
                .thenBy { if (!it.at.isBefore(now)) Duration.between(now, it.at) else Duration.between(it.at, now) }
        ) ?: return null

        // Parse new date
        var newDate: LocalDate? = null
        val relMatch = RELATIVE.find(after)
        if (relMatch != null) {
            newDate = when (relMatch.value.lowercase()) {
                "tomorrow" -> today.plusDays(1)
                "day after tomorrow" -> today.plusDays(2)
                else -> today
            }
        } else {
            val wkMatch = WEEKDAY.find(after)
            if (wkMatch != null) {
                val prefix = wkMatch.groupValues[1].lowercase().take(3)
                val targetDay = DayOfWeek.entries.first { it.name.lowercase().startsWith(prefix) }
                val isNext = NEXT.containsMatchIn(after)
                var d = today
                while (d.dayOfWeek != targetDay || (isNext && d == today)) d = d.plusDays(1)
                newDate = d
            }
        }

        // Parse new time
        var newTime: LocalTime? = EventParser.times(after).firstOrNull()?.first
        val hasAmPm = AM_PM.containsMatchIn(after)

        if (newTime == null && !MONTH.containsMatchIn(after)) { // "moved to 12 Dec" is a date, not 12 o'clock
            val bare = BARE_HOUR.find(after)
            if (bare != null) {
                val h = bare.groupValues[1].toInt()
                val m = bare.groupValues[2].ifEmpty { "0" }.toInt()
                val ap = bare.groupValues[3]
                if (h in 1..12 && m in 0..59) {
                    val isPm = ap.startsWith("p", ignoreCase = true)
                    val hour = if (ap.isNotEmpty()) {
                        (h % 12) + if (isPm) 12 else 0
                    } else h
                    newTime = LocalTime.of(hour, m)
                }
            }
        }

        if (newTime != null && !hasAmPm) {
            // No AM or PM given: take whichever half of the day lands closer to the old time (3 PM -> "4:30" is 16:30).
            val old = candidate.at.toLocalTime().toSecondOfDay() / 60
            val am = newTime.hour % 12 * 60 + newTime.minute
            newTime = listOf(am, am + 12 * 60).minBy { Math.abs(it - old) }.let { LocalTime.of(it / 60, it % 60) }
        }

        if (newDate == null && newTime == null) return null

        val finalDate = newDate ?: candidate.at.toLocalDate()
        val finalTime = newTime ?: candidate.at.toLocalTime()
        return Move(candidate, LocalDateTime.of(finalDate, finalTime))
    }

    private fun words(text: String): Set<String> =
        text.split(Regex("""[^a-zA-Z0-9]+"""))
            .map { it.lowercase() }
            .filter { it.length >= 3 && it !in STOPWORDS }
            .toSet()
}
