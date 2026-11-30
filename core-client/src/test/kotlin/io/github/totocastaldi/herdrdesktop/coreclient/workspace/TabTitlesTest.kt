package io.github.totocastaldi.herdrdesktop.coreclient.workspace

import io.github.totocastaldi.herdrdesktop.coreclient.agents.AgentRecord
import io.github.totocastaldi.herdrdesktop.coreclient.agents.AgentSnapshot
import io.github.totocastaldi.herdrdesktop.coreclient.agents.AgentState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TabTitlesTest {
    private val inSpace = mapOf(AgentRecord.APP_SPACE_LABEL to "sp1", AgentRecord.SEEN_LABEL to "0")

    private fun tab(vararg terminals: String?, name: String = "") = Tab(
        "tb1",
        name,
        PaneNode.Split("tb1", Axis.ROW, terminals.mapIndexed { i, t -> PaneNode.Leaf("p$i", t) })
    )

    private fun snapshot(vararg records: AgentRecord) =
        AgentSnapshot(1, records.associateBy { it.address }, setOf("sp1"))

    private val shell = AgentRecord("t1", title = "toto@vps: ~/herdr", labels = inSpace)
    private val claude = AgentRecord(
        "t2",
        title = "✳ Claude Code",
        reported = true,
        status = "working",
        app = "claude",
        turn = 1,
        labels = inSpace
    )

    @Test
    fun `an unnamed tab shows the title of the terminal of its active pane`() {
        val title = TabTitles.of(tab("t1", "t2"), 0, null, snapshot(shell, claude))
        assertEquals(TabTitle("toto@vps: ~/herdr"), title)
    }

    @Test
    fun `an agent that exited back to the shell shows the terminal title again`() {
        val exited = claude.copy(status = null, title = "toto@vps: ~/herdr")
        assertEquals(TabTitle("toto@vps: ~/herdr"), TabTitles.of(tab("t2"), 0, null, snapshot(exited)))
    }

    @Test
    fun `an agent in the active pane shows its name and its state`() {
        val title = TabTitles.of(tab("t1", "t2"), 0, "p1", snapshot(shell, claude))
        assertEquals(TabTitle("claude", AgentState.WORKING), title)
        val named = claude.copy(name = "reviewer", status = "blocked")
        assertEquals(TabTitle("reviewer", AgentState.BLOCKED), TabTitles.of(tab("t2"), 0, null, snapshot(named)))
    }

    @Test
    fun `the state follows the agent's turns and what was seen`() {
        val done = claude.copy(status = "done", turn = 3, labels = inSpace + (AgentRecord.SEEN_LABEL to "2"))
        assertEquals(AgentState.DONE, TabTitles.of(tab("t2"), 0, null, snapshot(done)).state)
        val seen = done.copy(labels = inSpace + (AgentRecord.SEEN_LABEL to "3"))
        assertEquals(AgentState.IDLE, TabTitles.of(tab("t2"), 0, null, snapshot(seen)).state)
    }

    @Test
    fun `a terminal name wins over the title for a plain terminal`() {
        val named = shell.copy(name = " logs ")
        assertEquals(TabTitle("logs"), TabTitles.of(tab("t1"), 0, null, snapshot(named)))
    }

    @Test
    fun `an agent of the desktop app is shown as a plain terminal`() {
        val foreign = claude.copy(labels = mapOf("herdr.space" to "x"))
        assertEquals(TabTitle("✳ Claude Code"), TabTitles.of(tab("t2"), 0, null, snapshot(foreign)))
    }

    @Test
    fun `an agent labelled with a space that is not in this machine's document is shown as a plain terminal`() {
        // BUG-006: a terminal of another machine added to this core, in a space of that machine's document.
        val other = claude.copy(address = "walle/t2", labels = mapOf(AgentRecord.APP_SPACE_LABEL to "sp9"))
        assertEquals(TabTitle("✳ Claude Code"), TabTitles.of(tab("walle/t2"), 0, null, snapshot(other)))
    }

    @Test
    fun `without a known terminal or title the tab shows its position`() {
        assertEquals(TabTitle("3"), TabTitles.of(tab(null), 2, null, snapshot(shell)))
        assertEquals(TabTitle("2"), TabTitles.of(tab("t9"), 1, null, snapshot(shell)))
        assertEquals(TabTitle("1"), TabTitles.of(tab("t1"), 0, null, null))
        assertEquals(TabTitle("1"), TabTitles.of(tab("t1"), 0, null, snapshot(shell.copy(title = " "))))
    }

    @Test
    fun `a named tab shows its name, without the agent's state`() {
        assertEquals(TabTitle("build"), TabTitles.of(tab("t2", name = " build "), 0, null, snapshot(claude)))
    }

    @Test
    fun `the active pane is the focused one, else the last after a close, else the first`() {
        val t = tab("t1", "t2", "t3")
        assertEquals("p1", TabTitles.activeLeaf(t, "p1")?.id)
        assertEquals("p2", TabTitles.activeLeaf(t, "gone")?.id)
        assertEquals("p0", TabTitles.activeLeaf(t, null)?.id)
        assertNull(TabTitles.activeLeaf(Tab("e", "", PaneNode.Split("e", Axis.ROW, emptyList())), null))
    }
}
