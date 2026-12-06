package com.openthinking.blankassistant.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TodosTest {
    @Test fun checkboxesLabelsAndVerbs() {
        assertEquals(
            listOf("Call the bank", "Eggs", "Renew passport", "Buy milk", "Remember to call mom"),
            Todos.parse("[ ] call the bank\n- [x] eggs\nTo do: renew passport\nbuy milk.\nRemember to call mom"),
        )
    }

    @Test fun headingListStopsAtBlankLine() {
        assertEquals(
            listOf("Rice", "Dal", "Curd"),
            Todos.parse("Shopping list\n1. rice\n2) dal\n• curd\n\nSee you at 7"),
        )
    }

    @Test fun mergesSourcesWithoutDuplicates() {
        assertEquals(listOf("Buy milk", "Pay rent"), Todos.parse("Buy milk", "buy milk\nReminder - pay rent"))
    }

    @Test fun ordinaryTextHasNoTodos() {
        assertTrue(Todos.parse("Meeting moved to Friday\nCall\nWhat should we buy?\nOrder #1234 delivered").isEmpty())
    }

    @Test fun notifiesOnlyWhenSomethingIsNew() {
        val split = Todos.split(listOf("buy milk"), "To do: renew passport\nTo do: call the bank\nTo do: pay rent")
        // Direct to-dos are never asked about; dismissed and kept ones are gone from the list.
        assertEquals(
            listOf("Renew passport", "Call the bank"),
            Todos.toNotify(split, kept = setOf("Pay rent"), dismissed = emptySet(), told = emptySet()),
        )
        // One new item lists every open one again, so the notification can replace the old one.
        assertEquals(
            listOf("Renew passport", "Call the bank", "Pay rent"),
            Todos.toNotify(split, emptySet(), emptySet(), told = setOf("renew passport", "call the bank")),
        )
        assertEquals(emptyList<String>(), Todos.toNotify(split, emptySet(), setOf("Pay rent"), told = setOf("renew passport", "call the bank")))
    }

    @Test fun splitSeparatesDirectAndSuggested() {
        val split = Todos.split(listOf("Buy milk"), "Shopping list:\n1. Buy milk\n2. Call mom")
        assertEquals(listOf("Buy milk"), split.direct)
        assertEquals(listOf("Call mom"), split.suggested)
    }

    @Test fun splitDeduplicatesCaseInsensitively() {
        val split = Todos.split(listOf("buy milk"), "Buy Milk\nTo do: pay rent")
        assertEquals(listOf("Buy milk"), split.direct)
        assertEquals(listOf("Pay rent"), split.suggested)
    }

    @Test fun splitTextCardWithCaptionEqualsOcrHasNoSuggestions() {
        val note = "To do: buy milk\nTo do: pay rent"
        val split = Todos.split(listOf(note), note)
        assertEquals(listOf("Buy milk", "Pay rent"), split.direct)
        assertTrue(split.suggested.isEmpty())
    }

    private val zone = java.time.ZoneId.of("Asia/Kolkata")
    private val now = java.time.LocalDateTime.of(2026, 11, 7, 12, 0).atZone(zone).toInstant().toEpochMilli() // a Saturday

    // A date with no time means the start of that day in the local zone.
    private fun allDay(month: Int, day: Int) =
        java.time.LocalDate.of(2026, month, day).atStartOfDay(zone).toInstant().toEpochMilli()

    @Test fun dueFromWeekday() {
        assertEquals(allDay(11, 13), Todos.due("Submit essay by Friday", now, zone))
        assertEquals(allDay(11, 13), Todos.due("Pay rent by Friday", now, zone)) // no cue word of its own
    }

    @Test fun dueFromDate() {
        assertEquals(allDay(12, 5), Todos.due("Pay rent on 5 Dec", now, zone))
    }

    @Test fun noDateMeansNoDue() {
        assertNull(Todos.due("Buy milk", now, zone))
    }

    @Test fun splitWithEmptyInputs() {
        val split = Todos.split(emptyList(), "")
        assertTrue(split.direct.isEmpty())
        assertTrue(split.suggested.isEmpty())
    }

    @Test fun typedNoteWithSomeoneElsesPromiseIsWaiting() {
        val note = "Sam will send the form"
        val split = Todos.split(listOf(note), note)
        assertEquals(listOf(Promise("Send the form", "Sam")), split.waiting)
        assertTrue(split.direct.isEmpty())
        assertTrue(split.suggested.isEmpty())
    }

    @Test fun myPromiseInCaptionIsDirect() {
        val split = Todos.split(listOf("I'll send the deck by Fri"), "")
        assertEquals(listOf("Send the deck by Fri"), split.direct)
        assertTrue(split.suggested.isEmpty())
    }

    @Test fun promisesOnlyInOcrAreSuggestions() {
        val split = Todos.split(listOf(""), "I'll send the deck by Fri\nSam will send the form")
        assertTrue(split.direct.isEmpty())
        assertTrue(split.waiting.isEmpty())
        assertEquals(listOf("Send the deck by Fri", "Sam: Send the form"), split.suggested)
    }

    @Test fun promiseAlreadyFoundByParseIsNotRepeated() {
        val split = Todos.split(listOf("To do: send the deck\nI'll send the deck"), "")
        assertEquals(listOf("Send the deck"), split.direct)
    }

    @Test fun screenshotPaymentRequestLandsInSuggestions() {
        val split = Todos.split(listOf(""), "Sam requested ₹500 from you")
        assertTrue(split.direct.isEmpty())
        assertTrue(split.waiting.isEmpty())
        assertEquals(listOf("Pay Sam ₹500"), split.suggested)
    }

    @Test fun captionPaymentRequestIsDirectAndWaitingIsWaiting() {
        val split = Todos.split(listOf("You owe Sam $12.50\nYou requested $20 from Sam"), "")
        assertEquals(listOf("Pay Sam $12.50"), split.direct)
        assertEquals(listOf(Promise("Pay $20", "Sam")), split.waiting)
        assertTrue(split.suggested.isEmpty())
    }

    @Test fun moneyItemAlreadyFoundByExistingParsersIsNotDuplicated() {
        val split = Todos.split(
            listOf("To do: Pay Sam ₹500\nI'll pay Alex $10\nPriya will pay $20"),
            "Sam requested ₹500\nAlex has requested $10\nYou requested $20 from Priya",
        )
        assertEquals(listOf("Pay Sam ₹500", "Pay Alex $10"), split.direct)
        assertEquals(listOf(Promise("Pay $20", "Priya")), split.waiting)
        assertTrue(split.suggested.isEmpty())
    }

    @Test fun shownAppliesKeptAndDeleted() {
        val split = Split(direct = listOf("Buy milk", "Call mom"), suggested = listOf("Pay rent", "Book tickets", "Renew passport"))
        val (checklist, open) = Todos.shown(split, kept = setOf("Pay rent", "Book tickets"), dismissed = setOf("buy milk", "Renew passport"))
        // A deleted direct to-do is gone (any case), kept suggestions join the checklist, dismissed ones leave the suggestions.
        assertEquals(listOf("Call mom", "Pay rent", "Book tickets"), checklist)
        assertTrue(open.isEmpty())
        // Undo of a delete clears the state, so the item is back where it was.
        assertEquals(listOf("Buy milk", "Call mom") to listOf("Pay rent", "Book tickets", "Renew passport"), Todos.shown(split, emptySet(), emptySet()))
    }
}
