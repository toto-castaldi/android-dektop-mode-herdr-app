package io.github.totocastaldi.herdrdesktop.agents

import io.github.totocastaldi.herdrdesktop.coreclient.agents.AgentState
import io.github.totocastaldi.herdrdesktop.coreclient.agents.AgentView
import io.github.totocastaldi.herdrdesktop.coreclient.machine.Machine
import io.github.totocastaldi.herdrdesktop.coreclient.machine.MachineAuth
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.PaneLocation
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Space
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Workspace
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceEdits
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AgentRowsTest {
    private fun machine(id: String) = Machine(id, "name-$id", "$id.example", user = "u", auth = MachineAuth.Key("k"))

    private fun agent(machine: String, address: String) =
        AgentView(machine, address, address, AgentState.WORKING, "", null)

    private val machines = listOf(machine("a"), machine("b"))
    private val agents = mapOf(
        "b" to listOf(agent("b", "t9")),
        "a" to listOf(agent("a", "t1"), agent("a", "t2"))
    )
    private val states = mapOf(
        "a" to WorkspaceState.Ready(
            Workspace(listOf(Space("s1", tabs = listOf(WorkspaceEdits.singlePaneTab("tb1", "p1", "t1"))))),
            emptyMap()
        )
    )
    private val rows = AgentRows.of(machines, agents, states)

    private fun address(row: AgentRow?) = row?.let { "${it.agent.machineId}/${it.agent.address}" }

    @Test
    fun rowsFollowTheMachinesWithThePaneOfEachAgent() {
        assertEquals(listOf("a/t1", "a/t2", "b/t9"), rows.map(::address))
        assertEquals(PaneLocation("s1", "tb1", "p1"), rows[0].pane)
        assertNull(rows[1].pane)
        assertNull(rows[2].pane)
        assertEquals("name-b", rows[2].machineName)
    }

    @Test
    fun altDownAndAltUpMoveThroughTheAgentsAcrossMachinesAndWrapAround() {
        assertEquals("a/t2", address(AgentRows.step(rows, AgentKey("a", "t1"), 1)))
        assertEquals("b/t9", address(AgentRows.step(rows, AgentKey("a", "t2"), 1)))
        assertEquals("a/t1", address(AgentRows.step(rows, AgentKey("b", "t9"), 1)))
        assertEquals("b/t9", address(AgentRows.step(rows, AgentKey("a", "t1"), -1)))
        assertEquals("a/t1", address(AgentRows.step(rows, AgentKey("a", "t2"), -1)))
    }

    @Test
    fun fromATerminalThatIsNotAnAgentDownGoesToTheFirstAndUpToTheLast() {
        assertEquals("a/t1", address(AgentRows.step(rows, AgentKey("a", "shell"), 1)))
        assertEquals("b/t9", address(AgentRows.step(rows, AgentKey("a", "shell"), -1)))
        assertEquals("a/t1", address(AgentRows.step(rows, null, 1)))
        assertEquals("b/t9", address(AgentRows.step(rows, null, -1)))
        // Same address on another machine is another terminal.
        assertEquals("a/t1", address(AgentRows.step(rows, AgentKey("b", "t1"), 1)))
    }

    @Test
    fun withoutAgentsNothingIsSelected() {
        assertNull(AgentRows.step(emptyList(), AgentKey("a", "t1"), 1))
        assertNull(AgentRows.step(emptyList(), null, -1))
    }

    @Test
    fun selectingARowBringsItsPaneToTheFrontOrPeeksAtIt() {
        var focus: PaneFocus? = null
        var peek: PeekRequest? = null
        selectAgent(rows[0], { focus = it }, { peek = it })
        assertEquals(PaneLocation("s1", "tb1", "p1"), focus?.location)
        assertNull(peek)
        focus = null
        selectAgent(rows[2], { focus = it }, { peek = it })
        assertNull(focus)
        assertEquals("b" to "t9", peek?.let { it.machineId to it.address })
    }

    @Test
    fun theAgentOfTheFocusedPaneIsHighlighted() {
        assertEquals(AgentKey("a", "t1"), AgentRows.highlighted(rows, AgentKey("a", "t1")))
    }

    @Test
    fun aShellHighlightsNoAgent() {
        assertNull(AgentRows.highlighted(rows, AgentKey("a", "shell")))
        assertNull(AgentRows.highlighted(rows, null))
    }

    @Test
    fun theAgentInPeekIsHighlightedEvenWithoutAPane() {
        // The window reports the peek's terminal in place of the focused pane's while the peek is open.
        assertEquals(AgentKey("b", "t9"), AgentRows.highlighted(rows, AgentKey("b", "t9")))
    }

    @Test
    fun theSameAddressOnAnotherMachineIsNotHighlighted() {
        assertNull(AgentRows.highlighted(rows, AgentKey("b", "t1")))
        assertNull(AgentRows.highlighted(rows, AgentKey("c", "t9")))
    }

    @Test
    fun anAgentThatExitedIsNoLongerHighlighted() {
        val left = AgentRows.of(machines, mapOf("a" to listOf(agent("a", "t2"))), states)
        assertNull(AgentRows.highlighted(left, AgentKey("a", "t1")))
    }
}
