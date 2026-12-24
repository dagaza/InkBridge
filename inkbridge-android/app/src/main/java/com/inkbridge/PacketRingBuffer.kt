package com.inkbridge

import java.io.OutputStream

/**
 * A zero-allocation circular buffer designed specifically for 22-byte PenPackets.
 * It safely passes data from the UI thread to the background writer thread
 * without triggering the Garbage Collector.
 *
 * The lock is only ever held for in-memory copies, never during stream I/O, so
 * a slow or stalled connection cannot block the UI thread.
 *
 * When the buffer is full the oldest *move* is discarded. Pen-down, pen-up and
 * the latest position always get through; losing one of those would leave the
 * desktop with a stuck or missing stroke.
 */
class PacketRingBuffer(private val capacityPackets: Int) {
    private val buffer = ByteArray(capacityPackets * PACKET_SIZE)
    private var head = 0  // Index of the oldest packet
    private var count = 0 // Number of queued packets
    private val lock = Object()

    // Only touched by the writer thread.
    private val drainBuffer = ByteArray(capacityPackets * PACKET_SIZE)

    fun write(data: ByteArray, offset: Int, length: Int) {
        if (length != PACKET_SIZE) return
        synchronized(lock) {
            if (count == capacityPackets) evictOne()
            System.arraycopy(data, offset, buffer, position(count), PACKET_SIZE)
            count++
            lock.notify()
        }
    }

    /** Writes everything queued to [stream]. Returns false if nothing arrived within [timeoutMs]. */
    fun waitForDataAndDrain(stream: OutputStream, timeoutMs: Long): Boolean {
        val bytes: Int
        synchronized(lock) {
            if (count == 0) lock.wait(timeoutMs)
            if (count == 0) return false

            bytes = count * PACKET_SIZE
            val start = head * PACKET_SIZE
            val firstPart = minOf(bytes, buffer.size - start)
            System.arraycopy(buffer, start, drainBuffer, 0, firstPart)
            System.arraycopy(buffer, 0, drainBuffer, firstPart, bytes - firstPart)
            head = 0
            count = 0
        }
        stream.write(drainBuffer, 0, bytes)
        return true
    }

    fun clear() {
        synchronized(lock) {
            head = 0
            count = 0
        }
    }

    /** Byte position of the [index]-th oldest packet. */
    private fun position(index: Int) = ((head + index) % capacityPackets) * PACKET_SIZE

    private fun evictOne() {
        var victim = 0
        while (victim < count && !isMove(victim)) victim++
        if (victim == count) victim = 0 // Nothing but transitions: drop the oldest

        // Close the gap by shifting the packets before it, then advance head.
        for (i in victim downTo 1) {
            System.arraycopy(buffer, position(i - 1), buffer, position(i), PACKET_SIZE)
        }
        head = (head + 1) % capacityPackets
        count--
    }

    private fun isMove(index: Int): Boolean {
        val action = buffer[position(index) + ACTION_OFFSET].toInt() and BUTTON_FLAG.inv()
        return action == ACTION_MOVE || action == ACTION_HOVER_MOVE
    }

    companion object {
        const val PACKET_SIZE = 22

        /** About one second of input from a 240 Hz stylus. */
        const val DEFAULT_CAPACITY = 256

        private const val ACTION_OFFSET = 1
        private const val BUTTON_FLAG = 32
        private const val ACTION_MOVE = 2       // MotionEvent.ACTION_MOVE
        private const val ACTION_HOVER_MOVE = 7 // MotionEvent.ACTION_HOVER_MOVE
    }
}
