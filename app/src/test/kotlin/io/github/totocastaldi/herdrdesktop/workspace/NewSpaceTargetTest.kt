package io.github.totocastaldi.herdrdesktop.workspace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NewSpaceTargetTest {
    private val machines = listOf("a", "b", "c")

    @Test
    fun theMachineOfTheLastSpaceShownWhenItIsConnected() {
        assertEquals("c", NewSpaceTarget.choose("c", machines, setOf("b", "c")))
    }

    @Test
    fun theFirstConnectedMachineInTheSavedOrderWhenTheLastOneIsNotConnected() {
        assertEquals("b", NewSpaceTarget.choose("a", machines, setOf("c", "b")))
    }

    @Test
    fun theFirstConnectedMachineWithoutASpaceShownBefore() {
        assertEquals("a", NewSpaceTarget.choose(null, machines, setOf("c", "a")))
    }

    @Test
    fun aRemovedMachineIsNotChosen() {
        assertEquals("b", NewSpaceTarget.choose("gone", machines, setOf("gone", "b")))
    }

    @Test
    fun nothingWhenNoMachineIsConnected() {
        assertNull(NewSpaceTarget.choose("a", machines, emptySet()))
        assertNull(NewSpaceTarget.choose(null, emptyList(), emptySet()))
    }
}
