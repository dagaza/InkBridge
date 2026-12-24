package com.inkbridge

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress

/**
 * Waits for the desktop app on the Wi-Fi network this tablet is already on, so
 * that the PC keeps its own connection. See [WifiPenServer] for the connection
 * itself and [WifiDiscoveryResponder] for how the PC finds the tablet.
 */
object HomeWifiService {

    private const val TAG = "InkBridgeHomeWifi"

    internal var port = 4545 // Changed by tests

    // --- Callbacks (may arrive on any thread) ---
    var onStatusChanged: ((String) -> Unit)? = null
    var onConnected: (() -> Unit)? = null
    var onDisconnected: (() -> Unit)? = null
    var onNoWifi: (() -> Unit)? = null // Keeps waiting for it
    var onReady: ((address: String, password: String) -> Unit)? = null

    @Volatile private var current: Attempt? = null
    @Volatile private var currentListener: TouchListener? = null

    fun start(context: Context) {
        close()
        val next = Attempt(context.applicationContext)
        synchronized(this) { current = next }
        onStatusChanged?.invoke("Home WiFi: Starting...")
        next.open()
    }

    fun close() {
        val last = synchronized(this) { current.also { current = null; currentListener = null } }
        last?.close()
    }

    fun updateView(view: View) {
        currentListener?.let {
            view.setOnTouchListener(it)
            view.setOnGenericMotionListener(it)
            view.requestFocus()
        }
    }

    /** From the user's tap until they cancel. Follows the tablet's Wi-Fi as it comes and goes. */
    private class Attempt(private val context: Context) : ConnectivityManager.NetworkCallback() {
        private val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        private val wifi = context.getSystemService(Context.WIFI_SERVICE) as WifiManager
        private val password = WifiCredentials.load(context).password

        // Without these, tablets save power by delaying packets and dropping broadcasts.
        @Suppress("DEPRECATION")
        private val wifiLock = wifi.createWifiLock(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            else WifiManager.WIFI_MODE_FULL_HIGH_PERF, "InkBridge:wifi"
        )
        private val multicastLock = wifi.createMulticastLock("InkBridge:discovery")

        // Guarded by this
        private var closed = false
        private var network: Network? = null
        private var address: InetAddress? = null
        private var server: WifiPenServer? = null
        private var responder: WifiDiscoveryResponder? = null
        private var pcConnected = false

        private val isCurrent get() = current === this

        fun open() {
            wifiLock.acquire()
            multicastLock.acquire()
            val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
            connectivity.registerNetworkCallback(request, this)
            // There is no callback for "no such network".
            Handler(Looper.getMainLooper()).postDelayed({
                val waiting = synchronized(this) { address == null }
                if (waiting && isCurrent) onNoWifi?.invoke()
            }, 2000)
        }

        fun close() {
            try { connectivity.unregisterNetworkCallback(this) } catch (_: IllegalArgumentException) {}
            synchronized(this) {
                closed = true
                stopServer()
            }
            if (wifiLock.isHeld) wifiLock.release()
            if (multicastLock.isHeld) multicastLock.release()
        }

        override fun onLinkPropertiesChanged(network: Network, properties: LinkProperties) {
            val found = properties.linkAddresses.map { it.address }
                .firstOrNull { it is Inet4Address && !it.isLinkLocalAddress } ?: return
            val dropped = synchronized(this) {
                if (closed || found == address) return
                stopServer().also {
                    this.network = network
                    address = found
                }
            }
            if (dropped && isCurrent) onDisconnected?.invoke()
            startServer(network, found)
        }

        override fun onLost(network: Network) {
            synchronized(this) {
                if (network != this.network) return
                stopServer()
            }
            if (isCurrent) onNoWifi?.invoke()
        }

        private fun startServer(network: Network, address: InetAddress) {
            val candidate = WifiPenServer(
                password,
                onConnected = { report(true) },
                onDisconnected = { report(false) },
            )
            try {
                // Only this address: not reachable over mobile data or a VPN.
                candidate.start(address, port) {
                    synchronized(this) {
                        if (closed) throw IOException("Cancelled")
                        server = candidate
                        currentListener = createTouchListener(context, candidate)
                    }
                }
            } catch (e: IOException) {
                candidate.close()
                Log.e(TAG, "Could not start server", e)
                if (isCurrent) onStatusChanged?.invoke("Home WiFi: Could not start. Try toggling WiFi off and on.")
                return
            }
            startResponder(network)
            if (!isCurrent) return
            onReady?.invoke(address.hostAddress ?: "", password)
            onStatusChanged?.invoke("Home WiFi: Waiting for your PC...")
        }

        /** Not essential: without it the user enters the address on the PC. */
        private fun startResponder(network: Network) {
            val candidate = WifiDiscoveryResponder()
            synchronized(this) {
                if (closed) return candidate.close()
                responder = candidate
            }
            try {
                // Answer over Wi-Fi even if Android prefers mobile data, as it
                // does when the Wi-Fi has no internet.
                network.bindSocket(candidate.socket)
            } catch (e: IOException) {
                Log.w(TAG, "Could not tie discovery to the WiFi network", e)
            }
            try {
                candidate.start(port)
            } catch (e: IOException) {
                Log.w(TAG, "Could not start discovery", e)
            }
        }

        private fun report(connected: Boolean) {
            synchronized(this) { pcConnected = connected }
            if (isCurrent) (if (connected) onConnected else onDisconnected)?.invoke()
        }

        /** Call while synchronized. Returns whether a PC was connected. */
        private fun stopServer(): Boolean {
            server?.close()
            responder?.close()
            server = null
            responder = null
            network = null
            address = null
            return pcConnected.also { pcConnected = false }
        }
    }
}
