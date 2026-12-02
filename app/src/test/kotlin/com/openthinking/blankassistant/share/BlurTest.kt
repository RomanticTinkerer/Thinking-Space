package com.openthinking.blankassistant.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BlurTest {
    private val a = Redact.Box(10, 20, 200, 50)
    private val b = Redact.Box(10, 60, 200, 90)

    @Test fun tapTogglesTheLineUnderIt() {
        assertEquals(setOf(a, b), Blur.toggle(setOf(a), listOf(a, b), 100, 75))
        assertEquals(emptySet<Redact.Box>(), Blur.toggle(setOf(a), listOf(a, b), 100, 30))
    }

    @Test fun tapOnNothingChangesNothing() {
        assertEquals(setOf(a), Blur.toggle(setOf(a), listOf(a, b), 500, 500))
    }

    @Test fun paddingStaysInsideTheImage() {
        assertEquals(Redact.Box(0, 14, 120, 56), Blur.padded(Redact.Box(2, 20, 118, 50), 120, 300))
        assertNull(Blur.padded(Redact.Box(500, 20, 600, 50), 120, 300))
    }
}
