package com.inkbridge

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Converts Android's tilt + orientation (radians) into the per-axis tilt
 * angles (degrees) that Linux expects in ABS_TILT_X / ABS_TILT_Y.
 *
 * Android's orientation is the direction the pen *tip* points, while Linux
 * reports the way the pen *body* leans: positive X is right, positive Y is
 * towards the user. This is the inverse of what AOSP's TouchInputMapper does.
 */
object StylusTilt {
    private const val DEGREES = 180f / PI.toFloat()

    fun xDegrees(tiltRad: Float, orientationRad: Float): Int =
        (atan2(-sin(orientationRad) * sin(tiltRad), cos(tiltRad)) * DEGREES).roundToInt()

    fun yDegrees(tiltRad: Float, orientationRad: Float): Int =
        (atan2(cos(orientationRad) * sin(tiltRad), cos(tiltRad)) * DEGREES).roundToInt()
}
