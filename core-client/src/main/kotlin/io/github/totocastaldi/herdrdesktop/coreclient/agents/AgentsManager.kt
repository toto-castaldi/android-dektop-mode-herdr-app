package io.github.totocastaldi.herdrdesktop.coreclient.agents

import io.github.totocastaldi.herdrdesktop.coreclient.connection.CoreRpc
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** One agent as the sidebar shows it. */
data class AgentView(
    val machineId: String,
    val address: String,
    val name: String,
    val state: AgentState,
    val message: String,
    val parent: String?,
    /** When the shown state began, in the core's epoch milliseconds ([AgentRecord.since]); null when unknown. */
    val since: Long? = null
)

/** The app's space and tab labels of a terminal, null when missing. */
data class Placement(val spaceId: String?, val tabId: String?)

/**
 * Agents of the app's spaces on every connected machine (REQ-AGT-001): for each session it subscribes to
 * the core's events, keeps the snapshot up to date and takes a fresh one at every new session. The shown
 * state is always the core's: looking at an agent writes `herdr.seen` on the core, and the label coming back
 * turns Done into Idle. [spaces] gives, by machine id, the ids of the spaces in the app's document of that machine
 * ([WorkspaceManager.spaceIds]): only their terminals and workers are the app's agents of the machine, so a
 * terminal of a machine added to another core is not shown again under that core (BUG-006).
 */
