package com.openthinking.blankassistant.text

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.view.textclassifier.TextClassifier
import android.view.textclassifier.TextLinks
import com.openthinking.blankassistant.R
import timber.log.Timber

/** Something in a screenshot's text you can act on with one tap. */
data class TextAction(
    val kind: Kind,
    val value: String,
    val extras: Map<String, String> = emptyMap(),
) {
    enum class Kind(val icon: Int) {
        CONTACT(R.drawable.ic_person),
        WHATSAPP(R.drawable.ic_chat),
        LINK(R.drawable.ic_link),
        EMAIL(R.drawable.ic_mail),
        UPI(R.drawable.ic_rupee),
        PHONE(R.drawable.ic_call),
        CODE(R.drawable.ic_key),
        TRACKING(R.drawable.ic_shipping),
        ADDRESS(R.drawable.ic_place),
    }

    /** Short chip text. */
    val label: String
        get() = when (kind) {
            Kind.CONTACT -> "Save ${extras[ContactsContract.Intents.Insert.NAME] ?: value}".ellipsize(28)
            Kind.WHATSAPP -> "WhatsApp"
            Kind.LINK -> value.removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/').ellipsize(28)
            Kind.UPI -> "Pay $value".ellipsize(28)
            Kind.CODE -> "Copy code $value"
            Kind.TRACKING -> "Track $value"
            Kind.ADDRESS -> value.ellipsize(28)
            else -> value.ellipsize(28)
        }

    /** True when the tap just copies [value] (a one-time code); everything else opens another app. */
    val copies: Boolean get() = kind == Kind.CODE

    /** What a tap opens. Null for [copies]. */
    fun intent(): Intent? = when (kind) {
        Kind.CONTACT -> Intent(ContactsContract.Intents.Insert.ACTION).apply {
            type = ContactsContract.RawContacts.CONTENT_TYPE
            if (!this@TextAction.extras.containsKey(ContactsContract.Intents.Insert.NAME) && value.isNotEmpty()) {
                putExtra(ContactsContract.Intents.Insert.NAME, value)
            }
            this@TextAction.extras.forEach { (k, v) -> putExtra(k, v) }
        }
        Kind.WHATSAPP -> Intent(
            Intent.ACTION_VIEW,
            Uri.parse(
                when {
                    value.startsWith("http://") || value.startsWith("https://") -> value
                    value.startsWith("wa.me/") -> "https://$value"
                    else -> "https://wa.me/$value"
                },
            ),
        )
        Kind.LINK -> Intent(Intent.ACTION_VIEW, Uri.parse(if (value.contains("://")) value else "https://$value"))
        Kind.EMAIL -> Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$value"))
        Kind.UPI -> Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay?pa=${Uri.encode(value)}"))
        Kind.PHONE -> Intent(Intent.ACTION_DIAL, Uri.parse("tel:${value.filter { it.isDigit() || it == '+' }}"))
        Kind.TRACKING -> Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, "track $value")
        Kind.ADDRESS -> Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(value)}"))
        Kind.CODE -> null
    }

    private fun String.ellipsize(max: Int) = if (length <= max) this else take(max - 1).trimEnd() + "…"
}

/**
 * Finds contacts, WhatsApp links, links, emails, UPI IDs, phone numbers, one-time codes and tracking numbers
 * in OCR text with plain rules (no model, no network). Addresses come from Android's own on-device text classifier,
 * see [find].
 *
 * ponytail: English and Indian formats first (+91 numbers, 6-digit PINs, UPI handles); other countries' phone
 * formats only when written with a + country code.
 */
object TextActions {
    private val I = RegexOption.IGNORE_CASE

