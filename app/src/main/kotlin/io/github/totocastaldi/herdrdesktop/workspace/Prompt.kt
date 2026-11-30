package io.github.totocastaldi.herdrdesktop.workspace

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.totocastaldi.herdrdesktop.R
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Space
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Tab

/** Pending dialog: rename, or confirm closing (which ends terminals on the core). */
internal sealed interface Prompt {
    data class RenameSpace(val space: Space) : Prompt

    data class RenameTab(val spaceId: String, val tab: Tab) : Prompt

    data class CloseSpace(val space: Space, val label: String) : Prompt

    data class CloseTab(val spaceId: String, val tab: Tab, val label: String) : Prompt

    data class ClosePane(val spaceId: String, val tabId: String, val paneId: String, val label: String) : Prompt
}

/**
 * Whether closing a space, a tab or a pane asks for confirmation first (the option of the General section of the
 * settings, REQ-WS-001); off when nothing provides it, as in the app until the user enables it.
 */
val LocalConfirmClose = compositionLocalOf { false }

/** What closing [this] does on the core, or null if it is not a close. */
internal fun Prompt.closeAction(actions: WorkspaceActions): (() -> Unit)? = when (this) {
    is Prompt.CloseSpace -> { -> actions.closeSpace(space.id) }
    is Prompt.CloseTab -> { -> actions.closeTab(spaceId, tab.id) }
    is Prompt.ClosePane -> { -> actions.closePane(spaceId, tabId, paneId) }
    is Prompt.RenameSpace, is Prompt.RenameTab -> null
}

/**
 * Asks [prompt]: with [confirm] off a close runs at once, with the same effect on the core as a confirmed one;
 * every other prompt, and every close with [confirm] on, is [show]n as a dialog.
 */
internal fun askOrClose(prompt: Prompt, confirm: Boolean, actions: WorkspaceActions, show: (Prompt) -> Unit) {
    val close = if (confirm) null else prompt.closeAction(actions)
    if (close != null) close() else show(prompt)
}

@Composable
internal fun PromptDialog(prompt: Prompt, actions: WorkspaceActions, dismiss: () -> Unit) {
    when (prompt) {
        is Prompt.RenameSpace -> RenameDialog(prompt.space.name, dismiss) {
            actions.renameSpace(prompt.space.id, it)
        }

        is Prompt.RenameTab -> RenameDialog(prompt.tab.name, dismiss) {
            actions.renameTab(prompt.spaceId, prompt.tab.id, it)
        }

        is Prompt.CloseSpace -> ConfirmDialog(
            stringResource(R.string.workspace_close_space_title, prompt.label),
            stringResource(R.string.workspace_close_space_text),
            dismiss,
            prompt.closeAction(actions)
        )

        is Prompt.CloseTab -> ConfirmDialog(
            stringResource(R.string.workspace_close_tab_title, prompt.label),
            stringResource(R.string.workspace_close_tab_text),
            dismiss,
            prompt.closeAction(actions)
        )

        is Prompt.ClosePane -> ConfirmDialog(
            stringResource(R.string.pane_close_title, prompt.label),
            stringResource(R.string.pane_close_text),
            dismiss,
            prompt.closeAction(actions)
        )
    }
}

@Composable
private fun RenameDialog(current: String, dismiss: () -> Unit, onRename: (String) -> Unit) {
    var name by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.workspace_rename)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.field_name)) },
                supportingText = { Text(stringResource(R.string.workspace_rename_hint)) },
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(onClick = {
                onRename(name)
                dismiss()
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
private fun ConfirmDialog(title: String, text: String, dismiss: () -> Unit, onConfirm: (() -> Unit)?) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = {
                onConfirm?.invoke()
                dismiss()
            }) { Text(stringResource(R.string.workspace_close)) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
