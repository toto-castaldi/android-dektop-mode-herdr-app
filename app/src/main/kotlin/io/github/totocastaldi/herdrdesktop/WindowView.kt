package io.github.totocastaldi.herdrdesktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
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
 * none), the machines' configuration in its place ([showMachines], + Add machine) and the requests of the
 * panel and of the agents' commands for the open machine's screen.
 */
class WindowView(machine: MutableState<String?>, machines: MutableState<Boolean>) {
    var openMachine by machine
    var showMachines by machines

    /** The space the open machine's screen shows, as it reports it. */
    var shownSpace by mutableStateOf<String?>(null)
    var focus by mutableStateOf<PaneFocus?>(null)
    var peek by mutableStateOf<PeekRequest?>(null)
    var select by mutableStateOf<WindowSelect?>(null)

    /** The agent the keyboard is in on the open machine's screen, as it reports it; the agent shortcuts start there. */
    var current by mutableStateOf<AgentKey?>(null)

    /** The agent to start from: none while the machines' configuration is shown. */
    val currentAgent: AgentKey?
        get() = current.takeIf { !showMachines && it?.machineId == openMachine }

    /** The space highlighted in the panel: the one shown, while a machine's screen is shown. */
    val selected: SpaceSelection?
        get() {
            val open = openMachine
            return if (open != null && !showMachines) shownSpace?.let { SpaceSelection(open, it) } else null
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

    /** Shows machine [machineId] in place of whatever the window showed. */
    fun show(machineId: String) {
        openMachine = machineId
        showMachines = false
    }
}

/** The window's view; machine and configuration survive the window's saved state. */
@Composable
fun rememberWindowView(machineId: String?): WindowView {
    val machine = rememberSaveable { mutableStateOf(machineId) }
    val machines = rememberSaveable { mutableStateOf(false) }
    return remember { WindowView(machine, machines) }
}
