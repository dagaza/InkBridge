package com.inkbridge

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkAddress
import android.net.LinkProperties
import android.net.Network
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowNetwork
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Loopback stands in for the Wi-Fi network. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeWifiServiceTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val events = LinkedBlockingQueue<String>()
    private val wifi: Network = ShadowNetwork.newInstance(7)

    @Before fun setUp() {
        HomeWifiService.port = ServerSocket(0).use { it.localPort }
        HomeWifiService.onReady = { address, password -> events += "ready $address $password" }
        HomeWifiService.onConnected = { events += "connected" }
        HomeWifiService.onDisconnected = { events += "disconnected" }
        HomeWifiService.onNoWifi = { events += "no wifi" }
        HomeWifiService.start(context)
    }

    @After fun tearDown() = HomeWifiService.close()

    private fun nextEvent() = events.poll(3, TimeUnit.SECONDS)
    private fun callbacks() = shadowOf(connectivity).networkCallbacks.toList()

    private fun wifiAppears(address: String) {
        // Not public, but real apps get these from the system.
        val link = LinkAddress::class.java.getConstructor(String::class.java).newInstance("$address/8")
        val properties = LinkProperties()
        LinkProperties::class.java.getMethod("addLinkAddress", LinkAddress::class.java).invoke(properties, link)
        callbacks().forEach { it.onLinkPropertiesChanged(wifi, properties) }
    }

    private fun connectPc(address: String, password: String): Socket {
        val socket = Socket(address, HomeWifiService.port).apply { soTimeout = 3000 }
        val hello = ByteArray(21).also { DataInputStream(socket.getInputStream()).readFully(it) }
        val nonce = ByteArray(16)
        socket.getOutputStream().write(
            hello.copyOf(5) + nonce + WifiHandshake.mac(password, "pc", hello.copyOfRange(5, 21), nonce)
        )
        return socket
    }

    @Test fun followsTheWifiConnection() {
        val password = WifiCredentials.load(context).password
        wifiAppears("127.0.0.1")
        assertEquals("ready 127.0.0.1 $password", nextEvent())
        wifiAppears("127.0.0.1") // Android repeats itself; nothing must restart
        val pc = connectPc("127.0.0.1", password)
        assertEquals("connected", nextEvent())

        wifiAppears("127.0.0.2") // New address, e.g. another access point
        assertEquals("disconnected", nextEvent())
        assertEquals("ready 127.0.0.2 $password", nextEvent())
        connectPc("127.0.0.2", password)
        assertEquals("connected", nextEvent())

        callbacks().forEach { it.onLost(wifi) }
        assertEquals("no wifi", nextEvent())
        assertTrue(runCatching { Socket("127.0.0.2", HomeWifiService.port) }.isFailure)
        wifiAppears("127.0.0.2")
        assertEquals("ready 127.0.0.2 $password", nextEvent())
        assertNull(events.poll())
        pc.close()
    }

    @Test fun reportsMissingWifi() {
        ShadowLooper.idleMainLooper(3, TimeUnit.SECONDS)
        assertEquals("no wifi", nextEvent())
    }

    @Test fun cancellingStopsEverything() {
        wifiAppears("127.0.0.1")
        assertTrue(nextEvent()!!.startsWith("ready"))
        val old = callbacks()
        HomeWifiService.close()
        assertTrue(callbacks().isEmpty())
        old.forEach { it.onLost(wifi) }
        ShadowLooper.idleMainLooper(3, TimeUnit.SECONDS)
        assertNull(events.poll())
        assertTrue(runCatching { Socket(InetAddress.getLoopbackAddress(), HomeWifiService.port) }.isFailure)
    }
}
