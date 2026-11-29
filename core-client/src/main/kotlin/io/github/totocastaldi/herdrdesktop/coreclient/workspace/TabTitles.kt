package io.github.totocastaldi.herdrdesktop.coreclient.workspace

import io.github.totocastaldi.herdrdesktop.coreclient.agents.AgentSnapshot
import io.github.totocastaldi.herdrdesktop.coreclient.agents.AgentState

/** What the tab bar shows for a tab: its [text] and the state of the agent in its active pane, if any. */
data class TabTitle(val text: String, val state: AgentState? = null)

/**
 * Titles of the tabs (REQ-WS-001), as in the desktop app: a named tab shows its name; an unnamed one shows the
 * terminal of its active pane (the agent's name and state for an agent of the app, else the terminal's name or
 * title) and only without one its 1-based position. Nothing of this is written to the core.
 */
object TabTitles {
    /**
     * The active pane of [tab] given the one last focused in it ([focused], null when none yet): that pane while
     * it is in the tree, else the last one (the focused pane was closed), or the first one when none was focused.
     */
    fun activeLeaf(tab: Tab, focused: String?): PaneNode.Leaf? {
        val leaves = PaneLayout.leaves(tab.root)
        return when {
            focused == null -> leaves.firstOrNull()
            else -> leaves.firstOrNull { it.id == focused } ?: leaves.lastOrNull()
        }
    }

    /** Title of [tab] at [index]; [focused] is its last focused pane and [terminals] the core's terminals. */
    fun of(tab: Tab, index: Int, focused: String?, terminals: AgentSnapshot?): TabTitle {
        val position = WorkspaceNames.tabLabel(tab, index)
        val unnamed = WorkspaceNames.normalize(tab.name).isEmpty()
        val record = activeLeaf(tab, focused)?.terminal?.let { terminals?.records?.get(it) }?.takeIf { unnamed }
        return when {
            terminals == null || record == null -> TabTitle(position)

            // The same agents as the sidebar: live, reporting or workers, of the app's spaces.
            record.isAgent && terminals.isOwn(record) -> TabTitle(record.displayName, record.state)

            else -> {
                val name = record.name?.trim()?.takeIf { it.isNotEmpty() }
                TabTitle(name ?: record.title.trim().ifEmpty { position })
            }
        }
    }
}
