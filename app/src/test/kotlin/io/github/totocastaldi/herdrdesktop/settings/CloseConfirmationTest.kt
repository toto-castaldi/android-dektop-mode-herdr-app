package io.github.totocastaldi.herdrdesktop.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloseConfirmationTest {
    private class MemoryPreference(var value: Boolean) : BooleanPreference {
        val saved = mutableListOf<Boolean>()

        override fun load() = value

        override fun save(value: Boolean) {
            saved += value
            this.value = value
        }
    }

    @Test
    fun startsFromTheSavedValue() {
        assertFalse(CloseConfirmation(MemoryPreference(false)).enabled.value)
        assertTrue(CloseConfirmation(MemoryPreference(true)).enabled.value)
    }

    @Test
    fun aChangeIsSavedAndEffectiveAtOnce() {
        val store = MemoryPreference(false)
        val confirmation = CloseConfirmation(store)
        confirmation.set(true)
        assertTrue(confirmation.enabled.value)
        assertEquals(listOf(true), store.saved)
        // A new start reads the saved choice.
        assertTrue(CloseConfirmation(store).enabled.value)
        confirmation.set(false)
        assertFalse(confirmation.enabled.value)
        assertFalse(CloseConfirmation(store).enabled.value)
    }
}
