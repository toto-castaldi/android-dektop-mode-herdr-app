package io.github.totocastaldi.herdrdesktop.coreclient.workspace

import io.github.totocastaldi.herdrdesktop.coreclient.agents.Placement
import io.github.totocastaldi.herdrdesktop.coreclient.connection.CoreRpc
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Terminals started by agents with the app's space and tab labels (REQ-WS-003), on a simulated core. */
@OptIn(ExperimentalCoroutinesApi::class)
class WorkspaceAdoptionTest {
    private val core = FakeCore()
    private val client = WorkspaceClient(core, CountingIds())

    private suspend fun adopt(): WorkspaceSnapshot =
        client.adopt(client.document.load(), client.terminals.list(all = true)).first

    private fun labels(space: String, tab: String? = null) = buildMap {
        put(CoreTerminals.SPACE_LABEL, space)
        tab?.let { put(CoreTerminals.TAB_LABEL, it) }
    }

    @Test
    fun `a worker labelled with a space and one of its tabs becomes a new pane of that tab, still running`() = runTest {
        val space = client.createSpace().workspace.spaces.single()
        val tab = space.tabs.single()
        core.addTerminal("t9", labels(space.id, tab.id))

        val ws = adopt().workspace

        assertEquals(listOf(listOf("t1", "t9")), ws.space(space.id)!!.tabs.map { it.terminals })
        assertTrue(core.terminals.getValue("t9").live)
        assertEquals(listOf("terminal.run"), core.calls.filter { it in ENDING + "terminal.run" })
    }

    @Test
    fun `without the tab label the worker gets a new tab of the space, whose id it is then labelled with`() = runTest {
        val space = client.createSpace().workspace.spaces.single()
        core.addTerminal("t9", labels(space.id))

        val tabs = adopt().workspace.space(space.id)!!.tabs

        assertEquals(listOf(listOf("t1"), listOf("t9")), tabs.map { it.terminals })
        assertEquals(tabs[1].id, core.terminals.getValue("t9").labels[CoreTerminals.TAB_LABEL])
        assertEquals(space.id, core.terminals.getValue("t9").labels[CoreTerminals.SPACE_LABEL])
    }

    @Test
    fun `a tab the space does not have becomes a new tab with that id, shared by the workers that name it`() = runTest {
        val space = client.createSpace().workspace.spaces.single()
        core.addTerminal("t8", labels(space.id, "tbWorkers"))
        core.addTerminal("t9", labels(space.id, "tbWorkers"))

        val tabs = adopt().workspace.space(space.id)!!.tabs

        assertEquals(listOf("tb2", "tbWorkers"), tabs.map { it.id })
        assertEquals(listOf("t8", "t9"), tabs[1].terminals)
    }

    @Test
    fun `a tab id used by another space is not reused`() = runTest {
        val first = client.createSpace().workspace.spaces.single()
        val second = client.createSpace().workspace.spaces.last()
        core.addTerminal("t9", labels(second.id, first.tabs.single().id))

        val ws = adopt().workspace

        assertEquals(listOf("t1"), ws.space(first.id)!!.tabs.single().terminals)
        val adopted = ws.space(second.id)!!.tabs.last()
        assertEquals(listOf("t9"), adopted.terminals)
        assertEquals(adopted.id, core.terminals.getValue("t9").labels[CoreTerminals.TAB_LABEL])
    }

    @Test
    fun `a space the document does not have, the desktop app's labels and terminals without labels are ignored`() =
        runTest {
            val space = client.createSpace().workspace.spaces.single()
            core.addTerminal("t7", labels("spUnknown"))
            core.addTerminal("t8", mapOf("herdr.space" to space.id, "herdr.tab" to space.tabs.single().id))
            core.addTerminal("t9")
            val before = core.docValue()

            val snapshot = adopt()

            assertEquals(listOf("t1"), snapshot.workspace.spaces.single().tabs.flatMap { it.terminals })
            assertEquals(before, core.docValue())
            assertEquals(
                mapOf("herdr.space" to space.id, "herdr.tab" to space.tabs.single().id),
                core.terminals["t8"]!!.labels
            )
        }

    @Test
    fun `an adopted terminal loses the desktop app's labels, as with keep as tab`() = runTest {
        val space = client.createSpace().workspace.spaces.single()
        core.addTerminal("t9", labels(space.id) + ("herdr.space" to "desktop"))

        adopt()

        assertFalse("herdr.space" in core.terminals.getValue("t9").labels)
    }

