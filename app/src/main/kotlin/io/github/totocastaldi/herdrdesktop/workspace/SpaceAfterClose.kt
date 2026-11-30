package io.github.totocastaldi.herdrdesktop.workspace

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceState
import io.github.totocastaldi.herdrdesktop.panel.MachineGroup
import io.github.totocastaldi.herdrdesktop.panel.SpaceSelection

/**
 * The space a window shows once the one it showed is closed on the core (REQ-WS-001), by the user or because its
 * last tab closed: the previous one in the panel on the same machine, otherwise the next one (the new first), and
 * only when the machine has no spaces left the first space of another connected machine; otherwise none.
 */
object SpaceAfterClose {
    /**
     * The space of a machine to show, given the one selected ([selected], none when null), the ids of the
     * machine's spaces as last shown ([before]) and as read now ([now]): [selected] while it is there, otherwise
     * the last space before it in [before] that is still there, otherwise the first one of [now]; null when the
     * machine has no spaces.
     */
    fun onMachine(selected: String?, before: List<String>, now: List<String>): String? {
        if (selected != null && selected in now) return selected
        val at = before.indexOf(selected)
        return before.take(at.coerceAtLeast(0)).lastOrNull { it in now } ?: now.firstOrNull()
    }

    /**
     * True when the machine's screen showed a space and has none left now: the window then looks at the other
     * machines ([onOtherMachine]).
     */
    fun lastClosed(selected: String?, before: List<String>, now: List<String>): Boolean =
        now.isEmpty() && selected != null && selected in before

    /**
     * The first space of the first machine other than [machineId], in the saved order of [groups], that is
     * connected with its spaces read and has at least one; null when there is none.
     */
    fun onOtherMachine(machineId: String, groups: List<MachineGroup>): SpaceSelection? = groups
        .firstOrNull { it.machine.id != machineId && it.canCreate && it.spaces.isNotEmpty() }
        ?.let { SpaceSelection(it.machine.id, it.spaces.first().space.id) }
}

/** The ids of a machine's spaces as the screen last showed them. */
private class ShownSpaces(var ids: List<String> = emptyList())

/**
 * The space to show among those of [state], given the [selected] one: when it closes, the previous one takes its
 * place, and the new selection goes to [onSelect]; when it was the last one, [onLastClosed] lets the window show
 * another machine's (REQ-WS-001, [SpaceAfterClose]).
 */
@Composable
internal fun shownSpace(
    state: WorkspaceState,
    selected: String?,
    onLastClosed: () -> Unit,
    onSelect: (String) -> Unit
): String? {
    val before = remember { ShownSpaces() }
    val ids = (state as? WorkspaceState.Ready)?.workspace?.spaces?.map { it.id } ?: return selected
    val shown = SpaceAfterClose.onMachine(selected, before.ids, ids)
    val lastClosed = SpaceAfterClose.lastClosed(selected, before.ids, ids)
    SideEffect {
        before.ids = ids
        if (shown != null && shown != selected) onSelect(shown)
        if (lastClosed) onLastClosed()
    }
    return shown
}
