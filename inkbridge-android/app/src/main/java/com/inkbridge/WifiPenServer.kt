package com.inkbridge

import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * Waits for the desktop app to connect and streams pen packets to it.
 *
 * Keeps listening while connected: a PC that lost its link simply connects
 * again and replaces the old session. Callbacks run on background threads.
 */
class WifiPenServer(
    private val password: String,
    private val onConnected: () -> Unit,
    private val onDisconnected: () -> Unit,
    private val linkTimeoutMs: Int = 5000,
) {
    private val serverSocket = ServerSocket()
    @Volatile private var session: Session? = null
    @Volatile private var closed = false

    val port: Int get() = serverSocket.localPort

    /**
     * Throws IOException if the address is not available (yet). [beforeAccept]
     * runs once the port is open but before any PC can be let in.
     */
    fun start(address: InetAddress, port: Int, beforeAccept: () -> Unit = {}) {
        serverSocket.reuseAddress = true
        serverSocket.bind(InetSocketAddress(address, port))
        beforeAccept()
        thread(name = "InkBridge-WifiAccept", isDaemon = true) { acceptLoop() }
    }

    /** Queues one packet for the connected PC, if any. Never blocks. */
    fun send(data: ByteArray, offset: Int, length: Int) {
        session?.queue?.write(data, offset, length)
    }

    fun close() {
        closed = true
        try { serverSocket.close() } catch (_: IOException) {}
        val last = synchronized(this) { session.also { session = null } }
        last?.closeSocket()
    }

    private fun acceptLoop() {
        while (!closed) {
            val socket = try { serverSocket.accept() } catch (_: IOException) { break }
            val accepted = try {
                socket.tcpNoDelay = true
                socket.trafficClass = 0xB8 // "Expedited": ahead of downloads on a busy Wi-Fi
                socket.soTimeout = HANDSHAKE_TIMEOUT_MS
                WifiHandshake.serve(socket.getInputStream(), socket.getOutputStream(), password)
            } catch (_: IOException) {
                false
            }
            if (accepted) {
                startSession(socket)
            } else {
                try { socket.close() } catch (_: IOException) {}
                if (!closed) Thread.sleep(REFUSED_DELAY_MS) // Slows down password guessing
            }
        }
    }

    private fun startSession(socket: Socket) {
        val next = Session(socket)
        val previous = synchronized(this) {
            if (closed) {
                next.closeSocket()
                return
            }
            session.also { session = next }
        }
        previous?.closeSocket()
        onConnected()
        next.start()
    }

    private fun sessionEnded(ended: Session) {
        ended.closeSocket()
        synchronized(this) {
            if (session !== ended) return // Replaced, closed or already reported
            session = null
        }
        onDisconnected()
    }

    private inner class Session(private val socket: Socket) {
        val queue = PacketRingBuffer(PacketRingBuffer.DEFAULT_CAPACITY)

        fun start() {
            thread(name = "InkBridge-WifiWriter", isDaemon = true, priority = Thread.MAX_PRIORITY) { writeLoop() }
            thread(name = "InkBridge-WifiReader", isDaemon = true) { readLoop() }
        }

        fun closeSocket() {
            try { socket.close() } catch (_: IOException) {}
        }

        private fun writeLoop() {
            val heartbeat = ByteArray(PacketRingBuffer.PACKET_SIZE) { 127 }
            try {
                val stream = socket.getOutputStream()
                while (!socket.isClosed) {
                    if (!queue.waitForDataAndDrain(stream, 100)) stream.write(heartbeat)
                }
            } catch (_: IOException) {
                // Link gone; reported below
            }
            sessionEnded(this)
        }

        /** The PC only sends keep-alives. Silence means the link is dead. */
        private fun readLoop() {
            try {
                socket.soTimeout = linkTimeoutMs
                val stream = socket.getInputStream()
                val sink = ByteArray(64)
                while (stream.read(sink) >= 0) { /* still there */ }
            } catch (_: IOException) {
                // Timed out or closed; reported below
            }
            sessionEnded(this)
        }
    }

    private companion object {
        const val HANDSHAKE_TIMEOUT_MS = 5000
        const val REFUSED_DELAY_MS = 1000L
    }
}
