package com.inkbridge

import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import kotlin.concurrent.thread

/**
 * Lets the desktop app find this tablet on a shared network.
 *
 * The PC broadcasts a question and this answers it, which tells the PC the
 * tablet's address. Format, matching wificlient.cpp: "INKB", version, 'Q' for the
 * question or 'A' for the answer, and 8 random bytes that the answer repeats.
 * The answer proves nothing: the password check follows once the PC connects.
 */
class WifiDiscoveryResponder {
    // Unbound at first, so that it can be tied to a network before it starts.
    val socket = DatagramSocket(null)

    /** Broadcasts only arrive on a socket that isn't bound to one address. */
    fun start(port: Int) {
        socket.reuseAddress = true
        socket.bind(InetSocketAddress(port))
        thread(name = "InkBridge-WifiDiscovery", isDaemon = true) { answerLoop() }
    }

    fun close() = socket.close()

    private fun answerLoop() {
        val packet = DatagramPacket(ByteArray(64), 64)
        while (!socket.isClosed) {
            try {
                packet.length = 64
                socket.receive(packet)
                val data = packet.data
                val isQuestion = packet.length == MESSAGE_SIZE && data[5] == 'Q'.code.toByte() &&
                    MAGIC.indices.all { data[it] == MAGIC[it] }
                if (!isQuestion) continue
                data[4] = WifiHandshake.VERSION
                data[5] = 'A'.code.toByte()
                socket.send(packet) // Back to the sender
            } catch (_: IOException) {
                // Closed, or that PC can't be reached. A pause keeps a
                // persistent error from turning this into a busy loop.
                if (!socket.isClosed) Thread.sleep(200)
            }
        }
    }

    private companion object {
        val MAGIC = "INKB".toByteArray()
        const val MESSAGE_SIZE = 14
    }
}
