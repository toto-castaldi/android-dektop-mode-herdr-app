package io.github.totocastaldi.herdrdesktop.panel

import io.github.totocastaldi.herdrdesktop.coreclient.connection.MachineStatus
import io.github.totocastaldi.herdrdesktop.coreclient.machine.Machine
import io.github.totocastaldi.herdrdesktop.coreclient.machine.MachineAuth
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Space
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.TerminalInfo
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Workspace
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceEdits
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpaceGroupsTest {
    private fun machine(id: String) = Machine(id, "name-$id", "$id.example", user = "u", auth = MachineAuth.Key("k"))

    private val connected = MachineStatus.Connected(null, "0.9.0")

    private val ready = WorkspaceState.Ready(
        Workspace(
            listOf(
                Space("sp1", tabs = listOf(WorkspaceEdits.singlePaneTab("tb1", "p1", "t1"))),
                Space("sp2", name = "Server"),
                Space("sp3")
            )
        ),
        mapOf("t1" to TerminalInfo("t1", "/home/toto/herdr", true))
    )

    @Test
    fun everyMachineIsListedInOrderWithItsStatus() {
        val groups = SpaceGroups.of(
            listOf(machine("local"), machine("a"), machine("b")),
            mapOf("a" to connected, "b" to MachineStatus.AuthFailed),
            emptyMap()
        )
        assertEquals(listOf("local", "a", "b"), groups.map { it.machine.id })
        assertEquals(listOf(MachineStatus.Disconnected, connected, MachineStatus.AuthFailed), groups.map { it.status })
    }

    @Test
    fun aConnectedMachineListsItsSpacesWithTheirNames() {
        val group = SpaceGroups.of(listOf(machine("a")), mapOf("a" to connected), mapOf("a" to ready)).single()
        assertEquals(listOf("sp1", "sp2", "sp3"), group.spaces.map { it.space.id })
        assertEquals(listOf(0, 1, 2), group.spaces.map { it.index })
        // Unnamed: the folder of the first terminal; named: its name; neither: its position.
        assertEquals(listOf("herdr", "Server", "3"), group.spaces.map { it.label })
        assertTrue(group.canCreate)
    }

    @Test
    fun spacesOfEachMachineStayUnderIt() {
        val other = WorkspaceState.Ready(Workspace(listOf(Space("x1", name = "Other"))), emptyMap())
        val groups = SpaceGroups.of(
            listOf(machine("a"), machine("b")),
            mapOf("a" to connected, "b" to connected),
            mapOf("a" to ready, "b" to other)
        )
        assertEquals(listOf("sp1", "sp2", "sp3"), groups[0].spaces.map { it.space.id })
        assertEquals(listOf("x1"), groups[1].spaces.map { it.space.id })
    }

    @Test
    fun aMachineNotConnectedOrNotReadShowsNoSpacesAndCannotCreateOne() {
        val groups = SpaceGroups.of(
            listOf(machine("a"), machine("b"), machine("c")),
            mapOf("a" to MachineStatus.Connecting, "b" to connected, "c" to connected),
            mapOf("a" to ready, "b" to WorkspaceState.Loading)
        )
        groups.forEach {
            assertEquals(emptyList<SpaceItem>(), it.spaces)
            assertFalse(it.canCreate)
        }
    }
}
