package com.openthinking.blankassistant.storage

/** Turns what the user typed into an FTS4 MATCH string that can never be a syntax error. */
object SearchQuery {
    private val chunk = Regex("\"([^\"]*)\"?|[^\\s\"]+")
    private val marks = setOf(CharCategory.NON_SPACING_MARK, CharCategory.COMBINING_SPACING_MARK, CharCategory.ENCLOSING_MARK)

    /**
     * Every word becomes a quoted prefix term ("invo" finds "invoice") and the terms are ANDed. Text in double quotes
     * stays an exact phrase. Inside quotes FTS keywords (OR, NEAR) and column filters are plain words, and every other
     * symbol is dropped first, so nothing typed can reach the query syntax. Null when nothing searchable is left.
     */
    fun build(input: String): String? = chunk.findAll(input).mapNotNull { m ->
        val phrase = m.groups[1] != null
        val words = (m.groups[1]?.value ?: m.value)
            .map { if (it.isLetterOrDigit() || it.category in marks) it else ' ' }
            .joinToString("").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        when {
            words.isEmpty() -> null
            phrase -> "\"${words.joinToString(" ")}\""
            // A word like "e-mail" splits the same way the tokenizer split the indexed text, so keep it as one phrase.
            else -> "\"${words.joinToString(" ")}*\""
        }
    }.joinToString(" ").ifEmpty { null }
}
