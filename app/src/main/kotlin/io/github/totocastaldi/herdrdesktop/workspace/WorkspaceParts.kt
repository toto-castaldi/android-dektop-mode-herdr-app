package io.github.totocastaldi.herdrdesktop.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.totocastaldi.herdrdesktop.R
import io.github.totocastaldi.herdrdesktop.agents.stateColor
import io.github.totocastaldi.herdrdesktop.agents.stateLabel
import io.github.totocastaldi.herdrdesktop.coreclient.agents.AgentSnapshot
import io.github.totocastaldi.herdrdesktop.coreclient.agents.AgentState
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Space
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Tab
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.TabTitle
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.TabTitles
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceState

/** Actions on the core and the dialogs that ask before renaming or closing. */
internal class Controls(val actions: WorkspaceActions, val prompt: (Prompt) -> Unit)

/**
 * A selectable entry: shown [text], whether it is [selected], test tag ([tag], and `<tag>-menu` for its menu).
 * [bounded] entries share a width-limited row and shorten their text; the others take the width they need, up to
 * a maximum. [state] is the state of the agent shown by the entry, if any (tabs).
 */
internal class EntryModel(
    val text: String,
    val selected: Boolean,
    val tag: String,
    val bounded: Boolean = false,
    val state: AgentState? = null
)

@Composable
internal fun SpaceList(
    spaces: List<Space>,
    selected: String?,
    label: (Int, Space) -> String,
    controls: Controls,
    onSelect: (String) -> Unit
) {
    Column(Modifier.width(240.dp).fillMaxHeight().padding(8.dp), Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.workspace_spaces), style = MaterialTheme.typography.titleMedium)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            itemsIndexed(spaces, key = { _, s -> s.id }) { index, space ->
                val name = label(index, space)
                val actions = controls.actions
                Entry(
                    EntryModel(name, space.id == selected, "space-$index", bounded = true),
                    onClick = { onSelect(space.id) },
                    menu = listOf(
                        stringResource(R.string.workspace_rename) to { controls.prompt(Prompt.RenameSpace(space)) },
                        stringResource(R.string.workspace_move_up) to { actions.moveSpace(space.id, index - 1) },
                        stringResource(R.string.workspace_move_down) to { actions.moveSpace(space.id, index + 1) },
                        stringResource(R.string.workspace_close) to { controls.prompt(Prompt.CloseSpace(space, name)) }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        Button(onClick = controls.actions::createSpace) { Text(stringResource(R.string.workspace_new_space)) }
    }
}

@Composable
@Suppress("LongParameterList")
internal fun TabBar(
    space: Space,
    selected: String?,
    controls: Controls,
    tabs: TabView,
    onSelect: (String) -> Unit,
    onNewTab: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp),
        Arrangement.spacedBy(4.dp),
        Alignment.CenterVertically
    ) {
        space.tabs.forEachIndexed { index, tab ->
            val title = tabs.title(space, tab)
            val label = title.text
            val actions = controls.actions
            Entry(
                EntryModel(label, tab.id == selected, "tab-$index", state = title.state),
                onClick = { onSelect(tab.id) },
                menu = listOf(
                    stringResource(R.string.workspace_rename) to { controls.prompt(Prompt.RenameTab(space.id, tab)) },
                    stringResource(R.string.workspace_move_left) to { actions.moveTab(space.id, tab.id, index - 1) },
                    stringResource(R.string.workspace_move_right) to { actions.moveTab(space.id, tab.id, index + 1) },
                    stringResource(R.string.workspace_close) to {
                        controls.prompt(Prompt.CloseTab(space.id, tab, label))
                    }
                )
            )
        }
        TextButton(onClick = onNewTab) { Text(stringResource(R.string.workspace_new_tab)) }
    }
}

/** Widest a tab gets in the tab bar, its menu button excluded. */
private val MAX_TAB_WIDTH = 220.dp

/** The state of the agent of a tab, with the sidebar's colours (REQ-AGT-001); its label is read out. */
@Composable
private fun StateDot(state: AgentState, tag: String) {
    val label = stateLabel(state)
    Box(
        Modifier.padding(end = 6.dp).size(8.dp).background(stateColor(state), CircleShape)
            .semantics { contentDescription = label }
            .testTag(tag)
    )
}

/** A selectable entry with its menu, opened by the ⋮ button. */
@Composable
private fun Entry(
    model: EntryModel,
    onClick: () -> Unit,
    menu: List<Pair<String, () -> Unit>>,
    modifier: Modifier = Modifier
) {
    var open by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val background = if (model.selected) colors.secondaryContainer else colors.surface
    Row(
        modifier.background(background, RoundedCornerShape(6.dp)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Only the label selects: the menu button next to it must not.
        Row(
            (if (model.bounded) Modifier.weight(1f) else Modifier.widthIn(max = MAX_TAB_WIDTH))
                .clickable(onClick = onClick)
                .testTag(model.tag)
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            model.state?.let { StateDot(it, "${model.tag}-state") }
            // Long names end with an ellipsis: an entry never grows past its share of the bar.
            Text(model.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box {
            TextButton(onClick = { open = true }, modifier = Modifier.testTag("${model.tag}-menu")) { Text("⋮") }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                menu.forEach { (label, action) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = {
                        open = false
                        action()
                    })
                }
            }
        }
    }
}

/** The last focused pane of every tab ([focusedPanes], by tab id) and the title each tab shows (REQ-WS-001). */
internal class TabView(val focusedPanes: MutableMap<String, String>, val title: (Space, Tab) -> TabTitle)

/** Tab titles from the terminal of each tab's last focused pane, kept by the window like the selected tabs. */
@Composable
internal fun rememberTabView(terminals: AgentSnapshot?): TabView {
    val focusedPanes = rememberSaveable(saver = TabSelectionSaver) { mutableStateMapOf() }
    return TabView(focusedPanes) { s, t -> TabTitles.of(t, s.tabs.indexOf(t), focusedPanes[t.id], terminals) }
}
