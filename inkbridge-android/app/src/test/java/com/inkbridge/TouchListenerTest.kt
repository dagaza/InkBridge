package com.inkbridge

import android.view.MotionEvent
import android.view.MotionEvent.PointerCoords
import android.view.MotionEvent.PointerProperties
import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class TouchListenerTest {
    private class Pointer(val id: Int, val tool: Int, val x: Float)
    private data class Sent(val tool: Int, val action: Int, val x: Int)

    private val finger = Pointer(0, MotionEvent.TOOL_TYPE_FINGER, 10f)
    private val pen = Pointer(1, MotionEvent.TOOL_TYPE_STYLUS, 50f)

    private val DOWN = MotionEvent.ACTION_DOWN
    private val UP = MotionEvent.ACTION_UP
    private val MOVE = MotionEvent.ACTION_MOVE
    private val CANCEL = MotionEvent.ACTION_CANCEL
    private val FINGER = MotionEvent.TOOL_TYPE_FINGER
    private val PEN = MotionEvent.TOOL_TYPE_STYLUS

    private val out = ByteArrayOutputStream()
    private lateinit var view: View

    @Before fun setUp() {
        view = View(RuntimeEnvironment.getApplication()).apply { layout(0, 0, 100, 100) }
    }

    private fun event(action: Int, vararg pointers: Pointer, index: Int = 0, buttons: Int = 0): MotionEvent =
        MotionEvent.obtain(
            0L, 0L, action or (index shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), pointers.size,
            Array(pointers.size) { i -> PointerProperties().apply { id = pointers[i].id; toolType = pointers[i].tool } },
            Array(pointers.size) { i -> PointerCoords().apply { x = pointers[i].x; y = 0f; pressure = 0.5f } },
            0, buttons, 1f, 1f, 0, 0, 0, 0
        )

    /** Pen events only; tablet size reports are checked separately. */
    private fun sent() = packets().filter { it.tool != 100 }

    private fun packets(): List<Sent> {
        val b = ByteBuffer.wrap(out.toByteArray()).order(ByteOrder.LITTLE_ENDIAN)
        return List(b.capacity() / 22) { i ->
            Sent(b.get(i * 22).toInt(), b.get(i * 22 + 1).toInt(), Math.round(b.getInt(i * 22 + 2) / 327.67f))
        }
    }

    @Test fun palmFirstDoesNotBlockPenInStylusOnlyMode() {
        val l = TouchListener(out, stylusOnly = true)
        l.onTouch(view, event(DOWN, finger))
        l.onTouch(view, event(MotionEvent.ACTION_POINTER_DOWN, finger, pen, index = 1))
        l.onTouch(view, event(MOVE, finger, pen))
        l.onTouch(view, event(MotionEvent.ACTION_POINTER_UP, finger, pen, index = 1))
        l.onTouch(view, event(MOVE, finger))
        l.onTouch(view, event(UP, finger))
        assertEquals(listOf(Sent(PEN, DOWN, 50), Sent(PEN, MOVE, 50), Sent(PEN, UP, 50)), sent())
    }

    @Test fun palmLandingMidStrokeDoesNotLiftPen() {
        val l = TouchListener(out, stylusOnly = false)
        l.onTouch(view, event(DOWN, pen))
        l.onTouch(view, event(MotionEvent.ACTION_POINTER_DOWN, pen, finger, index = 1))
        l.onTouch(view, event(MOVE, pen, finger))
        l.onTouch(view, event(MotionEvent.ACTION_POINTER_UP, pen, finger, index = 1))
        l.onTouch(view, event(UP, pen))
        assertEquals(listOf(DOWN, MOVE, UP), sent().map { it.action })
        assertEquals(setOf(50), sent().map { it.x }.toSet())
    }

    @Test fun penTakesOverFromFinger() {
        val l = TouchListener(out, stylusOnly = false)
        l.onTouch(view, event(DOWN, finger))
        l.onTouch(view, event(MotionEvent.ACTION_POINTER_DOWN, finger, pen, index = 1))
        l.onTouch(view, event(MOVE, finger, pen))
        assertEquals(listOf(DOWN, CANCEL, DOWN, MOVE), sent().map { it.action })
        assertEquals(Sent(FINGER, DOWN, 10), sent().first())
        assertEquals(Sent(PEN, MOVE, 50), sent().last())
    }

    @Test fun cancelLiftsActivePen() {
        val l = TouchListener(out)
        l.onTouch(view, event(DOWN, pen))
        l.onTouch(view, event(CANCEL, pen))
        assertEquals(listOf(DOWN, CANCEL), sent().map { it.action })
    }

    @Test fun buttonPressDoesNotInterruptStroke() {
        val l = TouchListener(out)
        val button = MotionEvent.BUTTON_STYLUS_PRIMARY
        l.onTouch(view, event(DOWN, pen))
        l.onGenericMotion(view, event(MotionEvent.ACTION_BUTTON_PRESS, pen, buttons = button))
        l.onTouch(view, event(MOVE, pen, buttons = button))
        assertEquals(listOf(DOWN, MOVE or 32, MOVE or 32), sent().map { it.action })
    }

    @Test fun samsungButtonStrokesAreOrdinaryStrokes() {
        val l = TouchListener(out)
        for (action in listOf(211, 213, 212, 211, 214))
            l.onTouch(view, event(action, pen, buttons = MotionEvent.BUTTON_STYLUS_PRIMARY))
        assertEquals(
            listOf(DOWN, MOVE, UP, DOWN, MotionEvent.ACTION_CANCEL).map { it or 32 },
            sent().map { it.action }
        )
    }

    @Test fun buttonIsReportedWhileHoveringStill() {
        val l = TouchListener(out)
        val hover = MotionEvent.ACTION_HOVER_MOVE
        l.onGenericMotion(view, event(hover, pen))
        l.onGenericMotion(view, event(MotionEvent.ACTION_BUTTON_PRESS, pen, buttons = MotionEvent.BUTTON_STYLUS_PRIMARY))
        l.onGenericMotion(view, event(MotionEvent.ACTION_BUTTON_RELEASE, pen))
        assertEquals(listOf(hover, hover or 32, hover), sent().map { it.action })
    }

    @Test fun reportsTabletSizeBeforeEveryStroke() {
        view.layout(0, 0, 2560, 1600)
        val l = TouchListener(out)
        repeat(2) {
            l.onTouch(view, event(DOWN, pen))
            l.onTouch(view, event(MOVE, pen))
            l.onTouch(view, event(UP, pen))
        }
        assertEquals(listOf(100, PEN, PEN, PEN, 100, PEN, PEN, PEN), packets().map { it.tool })
        val report = ByteBuffer.wrap(out.toByteArray()).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(64, report.get(1).toInt())
        assertEquals(2560, report.getInt(2))
        assertEquals(1600, report.getInt(6))
    }

    @Test fun hoverIsForwardedForPenOnly() {
        val l = TouchListener(out, stylusOnly = true)
        l.onGenericMotion(view, event(MotionEvent.ACTION_HOVER_MOVE, finger))
        l.onGenericMotion(view, event(MotionEvent.ACTION_HOVER_MOVE, pen))
        l.onGenericMotion(view, event(MotionEvent.ACTION_HOVER_EXIT, pen))
        assertEquals(listOf(MotionEvent.ACTION_HOVER_MOVE, MotionEvent.ACTION_HOVER_EXIT), sent().map { it.action })
    }
}