    private val EMAIL = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)*\.[A-Za-z]{2,}""")

    // name@okicici, 9876543210@ybl: like an email, but the part after @ has no dot.
    private val UPI = Regex("""\b[A-Za-z0-9._-]{2,}@[A-Za-z]{2,}\b(?![.@])""")

    private val LINK = Regex(
        """\b(?:https?://|www\.)[^\s<>"']+|\b(?:[a-z0-9-]+\.)+(?:com|in|org|net|io|co|dev|app|me|ly|gg|edu|gov|ai|xyz|info)(?:/[^\s<>"']*)?(?![\w@])""",
        I,
    )

    // A one-time code: a keyword shortly before the number, or "123456 is your ... code".
    private val CODE = Regex("""\b(?:otp|code|passcode|pin)\b\D{0,25}?\b(\d{4,8})\b|\b(\d{4,8})\b\s+is\s+(?:your|the)\b""", I)

    private val TRACKING = Regex(
        """\b(?:tracking|awb|consignment|shipment)\s*(?:id|no\.?|number|#)?\s*[:#-]?\s*([A-Z0-9]{8,22})\b""",
        I,
    )

    // +91 98765 43210, 098765-43210, 9876543210, or any +country number.
    private val PHONE = Regex("""(?<![\w+])(?:(?:\+91|0)[\s-]?)?[6-9]\d{4}[\s-]?\d{5}(?!\d)|\+\d{1,3}[\s-]?\d(?:[\s-]?\d){6,12}(?!\d)""")

    private val COMPANY_LINE = Regex("""\b(?:pvt|ltd|llp|inc|llc|corp|corporation|company|solutions|technologies)\b""", I)

    private val COMPANY_WORDS = setOf(
        "pvt", "ltd", "llp", "inc", "llc", "corp", "corporation", "company", "co",
        "solutions", "technologies", "tech", "enterprises", "services",
    )

    private val TITLE_WORDS = setOf(
        "manager", "director", "engineer", "ceo", "founder", "cto", "cfo", "coo",
        "president", "vp", "lead", "head", "consultant", "officer", "associate",
        "executive", "senior", "junior", "specialist", "supervisor", "analyst",
        "developer", "architect", "designer",
    )

    private fun isLikelyName(line: String): Boolean {
        if (!line.all { it.isLetter() || it.isWhitespace() }) return false
        val words = line.trim().split(Regex("""\s+""")).filter { it.isNotEmpty() }
        if (words.size !in 2..4) return false
        val formatted = words.all { w ->
            w.all { it.isUpperCase() } || (w[0].isUpperCase() && w.drop(1).all { it.isLowerCase() })
        }
        if (!formatted) return false
        return words.none { w ->
            val lower = w.lowercase()
            lower in COMPANY_WORDS || lower in TITLE_WORDS
        }
    }

    private fun toWhatsAppDigits(phone: String): String? {
        val trimmed = phone.trim()
        val digits = trimmed.filter { it.isDigit() }
        return when {
            trimmed.startsWith("+") && digits.isNotEmpty() -> digits
            digits.length == 10 && digits[0] in '6'..'9' -> "91$digits"
            digits.length == 11 && digits.startsWith("0") && digits[1] in '6'..'9' -> "91${digits.substring(1)}"
            else -> null
        }
    }

    /** The rule-based part of [find]: works anywhere, no Android needed. */
    fun parse(text: String): List<TextAction> {
        val taken = mutableListOf<IntRange>()
        val found = LinkedHashSet<TextAction>()
        fun take(kind: TextAction.Kind, regex: Regex, group: (MatchResult) -> MatchGroup? = { it.groups[0] }) {
            for (m in regex.findAll(text)) {
                val g = group(m) ?: continue
                if (taken.any { it.first <= g.range.last && g.range.first <= it.last }) continue // already part of something else
                val value = g.value.trimEnd('.', ',', ')', ';', ':', '!', '?')
                if (kind == TextAction.Kind.TRACKING && value.none { it.isDigit() }) continue // a word, not a number
                taken += m.range
                found += TextAction(kind, value)
            }
        }
        // Order matters: an email holds what looks like a link, a link can hold digits.
        take(TextAction.Kind.EMAIL, EMAIL)
        take(TextAction.Kind.UPI, UPI)
        take(TextAction.Kind.LINK, LINK)
        take(TextAction.Kind.CODE, CODE) { it.groups[1] ?: it.groups[2] }
        take(TextAction.Kind.TRACKING, TRACKING) { it.groups[1] }
        take(TextAction.Kind.PHONE, PHONE)

        val phones = found.filter { it.kind == TextAction.Kind.PHONE }
        val emails = found.filter { it.kind == TextAction.Kind.EMAIL }

        val name = text.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(6)
            .firstOrNull { isLikelyName(it) }

        // Only short text reads as a card or contact block; a long page with a phone number in it is not one.
        val short = text.lines().count { it.isNotBlank() } <= 15
        val contactAction = if (short && name != null && (phones.isNotEmpty() || emails.isNotEmpty())) {
            val company = text.lines()
                .map { it.trim() }
                .firstOrNull { COMPANY_LINE.containsMatchIn(it) }
            val extras = buildMap {
                put(ContactsContract.Intents.Insert.NAME, name)
                phones.firstOrNull()?.let { put(ContactsContract.Intents.Insert.PHONE, it.value) }
                emails.firstOrNull()?.let { put(ContactsContract.Intents.Insert.EMAIL, it.value) }
                company?.let { put(ContactsContract.Intents.Insert.COMPANY, it) }
            }
            TextAction(TextAction.Kind.CONTACT, name, extras)
        } else {
            null
        }

        val mentionsWhatsApp = text.contains("whatsapp", ignoreCase = true) || text.contains("wa.me", ignoreCase = true)
        val whatsAppAction = if (contactAction != null || mentionsWhatsApp) {
            val digits = phones.firstNotNullOfOrNull { toWhatsAppDigits(it.value) }
                ?: Regex("""wa\.me/(\d+)""", I).find(text)?.groupValues?.get(1)
            digits?.let { TextAction(TextAction.Kind.WHATSAPP, "wa.me/$it") }
        } else {
            null
        }

        val result = mutableListOf<TextAction>()
        if (contactAction != null) result += contactAction
        result += found
        if (whatsAppAction != null) result += whatsAppAction
        return result.distinct().take(MAX)
    }

    /**
     * Everything in [text], addresses included. Addresses come from the phone's on-device text classifier
     * (rules can't tell an address from any other line); phones without one just get no address chips.
     * Slow-ish: call it off the main thread.
     */
    fun find(context: Context, text: String): List<TextAction> {
        if (text.isBlank()) return emptyList()
        val addresses = runCatching {
            val classifier = context.getSystemService(android.view.textclassifier.TextClassificationManager::class.java).textClassifier
            val input = text.take(classifier.maxGenerateLinksTextLength)
            val request = TextLinks.Request.Builder(input)
                .setEntityConfig(TextClassifier.EntityConfig.Builder().setIncludedTypes(listOf(TextClassifier.TYPE_ADDRESS)).build())
                .build()
            classifier.generateLinks(request).links
                .filter { it.getConfidenceScore(TextClassifier.TYPE_ADDRESS) >= 0.5f }
                .map { TextAction(TextAction.Kind.ADDRESS, input.substring(it.start, it.end).replace(Regex("""\s+"""), " ")) }
        }.onFailure { Timber.w(it, "No text classifier") }.getOrDefault(emptyList())
        return (parse(text) + addresses).distinct().take(MAX)
    }

    private const val MAX = 8
}
