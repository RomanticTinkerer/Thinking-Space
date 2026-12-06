package com.openthinking.blankassistant.text

/**
 * Finds to-dos in a memory's text (OCR, text note, voice note transcript) with plain rules:
 * - checkbox lines: "[ ] call the bank", "☐ milk", "- [x] eggs"
 * - labelled lines: "To do: renew passport", "Task - book tickets", "Reminder: pay rent"
 * - lines that start like one: "Buy milk", "Remember to call mom", "Don't forget the charger", "Need to…"
 * - every line under a heading like "To do", "Tasks", "Shopping list" or "Groceries", up to the next blank line
 *
 * ponytail: ticked boxes in a screenshot still come out open (what is done is what you tick in the app); English only.
 */
/** waiting = promises other people made in the user's own words ("Sam will send the form"). */
data class Split(val direct: List<String>, val suggested: List<String>, val waiting: List<Promise> = emptyList())

object Todos {
    private val I = RegexOption.IGNORE_CASE
    private const val BULLET = """(?:[-*•·]|\d{1,2}[.)])?\s*"""
    private val CHECKBOX = Regex("""^$BULLET(?:\[\s?[xX✓✔]?\s?]|[☐□◯○☑✅✔✓])\s*(.+)$""")
    private val LABELLED = Regex("""^$BULLET(?:to-?\s?do|task|reminder)\s*[:\-–]\s*(.+)$""", I)
    private val STARTS_LIKE_ONE = Regex("""^$BULLET((?:buy|pick up|remember to|don'?t forget|need to|have to)\s+\S.*)$""", I)
    private val HEADING = Regex("""^(?:my\s+)?(?:to-?\s?dos?|todos?|to-?\s?do list|tasks?|checklist|shopping list|grocery list|groceries)\s*:?$""", I)
    private val STRIP_BULLET = Regex("""^$BULLET""")

    fun parse(vararg texts: String): List<String> {
        val found = LinkedHashMap<String, String>() // lowercase -> item, keeps the first spelling and the order
        for (text in texts) {
            var underHeading = 0 // lines left in a heading's list
            for (raw in text.lines()) {
                val line = raw.trim()
                if (line.isEmpty()) {
                    underHeading = 0
                    continue
                }
                if (HEADING.matches(line)) {
                    underHeading = MAX_LIST
                    continue
                }
                val item = CHECKBOX.find(line)?.groupValues?.get(1)
                    ?: LABELLED.find(line)?.groupValues?.get(1)
                    ?: STARTS_LIKE_ONE.find(line)?.groupValues?.get(1)
                    ?: if (underHeading > 0) line.replace(STRIP_BULLET, "") else null
                if (underHeading > 0) underHeading--
                val clean = item?.trim()?.trimEnd('.', ',', ';')?.replaceFirstChar { it.uppercase() } ?: continue
                if (clean.length in 2..MAX_LENGTH && !clean.endsWith("?")) found.putIfAbsent(clean.lowercase(), clean)
            }
        }
        return found.values.toList()
    }

    /**
     * Splits to-dos by where they came from. The user's own words (caption, transcript) give direct to-dos, including
     * "I'll ..." promises, and "Sam will ..." goes to waiting. Everything found only in OCR is a suggestion.
     */
    fun split(direct: List<String>, ocr: String): Split {
        fun Money.Item.toPromise() = Promise(
            item = label?.let { text.removePrefix("$it to ").replaceFirstChar { c -> c.uppercase() } } ?: text,
            who = label,
        )
        val own = direct.flatMap { Promises.parse(it) }
        val money = direct.flatMap { Money.find(it) }
        val directItems = (
            parse(*direct.toTypedArray()) +
                own.filter { it.who == null }.map { it.item } +
                money.filter { it.kind == Money.Kind.PAY }.map { it.text }
            ).distinctBy { it.lowercase() }
        val waiting = (
            own.filter { it.who != null } +
                money.filter { it.kind == Money.Kind.WAITING }.map { it.toPromise() }
            ).distinctBy { it.label.lowercase() }
        if (direct.any { it.isNotBlank() && it.trim().equals(ocr.trim(), ignoreCase = true) }) {
            return Split(directItems, emptyList(), waiting)
        }
        val seen = (directItems + waiting.map { it.label }).map { it.lowercase() }.toSet()
        val ocrMoney = Money.find(ocr).map { if (it.kind == Money.Kind.WAITING) it.toPromise().label else it.text }
        val suggested = (parse(ocr) + Promises.parse(ocr).map { it.label } + ocrMoney)
            .distinctBy { it.lowercase() }
            .filter { it.lowercase() !in seen }
        return Split(directItems, suggested, waiting)
    }

    /**
     * What the user sees after their own choices: the checklist (direct plus added suggestions) and the suggestions still open.
     * Dismissed items are gone from both, which is how a deleted to-do stays deleted. Matching ignores case.
     */
    fun shown(split: Split, kept: Set<String>, dismissed: Set<String>): Pair<List<String>, List<String>> {
        val gone = dismissed.mapTo(HashSet()) { it.lowercase() }
        val checklist = (split.direct + kept).distinct().filter { it.lowercase() !in gone }
        val decided = gone + kept.map { it.lowercase() }
        return checklist to split.suggested.filter { it.lowercase() !in decided }
    }

    /**
     * What a "To-do found" notification lists: every open suggestion, but only when at least one of them is not in
     * [told] (the lowercase items notified before). Empty means nothing new, so no notification.
     */
    fun toNotify(split: Split, kept: Set<String>, dismissed: Set<String>, told: Set<String>): List<String> {
        val open = shown(split, kept, dismissed).second
        return if (open.any { it.lowercase() !in told }) open else emptyList()
    }

    /**
     * When the to-do's own words say it is due, or null. A date with no time means the start of that day here
     * (calendar all-day events are stored as UTC midnight, which would be the wrong day west of UTC).
     * The added "due" is the cue EventParser needs before it trusts words like "Friday".
     */
    fun due(item: String, now: Long, zone: java.time.ZoneId): Long? {
        val e = com.openthinking.blankassistant.events.EventParser.parse("due $item", now, zone, dayFirst = true).firstOrNull() ?: return null
        if (!e.allDay) return e.start
        val day = java.time.Instant.ofEpochMilli(e.start).atZone(java.time.ZoneOffset.UTC).toLocalDate()
        return day.atStartOfDay(zone).toInstant().toEpochMilli()
    }

    private const val MAX_LIST = 25
    private const val MAX_LENGTH = 120
}
