package com.inkbridge

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

data class TutorialPage(
    val title: String,
    val icon: ImageVector,
    val text: String
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OnboardingTutorialDialog(
    onDismiss: () -> Unit
) {
    val pages = listOf(
        TutorialPage("USB (Recommended)", Icons.Default.Usb,
            "For professional workflows requiring absolute zero-latency input, the wired USB connection is the gold standard.\n\nInkBridge uses the Android Open Accessory (AOA) protocol to bypass standard network layers, delivering your pen strokes instantly to the desktop.\n\nHow to Connect:\n1. Open the InkBridge Desktop App.\n2. Plug your Android device into your computer.\n3. Accept the prompt on your Android device."),
        TutorialPage("Home Wi-Fi", Icons.Default.Home,
            "The easiest way to draw without a cable: your tablet and computer stay on the Wi-Fi network they already use, and your computer keeps its internet connection.\n\nHow to Connect:\n1. Tap Home WiFi. It shows a password.\n2. In InkBridge on your computer, press Connect via WiFi and enter the password. Next time it is remembered.\n\nStrokes can stutter if the router is busy or far away. In that case, use Wi-Fi Direct or USB. Only use this on networks you trust."),
        TutorialPage("Wi-Fi Direct", Icons.Default.Wifi,
            "If you want to untether without sacrificing speed, Wi-Fi Direct is the fastest option. It creates a dedicated, high-speed tunnel directly between your tablet and your computer.\n\nWhy is it built this way?\nStandard routers and Linux firewalls block inbound connections. Wi-Fi Direct bypasses your local router entirely.\n\nNote: Your computer will disconnect from your home Wi-Fi. Use an Ethernet cable if you need internet access while drawing."),
        TutorialPage("Bluetooth (Backup)", Icons.Default.Bluetooth,
            "Bluetooth is a convenient backup option, but you will notice some latency (30–80ms).\n\nWhy is there a delay?\nA dedicated Bluetooth mouse uses the HID profile, operating at the hardware level. Android forces third-party apps to use the SPP (Serial Port Profile) layer—a protocol designed for file transfers, not real-time drawing. The Android Bluetooth stack adds unavoidable jitter. For serious sessions, use USB or Wi-Fi Direct."),
        TutorialPage("Mapping & Rotation", Icons.Default.Monitor,
            "Map to Screen:\nIn the Desktop App, click on the monitor you want your tablet to control. If your stylus clicks aren't registering, ensure you've mapped to the correct screen!\n\nFixing Tablet Rotation:\nIf you hold your tablet in Portrait mode but draw on a Landscape monitor, your strokes will be swapped. Check the 'Fix Rotation (Swap X/Y)' box in the Advanced Settings to fix this."),
        TutorialPage("Pen Physics", Icons.Default.Edit,
            "Pressure Curve:\nIn the desktop app's Advanced Settings, choose Soft, Linear or Firm, or drag the points to shape how your strokes respond. If you experience 'ghost strokes' while hovering, move the first point slightly to the right to ignore light touches.\n\nThe Pen Button:\nIf your stylus has a side button, it switches to the eraser, even mid-hover. You can make it a right or middle click instead in the desktop app.\n\nFinger or Stylus:\nYou can select stylus input-only from the Android app's main menu to ensure touching the screen with your hand while drawing won't cause any unwanted input. You can also select finger input if that's your preferred input method.")
    )

    val pagerState = rememberPagerState(pageCount = { pages.size })
    val coroutineScope = rememberCoroutineScope()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        DialogCard(
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .fillMaxHeight()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Welcome to InkBridge",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            HorizontalPager(
                state = pagerState,
                pageSpacing = 24.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) { page ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    DialogTitle(pages[page].icon, pages[page].title)
                    pages[page].text.split("\n\n").forEach { Paragraph(it) }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Page indicator: the current one is longer
                Row(modifier = Modifier.weight(1f)) {
                    repeat(pages.size) { page ->
                        val isCurrent = pagerState.currentPage == page
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClickLabel = pages[page].title) {
                                    coroutineScope.launch { pagerState.animateScrollToPage(page) }
                                }
                                .padding(horizontal = 5.dp, vertical = 14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = if (isCurrent) 24.dp else 8.dp, height = 8.dp)
                                    .clip(CircleShape)
                                    .background(if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                            )
                        }
                    }
                }

                val isLast = pagerState.currentPage == pages.size - 1
                Button(
                    onClick = {
                        if (isLast) onDismiss()
                        else coroutineScope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    }
                ) {
                    Text(if (isLast) "Got it!" else "Next")
                }
            }
        }
    }
}

/** A first line that ends in a colon or question mark is a heading. */
@Composable
private fun Paragraph(text: String) {
    val heading = text.substringBefore("\n").takeIf { it != text && (it.endsWith(":") || it.endsWith("?")) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (heading != null) {
            Text(
                text = heading.removeSuffix(":"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = if (heading != null) text.substringAfter("\n") else text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
        )
    }
}
