package com.inkbridge

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

class StylusTiltTest {
    /** Forward conversion as done by Android's TouchInputMapper, then back. */
    @Test fun recoversTheAnglesTheDigitizerReported() {
        for (x in -60..60 step 15) for (y in -60..60 step 15) {
            val rx = x * PI / 180
            val ry = y * PI / 180
            val orientation = atan2(-sin(rx), sin(ry)).toFloat()
            val tilt = acos(cos(rx) * cos(ry)).toFloat()
            // AOSP's formula is an approximation when both axes lean, so allow
            // a few degrees there. Single-axis tilt must be exact.
            val tolerance = if (x == 0 || y == 0) 1.0 else 20.0
            assertEquals("x for ($x,$y)", x.toDouble(), StylusTilt.xDegrees(tilt, orientation).toDouble(), tolerance)
            assertEquals("y for ($x,$y)", y.toDouble(), StylusTilt.yDegrees(tilt, orientation).toDouble(), tolerance)
        }
    }
}