    @Test
    fun `removing the space label takes the pane out of the app without ending the terminal`() = runTest {
        val space = client.createSpace().workspace.spaces.single()
        val tab = space.tabs.single()
        core.addTerminal("t9", labels(space.id, tab.id))
        adopt()

        core.terminals.getValue("t9").labels.remove(CoreTerminals.SPACE_LABEL)
        val ws = adopt().workspace

        assertEquals(listOf("t1"), ws.space(space.id)!!.tab(tab.id)!!.terminals)
        assertTrue(core.terminals.getValue("t9").live)
        assertTrue(core.calls.none { it in ENDING })
    }

    @Test
    fun `removing the label of the only pane of a tab closes the tab, not the terminal`() = runTest {
        val space = client.createSpace().workspace.spaces.single()
        core.addTerminal("t9", labels(space.id))
        adopt()

        core.terminals.getValue("t9").labels.remove(CoreTerminals.SPACE_LABEL)
        val tabs = adopt().workspace.space(space.id)!!.tabs

        assertEquals(listOf(listOf("t1")), tabs.map { it.terminals })
        assertTrue(core.terminals.getValue("t9").live)
    }

    @Test
    fun `a finished terminal is not adopted`() = runTest {
        val space = client.createSpace().workspace.spaces.single()
        core.addTerminal("t8", labels(space.id), live = false)

        val ws = adopt().workspace

        assertEquals(listOf(listOf("t1")), ws.space(space.id)!!.tabs.map { it.terminals })
    }

    @Test
    fun `a terminal that ends closes its pane and the rest of the split takes its place, BUG-005`() = runTest {
        val space = client.createSpace().workspace.spaces.single()
        val tab = space.tabs.single()
        val pane = tab.root.let { PaneLayout.leaves(it).single() }
        client.splitPane(space.id, tab.id, pane.id, Axis.COLUMN, null)
        assertEquals(listOf("t1", "t2"), client.document.load().workspace.space(space.id)!!.tab(tab.id)!!.terminals)

        core.terminals.getValue("t2").live = false
        val ws = adopt().workspace

        val root = ws.space(space.id)!!.tab(tab.id)!!.root
        assertEquals(listOf("t1"), root.terminals())
        assertEquals(1, PaneLayout.leaves(root).size)
        assertEquals(client.document.load().workspace, ws)
        assertTrue(core.calls.none { it in ENDING })
    }

    @Test
    fun `a terminal that ends in the only pane of a tab closes the tab, and of the last tab the space`() = runTest {
        val space = client.createSpace().workspace.spaces.single()
        val second = client.createTab(space.id, null).workspace.space(space.id)!!.tabs.last()

        core.terminals.getValue("t2").live = false
        assertEquals(listOf(listOf("t1")), adopt().workspace.space(space.id)!!.tabs.map { it.terminals })
        assertNull(client.document.load().workspace.space(space.id)!!.tab(second.id))

        core.terminals.remove("t1")
        val ws = adopt().workspace

        assertNull(ws.space(space.id))
        assertNull(client.document.load().workspace.space(space.id))
        assertTrue(core.calls.none { it in ENDING })
    }

    @Test
    fun `a missing terminal of a machine added to the core keeps its pane, it may only be unreachable`() {
        val tab = WorkspaceEdits.singlePaneTab("tb1", "p1", "walle/t7")
        val ws = Workspace(listOf(Space("sp1", tabs = listOf(tab))))

        val reconciled = WorkspaceAdoption.reconcile(ws, emptyMap(), CountingIds())

        assertEquals(ws, reconciled.workspace)
        assertTrue(WorkspaceAdoption.ended("walle/t7", mapOf("walle/t7" to TerminalInfo("walle/t7", "", false))))
    }

    @Test
    fun `a pane written after the terminals were listed is not taken for ended`() {
        val before = Workspace(listOf(Space("sp1", tabs = listOf(WorkspaceEdits.singlePaneTab("tb1", "p1", "t1")))))
        val terminals = mapOf("t1" to TerminalInfo("t1", "", true, labels("sp1", "tb1")))
        val after = WorkspaceEdits.addTab(before, "sp1", WorkspaceEdits.singlePaneTab("tb2", "p2", "t2"))

        val ended = WorkspaceAdoption.endedIn(before, terminals)
        val reconciled = WorkspaceAdoption.reconcile(after, terminals, CountingIds(), ended)

        assertEquals(after, reconciled.workspace)
    }

    @Test
    fun `a terminal that ended while the app was away closes its pane at the next session`() = runTest {
        val space = client.createSpace().workspace.spaces.single()
        client.createTab(space.id, null)
        core.terminals.getValue("t2").live = false
        val sessions = MutableStateFlow<Map<String, CoreRpc>>(emptyMap())
        val manager = WorkspaceManager(sessions, backgroundScope, CountingIds())

        sessions.value = mapOf("m1" to core)
        runCurrent()

        val state = manager.state("m1").value as WorkspaceState.Ready
        assertEquals(listOf(listOf("t1")), state.workspace.space(space.id)!!.tabs.map { it.terminals })
        assertEquals(setOf("t1"), state.terminals.keys)
        assertEquals(state.workspace, client.document.load().workspace)
    }

