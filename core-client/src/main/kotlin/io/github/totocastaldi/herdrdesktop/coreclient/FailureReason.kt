package io.github.totocastaldi.herdrdesktop.coreclient

import io.github.totocastaldi.herdrdesktop.coreclient.protocol.ProtocolException
import io.github.totocastaldi.herdrdesktop.coreclient.protocol.RpcException
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.NotConnectedException
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.SpaceGoneException
import java.io.IOException

/**
 * Why a connection, a command or an action failed, as a type and never as a sentence: the app turns it
 * into a message of its own resources (REQ-NFR-005). The string fields are identifiers (error codes of
 * the core, exception class names), shown only as diagnostic details.
 */
sealed interface FailureReason {
    /** The connection did not complete in time. */
    data object Timeout : FailureReason

    /** Network error while connecting; [type] names its cause. */
    data class Network(val type: String) : FailureReason

    /** Client and server share no SSH algorithm. */
    data object AlgorithmMismatch : FailureReason

    /** The SSH server broke the protocol. */
    data object SshProtocol : FailureReason

    /** Authentication could not be carried out (not a refusal of the credentials). */
    data object AuthenticationError : FailureReason

    /** The server refused the credentials. */
    data object AuthenticationFailed : FailureReason

    /** The host key is unconfirmed or changed. */
    data object HostKeyNotConfirmed : FailureReason

    /** The server did not open a session channel. */
    data object SessionRefused : FailureReason

    /** The server refused to run the command. */
    data object ExecRefused : FailureReason

    /** Running commands is not available. */
    data object Unsupported : FailureReason

    /** The stream ended before the core answered `hello`. */
    data object StreamClosed : FailureReason

    /** What answered is not herdr-core, or it broke the protocol. */
    data object NotHerdrCore : FailureReason

    /** The session with the core dropped. */
    data object ConnectionLost : FailureReason

    /** The machine is not connected. */
    data object NotConnected : FailureReason

    /** The space acted upon no longer exists. */
    data object SpaceGone : FailureReason

    /** The core answered with an error; [kind] is its code. */
    data class CoreError(val kind: String) : FailureReason

    /** Any other failure; [type] is the exception class name. */
    data class Unexpected(val type: String) : FailureReason
}

/** The [FailureReason] of an exception thrown by a request to the core or by an action of the app. */
fun Throwable.failureReason(): FailureReason = when (this) {
    is RpcException -> FailureReason.CoreError(error.kind ?: error.code.toString())
    is NotConnectedException -> FailureReason.NotConnected
    is SpaceGoneException -> FailureReason.SpaceGone
    is ProtocolException -> FailureReason.NotHerdrCore
    is IOException -> FailureReason.ConnectionLost
    else -> FailureReason.Unexpected(javaClass.simpleName)
}
