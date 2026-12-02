package com.openthinking.blankassistant.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CaptureStoreNameTest {

    @Test
    fun imageNamesGiveTheirBase() {
        assertEquals("Screenshot1", CaptureStore.baseOf("Screenshot1.png"))
        assertEquals("Screenshot12", CaptureStore.baseOf("Screenshot12.webp"))
        assertEquals("Screenshot3 (1)", CaptureStore.baseOf("Screenshot3 (1).png"))
    }

    @Test
    fun otherFilesAreNotImages() {
        assertNull(CaptureStore.baseOf("Screenshot1_Note.m4a"))
        assertNull(CaptureStore.baseOf("Screenshot1.pdf"))
        assertNull(CaptureStore.baseOf(".png"))
        assertNull(CaptureStore.baseOf("Screenshot1.png.m4a"))
    }
}
