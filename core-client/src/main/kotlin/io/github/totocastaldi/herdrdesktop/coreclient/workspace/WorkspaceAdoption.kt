package io.github.totocastaldi.herdrdesktop.coreclient.workspace

/*
 * Terminals started by agents in the app's spaces and tabs (REQ-WS-003): the app's space and tab labels of
 * the live terminals decide which pane shows them. A pane whose terminal has ended on the core is closed
 * (REQ-WS-002). Nothing is started or ended here.
 */

/** A terminal adopted into tab [tabId] of space [spaceId]; its labels are written after the document. */
data class Adoption(val address: String, val spaceId: String, val tabId: String)

/** The document after [WorkspaceAdoption.reconcile] and the terminals it adopted. */
data class Reconciled(val workspace: Workspace, val adopted: List<Adoption>)

object WorkspaceAdoption {
    /**
     * Applies the [terminals] of the core (`terminal.list` with `all`, finished ones included) to [ws]:
     * - a live terminal with `herdr-desktop-android.space` of a space of the document and no pane is added
     *   as a new pane of the tab named by `herdr-desktop-android.tab` (next to its last pane); without that
     *   label, or with a tab the space does not have, it gets a new tab at the end of the space, whose id is
     *   the one of the label when the document does not use it yet. A space the document does not have, and
     *   the desktop app's `herdr.space`/`herdr.tab`, are ignored;
     * - a pane whose terminal is live but has no `herdr-desktop-android.space` any more is removed from the
     *   document (closing its tab when it was the last pane, and its space when that was the last tab);
     * - a pane whose terminal is in [ended] is removed in the same way, as when the user closes it; the last
     *   tab of a space closes the space (REQ-WS-001).
     *
     * [ended] defaults to the ended terminals of [ws]; when [ws] may have been written after [terminals] were
     * listed, pass the ones of the document read before listing, so that a terminal started meanwhile by
     * another client is not taken for ended.
     */
    fun reconcile(
        ws: Workspace,
        terminals: Map<String, TerminalInfo>,
        ids: IdGenerator,
        ended: Set<String> = endedIn(ws, terminals)
    ): Reconciled {
        val live = terminals.filterValues { it.live }
        var current = removePanes(ws) { address -> address in ended || unlabelled(live[address]) }
        val adopted = mutableListOf<Adoption>()
        live.values.forEach { terminal ->
            val spaceId = terminal.labels[CoreTerminals.SPACE_LABEL]?.takeIf { it.isNotEmpty() } ?: return@forEach
            val space = current.space(spaceId) ?: return@forEach
            if (current.shows(terminal.address)) return@forEach
            val wanted = terminal.labels[CoreTerminals.TAB_LABEL]?.takeIf { it.isNotEmpty() }
            val tab = wanted?.let { space.tab(it) }
            current = if (tab != null) {
                adopted += Adoption(terminal.address, spaceId, tab.id)
                addPane(
                    current,
                    spaceId,
                    tab,
                    PaneNode.Leaf(ids.next(WorkspaceClient.PANE_PREFIX), terminal.address),
                    ids
                )
            } else {
                val tabId = wanted?.takeUnless { current.usesTabId(it) } ?: ids.next(WorkspaceClient.TAB_PREFIX)
                adopted += Adoption(terminal.address, spaceId, tabId)
                val newTab = WorkspaceEdits.singlePaneTab(
                    tabId,
                    ids.next(WorkspaceClient.PANE_PREFIX),
                    terminal.address
                )
                WorkspaceEdits.addTab(current, spaceId, newTab)
            }
        }
        return Reconciled(current, adopted)
    }

    /**
     * True when terminal [address] has ended on the core: [terminals] list it as finished, or do not list it
     * at all although it is a terminal of this core. A terminal of a machine added to the core (`machine/t7`)
     * that is missing may only be unreachable, so it keeps its pane.
     */
    fun ended(address: String, terminals: Map<String, TerminalInfo>): Boolean {
        val info = terminals[address]
        return if (info != null) !info.live else '/' !in address
    }

