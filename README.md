# InkBridge

**The high-performance bridge between your Android device and your Linux desktop.**

*(Because Tux deserves a super display, too. If you just switched from Windows and are desperately Googling for a "SuperDisplay alternative for Linux"—welcome home.)*

InkBridge transforms any Android device into a high-precision, system-wide input surface for Linux. Whether you are using a professional S-Pen on a Galaxy Tab, a basic capacitive stylus, or your fingertips, InkBridge maps your raw touch data directly to a virtual Linux digitizer at the kernel level. 

Because it acts as a native hardware input device, it works flawlessly with **any** software on your computer—from creative powerhouses like **Krita, Blender, GIMP, and Inkscape**, to simple whiteboarding tools, PDF annotators, and even general desktop navigation.

**[⬇️ Download the latest release](https://github.com/dagaza/InkBridge/releases/latest)** for Ubuntu, Debian, Mint, Fedora and Android, or see [Installation](#-installation--build).

### 🌐 Wired & Wireless Freedom
Engineered for low latency and professional-grade control, InkBridge offers four ways to connect:
* **USB (AOA):** The gold standard. Bypasses standard network layers for a rock-solid wired connection with the fastest response.
* **Home Wi-Fi:** Draw over the network your devices are already on, and keep your internet connection.
* **Wi-Fi Direct:** Fast and cable-free, without a router. The tablet creates its own encrypted network, and there is nothing to set up in your firewall.
* **Bluetooth:** A convenient, completely wireless backup option for quick sketching and casual navigation on the go.

#### Desktop UI
![InkBridge-Desktop UI Screenshot](docs/screenshot.png)

#### Android Tablet UI
![Inkbridge-Android UI Screenshot](docs/android_screenshot.png)

## ✨ Key Features

* **Universal Input:** Supports S-Pen (Pressure/Tilt), capacitive styluses, and finger input.
* **Wired and Wireless:** USB through the **Android Open Accessory (AOA)** protocol, home Wi-Fi, Wi-Fi Direct and Bluetooth. Wi-Fi reconnects by itself after a drop.
* **Professional-Grade Input Support:**
    * **Editable Pressure Curve:** Drag the curve to match your hand, or start from a preset (4096 levels).
    * **True 3D Tilt:** Projects Android sensor data to standard Linux EV_ABS tilt axes (-90° to +90°).
    * **Reliable Eraser:** "Clean Handover" protocol ensures 100% reliable tool switching between Pen and Eraser during hover or active strokes.
    * **Programmable Pen Button:** Eraser, right click, middle click or nothing.
    * **Palm Rejection:** The pen takes over from a resting hand. In stylus-only mode, touches are ignored altogether.
* **Linux Native Virtual Driver:** Creates a system-level `uinput` device ("pen-emu") compatible with X11 and Wayland (libinput). Use your stylus as a mouse.
* **Modern Desktop UI (Qt/QML):**
    * **Multi-Monitor Mapping:** Select exactly which screen the tablet maps to.
    * **Keep Proportions:** Circles stay circles, even if the tablet and the screen have different shapes.
    * **Rotation Correction:** Swap X/Y axes for landscape/portrait mismatches.
    * **Theming:** Built-in Dark and Light modes for both the desktop and Android apps.
* **Zero Bloat:** Minimalistic UI and software implementation

## 🛠️ Architecture

InkBridge is a complete modernization of the Linux-Android drawing pipeline:

1.  **Android App (Sender):** Written in **Kotlin**. Captures raw `MotionEvent` data, converts Tilt/Orientation radians to degrees, and streams packed binary structs over USB, Wi-Fi or Bluetooth.
2.  **Linux Desktop Client (Receiver):** Written in **C++20** with **Qt/QML**. Connects to the tablet, decodes the stream, and injects events into the Linux kernel via `uinput`.

### Home Wi-Fi or Wi-Fi Direct?
**Home Wi-Fi** is the easiest: both devices stay on the network they already use. Strokes pass through your router, so they can stutter when it is busy or far away. **Wi-Fi Direct** connects the two devices without a router, which is faster and works anywhere, but your PC leaves its current Wi-Fi network meanwhile.

In both modes the tablet listens and the PC connects *outbound*, so no port has to be opened in the PC's firewall. Every tablet generates its own random password, and both sides must prove they know it before any pen input is accepted.

Wi-Fi Direct is encrypted. On home Wi-Fi the pen data itself is not, so somebody already on the same network could read or tamper with it. Use it only on networks you trust, not on public Wi-Fi.

## 🚀 Installation & Build

### **Option 1: The Quick Way (Recommended)**
Get both parts from the [latest release](https://github.com/dagaza/InkBridge/releases/latest).

**On your PC,** download the package for your distribution and install it. It sets up device permissions for you.

```bash
sudo apt install ./inkbridge_*_amd64.deb     # Ubuntu 22.04, Debian 12, Mint 21, or newer
sudo dnf install ./inkbridge-*.x86_64.rpm    # Fedora
```

On Arch, build the included `PKGBUILD` with `makepkg -si` (it needs `qt5-connectivity` from the AUR).

**On your tablet or phone** (Android 7 or newer), download and open `InkBridge-*.apk`. Android asks you to allow installing apps from your browser or file manager first.

When you update, update both. Wi-Fi in version 1.1.0 and newer doesn't work with 1.0.0.

### **Option 2: Building from Source**

#### Prerequisites
* **Qt 5.15** (Quick, Svg, Network, Bluetooth). Qt 6 is not supported yet.
* **libusb-1.0** (Development headers)
* **CMake 3.16+** and a **C++20** compiler (GCC/Clang)

#### Building the Linux Client
```bash
git clone https://github.com/dagaza/InkBridge.git
cd InkBridge

# Install dependencies (Ubuntu/Debian example)
sudo apt install build-essential cmake pkg-config qtbase5-dev qtdeclarative5-dev \
    libqt5svg5-dev qtconnectivity5-dev libusb-1.0-0-dev \
    qml-module-qtquick-controls2 qml-module-qtquick-layouts \
    qml-module-qtquick-window2 qml-module-qtgraphicaleffects

cmake -S inkbridge-desktop -B inkbridge-desktop/build
cmake --build inkbridge-desktop/build -j$(nproc)

# Optional: run the tests
ctest --test-dir inkbridge-desktop/build --output-on-failure

# Install the program, launcher and device permissions
sudo ./INSTALL.sh
```

#### Building the Android App
Open `inkbridge-android` in Android Studio, or with JDK 17+ run `./gradlew testDebugUnitTest assembleDebug` inside it.

#### Device Permissions
InkBridge runs without root. The packages and `INSTALL.sh` install [`70-inkbridge.rules`](inkbridge-desktop/assets/70-inkbridge.rules), which lets the logged-in user create the virtual tablet (`/dev/uinput`) and talk to Android devices over USB. To do it by hand:

```bash
sudo cp inkbridge-desktop/assets/70-inkbridge.rules /etc/udev/rules.d/
sudo modprobe uinput
sudo udevadm control --reload-rules
sudo udevadm trigger
```

## 🎮 Usage

Install both apps, open InkBridge on your PC and your tablet, and choose how to connect:

### Via USB (Recommended, Fastest Response):
* Connect your device via USB
* Accept the *"Open with InkBridge"* prompt on your Android device (confirmation window will appear when plugging in the USB cable). If it doesn't appear, open the app and tap *USB*
* Start drawing
* *Tablet not detected?* Pick it under "Tablet not detected over USB?" at the bottom of the desktop app. This is needed for some brands, such as Lenovo and ASUS.

### Via Home Wi-Fi (Easiest Wireless):
* Make sure the tablet and the PC are on the same network
* Tap *Home WiFi* on the Android app. It shows a password and an address
* Press *Connect via WiFi* on the desktop app and enter that password. It is remembered for next time
* *Tablet not found?* The desktop app then asks for the address. Some routers, guest networks and firewalls block the automatic search; guest networks often block the connection altogether, in which case use Wi-Fi Direct.

### Via Wi-Fi Direct (Fastest Wireless):
* Tap *WiFi Direct* on the Android app. It shows a network name and a password
* Press *Connect via WiFi* on the desktop app and enter that password
* In your PC's Wi-Fi settings, join the network (`DIRECT-IB-InkBridge-…`) with the same password
* Drawing starts by itself, and reconnects by itself if the signal drops. The password is remembered, so next time you only need to join the network (on Android 9 and older it changes every time)
* *Note: Your PC will disconnect from your current Wi-Fi connection. It is highly recommended to use an Ethernet connection for your PC if you need internet access while drawing.*

### Via Bluetooth (Backup Option):
* Pair your tablet and PC in your system Bluetooth settings
* Press *Start Bluetooth* on the desktop app
* Tap *Bluetooth* on the Android app and select your PC in the list

### Advanced Controls
* **Stylus Only:** Tap the hand icon at the top right of the Android app to ignore fingers and palms. It turns into a pencil while this is on.
* **Pressure Curve:** Choose *Soft*, *Linear* or *Firm*, or drag the points. The first point sets how light a touch still registers, the last one how hard you have to press for full thickness. A green dot shows your current pressure while you draw.
* **Pen Button:** Makes the button on the side of the pen an eraser (default), a right click, a middle click, or nothing. The eraser end of a pen, if it has one, always erases.
* **Keep Proportions:** Makes circles stay circles when the tablet and the screen have different shapes. The whole screen stays reachable; a strip along two edges of the tablet goes unused instead. Off by default.
* **Fix Rotation (Swap X/Y):** For holding the tablet upright while drawing on a landscape screen, or the other way around.
* **Reset Connection:** If the device gets stuck or the USB handle is busy, click the "Reset Connection" button in the sidebar to force a USB bus reset and driver re-attachment.

## 🔧 Troubleshooting

**"Error claiming interface: LIBUSB_ERROR_BUSY"**
This happens if the Linux kernel (`cdc_acm` or `usbfs`) grabs the Android device before InkBridge does.
* *Fix:* InkBridge includes an auto-detach feature. If this persists, click the **Reset Connection** button in the sidebar.

**Home Wi-Fi drops as soon as you draw, then reconnects after about 10 seconds**
Tablets try to set up a direct link (TDLS) to the PC when there is a lot of traffic. Some Wi-Fi drivers on Linux fail at that, for example `mt7921e` (MediaTek MT7921 and MT7922), and the tablet can't reach the PC until it gives up.
* *Fix:* InkBridge notices this and offers a *Fix it* button, which turns TDLS off on your PC. You can undo it in the Advanced Settings.
* *By hand:* `sudo /usr/lib/inkbridge/wifi-fix on` (and `off` to undo). This needs NetworkManager with wpa_supplicant.
* *Without changing anything:* use Wi-Fi Direct or USB.

**Stylus moves but doesn't click/draw**
* *Fix:* Ensure you have set the "Map to Screen" option correctly in the UI. If the coordinates are out of bounds relative to the selected monitor, clicks may be rejected.

**Tilt is inverted**
* *Fix:* Update both apps; versions up to 1.0.0 reported tilt incorrectly. If the tablet is turned relative to the PC screen, also check "Fix Rotation (Swap X/Y)" in the Advanced Settings.

**Bluetooth feels a bit laggy or "floaty"**
* Fix: This is unfortunately an unavoidable hardware limitation. Standard Bluetooth mice use the HID profile (7-15ms latency), which operates at the hardware controller level. InkBridge must use the SPP/RFCOMM profile (30-80ms with 150ms spikes) because Android does not expose HID for custom data streams. The delay happens inside Android's internal radio scheduler, not the app. If you need lower latency, switch to Wi-Fi Direct or USB.

## ☕ Support InkBridge

InkBridge is free and open source, without ads or locked features. If it is useful to you, you can support its continued development:

* **[Buy me a coffee on Ko-fi](https://ko-fi.com/dagaza)**
* **Star the project** on GitHub, so that others can find it.
* **[Report a problem or suggest a feature](https://github.com/dagaza/InkBridge/issues).** Mentioning your tablet and Linux distribution helps a lot.

## ❤️ Acknowledgments & Credits

This project was originally inspired by the "Android Virtual Pen" application.

While the original project is no longer maintained, it served as the proof-of-concept for USB AOA digitizer communication. **InkBridge** represents a total rewrite and modernization of that original concept:

* **Refactored Android App:** Complete rewrite from Java to **Kotlin**, optimizing the event loop and sensor data processing.
* **Refactored Desktop Client:** Complete rewrite from legacy C++ to **C++20**, improving memory safety and concurrency.
* **Modern UI:** Replaced the archaic GTK/X11 interface with a fluid, hardware-accelerated **Qt Quick (QML)** interface.
* **New In-App Features:** Added support for **Multi-Monitor Mapping**, **3D Tilt** (Tilt X/Y), and **Eraser Button** support (Linux Kernel Tool Switching).
* **New Connectivity Features:** Beyond vastly improving the over-USB experience, we have also added full **Bluetooth**, **Wi-Fi Direct (P2P)** and **home Wi-Fi** support.

## 📄 License

This project is licensed under the **GNU Affero General Public License, version 3 or later (AGPL-3.0-or-later)**, like the "Android Virtual Pen" project it is based on.

You are free to:

* Use the software for any purpose
* Study how the software works and modify it
* Redistribute copies
* Distribute modified versions

Under the following terms:
* Any derivative work must also be licensed under AGPL-3.0
* The full source code must be made available when distributing the software
* If you let others use a modified version over a network, you must offer them its source code as well
* License notices and copyright statements must be preserved

This project is distributed **without any warranty**, including without implied warranties of merchantability or fitness for a particular purpose. See the full license text for details.

The complete license text is available in the [LICENSE](LICENSE) file in this repository or at https://www.gnu.org/licenses/agpl-3.0.html 
