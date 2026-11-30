package io.github.totocastaldi.herdrdesktop.workspace

import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Axis
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Space
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceEdits
import org.junit.Assert.assertEquals
import org.junit.Test

class AskOrCloseTest {
    private class RecordingActions : WorkspaceActions {
        val calls = mutableListOf<String>()

        override fun createSpace() {
            calls += "createSpace"
        }

        override fun renameSpace(spaceId: String, name: String) {
            calls += "renameSpace $spaceId"
        }

        override fun moveSpace(spaceId: String, toIndex: Int) {
            calls += "moveSpace $spaceId"
        }

        override fun closeSpace(spaceId: String) {
            calls += "closeSpace $spaceId"
        }

        override fun createTab(spaceId: String, folder: String?) {
            calls += "createTab $spaceId"
        }

        override fun renameTab(spaceId: String, tabId: String, name: String) {
            calls += "renameTab $tabId"
        }

        override fun moveTab(spaceId: String, tabId: String, toIndex: Int) {
            calls += "moveTab $tabId"
        }

        override fun closeTab(spaceId: String, tabId: String) {
            calls += "closeTab $spaceId $tabId"
        }

        override fun keepAsTab(spaceId: String, address: String) {
            calls += "keepAsTab $address"
        }

        override fun splitPane(spaceId: String, tabId: String, paneId: String, axis: Axis, folder: String?) {
            calls += "splitPane $paneId"
        }

        override fun closePane(spaceId: String, tabId: String, paneId: String) {
            calls += "closePane $spaceId $tabId $paneId"
        }

        override fun resizeSplit(spaceId: String, tabId: String, splitId: String, weights: List<Double>) {
            calls += "resizeSplit $splitId"
        }
    }

    private val space = Space("s1")
    private val tab = WorkspaceEdits.singlePaneTab("tb1", "p1", "t1")
    private val closes = listOf(
        Prompt.CloseSpace(space, "herdr") to "closeSpace s1",
        Prompt.CloseTab("s1", tab, "logs") to "closeTab s1 tb1",
        Prompt.ClosePane("s1", "tb1", "p1", "t1") to "closePane s1 tb1 p1"
    )

    @Test
    fun withoutConfirmationAClosesRunsAtOnceWithoutADialog() {
        closes.forEach { (prompt, call) ->
            val actions = RecordingActions()
            val shown = mutableListOf<Prompt>()
            askOrClose(prompt, confirm = false, actions) { shown += it }
            assertEquals(listOf(call), actions.calls)
            assertEquals(emptyList<Prompt>(), shown)
        }
    }

    @Test
    fun withConfirmationAClosesIsShownAndNothingIsClosedYet() {
        closes.forEach { (prompt, call) ->
            val actions = RecordingActions()
            val shown = mutableListOf<Prompt>()
            askOrClose(prompt, confirm = true, actions) { shown += it }
            assertEquals(listOf(prompt), shown)
            assertEquals(emptyList<String>(), actions.calls)
            // Confirming the dialog does what the direct close does.
            prompt.closeAction(actions)?.invoke()
            assertEquals(listOf(call), actions.calls)
        }
    }

    @Test
    fun renamingAlwaysShowsItsDialog() {
        listOf(Prompt.RenameSpace(space), Prompt.RenameTab("s1", tab)).forEach { prompt ->
            listOf(false, true).forEach { confirm ->
                val actions = RecordingActions()
                val shown = mutableListOf<Prompt>()
                askOrClose(prompt, confirm, actions) { shown += it }
                assertEquals(listOf(prompt), shown)
                assertEquals(emptyList<String>(), actions.calls)
            }
        }
    }
}
