package io.github.totocastaldi.herdrdesktop.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.totocastaldi.herdrdesktop.R
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Axis
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.PaneLayout
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.PaneNode
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Tab
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.TabTitles
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceState
import io.github.totocastaldi.herdrdesktop.failureText
import io.github.totocastaldi.herdrdesktop.keyboard.Shortcut
import io.github.totocastaldi.herdrdesktop.keyboard.cycle
import io.github.totocastaldi.herdrdesktop.terminal.TerminalView
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

/** Thickness of the draggable divider between panes. */
private val DIVIDER = 6.dp

/**
 * The pane tree of [tab] (REQ-WS-002): splits with draggable dividers, every leaf a terminal of the core.
 * The focused pane gets the keyboard; splitting, resizing and closing go to the core first.
 */
@Composable
@Suppress("LongParameterList")
internal fun TabPanes(
    spaceId: String,
    tab: Tab,
    state: WorkspaceState.Ready,
    controls: Controls,
    host: PaneHost?,
    focusRequest: PaneFocusRequest = PaneFocusRequest(),
    focusedPanes: MutableMap<String, String> = remember { mutableStateMapOf() }
) {
    val focusPane = focusRequest.pane
    val leaves = PaneLayout.leaves(tab.root)
    // Kept per tab by the caller, so that the tab bar shows the terminal of every tab's active pane.
    val focused = TabTitles.activeLeaf(tab, focusedPanes[tab.id])?.id
    val focus: (String) -> Unit = { focusedPanes[tab.id] = it }
    // Plain maps: they are filled while composing and never drive recomposition.
    val terminals = remember(tab.id, host) { mutableMapOf<String, PaneTerminal>() }
    val requesters = remember(tab.id) { mutableMapOf<String, FocusRequester>() }

    // Terminals of panes no longer in the tree are detached; leaving the tab detaches all of them.
    val addresses = leaves.mapNotNull { it.terminal }.toSet()
    LaunchedEffect(addresses) {
        (terminals.keys - addresses).forEach { address ->
            terminals.remove(address)?.let { t -> host?.scope?.launch { t.close() } }
        }
    }
    DisposableEffect(tab.id, host) {
        onDispose {
            terminals.values.forEach { t -> host?.scope?.launch { t.close() } }
            terminals.clear()
        }
    }
    // A pane that appears is the one just split off: it takes the focus.
    val ids = leaves.map { it.id }.toSet()
    var known by remember(tab.id) { mutableStateOf(ids) }
    LaunchedEffect(ids) {
        (ids - known).firstOrNull()?.let(focus)
        known = ids
    }
    // A pane chosen in the agents sidebar takes the focus, and the keyboard with it.
    LaunchedEffect(focusRequest.token) {
        focusPane?.takeIf { id -> leaves.any { it.id == id } }?.let {
            focus(it)
            if (focusRequest.active) requesters[it]?.let { r -> runCatching { r.requestFocus() } }
        }
    }
    // Also when a peek over the tab closes: the keyboard goes back to the focused pane.
    LaunchedEffect(focused, focusRequest.active) {
        if (focusRequest.active) focused?.let { requesters[it] }?.let { runCatching { it.requestFocus() } }
    }

    PaneShortcuts(focusRequest, PaneKeyTarget(spaceId, tab, state, controls, focused)) { id ->
        focus(id)
        requesters[id]?.let { runCatching { it.requestFocus() } }
    }

    val focusState = PaneFocusState(focused, requesters, focus)
    // The axis of the divider being dragged: its double arrow covers the whole tab until the drag ends,
    // also over the terminals the pointer crosses.
    var dragging by remember(tab.id) { mutableStateOf<Axis?>(null) }
    val scope = PaneScope(TabRef(spaceId, tab, state), controls, host, terminals, focusState) { dragging = it }
    // Always attached, so that it already knows the pointer is over the tab when a drag starts.
    val icon = Modifier.pointerHoverIcon(
        dragging?.let(::dividerIcon) ?: PointerIcon.Default,
        overrideDescendants = dragging != null
    )
    Box(Modifier.fillMaxSize().then(icon)) { scope.Node(tab.root, Modifier.fillMaxSize()) }
}

