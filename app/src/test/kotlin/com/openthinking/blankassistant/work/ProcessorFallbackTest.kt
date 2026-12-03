package com.openthinking.blankassistant.work

import com.openthinking.blankassistant.llm.Action
import com.openthinking.blankassistant.llm.Intent
import com.openthinking.blankassistant.text.Intents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProcessorFallbackTest {
    @Test fun reminderAndEventMapToReminder() {
        assertEquals(
            Intents.Found(Intents.Kind.REMINDER, "Call mom", 1_700_000_000_000L),
            Processor.toFound(Intent(Action.REMINDER, "Call mom", 1_700_000_000_000L)),
        )
        assertEquals(
            Intents.Found(Intents.Kind.REMINDER, "Dentist", 1_700_000_000_000L),
            Processor.toFound(Intent(Action.EVENT, "Dentist", 1_700_000_000_000L)),
        )
    }

    @Test fun todoMapsAndNoteReturnsNull() {
        assertEquals(
            Intents.Found(Intents.Kind.TODO, "Buy milk", null),
            Processor.toFound(Intent(Action.TODO, "Buy milk", null)),
        )
        assertNull(Processor.toFound(Intent(Action.NOTE, "Gate code 1234", null)))
        assertNull(Processor.toFound(null))
    }
}
