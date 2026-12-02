package com.openthinking.blankassistant.llm

/**
 * Minimal pure-Kotlin JSON parser used both for loading tokenizer.json and for extracting
 * a single JSON object from LLM output on Android and JVM unit tests without org.json stubs.
 */
internal object Json {

    fun parse(text: String): Any? = Parser(text).run {
        skipWs()
        val value = readValue()
        skipWs()
        if (pos == text.length) value else null
    }

    /** Finds the first '{' in [text] and parses one JSON object, ignoring surrounding prose or fences. */
    @Suppress("UNCHECKED_CAST")
    fun extractObject(text: String): Map<String, Any?>? {
        val start = text.indexOf('{')
        if (start < 0) return null
        val p = Parser(text, start)
        return p.readObject() as? Map<String, Any?>
    }

    private class Parser(private val s: String, var pos: Int = 0) {
        fun skipWs() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }

        fun readValue(): Any? {
            skipWs()
            if (pos >= s.length) return INVALID
            return when (val c = s[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> readLiteral("true", true)
                'f' -> readLiteral("false", false)
                'n' -> readLiteral("null", null)
                '-', in '0'..'9' -> readNumber()
                else -> INVALID.also { pos = s.length }
            }
        }

        fun readObject(): Map<String, Any?>? {
            if (pos >= s.length || s[pos] != '{') return null
            pos++
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (pos < s.length && s[pos] == '}') {
                pos++
                return map
            }
            while (pos < s.length) {
                skipWs()
                if (pos < s.length && s[pos] == '}') {
                    pos++
                    return map
                }
                if (pos >= s.length || s[pos] != '"') return null
                val key = readString() ?: return null
                skipWs()
                if (pos >= s.length || s[pos] != ':') return null
                pos++
                val value = readValue()
                if (value === INVALID) return null
                map[key] = value
                skipWs()
                if (pos < s.length && s[pos] == ',') {
                    pos++
                } else if (pos < s.length && s[pos] == '}') {
                    pos++
                    return map
                } else {
                    return null
                }
            }
            return null
        }

        private fun readArray(): Any? {
            pos++
            val list = ArrayList<Any?>()
            skipWs()
            if (pos < s.length && s[pos] == ']') {
                pos++
                return list
            }
            while (pos < s.length) {
                skipWs()
                if (pos < s.length && s[pos] == ']') {
                    pos++
                    return list
                }
                val item = readValue()
                if (item === INVALID) return INVALID
                list.add(item)
                skipWs()
                if (pos < s.length && s[pos] == ',') {
                    pos++
                } else if (pos < s.length && s[pos] == ']') {
                    pos++
                    return list
                } else {
                    return INVALID
                }
            }
            return INVALID
        }

        private fun readString(): String? {
            pos++
            val sb = StringBuilder()
            while (pos < s.length) {
                val c = s[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= s.length) return null
                        when (val e = s[pos++]) {
                            '"', '\\', '/' -> sb.append(e)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > s.length) return null
                                val code = s.substring(pos, pos + 4).toIntOrNull(16) ?: return null
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> sb.append(e)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            return null
        }

        private fun readLiteral(lit: String, value: Any?): Any? {
            if (!s.startsWith(lit, pos)) return INVALID
            pos += lit.length
            return value
        }

        private fun readNumber(): Any {
            val start = pos
            if (s[pos] == '-') pos++
            while (pos < s.length && s[pos] in '0'..'9') pos++
            var isFloat = false
            if (pos < s.length && s[pos] == '.') {
                isFloat = true
                pos++
                while (pos < s.length && s[pos] in '0'..'9') pos++
            }
            if (pos < s.length && (s[pos] == 'e' || s[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < s.length && (s[pos] == '+' || s[pos] == '-')) pos++
                while (pos < s.length && s[pos] in '0'..'9') pos++
            }
            val raw = s.substring(start, pos)
            return if (isFloat) raw.toDoubleOrNull() ?: INVALID else raw.toLongOrNull() ?: raw.toDoubleOrNull() ?: INVALID
        }
    }

    private val INVALID = Any()
}
