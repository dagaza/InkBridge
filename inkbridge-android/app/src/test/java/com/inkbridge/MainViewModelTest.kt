package com.inkbridge

import android.os.SystemClock
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainViewModelTest {
    private val viewModel = MainViewModel(RuntimeEnvironment.getApplication())
    private val keepsDropping get() = viewModel.uiState.value.wifiKeepsDropping

    @Test fun mentionsDropsOnlyWhenTheyRepeat() {
        viewModel.setHomeWifiDetails("192.168.0.2", "password")
        viewModel.wifiLost()
        assertEquals(false, keepsDropping)
        SystemClock.setCurrentTimeMillis(SystemClock.uptimeMillis() + 10 * 60_000)
        viewModel.wifiLost() // Long after the first one
        assertEquals(false, keepsDropping)
        viewModel.wifiLost()
        assertEquals(true, keepsDropping)
        viewModel.closeWifiDirectDialog()
        assertEquals(false, keepsDropping)
    }

    @Test fun staysQuietOnWifiDirect() {
        viewModel.setWifiDirectCredentials("DIRECT-xy", "password")
        repeat(3) { viewModel.wifiLost() }
        assertEquals(false, keepsDropping)
    }
}
