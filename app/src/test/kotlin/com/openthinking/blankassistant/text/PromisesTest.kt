package com.openthinking.blankassistant.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PromisesTest {
    @Test fun sendYouIndirectObjectRemoved() {
        assertEquals(
            listOf(Promise("Send the deck by Fri", null)),
            Promises.parse("I'll send you the deck by Fri")
        )
    }

    @Test fun directPromiseMine() {
        assertEquals(
            listOf(Promise("Call the plumber tomorrow", null)),
            Promises.parse("I will call the plumber tomorrow")
        )
    }

    @Test fun thirdPersonDirectPromise() {
        assertEquals(
            listOf(Promise("Send the form", "Sam")),
            Promises.parse("Sam will send the form")
        )
    }

    @Test fun thirdPersonSaidPromise() {
        assertEquals(
            listOf(Promise("Send the form", "Sam")),
            Promises.parse("Sam said he'll send the form")
        )
    }

    @Test fun nonActionVerbsBlocked() {
        val text = "I'll be there\nI'll see\nI'll think about it\nI'll try\nI will be late\nwe'll see"
        assertTrue(Promises.parse(text).isEmpty())
    }

    @Test fun letYouKnowBlocked() {
        assertTrue(Promises.parse("I'll let you know tomorrow").isEmpty())
    }

    @Test fun questionsIgnored() {
        assertTrue(Promises.parse("Will you send it?").isEmpty())
    }

    @Test fun impersonalSubjectsIgnored() {
        val text = "It will rain\nThis will take time\nThat will be fine\nThere will be food"
        assertTrue(Promises.parse(text).isEmpty())
    }

    @Test fun pronounsIgnoredAsWho() {
        val text = "He will send it\nShe will send it\nThey will send it\nWe will send it\nYou will send it"
        assertTrue(Promises.parse(text).isEmpty())
    }

    @Test fun deduplicatesCaseInsensitively() {
        val text = "I will send the form.\nI'll send the form"
        assertEquals(
            listOf(Promise("Send the form", null)),
            Promises.parse(text)
        )
    }

    @Test fun multipleSentencesParsed() {
        val text = "I'll send the report. Sam will review it."
        assertEquals(
            listOf(Promise("Send the report", null), Promise("Review it", "Sam")),
            Promises.parse(text)
        )
    }

    @Test fun trimsPunctuationAndCapitalizes() {
        assertEquals(
            listOf(Promise("Fix the bug", null)),
            Promises.parse("i will fix the bug...")
        )
    }

    @Test fun curlyApostrophe() {
        assertEquals(listOf(Promise("Book the cab", null)), Promises.parse("I\u2019ll book the cab"))
    }
}
