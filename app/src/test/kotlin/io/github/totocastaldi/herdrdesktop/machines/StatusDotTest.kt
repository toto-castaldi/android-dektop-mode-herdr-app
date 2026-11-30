package io.github.totocastaldi.herdrdesktop.machines

import io.github.totocastaldi.herdrdesktop.coreclient.FailureReason
import io.github.totocastaldi.herdrdesktop.coreclient.connection.MachineStatus
import io.github.totocastaldi.herdrdesktop.coreclient.hostkey.HostKey
import io.github.totocastaldi.herdrdesktop.coreclient.install.CoreOperation
import io.github.totocastaldi.herdrdesktop.coreclient.protocol.Compatibility
import org.junit.Assert.assertEquals
import org.junit.Test

class StatusDotTest {
    private val key = HostKey("ssh-ed25519", byteArrayOf(1, 2, 3))

    /** One instance of every status; the exhaustive `when` stops compiling when a status is added. */
    private val everyStatus: List<MachineStatus> = listOf(
        MachineStatus.Disconnected,
        MachineStatus.Connecting,
        MachineStatus.Connected(null, "0.9.0"),
        MachineStatus.Connected("core", "0.9.0", availableUpdate = "0.10.0"),
        MachineStatus.Unreachable(FailureReason.Timeout, retryInMillis = 5_000),
        MachineStatus.Unreachable(FailureReason.Network("refused"), retryInMillis = 5_000),
        MachineStatus.AuthFailed,
        MachineStatus.HostKeyUnconfirmed(key),
        MachineStatus.HostKeyChanged(key, HostKey("ssh-ed25519", byteArrayOf(9))),
        MachineStatus.CoreMissing(),
        MachineStatus.CoreInstalling(CoreOperation.INSTALL, ""),
        MachineStatus.CoreInstallFailed(CoreOperation.UPDATE, 1, "failed"),
        MachineStatus.LocalNetworkPermissionNeeded,
        MachineStatus.LocalNetworkDenied,
        MachineStatus.CoreIncompatible(Compatibility.AppUpdateNeeded(2)),
        MachineStatus.CoreIncompatible(Compatibility.CoreUpdateNeeded("0.1.0")),
        MachineStatus.LocalTerminalMissing,
        MachineStatus.LocalTerminalNotRunning(5_000),
        MachineStatus.LocalTerminalStarting(5_000),
        MachineStatus.LocalTerminalNotConfigured(keyRefused = true, retryInMillis = null)
    )

    private fun expected(status: MachineStatus): ConnectionDot = when (status) {
        is MachineStatus.Connected -> ConnectionDot.CONNECTED

        MachineStatus.Disconnected, MachineStatus.Connecting, is MachineStatus.Unreachable, MachineStatus.AuthFailed,
        is MachineStatus.HostKeyUnconfirmed, is MachineStatus.HostKeyChanged, is MachineStatus.CoreMissing,
        is MachineStatus.CoreInstalling, is MachineStatus.CoreInstallFailed, MachineStatus.LocalNetworkPermissionNeeded,
        MachineStatus.LocalNetworkDenied, is MachineStatus.CoreIncompatible, MachineStatus.LocalTerminalMissing,
        is MachineStatus.LocalTerminalNotRunning, is MachineStatus.LocalTerminalStarting,
        is MachineStatus.LocalTerminalNotConfigured -> ConnectionDot.NOT_CONNECTED
    }

    @Test
    fun onlyAConnectionToTheCoreIsGreen() {
        everyStatus.forEach { assertEquals(it.toString(), expected(it), connectionDot(it)) }
        assertEquals(2, everyStatus.count { connectionDot(it) == ConnectionDot.CONNECTED })
    }

    @Test
    fun everyKindOfStatusIsCovered() {
        assertEquals(MachineStatus::class.sealedSubclassNames(), everyStatus.map { it::class.java.name }.toSet())
    }

    private fun kotlin.reflect.KClass<*>.sealedSubclassNames(): Set<String> =
        java.declaredClasses.filter { MachineStatus::class.java.isAssignableFrom(it) }.map { it.name }.toSet()
}