    @Test
    fun `the last terminal of a space that ended while the app was away closes the space at the next session`() =
        runTest {
            val first = client.createSpace().workspace.spaces.single()
            val other = client.createSpace().workspace.spaces.last()
            core.terminals.getValue("t1").live = false
            val sessions = MutableStateFlow<Map<String, CoreRpc>>(emptyMap())
            val manager = WorkspaceManager(sessions, backgroundScope, CountingIds())

            sessions.value = mapOf("m1" to core)
            runCurrent()

            val state = manager.state("m1").value as WorkspaceState.Ready
            assertEquals(listOf(other.id), state.workspace.spaces.map { it.id })
            assertNull(client.document.load().workspace.space(first.id))
        }

    @Test
    fun `a terminal ending in the core's events closes its pane, a dropped session closes nothing`() = runTest {
        val sessions = MutableStateFlow<Map<String, CoreRpc>>(mapOf("m1" to core))
        val manager = WorkspaceManager(sessions, backgroundScope, CountingIds())
        val placements = MutableStateFlow<Map<String, Map<String, Placement>>>(emptyMap())
        manager.follow(placements)
        manager.perform("m1") { createSpace() }
        runCurrent()
        val space = (manager.state("m1").value as WorkspaceState.Ready).workspace.spaces.single()
        manager.perform("m1") { createTab(space.id, null) }
        runCurrent()
        placements.value = mapOf("m1" to mapOf("t1" to Placement(space.id, null), "t2" to Placement(space.id, null)))
        runCurrent()

        sessions.value = emptyMap()
        runCurrent()
        assertEquals(WorkspaceState.Unavailable, manager.state("m1").value)
        assertEquals(2, client.document.load().workspace.space(space.id)!!.tabs.size)

        sessions.value = mapOf("m1" to core)
        runCurrent()
        core.terminals.getValue("t2").live = false
        placements.value = mapOf("m1" to mapOf("t1" to Placement(space.id, null)))
        runCurrent()

        val state = manager.state("m1").value as WorkspaceState.Ready
        assertEquals(listOf(listOf("t1")), state.workspace.space(space.id)!!.tabs.map { it.terminals })
        assertNull(state.error)
    }

    @Test
    fun `nothing to adopt writes nothing`() = runTest {
        client.createSpace()
        val writes = core.calls.count { it == "doc.set" }

        adopt()

        assertEquals(writes, core.calls.count { it == "doc.set" })
        assertTrue(core.calls.none { it == "terminal.label" })
    }

    @Test
    fun `a terminal started while the app was away is adopted at the next session`() = runTest {
        val space = client.createSpace().workspace.spaces.single()
        core.addTerminal("t9", labels(space.id))
        val sessions = MutableStateFlow<Map<String, CoreRpc>>(emptyMap())
        val manager = WorkspaceManager(sessions, backgroundScope, CountingIds())

        sessions.value = mapOf("m1" to core)
        runCurrent()

        val state = manager.state("m1").value as WorkspaceState.Ready
        assertEquals(listOf(listOf("t1"), listOf("t9")), state.workspace.space(space.id)!!.tabs.map { it.terminals })
        assertEquals(
            state.workspace.space(space.id)!!.tabs[1].id,
            state.terminals["t9"]!!.labels[CoreTerminals.TAB_LABEL]
        )
    }

    @Test
    fun `a change of the labels in the core's events reads the machine again`() = runTest {
        val sessions = MutableStateFlow<Map<String, CoreRpc>>(mapOf("m1" to core))
        val manager = WorkspaceManager(sessions, backgroundScope, CountingIds())
        val placements = MutableStateFlow<Map<String, Map<String, Placement>>>(emptyMap())
        manager.follow(placements)
        manager.perform("m1") { createSpace() }
        runCurrent()
        val space = (manager.state("m1").value as WorkspaceState.Ready).workspace.spaces.single()

        core.addTerminal("t9", labels(space.id))
        placements.value = mapOf("m1" to mapOf("t9" to Placement(space.id, null)))
        runCurrent()

        val state = manager.state("m1").value as WorkspaceState.Ready
        assertEquals(2, state.workspace.space(space.id)!!.tabs.size)
        assertNull(state.error)
    }

    private companion object {
        val ENDING = setOf("terminal.kill", "terminal.rm")
    }
}
