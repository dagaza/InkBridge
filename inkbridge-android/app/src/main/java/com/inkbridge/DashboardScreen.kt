package com.inkbridge

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
fun DashboardScreen(
    uiState: MainUiState,
    viewModel: MainViewModel,
    isDarkTheme: Boolean,
    onThemeChanged: (Int) -> Unit,
    onConnectUsb: () -> Unit,
    onConnectHomeWifi: () -> Unit,
    onConnectWifiDirect: () -> Unit,
    onConnectBluetooth: () -> Unit,
    onStartBtScan: () -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var showWifiDialog by remember { mutableStateOf(false) }
    var showTutorial by remember { mutableStateOf(prefs.getBoolean("first_launch", true)) }
    var isStylusOnly by remember { mutableStateOf(prefs.getBoolean("stylus_only", false)) }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize()) {

            // ---- MAIN DASHBOARD CONTENT ----
            // Centered where there is room, scrolls where there isn't (phones).
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = maxHeight)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Spacer(modifier = Modifier.height(24.dp))

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_wordmark),
                            contentDescription = "InkBridge Logo",
                            modifier = Modifier.fillMaxWidth(0.4f),
                            contentScale = ContentScale.FillWidth
                        )
                        Spacer(modifier = Modifier.height(28.dp))
                        StatusLine(uiState.statusMessage)

                        if (uiState.showTroubleshootingHint) {
                            Spacer(modifier = Modifier.height(16.dp))
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF332200)),
                                modifier = Modifier.padding(horizontal = 16.dp)
                            ) {
                                Text(
                                    text = "First time connecting? If you just checked 'Always allow', please press Connect again.",
                                    color = Color(0xFFFFCC00),
                                    modifier = Modifier.padding(12.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(44.dp))

                        Column(
                            modifier = Modifier.widthIn(max = 640.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = "Connect via",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                                modifier = Modifier.padding(start = 4.dp)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                ConnectTile("USB", "Fastest response", Icons.Default.Usb, isDarkTheme, onConnectUsb)
                                ConnectTile("Home WiFi", "Your PC stays online", Icons.Default.Home, isDarkTheme, onConnectHomeWifi)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                ConnectTile("WiFi Direct", "Works without a router", Icons.Default.Wifi, isDarkTheme, onConnectWifiDirect)
                                ConnectTile("Bluetooth", "Backup, less responsive", Icons.Default.Bluetooth, isDarkTheme, onConnectBluetooth)
                            }
                        }
                    }

                    TextButton(onClick = onExit, modifier = Modifier.padding(top = 24.dp)) {
                        Text("Exit", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                    }
                }
            }

            // ---- TOP RIGHT CORNER BUTTONS ----
            // After the content, which would otherwise catch their taps
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Stylus Only Toggle Button
                IconButton(
                    onClick = {
                        isStylusOnly = !isStylusOnly
                        prefs.edit().putBoolean("stylus_only", isStylusOnly).apply()
                    }
                ) {
                    Icon(
                        imageVector = if (isStylusOnly) Icons.Default.Edit else Icons.Default.TouchApp,
                        contentDescription = if (isStylusOnly) "Stylus Only Mode" else "Touch & Stylus Mode",
                        tint = if (isStylusOnly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                        modifier = Modifier.size(32.dp)
                    )
                }

                // Help / Tutorial Button
                IconButton(onClick = { showTutorial = true }) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Show Tutorial",
                        tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                        modifier = Modifier.size(32.dp)
                    )
                }

                // Theme Toggle Button
                IconButton(
                    onClick = {
                        val newMode = if (isDarkTheme) AppCompatDelegate.MODE_NIGHT_NO else AppCompatDelegate.MODE_NIGHT_YES
                        onThemeChanged(newMode)
                    }
                ) {
                    Icon(
                        imageVector = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                        contentDescription = if (isDarkTheme) "Switch to light mode" else "Switch to dark mode",
                        tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }
    }

    // --- DIALOGS ---

    if (showTutorial) {
        OnboardingTutorialDialog(
            onDismiss = {
                showTutorial = false
                prefs.edit().putBoolean("first_launch", false).apply()
            }
        )
    }

    if (uiState.showBluetoothPicker) {
        val rootView = LocalView.current
        BluetoothDevicePickerDialog(
            pairedDevices = uiState.pairedBtDevices,
            nearbyDevices = uiState.nearbyBtDevices,
            isScanning = uiState.isBtScanning,
            onScanRequested = { onStartBtScan() },
            onDeviceSelected = { device -> viewModel.connectBluetooth(device, context) },
            onDismiss = { viewModel.closeBluetoothPicker() }
        )
    }

    if (uiState.showWifiDirectDialog) {
        WifiDirectCredentialsDialog(
            ssid = uiState.wifiDirectSsid,
            homeAddress = uiState.homeWifiAddress,
            keepsDropping = uiState.wifiKeepsDropping,
            passphrase = uiState.wifiDirectPassphrase,
            onDismiss = { viewModel.closeWifiDirectDialog() }
        )
    }

    if (showWifiDialog) {
        WifiConnectDialog(
            onDismiss = { showWifiDialog = false },
            onConnect = { ip, port ->
                showWifiDialog = false
                // Original app triggered an ignored intent here, we leave it as a no-op or handle if needed
            }
        )
    }
}

