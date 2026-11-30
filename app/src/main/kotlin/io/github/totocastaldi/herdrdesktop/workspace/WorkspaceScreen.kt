package io.github.totocastaldi.herdrdesktop.workspace

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.totocastaldi.herdrdesktop.AppContainer
import io.github.totocastaldi.herdrdesktop.R
import io.github.totocastaldi.herdrdesktop.WindowTarget
import io.github.totocastaldi.herdrdesktop.agents.PaneFocus
import io.github.totocastaldi.herdrdesktop.agents.PeekRequest
import io.github.totocastaldi.herdrdesktop.agents.WindowSelect
import io.github.totocastaldi.herdrdesktop.coreclient.agents.AgentSnapshot
import io.github.totocastaldi.herdrdesktop.coreclient.agents.AgentsManager
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Axis
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.GitBranch
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Space
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Tab
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceManager
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceNames
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceState
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.closePane
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.keepAsTab
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.resizeSplit
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.splitPane
import io.github.totocastaldi.herdrdesktop.failureText
import io.github.totocastaldi.herdrdesktop.keyboard.KeyboardLink
import io.github.totocastaldi.herdrdesktop.keyboard.Shortcut
import io.github.totocastaldi.herdrdesktop.keyboard.cycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

/** How often the shown folders and the document are read again from the core while the screen is open. */
private const val REFRESH_MILLIS = 5_000L

/** Spaces and tabs of a connected machine (REQ-WS-001); every change goes to the core first. */
@Composable
fun WorkspaceScreen(container: AppContainer, machineId: String, requests: AgentRequests, window: WindowOptions) {
    val manager = container.workspaces
    val state by manager.state(machineId).collectAsState()
    val machine = container.machines.machines.collectAsState().value.firstOrNull { it.id == machineId }
    LaunchedEffect(machineId) {
        while (true) {
            delay(REFRESH_MILLIS)
            manager.refresh(machineId)
        }
    }
    val actions = remember(manager, machineId) { workspaceActions(manager, machineId) }
    val rpc = container.connections.sessions.collectAsState().value[machineId]
    val host = remember(rpc) { rpc?.let { PaneHost(it, container.scope, container.frameObserver) } }
    val shown = rememberShownAgents(container.agents, machineId)
    val terminals = container.agents.snapshots.collectAsState().value[machineId]
    val allAgents = container.agents.agents.collectAsState().value
    val machineIds = container.machines.machines.collectAsState().value.map { it.id }
    // Remembered per session: a new reader would read the branch again at every recomposition.
    val branch = remember(rpc) {
        rpc?.let { GitBranch(it) }?.let { git -> BranchReader { address, cwd -> git.read(address, cwd) } }
    }
    val status = StatusLink(StatusBarModel.agentCount(machineIds, allAgents), branch)
    val agents = AgentLink(
        requests.focus?.takeIf { it.machineId == machineId },
        shown,
        AgentPeek(requests.peek?.takeIf { it.machineId == machineId }, requests.onClosePeek),
        requests.select?.takeIf { it.machineId == machineId },
        requests.reports,
        requests.onSelectDone
    )
    WorkspaceContent(machine?.name.orEmpty(), state, actions, WorkspaceLinks(agents, window, host, terminals, status))
}

/** What the user can do on the panes of a tab; each action is sent to the core. */
interface PaneActions {
    /** Splits pane [paneId] along [axis] with a new shell started in [folder] (the core's default when null). */
    fun splitPane(spaceId: String, tabId: String, paneId: String, axis: Axis, folder: String?)

    /** Closes pane [paneId] and ends its terminal; the last pane closes the tab. */
    fun closePane(spaceId: String, tabId: String, paneId: String)

    fun resizeSplit(spaceId: String, tabId: String, splitId: String, weights: List<Double>)
}

/**
 * Tells [agents] which terminals of [machineId] are on screen while the app is in the foreground (resumed), so
 * that Done agents the user looks at become Idle; nothing is on screen once the screen leaves. Each window reports
 * as its own viewer.
 */
@Composable
private fun rememberShownAgents(agents: AgentsManager, machineId: String): (Set<String>) -> Unit {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val resumed = lifecycle.currentStateFlow.collectAsState().value.isAtLeast(Lifecycle.State.RESUMED)
    var shown by remember(machineId) { mutableStateOf(emptySet<String>()) }
    // One viewer per window, so that two windows on the same machine do not overwrite each other (BUG-002).
    val viewer = remember { Any() }
    LaunchedEffect(machineId, shown, resumed) {
        agents.setLooking(machineId, if (resumed) shown else emptySet(), viewer)
    }
    DisposableEffect(machineId) { onDispose { agents.setLooking(machineId, emptySet(), viewer) } }
    return { shown = it }
}

