package io.github.totocastaldi.herdrdesktop

import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.Handler
import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import io.github.totocastaldi.herdrdesktop.agents.AgentKey
import io.github.totocastaldi.herdrdesktop.agents.AgentSidebar
import io.github.totocastaldi.herdrdesktop.agents.AgentWindow
import io.github.totocastaldi.herdrdesktop.agents.AgentWindowActions
import io.github.totocastaldi.herdrdesktop.agents.PaneFocus
import io.github.totocastaldi.herdrdesktop.agents.PeekRequest
import io.github.totocastaldi.herdrdesktop.agents.WindowSelect
import io.github.totocastaldi.herdrdesktop.keyboard.KeyboardLink
import io.github.totocastaldi.herdrdesktop.keyboard.Shortcut
import io.github.totocastaldi.herdrdesktop.keyboard.WindowKeyboard
import io.github.totocastaldi.herdrdesktop.keyboard.rememberWindowKeyboard
import io.github.totocastaldi.herdrdesktop.keyboard.shortcuts
import io.github.totocastaldi.herdrdesktop.machines.LocalNetworkPermissionRequest
import io.github.totocastaldi.herdrdesktop.machines.MachinesScreen
import io.github.totocastaldi.herdrdesktop.panel.MachineGroup
import io.github.totocastaldi.herdrdesktop.panel.PanelControl
import io.github.totocastaldi.herdrdesktop.panel.PanelFrame
import io.github.totocastaldi.herdrdesktop.panel.PanelPrefs
import io.github.totocastaldi.herdrdesktop.panel.PanelSlots
import io.github.totocastaldi.herdrdesktop.panel.SpaceSelection
import io.github.totocastaldi.herdrdesktop.panel.SpacesCallbacks
import io.github.totocastaldi.herdrdesktop.panel.SpacesSection
import io.github.totocastaldi.herdrdesktop.panel.createSpaceOn
import io.github.totocastaldi.herdrdesktop.panel.rememberSpaceGroups
import io.github.totocastaldi.herdrdesktop.settings.GeneralScreen
import io.github.totocastaldi.herdrdesktop.settings.SettingsDialog
import io.github.totocastaldi.herdrdesktop.settings.SettingsSection
import io.github.totocastaldi.herdrdesktop.workspace.AgentRequests
import io.github.totocastaldi.herdrdesktop.workspace.LocalConfirmClose
import io.github.totocastaldi.herdrdesktop.workspace.NewSpaceTarget
import io.github.totocastaldi.herdrdesktop.workspace.NoSpaceContent
import io.github.totocastaldi.herdrdesktop.workspace.ScreenReports
import io.github.totocastaldi.herdrdesktop.workspace.SpaceAfterClose
import io.github.totocastaldi.herdrdesktop.workspace.StatusBarModel
import io.github.totocastaldi.herdrdesktop.workspace.StatusLink
import io.github.totocastaldi.herdrdesktop.workspace.WindowOptions
import io.github.totocastaldi.herdrdesktop.workspace.WorkspaceScreen
import io.github.totocastaldi.herdrdesktop.workspace.workspaceActions
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The only window of the app (REQ-DM-001): a single task (`singleTask` in the manifest), so opening the app again
 * from the launcher or the taskbar brings this window back as it was; size, display and density changes are
 * handled by Compose without recreating it.
 */
class MainActivity : ComponentActivity() {
    /** The window's shortcuts, for the keys that no focused node takes (for example while no space is shown). */
    private var keyboard: WindowKeyboard? = null

    /** This window for the agents' commands (REQ-AGT-003). */
    private lateinit var agentWindow: AgentWindow

    /** Whether this window is in Desktop Mode now (REQ-DM-004), updated when the window changes display. */
    private var desktop by mutableStateOf(true)

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = updateDesktop()

        override fun onDisplayRemoved(displayId: Int) = updateDesktop()

