package io.github.totocastaldi.herdrdesktop.panel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.totocastaldi.herdrdesktop.R
import io.github.totocastaldi.herdrdesktop.machines.statusColor
import io.github.totocastaldi.herdrdesktop.machines.statusText
import io.github.totocastaldi.herdrdesktop.workspace.Entry
import io.github.totocastaldi.herdrdesktop.workspace.EntryModel
import io.github.totocastaldi.herdrdesktop.workspace.LocalConfirmClose
import io.github.totocastaldi.herdrdesktop.workspace.Prompt
import io.github.totocastaldi.herdrdesktop.workspace.PromptDialog
import io.github.totocastaldi.herdrdesktop.workspace.WorkspaceActions
import io.github.totocastaldi.herdrdesktop.workspace.askOrClose

/** Test tag of space [index] of machine [machineId] in the panel. */
fun spaceTag(machineId: String, index: Int) = "space-$machineId-$index"

/** Test tag of the command that creates a space on machine [machineId]. */
fun newSpaceTag(machineId: String) = "new-space-$machineId"

/** Test tag of the status of machine [machineId] in the panel. */
fun panelStatusTag(machineId: String) = "panel-status-$machineId"

/** The space a window shows: [spaceId] of machine [machineId]. */
data class SpaceSelection(val machineId: String, val spaceId: String)

/**
 * What the Spaces section does: [onSelect] shows a space in the window, [onCreate] creates one on a machine,
 * [actionsOf] are the actions on the core of a machine, for the menu of its spaces.
 */
class SpacesCallbacks(
    val onSelect: (SpaceSelection) -> Unit,
    val onCreate: (String) -> Unit,
    val actionsOf: (String) -> WorkspaceActions
)

/**
 * The Spaces section (REQ-WS-004): every configured machine with its status and the + command, and under each
 * connected machine its spaces with the menu to rename, move and close them; [selected] is the space shown.
 */
@Composable
fun SpacesSection(groups: List<MachineGroup>, selected: SpaceSelection?, callbacks: SpacesCallbacks) {
    var prompt by remember { mutableStateOf<Pair<WorkspaceActions, Prompt>?>(null) }
    val confirm = LocalConfirmClose.current
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        groups.forEach { group ->
            val id = group.machine.id
            item(key = "machine-$id") { MachineHeader(group) { callbacks.onCreate(id) } }
            items(group.spaces, key = { "space-$id-${it.space.id}" }) { item ->
                val actions = callbacks.actionsOf(id)
                val space = item.space
                val ask = { p: Prompt -> askOrClose(p, confirm, actions) { prompt = actions to it } }
                Entry(
                    EntryModel(item.label, selected == SpaceSelection(id, space.id), spaceTag(id, item.index), true),
                    onClick = { callbacks.onSelect(SpaceSelection(id, space.id)) },
                    menu = listOf(
                        stringResource(R.string.workspace_rename) to { ask(Prompt.RenameSpace(space)) },
                        stringResource(R.string.workspace_move_up) to { actions.moveSpace(space.id, item.index - 1) },
                        stringResource(R.string.workspace_move_down) to { actions.moveSpace(space.id, item.index + 1) },
                        stringResource(R.string.workspace_close) to { ask(Prompt.CloseSpace(space, item.label)) }
                    ),
                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp)
                )
            }
        }
    }
    prompt?.let { (actions, p) -> PromptDialog(p, actions) { prompt = null } }
}

@Composable
private fun MachineHeader(group: MachineGroup, onCreate: () -> Unit) {
    val name = group.machine.name
    val newSpace = stringResource(R.string.panel_new_space, name)
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                statusText(group.status),
                color = statusColor(group.status),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag(panelStatusTag(group.machine.id))
            )
        }
        IconButton(
            onClick = onCreate,
            enabled = group.canCreate,
            modifier = Modifier.testTag(newSpaceTag(group.machine.id)).semantics { contentDescription = newSpace }
        ) { Text("+") }
    }
}
