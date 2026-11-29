package io.github.totocastaldi.herdrdesktop.coreclient.workspace

import io.github.totocastaldi.herdrdesktop.coreclient.connection.CoreRpc
import io.github.totocastaldi.herdrdesktop.coreclient.protocol.RpcError
import io.github.totocastaldi.herdrdesktop.coreclient.protocol.RpcException
import java.util.Base64
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class GitBranchTest {
    private fun result(stdout: String, code: Int? = 0, timedOut: Boolean = false, stderr: String = "") =
        buildJsonObject {
            put("code", code)
            put("stdout", Base64.getEncoder().encodeToString(stdout.toByteArray()))
            put("stderr", Base64.getEncoder().encodeToString(stderr.toByteArray()))
            put("truncated", false)
            put("timed_out", timedOut)
            put("ms", 3)
        }

    private class Recorder(val answer: () -> JsonElement) : CoreRpc {
        val calls = mutableListOf<Pair<String, JsonObject?>>()
        override suspend fun call(method: String, params: JsonObject?): JsonElement {
            calls += method to params
            return answer()
        }
    }

    @Test
    fun `the branch is the single line git prints`() {
        assertEquals("main", GitBranch.parse(result("main\n")))
        assertEquals("feature/status-bar", GitBranch.parse(result("feature/status-bar\n")))
    }

    @Test
    fun `outside a repository git exits with an error and there is no branch`() {
        assertNull(GitBranch.parse(result("", code = 128, stderr = "fatal: not a git repository")))
    }

    @Test
    fun `a detached head, a timeout, a signal or odd output give no branch`() {
        assertNull(GitBranch.parse(result("HEAD\n")))
        assertNull(GitBranch.parse(result("main\n", timedOut = true)))
        assertNull(GitBranch.parse(result("main\n", code = null)))
        assertNull(GitBranch.parse(result("")))
        assertNull(GitBranch.parse(result("a\nb\n")))
        assertNull(
            GitBranch.parse(
                buildJsonObject {
                    put("code", 0)
                    put("stdout", "%%not base64%%")
                }
            )
        )
        assertNull(GitBranch.parse(JsonPrimitive("x")))
    }

    @Test
    fun `the command runs without a shell in the pane folder, on the pane machine`() {
        val own = GitBranch.params("t3", "/home/u/herdr")
        assertEquals(JsonArray(GitBranch.COMMAND.map(::JsonPrimitive)), own["argv"])
        assertEquals("/home/u/herdr", (own["cwd"] as JsonPrimitive).content)
        assertFalse("line" in own)
        assertFalse("on" in own)
        val added = GitBranch.params("devbox/t7", "/srv")
        assertEquals("devbox", (added["on"] as JsonPrimitive).content)
    }

    @Test
    fun `read calls machine exec and returns the branch`() = runTest {
        val core = Recorder { result("main\n") }
        assertEquals("main", GitBranch(core).read("t1", "/repo"))
        assertEquals("machine.exec", core.calls.single().first)
    }

    @Test
    fun `a failing call or a missing folder gives no branch and no error`() = runTest {
        val failing = Recorder { throw RpcException(RpcError(-32000, "spawn_failed", "spawn_failed")) }
        assertNull(GitBranch(failing).read("t1", "/repo"))
        val unused = Recorder { result("main\n") }
        assertNull(GitBranch(unused).read("t1", ""))
        assertEquals(0, unused.calls.size)
    }
}
