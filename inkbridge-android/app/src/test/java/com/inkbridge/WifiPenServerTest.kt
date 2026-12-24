package com.inkbridge

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.net.InetAddress
import java.net.Socket
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

class WifiPenServerTest {
    private val password = "test-pass-2345"
    private val connected = Semaphore(0)
    private val disconnected = Semaphore(0)
    private val server = WifiPenServer(password, { connected.release() }, { disconnected.release() }, linkTimeoutMs = 700)
        .apply { start(InetAddress.getLoopbackAddress(), 0) }

    @After fun tearDown() = server.close()

    /** Plays the desktop's side. Returns the socket and whether it was accepted. */
    private fun connect(password: String): Pair<Socket, Boolean> {
        val socket = Socket(InetAddress.getLoopbackAddress(), server.port).apply { soTimeout = 3000 }
        val input = DataInputStream(socket.getInputStream())
        val hello = ByteArray(21).also { input.readFully(it) }
        val tabletNonce = hello.copyOfRange(5, 21)
        val pcNonce = ByteArray(16) { 9 }
        socket.getOutputStream().write(
            hello.copyOf(5) + pcNonce + WifiHandshake.mac(password, "pc", tabletNonce, pcNonce)
        )
        val result = ByteArray(33).also { input.readFully(it) }
        val accepted = result[0].toInt() == 1
        if (accepted) {
            assertArrayEquals(WifiHandshake.mac(password, "tablet", tabletNonce, pcNonce), result.copyOfRange(1, 33))
        }
        return socket to accepted
    }

    private fun Semaphore.within(ms: Long) = tryAcquire(ms, TimeUnit.MILLISECONDS)

    /** Next packet that is not a heartbeat. */
    private fun Socket.nextPacket(): ByteArray {
        val packet = ByteArray(22)
        do DataInputStream(getInputStream()).readFully(packet) while (packet.all { it.toInt() == 127 })
        return packet
    }

    private fun packet(id: Int) = ByteArray(22) { id.toByte() }

    @Test fun streamsPacketsAfterHandshake() {
        val (pc, accepted) = connect(password)
        assertTrue(accepted)
        assertTrue(connected.within(2000))
        server.send(packet(1), 0, 22)
        server.send(packet(2), 0, 22)
        assertArrayEquals(packet(1), pc.nextPacket())
        assertArrayEquals(packet(2), pc.nextPacket())
    }

    @Test fun refusesWrongPassword() {
        val (pc, accepted) = connect("nope")
        assertEquals(false, accepted)
        assertEquals(-1, pc.getInputStream().read())
        assertEquals(false, connected.within(200))
    }

    @Test fun reportsClosedAndSilentConnections() {
        connect(password).first.close()
        assertTrue(disconnected.within(2000))

        connect(password) // Never sends a keep-alive
        assertTrue(disconnected.within(2000))
        assertEquals(false, disconnected.within(300)) // Reported once each
    }

    @Test fun reconnectingPcReplacesOldSessionQuietly() {
        connect(password)
        assertTrue(connected.within(2000))
        val (second, _) = connect(password)
        assertTrue(connected.within(2000))
        server.send(packet(5), 0, 22)
        assertArrayEquals(packet(5), second.nextPacket())
        assertEquals(false, disconnected.within(200))
    }
}