@Composable
fun WifiDirectCredentialsDialog(
    ssid: String,
    homeAddress: String?, // Null for WiFi Direct
    keepsDropping: Boolean,
    passphrase: String,
    onDismiss: () -> Unit
) {
    val isDark = isSystemInDarkTheme()

    AlertDialog(
        onDismissRequest = onDismiss,
        // Stays up while the user is busy on the PC; a stray touch must not cancel it.
        properties = DialogProperties(dismissOnClickOutside = false),
        containerColor = if (isDark) Color(0xFF1A2332) else Color(0xFFF5F9FF),
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = if (homeAddress != null) "Connect via Home WiFi" else "Connect via WiFi Direct",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = Color(0xFF0082C8)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    text = if (homeAddress != null) {
                        "1. Make sure your PC is on the same network as this tablet.\n2. In InkBridge on your PC, press Connect via WiFi and enter this password. The address is only needed if your PC asks for it."
                    } else {
                        "1. In InkBridge on your PC, press Connect via WiFi and enter this password.\n2. In your PC's WiFi settings, join this network with the same password."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isDark) Color(0xFFB0BEC5) else Color(0xFF546E7A)
                )

                if (keepsDropping) {
                    Text(
                        text = "The connection keeps dropping. InkBridge on your PC may show the reason and a fix. You can also cancel and use WiFi Direct or USB.",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isDark) Color(0xFFFFB74D) else Color(0xFFB45309)
                    )
                }

                // SSID row
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (isDark) Color(0xFF0D1B2A) else Color(0xFFFFFFFF),
                            RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (homeAddress != null) "Address" else "Network",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isDark) Color(0xFF78909C) else Color(0xFF90A4AE)
                    )
                    Text(
                        text = homeAddress ?: ssid,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = if (isDark) Color.White else Color(0xFF1A1A2E)
                    )
                }

                // Password row
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (isDark) Color(0xFF0D1B2A) else Color(0xFFFFFFFF),
                            RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Password",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isDark) Color(0xFF78909C) else Color(0xFF90A4AE)
                    )
                    Text(
                        text = passphrase,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        fontFamily = FontFamily.Monospace,
                        color = if (isDark) Color.White else Color(0xFF1A1A2E)
                    )
                }

                Text(
                    text = "Waiting for your PC. Drawing starts by itself once it connects, and next time the PC remembers the password.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isDark) Color(0xFF546E7A) else Color(0xFF90A4AE)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Cancel",
                    color = if (isDark) Color(0xFF78909C) else Color(0xFF90A4AE)
                )
            }
        }
    )
}

/** The wordmark's gradient. Darker on light backgrounds, where cyan is hard to see. */
private fun wordmarkColors(isDark: Boolean) =
    if (isDark) listOf(Color(0xFF00FBFF), Color(0xFF3D7BFF)) else listOf(Color(0xFF0097C4), Color(0xFF3D4DFF))

/** One way to connect. Takes half of the row it is in. */
@Composable
private fun RowScope.ConnectTile(
    title: String,
    description: String,
    icon: ImageVector,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val colors = wordmarkColors(isDark)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.98f else 1f, label = "tile scale")
    val outline by animateFloatAsState(if (pressed) 1f else 0.45f, label = "tile outline")

    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(18.dp),
        color = if (isDark) Color(0xFF191C22) else Color.White,
        border = BorderStroke(1.dp, Brush.linearGradient(colors.map { it.copy(alpha = outline) })),
        modifier = Modifier
            .weight(1f)
            .scale(scale)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null, // The title says it
                modifier = Modifier
                    .size(30.dp)
                    // Fills the icon's shape with the gradient
                    .graphicsLayer(alpha = 0.99f)
                    .drawWithCache {
                        val gradient = Brush.linearGradient(colors)
                        onDrawWithContent {
                            drawContent()
                            drawRect(gradient, blendMode = BlendMode.SrcAtop)
                        }
                    }
            )
            Spacer(modifier = Modifier.width(18.dp))
            Column {
                Text(
                    text = title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                )
            }
        }
    }
}

@Composable
private fun StatusLine(status: String) {
    Text(
        text = status,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
        textAlign = TextAlign.Center,
        modifier = Modifier.widthIn(max = 560.dp)
    )
}

@Composable
fun ConnectButton(text: String, icon: ImageVector, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.widthIn(min = 250.dp).height(60.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Icon(icon, null, modifier = Modifier.size(24.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Text(text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun WifiConnectDialog(onDismiss: () -> Unit, onConnect: (String, String) -> Unit) {
    var ip by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("4545") }
    Dialog(onDismissRequest = onDismiss) {
        Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.padding(16.dp)) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text("Manual WiFi", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedTextField(
                    value = ip,
                    onValueChange = { ip = it },
                    label = { Text("Host IP") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = port,
                    onValueChange = { port = it },
                    label = { Text("Port") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(24.dp))
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Button(onClick = { onConnect(ip, port) }) { Text("Connect") }
                }
            }
        }
    }
}