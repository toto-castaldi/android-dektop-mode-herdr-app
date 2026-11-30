package io.github.totocastaldi.herdrdesktop.workspace

import io.github.totocastaldi.herdrdesktop.coreclient.connection.MachineStatus
import io.github.totocastaldi.herdrdesktop.coreclient.machine.Machine
import io.github.totocastaldi.herdrdesktop.coreclient.machine.MachineAuth
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Space
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Workspace
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceEdits
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceState
import io.github.totocastaldi.herdrdesktop.panel.SpaceGroups
import io.github.totocastaldi.herdrdesktop.panel.SpaceSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The space a window shows once the one it showed closes (REQ-WS-001, US-026). */
class SpaceAfterCloseTest {
    private val before = listOf("a", "b", "c")

    @Test
    fun theSelectedSpaceStaysWhileItIsThere() {
        assertEquals("b", SpaceAfterClose.onMachine("b", before, before))
        assertEquals("a", SpaceAfterClose.onMachine(null, emptyList(), before))
    }

    @Test
    fun aClosedSpaceIsFollowedByThePreviousOneOnTheSameMachine() {
        assertEquals("b", SpaceAfterClose.onMachine("c", before, listOf("a", "b")))
        assertEquals("a", SpaceAfterClose.onMachine("b", before, listOf("a", "c")))
        // The previous one closed as well: the one before it.
        assertEquals("a", SpaceAfterClose.onMachine("c", before, listOf("a")))
    }

    @Test
    fun theFirstSpaceClosedIsFollowedByTheNextOne() {
        assertEquals("b", SpaceAfterClose.onMachine("a", before, listOf("b", "c")))
        // A selection the screen never showed (saved state, an agent's request) falls back to the first.
        assertEquals("b", SpaceAfterClose.onMachine("zz", before, listOf("b", "c")))
    }

    @Test
    fun withoutSpacesLeftTheMachineShowsNone() {
        assertNull(SpaceAfterClose.onMachine("a", listOf("a"), emptyList()))
        assertTrue(SpaceAfterClose.lastClosed("a", listOf("a"), emptyList()))
        // A machine read without spaces did not close any.
        assertFalse(SpaceAfterClose.lastClosed(null, emptyList(), emptyList()))
        assertFalse(SpaceAfterClose.lastClosed("a", emptyList(), emptyList()))
        assertFalse(SpaceAfterClose.lastClosed("a", listOf("a", "b"), listOf("b")))
    }

    @Test
    fun theLastSpaceClosedIsFollowedByTheFirstSpaceOfAnotherConnectedMachineInTheSavedOrder() {
        val groups = SpaceGroups.of(
            listOf(machine("m1"), machine("off"), machine("empty"), machine("m2"), machine("m3")),
            mapOf("m1" to connected, "empty" to connected, "m2" to connected, "m3" to connected),
            mapOf(
                "m1" to ready("x"),
                "off" to ready("o"),
                "empty" to WorkspaceState.Ready(Workspace(emptyList()), emptyMap()),
                "m2" to ready("y1", "y2"),
                "m3" to ready("z")
            )
        )

        assertEquals(SpaceSelection("m2", "y1"), SpaceAfterClose.onOtherMachine("m1", groups))
        assertEquals(SpaceSelection("m1", "x"), SpaceAfterClose.onOtherMachine("m2", groups))
    }

    @Test
    fun withoutAnotherConnectedMachineWithSpacesNoneIsShown() {
        val groups = SpaceGroups.of(
            listOf(machine("m1"), machine("off")),
            mapOf("m1" to connected),
            mapOf("m1" to WorkspaceState.Ready(Workspace(emptyList()), emptyMap()), "off" to ready("o"))
        )

        assertNull(SpaceAfterClose.onOtherMachine("m1", groups))
    }

    private fun machine(id: String) = Machine(id, "name-$id", "$id.example", user = "u", auth = MachineAuth.Key("k"))

    private val connected = MachineStatus.Connected(null, "0.9.0")

    private fun ready(vararg ids: String) = WorkspaceState.Ready(
        Workspace(ids.map { Space(it, tabs = listOf(WorkspaceEdits.singlePaneTab("tb$it", "p$it", "t$it"))) }),
        emptyMap()
    )
}
