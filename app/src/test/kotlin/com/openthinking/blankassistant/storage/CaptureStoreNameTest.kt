package com.openthinking.blankassistant.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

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

    @Test
    fun vaultFilesGroupByBaseImageFirst() {
        val names = listOf(
            "Screenshot1_Note.m4a", "Screenshot1.pdf", "Screenshot1.webp",
            "Screenshot2_Note (1).m4a", "Screenshot2.png",
            "Screenshot3.webp.part", // half written: never counts
            "Screenshot4_Note.m4a", // note without its image: not a memory
        )
        val groups = CaptureStore.groupVault(names.map(::File))
        assertEquals(setOf("Screenshot1", "Screenshot2"), groups.keys)
        assertEquals(listOf("Screenshot1.webp", "Screenshot1_Note.m4a", "Screenshot1.pdf"), groups.getValue("Screenshot1").map { it.name })
        assertEquals(listOf("Screenshot2.png", "Screenshot2_Note (1).m4a"), groups.getValue("Screenshot2").map { it.name })
    }
}
