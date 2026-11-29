package io.github.totocastaldi.herdrdesktop.workspace

import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Axis
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceManager
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.closePane
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.keepAsTab
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.resizeSplit
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.splitPane

/** The actions on the spaces and tabs of [machineId], each sent to its core through [manager]. */
fun workspaceActions(manager: WorkspaceManager, machineId: String): WorkspaceActions =
    ManagerActions(manager, machineId)

private class ManagerActions(private val m: WorkspaceManager, private val id: String) :
    WorkspaceActions,
    PaneActions by ManagerPaneActions(m, id) {
    override fun createSpace() {
        m.perform(id) { createSpace() }
    }

    override fun renameSpace(spaceId: String, name: String) {
        m.perform(id) { renameSpace(spaceId, name) }
    }

    override fun moveSpace(spaceId: String, toIndex: Int) {
        m.perform(id) { moveSpace(spaceId, toIndex) }
    }

    override fun closeSpace(spaceId: String) {
        m.perform(id) { closeSpace(spaceId) }
    }

    override fun createTab(spaceId: String, folder: String?) {
        m.perform(id) { createTab(spaceId, folder) }
    }

    override fun renameTab(spaceId: String, tabId: String, name: String) {
        m.perform(id) { renameTab(spaceId, tabId, name) }
    }

    override fun moveTab(spaceId: String, tabId: String, toIndex: Int) {
        m.perform(id) { moveTab(spaceId, tabId, toIndex) }
    }

    override fun closeTab(spaceId: String, tabId: String) {
        m.perform(id) { closeTab(spaceId, tabId) }
    }

    override fun keepAsTab(spaceId: String, address: String) {
        m.perform(id) { keepAsTab(spaceId, address) }
    }
}

private class ManagerPaneActions(private val m: WorkspaceManager, private val id: String) : PaneActions {
    override fun splitPane(spaceId: String, tabId: String, paneId: String, axis: Axis, folder: String?) {
        m.perform(id) { splitPane(spaceId, tabId, paneId, axis, folder) }
    }

    override fun closePane(spaceId: String, tabId: String, paneId: String) {
        m.perform(id) { closePane(spaceId, tabId, paneId) }
    }

    override fun resizeSplit(spaceId: String, tabId: String, splitId: String, weights: List<Double>) {
        m.perform(id) { resizeSplit(spaceId, tabId, splitId, weights) }
    }
}
