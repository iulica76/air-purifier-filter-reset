package com.topit.filterreset

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiStateTest {

    @Test
    fun `without contact only a pending reset can be pressed, to cancel it`() {
        for (phase in Phase.entries) {
            val canPress = UiState(phase = phase, inContact = false).canPress
            if (phase == Phase.WAITING) assertTrue(canPress) else assertFalse("$phase", canPress)
        }
    }

    @Test
    fun `with contact the button works except while a reset is running`() {
        for (phase in Phase.entries) {
            val canPress = UiState(phase = phase, inContact = true).canPress
            if (phase == Phase.WORKING) assertFalse(canPress) else assertTrue("$phase", canPress)
        }
    }

    @Test
    fun `the button never works without NFC`() {
        for (phase in Phase.entries) {
            assertFalse(UiState(phase = phase, nfc = NfcStatus.OFF, inContact = true).canPress)
        }
    }
}