        override fun onDisplayChanged(displayId: Int) = updateDesktop()
    }

    // Outside Desktop Mode only Back reaches the window: the message has no way to go on (REQ-DM-004).
    override fun dispatchKeyEvent(event: KeyEvent): Boolean = when {
        !desktop -> event.keyCode != KeyEvent.KEYCODE_BACK || super.dispatchKeyEvent(event)
        else -> keyboard?.handle(event) == true || super.dispatchKeyEvent(event)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateDesktop()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateDesktop()
    }

    private fun updateDesktop() {
        desktop = DesktopMode.isDesktop((window?.decorView?.display ?: display)?.displayId)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as HerdrApp).container
        agentWindow = container.agentWindows.register()
        updateDesktop()
        getSystemService(DisplayManager::class.java).registerDisplayListener(displayListener, Handler(mainLooper))
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                // Test tags as resource ids, so that UiAutomator finds them in the instrumented tests.
                Box(Modifier.semantics { testTagsAsResourceId = true }) {
                    val confirmClose by container.closeConfirmation.enabled.collectAsState()
                    CompositionLocalProvider(LocalConfirmClose provides confirmClose) {
                        DesktopModeGate(desktop) { Content(container) }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        agentWindow.resumedAt = SystemClock.elapsedRealtime()
    }

    override fun onDestroy() {
        getSystemService(DisplayManager::class.java).unregisterDisplayListener(displayListener)
        (application as HerdrApp).container.agentWindows.unregister(agentWindow)
        super.onDestroy()
    }

    @Composable
    private fun Content(container: AppContainer) {
        val view = rememberWindowView()
        LeaveHiddenMachine(container, view)
        AgentCommandTarget(container, view.openMachine, onSelect = { view.select = it }, view::focus, view::peek)
        val prefs = remember { PanelPrefs(this) }
        val keyboard = rememberWindowKeyboard(prefs.open).also { this.keyboard = it }
        val layout = remember { mutableStateOf(prefs.layout) }
        // Local preferences only: nothing about the panel is written to a core (REQ-WS-004).
        LaunchedEffect(keyboard.sidebar) { prefs.open = keyboard.sidebar }
        LaunchedEffect(layout.value) {
            delay(SAVE_DELAY_MILLIS)
            prefs.layout = layout.value
        }
        val scope = rememberCoroutineScope()
        val spaces = SpacesCallbacks(
            onSelect = view::selectSpace,
            onCreate = { machineId ->
                scope.launch {
                    createSpaceOn(container.workspaces, machineId)?.let {
                        view.selectSpace(SpaceSelection(machineId, it))
                    }
                }
            },
            actionsOf = { workspaceActions(container.workspaces, it) }
        )
        AgentShortcuts(container, view, keyboard.link)
        val groups = rememberSpaceGroups(container)
        val noSpace = noSpaceTarget(groups, view)
        NoSpaceShortcut(keyboard.link, view, noSpace.target, spaces.onCreate)
        val slots = PanelSlots(
            spaces = { SpacesSection(groups, view.selected, spaces) },
            agents = {
                AgentSidebar(
                    container,
                    view.currentAgent,
                    view::focus,
                    view::peek,
                    Modifier.focusRequester(keyboard.sidebarRequester)
                )
            }
        ) { Shown(container, view, keyboard.link, noSpace.machineName, groups) }
        Box(Modifier.fillMaxSize().shortcuts(keyboard)) {
            PanelFrame(PanelControl(keyboard.sidebar, keyboard::showSidebar, layout), {
                view.showSettings = true
            }, slots)
        }
        if (view.showSettings) Settings(container, view)
        keyboard.Overlays()
        // Runtime permissions need an activity: asked here for the machines waiting for it.
        val statuses by container.connections.statuses.collectAsState()
        LocalNetworkPermissionRequest(statuses, container.connections)
    }

    /**
     * At the right of the panel: the open machine's selected space, or the message that no space is open while no
     * machine is open (REQ-WS-001), with the status bar naming [noSpaceMachine]. The settings window does not
     * replace it, so tabs and terminals stay as they were. When the open machine's last space closes, the window
     * shows the first space of another connected machine in [groups], if any (REQ-WS-001).
     */
    @Composable
    private fun Shown(
        container: AppContainer,
        view: WindowView,
        keyboard: KeyboardLink,
        noSpaceMachine: String?,
        groups: List<MachineGroup>
    ) {
        val open = view.openMachine
        if (open == null) {
            val machineIds = container.machines.machines.collectAsState().value.map { it.id }
            val agents = StatusBarModel.agentCount(machineIds, container.agents.agents.collectAsState().value)
            NoSpaceContent(noSpaceMachine, StatusLink(agents, onHelp = keyboard.onHelp))
            return
        }
        val window = WindowOptions(keyboard, noSpaceMachine) {
            SpaceAfterClose.onOtherMachine(open, groups)?.let(view::selectSpace)
        }
        val agents = AgentRequests(
            view.focus,
            view.peek,
            view.select,
            ScreenReports(
                onSpace = {
                    agentWindow.selectedSpace = it
                    view.reportSpace(it)
                },
                onTerminal = { view.current = it?.let { address -> AgentKey(open, address) } }
            ),
            onSelectDone = { view.select = null }
        ) { view.peek = null }
        // One screen per machine: its selection starts from the requests, not from another machine's.
        key(open) { WorkspaceScreen(container, open, agents, window) }
    }

    /** Lets the agents' commands select spaces and tabs and show agents in this window while it shows a machine. */
    @Composable
    private fun AgentCommandTarget(
        container: AppContainer,
        machineId: String?,
        onSelect: (WindowSelect) -> Unit,
        onFocus: (PaneFocus) -> Unit,
        onPeek: (PeekRequest) -> Unit
    ) {
        val select by rememberUpdatedState(onSelect)
        val focus by rememberUpdatedState(onFocus)
        val peek by rememberUpdatedState(onPeek)
        DisposableEffect(agentWindow) {
            agentWindow.actions = object : AgentWindowActions {
                override fun select(request: WindowSelect) = select(request)

                override fun focus(request: PaneFocus) = focus(request)

                override fun peek(machineId: String, address: String) {
                    val name = container.agents.agents.value[machineId]?.firstOrNull { it.address == address }?.name
                    peek(PeekRequest(machineId, address, name ?: address))
                }
            }
            onDispose { agentWindow.actions = null }
        }
        SideEffect { if (agentWindow.machineId != machineId) agentWindow.machineId = machineId }
    }

    companion object {
        /** Wait after the last change of the panel's size before saving it, so that a drag is saved once. */
        private const val SAVE_DELAY_MILLIS = 300L
    }
}

