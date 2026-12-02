package com.openthinking.blankassistant.text

/**
 * Finds payment requests and IOUs in a memory's text (OCR, caption, or transcript) with plain rules.
 *
 * ponytail: English wording and 1 to 3 capitalised name words; multi-line split notifications (name on one
 * line, amount on the next) are ignored.
 */
object Money {
    enum class Kind { PAY, WAITING }

    data class Item(val text: String, val kind: Kind, val label: String? = null)

    private val WS = Regex("""\s+""")
    private val PREFIX = """^(?:(?:[-*•·]|\d{1,2}[.)])\s*)?(?:(?i:GPay|Google\s+Pay|PhonePe|Paytm|Venmo)\s*[:\-–•·]\s*)?"""

    private val STOP_WORDS = """On|Via|For|From|To|At|In|By|With|And|Or|The|You|Your|Me|My|We|Us|He|She|They|Them|It|This|That"""
    private val WORD = """(?!$STOP_WORDS\b)[A-Z][a-zA-Z'.-]*"""
    private val NAME = """($WORD(?:\s+$WORD){0,2})"""
    private val CURRENCY = """(?:[₹${'$'}€£]|\b(?i:Rs\.?|INR|USD))"""
    private val NUMBER = """\d+(?:,\d+)*(?:\.\d{1,2})?(?!\.\d|\d)"""
    private val AMOUNT = """($CURRENCY\s*$NUMBER|\b$NUMBER\s*(?i:INR|USD|Rs\.?)(?!\w))"""
    private val TAIL = """(?:[.,!?;:\s].*)?$"""

    private val NOT_NAMES = setOf(
        "You", "Your", "Me", "My", "I", "We", "Us", "Our", "He", "She", "They", "Them",
        "It", "This", "That", "There", "Here", "Someone", "Somebody", "Anyone", "Anybody",
        "Everyone", "Everybody", "Nobody", "Total", "Subtotal", "Price", "Discount", "Offer",
        "Free", "Save", "Amount", "Balance", "Money", "Cash", "Payment", "Request", "Order",
        "Item", "Items", "Now", "Today", "Tomorrow", "Yesterday", "Online", "Pending", "Due",
        "Please", "Hi", "Hey", "Hello",
    )

    // Waiting patterns: someone owes you or you requested from someone.
    // Tuple is (regex, nameGroup, amountGroup, kind).
    private data class Rule(val regex: Regex, val nameGroup: Int, val amountGroup: Int, val kind: Kind)

    private val RULES = listOf(
        Rule(Regex("""$PREFIX(?i:(?:you\s+(?:have\s+)?)?requested(?:\s+(?:money|payment))?)\s+$AMOUNT\s+(?i:from)\s+$NAME$TAIL"""), 2, 1, Kind.WAITING),
        Rule(Regex("""$PREFIX(?i:(?:(?:payment|money)\s+)?request\s+sent\s+to)\s+$NAME(?:\s+(?i:for|of)|:)?\s+$AMOUNT$TAIL"""), 1, 2, Kind.WAITING),
        Rule(Regex("""$PREFIX(?i:sent\s+(?:a\s+)?(?:(?:payment|money)\s+)?request\s+(?:of|for))\s+$AMOUNT\s+(?i:to)\s+$NAME$TAIL"""), 2, 1, Kind.WAITING),
        Rule(Regex("""$PREFIX$NAME\s+(?i:owes\s+you)\s+$AMOUNT$TAIL"""), 1, 2, Kind.WAITING),
        Rule(Regex("""$PREFIX(?i:you\s+charged)\s+$NAME\s+$AMOUNT$TAIL"""), 1, 2, Kind.WAITING),

        // Pay patterns: someone requested from you, you owe someone, or "Pay <Name> <Amount>".
        Rule(
            Regex("""$PREFIX$NAME\s+(?i:(?:has\s+)?request(?:ed|s)|is\s+requesting)(?:\s+(?i:money|payment))?[: ]+$AMOUNT(?:[.,!?;:\s](?!(?i:\s*from\s+(?!(?:you|me)\b))).*)?$"""),
            1, 2, Kind.PAY,
        ),
        Rule(Regex("""$PREFIX$NAME\s+(?i:(?:has\s+)?sent\s+(?:you\s+)?a\s+(?:(?:payment|money|collect)\s+)?request\s+(?:of|for))\s+$AMOUNT$TAIL"""), 1, 2, Kind.PAY),
        Rule(Regex("""$PREFIX(?i:(?:you\s+have\s+(?:a\s+)?)?(?:(?:payment|money|collect)\s+)?request(?:\s+(?:of|for))?)\s+$AMOUNT\s+(?i:(?:received\s+)?from)\s+$NAME$TAIL"""), 2, 1, Kind.PAY),
        Rule(Regex("""$PREFIX(?i:(?:(?:payment|money|collect)\s+)?request\s+from)\s+$NAME(?:\s+(?i:for|of)|:)?\s+$AMOUNT$TAIL"""), 1, 2, Kind.PAY),
        Rule(Regex("""$PREFIX$AMOUNT\s+(?i:requested\s+by)\s+$NAME$TAIL"""), 2, 1, Kind.PAY),
        Rule(Regex("""$PREFIX(?i:pay)\s+$NAME\s+$AMOUNT$TAIL"""), 1, 2, Kind.PAY),
        Rule(Regex("""$PREFIX(?i:pay)\s+$AMOUNT\s+(?i:to)\s+$NAME$TAIL"""), 2, 1, Kind.PAY),
        Rule(Regex("""$PREFIX(?i:you\s+owe)\s+$NAME\s+$AMOUNT$TAIL"""), 1, 2, Kind.PAY),
        Rule(Regex("""$PREFIX$NAME\s+(?i:charged\s+you)\s+$AMOUNT$TAIL"""), 1, 2, Kind.PAY),
    )

    fun find(text: String): List<Item> {
        val out = mutableListOf<Item>()
        val seen = mutableSetOf<String>()

        for (raw in text.replace('\u2019', '\'').lines()) {
            val line = raw.trim().replace(WS, " ")
            if (line.isEmpty() || line.contains('?')) continue

            val match = RULES.firstNotNullOfOrNull { rule ->
                val m = rule.regex.matchEntire(line) ?: return@firstNotNullOfOrNull null
                val name = m.groupValues[rule.nameGroup].trim().trimEnd(',', ';', ':')
                if (!isValidName(name)) return@firstNotNullOfOrNull null
                val amount = m.groupValues[rule.amountGroup].trim()
                if (rule.kind == Kind.WAITING) {
                    Item("$name to pay $amount", Kind.WAITING, label = name)
                } else {
                    Item("Pay $name $amount", Kind.PAY)
                }
            } ?: continue

            val key = "${match.kind}:${match.text.lowercase()}"
            if (seen.add(key)) out += match
        }
        return out
    }

    private fun isValidName(name: String): Boolean {
        if (name.isEmpty()) return false
        val words = name.split(' ')
        if (words.size !in 1..3) return false
        if (words.any { it in NOT_NAMES }) return false
        return name.any { it.isLowerCase() }
    }
}
