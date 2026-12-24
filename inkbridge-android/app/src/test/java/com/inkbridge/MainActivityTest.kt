package com.inkbridge

import android.content.ComponentName
import android.content.pm.ActivityInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h600dp-land")
class MainActivityTest {
    @Test fun resizingTheWindowDoesNotRestartIt() {
        val context = RuntimeEnvironment.getApplication()
        val info = context.packageManager.getActivityInfo(ComponentName(context, MainActivity::class.java), 0)
        val resizing = ActivityInfo.CONFIG_SCREEN_SIZE or ActivityInfo.CONFIG_SMALLEST_SCREEN_SIZE or
            ActivityInfo.CONFIG_SCREEN_LAYOUT or ActivityInfo.CONFIG_ORIENTATION or ActivityInfo.CONFIG_DENSITY
        assertEquals(resizing, info.configChanges and resizing)
    }

    @Test fun survivesResizingAndRecreation() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        for (size in listOf("w500dp-h400dp-land", "w1280dp-h800dp-land")) {
            RuntimeEnvironment.setQualifiers(size)
            controller.configurationChange()
            assertFalse(controller.get().isFinishing)
        }
        controller.recreate()
        assertFalse(controller.get().isFinishing)
    }
}
