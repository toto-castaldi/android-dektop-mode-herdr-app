package io.github.totocastaldi.herdrdesktop.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.totocastaldi.herdrdesktop.R

/** Test tag of the "Confirm before closing spaces, tabs and panes" switch. */
const val CONFIRM_CLOSE_TAG = "confirm-close"

/** The General section of the settings window (REQ-WS-004). */
@Composable
fun GeneralScreen(confirmation: CloseConfirmation) {
    val confirm by confirmation.enabled.collectAsState()
    Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.general_title), style = MaterialTheme.typography.headlineMedium)
        Row(
            Modifier.fillMaxWidth().toggleable(confirm, role = Role.Switch, onValueChange = confirmation::set)
                .testTag(CONFIRM_CLOSE_TAG),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.confirm_close), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.confirm_close_text), style = MaterialTheme.typography.bodyMedium)
            }
            Switch(checked = confirm, onCheckedChange = null)
        }
    }
}
