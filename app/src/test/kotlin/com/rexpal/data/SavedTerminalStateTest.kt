package com.rexpal.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SavedTerminalStateTest {
    @Test
    fun roundTripsWithAndWithoutZoom() {
        val zoomed = SavedTerminalState("h1", "s1", "w1", "b1", zoomedBlockId = "b1")
        assertEquals(zoomed, decodeSavedTerminalState(encodeSavedTerminalState(zoomed)))

        val plain = SavedTerminalState("h1", "s1", "w1", "b1")
        assertEquals(plain, decodeSavedTerminalState(encodeSavedTerminalState(plain)))
    }

    @Test
    fun rejectsBlankOrMalformedPayloads() {
        assertNull(decodeSavedTerminalState(null))
        assertNull(decodeSavedTerminalState(""))
        assertNull(decodeSavedTerminalState("not json"))
        assertNull(decodeSavedTerminalState("""{"hostId":"h1","sessionId":"s1","windowId":"","blockId":"b1"}"""))
    }

    @Test
    fun appIconFromKeyFallsBackToDefault() {
        assertEquals(AppIcon.DEFAULT, AppIcon.fromKey("default"))
        assertEquals(AppIcon.MONOCHROME_LIGHT, AppIcon.fromKey("monochrome"))
        assertEquals(AppIcon.MONOCHROME_DARK, AppIcon.fromKey("monochrome_dark"))
        assertEquals(AppIcon.DEFAULT, AppIcon.fromKey(null))
        assertEquals(AppIcon.DEFAULT, AppIcon.fromKey("unknown"))
    }
}
