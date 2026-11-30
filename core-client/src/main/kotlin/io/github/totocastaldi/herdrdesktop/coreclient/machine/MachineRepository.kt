package io.github.totocastaldi.herdrdesktop.coreclient.machine

import io.github.totocastaldi.herdrdesktop.coreclient.hostkey.HostKey
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Persistence of the "Use this device" option, a local preference of the app (REQ-CONN-002). */
interface LocalMachineOption {
    fun load(): Boolean

    fun save(enabled: Boolean)
}

/** The option kept only in memory: disabled, as at the first start. */
class MemoryLocalMachineOption(private var enabled: Boolean = false) : LocalMachineOption {
    override fun load() = enabled

    override fun save(enabled: Boolean) {
        this.enabled = enabled
    }
}

/**
 * The saved machines, kept in memory and written to [store] on every change. The local machine
 * ([LocalMachine]) stays saved, with its confirmed host key, but [machines] and [get] show it only while the
 * "Use this device" option ([option]) is enabled (REQ-CONN-002).
 */
class MachineRepository(
    private val store: MachineStore,
    private val option: LocalMachineOption = MemoryLocalMachineOption(true),
    private val newId: () -> String = { UUID.randomUUID().toString() }
) {
    private val state = MutableStateFlow(store.load())
    private val enabled = MutableStateFlow(option.load())
    private val visible = MutableStateFlow(shown(state.value, enabled.value))

    /** The machines the app uses: all the saved ones, without the local machine while its option is disabled. */
    val machines: StateFlow<List<Machine>> = visible.asStateFlow()

    /** Whether the "Use this device" option is enabled. */
    val localEnabled: StateFlow<Boolean> = enabled.asStateFlow()

    fun get(id: String): Machine? = visible.value.firstOrNull { it.id == id }

    /** Enables or disables the local machine, saving the option; the local machine's data are kept. */
    fun setLocalEnabled(value: Boolean) {
        synchronized(state) {
            if (enabled.value == value) return
            option.save(value)
            enabled.value = value
            visible.value = shown(state.value, value)
        }
    }

    fun add(name: String, host: String, port: Int, user: String, auth: MachineAuth): Machine {
        val machine = Machine(newId(), name.trim(), host.trim(), port, user.trim(), auth)
        change { it + machine }
        return machine
    }

    /**
     * Replaces the machine with the same id by [changed], trimming its fields. The confirmed host
     * key is kept only if host and port are unchanged; it is never set through this method.
     */
    fun update(changed: Machine) {
        require(!changed.isLocal) { "The local machine is not editable" }
        change { list ->
            list.map { old ->
                if (old.id != changed.id) {
                    old
                } else {
                    val updated = changed.copy(
                        name = changed.name.trim(),
                        host = changed.host.trim(),
                        user = changed.user.trim()
                    )
                    val sameEndpoint = old.host == updated.host && old.port == updated.port
                    updated.copy(hostKey = old.hostKey.takeIf { sameEndpoint })
                }
            }
        }
    }

    fun confirmHostKey(id: String, key: HostKey) = change { list ->
        list.map { if (it.id == id) it.copy(hostKey = key) else it }
    }

    /**
     * Adds the predefined local machine ([LocalMachine]) at the top of the list if it is missing; otherwise
     * gives it [name], the app's text for it, since the user cannot rename it (REQ-NFR-005).
     */
    fun ensureLocal(name: String) {
        val local = state.value.firstOrNull { it.isLocal }
        when {
            local == null -> change { listOf(LocalMachine.create(name)) + it }
            local.name != name -> change { list -> list.map { if (it.isLocal) it.copy(name = name) else it } }
        }
    }

    /** Forgets the confirmed host key of the local machine, after the user reset the Linux Terminal VM. */
    fun resetLocalHostKey() = change { list -> list.map { if (it.isLocal) it.copy(hostKey = null) else it } }

    /** Removes a machine; the predefined local machine cannot be removed. */
    fun remove(id: String) {
        require(id != LocalMachine.ID) { "The local machine cannot be removed" }
        change { list -> list.filterNot { it.id == id } }
    }

    private fun change(transform: (List<Machine>) -> List<Machine>) {
        synchronized(state) {
            state.update { old -> transform(old).also { store.save(it) } }
            visible.value = shown(state.value, enabled.value)
        }
    }

    private fun shown(all: List<Machine>, localEnabled: Boolean) =
        if (localEnabled) all else all.filterNot { it.isLocal }
}
