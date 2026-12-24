package com.inkbridge

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pManager
import android.net.wifi.p2p.WifiP2pManager.ActionListener
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import kotlin.concurrent.thread

/**
 * Creates a Wi-Fi Direct network and waits on it for the desktop app.
 *
 * The PC joins the network and connects to the tablet, so nothing has to be
 * opened in the PC's firewall. See [WifiPenServer] for the connection itself.
 */
object WifiDirectService {

    private const val TAG = "InkBridgeP2P"
    private const val DATA_PORT = 4545

    /** Android always gives the owner of a Wi-Fi Direct group this address. */
    private const val TABLET_ADDRESS = "192.168.49.1"

    private var p2pManager: WifiP2pManager? = null
    private var p2pChannel: WifiP2pManager.Channel? = null

    @Volatile private var server: WifiPenServer? = null
    @Volatile private var currentListener: TouchListener? = null

    // Every start and close gets a new number, so that late callbacks from an
    // attempt the user has since cancelled can tell that they are stale.
    @Volatile private var attempt = 0

    // --- Callbacks (may arrive on any thread) ---
    var onStatusChanged: ((String) -> Unit)? = null
    var onConnected: (() -> Unit)? = null
    var onDisconnected: (() -> Unit)? = null
    var onError: ((String) -> Unit)? = null
    var onCredentialsReady: ((ssid: String, passphrase: String) -> Unit)? = null

    fun init(context: Context) {
        p2pManager = context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
        p2pChannel = p2pManager?.initialize(context, context.mainLooper, null)
    }

    fun createGroupAndConnect(context: Context) {
        val appContext = context.applicationContext
        val manager = p2pManager ?: run {
            onError?.invoke("WiFi Direct not available on this device.")
            return
        }
        val channel = p2pChannel ?: run {
            onError?.invoke("WiFi Direct channel could not be initialised.")
            return
        }

        val id = nextAttempt()
        stopServer()
        onStatusChanged?.invoke("WiFi Direct: Creating network...")

        // A group left over from an earlier run would block the new one.
        val createGroup = { if (id == attempt) startGroup(appContext, manager, channel, id) }
        manager.removeGroup(channel, object : ActionListener {
            override fun onSuccess() = createGroup()
            override fun onFailure(reason: Int) = createGroup()
        })
    }

    fun updateView(view: View) {
        currentListener?.let {
            view.setOnTouchListener(it)
            view.setOnGenericMotionListener(it)
            view.requestFocus()
        }
    }

    fun closeStream() {
        nextAttempt()
        stopServer()
        try {
            p2pManager?.removeGroup(p2pChannel, object : ActionListener {
                override fun onSuccess()       { Log.d(TAG, "P2P group removed.") }
                override fun onFailure(r: Int) { Log.w(TAG, "removeGroup failed: $r") }
            })
        } catch (_: Exception) {}
    }

    @Synchronized private fun nextAttempt(): Int = ++attempt

    @Synchronized private fun stopServer() {
        server?.close()
        server = null
        currentListener = null
    }

    // --- Step 1: create the network ---

    @SuppressLint("MissingPermission")
    private fun startGroup(context: Context, manager: WifiP2pManager, channel: WifiP2pManager.Channel, id: Int) {
        val listener = object : ActionListener {
            override fun onSuccess() = readGroupInfo(context, manager, channel, id)
            override fun onFailure(reason: Int) {
                if (id == attempt) onError?.invoke("WiFi Direct: Failed to create network (error $reason). Is WiFi on?")
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val credentials = WifiCredentials.load(context)
            val config = WifiP2pConfig.Builder()
                .setNetworkName(credentials.networkName)
                .setPassphrase(credentials.password)
                .enablePersistentMode(true)
                .build()
            manager.createGroup(channel, config, listener)
        } else {
            manager.createGroup(channel, listener) // Android picks the name and password
        }
    }

    // --- Step 2: read back the name and password, which take a moment to appear ---

    @SuppressLint("MissingPermission")
    private fun readGroupInfo(
        context: Context, manager: WifiP2pManager, channel: WifiP2pManager.Channel, id: Int, triesLeft: Int = 5
    ) {
        Handler(Looper.getMainLooper()).postDelayed({
            if (id != attempt) return@postDelayed
            manager.requestGroupInfo(channel) { group ->
                val ssid = group?.networkName
                val password = group?.passphrase
                when {
                    id != attempt -> {}
                    !ssid.isNullOrEmpty() && !password.isNullOrEmpty() -> startServer(context, ssid, password, id)
                    triesLeft > 1 -> readGroupInfo(context, manager, channel, id, triesLeft - 1)
                    else -> onError?.invoke("WiFi Direct: Could not read network details. Try toggling WiFi off and on.")
                }
            }
        }, 1000)
    }

    // --- Step 3: wait for the PC ---

    private fun startServer(context: Context, ssid: String, password: String, id: Int) {
        onCredentialsReady?.invoke(ssid, password)
        onStatusChanged?.invoke("WiFi Direct: Waiting for your PC...")

        thread(name = "InkBridge-WifiStart") {
            // The address appears shortly after the group does.
            var lastError: IOException? = null
            repeat(20) {
                if (id != attempt) return@thread
                val candidate = WifiPenServer(
                    password,
                    onConnected = { if (id == attempt) onConnected?.invoke() },
                    onDisconnected = { if (id == attempt) onDisconnected?.invoke() },
                )
                try {
                    // Only this address: the server is not reachable from other networks.
                    candidate.start(InetAddress.getByName(TABLET_ADDRESS), DATA_PORT) {
                        publish(context, candidate, id)
                    }
                    return@thread
                } catch (e: IOException) {
                    candidate.close()
                    lastError = e
                    Thread.sleep(500)
                }
            }
            Log.e(TAG, "Could not start server", lastError)
            if (id == attempt) onError?.invoke("WiFi Direct: Could not start. Try toggling WiFi off and on.")
        }
    }

    @Synchronized private fun publish(context: Context, candidate: WifiPenServer, id: Int) {
        if (id != attempt) {
            candidate.close()
            return
        }
        server = candidate
        currentListener = createTouchListener(context, candidate)
    }
}

/** Sends pen input to whichever PC is connected to [server]. */
internal fun createTouchListener(context: Context, server: WifiPenServer): TouchListener {
    val output = object : OutputStream() {
        override fun write(b: Int) { /* Unused */ }
        override fun write(b: ByteArray, off: Int, len: Int) = server.send(b, off, len)
    }
    val stylusOnly = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        .getBoolean("stylus_only", false)
    return TouchListener(output, stylusOnly)
}