/**
 * What the agents sidebar and the agents' commands ask of a window: the pane to bring to the front, the agent to
 * peek at, the space and tab to select; [reports] tell the window what the screen shows.
 */
class AgentRequests(
    val focus: PaneFocus?,
    val peek: PeekRequest?,
    val select: WindowSelect? = null,
    val reports: ScreenReports = ScreenReports(),
    val onSelectDone: () -> Unit = {},
    val onClosePeek: () -> Unit
)

/**
 * What the screen tells its window: the space it shows ([onSpace]) and the terminal the keyboard is in
 * ([onTerminal]: the peek's, otherwise the focused pane's), from which the agent shortcuts move.
 */
class ScreenReports(val onSpace: (String?) -> Unit = {}, val onTerminal: (String?) -> Unit = {})

/** The agent shown in peek over the current tab (none when [request] is null) and how the peek closes. */
class AgentPeek(val request: PeekRequest? = null, val onClose: () -> Unit = {})

/**
 * Link with the agents sidebar: the pane to bring to the front, where to report the terminals on screen and
 * the agent in peek.
 */
class AgentLink(
    val focus: PaneFocus? = null,
    val onShown: (Set<String>) -> Unit = {},
    val peek: AgentPeek = AgentPeek(),
    val select: WindowSelect? = null,
    val reports: ScreenReports = ScreenReports(),
    val onSelectDone: () -> Unit = {}
)

/** What the user can do on spaces and tabs; each action is sent to the core. */
interface WorkspaceActions : PaneActions {
    fun createSpace()

    fun renameSpace(spaceId: String, name: String)

    fun moveSpace(spaceId: String, toIndex: Int)

    fun closeSpace(spaceId: String)

    fun createTab(spaceId: String, folder: String?)

    fun renameTab(spaceId: String, tabId: String, name: String)

    fun moveTab(spaceId: String, tabId: String, toIndex: Int)

    fun closeTab(spaceId: String, tabId: String)

    /** Keeps the running terminal [address] as a new tab at the end of [spaceId] (peek, REQ-AGT-002). */
    fun keepAsTab(spaceId: String, address: String)
}

/**
 * The space a window opens on, how it opens another window (none when null), its keyboard shortcuts and the
 * machine the status bar names while the screen shows no space ([noSpaceMachine], REQ-WS-005).
 */
class WindowOptions(
    val initialSpace: String? = null,
    val onNewWindow: ((spaceId: String?) -> Unit)? = null,
    val keyboard: KeyboardLink = KeyboardLink(),
    val noSpaceMachine: String? = null
)

/**
 * What the screen shares with the rest of its window: the agents sidebar, the window itself and how its panes
 * reach their terminals ([host], null when the screen only shows the layout); [terminals] are the core's
 * terminals with their names, titles and agent states, which the tab bar shows; [status] feeds the status bar.
 */
class WorkspaceLinks(
    val agents: AgentLink = AgentLink(),
    val window: WindowOptions = WindowOptions(),
    val host: PaneHost? = null,
    val terminals: AgentSnapshot? = null,
    val status: StatusLink = StatusLink()
)

/**
 * The selected space of one machine with its tabs; the spaces are listed in the side panel, which selects them
 * through [AgentLink.select]. The selection belongs to the window and survives resizing, display and density
 * changes; [WindowOptions.onNewWindow] opens another window on another space ([WindowTarget.otherSpace]).
 */
@Composable
fun WorkspaceContent(
    machineName: String,
    state: WorkspaceState,
    actions: WorkspaceActions,
    links: WorkspaceLinks = WorkspaceLinks()
) {
    var selectedSpace by rememberSaveable { mutableStateOf(links.window.initialSpace) }
    val onNewWindow = links.window.onNewWindow
    if (state is WorkspaceState.Ready && state.workspace.spaces.isEmpty()) {
        // No space to show: the window's message takes the whole main part, without the bar above (REQ-WS-001).
        ReadyContent(machineName, state, actions, links, selectedSpace) { selectedSpace = it }
        return
    }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    machineName,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).padding(start = 8.dp)
                )
                links.window.keyboard.onHelp?.let { onHelp ->
                    TextButton(onClick = onHelp, Modifier.testTag("shortcut-help-button")) {
                        Text(stringResource(R.string.shortcut_help_button))
                    }
                }
                if (onNewWindow != null) {
                    TextButton(onClick = {
                        val ids = (state as? WorkspaceState.Ready)?.workspace?.spaces.orEmpty().map { it.id }
                        val current = selectedSpace?.takeIf { it in ids } ?: ids.firstOrNull()
                        onNewWindow(WindowTarget.otherSpace(ids, current))
                    }) { Text(stringResource(R.string.workspace_new_window)) }
                }
            }
            HorizontalDivider()
            when (state) {
                WorkspaceState.Unavailable -> Message(stringResource(R.string.workspace_unavailable))

                WorkspaceState.Loading -> Message(stringResource(R.string.workspace_loading))

                is WorkspaceState.Failed -> Message(
                    stringResource(R.string.workspace_failed, failureText(state.reason))
                )

                is WorkspaceState.Ready ->
                    ReadyContent(machineName, state, actions, links, selectedSpace) { selectedSpace = it }
            }
        }
    }
}

