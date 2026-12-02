package com.openthinking.blankassistant.share

/**
 * Picks which OCR line boxes hold sensitive details that should be blurred before sharing.
 * ponytail: line-level boxes only; blurs the whole line when any part matches.
 */
object Redact {
    data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int)

    private val I = RegexOption.IGNORE_CASE

    private val EMAIL = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)*\.[A-Za-z]{2,}""")
    private val UPI = Regex("""\b[A-Za-z0-9._-]{2,}@[A-Za-z]{2,}\b(?![.@])""")

    // Copied from TextActions.PHONE (private there).
    private val PHONE = Regex("""(?<![\w+])(?:(?:\+91|0)[\s-]?)?[6-9]\d{4}[\s-]?\d{5}(?!\d)|\+\d{1,3}[\s-]?\d(?:[\s-]?\d){6,12}(?!\d)""")

    private val IFSC = Regex("""\b[A-Za-z]{4}0[A-Za-z0-9]{6}\b""")
    private val AADHAAR = Regex("""(?<!\d)(?<!\d )(?<!\d-)\d{4}(?:[ -]?\d{4}){2}(?![ -]?\d)""")
    private val CARD = Regex("""(?<![\d+])\d(?:[ -]?\d){12,18}(?!\d)""")

    private val OTP_AFTER = Regex(
        """\b(?:otp|code|passcode|pin|verification)\b\D{0,32}?(?<![/₹$€£¥,\d]|\d[:.])(\d{4,8})(?![/:]\d|\.\d|\d)""",
        I,
    )
    private val OTP_BEFORE = Regex(
        """(?<![/₹$€£¥,\d]|\d[:.])(\d{4,8})(?![/:]\d|\.\d|\d)\D{0,32}?\b(?:otp|code|passcode|pin|verification|is\s+(?:your|the))\b""",
        I,
    )
    private val OTP_ALONE = Regex("""^\d{4,8}$""")

    private val DIRECT = listOf(EMAIL, UPI, PHONE, IFSC, AADHAAR, OTP_AFTER, OTP_BEFORE)

    fun pick(pieces: List<Pair<String, Box>>): List<Box> =
        pieces.filter { (text, _) -> isSensitive(text) }.map { it.second }.distinct()

    private fun isSensitive(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        if (OTP_ALONE.matches(trimmed)) return true
        if (DIRECT.any { it.containsMatchIn(trimmed) }) return true
        return CARD.findAll(trimmed).any { match ->
            val digits = match.value.filter(Char::isDigit)
            digits.length in 13..19 && digits.any { it != '0' } && isLuhnValid(digits)
        }
    }

    private fun isLuhnValid(digits: String): Boolean {
        var sum = 0
        var dbl = false
        for (i in digits.length - 1 downTo 0) {
            var d = digits[i] - '0'
            if (dbl) {
                d *= 2
                if (d > 9) d -= 9
            }
            sum += d
            dbl = !dbl
        }
        return sum % 10 == 0
    }
}
