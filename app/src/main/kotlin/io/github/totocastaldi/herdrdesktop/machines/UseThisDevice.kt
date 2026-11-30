package io.github.totocastaldi.herdrdesktop.machines

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import io.github.totocastaldi.herdrdesktop.R

/** Test tag of the "Use this device" switch. */
const val USE_THIS_DEVICE_TAG = "use-this-device"

/** The "Use this device" option (REQ-CONN-002): whether the core in the Linux Terminal is a machine. */
@Composable
internal fun UseThisDevice(enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(enabled, role = Role.Switch, onValueChange = onChange)
            .testTag(USE_THIS_DEVICE_TAG),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.use_this_device), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.use_this_device_text), style = MaterialTheme.typography.bodyMedium)
        }
        Switch(checked = enabled, onCheckedChange = null)
    }
}