@Composable
@Suppress("LongParameterList")
private fun ReadyContent(
    machineName: String,
    state: WorkspaceState.Ready,
    actions: WorkspaceActions,
    links: WorkspaceLinks,
    selectedSpace: String?,
    onSelectSpace: (String) -> Unit
) {
    val agents = links.agents
    val spaces = state.workspace.spaces
    val selectedTabs = rememberSaveable(saver = TabSelectionSaver) { mutableStateMapOf() }
    val tabs = rememberTabView(links.terminals)
    var known by remember { mutableStateOf<Set<String>?>(null) }
    var prompt by remember { mutableStateOf<Prompt?>(null) }

    // A space or tab that appears while the screen is open is the one just created: select it.
    LaunchedEffect(state.workspace) {
        known?.let { old ->
            spaces.firstOrNull { it.id !in old }?.let { onSelectSpace(it.id) }
            spaces.forEach { s -> s.tabs.lastOrNull { it.id !in old }?.let { selectedTabs[s.id] = it.id } }
        }
        known = spaces.flatMap { s -> s.tabs.map { it.id } + s.id }.toSet()
    }

    // An agent selected in the sidebar brings its space and tab to the front.
    LaunchedEffect(agents.focus) {
        agents.focus?.location?.let {
            onSelectSpace(it.spaceId)
            selectedTabs[it.spaceId] = it.tabId
        }
    }

    // An agent's command (space.select, tab.select) brings a space and maybe a tab to the front.
    LaunchedEffect(agents.select) {
        agents.select?.let { request ->
            onSelectSpace(request.spaceId)
            request.tabId?.let { selectedTabs[request.spaceId] = it }
            // Applied once: a screen composed again later (reconnection) does not select it again.
            agents.onSelectDone()
        }
    }

    val space = spaces.firstOrNull { it.id == selectedSpace } ?: spaces.firstOrNull()
    LaunchedEffect(space?.id) { agents.reports.onSpace(space?.id) }
    val tab = space?.let { s -> s.tabs.firstOrNull { it.id == selectedTabs[s.id] } ?: s.tabs.firstOrNull() }
    val peek = agents.peek.request
    // A terminal in peek is on screen too: looking at it there marks it as seen.
    val onScreen = tab?.terminals.orEmpty().toSet() + listOfNotNull(peek?.address)
    LaunchedEffect(onScreen) { agents.onShown(onScreen) }
    ReportKeyboardTerminal(peek, tab, tabs, agents.reports)
    val controls = Controls(actions) { prompt = it }
    val spaceLabel = { index: Int, s: Space -> WorkspaceNames.displayName(s, state::cwdOf) ?: "${index + 1}" }
    val current = SpaceRef(space, tab, state, tabs)
    val keys = KeyTarget(current, controls, spaceLabel, onSelectSpace) { s, t -> selectedTabs[s] = t }
    WorkspaceShortcuts(links.window.keyboard.shortcuts, keys)
    if (space == null) {
        NoSpaceContent(links.window.noSpaceMachine, links.status) { PeekOver(current, actions, links) }
    } else {
        SpaceBody(machineName, current, controls, links) { selectedTabs[it.first] = it.second }
    }
    prompt?.let { PromptDialog(it, actions) { prompt = null } }
}

/** The selected space with its tabs, the agent in peek over them and the status bar below. */
@Composable
private fun SpaceBody(
    machineName: String,
    ref: SpaceRef,
    controls: Controls,
    links: WorkspaceLinks,
    onSelectTab: (Pair<String, String>) -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        ref.state.error?.let {
            Text(
                stringResource(R.string.workspace_error, failureText(it)),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(8.dp)
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            SpaceContent(ref, controls, links, links.agents.peek.request == null, onSelectTab)
            PeekOver(ref, controls.actions, links)
        }
        // Below the terminal, at the right of the side panel.
        SpaceStatusBar(machineName, ref.space, ref.tab, ref.state, ref.tabs, links.status)
    }
}

/** What the space and tab shortcuts act on: the current selection and how it changes. */
private class KeyTarget(
    val ref: SpaceRef,
    val controls: Controls,
    val spaceLabel: (Int, Space) -> String,
    val onSelectSpace: (String) -> Unit,
    val onSelectTab: (String, String) -> Unit
)

