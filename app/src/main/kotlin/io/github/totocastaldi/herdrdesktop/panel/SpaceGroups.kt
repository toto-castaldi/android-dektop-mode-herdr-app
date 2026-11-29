package io.github.totocastaldi.herdrdesktop.panel

import io.github.totocastaldi.herdrdesktop.coreclient.connection.MachineStatus
import io.github.totocastaldi.herdrdesktop.coreclient.machine.Machine
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.Space
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceNames
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.WorkspaceState

/** A space as the panel lists it: its position on its machine and the name shown (REQ-WS-001). */
data class SpaceItem(val space: Space, val index: Int, val label: String)

/**
 * A machine of the Spaces section with its status; [spaces] are the app's spaces read from its core, empty
 * until it is connected and they are read. [canCreate] tells whether a new space can be created on it now.
 */
data class MachineGroup(
    val machine: Machine,
    val status: MachineStatus,
    val spaces: List<SpaceItem>,
    val canCreate: Boolean
)

/** Groups the spaces of every configured machine under it, in the order of the machines (REQ-WS-004). */
object SpaceGroups {
    fun of(
        machines: List<Machine>,
        statuses: Map<String, MachineStatus>,
        states: Map<String, WorkspaceState>
    ): List<MachineGroup> = machines.map { machine ->
        val status = statuses[machine.id] ?: MachineStatus.Disconnected
        val ready = (states[machine.id] as? WorkspaceState.Ready)?.takeIf { status is MachineStatus.Connected }
        val spaces = ready?.let { r ->
            r.workspace.spaces.mapIndexed { index, space ->
                SpaceItem(space, index, WorkspaceNames.displayName(space, r::cwdOf) ?: "${index + 1}")
            }
        }.orEmpty()
        MachineGroup(machine, status, spaces, canCreate = ready != null)
    }
}
