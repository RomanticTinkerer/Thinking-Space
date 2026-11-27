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
}
