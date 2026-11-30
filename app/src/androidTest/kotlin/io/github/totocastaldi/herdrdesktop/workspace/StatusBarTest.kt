package io.github.totocastaldi.herdrdesktop.workspace

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.totocastaldi.herdrdesktop.R
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Axis
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Space
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.TerminalInfo
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Workspace
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceEdits
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The status bar (REQ-WS-005) on a fixed core state, with a branch reader that records what it is asked. */
@RunWith(AndroidJUnit4::class)
class StatusBarTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val asked = mutableListOf<Pair<String, String>>()
    private val branches = mapOf("/home/u/herdr" to "main", "/home/u/app" to "feature/bar")
    private val reader = BranchReader { address, cwd ->
        asked += address to cwd
        branches[cwd]
    }

    private val actions = object : WorkspaceActions {
        override fun createSpace() = Unit
        override fun renameSpace(spaceId: String, name: String) = Unit
        override fun moveSpace(spaceId: String, toIndex: Int) = Unit
        override fun closeSpace(spaceId: String) = Unit
        override fun createTab(spaceId: String, folder: String?) = Unit
        override fun renameTab(spaceId: String, tabId: String, name: String) = Unit
        override fun moveTab(spaceId: String, tabId: String, toIndex: Int) = Unit
        override fun closeTab(spaceId: String, tabId: String) = Unit
        override fun keepAsTab(spaceId: String, address: String) = Unit
        override fun splitPane(spaceId: String, tabId: String, paneId: String, axis: Axis, folder: String?) = Unit
        override fun closePane(spaceId: String, tabId: String, paneId: String) = Unit
        override fun resizeSplit(spaceId: String, tabId: String, splitId: String, weights: List<Double>) = Unit
    }

    private fun state(cwd1: String = "/home/u/herdr") = WorkspaceState.Ready(
        Workspace(
            listOf(
                Space(
                    "sp1",
                    tabs = listOf(
                        WorkspaceEdits.singlePaneTab("tb1", "p1", "t1"),
                        WorkspaceEdits.singlePaneTab("tb2", "p2", "devbox/t2")
                    )
                )
            )
        ),
        mapOf(
            "t1" to TerminalInfo("t1", cwd1, true),
            "devbox/t2" to TerminalInfo("devbox/t2", "/tmp", true)
        )
    )

    private fun text(id: Int, vararg args: Any) = rule.activity.getString(id, *args)

    private fun agents(n: Int) = rule.activity.resources.getQuantityString(R.plurals.status_agents, n, n)

    @Test
    fun showsMachineBranchAndAgentsBelowTheTerminal() {
        rule.setContent {
            MaterialTheme {
                WorkspaceContent("walle", state(), actions, WorkspaceLinks(status = StatusLink(3, reader)))
            }
        }
        rule.onNodeWithTag(StatusBarTags.MACHINE).assertTextEquals(text(R.string.status_machine, "walle"))
        rule.waitUntil { asked.isNotEmpty() }
        rule.onNodeWithTag(StatusBarTags.BRANCH).assertTextEquals(text(R.string.status_branch, "main"))
        rule.onNodeWithTag(StatusBarTags.AGENTS).assertTextEquals(agents(3))
        assertEquals(listOf("t1" to "/home/u/herdr"), asked)
        val bar = rule.onNodeWithTag(StatusBarTags.BAR).getUnclippedBoundsInRoot()
        val pane = rule.onNodeWithTag("pane-p1").getUnclippedBoundsInRoot()
        assertTrue(bar.top >= pane.bottom)
        // From the left: server icon and machine, branch icon and branch, dot and agents.
        val order = listOf(
            StatusBarTags.MACHINE_ICON,
            StatusBarTags.MACHINE,
            StatusBarTags.BRANCH_ICON,
            StatusBarTags.BRANCH,
            StatusBarTags.AGENTS_ICON,
            StatusBarTags.AGENTS
        ).map { rule.onNodeWithTag(it).getUnclippedBoundsInRoot() }
        order.zipWithNext().forEach { (a, b) -> assertTrue(a.right <= b.left) }
        assertTrue(order.first().left - bar.left <= 16.dp)
        // Icons as tall as the text line at most, inside the bar.
        order.filterIndexed { i, _ -> i % 2 == 0 }.forEach {
            assertTrue(it.top >= bar.top && it.bottom <= bar.bottom)
        }
        rule.onNodeWithContentDescription(text(R.string.status_machine_icon)).assertIsDisplayed()
        rule.onNodeWithContentDescription(text(R.string.status_branch_icon)).assertIsDisplayed()
        rule.onNodeWithContentDescription(text(R.string.status_agents_icon)).assertIsDisplayed()
    }

    @Test
    fun withoutABranchItsIconLeavesNoGap() {
        rule.setContent {
            MaterialTheme {
                WorkspaceContent("walle", state(cwd1 = "/tmp"), actions, WorkspaceLinks(status = StatusLink(1, reader)))
            }
        }
        rule.waitUntil { asked.isNotEmpty() }
        rule.waitForIdle()
        rule.onNodeWithTag(StatusBarTags.BRANCH).assertDoesNotExist()
        rule.onNodeWithTag(StatusBarTags.BRANCH_ICON).assertDoesNotExist()
        rule.onNodeWithTag(StatusBarTags.MACHINE_ICON).assertIsDisplayed()
        val machine = rule.onNodeWithTag(StatusBarTags.MACHINE).getUnclippedBoundsInRoot()
        val dot = rule.onNodeWithTag(StatusBarTags.AGENTS_ICON).getUnclippedBoundsInRoot()
        // Only the gap between two groups separates the machine from the agents' dot.
        assertTrue(dot.left - machine.right <= 20.dp)
    }

    @Test
    fun theBranchFollowsTheForegroundPaneAndItsFolder() {
        var shown by mutableStateOf(state())
        rule.setContent {
            MaterialTheme {
                WorkspaceContent("walle", shown, actions, WorkspaceLinks(status = StatusLink(1, reader)))
            }
        }
        rule.waitUntil { asked.isNotEmpty() }
        rule.onNodeWithTag(StatusBarTags.BRANCH).assertTextEquals(text(R.string.status_branch, "main"))

        // Outside a repository: no branch and no error.
        rule.onNodeWithTag("tab-1").performClick()
        rule.waitUntil { asked.size == 2 }
        rule.onNodeWithTag(StatusBarTags.BRANCH).assertDoesNotExist()
        rule.onNodeWithTag(StatusBarTags.BRANCH_ICON).assertDoesNotExist()
        assertEquals("devbox/t2" to "/tmp", asked.last())

        rule.onNodeWithTag("tab-0").performClick()
        shown = state(cwd1 = "/home/u/app")
        rule.waitUntil { asked.lastOrNull() == ("t1" to "/home/u/app") }
        rule.waitForIdle()
        rule.onNodeWithTag(StatusBarTags.BRANCH).assertTextEquals(text(R.string.status_branch, "feature/bar"))
        rule.onNodeWithTag(StatusBarTags.AGENTS).assertTextEquals(agents(1))
    }

    @Test
    fun withoutAnOpenSpaceTheMessageAndTheBarWithTheLastMachineAndNoBranch() {
        rule.setContent {
            MaterialTheme {
                val empty = WorkspaceState.Ready(Workspace(emptyList()), emptyMap())
                val links =
                    WorkspaceLinks(
                        window = WindowOptions(noSpaceMachine = "jarvis"),
                        status = StatusLink(2, reader) {}
                    )
                WorkspaceContent("walle", empty, actions, links)
            }
        }
        rule.onNodeWithTag(NO_SPACE_MESSAGE_TAG).assertTextEquals(text(R.string.no_space_open))
        rule.onNodeWithTag(StatusBarTags.MACHINE).assertTextEquals(text(R.string.status_machine, "jarvis"))
        rule.onNodeWithTag(StatusBarTags.AGENTS).assertTextEquals(agents(2))
        rule.onNodeWithTag(StatusBarTags.BRANCH).assertDoesNotExist()
        rule.onNodeWithTag(StatusBarTags.BRANCH_ICON).assertDoesNotExist()
        rule.onNodeWithTag(StatusBarTags.MACHINE_ICON).assertIsDisplayed()
        rule.onNodeWithTag(StatusBarTags.SHORTCUTS).assertIsDisplayed()
        // The message takes the whole main part: no bar with the machine's name above it.
        rule.onNodeWithText("walle").assertDoesNotExist()
        assertTrue(asked.isEmpty())
    }

    @Test
    fun withoutAReaderTheBarStillShowsMachineAndAgents() {
        rule.setContent {
            MaterialTheme { WorkspaceContent("walle", state(), actions, WorkspaceLinks(status = StatusLink(0))) }
        }
        rule.onNodeWithTag(StatusBarTags.MACHINE).assertIsDisplayed()
        rule.onNodeWithTag(StatusBarTags.AGENTS).assertTextEquals(agents(0))
        rule.onNodeWithTag(StatusBarTags.BRANCH).assertDoesNotExist()
        rule.onNodeWithTag(StatusBarTags.SHORTCUTS).assertDoesNotExist()
    }

    @Test
    fun atTheTopOnlyTheTabsAndShortcutsAtTheRightOfTheBar() {
        var opened = 0
        rule.setContent {
            MaterialTheme {
                val links = WorkspaceLinks(status = StatusLink(3, reader) { opened++ })
                WorkspaceContent("walle", state(), actions, links)
            }
        }
        rule.waitUntil { asked.isNotEmpty() }
        // The machine is named once, in the status bar: no row with its name above the tabs (US-033).
        rule.onAllNodesWithText("walle").assertCountEquals(1)
        rule.onNodeWithTag(StatusBarTags.MACHINE).assertTextEquals("walle")
        val tab = rule.onNodeWithTag("tab-0").getUnclippedBoundsInRoot()
        assertTrue(tab.top <= 16.dp)
        val bar = rule.onNodeWithTag(StatusBarTags.BAR).getUnclippedBoundsInRoot()
        val agents = rule.onNodeWithTag(StatusBarTags.AGENTS).getUnclippedBoundsInRoot()
        val button = rule.onNodeWithTag(StatusBarTags.SHORTCUTS).getUnclippedBoundsInRoot()
        rule.onNodeWithTag(StatusBarTags.SHORTCUTS).assertTextEquals(text(R.string.shortcut_help_button))
        assertTrue(button.left > agents.right)
        assertTrue(bar.right - button.right <= 16.dp)
        assertTrue(button.top >= bar.top && button.bottom <= bar.bottom)
        rule.onNodeWithTag(StatusBarTags.SHORTCUTS).performClick()
        rule.waitForIdle()
        assertEquals(1, opened)
    }

    @Test
    fun withoutTabsReadyTheMessageHasTheBarWithTheMachine() {
        var shown by mutableStateOf<WorkspaceState>(WorkspaceState.Loading)
        rule.setContent {
            MaterialTheme {
                WorkspaceContent("walle", shown, actions, WorkspaceLinks(status = StatusLink(2, reader) {}))
            }
        }
        val messages = listOf(
            WorkspaceState.Loading to text(R.string.workspace_loading),
            WorkspaceState.Unavailable to text(R.string.workspace_unavailable)
        )
        messages.forEach { (state, message) ->
            shown = state
            rule.waitForIdle()
            rule.onNodeWithText(message).assertIsDisplayed()
            rule.onNodeWithTag(StatusBarTags.MACHINE).assertTextEquals("walle")
            rule.onNodeWithTag(StatusBarTags.AGENTS).assertTextEquals(agents(2))
            rule.onNodeWithTag(StatusBarTags.SHORTCUTS).assertIsDisplayed()
            rule.onNodeWithTag(StatusBarTags.BRANCH).assertDoesNotExist()
        }
        assertTrue(asked.isEmpty())
    }
}
