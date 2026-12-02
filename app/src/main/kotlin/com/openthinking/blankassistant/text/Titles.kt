package com.openthinking.blankassistant.text

/**
 * Picks a short title for a memory card, to-do header, or notification from a caption and OCR text.
 *
 * ponytail: English chrome list and simple letter ratio; no language model or full UI dictionary.
 */
object Titles {
    private val I = RegexOption.IGNORE_CASE
    private val WS = Regex("""\s+""")
    private val CLOCK = Regex("""^\d{1,2}:\d{2}(?:\s*[ap]m)?$""", I)
    private val BATTERY = Regex("""^\d{1,3}\s*%$""")
    private val CARRIER = Regex("""^(?:(?:[2345]G\s*)?(?:LTE|VoLTE)\+?|[2345]G(?:\s*U[CW])?\+?|[HE]\+?|Wi-?Fi|No\s+SIM|SOS)$""", I)
    private val CHROME = Regex("""^(?:back|search|share|reply|type a message|message|send|cancel|done|close)[.…]*$""", I)

    fun of(caption: String?, ocr: String?, max: Int = 40): String? {
        val fromCaption = caption?.lineSequence()
            ?.map { it.trim().replace(WS, " ") }
            ?.firstOrNull { it.isNotEmpty() }
        if (fromCaption != null) return cut(fromCaption, max)

        val fromOcr = ocr?.lineSequence()
            ?.map { it.trim().replace(WS, " ") }
            ?.firstOrNull { it.isNotEmpty() && !isJunk(it) }
        return fromOcr?.let { cut(it, max) }
    }

    private fun isJunk(line: String): Boolean {
        if (CLOCK.matches(line) || BATTERY.matches(line) || CARRIER.matches(line) || CHROME.matches(line)) {
            return true
        }
        val letters = line.count { it.isLetter() }
        if (letters < 3) return true
        val nonSpace = line.count { !it.isWhitespace() }
        return letters * 2 < nonSpace
    }

    private fun cut(text: String, max: Int): String? {
        if (max <= 0) return null
        if (text.length <= max) return text
        val head = text.take(max)
        val space = head.lastIndexOf(' ')
        val prefix = if (space > 0) head.substring(0, space) else head.take(max - 1)
        return "$prefix…"
    }
}
