package io.github.totocastaldi.herdrdesktop.agents

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.totocastaldi.herdrdesktop.AppContainer
import io.github.totocastaldi.herdrdesktop.R
import io.github.totocastaldi.herdrdesktop.coreclient.agents.AgentState
import io.github.totocastaldi.herdrdesktop.coreclient.agents.AgentView
import io.github.totocastaldi.herdrdesktop.coreclient.machine.Machine
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.PaneLocation
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceState
import io.github.totocastaldi.herdrdesktop.keyboard.stepFrom
import kotlinx.coroutines.delay

/** Request to bring a pane to the front; a new instance every time, so selecting the same agent again works. */
class PaneFocus(val machineId: String, val location: PaneLocation)

/**
 * Request to show [address] of [machineId] in peek over the current tab (REQ-AGT-002); a new instance every
 * time, so selecting the same agent again opens it again.
 */
class PeekRequest(val machineId: String, val address: String, val name: String)

/** One row of the sidebar: the agent, its machine's name and its pane, if it has one. */
class AgentRow(val agent: AgentView, val machineName: String, val pane: PaneLocation?)

/** An agent as the window knows it: its machine and the address of its terminal. */
data class AgentKey(val machineId: String, val address: String)

/** The rows of the sidebar and the agent the keyboard moves to (REQ-AGT-001). */
object AgentRows {
    /** The agents of every machine in the order of the configured [machines], with the pane of each. */
    fun of(
        machines: List<Machine>,
        agents: Map<String, List<AgentView>>,
        states: Map<String, WorkspaceState>
    ): List<AgentRow> = machines.flatMap { machine ->
        val workspace = (states[machine.id] as? WorkspaceState.Ready)?.workspace
        agents[machine.id].orEmpty().map { AgentRow(it, machine.name, workspace?.paneOf(it.address)) }
    }

    /**
     * The row [step] places after the [current] agent, wrapping around; when [current] is not listed, the first
     * row going forward and the last one going back; null without rows.
     */
    fun step(rows: List<AgentRow>, current: AgentKey?, step: Int): AgentRow? {
        val keys = rows.map { AgentKey(it.agent.machineId, it.agent.address) }
        val target = stepFrom(keys, current, step) ?: return null
        return rows[keys.indexOf(target)]
    }

    /**
     * The agent the panel highlights (REQ-WS-004): [current], the terminal the keyboard is in on the window's
     * screen (the one in peek, otherwise the focused pane's), when it is a listed agent; null otherwise, as for a
     * shell.
     */
    fun highlighted(rows: List<AgentRow>, current: AgentKey?): AgentKey? =
        current?.takeIf { key -> rows.any { it.agent.machineId == key.machineId && it.agent.address == key.address } }
}

/** The sidebar's rows, kept up to date with the agents and the workspaces of every machine. */
@Composable
fun rememberAgentRows(container: AppContainer): List<AgentRow> {
    val agents by container.agents.agents.collectAsState()
    val machines by container.machines.machines.collectAsState()
    val states = machines.associate { m ->
        m.id to key(m.id) { container.workspaces.state(m.id).collectAsState().value }
    }
    return AgentRows.of(machines, agents, states)
}

/** Selects [row] as a click on it does: its pane to the front, or the agent in peek when it has no pane. */
fun selectAgent(row: AgentRow, onOpen: (PaneFocus) -> Unit, onPeek: (PeekRequest) -> Unit) {
    val agent = row.agent
    val pane = row.pane
    if (pane != null) {
        onOpen(PaneFocus(agent.machineId, pane))
    } else {
        onPeek(PeekRequest(agent.machineId, agent.address, agent.name))
    }
}

/**
 * Agents of every connected machine with their state (REQ-AGT-001); selecting one with a pane brings it to the
 * front, selecting one without a pane opens it in peek (REQ-AGT-002).
 */
@Composable
fun AgentSidebar(
    container: AppContainer,
    current: AgentKey?,
    onOpen: (PaneFocus) -> Unit,
    onPeek: (PeekRequest) -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = rememberAgentRows(container)
    AgentSidebarContent(rows, modifier, AgentRows.highlighted(rows, current)) { selectAgent(it, onOpen, onPeek) }
}

