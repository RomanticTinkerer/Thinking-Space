package com.openthinking.blankassistant.text

import org.junit.Assert.assertEquals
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

    @Test fun splitWithEmptyInputs() {
        val split = Todos.split(emptyList(), "")
        assertTrue(split.direct.isEmpty())
        assertTrue(split.suggested.isEmpty())
    }
}
