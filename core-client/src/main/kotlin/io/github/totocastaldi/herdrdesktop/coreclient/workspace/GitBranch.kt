package io.github.totocastaldi.herdrdesktop.coreclient.workspace

import io.github.totocastaldi.herdrdesktop.coreclient.connection.CoreRpc
import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Reads the git branch of a terminal's current folder for the status bar (REQ-WS-005). The core does not
 * know branches: the app runs the read-only `git rev-parse --abbrev-ref HEAD` with `machine.exec`, without a
 * terminal, on the machine of the terminal (`on` for a terminal of a machine added to the core, `machine/t7`).
 * Everything the command started ends with it; its output is never logged.
 */
class GitBranch(private val rpc: CoreRpc) {
    /**
     * The branch of folder [cwd] of terminal [address], or null when the folder is not in a git repository,
     * git is missing, the command fails or the call fails: the bar then shows no branch and no error.
     */
    suspend fun read(address: String, cwd: String): String? {
        if (cwd.isBlank()) return null
        return try {
            parse(rpc.call("machine.exec", params(address, cwd)))
        } catch (e: CancellationException) {
            throw e
        } catch (
            @Suppress("TooGenericExceptionCaught", "SwallowedException") e: Exception
        ) {
            // No branch, no error shown: the reason is not needed, and the output must not reach the log.
            null
        }
    }

    companion object {
        /** The command, run as given (no shell). */
        val COMMAND = listOf("git", "rev-parse", "--abbrev-ref", "HEAD")

        /** Seconds before the core ends the command. */
        const val TIMEOUT_SECONDS = 10

        /** The machine of terminal [address] as the core names it (`machine/t7`), or null for the core's own. */
        fun machineOf(address: String): String? = address.substringBeforeLast('/', "").takeIf { it.isNotEmpty() }

        /** Parameters of `machine.exec` for folder [cwd] of terminal [address]. */
        fun params(address: String, cwd: String): JsonObject = buildJsonObject {
            put("argv", JsonArray(COMMAND.map(::JsonPrimitive)))
            put("cwd", cwd)
            put("timeout", TIMEOUT_SECONDS)
            machineOf(address)?.let { put("on", it) }
        }

        /**
         * The branch in an `ExecResult`: only with exit code 0, not timed out, and one non-empty line on stdout;
         * a detached HEAD has no branch.
         */
        fun parse(result: JsonElement): String? {
            val obj = result as? JsonObject
            val code = (obj?.get("code") as? JsonPrimitive)?.content?.toIntOrNull()
            val timedOut = (obj?.get("timed_out") as? JsonPrimitive)?.content == "true"
            val stdout = (obj?.get("stdout") as? JsonPrimitive)?.content
            val text = stdout?.takeIf { code == 0 && !timedOut }
                ?.let { runCatching { String(Base64.getDecoder().decode(it), Charsets.UTF_8) }.getOrNull() }
            val branch = text?.trim()?.lines()?.singleOrNull()?.trim().orEmpty()
            return branch.takeIf { it.isNotEmpty() && it != DETACHED }
        }

        /** What `--abbrev-ref HEAD` prints on a detached HEAD. */
        private const val DETACHED = "HEAD"
    }
}
