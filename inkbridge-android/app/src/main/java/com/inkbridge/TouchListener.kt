package com.inkbridge

import android.os.Build
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Streams one pointer to the desktop. With several pointers on the screen the
 * pen always wins: a resting palm neither blocks it nor lifts it.
 */
class TouchListener(
    private val outputStream: OutputStream,
    private val stylusOnly: Boolean = false
) : View.OnTouchListener, View.OnGenericMotionListener {

    private val buffer = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN)
    private val TAG = "InkBridgeTouch"

    /** Id of the pointer currently drawing, or [NO_POINTER]. */
    private var activePointerId = NO_POINTER

    override fun onTouch(v: View, event: MotionEvent): Boolean {
        if (standardAction(event) == MotionEvent.ACTION_DOWN) {
            v.parent?.requestDisallowInterceptTouchEvent(true)
            requestUnbuffered(v, event)
        }
        processEvent(v, event)
        return true
    }

    override fun onGenericMotion(v: View, event: MotionEvent): Boolean {
        v.parent?.requestDisallowInterceptTouchEvent(true)
        if (event.actionMasked == MotionEvent.ACTION_HOVER_ENTER) requestUnbuffered(v, event)
        processEvent(v, event)
        return true
    }

    /**
     * Android normally holds motion events back until the next display frame.
     * Nothing is drawn here, so ask for them as soon as they arrive.
     */
    private fun requestUnbuffered(view: View, event: MotionEvent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            view.requestUnbufferedDispatch(InputDevice.SOURCE_CLASS_POINTER)
        } else if (standardAction(event) == MotionEvent.ACTION_DOWN) {
            view.requestUnbufferedDispatch(event)
        }
    }

    /**
     * Samsung tablets use their own actions while the S Pen touches the screen
     * with its button held. The button itself is in buttonState as usual.
     */
    private fun standardAction(event: MotionEvent) = when (event.actionMasked) {
        211 -> MotionEvent.ACTION_DOWN
        212 -> MotionEvent.ACTION_UP
        213 -> MotionEvent.ACTION_MOVE
        214 -> MotionEvent.ACTION_CANCEL
        else -> event.actionMasked
    }

    private fun processEvent(view: View, event: MotionEvent) {
        when (standardAction(event)) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = NO_POINTER
                pointerDown(view, event, 0)
            }

            MotionEvent.ACTION_POINTER_DOWN -> pointerDown(view, event, event.actionIndex)

            MotionEvent.ACTION_MOVE -> {
                val index = event.findPointerIndex(activePointerId)
                if (index >= 0) send(view, event, index, MotionEvent.ACTION_MOVE)
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val index = event.actionIndex
                if (event.getPointerId(index) == activePointerId) {
                    send(view, event, index, MotionEvent.ACTION_UP)
                    activePointerId = NO_POINTER
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                if (activePointerId != NO_POINTER) send(view, event, 0, MotionEvent.ACTION_CANCEL)
                activePointerId = NO_POINTER
            }

            MotionEvent.ACTION_HOVER_ENTER,
            MotionEvent.ACTION_HOVER_MOVE,
            MotionEvent.ACTION_HOVER_EXIT -> {
                if (activePointerId == NO_POINTER && isAllowed(event.getToolType(0))) {
                    if (event.actionMasked == MotionEvent.ACTION_HOVER_ENTER) sendTabletSize(view)
                    send(view, event, 0, event.actionMasked)
                }
            }

            // Report the new button state right away, as an ordinary move: the
            // pen may be held still, and the desktop has no button events.
            MotionEvent.ACTION_BUTTON_PRESS,
            MotionEvent.ACTION_BUTTON_RELEASE -> {
                val index = event.findPointerIndex(activePointerId)
                if (index >= 0) {
                    send(view, event, index, MotionEvent.ACTION_MOVE)
                } else if (activePointerId == NO_POINTER && isPen(event.getToolType(0))) {
                    send(view, event, 0, MotionEvent.ACTION_HOVER_MOVE)
                }
            }

            // Scrolls etc.: the desktop reads any unknown action as "pen left",
            // so don't forward them.
        }
    }

    private fun pointerDown(view: View, event: MotionEvent, index: Int) {
        val toolType = event.getToolType(index)
        if (!isAllowed(toolType)) return

        if (activePointerId != NO_POINTER) {
            // Something is already drawing. Only a pen may take over from a finger.
            val activeIndex = event.findPointerIndex(activePointerId)
            val activeIsPen = activeIndex >= 0 && isPen(event.getToolType(activeIndex))
            if (activeIsPen || !isPen(toolType)) return
            send(view, event, index, MotionEvent.ACTION_CANCEL)
        }
        activePointerId = event.getPointerId(index)
        sendTabletSize(view)
        send(view, event, index, MotionEvent.ACTION_DOWN)
    }

    /**
     * Tells the desktop the shape of the drawing area, for its Keep Proportions
     * setting. Repeated for every stroke, so that a desktop app that was
     * restarted or connected later has it too.
     */
    private fun sendTabletSize(view: View) = writePacket(
        toolType = TABLET_SIZE_TOOL_TYPE, action = TABLET_SIZE_ACTION, x = view.width, y = view.height
    )

    private fun isPen(toolType: Int) =
        toolType == MotionEvent.TOOL_TYPE_STYLUS || toolType == MotionEvent.TOOL_TYPE_ERASER

    private fun isAllowed(toolType: Int) =
        toolType != TOOL_TYPE_PALM && !(stylusOnly && toolType == MotionEvent.TOOL_TYPE_FINGER)

    /** Sends the samples of one pointer, including batched history for moves. */
    private fun send(view: View, event: MotionEvent, index: Int, action: Int) {
        val toolType = event.getToolType(index)
        val w = view.width.toFloat()
        val h = view.height.toFloat()
        val isButtonPressed = (event.buttonState and MotionEvent.BUTTON_STYLUS_PRIMARY) != 0
        val actionWithButton = if (isButtonPressed) action or 32 else action

        for (i in 0 until event.historySize) {
            sendSample(
                toolType = toolType,
                actionWithButton = actionWithButton,
                x = event.getHistoricalX(index, i),
                y = event.getHistoricalY(index, i),
                pressure = event.getHistoricalPressure(index, i),
                tiltRad = event.getHistoricalAxisValue(MotionEvent.AXIS_TILT, index, i),
                orientationRad = event.getHistoricalAxisValue(MotionEvent.AXIS_ORIENTATION, index, i),
                w = w,
                h = h
            )
        }

        sendSample(
            toolType = toolType,
            actionWithButton = actionWithButton,
            x = event.getX(index),
            y = event.getY(index),
            pressure = event.getPressure(index),
            tiltRad = event.getAxisValue(MotionEvent.AXIS_TILT, index),
            orientationRad = event.getAxisValue(MotionEvent.AXIS_ORIENTATION, index),
            w = w,
            h = h
        )
    }

    private fun sendSample(
        toolType: Int,
        actionWithButton: Int,
        x: Float,
        y: Float,
        pressure: Float,
        tiltRad: Float,
        orientationRad: Float,
        w: Float,
        h: Float
    ) {
        val finalX = ((x / w) * 32767).toInt().coerceIn(0, 32767)
        val finalY = ((y / h) * 32767).toInt().coerceIn(0, 32767)
        val pressureInt = (pressure * 4096).toInt().coerceIn(0, 4096)

        val tiltXDeg = StylusTilt.xDegrees(tiltRad, orientationRad)
        val tiltYDeg = StylusTilt.yDegrees(tiltRad, orientationRad)

        writePacket(toolType, actionWithButton, finalX, finalY, pressureInt, tiltXDeg, tiltYDeg)
    }

    private fun writePacket(
        toolType: Int, action: Int, x: Int, y: Int, pressure: Int = 0, tiltX: Int = 0, tiltY: Int = 0
    ) {
        synchronized(buffer) {
            buffer.clear()
            buffer.put(toolType.toByte())
            buffer.put(action.toByte())
            buffer.putInt(x)
            buffer.putInt(y)
            buffer.putInt(pressure)
            buffer.putInt(tiltX)
            buffer.putInt(tiltY)

            try {
                // EXPLICITLY pass length to prevent the stream from consuming the raw array reference blindly
                outputStream.write(buffer.array(), 0, 22)
            } catch (e: Exception) {
                Log.e(TAG, "Write failed", e)
            }
        }
    }

    private companion object {
        const val NO_POINTER = -1
        const val TOOL_TYPE_PALM = 5 // Hidden MotionEvent.TOOL_TYPE_PALM

        // See protocol.h. Older desktop versions ignore the unknown action.
        const val TABLET_SIZE_TOOL_TYPE = 100
        const val TABLET_SIZE_ACTION = 64
    }
}
