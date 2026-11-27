package com.openthinking.blankassistant.text

/**
 * A promise extracted from text (a chat message, note, or transcript).
 * who == null means "mine" (a to-do).
 * who = a name means "waiting on <name>".
 */
data class Promise(val item: String, val who: String?) {
    /** How it is shown and ticked: the item for mine, "Sam: Send the form" for someone else's. */
    val label: String get() = if (who == null) item else "$who: $item"
}

object Promises {
    private val I = RegexOption.IGNORE_CASE

    private val NOT_NAMES = setOf(
        "It", "This", "That", "There", "He", "She", "They", "We", "You", "It's", "Its",
        "What", "When", "Where", "Why", "How", "Who", "Which",
        "Will", "Would", "Could", "Should", "Can", "May", "Might", "Must",
        "Someone", "Somebody", "Anyone", "Anybody", "Everyone", "Everybody", "Nobody",
        "Here", "Today", "Tomorrow", "Yesterday", "Please", "Sure", "Yes", "No", "Ok", "Okay"
    )

    private val NON_ACTION_VERBS = setOf("be", "see", "think", "try")

    private val DITRANSITIVE_VERBS = setOf(
        "send", "give", "bring", "email", "mail", "forward", "wire", "lend", "show",
        "get", "buy", "pass", "hand", "share", "ping", "message", "text"
    )

    private val FIRST_PERSON = Regex("""^(?:I'll|I\s+will)\s+(.+)$""", I)
    private val THIRD_PERSON_SAID = Regex("""^([A-Z][a-z]+)\s+said\s+(?:that\s+)?(?:he|she|they)(?:'ll|\s+will)\s+(.+)$""", I)
    private val THIRD_PERSON_DIRECT = Regex("""^([A-Z][a-z]+)(?:'ll|\s+will)\s+(.+)$""", I)
    private val DITRANSITIVE_YOU = Regex("""^([a-z]+)\s+(?:you|u)\s+(\S.*)$""", I)
    private val SENTENCE_SPLIT = Regex("""(?<=[.!?])\s+|\n+""")

    fun parse(text: String): List<Promise> {
        @Suppress("NAME_SHADOWING") val text = text.replace('\u2019', '\'') // chats and OCR often use a curly I’ll
        val out = mutableListOf<Promise>()
        val seen = mutableSetOf<String>()

        for (raw in text.split(SENTENCE_SPLIT)) {
            val s = raw.trim()
            if (s.isEmpty() || s.contains('?')) continue

            val who: String?
            var action: String? = null

            val mFirst = FIRST_PERSON.matchEntire(s)
            if (mFirst != null) {
                who = null
                action = mFirst.groupValues[1]
            } else {
                val mSaid = THIRD_PERSON_SAID.matchEntire(s)
                if (mSaid != null && isValidName(mSaid.groupValues[1])) {
                    who = mSaid.groupValues[1]
                    action = mSaid.groupValues[2]
                } else {
                    val mDirect = THIRD_PERSON_DIRECT.matchEntire(s)
                    if (mDirect != null && isValidName(mDirect.groupValues[1])) {
                        who = mDirect.groupValues[1]
                        action = mDirect.groupValues[2]
                    } else {
                        who = null
                    }
                }
            }

            if (action == null) continue

            action = action.trim()
            val firstWord = action.split(Regex("""\s+""")).firstOrNull()?.lowercase().orEmpty()
            if (firstWord in NON_ACTION_VERBS || action.lowercase().startsWith("let you know") || action.lowercase().startsWith("let u know")) {
                continue
            }

            // Remove indirect object "you" after ditransitive verbs: "send you X" -> "send X"
            val mDitrans = DITRANSITIVE_YOU.matchEntire(action)
            if (mDitrans != null) {
                val verb = mDitrans.groupValues[1]
                val rest = mDitrans.groupValues[2]
                if (verb.lowercase() in DITRANSITIVE_VERBS) {
                    action = "$verb $rest"
                }
            }

            var item = action.trim().trimEnd('.', ',', ';', '!', '?', '-', ' ')
            if (item.length > 120) {
                item = item.take(120).trimEnd('.', ',', ';', '!', '?', '-', ' ')
            }
            if (item.length < 2) continue
            item = item.replaceFirstChar { it.uppercase() }

            val key = "${who?.lowercase()}:${item.lowercase()}"
            if (seen.add(key)) {
                out += Promise(item, who)
            }
        }
        return out
    }

    private fun isValidName(name: String): Boolean {
        if (name.isEmpty() || !name.first().isUpperCase()) return false
        return name !in NOT_NAMES && name.all { it.isLetter() }
    }
}
