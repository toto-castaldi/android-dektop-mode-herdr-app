package io.github.totocastaldi.herdrdesktop.coreclient.agents

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Terminals of one core as seen by an `events.subscribe` subscriber: the snapshot and every event applied in
 * order (`schema/README.md` of herdr-core, section Events). Terminals of machines added to that core are in it
 * too, addressed as `machine/t7`. [spaces] are the ids of the spaces in the app's document of the machine whose
 * core this is: only terminals of those spaces, and their workers, are the app's agents of that machine.
 */
data class AgentSnapshot(val seq: Long, val records: Map<String, AgentRecord>, val spaces: Set<String> = emptySet()) {
    /** The app's agents (see [isOwn]), in the core's order; the desktop app's are left out (REQ-AGT-001). */
    val agents: List<AgentRecord> get() = records.values.filter { it.isAgent && isOwn(it) }

    /**
     * True when [record] belongs to a space of the app's document of this machine (its app's space label is
     * one of [spaces]) or is a worker started, directly or through other workers, by such a terminal. A
     * terminal of an added machine labelled with a space of that machine's own document is not this
     * machine's: it is that machine's agent (BUG-006).
     */
    fun isOwn(record: AgentRecord): Boolean {
        val visited = mutableSetOf<String>()
        var current: AgentRecord? = record
        while (current != null && visited.add(current.address)) {
            if (current.labels[AgentRecord.APP_SPACE_LABEL] in spaces) return true
            current = current.parent?.let { records[it] }
        }
        return false
    }

    /** Applies one notification of the subscription channel; anything unknown leaves the snapshot as it is. */
    fun apply(notification: JsonObject): AgentSnapshot {
        val params = notification["params"] as? JsonObject ?: return this
        return when (notification.string("method")) {
            "missed" -> from(params).copy(spaces = spaces)
            "event" -> event(params)
            else -> this
        }
    }

    private fun event(params: JsonObject): AgentSnapshot {
        val seq = params["seq"].long()
        if (seq == null || seq <= this.seq) return this
        val data = params["data"] as? JsonObject ?: JsonObject(emptyMap())
        val changed = records(params.string("type"), params.string("terminal"), data) ?: records
        return AgentSnapshot(seq, changed, spaces)
    }

    /** The records after an event; null when it changes nothing the sidebar shows. */
    private fun records(type: String?, address: String?, data: JsonObject): Map<String, AgentRecord>? {
        val current = address?.let { records[it] }
        return when (type) {
            "created", "restarted" -> AgentRecord.from(data)?.let { records + (it.address to it) }
            "removed" -> address?.let { records - it }
            "labels" -> labels(address, current, data)
            else -> current?.let { change(type, it, data) }?.let { records + (it.address to it) }
        }
    }

    /** The record after an event of [type] about it; null when the event does not concern the sidebar. */
    private fun change(type: String?, current: AgentRecord, data: JsonObject): AgentRecord? = when (type) {
        "finished" -> current.copy(live = false, status = null)
        "status" -> current.withStatus(data)
        "turn" -> data["turn"].long()?.let { current.copy(turn = it) }
        "title" -> data.string("title")?.let { current.copy(title = it) }
        else -> null
    }

    private fun labels(address: String?, current: AgentRecord?, data: JsonObject): Map<String, AgentRecord>? {
        val added = (data["record"] as? JsonObject)?.let(AgentRecord::from)
        val record = (added ?: current) ?: return null
        val labels = data["labels"]?.let(AgentRecord::labelsOf) ?: record.labels
        return records + ((address ?: record.address) to record.copy(labels = labels))
    }

    /** The snapshot with the core's `status_ms` of [address] read again from its [record] (`terminal.get`). */
    fun withStatusMs(address: String, record: JsonObject): AgentSnapshot {
        val current = records[address] ?: return this
        return copy(records = records + (address to current.withStatusMs(record)))
    }

    companion object {
        val EMPTY = AgentSnapshot(0, emptyMap())

        /** From the result of `events.subscribe` or the params of `missed`: `seq` and the terminals. */
        fun from(o: JsonObject): AgentSnapshot {
            val terminals = (o["terminals"] as? JsonArray).orEmpty()
                .mapNotNull { (it as? JsonObject)?.let(AgentRecord::from) }
            return AgentSnapshot(o["seq"].long() ?: 0, terminals.associateBy { it.address })
        }

        /** The terminal of a `status` event notification, null for any other notification. */
        fun statusEventTerminal(notification: JsonObject): String? {
            val params = notification["params"] as? JsonObject ?: return null
            val isStatus = notification.string("method") == "event" && params.string("type") == "status"
            return if (isStatus) params.string("terminal") else null
        }

        internal fun channelOf(result: JsonElement): Int? = (result as? JsonObject)?.get("channel").long()?.toInt()
    }
}
