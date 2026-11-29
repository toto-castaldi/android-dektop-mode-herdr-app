package io.github.totocastaldi.herdrdesktop

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.totocastaldi.herdrdesktop.coreclient.FailureReason

/** The message, from the app's resources, that explains [reason] (REQ-NFR-005). */
@Composable
fun failureText(reason: FailureReason): String = connectionFailureText(reason) ?: when (reason) {
    FailureReason.StreamClosed -> stringResource(R.string.failure_stream_closed)
    FailureReason.NotHerdrCore -> stringResource(R.string.failure_not_herdr_core)
    FailureReason.ConnectionLost -> stringResource(R.string.failure_connection_lost)
    FailureReason.NotConnected -> stringResource(R.string.failure_not_connected)
    FailureReason.SpaceGone -> stringResource(R.string.failure_space_gone)
    is FailureReason.CoreError -> stringResource(R.string.failure_core_error, reason.kind)
    is FailureReason.Unexpected -> stringResource(R.string.failure_unexpected, reason.type)
    else -> error("Not a core or action failure: $reason")
}

/** Failures of the SSH connection or of running a command, or null. */
@Composable
private fun connectionFailureText(reason: FailureReason): String? = when (reason) {
    FailureReason.Timeout -> stringResource(R.string.failure_timeout)
    is FailureReason.Network -> stringResource(R.string.failure_network, reason.type)
    FailureReason.AlgorithmMismatch -> stringResource(R.string.failure_algorithm_mismatch)
    FailureReason.SshProtocol -> stringResource(R.string.failure_ssh_protocol)
    FailureReason.AuthenticationError -> stringResource(R.string.failure_authentication_error)
    FailureReason.AuthenticationFailed -> stringResource(R.string.failure_authentication_failed)
    FailureReason.HostKeyNotConfirmed -> stringResource(R.string.failure_host_key_not_confirmed)
    FailureReason.SessionRefused -> stringResource(R.string.failure_session_refused)
    FailureReason.ExecRefused -> stringResource(R.string.failure_exec_refused)
    FailureReason.Unsupported -> stringResource(R.string.failure_unsupported)
    else -> null
}
