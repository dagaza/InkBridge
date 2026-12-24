package com.inkbridge

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

class WifiDiscoveryResponderTest {
    @Test fun answersQuestionsAndIgnoresEverythingElse() {
        val responder = WifiDiscoveryResponder().apply { start(0) }
        val pc = DatagramSocket().apply { soTimeout = 2000 }
        fun send(data: ByteArray) =
            pc.send(DatagramPacket(data, data.size, InetAddress.getLoopbackAddress(), responder.socket.localPort))

        val token = ByteArray(8) { (it + 1).toByte() }
        send("nonsense".toByteArray())
        send("INKB".toByteArray() + 2 + 'A'.code.toByte() + token) // Answers are not answered
        send("INKB".toByteArray() + 2 + 'Q'.code.toByte() + token + 0)
        send("INKB".toByteArray() + 2 + 'Q'.code.toByte() + token)

        val answer = DatagramPacket(ByteArray(64), 64).also { pc.receive(it) }
        assertArrayEquals("INKB".toByteArray() + 2 + 'A'.code.toByte() + token, answer.data.copyOf(answer.length))
        pc.soTimeout = 300
        assertEquals(true, runCatching { pc.receive(answer) }.isFailure) // Only one answer
        responder.close()
        pc.close()
    }
}