/**
 * Without a space shown, the machine where Ctrl+Shift+N creates one ([target], none when no machine is connected)
 * and the name of the machine the status bar shows: the one of the last space shown, otherwise the target.
 */
private class NoSpaceTarget(val target: String?, val machineName: String?)

private fun noSpaceTarget(groups: List<MachineGroup>, view: WindowView): NoSpaceTarget {
    val ids = groups.map { it.machine.id }
    val target = NewSpaceTarget.choose(
        view.lastMachine,
        ids,
        groups.filter {
            it.canCreate
        }.map { it.machine.id }.toSet()
    )
    val named = view.lastMachine?.takeIf { it in ids } ?: target
    return NoSpaceTarget(target, groups.firstOrNull { it.machine.id == named }?.machine?.name)
}

/**
 * Ctrl+Shift+N while the window shows no space creates one on [target] and shows it once the core has it; with no
 * connected machine it does nothing (REQ-WS-001). With a space shown, the machine's screen creates it.
 */
@Composable
private fun NoSpaceShortcut(keyboard: KeyboardLink, view: WindowView, target: String?, onCreate: (String) -> Unit) {
    val machine by rememberUpdatedState(target)
    val create by rememberUpdatedState(onCreate)
    LaunchedEffect(keyboard) {
        keyboard.shortcuts.collect { shortcut ->
            if (shortcut == Shortcut.NEW_SPACE && !view.showsSpace) machine?.let(create)
        }
    }
}

/**
 * The settings window over this window (REQ-WS-004); Open on a machine closes it and shows that machine. The
 * section is not saved: the settings window opens on the first one.
 */
@Composable
private fun Settings(container: AppContainer, view: WindowView) {
    var section by remember { mutableStateOf(SettingsSection.MACHINES) }
    SettingsDialog(section, { section = it }, onClose = { view.showSettings = false }) {
        when (it) {
            SettingsSection.MACHINES -> MachinesScreen(container, onOpen = view::show)
            SettingsSection.GENERAL -> GeneralScreen(container.closeConfirmation)
        }
    }
}
