package com.openthinking.blankassistant.llm

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.text.Normalizer
import java.util.regex.Pattern

/**
 * Minimal Qwen2.5 byte-level BPE tokenizer reading Hugging Face tokenizer.json.
 * Handles NFC normalization, added special tokens, GPT-4/Qwen regex pre-tokenization, and BPE merges.
 */
internal class BpeTokenizer(
    private val vocab: Map<String, Int>,
    merges: List<String>,
    private val addedTokens: Map<String, Int> = emptyMap(),
    private val specialIds: Set<Int> = emptySet(),
) {
    private val mergeRank = HashMap<String, Int>(merges.size * 2).apply {
        merges.forEachIndexed { rank, line ->
            val sep = line.indexOf(' ')
            if (sep > 0) put(pairKey(line.substring(0, sep), line.substring(sep + 1)), rank)
        }
    }

    private val idToToken: Map<Int, String> = HashMap<Int, String>(vocab.size + addedTokens.size).apply {
        vocab.forEach { (tok, id) -> put(id, tok) }
        addedTokens.forEach { (tok, id) -> put(id, tok) }
    }

    private val addedPattern: Pattern? = if (addedTokens.isEmpty()) null else {
        Pattern.compile(addedTokens.keys.sortedByDescending { it.length }.joinToString("|") { Pattern.quote(it) })
    }

    fun tokenId(token: String): Int? = addedTokens[token] ?: vocab[token]

    fun encode(text: String): IntArray {
        if (text.isEmpty()) return IntArray(0)
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFC)
        val out = ArrayList<Int>(normalized.length / 2 + 8)
        val ap = addedPattern
        if (ap == null) {
            encodeSegment(normalized, out)
            return out.toIntArray()
        }
        val m = ap.matcher(normalized)
        var last = 0
        while (m.find()) {
            if (m.start() > last) encodeSegment(normalized.substring(last, m.start()), out)
            addedTokens[m.group()]?.let { out.add(it) }
            last = m.end()
        }
        if (last < normalized.length) encodeSegment(normalized.substring(last), out)
        return out.toIntArray()
    }

    fun decode(ids: IntArray, skipSpecial: Boolean = true): String {
        val bytes = ByteArrayOutputStream(ids.size * 4)
        for (id in ids) {
            if (skipSpecial && id in specialIds) continue
            val tok = idToToken[id] ?: continue
            for (c in tok) {
                val b = CHAR_TO_BYTE[c]
                if (b != null) {
                    bytes.write(b.toInt() and 0xFF)
                } else {
                    val utf8 = c.toString().toByteArray(Charsets.UTF_8)
                    bytes.write(utf8, 0, utf8.size)
                }
            }
        }
        return bytes.toByteArray().toString(Charsets.UTF_8)
    }

    private fun encodeSegment(segment: String, out: MutableList<Int>) {
        val m = PRE_TOKENIZE.matcher(segment)
        while (m.find()) {
            val raw = m.group().toByteArray(Charsets.UTF_8)
            val byteChars = CharArray(raw.size) { i -> BYTE_TO_CHAR[raw[i].toInt() and 0xFF] }
            for (piece in bpe(byteChars)) {
                vocab[piece]?.let { out.add(it) }
            }
        }
    }

    private fun bpe(chars: CharArray): List<String> {
        if (chars.isEmpty()) return emptyList()
        var word = ArrayList<String>(chars.size).apply {
            for (c in chars) add(c.toString())
        }
        while (word.size > 1) {
            var bestRank = Int.MAX_VALUE
            var bestA = ""
            var bestB = ""
            for (i in 0 until word.size - 1) {
                val r = mergeRank[pairKey(word[i], word[i + 1])] ?: continue
                if (r < bestRank) {
                    bestRank = r
                    bestA = word[i]
                    bestB = word[i + 1]
                }
            }
            if (bestRank == Int.MAX_VALUE) break
            val next = ArrayList<String>(word.size)
            var i = 0
            while (i < word.size) {
                if (i < word.size - 1 && word[i] == bestA && word[i + 1] == bestB) {
                    next.add(bestA + bestB)
                    i += 2
                } else {
                    next.add(word[i])
                    i += 1
                }
            }
            word = next
        }
        return word
    }

    companion object {
        // Matches Qwen2.5 tokenizer.json Split pattern.
        private val PRE_TOKENIZE = Pattern.compile(
            "(?i:'s|'t|'re|'ve|'m|'ll|'d)|[^\\r\\n\\p{L}\\p{N}]?\\p{L}+|\\p{N}| ?[^\\s\\p{L}\\p{N}]+[\\r\\n]*|\\s*[\\r\\n]+|\\s+(?!\\S)|\\s+",
            Pattern.UNICODE_CHARACTER_CLASS,
        )

        private val BYTE_TO_CHAR = CharArray(256).also { map ->
            var extra = 256
            for (b in 0..255) {
                val direct = (b in 33..126) || (b in 161..172) || (b in 174..255)
                map[b] = (if (direct) b else extra++).toChar()
            }
        }

        private val CHAR_TO_BYTE = HashMap<Char, Byte>(256).apply {
            BYTE_TO_CHAR.forEachIndexed { b, c -> put(c, b.toByte()) }
        }

        private fun pairKey(a: String, b: String) = "$a\u0000$b"

        @Suppress("UNCHECKED_CAST")
        fun fromTokenizerJson(stream: InputStream): BpeTokenizer {
            val root = Json.parse(stream.bufferedReader(Charsets.UTF_8).use { it.readText() }) as? Map<String, Any?>
                ?: error("Invalid tokenizer.json")
            val model = root["model"] as? Map<String, Any?> ?: error("Missing model in tokenizer.json")
            val rawVocab = model["vocab"] as? Map<String, Any?> ?: error("Missing vocab in tokenizer.json")
            val vocab = HashMap<String, Int>(rawVocab.size * 2)
            rawVocab.forEach { (k, v) -> (v as? Number)?.let { vocab[k] = it.toInt() } }
            val rawMerges = model["merges"] as? List<Any?> ?: emptyList()
            val merges = ArrayList<String>(rawMerges.size)
            rawMerges.forEach { item ->
                when (item) {
                    is String -> merges.add(item)
                    is List<*> -> if (item.size == 2) merges.add("${item[0]} ${item[1]}")
                }
            }
            val added = HashMap<String, Int>()
            val special = HashSet<Int>()
            val rawAdded = root["added_tokens"] as? List<Any?> ?: emptyList()
            for (entry in rawAdded) {
                val obj = entry as? Map<String, Any?> ?: continue
                val content = obj["content"] as? String ?: continue
                val id = (obj["id"] as? Number)?.toInt() ?: continue
                added[content] = id
                if (obj["special"] == true) special.add(id)
            }
            return BpeTokenizer(vocab, merges, added, special)
        }
    }
}
