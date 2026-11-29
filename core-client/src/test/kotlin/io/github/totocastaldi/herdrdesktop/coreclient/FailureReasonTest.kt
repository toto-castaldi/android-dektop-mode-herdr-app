package io.github.totocastaldi.herdrdesktop.coreclient

import io.github.totocastaldi.herdrdesktop.coreclient.protocol.ProtocolException
import io.github.totocastaldi.herdrdesktop.coreclient.protocol.RpcError
import io.github.totocastaldi.herdrdesktop.coreclient.protocol.RpcException
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.NotConnectedException
import io.github.totocastaldi.herdrdesktop.coreclient.workspace.SpaceGoneException
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

class FailureReasonTest {
    @Test
    fun `core errors keep their code, not their message`() {
        assertEquals(
            FailureReason.CoreError("not_found"),
            RpcException(RpcError(-32000, "terminal not found", "not_found")).failureReason()
        )
        assertEquals(
            FailureReason.CoreError("-32601"),
            RpcException(RpcError(-32601, "no method", null)).failureReason()
        )
    }

    @Test
    fun `known exceptions become their reason, others only their type`() {
        assertEquals(FailureReason.NotConnected, NotConnectedException("m").failureReason())
        assertEquals(FailureReason.SpaceGone, SpaceGoneException("s").failureReason())
        assertEquals(FailureReason.NotHerdrCore, ProtocolException("bad frame").failureReason())
        assertEquals(FailureReason.ConnectionLost, IOException("closed").failureReason())
        assertEquals(
            FailureReason.Unexpected("IllegalArgumentException"),
            IllegalArgumentException("x").failureReason()
        )
    }
}
