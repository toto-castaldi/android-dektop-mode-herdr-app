package io.github.totocastaldi.herdrdesktop.workspace

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.totocastaldi.herdrdesktop.R
import io.github.totocastaldi.herdrdesktop.agents.PeekRequest
import io.github.totocastaldi.herdrdesktop.agents.WindowSelect
import io.github.totocastaldi.herdrdesktop.coreclient.agents.AgentRecord
import io.github.totocastaldi.herdrdesktop.coreclient.agents.AgentSnapshot
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Axis
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.PaneNode
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Space
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.TerminalInfo
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Workspace
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceEdits
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceState
import io.github.totocastaldi.herdrdesktop.keyboard.KeyboardLink
import io.github.totocastaldi.herdrdesktop.keyboard.Shortcut
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The spaces and tabs screen on a fixed core state, recording the actions it sends. */
@RunWith(AndroidJUnit4::class)
class WorkspaceContentTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val calls = mutableListOf<String>()

    private val actions = object : WorkspaceActions {
        override fun createSpace() {
            calls += "createSpace"
        }

        override fun renameSpace(spaceId: String, name: String) {
            calls += "renameSpace $spaceId $name"
        }

        override fun moveSpace(spaceId: String, toIndex: Int) {
            calls += "moveSpace $spaceId $toIndex"
        }

        override fun closeSpace(spaceId: String) {
            calls += "closeSpace $spaceId"
        }

        override fun createTab(spaceId: String, folder: String?) {
            calls += "createTab $spaceId $folder"
        }

        override fun renameTab(spaceId: String, tabId: String, name: String) {
            calls += "renameTab $spaceId $tabId $name"
        }

        override fun moveTab(spaceId: String, tabId: String, toIndex: Int) {
            calls += "moveTab $spaceId $tabId $toIndex"
        }

        override fun closeTab(spaceId: String, tabId: String) {
            calls += "closeTab $spaceId $tabId"
        }

        override fun keepAsTab(spaceId: String, address: String) {
            calls += "keepAsTab $spaceId $address"
        }

        override fun splitPane(spaceId: String, tabId: String, paneId: String, axis: Axis, folder: String?) {
            calls += "splitPane $spaceId $tabId $paneId $axis $folder"
        }

        override fun closePane(spaceId: String, tabId: String, paneId: String) {
            calls += "closePane $spaceId $tabId $paneId"
        }

        override fun resizeSplit(spaceId: String, tabId: String, splitId: String, weights: List<Double>) {
            calls += "resizeSplit $spaceId $tabId $splitId $weights"
        }
    }

    private val state = WorkspaceState.Ready(
        Workspace(
            listOf(
                Space(
                    "sp1",
                    tabs = listOf(
                        WorkspaceEdits.singlePaneTab("tb1", "p1", "t1"),
                        WorkspaceEdits.singlePaneTab("tb2", "p2", "t2").copy(name = "logs")
                    )
                ),
                Space("sp2", name = "Server", tabs = listOf(WorkspaceEdits.singlePaneTab("tb3", "p3", "t3")))
            )
        ),
        mapOf(
            "t1" to TerminalInfo("t1", "/home/toto/herdr", true),
            "t2" to TerminalInfo("t2", "/var/log", true),
            "t3" to TerminalInfo("t3", "/srv", true)
        )
    )

    private fun text(id: Int, vararg args: Any) = rule.activity.getString(id, *args)

    private fun show(s: WorkspaceState = state, confirm: Boolean = false) = rule.setContent {
        MaterialTheme {
            CompositionLocalProvider(LocalConfirmClose provides confirm) { WorkspaceContent("walle", s, actions) }
        }
    }

    @Test
    fun tabsShowTheirLabel() {
        show()
        rule.onNodeWithText("1").assertIsDisplayed()
        rule.onNodeWithText("logs").assertIsDisplayed()
        rule.onNodeWithText(text(R.string.workspace_terminal, "t1", "/home/toto/herdr")).assertIsDisplayed()
    }

    @Test
    fun newTabStartsInTheFolderOfTheActiveTerminal() {
        show()
        rule.onNodeWithTag("tab-1").performClick()
        rule.onNodeWithText(text(R.string.workspace_new_tab)).performClick()
        assertEquals(listOf("createTab sp1 /var/log"), calls)
    }

    /** With the confirmation option disabled (the default) closing ends at once, without a dialog (US-031). */
    @Test
    fun withoutConfirmationClosingATabEndsItAtOnce() {
        show()
        rule.onNodeWithTag("tab-1-menu").performClick()
        rule.onNodeWithText(text(R.string.workspace_close)).performClick()
        rule.onNodeWithText(text(R.string.workspace_close_tab_title, "logs")).assertDoesNotExist()
        assertEquals(listOf("closeTab sp1 tb2"), calls)
    }

    @Test
    fun closingATabAsksFirstThenEndsIt() {
        show(confirm = true)
        rule.onNodeWithTag("tab-1-menu").performClick()
        rule.onNodeWithText(text(R.string.workspace_close)).performClick()
        rule.onNodeWithText(text(R.string.workspace_close_tab_title, "logs")).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.cancel)).performClick()
        assertEquals(emptyList<String>(), calls)

        rule.onNodeWithTag("tab-1-menu").performClick()
        rule.onNodeWithText(text(R.string.workspace_close)).performClick()
        rule.onNodeWithText(text(R.string.workspace_close)).performClick()
        assertEquals(listOf("closeTab sp1 tb2"), calls)
    }

    /** Shortcuts act on the selected space, tab and focused pane, like the buttons do (REQ-DM-002). */
    @Test
    fun shortcutsActOnTheSelection() {
        val keys = MutableSharedFlow<Shortcut>(extraBufferCapacity = 8)
        rule.setContent {
            MaterialTheme {
                val window = WindowOptions(keyboard = KeyboardLink(keys))
                WorkspaceContent("walle", state, actions, links = WorkspaceLinks(window = window))
            }
        }
        fun press(shortcut: Shortcut) {
            rule.waitForIdle()
            rule.runOnIdle { keys.tryEmit(shortcut) }
            rule.waitForIdle()
        }

        press(Shortcut.NEW_SPACE)
        press(Shortcut.SPLIT_RIGHT)
        press(Shortcut.SPLIT_DOWN)
        press(Shortcut.NEXT_TAB)
        rule.onNodeWithText(text(R.string.workspace_terminal, "t2", "/var/log")).assertIsDisplayed()
        press(Shortcut.NEW_TAB)
        press(Shortcut.PREVIOUS_TAB)
        press(Shortcut.PREVIOUS_TAB)
        rule.onNodeWithText(text(R.string.workspace_terminal, "t2", "/var/log")).assertIsDisplayed()
        press(Shortcut.NEXT_SPACE)
        rule.onNodeWithText(text(R.string.workspace_terminal, "t3", "/srv")).assertIsDisplayed()
        assertEquals(
            listOf(
                "createSpace",
                "splitPane sp1 tb1 p1 ROW /home/toto/herdr",
                "splitPane sp1 tb1 p1 COLUMN /home/toto/herdr",
                "createTab sp1 /var/log"
            ),
            calls
        )
    }

    /** Unnamed tabs show the terminal of their active pane and the state of its agent (REQ-WS-001, US-016). */
    @Test
    fun unnamedTabsShowTheTerminalOfTheirActivePaneAndTheAgentState() {
        val inSpace = mapOf(AgentRecord.APP_SPACE_LABEL to "sp1")
        val shell = AgentRecord("t1", title = "toto@walle: ~/herdr", labels = inSpace)
        val agent = AgentRecord("t4", reported = true, status = "working", app = "claude", turn = 1, labels = inSpace)
        val split = WorkspaceEdits.singlePaneTab("tb1", "p1", "t1").let { tab ->
            val root = tab.root as PaneNode.Split
            tab.copy(root = root.copy(children = root.children + PaneNode.Leaf("p4", "t4")))
        }
        val space = state.workspace.spaces[0].let { it.copy(tabs = listOf(split) + it.tabs.drop(1)) }
        val withAgent = state.copy(workspace = Workspace(listOf(space) + state.workspace.spaces.drop(1)))
        var terminals by mutableStateOf(AgentSnapshot(1, mapOf("t1" to shell, "t4" to agent), setOf("sp1")))
        val keys = MutableSharedFlow<Shortcut>(extraBufferCapacity = 8)
        rule.setContent {
            MaterialTheme {
                val links = WorkspaceLinks(window = WindowOptions(keyboard = KeyboardLink(keys)), terminals = terminals)
                WorkspaceContent("walle", withAgent, actions, links = links)
            }
        }
        fun press(shortcut: Shortcut) {
            rule.waitForIdle()
            rule.runOnIdle { keys.tryEmit(shortcut) }
            rule.waitForIdle()
        }

        rule.onNodeWithTag("tab-0").assertTextEquals("toto@walle: ~/herdr")
        rule.onNodeWithTag("tab-0-state").assertDoesNotExist()
        rule.onNodeWithTag("tab-1").assertTextEquals("logs")

        press(Shortcut.NEXT_PANE)
        rule.onNodeWithTag("tab-0").assertTextEquals("claude")
        rule.onNodeWithTag("tab-0-state", useUnmergedTree = true)
            .assertContentDescriptionEquals(text(R.string.agent_working))

        terminals = terminals.copy(records = terminals.records + ("t4" to agent.copy(status = "blocked")))
        rule.onNodeWithTag("tab-0-state", useUnmergedTree = true)
            .assertContentDescriptionEquals(text(R.string.agent_blocked))

        press(Shortcut.PREVIOUS_PANE)
        terminals = terminals.copy(records = terminals.records + ("t1" to shell.copy(title = "vim README.md")))
        rule.onNodeWithTag("tab-0").assertTextEquals("vim README.md")
        rule.onNodeWithTag("tab-0-state").assertDoesNotExist()
        assertEquals(emptyList<String>(), calls)
    }

    /**
     * A long name ends with an ellipsis instead of widening the tab (US-016). The width is compared in pixels: the
     * layout rounds the 220 dp limit to whole pixels, so in dp it can be a fraction more (BUG-007).
     */
    @Test
    fun longTabNamesAreTruncated() {
        val long = "agente-con-un-nome-molto-lungo-".repeat(8)
        val agent = AgentRecord(
            "t1",
            name = long,
            reported = true,
            status = "working",
            app = "claude",
            turn = 1,
            labels = mapOf(AgentRecord.APP_SPACE_LABEL to "sp1")
        )
        val terminals = AgentSnapshot(1, mapOf("t1" to agent), setOf("sp1"))
        rule.setContent {
            MaterialTheme {
                WorkspaceContent("walle", state, actions, WorkspaceLinks(terminals = terminals))
            }
        }
        rule.onNodeWithTag("tab-0-state", useUnmergedTree = true)
            .assertContentDescriptionEquals(text(R.string.agent_working))
        val bounds = rule.onNodeWithTag("tab-0").getUnclippedBoundsInRoot()
        with(rule.density) {
            val width = (bounds.right - bounds.left).roundToPx()
            assertTrue("tab-0 is $width px wide, over ${220.dp.roundToPx()} px", width <= 220.dp.roundToPx())
        }
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(long, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertTrue(layouts.single().isLineEllipsized(0))
        rule.onNodeWithTag("tab-1").assertIsDisplayed()
    }

    /** Closing from the keyboard asks first, as the buttons do, when the confirmation option is enabled. */
    @Test
    fun closeShortcutsAskFirst() {
        val keys = showWithKeys(confirm = true)
        rule.runOnIdle { keys.tryEmit(Shortcut.CLOSE_PANE) }
        rule.onNodeWithText(text(R.string.pane_close_title, "t1")).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.cancel)).performClick()
        assertEquals(emptyList<String>(), calls)
        rule.runOnIdle { keys.tryEmit(Shortcut.CLOSE_PANE) }
        rule.onNodeWithText(text(R.string.workspace_close)).performClick()
        rule.runOnIdle { keys.tryEmit(Shortcut.CLOSE_TAB) }
        rule.onNodeWithText(text(R.string.workspace_close_tab_title, "1")).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.workspace_close)).performClick()
        rule.runOnIdle { keys.tryEmit(Shortcut.CLOSE_SPACE) }
        rule.onNodeWithText(text(R.string.workspace_close_space_title, "herdr")).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.workspace_close)).performClick()
        assertEquals(listOf("closePane sp1 tb1 p1", "closeTab sp1 tb1", "closeSpace sp1"), calls)
    }

    /** With the confirmation option disabled the close shortcuts and the pane's ✕ close at once (US-031). */
    @Test
    fun withoutConfirmationCloseShortcutsAndButtonsCloseAtOnce() {
        val keys = showWithKeys(confirm = false)
        rule.runOnIdle { keys.tryEmit(Shortcut.CLOSE_PANE) }
        rule.waitForIdle()
        rule.runOnIdle { keys.tryEmit(Shortcut.CLOSE_TAB) }
        rule.waitForIdle()
        rule.runOnIdle { keys.tryEmit(Shortcut.CLOSE_SPACE) }
        rule.waitForIdle()
        rule.onNodeWithTag("close-p1").performClick()
        rule.waitForIdle()
        rule.onNodeWithText(text(R.string.cancel)).assertDoesNotExist()
        assertEquals(
            listOf("closePane sp1 tb1 p1", "closeTab sp1 tb1", "closeSpace sp1", "closePane sp1 tb1 p1"),
            calls
        )
    }

    private fun showWithKeys(confirm: Boolean): MutableSharedFlow<Shortcut> {
        val keys = MutableSharedFlow<Shortcut>(extraBufferCapacity = 8)
        rule.setContent {
            MaterialTheme {
                val window = WindowOptions(keyboard = KeyboardLink(keys))
                CompositionLocalProvider(LocalConfirmClose provides confirm) {
                    WorkspaceContent("walle", state, actions, links = WorkspaceLinks(window = window))
                }
            }
        }
        rule.waitForIdle()
        return keys
    }

    @Test
    fun renameAndMoveTab() {
        show()
        rule.onNodeWithTag("tab-0-menu").performClick()
        rule.onNodeWithText(text(R.string.workspace_move_right)).performClick()
        rule.onNodeWithTag("tab-0-menu").performClick()
        rule.onNodeWithText(text(R.string.workspace_rename)).performClick()
        rule.onNode(hasSetTextAction()).performTextReplacement("build")
        rule.onNodeWithText(text(R.string.save)).performClick()
        assertEquals(listOf("moveTab sp1 tb1 1", "renameTab sp1 tb1 build"), calls)
    }

    @Test
    fun peekOpensOverTheCurrentTabAndClosingLeavesItAsItWas() {
        var peek by mutableStateOf<PeekRequest?>(null)
        rule.setContent {
            MaterialTheme {
                val links = WorkspaceLinks(AgentLink(peek = AgentPeek(peek) { peek = null }))
                WorkspaceContent("walle", state, actions, links)
            }
        }
        rule.onNodeWithTag("tab-1").performClick()
        // The peek covers the tab, which stays under it.
        peek = PeekRequest("m1", "t9", "worker")
        rule.onNodeWithTag("peek").assertIsDisplayed()
        rule.onNodeWithText(text(R.string.peek_title, "worker", "t9")).assertIsDisplayed()

        rule.onNodeWithTag("peek-close").performClick()
        rule.onNodeWithTag("peek").assertDoesNotExist()
        rule.onNodeWithText(text(R.string.workspace_terminal, "t2", "/var/log")).assertIsDisplayed()
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun keepAsTabAddsTheAgentToTheCurrentSpaceAndThePeekClosesOnceAPaneShowsIt() {
        var current by mutableStateOf(state)
        var peek by mutableStateOf<PeekRequest?>(PeekRequest("m1", "t9", "worker"))
        rule.setContent {
            MaterialTheme {
                val select = WindowSelect("m1", "sp2", null)
                val links = WorkspaceLinks(AgentLink(peek = AgentPeek(peek) { peek = null }, select = select))
                WorkspaceContent("walle", current, actions, links)
            }
        }
        rule.onNodeWithTag("peek-keep").performClick()
        assertEquals(listOf("keepAsTab sp2 t9"), calls)

        // The core's answer: the new tab of the space shows the agent.
        val kept = WorkspaceEdits.addTab(current.workspace, "sp2", WorkspaceEdits.singlePaneTab("tb9", "p9", "t9"))
        current =
            current.copy(workspace = kept, terminals = current.terminals + ("t9" to TerminalInfo("t9", "/srv", true)))
        rule.waitForIdle()
        assertEquals(null, peek)
        rule.onNodeWithTag("peek").assertDoesNotExist()
        rule.onNodeWithText(text(R.string.workspace_terminal, "t9", "/srv")).assertIsDisplayed()
    }

    /** The pointer shown by the window, as Compose sets it on its view. */
    private fun shownIcon(): android.view.PointerIcon? {
        fun find(view: View): android.view.PointerIcon? = view.pointerIcon
            ?: (view as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it)) } }
        var icon: android.view.PointerIcon? = null
        rule.runOnIdle { icon = find(rule.activity.window.decorView) }
        return icon
    }

    private fun systemIcon(type: Int) = android.view.PointerIcon.getSystemIcon(rule.activity, type)

    /**
     * Over a pane divider the pointer is the double arrow in the direction the divider moves, also on a nested
     * divider, and it stays for the whole drag even outside the divider (REQ-DM-003, US-030).
     */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun paneDividersShowTheDoubleArrow() {
        val nested = PaneNode.Split(
            "sv",
            Axis.COLUMN,
            listOf(PaneNode.Leaf("p4", "t4", weight = 0.5), PaneNode.Leaf("p5", "t5", weight = 0.5)),
            weight = 0.5
        )
        val tab = WorkspaceEdits.singlePaneTab("tb1", "p1", "t1").let { t ->
            val root = t.root as PaneNode.Split
            t.copy(root = root.copy(children = listOf((root.children[0] as PaneNode.Leaf).copy(weight = 0.5), nested)))
        }
        val space = state.workspace.spaces[0].let { it.copy(tabs = listOf(tab) + it.tabs.drop(1)) }
        val terminals = state.terminals + ("t4" to TerminalInfo("t4", "/tmp", true)) +
            ("t5" to TerminalInfo("t5", "/tmp", true))
        show(state.copy(workspace = Workspace(listOf(space) + state.workspace.spaces.drop(1)), terminals = terminals))
        val horizontal = systemIcon(android.view.PointerIcon.TYPE_HORIZONTAL_DOUBLE_ARROW)
        val vertical = systemIcon(android.view.PointerIcon.TYPE_VERTICAL_DOUBLE_ARROW)
        val side = rule.onNodeWithTag("divider-tb1-0")
        val below = rule.onNodeWithTag("divider-sv-0")

        side.performMouseInput { moveTo(center) }
        assertEquals(horizontal, shownIcon())
        below.performMouseInput { moveTo(center) }
        assertEquals(vertical, shownIcon())
        side.performMouseInput { moveTo(center + Offset(-200f, 0f)) }
        val before = shownIcon()
        assertNotEquals(horizontal, before)

        // During the drag the arrow stays over the panes; when it ends the pointer is the one of the pane again.
        side.performMouseInput {
            moveTo(center)
            press()
            moveBy(Offset(-20f, 0f))
            moveBy(Offset(-180f, 0f))
        }
        assertEquals(horizontal, shownIcon())
        side.performMouseInput {
            release()
            moveBy(Offset(-10f, 0f))
        }
        assertEquals(before, shownIcon())
        assertEquals(1, calls.count { it.startsWith("resizeSplit sp1 tb1 tb1 ") })
    }

    @Test
    fun disconnectedMachineShowsNoSpaces() {
        show(WorkspaceState.Unavailable)
        rule.onNodeWithText(text(R.string.workspace_unavailable)).assertIsDisplayed()
        rule.onNodeWithTag("tab-0").assertDoesNotExist()
    }
}