/**
 * The pane chosen in the agents sidebar ([pane], none when null; [token] changes at every choice) and whether
 * the tab may take the keyboard ([active] is false while a peek is open over it), with the window's [shortcuts].
 */
internal class PaneFocusRequest(
    val pane: String? = null,
    val active: Boolean = true,
    val token: Any? = pane,
    val shortcuts: Flow<Shortcut> = emptyFlow()
)

/** What the pane shortcuts act on: the tab and its focused pane. */
private class PaneKeyTarget(
    val spaceId: String,
    val tab: Tab,
    val state: WorkspaceState.Ready,
    val controls: Controls,
    val focused: String?
)

/** Carries out the pane shortcuts on the focused pane; [focus] gives the keyboard to a pane. */
@Composable
private fun PaneShortcuts(request: PaneFocusRequest, target: PaneKeyTarget, focus: (String) -> Unit) {
    val current by rememberUpdatedState(target)
    val active by rememberUpdatedState(request.active)
    val onFocus by rememberUpdatedState(focus)
    LaunchedEffect(request.shortcuts) {
        request.shortcuts.collect { shortcut ->
            val t = current
            if (!active) return@collect
            val leaves = PaneLayout.leaves(t.tab.root)
            val leaf = leaves.firstOrNull { it.id == t.focused } ?: return@collect
            val folder = leaf.terminal?.let(t.state::cwdOf)?.takeIf { it.isNotBlank() }
            val actions = t.controls.actions
            when (shortcut) {
                Shortcut.SPLIT_RIGHT -> actions.splitPane(t.spaceId, t.tab.id, leaf.id, Axis.ROW, folder)

                Shortcut.SPLIT_DOWN -> actions.splitPane(t.spaceId, t.tab.id, leaf.id, Axis.COLUMN, folder)

                Shortcut.CLOSE_PANE ->
                    t.controls.prompt(Prompt.ClosePane(t.spaceId, t.tab.id, leaf.id, leaf.terminal ?: leaf.id))

                Shortcut.NEXT_PANE, Shortcut.PREVIOUS_PANE -> {
                    val step = if (shortcut == Shortcut.NEXT_PANE) 1 else -1
                    cycle(leaves.map { it.id }, leaf.id, step)?.let(onFocus)
                }

                Shortcut.REFOCUS -> onFocus(leaf.id)

                else -> Unit
            }
        }
    }
}

/** The message shown over a terminal whose program ended or that could not be attached; null while live. */
@Composable
internal fun terminalMessage(status: PaneTerminalState): String? = when (status) {
    PaneTerminalState.Attaching, PaneTerminalState.Live -> null

    is PaneTerminalState.Ended -> status.exitCode?.let { stringResource(R.string.pane_ended_code, it) }
        ?: stringResource(R.string.pane_ended, status.reason.orEmpty())

    is PaneTerminalState.Failed -> stringResource(R.string.pane_failed, failureText(status.reason))
}

/**
 * The pointer over a divider of a split along [axis] (REQ-DM-003): the double arrow in the direction the divider
 * moves, left and right between panes side by side, up and down between panes one above the other.
 */
internal fun dividerIcon(axis: Axis): PointerIcon = PointerIcon(
    if (axis == Axis.ROW) {
        android.view.PointerIcon.TYPE_HORIZONTAL_DOUBLE_ARROW
    } else {
        android.view.PointerIcon.TYPE_VERTICAL_DOUBLE_ARROW
    }
)

/** The tab being drawn, with the core state its panes show. */
private class TabRef(val spaceId: String, val tab: Tab, val state: WorkspaceState.Ready)

