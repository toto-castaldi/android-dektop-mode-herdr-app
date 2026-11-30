package io.github.totocastaldi.herdrdesktop.panel

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.totocastaldi.herdrdesktop.R
import io.github.totocastaldi.herdrdesktop.agents.AgentKey
import io.github.totocastaldi.herdrdesktop.agents.AgentRow
import io.github.totocastaldi.herdrdesktop.agents.AgentRows
import io.github.totocastaldi.herdrdesktop.agents.AgentSidebarContent
import io.github.totocastaldi.herdrdesktop.coreclient.agents.AgentState
import io.github.totocastaldi.herdrdesktop.coreclient.agents.AgentView
import io.github.totocastaldi.herdrdesktop.coreclient.connection.MachineStatus
import io.github.totocastaldi.herdrdesktop.coreclient.machine.Machine
import io.github.totocastaldi.herdrdesktop.coreclient.machine.MachineAuth
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Axis
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Space
import io.github.totocastaldi.herdrdesktop.workspace.LocalConfirmClose
import io.github.totocastaldi.herdrdesktop.workspace.WorkspaceActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The side panel (REQ-WS-004) on fixed machines and spaces, recording what it asks. */
@RunWith(AndroidJUnit4::class)
class PanelTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val calls = mutableListOf<String>()

    private fun text(id: Int, vararg args: Any) = rule.activity.getString(id, *args)

    private fun machine(id: String, name: String) =
        Machine(id, name, "$id.example", user = "u", auth = MachineAuth.Key("k"))

    private val walle = machine("m1", "walle")
    private val crilin = machine("m2", "crilin")
    private val offline = machine("m3", "offline")
    private val connected = MachineStatus.Connected(null, "0.9.0")

    private val groups = listOf(
        MachineGroup(
            walle,
            connected,
            listOf(SpaceItem(Space("sp1"), 0, "herdr"), SpaceItem(Space("sp2", name = "Server"), 1, "Server")),
            canCreate = true
        ),
        MachineGroup(crilin, connected, listOf(SpaceItem(Space("x1", name = "Laptop"), 0, "Laptop")), true),
        MachineGroup(offline, MachineStatus.AuthFailed, emptyList(), canCreate = false)
    )

    private fun actions(machineId: String) = object : WorkspaceActions {
        private fun record(call: String) {
            calls += "$machineId $call"
        }

        override fun createSpace() = record("createSpace")

        override fun renameSpace(spaceId: String, name: String) = record("renameSpace $spaceId $name")

        override fun moveSpace(spaceId: String, toIndex: Int) = record("moveSpace $spaceId $toIndex")

        override fun closeSpace(spaceId: String) = record("closeSpace $spaceId")

        override fun createTab(spaceId: String, folder: String?) = record("createTab")

        override fun renameTab(spaceId: String, tabId: String, name: String) = record("renameTab")

        override fun moveTab(spaceId: String, tabId: String, toIndex: Int) = record("moveTab")

        override fun closeTab(spaceId: String, tabId: String) = record("closeTab")

        override fun keepAsTab(spaceId: String, address: String) = record("keepAsTab")

        override fun splitPane(spaceId: String, tabId: String, paneId: String, axis: Axis, folder: String?) =
            record("splitPane")

        override fun closePane(spaceId: String, tabId: String, paneId: String) = record("closePane")

        override fun resizeSplit(spaceId: String, tabId: String, splitId: String, weights: List<Double>) =
            record("resizeSplit")
    }

    private val layout = mutableStateOf(PanelLayout(widthDp = 280f, split = 0.5f))

    private fun showFrame(): () -> Boolean {
        var open by mutableStateOf(true)
        rule.setContent {
            MaterialTheme {
                PanelFrame(
                    PanelControl(open, { open = it }, layout),
                    onSettings = { calls += "settings" },
                    PanelSlots(
                        spaces = { Text("spaces-slot") },
                        agents = { Text("agents-slot") }
                    ) { Text("content", Modifier.testTag("content")) }
                )
            }
        }
        return { open }
    }

    @Test
    fun theIconClosesThePanelAndTheOtherOneOpensItAgain() {
        val open = showFrame()
        rule.onNodeWithText(text(R.string.workspace_spaces)).assertIsDisplayed()
        rule.onNodeWithText("agents-slot").assertIsDisplayed()
        val withPanel = rule.onNodeWithTag("content").getUnclippedBoundsInRoot().left

        rule.onNodeWithTag(PanelTags.CLOSE).performClick()
        assertEquals(false, open())
        rule.onNodeWithTag(PanelTags.PANEL).assertDoesNotExist()
        rule.onNodeWithText("agents-slot").assertDoesNotExist()
        // The content takes the width the panel left.
        assertTrue(rule.onNodeWithTag("content").getUnclippedBoundsInRoot().left < withPanel - 200.dp)

        rule.onNodeWithTag(PanelTags.OPEN).performClick()
        assertEquals(true, open())
        rule.onNodeWithTag(PanelTags.PANEL).assertIsDisplayed()
    }

    @Test
    fun draggingTheEdgeResizesThePanelWithinItsLimits() {
        showFrame()
        val start = rule.onNodeWithTag(PanelTags.PANEL).getUnclippedBoundsInRoot().width
        rule.onNodeWithTag(PanelTags.EDGE).performTouchInput {
            swipe(center, center + Offset(100f.dpToPx(this), 0f), SWIPE_MILLIS)
        }
        rule.waitForIdle()
        val wider = layout.value.widthDp
        assertTrue("width $wider after dragging right from 280", wider > 330f)
        assertTrue(rule.onNodeWithTag(PanelTags.PANEL).getUnclippedBoundsInRoot().width > start)

        rule.onNodeWithTag(PanelTags.EDGE).performTouchInput {
            swipe(center, center + Offset((-2_000f).dpToPx(this), 0f), SWIPE_MILLIS)
        }
        rule.waitForIdle()
        assertEquals(PanelLayout.MIN_WIDTH_DP, layout.value.widthDp)
    }

    @Test
    fun draggingTheDividerMovesTheSplitBetweenSpacesAndAgents() {
        showFrame()
        val spacesHeight = rule.onNodeWithTag(PanelTags.SPACES).getUnclippedBoundsInRoot().height
        rule.onNodeWithTag(PanelTags.DIVIDER).performTouchInput {
            swipe(center, center + Offset(0f, 120f.dpToPx(this)), SWIPE_MILLIS)
        }
        rule.waitForIdle()
        assertTrue("split ${layout.value.split}", layout.value.split > 0.55f)
        assertTrue(rule.onNodeWithTag(PanelTags.SPACES).getUnclippedBoundsInRoot().height > spacesHeight)

        rule.onNodeWithTag(PanelTags.DIVIDER).performTouchInput {
            swipe(
                center,
                center + Offset(0f, (-5_000f).dpToPx(this)),
                SWIPE_MILLIS
            )
        }
        rule.waitForIdle()
        assertEquals(PanelLayout.MIN_SPLIT, layout.value.split)
    }

    @Test
    fun settingsAtTheBottomOpensTheSettings() {
        showFrame()
        rule.onNodeWithTag(PanelTags.SETTINGS).assertTextEquals(text(R.string.panel_settings))
        rule.onNodeWithText("+ Add machine").assertDoesNotExist()
        rule.onNodeWithTag(PanelTags.SETTINGS).performClick()
        assertEquals(listOf("settings"), calls)
    }

    private fun showSpaces(selected: SpaceSelection? = null, confirm: Boolean = false) {
        rule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalConfirmClose provides confirm) {
                    SpacesSection(
                        groups,
                        selected,
                        SpacesCallbacks(
                            onSelect = { calls += "select ${it.machineId} ${it.spaceId}" },
                            onCreate = { calls += "create $it" },
                            actionsOf = ::actions
                        )
                    )
                }
            }
        }
    }

    @Test
    fun spacesOfEveryMachineAreListedUnderItsNameAndStatus() {
        showSpaces()
        rule.onNodeWithText("walle").assertIsDisplayed()
        rule.onNodeWithText("crilin").assertIsDisplayed()
        rule.onNodeWithText("offline").assertIsDisplayed()
        rule.onNodeWithTag(panelStatusTag("m1")).assertContentDescriptionEquals(text(R.string.status_dot_connected))
        rule.onNodeWithTag(panelStatusTag("m3")).assertContentDescriptionEquals(text(R.string.status_dot_not_connected))
        rule.onNodeWithText(text(R.string.status_auth_failed)).assertDoesNotExist()
        rule.onNodeWithTag(spaceTag("m1", 0)).assertTextEquals("herdr")
        rule.onNodeWithTag(spaceTag("m1", 1)).assertTextEquals("Server")
        rule.onNodeWithTag(spaceTag("m2", 0)).assertTextEquals("Laptop")
        rule.onNodeWithTag(newSpaceTag("m3")).assertIsNotEnabled()
    }

    @Test
    fun theDotFollowsTheConnection() {
        var status: MachineStatus by mutableStateOf(MachineStatus.Connecting)
        rule.setContent {
            MaterialTheme {
                SpacesSection(
                    listOf(MachineGroup(walle, status, emptyList(), canCreate = false)),
                    null,
                    SpacesCallbacks(onSelect = {}, onCreate = {}, actionsOf = ::actions)
                )
            }
        }
        val dot = rule.onNodeWithTag(panelStatusTag("m1"))
        dot.assertContentDescriptionEquals(text(R.string.status_dot_not_connected))
        status = MachineStatus.Connected(null, "0.9.0", availableUpdate = "0.10.0")
        dot.assertContentDescriptionEquals(text(R.string.status_dot_connected))
        status = MachineStatus.Disconnected
        dot.assertContentDescriptionEquals(text(R.string.status_dot_not_connected))
    }

    @Test
    fun selectingASpaceOfAnyMachineAndCreatingOne() {
        showSpaces(SpaceSelection("m1", "sp1"))
        rule.onNodeWithTag(spaceTag("m2", 0)).performClick()
        rule.onNodeWithTag(newSpaceTag("m2")).performClick()
        rule.onNodeWithTag(newSpaceTag("m3")).performClick()
        assertEquals(listOf("select m2 x1", "create m2"), calls)
    }

    @Test
    fun theMenuOfASpaceActsOnItsOwnMachine() {
        showSpaces()
        rule.onNodeWithTag("${spaceTag("m2", 0)}-menu").performClick()
        rule.onNodeWithText(text(R.string.workspace_rename)).performClick()
        rule.onNode(hasSetTextAction()).performTextReplacement("Portatile")
        rule.onNodeWithText(text(R.string.save)).performClick()
        rule.onNodeWithTag("${spaceTag("m1", 1)}-menu").performClick()
        rule.onNodeWithText(text(R.string.workspace_move_up)).performClick()
        rule.onNodeWithTag("${spaceTag("m1", 0)}-menu").performClick()
        rule.onNodeWithText(text(R.string.workspace_close)).performClick()
        // Without the confirmation option (the default) the space closes at once (US-031).
        rule.onNodeWithText(text(R.string.workspace_close_space_title, "herdr")).assertDoesNotExist()
        assertEquals(listOf("m2 renameSpace x1 Portatile", "m1 moveSpace sp2 0", "m1 closeSpace sp1"), calls)
    }

    @Test
    fun withTheConfirmationOptionClosingASpaceAsksFirst() {
        showSpaces(confirm = true)
        rule.onNodeWithTag("${spaceTag("m1", 0)}-menu").performClick()
        rule.onNodeWithText(text(R.string.workspace_close)).performClick()
        rule.onNodeWithText(text(R.string.workspace_close_space_title, "herdr")).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.cancel)).performClick()
        assertEquals(emptyList<String>(), calls)
        rule.onNodeWithTag("${spaceTag("m1", 0)}-menu").performClick()
        rule.onNodeWithText(text(R.string.workspace_close)).performClick()
        rule.onNodeWithText(text(R.string.workspace_close)).performClick()
        assertEquals(listOf("m1 closeSpace sp1"), calls)
    }

    @Test
    fun agentRowsShowHowLongTheirStateHasLasted() {
        val now = System.currentTimeMillis()
        val rows = listOf(
            AgentRow(AgentView("m1", "t1", "claude", AgentState.WORKING, "", null, now - 125_000), "walle", null),
            AgentRow(AgentView("m2", "t2", "codex", AgentState.IDLE, "", null, now - 3 * 3_600_000), "crilin", null),
            AgentRow(AgentView("m2", "t3", "worker", AgentState.BLOCKED, "", null, null), "crilin", null)
        )
        rule.setContent { MaterialTheme { AgentSidebarContent(rows) { calls += "agent ${it.agent.address}" } } }
        rule.onNodeWithTag(
            "agent-m1-t1-time",
            useUnmergedTree = true
        ).assertTextEquals(text(R.string.agent_elapsed_minutes, 2))
        rule.onNodeWithTag(
            "agent-m2-t2-time",
            useUnmergedTree = true
        ).assertTextEquals(text(R.string.agent_elapsed_hours, 3))
        // An unknown time is not shown rather than guessed.
        rule.onNodeWithTag("agent-m2-t3-time", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithTag("agent-m2-t2").performClick()
        assertEquals(listOf("agent t2"), calls)
    }

    /**
     * The panel highlights the space shown together with the agent the keyboard is in (REQ-WS-004), following it
     * as it moves, and none of the agents for a shell; the highlight is not the keyboard focus.
     */
    @Test
    fun theSpaceShownAndTheCurrentAgentAreHighlightedTogether() {
        val rows = listOf(
            AgentRow(AgentView("m1", "t1", "claude", AgentState.WORKING, "", null), "walle", null),
            AgentRow(AgentView("m1", "t2", "codex", AgentState.IDLE, "", null), "walle", null),
            AgentRow(AgentView("m2", "t1", "worker", AgentState.BLOCKED, "", null), "crilin", null)
        )
        var current by mutableStateOf<AgentKey?>(AgentKey("m1", "t1"))
        val callbacks = SpacesCallbacks({}, {}, ::actions)
        rule.setContent {
            MaterialTheme {
                Column {
                    Box(Modifier.weight(1f)) { SpacesSection(groups, SpaceSelection("m1", "sp2"), callbacks) }
                    Box(Modifier.weight(1f)) {
                        AgentSidebarContent(rows, highlighted = AgentRows.highlighted(rows, current)) {}
                    }
                }
            }
        }
        rule.onNodeWithTag(spaceTag("m1", 1)).assertIsSelected()
        rule.onNodeWithTag(spaceTag("m1", 0)).assertIsNotSelected()
        rule.onNodeWithTag("agent-m1-t1").assertIsSelected()
        rule.onNodeWithTag("agent-m1-t2").assertIsNotSelected()
        rule.onNodeWithTag("agent-m2-t1").assertIsNotSelected()

        // Focus on another agent's pane, or that agent in peek.
        current = AgentKey("m1", "t2")
        rule.onNodeWithTag("agent-m1-t1").assertIsNotSelected()
        rule.onNodeWithTag("agent-m1-t2").assertIsSelected()

        // A shell: only the space stays highlighted.
        current = AgentKey("m1", "t9")
        listOf("agent-m1-t1", "agent-m1-t2", "agent-m2-t1").forEach { rule.onNodeWithTag(it).assertIsNotSelected() }
        rule.onNodeWithTag(spaceTag("m1", 1)).assertIsSelected()
    }
}

private const val SWIPE_MILLIS = 400L

private fun Float.dpToPx(scope: androidx.compose.ui.unit.Density) = with(scope) { this@dpToPx.dp.toPx() }
