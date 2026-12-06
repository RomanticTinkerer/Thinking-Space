package com.openthinking.blankassistant.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** ButtonText shrinks a label when a line ends inside a word; these are the cases it must tell apart. */
class ButtonTextTest {

    @Test
    fun breaksAtSpacesAndHyphensAreFine() {
        assertFalse(splitsWord("By deadline", 3)) // "By " | "deadline"
        assertFalse(splitsWord("Re-record", 3)) // "Re-" | "record"
        assertFalse(splitsWord("Standard", 8)) // the last line ends with the text
    }

    @Test
    fun breakInsideAWordIsCaught() {
        assertTrue(splitsWord("Standard", 5)) // "Stand" | "ard"
        assertTrue(splitsWord("Fruit salad", 9)) // "Fruit sal" | "ad"
    }
}