/** Carries out the space and tab shortcuts on the current selection; pane shortcuts are the tab's. */
@Composable
private fun WorkspaceShortcuts(shortcuts: Flow<Shortcut>, target: KeyTarget) {
    val current by rememberUpdatedState(target)
    LaunchedEffect(shortcuts) {
        shortcuts.collect { shortcut ->
            spaceShortcut(shortcut, current)
            tabShortcut(shortcut, current)
        }
    }
}

private fun spaceShortcut(shortcut: Shortcut, t: KeyTarget) {
    val spaces = t.ref.state.workspace.spaces
    val space = t.ref.space
    when (shortcut) {
        // Without a space shown the window chooses the machine (REQ-WS-001).
        Shortcut.NEW_SPACE -> if (space != null) t.controls.actions.createSpace()

        Shortcut.CLOSE_SPACE -> space?.let {
            t.controls.prompt(Prompt.CloseSpace(it, t.spaceLabel(spaces.indexOf(it), it)))
        }

        Shortcut.NEXT_SPACE -> cycle(spaces.map { it.id }, space?.id, 1)?.let(t.onSelectSpace)

        Shortcut.PREVIOUS_SPACE -> cycle(spaces.map { it.id }, space?.id, -1)?.let(t.onSelectSpace)

        else -> Unit
    }
}

private fun tabShortcut(shortcut: Shortcut, t: KeyTarget) {
    val space = t.ref.space ?: return
    val tab = t.ref.tab
    val step = when (shortcut) {
        Shortcut.NEXT_TAB -> 1
        Shortcut.PREVIOUS_TAB -> -1
        else -> 0
    }
    when {
        shortcut == Shortcut.NEW_TAB ->
            t.controls.actions.createTab(space.id, WorkspaceNames.newTabFolder(space, tab, t.ref.state::cwdOf))

        shortcut == Shortcut.CLOSE_TAB && tab != null ->
            t.controls.prompt(Prompt.CloseTab(space.id, tab, t.ref.tabs.title(space, tab).text))

        step != 0 -> cycle(space.tabs.map { it.id }, tab?.id, step)?.let { t.onSelectTab(space.id, it) }
    }
}

/** The selected space and tab (none when null), with the core state they show and how tabs are shown. */
private class SpaceRef(val space: Space?, val tab: Tab?, val state: WorkspaceState.Ready, val tabs: TabView)

/** Tabs and panes of the selected space; [active] is false while a peek over them has the keyboard. */
@Composable
private fun SpaceContent(
    ref: SpaceRef,
    controls: Controls,
    links: WorkspaceLinks,
    active: Boolean,
    onSelectTab: (Pair<String, String>) -> Unit
) {
    val space = ref.space
    val tab = ref.tab
    val state = ref.state
    if (space == null) return
    Column(Modifier.fillMaxSize()) {
        TabBar(space, tab?.id, controls, ref.tabs, { onSelectTab(space.id to it) }) {
            controls.actions.createTab(space.id, WorkspaceNames.newTabFolder(space, tab, state::cwdOf))
        }
        HorizontalDivider()
        if (tab == null) {
            Message(stringResource(R.string.workspace_no_tabs))
        } else {
            val focusPane = links.agents.focus?.location?.takeIf { it.tabId == tab.id }?.paneId
            val request = PaneFocusRequest(focusPane, active, links.agents.focus, links.window.keyboard.shortcuts)
            TabPanes(space.id, tab, state, controls, links.host, request, ref.tabs.focusedPanes)
        }
    }
}

/**
 * The agent in peek over the selected tab, if any; once a pane shows its terminal (kept as tab, for one) the
 * peek closes.
 */
@Composable
private fun PeekOver(ref: SpaceRef, actions: WorkspaceActions, links: WorkspaceLinks) {
    val link = links.agents.peek
    val peek = link.request ?: return
    val shown = ref.state.workspace.shows(peek.address)
    LaunchedEffect(peek, shown) { if (shown) link.onClose() }
    if (shown) return
    val keep = ref.space?.let { s -> { actions.keepAsTab(s.id, peek.address) } }
    Peek(peek, links.host, keep, link.onClose)
}

/** The selected tab of each space (space id to tab id), kept with the window's saved state. */
internal val TabSelectionSaver = Saver<SnapshotStateMap<String, String>, ArrayList<String>>(
    save = { map -> ArrayList(map.flatMap { (space, tab) -> listOf(space, tab) }) },
    restore = { list -> mutableStateMapOf<String, String>().apply { list.chunked(2).forEach { put(it[0], it[1]) } } }
)