class AgentsManager(
    private val sessions: StateFlow<Map<String, CoreRpc>>,
    private val spaces: Flow<Map<String, Set<String>>>,
    private val scope: CoroutineScope
) {
    private val snapshotsState = MutableStateFlow<Map<String, AgentSnapshot>>(emptyMap())

    /** The last [spaces] received, by machine id. */
    private var spaceIds: Map<String, Set<String>> = emptyMap()

    /** By machine id, every terminal of its core with its labels, as the events keep it (agents' commands). */
    val snapshots: StateFlow<Map<String, AgentSnapshot>> = snapshotsState.asStateFlow()
    private val followers = mutableMapOf<String, Pair<CoreRpc, Job>>()

    /** Per machine and viewer (one per window), the terminals on screen. */
    private val looking = mutableMapOf<String, MutableMap<Any, Set<String>>>()

    /** Per machine and address, the turn already written while the agent stays on screen. */
    private val written = mutableMapOf<String, MutableMap<String, Long>>()
    private val agentsState = MutableStateFlow<Map<String, List<AgentView>>>(emptyMap())

    /** Agents by machine id, in the core's order; a machine without a session has none. */
    val agents: StateFlow<Map<String, List<AgentView>>> = agentsState.asStateFlow()

    private val placementsState = MutableStateFlow<Map<String, Map<String, Placement>>>(emptyMap())

    /**
     * By machine id, the app's space and tab labels of every live terminal (REQ-WS-003): they change when an
     * agent starts a terminal in a space of the app or takes one out of it, so that the spaces can follow.
     */
    val placements: StateFlow<Map<String, Map<String, Placement>>> = placementsState.asStateFlow()

    init {
        scope.launch { sessions.collect(::onSessions) }
        // A machine whose document's spaces changed publishes its snapshot again with them.
        scope.launch {
            spaces.collect { current ->
                synchronized(snapshotsState) {
                    val previous = spaceIds
                    spaceIds = current
                    (previous.keys + current.keys).filter { previous[it] != current[it] }
                        .forEach { id -> snapshots.value[id]?.let { publish(id, it) } }
                }
            }
        }
    }

    /**
     * The agents of [machineId] that [viewer] (one window) really shows to the user (window in the foreground,
     * pane on screen); an empty set when it shows nothing. A terminal is looked at while at least one viewer
     * shows it, and each of them gets `herdr.seen` raised to its turn, once per turn.
     */
    fun setLooking(machineId: String, addresses: Set<String>, viewer: Any = Unit) {
        synchronized(looking) {
            val viewers = looking.getOrPut(machineId) { mutableMapOf() }
            if (addresses.isEmpty()) viewers.remove(viewer) else viewers[viewer] = addresses
            if (viewers.isEmpty()) looking.remove(machineId)
            written[machineId]?.keys?.retainAll(lookedAt(machineId))
        }
        markSeen(machineId)
    }

    private fun onSessions(current: Map<String, CoreRpc>) {
        synchronized(followers) {
            (followers.keys - current.keys).forEach { id ->
                followers.remove(id)?.second?.cancel()
                publish(id, null)
            }
            current.forEach { (id, rpc) ->
                if (followers[id]?.first !== rpc) {
                    followers[id]?.second?.cancel()
                    followers[id] = rpc to scope.launch { follow(id, rpc) }
                }
            }
        }
    }

    private suspend fun follow(machineId: String, rpc: CoreRpc) {
        try {
            val result = rpc.call("events.subscribe", JsonObject(emptyMap()))
            var snapshot = AgentSnapshot.from(result as JsonObject)
            publish(machineId, snapshot)
            val channel = AgentSnapshot.channelOf(result) ?: return
            rpc.lines(channel).collect { line ->
                val message = runCatching { Json.parseToJsonElement(line) as? JsonObject }.getOrNull()
                    ?: return@collect
                snapshot = withCoreTime(rpc, snapshot.apply(message), message)
                if (sessions.value[machineId] === rpc) publish(machineId, snapshot)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (
            @Suppress("TooGenericExceptionCaught", "SwallowedException") e: Exception
        ) {
            // RPC error or dropped session: the next session subscribes again.
        }
        // Without a subscription the agents of this session are no longer known.
        if (sessions.value[machineId] === rpc) publish(machineId, null)
    }

    /**
     * After a `status` event that changed the state of [notification]'s terminal, reads the terminal again
     * (`terminal.get`) for the core's `status_ms`, which the event does not carry; on failure the time stays
     * unknown.
     */
    private suspend fun withCoreTime(rpc: CoreRpc, snapshot: AgentSnapshot, notification: JsonObject): AgentSnapshot {
        val address = AgentSnapshot.statusEventTerminal(notification)
            ?.takeIf { snapshot.records[it]?.timeMissing == true } ?: return snapshot
        return try {
            val record = rpc.call("terminal.get", buildJsonObject { put("terminal", address) }) as? JsonObject
            record?.let { snapshot.withStatusMs(address, it) } ?: snapshot
        } catch (e: CancellationException) {
            throw e
        } catch (
            @Suppress("TooGenericExceptionCaught", "SwallowedException") e: Exception
        ) {
            snapshot
        }
    }

    private fun publish(machineId: String, received: AgentSnapshot?) {
        synchronized(snapshotsState) {
            val snapshot = received?.copy(spaces = spaceIds[machineId].orEmpty())
            snapshotsState.update { if (snapshot == null) it - machineId else it + (machineId to snapshot) }
            agentsState.update { all ->
                if (snapshot == null) {
                    all - machineId
                } else {
                    all + (machineId to snapshot.agents.map { it.view(machineId) })
                }
            }
            placementsState.update { all ->
                if (snapshot == null) all - machineId else all + (machineId to snapshot.placements())
            }
        }
        markSeen(machineId)
    }

    private fun AgentSnapshot.placements(): Map<String, Placement> = records.values.filter { it.live }
        .associate {
            it.address to
                Placement(it.labels[AgentRecord.APP_SPACE_LABEL], it.labels[AgentRecord.APP_TAB_LABEL])
        }

    /** Writes `herdr.seen=<turn>` for the agents on screen whose label is missing or lower, once per turn. */
    private fun markSeen(machineId: String) {
        val rpc = sessions.value[machineId] ?: return
        val snapshot = snapshots.value[machineId] ?: return
        val due = synchronized(looking) {
            val done = written.getOrPut(machineId) { mutableMapOf() }
            lookedAt(machineId).mapNotNull { snapshot.records[it] }.filter { record ->
                val seen = record.seen
                // Only the app's agents: the desktop app's are never marked as seen from here.
                record.isAgent && snapshot.isOwn(record) && (seen == null || record.turn > seen) &&
                    done[record.address] != record.turn
            }.onEach { done[it.address] = it.turn }
        }
        due.forEach { record -> scope.launch { writeSeen(machineId, rpc, record) } }
    }

    /** The terminals of [machineId] shown by at least one viewer; called holding the `looking` lock. */
    private fun lookedAt(machineId: String): Set<String> = looking[machineId]?.values?.flatten()?.toSet().orEmpty()

    private suspend fun writeSeen(machineId: String, rpc: CoreRpc, record: AgentRecord) {
        val params = buildJsonObject {
            put("terminal", record.address)
            putJsonObject("labels") { put(AgentRecord.SEEN_LABEL, record.turn.toString()) }
        }
        try {
            rpc.call("terminal.label", params)
        } catch (e: CancellationException) {
            throw e
        } catch (
            @Suppress("TooGenericExceptionCaught", "SwallowedException") e: Exception
        ) {
            // Not written: allow another try at the next update while it stays on screen.
            synchronized(looking) {
                written[machineId]?.let { if (it[record.address] == record.turn) it.remove(record.address) }
            }
        }
    }

    private fun AgentRecord.view(machineId: String) =
        AgentView(machineId, address, displayName, state, message, parent, since)
}
