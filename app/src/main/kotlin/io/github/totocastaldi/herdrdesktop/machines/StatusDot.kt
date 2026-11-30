package io.github.totocastaldi.herdrdesktop.machines

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.totocastaldi.herdrdesktop.R
import io.github.totocastaldi.herdrdesktop.coreclient.connection.MachineStatus

/** Whether the connection dot of a machine is green (connected to its core) or grey (any other status). */
enum class ConnectionDot { CONNECTED, NOT_CONNECTED }

/** The dot of [status] (REQ-WS-004): green only when the app is connected to the core, with or without update. */
fun connectionDot(status: MachineStatus): ConnectionDot =
    if (status is MachineStatus.Connected) ConnectionDot.CONNECTED else ConnectionDot.NOT_CONNECTED

/** The app theme's colour of a connected machine; the not connected one is the theme's `outline`. */
@Immutable
data class ConnectionColors(val connected: Color)

/** Colours of the connection dot, part of the app theme alongside `MaterialTheme`. */
val LocalConnectionColors = staticCompositionLocalOf { ConnectionColors(connected = Color(CONNECTED_GREEN)) }

/** Test tag of the connection dot of machine [id] in the Machines section of Settings. */
fun machineDotTag(id: String) = "machine-dot-$id"

/** The small circle that tells whether the app is connected to the core of a machine, read out as such. */
@Composable
fun StatusDot(status: MachineStatus, modifier: Modifier = Modifier) {
    val dot = connectionDot(status)
    val label = stringResource(
        if (dot == ConnectionDot.CONNECTED) R.string.status_dot_connected else R.string.status_dot_not_connected
    )
    val color = if (dot == ConnectionDot.CONNECTED) {
        LocalConnectionColors.current.connected
    } else {
        MaterialTheme.colorScheme.outline
    }
    Box(modifier.size(DOT_SIZE).background(color, CircleShape).semantics { contentDescription = label })
}

private val DOT_SIZE = 8.dp

/** Green of a connected machine, close to the one of the Herdr desktop app. */
private const val CONNECTED_GREEN = 0xFF3FB950