    /** The terminals of the panes of [ws] that have ended ([ended]). */
    fun endedIn(ws: Workspace, terminals: Map<String, TerminalInfo>): Set<String> = ws.spaces.asSequence()
        .flatMap { it.tabs }.flatMap { it.terminals }.filter { ended(it, terminals) }.toSet()

    private fun unlabelled(info: TerminalInfo?) = info != null && info.labels[CoreTerminals.SPACE_LABEL].isNullOrEmpty()

    /** Removes every pane whose terminal matches [gone]; panes without a terminal stay. */
    private fun removePanes(ws: Workspace, gone: (String) -> Boolean): Workspace {
        var current = ws
        ws.spaces.forEach { space ->
            space.tabs.forEach { tab ->
                PaneLayout.leaves(tab.root).filter { leaf -> leaf.terminal?.let(gone) == true }
                    .forEach { leaf -> current = removePane(current, space.id, tab.id, leaf.id) }
            }
        }
        return current
    }

    private fun removePane(ws: Workspace, spaceId: String, tabId: String, paneId: String): Workspace {
        val root = ws.space(spaceId)?.tab(tabId)?.root ?: return ws
        return if (PaneLayout.leaves(root).size <= 1) {
            WorkspaceEdits.removeTab(ws, spaceId, tabId)
        } else {
            ws.withRoot(spaceId, tabId, PaneLayout.close(root, paneId))
        }
    }

    /** Puts [leaf] after the last pane of [tab], along the axis of its root. */
    private fun addPane(ws: Workspace, spaceId: String, tab: Tab, leaf: PaneNode.Leaf, ids: IdGenerator): Workspace {
        val root = tab.root
        val last = PaneLayout.leaves(root).lastOrNull()
        val changed = when {
            last != null -> {
                val axis = (root as? PaneNode.Split)?.axis ?: Axis.ROW
                PaneLayout.split(root, last.id, axis, leaf, ids.next(WorkspaceClient.PANE_PREFIX))
            }

            root is PaneNode.Split -> root.copy(children = listOf(leaf.copy(weight = 1.0)))

            else -> root
        }
        return ws.withRoot(spaceId, tab.id, changed)
    }

    private fun Workspace.usesTabId(tabId: String) = spaces.any { s -> s.tab(tabId) != null }

    private fun Workspace.withRoot(spaceId: String, tabId: String, root: PaneNode) = copy(
        spaces = spaces.map { s ->
            if (s.id != spaceId) s else s.copy(tabs = s.tabs.map { if (it.id == tabId) it.copy(root = root) else it })
        }
    )
}

/**
 * Brings the document in line with the core's [known] terminals ([WorkspaceAdoption.reconcile]), starting
 * from [current]: written with compare-and-set only when something changes, then every adopted terminal gets
 * the app's labels of the space and tab that show it, without the desktop app's ones (as "keep as tab" does).
 *
 * @return the document and whether terminal labels were written.
 */
suspend fun WorkspaceClient.adopt(
    current: WorkspaceSnapshot,
    known: Map<String, TerminalInfo>
): Pair<WorkspaceSnapshot, Boolean> {
    // Read before listing the terminals: a pane written later may show a terminal the list does not have yet.
    val ended = WorkspaceAdoption.endedIn(current.workspace, known)
    if (WorkspaceAdoption.reconcile(current.workspace, known, ProbeIds, ended).workspace == current.workspace) {
        return current to false
    }
    var adopted = emptyList<Adoption>()
    val snapshot = document.update { ws ->
        WorkspaceAdoption.reconcile(ws, known, ids, ended).also { adopted = it.adopted }.workspace
    }
    var labelled = false
    adopted.forEach { (address, spaceId, tabId) ->
        val shown = snapshot.workspace.paneOf(address)?.let { it.spaceId == spaceId && it.tabId == tabId } == true
        if (shown && !CoreTerminals.placedIn(known[address]?.labels.orEmpty(), spaceId, tabId)) {
            terminals.place(address, spaceId, tabId)
            labelled = true
        }
    }
    return snapshot to labelled
}

/** Ids for a dry run, so that checking whether anything changes uses none of the real ones. */
private object ProbeIds : IdGenerator {
    override fun next(prefix: String) = prefix
}
