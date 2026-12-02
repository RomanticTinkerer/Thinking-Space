package com.openthinking.blankassistant.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchQueryTest {

    @Test
    fun blankGivesNull() {
        assertNull(SearchQuery.build(""))
        assertNull(SearchQuery.build("   \n\t"))
        assertNull(SearchQuery.build("- * : ( ) \"\""))
    }

    @Test
    fun termsArePrefixedAndAnded() {
        assertEquals("\"invo*\"", SearchQuery.build("invo"))
        assertEquals("\"school*\" \"bus*\"", SearchQuery.build("  school   bus "))
    }

    @Test
    fun phrasesStayPhrases() {
        assertEquals("\"school pickup\" \"mon*\"", SearchQuery.build("\"school pickup\" mon"))
        // An unclosed quote still runs to the end as a phrase.
        assertEquals("\"school pickup\"", SearchQuery.build("\"school pickup"))
    }

    @Test
    fun operatorsAreJustWords() {
        assertEquals("\"cats*\" \"AND*\" \"dogs*\" \"OR*\" \"NOT*\" \"NEAR*\" \"birds*\"", SearchQuery.build("cats AND dogs OR NOT NEAR birds"))
    }

    @Test
    fun specialCharsAreDropped() {
        assertEquals("\"foo*\"", SearchQuery.build("-foo*"))
        assertEquals("\"caption ocr*\"", SearchQuery.build("caption:ocr"))
        assertEquals("\"a*\" \"b*\"", SearchQuery.build("(a) (b"))
        assertEquals("\"e mail*\"", SearchQuery.build("e-mail"))
        assertEquals("\"don t*\"", SearchQuery.build("don't"))
        assertEquals("\"say hi\"", SearchQuery.build("\"say* hi:\""))
    }

    @Test
    fun keepsNonAsciiWords() {
        assertEquals("\"café*\"", SearchQuery.build("café"))
        assertEquals("\"हिंदी*\"", SearchQuery.build("हिंदी"))
    }
}
