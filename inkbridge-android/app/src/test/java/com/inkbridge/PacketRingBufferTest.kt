package com.inkbridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class PacketRingBufferTest {
    private val down = 0
    private val up = 1
    private val move = 2

    private fun PacketRingBuffer.put(id: Int, action: Int = move) =
        write(ByteArray(22) { i -> if (i == 1) action.toByte() else id.toByte() }, 0, 22)

    /** Drains the buffer and returns (id, action) per packet. */
    private fun PacketRingBuffer.drain(): List<Pair<Int, Int>> {
        val out = ByteArrayOutputStream()
        waitForDataAndDrain(out, 1)
        return out.toByteArray().toList().chunked(22).map { it[0].toInt() to it[1].toInt() }
    }

    @Test fun keepsOrderAcrossWrapAround() {
        val ring = PacketRingBuffer(4)
        for (round in 0 until 10) {
            ring.put(round); ring.put(round + 50); ring.put(round + 100)
            assertEquals(listOf(round, round + 50, round + 100), ring.drain().map { it.first })
        }
        assertFalse(ring.waitForDataAndDrain(ByteArrayOutputStream(), 1))
    }

    @Test fun overflowDropsOldestMovesOnly() {
        val ring = PacketRingBuffer(8)
        ring.put(0, down)
        for (i in 1..20) ring.put(i)
        ring.put(21, up)
        ring.put(22, down)
        ring.put(23)

        val kept = ring.drain()
        assertEquals(listOf(0, 17, 18, 19, 20, 21, 22, 23), kept.map { it.first })
        assertEquals(listOf(down, up, down), kept.map { it.second }.filter { it != move })
    }

    @Test fun movesWithButtonHeldAreAlsoDroppable() {
        val ring = PacketRingBuffer(3)
        ring.put(0, down or 32); ring.put(1, move or 32); ring.put(2, up or 32); ring.put(3, down)
        assertEquals(listOf(0, 2, 3), ring.drain().map { it.first })
    }

    @Test fun stalledConnectionDoesNotBlockWriter() {
        val ring = PacketRingBuffer(4)
        val writing = CountDownLatch(1)
        val release = CountDownLatch(1)
        val stalled = object : OutputStream() {
            override fun write(b: Int) {}
            override fun write(b: ByteArray, off: Int, len: Int) {
                writing.countDown()
                release.await(10, TimeUnit.SECONDS)
            }
        }
        ring.put(1)
        val writer = Thread { ring.waitForDataAndDrain(stalled, 100) }.apply { start() }
        assertTrue(writing.await(5, TimeUnit.SECONDS))

        val producer = Thread { ring.put(2) }.apply { start() }
        producer.join(2000)
        val finished = !producer.isAlive
        release.countDown()
        writer.join()
        assertTrue("UI thread was blocked by a stalled stream", finished)
        assertEquals(listOf(2), ring.drain().map { it.first })
    }
}
