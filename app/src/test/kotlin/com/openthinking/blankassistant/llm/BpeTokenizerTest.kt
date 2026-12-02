package com.openthinking.blankassistant.llm

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream

class BpeTokenizerTest {

    private fun tinyFixture(): BpeTokenizer {
        val vocab = linkedMapOf(
            "h" to 0,
            "i" to 1,
            "!" to 2,
            "Ġ" to 3,
            "m" to 4,
            "o" to 5,
            "hi" to 6,
            "Ġm" to 7,
            "om" to 8,
            "Ġmom" to 9,
            "Ã" to 10,
            "©" to 11,
        )
        // Merge "Ġ" + "m" before "m" + "o", then "om", then "Ġm" + "om" -> "Ġmom".
        val merges = listOf("h i", "Ġ m", "o m", "Ġm om")
        val added = mapOf("<|im_start|>" to 100, "<|im_end|>" to 101)
        val special = setOf(100, 101)
        return BpeTokenizer(vocab, merges, added, special)
    }

    @Test
    fun encodesSpecialTokensAndBpeMerges() {
        val tok = tinyFixture()
        val ids = tok.encode("<|im_start|>hi mom!<|im_end|>")
        assertArrayEquals(intArrayOf(100, 6, 9, 2, 101), ids)
        assertEquals("hi mom!", tok.decode(ids, skipSpecial = true))
        assertEquals("<|im_start|>hi mom!<|im_end|>", tok.decode(ids, skipSpecial = false))
    }

    @Test
    fun decodesUtf8BytesAcrossTokens() {
        val tok = tinyFixture()
        // 'é' in UTF-8 is 0xC3 0xA9, which map directly to 'Ã' (10) and '©' (11) in ByteLevel BPE.
        val ids = tok.encode("e\u0301") // decomposed e + acute -> NFC "é"
        assertArrayEquals(intArrayOf(10, 11), ids)
        assertEquals("é", tok.decode(ids))
    }

    @Test
    fun loadsFromTokenizerJsonStream() {
        val json = """
            {
              "added_tokens": [
                {"id": 100, "content": "<|im_start|>", "special": true},
                {"id": 101, "content": "<|im_end|>", "special": true}
              ],
              "model": {
                "type": "BPE",
                "vocab": {"a": 0, "b": 1, "ab": 2},
                "merges": ["a b"]
              }
            }
        """.trimIndent()
        val tok = BpeTokenizer.fromTokenizerJson(ByteArrayInputStream(json.toByteArray(Charsets.UTF_8)))
        assertArrayEquals(intArrayOf(100, 2, 101), tok.encode("<|im_start|>ab<|im_end|>"))
        assertEquals("ab", tok.decode(intArrayOf(100, 2, 101)))
    }
}
