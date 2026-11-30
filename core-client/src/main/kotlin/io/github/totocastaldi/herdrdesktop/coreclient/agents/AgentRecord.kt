package io.github.totocastaldi.herdrdesktop.coreclient.agents

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull

/**
 * The facts of a core terminal the agents sidebar needs, from a `Terminal` record of `events.subscribe` and
 * kept up to date by its events ([AgentSnapshot]).
 */
data class AgentRecord(
    val address: String,
    val name: String? = null,
    val title: String = "",
    val parent: String? = null,
    val live: Boolean = true,
    val reported: Boolean = false,
    val status: String? = null,
    val app: String? = null,
    val message: String = "",
    val turn: Long = 0,
    val labels: Map<String, String> = emptyMap(),
    val statusMs: Long? = null,
    val createdMs: Long? = null
) {
    /**
     * A live terminal whose program reports a status now, or a worker started by another terminal (`hc run`).
     * `reported` stays true after the reporting program exits and the core clears the status (the shell is
     * back in the foreground), so it does not make an agent on its own.
     */
    val isAgent: Boolean get() = live && (status != null || parent != null)

    /** Last turn a person looked at, on any client; null when the label is missing (not 0). */
    val seen: Long? get() = labels[SEEN_LABEL]?.toLongOrNull()

    val state: AgentState get() = AgentState.of(status, turn, seen)

    /**
     * When the shown state began, in the core's epoch milliseconds: the core's `status_ms` (last change of the
     * reported state, also when the core cleared it because the reporting program ended) for a terminal that
     * ever reported, else its `created_ms`; null while not known yet (a `status` event changed the state and
     * the core's time is still to be read).
     */
    val since: Long? get() = statusMs ?: createdMs.takeIf { !reported }

    /** True while a reported state is shown without the core's time of its change. */
    val timeMissing: Boolean get() = live && reported && statusMs == null

    /** Terminal name, else the reporting program, else the title, else the address. */
    val displayName: String get() = name?.takeIf { it.isNotBlank() } ?: app ?: title.ifBlank { address }

    /**
     * Applies a `status` event: the root record (null when cleared) and whether it ever reported. The event has
     * no `status_ms`: the time of the change is kept while the state stays the same (only the message changed),
     * otherwise it is unknown until read from the core ([withStatusMs]).
     */
    fun withStatus(data: JsonObject): AgentRecord {
        val root = data["status"] as? JsonObject
        val state = root?.string("state")
        return copy(
            status = state,
            statusMs = data["status_ms"].long() ?: statusMs.takeIf { state == status },
            app = root?.string("app")?.takeIf { it.isNotBlank() },
            message = root?.string("msg").orEmpty(),
            reported = data["reported"].bool() ?: reported
        )
    }

    /** The core's `status_ms` read again for this terminal, if it is about the same reported state. */
    fun withStatusMs(record: JsonObject): AgentRecord {
        val root = record["status"] as? JsonObject
        val ms = record["status_ms"].long() ?: return this
        return if (root?.string("state") == status) copy(statusMs = ms) else this
    }

    companion object {
        /** Label shared by the Herdr clients: the last turn a person looked at. */
        const val SEEN_LABEL = "herdr.seen"

        /** The app's space label, the same as `CoreTerminals.SPACE_LABEL`. */
        const val APP_SPACE_LABEL = "herdr-desktop-android.space"

        /** The app's tab label, the same as `CoreTerminals.TAB_LABEL`. */
        const val APP_TAB_LABEL = "herdr-desktop-android.tab"

        fun from(o: JsonObject): AgentRecord? {
            val address = o.string("address") ?: return null
            val base = AgentRecord(
                address = address,
                name = o.string("name"),
                title = o.string("title").orEmpty(),
                parent = o.string("parent"),
                live = o.string("state").let { it == null || it == "live" },
                turn = o["turn"].long() ?: 0,
                labels = labelsOf(o["labels"]),
                createdMs = o["created_ms"].long()
            )
            return base.withStatus(o)
        }

        fun labelsOf(value: JsonElement?): Map<String, String> = (value as? JsonObject).orEmpty()
            .mapNotNull { (k, v) -> (v as? JsonPrimitive)?.let { k to it.content } }.toMap()
    }
}

internal fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

internal fun JsonElement?.long(): Long? = (this as? JsonPrimitive)?.longOrNull

private fun JsonElement?.bool(): Boolean? = (this as? JsonPrimitive)?.booleanOrNull
