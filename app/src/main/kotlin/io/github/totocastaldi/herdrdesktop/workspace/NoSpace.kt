package io.github.totocastaldi.herdrdesktop.workspace

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.totocastaldi.herdrdesktop.R

/** Test tag of the message shown while the window shows no space. */
const val NO_SPACE_MESSAGE_TAG = "no-space-message"

/** Where Ctrl+Shift+N creates a space while the window shows none (REQ-WS-001). */
object NewSpaceTarget {
    /**
     * The machine of the last space shown, [lastShown], if it is among the [connected] ones, otherwise the first
     * connected machine in the saved order [machineIds]; null when none is connected.
     */
    fun choose(lastShown: String?, machineIds: List<String>, connected: Set<String>): String? =
        lastShown?.takeIf { it in connected && it in machineIds } ?: machineIds.firstOrNull { it in connected }
}

/** A message of the machine's screen, at its top left. */
@Composable
internal fun Message(text: String) {
    Box(Modifier.fillMaxSize().padding(24.dp)) { Text(text) }
}

/** A message of the machine's screen without tabs ready, with the status bar naming the machine below. */
@Composable
internal fun MachineMessage(text: String, machineName: String, links: WorkspaceLinks) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) { Message(text) }
        HorizontalDivider()
        StatusBar(machineName, null, links.status)
    }
}

/**
 * What the window shows at the right of the panel while it shows no space (REQ-WS-001): the message, centred,
 * and the status bar with the machine [machineName] (none when null) and the number of agents (REQ-WS-005);
 * [overlay] goes over the message (an agent in peek).
 */
@Composable
fun NoSpaceContent(machineName: String?, status: StatusLink, overlay: @Composable BoxScope.() -> Unit = {}) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Text(
                    stringResource(R.string.no_space_open),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp).testTag(NO_SPACE_MESSAGE_TAG)
                )
                overlay()
            }
            HorizontalDivider()
            StatusBar(machineName, null, status)
        }
    }
}
