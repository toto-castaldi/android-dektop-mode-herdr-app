package io.github.totocastaldi.herdrdesktop.workspace

import io.github.totocastaldi.herdrdesktop.coreclient.agents.AgentState
import io.github.totocastaldi.herdrdesktop.coreclient.agents.AgentView
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Axis
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.PaneNode
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Tab
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.TerminalInfo
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Workspace
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceEdits
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StatusBarModelTest {
    private val single = WorkspaceEdits.singlePaneTab("tb1", "p1", "t1")
    private val split = Tab(
        "tb2",
        root = PaneNode.Split(
            "tb2",
            Axis.ROW,
            listOf(PaneNode.Leaf("p1", "t1", weight = 1.0), PaneNode.Leaf("p2", "devbox/t2", weight = 1.0))
        )
    )

    private fun state(vararg terminals: Pair<String, String>) = WorkspaceState.Ready(
        Workspace(emptyList()),
        terminals.associate { (address, cwd) -> address to TerminalInfo(address, cwd, true) }
    )

    private fun agent(machine: String, address: String) =
        AgentView(machine, address, address, AgentState.WORKING, "", null)

    @Test
    fun theForegroundPaneIsTheFirstUntilAnotherIsFocused() {
        val s = state("t1" to "/repo", "devbox/t2" to "/tmp")
        assertEquals("t1" to "/repo", StatusBarModel.foreground(split, null, s))
        assertEquals("devbox/t2" to "/tmp", StatusBarModel.foreground(split, "p2", s))
    }

    @Test
    fun aClosedFocusedPaneFallsBackToTheLastOne() {
        val s = state("t1" to "/repo", "devbox/t2" to "/tmp")
        assertEquals("devbox/t2" to "/tmp", StatusBarModel.foreground(split, "gone", s))
    }

    @Test
    fun noTabOrNoKnownFolderMeansNoBranchToRead() {
        assertNull(StatusBarModel.foreground(null, null, state("t1" to "/repo")))
        assertNull(StatusBarModel.foreground(single, null, state()))
        assertNull(StatusBarModel.foreground(single, null, state("t1" to "")))
    }

    @Test
    fun theAgentCountIsTheSidebarTotalOverEveryMachine() {
        fun agents(machine: String, n: Int) = List(n) { agent(machine, "t$it") }
        val all = mapOf("a" to agents("a", 2), "b" to agents("b", 3), "removed" to agents("removed", 4))
        assertEquals(5, StatusBarModel.agentCount(listOf("a", "b"), all))
        assertEquals(0, StatusBarModel.agentCount(listOf("a", "b"), emptyMap()))
    }
}
