package io.github.totocastaldi.herdrdesktop.workspace

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.totocastaldi.herdrdesktop.R
import io.github.totocastaldi.herdrdesktop.coreclient.agents.AgentView
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Space
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Tab
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.TabTitles
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceState

/** Test tags of the status bar. */
object StatusBarTags {
    const val BAR = "status-bar"
    const val MACHINE = "status-bar-machine"
    const val BRANCH = "status-bar-branch"
    const val AGENTS = "status-bar-agents"
}

/** Reads the git branch of folder `cwd` of terminal `address`; null when there is none. */
fun interface BranchReader {
    suspend fun read(address: String, cwd: String): String?
}

/**
 * What the status bar needs from the window: the total number of [agents] (the sidebar's) and how it reads the
 * branch of the foreground pane ([branch], none when null).
 */
class StatusLink(val agents: Int = 0, val branch: BranchReader? = null)

/** The status bar's rules (REQ-WS-005), apart from Compose. */
object StatusBarModel {
    /** The terminal and current folder of the foreground pane of [tab], or null when it has none. */
    fun foreground(tab: Tab?, focused: String?, state: WorkspaceState.Ready): Pair<String, String>? {
        val address = tab?.let { TabTitles.activeLeaf(it, focused) }?.terminal
        val cwd = address?.let(state::cwdOf)?.takeIf { it.isNotBlank() }
        return if (address != null && cwd != null) address to cwd else null
    }

    /** The agents of the sidebar: those of the saved machines [machineIds], all of them connected or not. */
    fun agentCount(machineIds: List<String>, agents: Map<String, List<AgentView>>): Int =
        machineIds.sumOf { agents[it].orEmpty().size }
}

/**
 * The informative bar at the bottom of the window's main part (REQ-WS-005): the machine of the open space (or,
 * without one, of the last space shown; none when null), the git branch of the foreground pane's folder (read
 * again when the pane or its folder change, hidden when there is none) and the total number of agents. It offers
 * no commands and writes nothing to the core.
 */
@Composable
internal fun StatusBar(machineName: String?, foreground: Pair<String, String>?, link: StatusLink) {
    val reader = link.branch
    val branch by produceState<String?>(null, foreground, reader) {
        value = null
        value = foreground?.let { (address, cwd) -> reader?.read(address, cwd) }
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).testTag(StatusBarTags.BAR),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val style = MaterialTheme.typography.labelMedium
        machineName?.let {
            Text(
                stringResource(R.string.status_machine, it),
                style = style,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag(StatusBarTags.MACHINE)
            )
        }
        // The branch takes the free width, so that the agents stay at the right end.
        Box(Modifier.weight(1f)) {
            branch?.let {
                Text(
                    stringResource(R.string.status_branch, it),
                    style = style,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag(StatusBarTags.BRANCH)
                )
            }
        }
        Text(
            pluralStringResource(R.plurals.status_agents, link.agents, link.agents),
            style = style,
            maxLines = 1,
            modifier = Modifier.testTag(StatusBarTags.AGENTS)
        )
    }
}

/**
 * The status bar of the open [space] with tab [tab] selected, under a divider; without an open space there is no
 * bar (REQ-WS-005).
 */
@Composable
@Suppress("LongParameterList")
internal fun SpaceStatusBar(
    machineName: String,
    space: Space?,
    tab: Tab?,
    state: WorkspaceState.Ready,
    tabs: TabView,
    link: StatusLink
) {
    if (space == null) return
    HorizontalDivider()
    StatusBar(machineName, StatusBarModel.foreground(tab, tab?.let { tabs.focusedPanes[it.id] }, state), link)
}
