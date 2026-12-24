package com.inkbridge

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
                            Notice("First time connecting? If you just checked 'Always allow', please tap USB again.")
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
                                ConnectTile("USB", "Fastest response", Icons.Default.Usb, onConnectUsb)
                                ConnectTile("Home WiFi", "Your PC stays online", Icons.Default.Home, onConnectHomeWifi)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                ConnectTile("WiFi Direct", "Works without a router", Icons.Default.Wifi, onConnectWifiDirect)
                                ConnectTile("Bluetooth", "Backup, less responsive", Icons.Default.Bluetooth, onConnectBluetooth)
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
}

@Composable
fun WifiDirectCredentialsDialog(
    ssid: String,
    homeAddress: String?, // Null for WiFi Direct
    keepsDropping: Boolean,
    passphrase: String,
    onDismiss: () -> Unit
) {
    val isHome = homeAddress != null

    MenuDialog(
        icon = if (isHome) Icons.Default.Home else Icons.Default.Wifi,
        title = if (isHome) "Connect via Home WiFi" else "Connect via WiFi Direct",
        onDismiss = onDismiss,
        // Stays up while the user is busy on the PC; a stray touch must not cancel it.
        dismissOnClickOutside = false,
        buttons = {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(
                text = "Waiting for your PC",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(start = 4.dp)
            )
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    ) {
        if (keepsDropping) {
            Notice("The connection keeps dropping. InkBridge on your PC may show the reason and a fix. You can also cancel and use WiFi Direct or USB.")
        }

        if (isHome) {
            Step(1, "Make sure your PC is on the same network as this tablet.")
            Step(2, "In InkBridge on your PC, press Connect via WiFi and enter this password.")
        } else {
            Step(1, "In InkBridge on your PC, press Connect via WiFi and enter this password.")
            Step(2, "In your PC's WiFi settings, join this network with the same password.")
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(14.dp))
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Detail("Password") {
                Text(
                    text = passphrase,
                    fontWeight = FontWeight.Bold,
                    fontSize = 26.sp,
                    letterSpacing = 1.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Detail(if (isHome) "Address, only if your PC asks for it" else "Network") {
                Text(
                    text = homeAddress ?: ssid,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Text(
            text = "Drawing starts by itself once your PC connects. It remembers the password for next time.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun Step(number: Int, text: String) {
    Row {
        Text(
            text = "$number",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(24.dp)
        )
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun Detail(label: String, value: @Composable () -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        value()
    }
}

/** One way to connect. Takes half of the row it is in. */
@Composable
private fun RowScope.ConnectTile(
    title: String,
    description: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.98f else 1f, label = "tile scale")
    val outline by animateFloatAsState(if (pressed) 1f else 0.45f, label = "tile outline")

    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, wordmarkGradient(outline)),
        modifier = Modifier
            .weight(1f)
            .scale(scale)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GradientIcon(icon, 30.dp)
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
