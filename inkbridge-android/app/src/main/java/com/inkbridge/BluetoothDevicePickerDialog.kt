package com.inkbridge

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * BluetoothDevicePickerDialog
 *
 * Shows two sections:
 *   1. Paired devices — available instantly, no scan needed
 *   2. Nearby devices — populated as the BT scan finds them
 *
 * The host (MainActivity) drives the scan lifecycle and passes results
 * in via state so this composable stays purely presentational.
 *
 * @param pairedDevices     Devices already bonded with the system
 * @param nearbyDevices     Devices found during an active scan
 * @param isScanning        Whether a discovery scan is currently running
 * @param onScanRequested   Called when the user taps "Scan for new devices"
 * @param onDeviceSelected  Called with the chosen BluetoothDevice
 * @param onDismiss         Called when the user dismisses without selecting
 */
@SuppressLint("MissingPermission")
@Composable
fun BluetoothDevicePickerDialog(
    pairedDevices: List<BluetoothDevice>,
    nearbyDevices: List<BluetoothDevice>,
    isScanning: Boolean,
    onScanRequested: () -> Unit,
    onDeviceSelected: (BluetoothDevice) -> Unit,
    onDismiss: () -> Unit
) {
    MenuDialog(
        icon = Icons.Default.Bluetooth,
        title = "Connect via Bluetooth",
        onDismiss = onDismiss,
        buttons = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
            Button(onClick = onScanRequested, enabled = !isScanning) {
                if (isScanning) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                }
                Text(if (isScanning) "Scanning" else "Scan")
            }
        }
    ) {
        Hint("Make sure the InkBridge desktop app is running and Bluetooth is enabled on your PC.")

        DeviceSection("Paired devices", pairedDevices, onDeviceSelected) {
            Hint("No paired devices found. Pair your PC in Android Bluetooth settings first.")
        }
        DeviceSection("Nearby devices", nearbyDevices, onDeviceSelected) {
            Hint(if (isScanning) "Looking for devices. Make sure the PC is discoverable." else "Tap Scan to look for nearby devices.")
        }
    }
}

// ---------------------------------------------------------------------------
// Internal sub-composables
// ---------------------------------------------------------------------------

@Composable
private fun DeviceSection(
    title: String,
    devices: List<BluetoothDevice>,
    onDeviceSelected: (BluetoothDevice) -> Unit,
    whenEmpty: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (devices.isEmpty()) whenEmpty()
        for (device in devices) DeviceRow(device, onClick = { onDeviceSelected(device) })
    }
}

@SuppressLint("MissingPermission")
@Composable
private fun DeviceRow(device: BluetoothDevice, onClick: () -> Unit) {
    // Use a computer icon for desktop-class devices, phone for others
    val icon = when (device.bluetoothClass?.majorDeviceClass) {
        android.bluetooth.BluetoothClass.Device.Major.COMPUTER -> Icons.Default.Computer
        android.bluetooth.BluetoothClass.Device.Major.PHONE    -> Icons.Default.PhoneAndroid
        else                                                    -> Icons.Default.Bluetooth
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GradientIcon(icon, 24.dp)
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(
                    text = device.name ?: "Unknown Device",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = device.address,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
