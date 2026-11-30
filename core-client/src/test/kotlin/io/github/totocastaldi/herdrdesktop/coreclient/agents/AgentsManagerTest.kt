package io.github.totocastaldi.herdrdesktop.coreclient.agents

import io.github.totocastaldi.herdrdesktop.coreclient.agents.AgentEventsJson.snapshot
import io.github.totocastaldi.herdrdesktop.coreclient.agents.AgentEventsJson.status
import io.github.totocastaldi.herdrdesktop.coreclient.agents.AgentEventsJson.terminal
import io.github.totocastaldi.herdrdesktop.coreclient.agents.AgentEventsJson.turn
import io.github.totocastaldi.herdrdesktop.coreclient.connection.CoreRpc
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A core that answers `events.subscribe` and turns `terminal.label` into a `labels` event, like herdr-core. */
private class EventsCore(private val snapshot: String) : CoreRpc {
    val events = Channel<String>(Channel.UNLIMITED)
    val calls = mutableListOf<String>()
    val labelWrites = mutableListOf<Pair<String, String>>()

    /** What `terminal.get` answers, by address: the record the core holds now. */
    val records = mutableMapOf<String, String>()

    // Above the seqs the tests emit by hand.
    var seq = 1000L

    override suspend fun call(method: String, params: JsonObject?): JsonElement {
        calls += method
        return when (method) {
            "events.subscribe" -> Json.parseToJsonElement(snapshot)

            "terminal.label" -> {
                val terminal = params!!.getValue("terminal").jsonPrimitive.content
                val seen = params.getValue("labels").jsonObject.getValue("herdr.seen").jsonPrimitive.content
                labelWrites += terminal to seen
                emit(AgentEventsJson.labels(++seq, terminal, seen.toLong()))
                JsonObject(emptyMap())
            }

            "terminal.get" -> {
                val terminal = params!!.getValue("terminal").jsonPrimitive.content
                Json.parseToJsonElement(records[terminal] ?: error("no terminal $terminal"))
            }

            else -> error("unexpected $method")
        }
    }

    override fun lines(channel: Int): Flow<String> = events.receiveAsFlow()

