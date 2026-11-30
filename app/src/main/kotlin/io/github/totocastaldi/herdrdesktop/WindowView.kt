package io.github.totocastaldi.herdrdesktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.totocastaldi.herdrdesktop.agents.AgentKey
import io.github.totocastaldi.herdrdesktop.agents.PaneFocus
import io.github.totocastaldi.herdrdesktop.agents.PeekRequest
import io.github.totocastaldi.herdrdesktop.agents.WindowSelect
import io.github.totocastaldi.herdrdesktop.panel.SpaceSelection

/**
 * What one window shows next to its side panel (REQ-WS-004): the machine open in it ([openMachine], null for
 * none, then the message that no space is open takes its place, REQ-WS-001), the machine of the last space it
 * showed ([lastMachine]), whether the settings window is open over it
 * ([showSettings], the panel's Settings command) and the requests of the panel and of the agents' commands for
 * the open machine's screen.
 */
class WindowView(machine: MutableState<String?>, settings: MutableState<Boolean>, last: MutableState<String?>) {
    var openMachine by machine
    var showSettings by settings
    var lastMachine by last
        private set

    /** The space the open machine's screen shows, as it reports it. */
    var shownSpace by mutableStateOf<String?>(null)
        private set

    /** Whether the window shows a space: otherwise Ctrl+Shift+N chooses the machine itself (REQ-WS-001). */
    val showsSpace: Boolean
        get() = openMachine != null && shownSpace != null
    var focus by mutableStateOf<PaneFocus?>(null)
    var peek by mutableStateOf<PeekRequest?>(null)
    var select by mutableStateOf<WindowSelect?>(null)

    /** The agent the keyboard is in on the open machine's screen, as it reports it; the agent shortcuts start there. */
    var current by mutableStateOf<AgentKey?>(null)

    /** The agent to start from: none while the settings window is open. */
    val currentAgent: AgentKey?
        get() = current.takeIf { !showSettings && it?.machineId == openMachine }

    /** The space highlighted in the panel: the one shown, while a machine's screen is shown. */
    val selected: SpaceSelection?
        get() {
            val open = openMachine
            return if (open != null) shownSpace?.let { SpaceSelection(open, it) } else null
        }

    /** The open machine's screen shows space [spaceId] (none when null). */
    fun reportSpace(spaceId: String?) {
        shownSpace = spaceId
        if (spaceId != null) lastMachine = openMachine
    }

    /** Brings an agent's pane to the front, on its machine. */
    fun focus(request: PaneFocus) {
        show(request.machineId)
        peek = null
        focus = request
    }

    /** Shows an agent without a pane in peek, on its machine. */
    fun peek(request: PeekRequest) {
        show(request.machineId)
        peek = request
    }

    /** Shows a space of any machine, selected in the panel. */
    fun selectSpace(selection: SpaceSelection) {
        show(selection.machineId)
        peek = null
        select = WindowSelect(selection.machineId, selection.spaceId, null)
    }

    /** Shows machine [machineId] in place of whatever the window showed, closing the settings window. */
    fun show(machineId: String) {
        openMachine = machineId
        showSettings = false
    }
}

/** The window's view; machine, settings window and last machine shown survive the window's saved state. */
@Composable
fun rememberWindowView(): WindowView {
    val machine = rememberSaveable { mutableStateOf<String?>(null) }
    val settings = rememberSaveable { mutableStateOf(false) }
    val last = rememberSaveable { mutableStateOf<String?>(null) }
    return remember { WindowView(machine, settings, last) }
}

/**
 * When the open machine leaves the list (the local one after "Use this device" is disabled, REQ-CONN-002),
 * the window shows a connected machine, or no machine (the message that no space is open) if none is connected.
 */
@Composable
fun LeaveHiddenMachine(container: AppContainer, view: WindowView) {
    val machines by container.machines.machines.collectAsState()
    val open = view.openMachine
    LaunchedEffect(machines, open) {
        if (open != null && machines.none { it.id == open }) {
            val sessions = container.connections.sessions.value
            view.openMachine = machines.firstOrNull { it.id in sessions }?.id
        }
    }
}
