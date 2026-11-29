package io.github.totocastaldi.herdrdesktop.panel

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import io.github.totocastaldi.herdrdesktop.AppContainer
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceManager
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceState
import kotlinx.coroutines.CancellationException

/** The configured machines with their status and the spaces of the connected ones, as the core keeps them. */
@Composable
fun rememberSpaceGroups(container: AppContainer): List<MachineGroup> {
    val machines by container.machines.machines.collectAsState()
    val statuses by container.connections.statuses.collectAsState()
    val states = machines.associate { m ->
        m.id to key(m.id) { container.workspaces.state(m.id).collectAsState().value }
    }
    return SpaceGroups.of(machines, statuses, states)
}

/**
 * Creates a space on [machineId] (REQ-WS-001) and returns its id once the core has it, so that the window can
 * show it; null when the core refused or the machine is not connected (the error is in the machine's state).
 */
suspend fun createSpaceOn(workspaces: WorkspaceManager, machineId: String): String? {
    val before = (workspaces.state(machineId).value as? WorkspaceState.Ready)?.workspace?.spaces.orEmpty()
        .map { it.id }.toSet()
    return try {
        workspaces.act(machineId) {
            val created = createSpace()
            created to created.workspace.spaces.firstOrNull { it.id !in before }?.id
        }
    } catch (e: CancellationException) {
        throw e
    } catch (
        @Suppress("TooGenericExceptionCaught", "SwallowedException") e: Exception
    ) {
        null
    }
}