/**
 * The Agents section of the side panel (REQ-WS-004): each row shows the agent's state, name, machine and how
 * long the state has lasted, refreshed while shown; the [highlighted] agent's row is marked as selected.
 */
@Composable
fun AgentSidebarContent(
    rows: List<AgentRow>,
    modifier: Modifier = Modifier,
    highlighted: AgentKey? = null,
    onSelect: (AgentRow) -> Unit
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val next = rows.minOfOrNull { Elapsed.refreshMillis(Elapsed.between(it.agent.since, now)) }
    LaunchedEffect(now, next != null) {
        if (next != null) {
            delay(next)
            now = System.currentTimeMillis()
        }
    }
    Surface(Modifier.fillMaxSize().testTag("agent-sidebar")) {
        // A focus group: focusing the sidebar from the keyboard enters its first agent.
        Column(
            modifier.focusGroup().fillMaxSize().padding(8.dp),
            Arrangement.spacedBy(4.dp)
        ) {
            Text(stringResource(R.string.agents_title), style = MaterialTheme.typography.titleMedium)
            if (rows.isEmpty()) {
                Text(stringResource(R.string.agents_none), style = MaterialTheme.typography.bodySmall)
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(rows, key = { "${it.agent.machineId}/${it.agent.address}" }) { row ->
                    val selected = highlighted == AgentKey(row.agent.machineId, row.agent.address)
                    AgentEntry(row, selected, Elapsed.between(row.agent.since, now), onSelect)
                }
            }
        }
    }
}

@Composable
private fun AgentEntry(row: AgentRow, selected: Boolean, elapsed: Elapsed?, onSelect: (AgentRow) -> Unit) {
    val agent = row.agent
    val indent = if (agent.parent != null) 12.dp else 0.dp
    val colors = MaterialTheme.colorScheme
    // The same background as the space shown in the Spaces section; the keyboard focus keeps its own indication.
    val background = if (selected) colors.secondaryContainer else Color.Transparent
    Column(
        Modifier.fillMaxWidth()
            .background(background, RoundedCornerShape(6.dp))
            .semantics { this.selected = selected }
            .clickable { onSelect(row) }
            .padding(start = 4.dp + indent, top = 2.dp, bottom = 2.dp, end = 4.dp)
            .testTag("agent-${agent.machineId}-${agent.address}")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${stateLabel(agent.state)} · ${agent.name}",
                color = stateColor(agent.state),
                fontWeight = if (agent.state == AgentState.IDLE) FontWeight.Normal else FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            elapsed?.let {
                Text(
                    elapsedText(it),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(start = 6.dp).testTag("agent-${agent.machineId}-${agent.address}-time")
                )
            }
        }
        val where = if (row.pane == null) {
            stringResource(R.string.agents_no_pane, row.machineName, agent.address)
        } else {
            stringResource(R.string.agents_where, row.machineName, agent.address)
        }
        Text(where, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (agent.message.isNotBlank()) {
            Text(
                agent.message,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun elapsedText(elapsed: Elapsed) = stringResource(
    when (elapsed.unit) {
        ElapsedUnit.SECONDS -> R.string.agent_elapsed_seconds
        ElapsedUnit.MINUTES -> R.string.agent_elapsed_minutes
        ElapsedUnit.HOURS -> R.string.agent_elapsed_hours
        ElapsedUnit.DAYS -> R.string.agent_elapsed_days
    },
    elapsed.value
)

@Composable
internal fun stateLabel(state: AgentState) = stringResource(
    when (state) {
        AgentState.WORKING -> R.string.agent_working
        AgentState.BLOCKED -> R.string.agent_blocked
        AgentState.DONE -> R.string.agent_done
        AgentState.IDLE -> R.string.agent_idle
    }
)

@Composable
internal fun stateColor(state: AgentState): Color = when (state) {
    AgentState.WORKING -> MaterialTheme.colorScheme.primary
    AgentState.BLOCKED -> MaterialTheme.colorScheme.error
    AgentState.DONE -> MaterialTheme.colorScheme.tertiary
    AgentState.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
}
