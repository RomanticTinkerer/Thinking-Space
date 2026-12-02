package com.openthinking.blankassistant.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TitlesTest {
    @Test fun captionWinsOverOcr() {
        assertEquals(
            "Dentist receipt",
            Titles.of("Dentist receipt\nPaid in full", "9:41\n87%\nSome long OCR header"),
        )
    }

    @Test fun skipsBlankLinesInCaptionBeforePickingFirstLine() {
        assertEquals(
            "Flight ticket",
            Titles.of("\n   \n  Flight ticket  \nGate B4", "Ignored OCR line"),
        )
    }

    @Test fun skipsStatusBarLines() {
        assertEquals(
            "Grocery list for Saturday",
            Titles.of(null, "9:41\n12:05 PM\n87%\nLTE\n5G\nWi-Fi\nGrocery list for Saturday"),
        )
    }

    @Test fun skipsChatAndUiChrome() {
        assertEquals(
            "Dinner at 8pm near the station",
            Titles.of("", "Back\nSearch\nShare\nReply\nMessage\nType a message\nDinner at 8pm near the station"),
        )
    }

    @Test fun skipsShortAndSymbolHeavyLines() {
        assertEquals(
            "Renew library card",
            Titles.of(null, "OK\n---\n#42.00\n123-456-7890 ext\nRenew library card"),
        )
    }

    @Test fun cutsLongLineOnWordBoundaryWithEllipsis() {
        val result = Titles.of(null, "Pick up the dry cleaning before six today", max = 24)
        assertEquals("Pick up the dry…", result)
        assertTrue(result!!.length <= 24)
    }

    @Test fun cutsSingleLongWordWithEllipsis() {
        val result = Titles.of("Supercalifragilisticexpialidocious", null, max = 10)
        assertEquals("Supercali…", result)
    }

    @Test fun allJunkOcrGivesNull() {
        assertNull(Titles.of(null, "9:41\n87%\nLTE\nBack\nSearch\nType a message\n12:30 PM • 5G"))
    }

    @Test fun blankAndNullInputsGiveNull() {
        assertNull(Titles.of(null, null))
        assertNull(Titles.of("   \n\t ", "\n  \n"))
    }

    @Test fun collapsesInnerWhitespace() {
        assertEquals("Pay rent", Titles.of("  Pay   \t  rent  ", null))
        assertEquals("Meet Sam at noon", Titles.of("   ", "   Meet   Sam\t\tat   noon   "))
    }
}
