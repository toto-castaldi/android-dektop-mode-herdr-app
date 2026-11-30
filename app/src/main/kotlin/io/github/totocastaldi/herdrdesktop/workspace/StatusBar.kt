package io.github.totocastaldi.herdrdesktop.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
    const val MACHINE_ICON = "status-bar-machine-icon"
    const val BRANCH_ICON = "status-bar-branch-icon"
    const val AGENTS_ICON = "status-bar-agents-icon"
    const val SHORTCUTS = "shortcut-help-button"
}

/** Reads the git branch of folder `cwd` of terminal `address`; null when there is none. */
fun interface BranchReader {
    suspend fun read(address: String, cwd: String): String?
}

/**
 * What the status bar needs from the window: the total number of [agents] (the sidebar's), how it reads the
 * branch of the foreground pane ([branch], none when null) and how it opens the shortcuts help ([onHelp], no
 * button when null).
 */
class StatusLink(val agents: Int = 0, val branch: BranchReader? = null, val onHelp: (() -> Unit)? = null)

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
 * again when the pane or its folder change, hidden with its icon when there is none) and the total number of agents,
 * each after a small muted icon (server, branch, dot) and in this order from the left, and at the right the
 * Shortcuts button, which opens the shortcuts help. Apart from it the bar is only informative: it writes nothing
 * to the core.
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
        horizontalArrangement = Arrangement.spacedBy(GROUP_GAP),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(GROUP_GAP),
            verticalAlignment = Alignment.CenterVertically
        ) {
            machineName?.let {
                StatusGroup(
                    { StatusIcon(R.drawable.ic_server, R.string.status_machine_icon, StatusBarTags.MACHINE_ICON) },
                    stringResource(R.string.status_machine, it),
                    StatusBarTags.MACHINE
                )
            }
            branch?.let {
                StatusGroup(
                    { StatusIcon(R.drawable.ic_git_branch, R.string.status_branch_icon, StatusBarTags.BRANCH_ICON) },
                    stringResource(R.string.status_branch, it),
                    StatusBarTags.BRANCH
                )
            }
            StatusGroup(
                { AgentsDot() },
                pluralStringResource(R.plurals.status_agents, link.agents, link.agents),
                StatusBarTags.AGENTS,
                shrinks = false
            )
        }
        link.onHelp?.let { ShortcutsButton(it) }
    }
}

/** The Shortcuts button at the right of the bar: muted text like the rest, opening the shortcuts help. */
@Composable
private fun ShortcutsButton(onHelp: () -> Unit) {
    Text(
        stringResource(R.string.shortcut_help_button),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onHelp)
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .testTag(StatusBarTags.SHORTCUTS)
    )
}

private val GROUP_GAP = 16.dp
private val ICON_SIZE = 14.dp
private val DOT_SIZE = 6.dp

/** One group of the bar: a small icon followed by its muted text, which is ellipsized when it [shrinks]. */
@Composable
private fun RowScope.StatusGroup(icon: @Composable () -> Unit, text: String, tag: String, shrinks: Boolean = true) {
    Row(
        if (shrinks) Modifier.weight(1f, fill = false) else Modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon()
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
private fun StatusIcon(drawable: Int, description: Int, tag: String) {
    Icon(
        painterResource(drawable),
        contentDescription = stringResource(description),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(ICON_SIZE).testTag(tag)
    )
}

/** The dot before the number of agents, centred in the same box as the other icons. */
@Composable
private fun AgentsDot() {
    val description = stringResource(R.string.status_agents_icon)
    Box(
        Modifier.size(ICON_SIZE).semantics { contentDescription = description }.testTag(StatusBarTags.AGENTS_ICON),
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(DOT_SIZE).background(MaterialTheme.colorScheme.onSurfaceVariant, CircleShape))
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