    fun emit(line: String) {
        events.trySend(line)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AgentsManagerTest {
    private val sessions = MutableStateFlow<Map<String, CoreRpc>>(emptyMap())
    private val spaces = MutableStateFlow(mapOf("m1" to setOf(AgentEventsJson.SPACE)))
    private val core = EventsCore(
        snapshot(100, terminal("t1", status = "working", turn = 1, seen = 1), terminal("t2", parent = "t1"))
    )

    private fun AgentsManager.stateOf(address: String, machine: String = "m1") =
        agents.value.getValue(machine).first { it.address == address }.state

    @Test
    fun `placements follow the app's space labels of the live terminals, also of terminals that are not agents`() =
        runTest {
            val manager = AgentsManager(sessions, spaces, backgroundScope)
            sessions.value = mapOf("m1" to core)
            runCurrent()
            val placed = Placement(AgentEventsJson.SPACE, null)
            assertEquals(mapOf("t1" to placed, "t2" to placed), manager.placements.value.getValue("m1"))

            core.emit(AgentEventsJson.labels(101, "t2", 0, space = null))
            core.emit(AgentEventsJson.event(102, "created", "t3", terminal("t3", space = "sp9")))
            runCurrent()

            assertEquals(
                mapOf("t1" to placed, "t2" to Placement(null, null), "t3" to Placement("sp9", null)),
                manager.placements.value.getValue("m1")
            )
            sessions.value = emptyMap()
            runCurrent()
            assertTrue(manager.placements.value.isEmpty())
        }

    @Test
    fun `agents come from the subscription and update without reloading`() = runTest {
        val manager = AgentsManager(sessions, spaces, backgroundScope)
        sessions.value = mapOf("m1" to core)
        runCurrent()
        assertEquals(listOf("t1", "t2"), manager.agents.value.getValue("m1").map { it.address })

        core.emit(status(101, "t1", "blocked"))
        runCurrent()
        assertEquals(AgentState.BLOCKED, manager.stateOf("t1"))
        core.emit(status(102, "t1", "done"))
        core.emit(turn(103, "t1", 2))
        runCurrent()

        assertEquals(AgentState.DONE, manager.stateOf("t1"))
        // Only the state's change time is read again (terminal.get), never the whole snapshot.
        assertEquals(listOf("events.subscribe", "terminal.get", "terminal.get"), core.calls)
    }

    @Test
    fun `the time of the shown state is the core's, read again after a change of state`() = runTest {
        val timed = EventsCore(
            snapshot(
                100,
                terminal("t1", status = "working", turn = 1, seen = 1, statusMs = 5_000, createdMs = 1_000),
                terminal("t2", parent = "t1", createdMs = 2_000)
            )
        )
        val manager = AgentsManager(sessions, spaces, backgroundScope)
        sessions.value = mapOf("m1" to timed)
        runCurrent()
        fun since(address: String) = manager.agents.value.getValue("m1").first { it.address == address }.since
        // A reported state: since its change; no reported state: since the terminal started.
        assertEquals(5_000L, since("t1"))
        assertEquals(2_000L, since("t2"))

        timed.records["t1"] = terminal("t1", status = "blocked", turn = 1, seen = 1, statusMs = 9_000)
        timed.emit(status(101, "t1", "blocked"))
        runCurrent()
        assertEquals(9_000L, since("t1"))

        // The same state again (a new message) keeps the time: nothing is read.
        timed.emit(status(102, "t1", "blocked"))
        runCurrent()
        assertEquals(9_000L, since("t1"))
        assertEquals(listOf("events.subscribe", "terminal.get"), timed.calls)

        // The program ends and the core clears the state: the terminal is a shell again, not an agent.
        timed.records["t1"] = """{"address":"t1","status":null,"reported":true,"status_ms":12000}"""
        timed.emit(status(103, "t1", null))
        runCurrent()
        assertEquals(listOf("t2"), manager.agents.value.getValue("m1").map { it.address })

        // A worker stays listed when its program clears the state: the clearing is the change, at the core's time.
        timed.records["t2"] = terminal("t2", parent = "t1", status = "working", statusMs = 13_000)
        timed.emit(status(104, "t2", "working"))
        runCurrent()
        assertEquals(13_000L, since("t2"))
        timed.records["t2"] = """{"address":"t2","parent":"t1","status":null,"reported":true,"status_ms":14000}"""
        timed.emit(status(105, "t2", null))
        runCurrent()
        assertEquals(14_000L, since("t2"))
        assertEquals(AgentState.IDLE, manager.stateOf("t2"))

        // The core cannot answer: the time stays unknown rather than guessed, and the agents keep updating.
        timed.records.remove("t1")
        timed.emit(status(106, "t1", "working"))
        runCurrent()
        assertEquals(null, since("t1"))
        assertEquals(AgentState.WORKING, manager.stateOf("t1"))
    }

    @Test
    fun `looking at a Done agent writes herdr seen on the core and it becomes Idle`() = runTest {
        val manager = AgentsManager(sessions, spaces, backgroundScope)
        sessions.value = mapOf("m1" to core)
        runCurrent()
        core.emit(status(101, "t1", "done"))
        core.emit(turn(102, "t1", 2))
        runCurrent()
        assertEquals(AgentState.DONE, manager.stateOf("t1"))

        manager.setLooking("m1", setOf("t1"))
        runCurrent()

        assertEquals(listOf("t1" to "2"), core.labelWrites)
        assertEquals(AgentState.IDLE, manager.stateOf("t1"))
    }

    @Test
    fun `while on screen the label is written once per turn, again after looking away and back`() = runTest {
        val manager = AgentsManager(sessions, spaces, backgroundScope)
        sessions.value = mapOf("m1" to core)
        runCurrent()
        manager.setLooking("m1", setOf("t1"))
        core.emit(status(101, "t1", "done"))
        core.emit(turn(102, "t1", 2))
        runCurrent()
        // Another client marks it unread: the screen does not overrule it.
        core.emit(AgentEventsJson.labels(2000, "t1", 1))
        core.seq = 2000
        runCurrent()
        assertEquals(AgentState.DONE, manager.stateOf("t1"))
        assertEquals(listOf("t1" to "2"), core.labelWrites)

        manager.setLooking("m1", emptySet())
        manager.setLooking("m1", setOf("t1"))
        runCurrent()

        assertEquals(listOf("t1" to "2", "t1" to "2"), core.labelWrites)
        assertEquals(AgentState.IDLE, manager.stateOf("t1"))
    }

    @Test
    fun `agents not on screen are left Done`() = runTest {
        val manager = AgentsManager(sessions, spaces, backgroundScope)
        sessions.value = mapOf("m1" to core)
        runCurrent()
        manager.setLooking("m1", setOf("t2"))
        core.emit(status(101, "t1", "done"))
        core.emit(turn(102, "t1", 2))
        runCurrent()

        // t2 is on screen without the label, so it joins with its turn; t1 is not touched.
        assertEquals(listOf("t2" to "0"), core.labelWrites)
        assertEquals(AgentState.DONE, manager.stateOf("t1"))
    }

    @Test
    fun `a machine without session has no agents and a new session subscribes again`() = runTest {
        val manager = AgentsManager(sessions, spaces, backgroundScope)
        sessions.value = mapOf("m1" to core)
        runCurrent()

        sessions.value = emptyMap()
        runCurrent()
        assertTrue(manager.agents.value.isEmpty())

        val again = EventsCore(snapshot(1, terminal("t1", status = "done", turn = 2, seen = 1)))
        sessions.value = mapOf("m1" to again)
        runCurrent()
        assertEquals(listOf("events.subscribe"), again.calls)
        assertEquals(AgentState.DONE, manager.stateOf("t1"))
    }

    @Test
    fun `the desktop app's agents are not shown and never marked as seen`() = runTest {
        val mixed = EventsCore(
            snapshot(
                1,
                terminal("t1", status = "done", turn = 2, seen = 1),
                terminal("t5", status = "done", turn = 2, seen = 1, space = null)
            )
        )
        val manager = AgentsManager(sessions, spaces, backgroundScope)
        sessions.value = mapOf("m1" to mixed)
        runCurrent()

        manager.setLooking("m1", setOf("t1", "t5"))
        runCurrent()

        assertEquals(listOf("t1"), manager.agents.value.getValue("m1").map { it.address })
        assertEquals(listOf("t1" to "2"), mixed.labelWrites)
    }

    @Test
    fun `with two windows on the same machine an agent shown by either one is marked as seen`() = runTest {
        val manager = AgentsManager(sessions, spaces, backgroundScope)
        sessions.value = mapOf("m1" to core)
        runCurrent()
        val first = Any()
        val second = Any()
        // The second window reports its own terminals after the first: it must not hide the first window's.
        manager.setLooking("m1", setOf("t1"), first)
        manager.setLooking("m1", setOf("t2"), second)
        core.emit(status(101, "t1", "done"))
        core.emit(turn(102, "t1", 2))
        runCurrent()
        assertEquals(listOf("2"), core.labelWrites.filter { it.first == "t1" }.map { it.second })
        assertEquals(AgentState.IDLE, manager.stateOf("t1"))

        // The first window stops showing it (background or closed): the second window's view does not keep it.
        manager.setLooking("m1", emptySet(), first)
        core.emit(turn(2000, "t1", 3))
        runCurrent()

        assertEquals(listOf("2"), core.labelWrites.filter { it.first == "t1" }.map { it.second })
        assertEquals(AgentState.DONE, manager.stateOf("t1"))
    }

    @Test
    fun `an agent reported by its machine and by another core that has that machine added is only its machine's`() =
        runTest {
            // BUG-006: machine A (m1) shows t163 in a space of its document; machine B (m2) has A added to its
            // core and reports the same terminal as `a/t163`, with the space label of A's document.
            val machineA = EventsCore(snapshot(1, terminal("t163", status = "done", turn = 2, seen = 1)))
            val machineB = EventsCore(
                snapshot(
                    1,
                    terminal("a/t163", status = "done", turn = 2, seen = 1),
                    terminal("a/t9", status = "working", space = "spB")
                )
            )
            spaces.value = mapOf("m1" to setOf(AgentEventsJson.SPACE), "m2" to setOf("spB"))
            val manager = AgentsManager(sessions, spaces, backgroundScope)
            sessions.value = mapOf("m1" to machineA, "m2" to machineB)
            runCurrent()

            manager.setLooking("m2", setOf("a/t163"))
            runCurrent()

            assertEquals(listOf("t163"), manager.agents.value.getValue("m1").map { it.address })
            // The added machine's terminal in a space of B's document stays B's agent.
            assertEquals(listOf("a/t9"), manager.agents.value.getValue("m2").map { it.address })
            assertEquals(emptyList<Pair<String, String>>(), machineB.labelWrites)
            assertEquals(setOf("spB"), manager.snapshots.value.getValue("m2").spaces)
        }

    @Test
    fun `agents follow the spaces of the machine's document`() = runTest {
        spaces.value = emptyMap()
        val manager = AgentsManager(sessions, spaces, backgroundScope)
        sessions.value = mapOf("m1" to core)
        runCurrent()
        assertEquals(emptyList<String>(), manager.agents.value.getValue("m1").map { it.address })

        spaces.value = mapOf("m1" to setOf(AgentEventsJson.SPACE))
        runCurrent()
        assertEquals(listOf("t1", "t2"), manager.agents.value.getValue("m1").map { it.address })
    }
}