/** The focused pane, the focus requester of every pane and how a pane takes the focus. */
private class PaneFocusState(
    val focused: String?,
    val requesters: MutableMap<String, FocusRequester>,
    val onFocus: (String) -> Unit
)

/** What every node of a tab's tree needs while it is drawn. */
private class PaneScope(
    ref: TabRef,
    val controls: Controls,
    val host: PaneHost?,
    val terminals: MutableMap<String, PaneTerminal>,
    focus: PaneFocusState,
    val onDragging: (Axis?) -> Unit
) {
    val spaceId = ref.spaceId
    val tab = ref.tab
    val state = ref.state
    val focused = focus.focused
    val requesters = focus.requesters
    val onFocus = focus.onFocus

    @Composable
    fun Node(node: PaneNode, modifier: Modifier) {
        when (node) {
            is PaneNode.Leaf -> Leaf(node, modifier)
            is PaneNode.Split -> Split(node, modifier)
        }
    }

    @Composable
    private fun Split(split: PaneNode.Split, modifier: Modifier) {
        if (split.children.isEmpty()) return
        val stored = split.children.map(PaneLayout::weightOf)
        // While a divider is dragged the weights are local; they are written to the core when the drag ends.
        var weights by remember(split.id, stored) { mutableStateOf(stored) }
        var lengthPx by remember { mutableStateOf(1) }
        val horizontal = split.axis == Axis.ROW
        val sizeModifier = modifier.onSizeChanged {
            lengthPx =
                (if (horizontal) it.width else it.height).coerceAtLeast(1)
        }
        val content: @Composable (Int, PaneNode, Modifier) -> Unit = { index, child, childModifier ->
            if (index > 0) {
                Divider(split.axis, Modifier.testTag("divider-${split.id}-${index - 1}"), { deltaPx ->
                    weights = PaneLayout.dragDivider(weights, index - 1, deltaPx.toDouble() / lengthPx)
                }) { controls.actions.resizeSplit(spaceId, tab.id, split.id, weights) }
            }
            Node(child, childModifier)
        }
        if (horizontal) {
            Row(sizeModifier) {
                split.children.forEachIndexed { i, c -> content(i, c, weighted(weights[i]).fillMaxHeight()) }
            }
        } else {
            Column(sizeModifier) {
                split.children.forEachIndexed { i, c -> content(i, c, weighted(weights[i]).fillMaxWidth()) }
            }
        }
    }

    @Composable
    private fun RowScope.weighted(weight: Double) = Modifier.weight(weight.toFloat().coerceAtLeast(MIN_WEIGHT))

    @Composable
    private fun ColumnScope.weighted(weight: Double) = Modifier.weight(weight.toFloat().coerceAtLeast(MIN_WEIGHT))

    @Composable
    private fun Divider(axis: Axis, modifier: Modifier, onDrag: (Float) -> Unit, onDragEnd: () -> Unit) {
        val horizontal = axis == Axis.ROW
        val drag by rememberUpdatedState(onDrag)
        val end by rememberUpdatedState(onDragEnd)
        val draggable = rememberDraggableState { drag(it) }
        Box(
            modifier
                .then(
                    if (horizontal) Modifier.width(DIVIDER).fillMaxHeight() else Modifier.height(DIVIDER).fillMaxWidth()
                )
                .background(MaterialTheme.colorScheme.outlineVariant)
                .pointerHoverIcon(dividerIcon(axis))
                .draggable(
                    draggable,
                    if (horizontal) Orientation.Horizontal else Orientation.Vertical,
                    onDragStarted = { onDragging(axis) },
                    onDragStopped = {
                        onDragging(null)
                        end()
                    }
                )
        )
    }

    @Composable
    private fun Leaf(leaf: PaneNode.Leaf, modifier: Modifier) {
        val isFocused = leaf.id == focused
        val colors = MaterialTheme.colorScheme
        val border = if (isFocused) colors.primary else colors.outlineVariant
        val address = leaf.terminal
        Column(modifier.border(1.dp, border).testTag("pane-${leaf.id}")) {
            PaneHeader(leaf, address)
            val terminal = address?.let { a ->
                host?.let { h -> terminals.getOrPut(a) { PaneTerminal(h.rpc, a, h.scope) } }
            }
            if (terminal == null) {
                Box(Modifier.weight(1f).fillMaxWidth())
            } else {
                PaneBody(leaf, terminal, Modifier.weight(1f).fillMaxWidth())
            }
        }
    }

    @Composable
    private fun PaneHeader(leaf: PaneNode.Leaf, address: String?) {
        val info = address?.let { state.terminals[it] }
        val title = when {
            address == null -> stringResource(R.string.pane_empty)
            info == null -> stringResource(R.string.workspace_terminal_gone, address)
            else -> stringResource(R.string.workspace_terminal, address, info.cwd)
        }
        val folder = address?.let(state::cwdOf)?.takeIf { it.isNotBlank() }
        val actions = controls.actions
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = { actions.splitPane(spaceId, tab.id, leaf.id, Axis.ROW, folder) },
                modifier = Modifier.testTag("split-right-${leaf.id}")
            ) { Text(stringResource(R.string.pane_split_right)) }
            TextButton(
                onClick = { actions.splitPane(spaceId, tab.id, leaf.id, Axis.COLUMN, folder) },
                modifier = Modifier.testTag("split-down-${leaf.id}")
            ) { Text(stringResource(R.string.pane_split_down)) }
            TextButton(
                onClick = { controls.prompt(Prompt.ClosePane(spaceId, tab.id, leaf.id, address ?: leaf.id)) },
                modifier = Modifier.testTag("close-${leaf.id}")
            ) { Text(stringResource(R.string.pane_close)) }
        }
    }

    @Composable
    private fun PaneBody(leaf: PaneNode.Leaf, terminal: PaneTerminal, modifier: Modifier) {
        val status by terminal.state.collectAsState()
        val requester = requesters.getOrPut(leaf.id) { FocusRequester() }
        var menu by remember(leaf.id) { mutableStateOf<Offset?>(null) }
        Box(modifier) {
            TerminalView(
                terminal.session,
                Modifier.fillMaxSize().testTag("terminal-${leaf.id}"),
                focusRequester = requester,
                onFocusChanged = { gained ->
                    if (gained) onFocus(leaf.id)
                    terminal.focus(gained)
                },
                onContextMenu = { menu = it },
                frameObserver = host?.frameObserver
            )
            // Closing the menu gives the keyboard back to the terminal, for example to run what was pasted.
            TerminalContextMenu(terminal.session, menu, {
                menu = null
                runCatching { requester.requestFocus() }
            }, paneMenuActions(leaf))
            terminalMessage(status)?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.align(Alignment.BottomStart)
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(8.dp)
                )
            }
        }
    }

    /** The actions of [leaf] in its terminal's context menu, the same as the buttons of its header. */
    @Composable
    private fun paneMenuActions(leaf: PaneNode.Leaf): List<TerminalMenuAction> {
        val folder = leaf.terminal?.let(state::cwdOf)?.takeIf { it.isNotBlank() }
        val actions = controls.actions
        return listOf(
            TerminalMenuAction(stringResource(R.string.terminal_menu_split_right), "terminal-menu-split-right") {
                actions.splitPane(spaceId, tab.id, leaf.id, Axis.ROW, folder)
            },
            TerminalMenuAction(stringResource(R.string.terminal_menu_split_down), "terminal-menu-split-down") {
                actions.splitPane(spaceId, tab.id, leaf.id, Axis.COLUMN, folder)
            },
            TerminalMenuAction(stringResource(R.string.terminal_menu_close), "terminal-menu-close") {
                controls.prompt(Prompt.ClosePane(spaceId, tab.id, leaf.id, leaf.terminal ?: leaf.id))
            }
        )
    }

    private companion object {
        const val MIN_WEIGHT = 0.01f
    }
}
