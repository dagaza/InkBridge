#include "backend.h"
#include "linux-adk.h"
#include <libusb-1.0/libusb.h>
#include <QDir>
#include <QFileInfo>
#include <QProcess>
#include <QStandardPaths>
#include <QFile>
#include <algorithm>
#include <iostream> // For std::cout if needed, though qDebug is preferred for Qt
#include "accessory.h"
#include "debugflag.h"
// AOA Protocol Constants
#define AOA_GET_PROTOCOL    51
#define AOA_SEND_STRING     52
#define AOA_START           53

// Request Types
#define AOA_READ_TYPE   (LIBUSB_ENDPOINT_IN  | LIBUSB_REQUEST_TYPE_VENDOR | LIBUSB_RECIPIENT_DEVICE)
#define AOA_WRITE_TYPE  (LIBUSB_ENDPOINT_OUT | LIBUSB_REQUEST_TYPE_VENDOR | LIBUSB_RECIPIENT_DEVICE)

Backend::Backend(QObject *parent) 
    : QObject(parent)
    , m_status("Ready")     
    , m_connected(false)
    , m_wifiRunning(false) 
    , m_swapAxis(false)
    , m_autoScanRunning(false) // Initialize flag
    , m_bluetoothRunning(false)
{
    m_displayTranslator = new DisplayScreenTranslator();
    m_pressureTranslator = new PressureTranslator();
    m_stylus = new VirtualStylus(m_displayTranslator, m_pressureTranslator);

    // VirtualStylus locks internally, so each transport can call it directly
    // from its own thread.
    m_wifiClient = new WifiClient();
    for (PacketDecoder *decoder : {&m_wifiClient->decoder, &m_bluetoothDecoder}) {
        decoder->onEvent     = [this](AccessoryEventData &e) { m_stylus->handleAccessoryEventData(&e); };
        decoder->onHeartbeat = [this] { m_stylus->noteStreamAlive(); };
        decoder->onTabletSize = [this](int w, int h) { m_stylus->setTabletSize(w, h); };
    }
    m_wifiClient->onStreamEnded = [this] { m_stylus->releasePen(); };

    // The checks below ignore signals still queued when the user disconnects.
    connect(m_wifiClient, &WifiClient::connected, this, [this](const QString &tablet) {
        if (!m_wifiRunning) return;
        const bool direct = WifiClient::isDirectAddress(QHostAddress(tablet));
        rememberWifiAddress(direct ? m_wifiAddress : tablet, false);
        updateStatus(direct ? "Connected via WiFi Direct" : "Connected via Home WiFi", true);
    });
    connect(m_wifiClient, &WifiClient::notFound, this, [this] {
        if (m_wifiRunning) rememberWifiAddress(m_wifiAddress, true);
    });
    connect(m_wifiClient, &WifiClient::disconnected, this, [this] {
        if (m_wifiRunning) updateStatus("WiFi: Connection lost. Reconnecting...", false);
    });
    connect(m_wifiClient, &WifiClient::statusChanged, this, [this](const QString &msg) {
        if (m_wifiRunning) updateStatus(msg, false);
    });
    connect(m_wifiClient, &WifiClient::passwordRejected, this, [this] {
        if (m_wifiRunning)
            updateStatus("WiFi: The tablet did not accept this password. Enter the one it shows.", false);
    });
    connect(m_wifiClient, &WifiClient::losesTabletWhileDrawing, this, [this](const QString &interface) {
        const QString device = "/sys/class/net/" + interface;
        reportWifiProblem(QFile::exists(device + "/phy80211"),
                          QFileInfo(QFileInfo(device + "/device/driver").symLinkTarget()).fileName());
    });
    connect(&m_wifiThread, &QThread::finished, m_wifiClient, &QObject::deleteLater);
    m_wifiClient->moveToThread(&m_wifiThread);
    m_wifiThread.setObjectName("inkbridge-wifi");
    m_wifiThread.start(QThread::TimeCriticalPriority);

    setupInputDevice();

    m_bluetoothServer = new BluetoothServer(this);

    connect(m_bluetoothServer, &BluetoothServer::clientConnected,
            this, [this](QString address) {
        m_bluetoothDecoder.reset();
        qDebug() << "[BT] Client connected from" << address;
        updateStatus("Connected via Bluetooth (" + address + ")", true);
    });

    connect(m_bluetoothServer, &BluetoothServer::clientDisconnected,
            this, [this]() {
        qDebug() << "[BT] Client disconnected";
        m_stylus->releasePen();
        updateStatus("Bluetooth Listening...", false);
    });

    connect(m_bluetoothServer, &BluetoothServer::dataReceived,
            this, [this](const QByteArray &data) { m_bluetoothDecoder.feed(data.constData(), data.size()); });

    connect(m_bluetoothServer, &BluetoothServer::serverError,
            this, [this](QString msg) {
        qDebug() << "[BT] Server error:" << msg;
        updateStatus("Bluetooth Error: " + msg, false);
        m_bluetoothRunning = false;
        emit bluetoothStatusChanged();
    });

    // Everything the info text depends on
    connect(m_stylus, &VirtualStylus::tabletSizeChanged, this, &Backend::proportionsInfoChanged);
    connect(this, &Backend::settingsChanged, this, &Backend::proportionsInfoChanged);
    connect(this, &Backend::selectedScreenChanged, this, &Backend::proportionsInfoChanged);

    loadSettings();
    refreshScreens();

    // Queued, so Qt has finished updating its screen list when we read it.
    connect(qGuiApp, &QGuiApplication::screenAdded, this, &Backend::refreshScreens, Qt::QueuedConnection);
    connect(qGuiApp, &QGuiApplication::screenRemoved, this, &Backend::refreshScreens, Qt::QueuedConnection);

    // OPTIONAL: Start scanning immediately on launch
    startAutoConnect(); 
}

Backend::~Backend() {
    stopAutoConnect(); // Stop thread safely
    if (m_bluetoothServer) {
        m_bluetoothServer->stopServer();
    }

    m_wifiThread.quit();
    m_wifiThread.wait(); // Also deletes the client

    delete m_stylus;
    delete m_displayTranslator;
    delete m_pressureTranslator;
}

// --- Getters ---
QStringList Backend::screenList() const { return m_screenNames; }
QVariantList Backend::screenGeometries() const { return m_screenGeometriesVariant; }
QString Backend::connectionStatus() const { return m_status; }
bool Backend::isConnected() const { return m_connected; }
QStringList Backend::usbDevices() const { return m_usbDeviceNames; }
bool Backend::isWifiRunning() const { return m_wifiRunning; }
bool Backend::isBluetoothRunning() const { return m_bluetoothRunning; }
bool Backend::swapAxis() const { return m_swapAxis; }

// --- Logic ---
void Backend::loadSettings() {
    if (m_settings.contains("pressureCurve")) {
        setPressureCurve(PressureCurve::fromString(m_settings.value("pressureCurve").toString()));
    } else {
        // Older versions had two sliders instead of a curve
        setPressureCurve(PressureCurve::fromSliders(m_settings.value("pressureSensitivity", 50).toInt(),
                                                    m_settings.value("minPressure", 0).toInt()));
    }
    setPenButton(m_settings.value("penButton", 0).toInt());
    setSwapAxis(m_settings.value("swapAxis", false).toBool());
    setDarkMode(m_settings.value("darkMode", false).toBool());
    setKeepProportions(m_settings.value("keepProportions", false).toBool());
    m_preferredScreen = m_settings.value("screen").toString();
    m_wifiPassword = m_settings.value("wifiPassword").toString();
    m_wifiAddress = m_settings.value("wifiAddress").toString();
}

void Backend::setupInputDevice() {
    m_inputError = m_stylus->initializeStylus();
    if (!m_inputError.isEmpty()) qWarning() << "[Backend]" << m_inputError;
    emit inputErrorChanged();
}

void Backend::refreshScreens() {
    m_screenNames.clear();
    m_screenRects.clear();
    m_screenGeometriesVariant.clear();
    QRect totalRect;

    const auto screens = QGuiApplication::screens();
    int i = 1;
    for (QScreen *screen : screens) {
        connect(screen, &QScreen::geometryChanged, this, &Backend::refreshScreens, Qt::UniqueConnection);
        QRect geom = screen->geometry();
        m_screenRects.append(geom);
        
        // Populate QML friendly map
        QVariantMap map;
        map["x"] = geom.x();
        map["y"] = geom.y();
        map["width"] = geom.width();
        map["height"] = geom.height();
        map["name"] = QString::number(i);
        m_screenGeometriesVariant.append(map);
        
        m_screenNames.append(QString("Screen %1: %2 (%3x%4)")
                             .arg(i++)
                             .arg(screen->name())
                             .arg(geom.width())
                             .arg(geom.height()));
        
        totalRect = totalRect.united(geom);
    }
    m_stylus->setTotalDesktopGeometry(totalRect);
    emit screenListChanged();

    // Go back to the chosen monitor whenever it is available.
    int index = 0;
    for (int s = 0; s < screens.size(); ++s) {
        if (screens[s]->name() == m_preferredScreen) index = s;
    }
    applyScreen(index);
}

void Backend::selectScreen(int index) {
    const auto screens = QGuiApplication::screens();
    if (index < 0 || index >= screens.size()) return;
    m_preferredScreen = screens[index]->name();
    m_settings.setValue("screen", m_preferredScreen);
    applyScreen(index);
}

void Backend::applyScreen(int index) {
    if (index < 0 || index >= m_screenRects.size()) return;
    m_stylus->setTargetScreen(m_screenRects[index]);
    m_selectedScreen = index;
    emit selectedScreenChanged();
    qDebug() << "Selected Screen Index:" << index;
}

void Backend::refreshUsbDevices() {
    m_usbDeviceNames.clear();
    m_usbDeviceIds.clear();

    libusb_context *ctx = nullptr;
    libusb_device **devs = nullptr;
    
    if (libusb_init(&ctx) < 0) return;
    
    ssize_t cnt = libusb_get_device_list(ctx, &devs);
    if (cnt < 0) { libusb_exit(ctx); return; }

    for (ssize_t i = 0; i < cnt; i++) {
        libusb_device *dev = devs[i];
        struct libusb_device_descriptor desc;
        if (libusb_get_device_descriptor(dev, &desc) < 0) continue;
        if (desc.bDeviceClass == LIBUSB_CLASS_HUB) continue;

        char idStr[10];
        sprintf(idStr, "%04x:%04x", desc.idVendor, desc.idProduct);
        
        libusb_device_handle *handle = nullptr;
        unsigned char product[256] = "USB Device";
        if (libusb_open(dev, &handle) == 0) {
            if (desc.iProduct) {
                libusb_get_string_descriptor_ascii(handle, desc.iProduct, product, sizeof(product));
            }
            libusb_close(handle);
        }
        
        m_usbDeviceNames.append(QString("%1 [%2]").arg((char*)product).arg(idStr));
        m_usbDeviceIds.append(QString(idStr));
    }
    
    libusb_free_device_list(devs, 1);
    libusb_exit(ctx);
    emit usbDevicesChanged();
}

void Backend::connectDevice(int deviceIndex) {
    if (deviceIndex < 0 || deviceIndex >= m_usbDeviceIds.size()) {
        updateStatus("Invalid Device Selected", false);
        return;
    }
    // The auto-connect thread owns the USB connection; just tell it to accept
    // this device too on its next pass.
    {
        std::lock_guard<std::mutex> lock(m_requestedUsbMutex);
        m_requestedUsbId = m_usbDeviceIds[deviceIndex];
    }
    updateStatus("Connecting to " + m_usbDeviceNames[deviceIndex] + "...", false);
}

// --- Restored Features ---

void Backend::setPressureCurve(const PressureCurve &curve) {
    m_pressureCurve = curve;
    m_pressureTranslator->setCurve(curve);
    m_settings.setValue("pressureCurve", curve.toString());
    emit pressureCurveChanged();
}

void Backend::movePressurePoint(int index, double x, double y) {
    PressureCurve curve = m_pressureCurve;
    curve.movePoint(index, QPointF(x, y));
    setPressureCurve(curve);
}

QVariantList Backend::pressurePoints() const {
    QVariantList list;
    for (const QPointF &p : m_pressureCurve.points()) list << p;
    return list;
}

QVariantList Backend::pressureCurveSamples() const {
    QVariantList list;
    for (int i = 0; i <= 200; ++i) list << m_pressureCurve.evaluate(i / 200.0);
    return list;
}

static const PressureCurve PRESSURE_PRESETS[] = {
    PressureCurve::soft(), PressureCurve(), PressureCurve::firm()
};

int Backend::pressurePreset() const {
    const auto it = std::find(std::begin(PRESSURE_PRESETS), std::end(PRESSURE_PRESETS), m_pressureCurve);
    return it == std::end(PRESSURE_PRESETS) ? -1 : int(it - std::begin(PRESSURE_PRESETS));
}

void Backend::setPressurePreset(int preset) {
    if (preset >= 0 && preset < int(std::size(PRESSURE_PRESETS))) setPressureCurve(PRESSURE_PRESETS[preset]);
}

void Backend::setPenButton(int function) {
    if (function < 0 || function > int(VirtualStylus::PenButton::Nothing)) function = 0;
    m_penButton = function;
    m_stylus->setPenButton(static_cast<VirtualStylus::PenButton>(function));
    m_settings.setValue("penButton", function);
    emit settingsChanged();
}

void Backend::setSwapAxis(bool swap) {
    m_swapAxis = swap;
    m_stylus->setSwapAxis(swap);
    m_settings.setValue("swapAxis", swap);
    emit settingsChanged();
}

void Backend::setKeepProportions(bool keep) {
    m_keepProportions = keep;
    m_stylus->setKeepProportions(keep);
    m_settings.setValue("keepProportions", keep);
    emit settingsChanged();
}

QString Backend::proportionsInfo() const {
    if (!m_keepProportions)
        return "Off: the tablet is stretched to fill the screen, so circles may look like ovals.";
    if (m_stylus->tabletSize().isEmpty())
        return "Takes effect when you first touch the tablet. Needs the current InkBridge app on it.";

    const QSizeF area = m_stylus->activeArea();
    const int unusedWidth  = qRound((1 - area.width())  * 100);
    const int unusedHeight = qRound((1 - area.height()) * 100);
    if (unusedWidth > 0)
        return QString("%1% of the tablet's width is unused, split between its left and right edges.").arg(unusedWidth);
    if (unusedHeight > 0)
        return QString("%1% of the tablet's height is unused, split between its top and bottom edges.").arg(unusedHeight);
    return "The tablet and the screen have the same shape, so all of it is used.";
}

void Backend::setDarkMode(bool dark) {
    m_darkMode = dark;
    m_settings.setValue("darkMode", dark);
    emit settingsChanged();
}

void Backend::toggleWifi() {
    m_wifiRunning = !m_wifiRunning;

    if (m_wifiRunning) {
        startWifiClient();
    } else {
        m_wifiClient->stop();
        rememberWifiAddress(m_wifiAddress, false);
        updateStatus("WiFi Stopped", false);
    }

    emit wifiStatusChanged();
}

void Backend::startWifiClient() {
    if (m_wifiPassword.isEmpty()) {
        updateStatus("WiFi: Tap one of the WiFi buttons on the tablet, then enter the password it shows.", false);
    } else {
        m_wifiClient->start(m_wifiPassword, QHostAddress(m_wifiAddress));
    }
}

void Backend::rememberWifiAddress(const QString &address, bool needed) {
    m_wifiAddress = address;
    m_wifiAddressNeeded = needed;
    m_settings.setValue("wifiAddress", address);
    emit wifiAddressChanged();
}

// See packaging/wifi-fix for what the problem and the fix are.
static const QString WIFI_FIX_HELPER = "/usr/lib/inkbridge/wifi-fix";
static const QString WIFI_FIX_HOOK   = "/etc/NetworkManager/dispatcher.d/90-disable-tdls";

bool Backend::wifiFixInstalled() const { return QFile::exists(WIFI_FIX_HOOK); }

void Backend::reportWifiProblem(bool wireless, const QString &driver) {
    if (m_wifiProblemDismissed || m_wifiFixBusy) return;

    const QString alternative = "On the tablet, use WiFi Direct or USB instead.";
    const bool canFix = QFile::exists(WIFI_FIX_HELPER)
        && QFileInfo(WIFI_FIX_HOOK).dir().exists()
        && !QStandardPaths::findExecutable("pkexec").isEmpty()
        && !(QStandardPaths::findExecutable("wpa_cli").isEmpty()
             && QStandardPaths::findExecutable("wpa_cli", {"/usr/sbin", "/sbin"}).isEmpty());

    if (!wireless || wifiFixInstalled()) {
        // A PC on a cable can't have this problem, and a fixed one shouldn't.
        setWifiProblem("The WiFi signal may be weak where the tablet is, or the router may be busy. "
                       "If it keeps happening: " + alternative, false);
        return;
    }
    // Seen on this driver. Others may do the same, but there it may as well be the signal.
    const QString cause = driver.startsWith("mt7921")
        ? "This PC's WiFi card is known to do this: it fails when the tablet tries to talk to it directly "
          "instead of through the router."
        : "Some WiFi cards do this: they fail when the tablet tries to talk to them directly instead of "
          "through the router. A weak signal can also be the reason.";
    setWifiProblem(cause + (canFix
        ? " InkBridge can turn such direct links off on this PC. Hardly anything else uses them, and you "
          "can undo it in the Advanced Settings. Or, on the tablet, use WiFi Direct or USB instead."
        : " " + alternative + " The README explains how to fix it by hand."), canFix);
}

void Backend::setWifiProblem(const QString &text, bool offerFix) {
    m_wifiProblem = text;
    m_wifiFixOffered = offerFix;
    emit wifiFixChanged();
}

void Backend::dismissWifiProblem() {
    m_wifiProblemDismissed = true;
    setWifiProblem("", false);
}

void Backend::runWifiFix(bool on) {
    if (m_wifiFixBusy) return;
    m_wifiFixBusy = true;
    emit wifiFixChanged();

    auto *process = new QProcess(this);
    auto finish = [this, process, on](int exitCode) {
        process->deleteLater();
        m_wifiFixBusy = false;
        if (exitCode == 0) {
            setWifiProblem(on ? "Done. Draw a few long strokes to see whether it helped." : "", false);
        } else if (exitCode == 126) {
            emit wifiFixChanged(); // Password dialog closed: leave everything as it was
        } else if (exitCode == 3) {
            setWifiProblem("This system's WiFi service doesn't allow this change. "
                           "On the tablet, use WiFi Direct or USB instead.", false);
        } else {
            setWifiProblem("The WiFi setting could not be changed. You can try again, or use WiFi Direct "
                           "or USB on the tablet instead.", on);
        }
    };
    connect(process, QOverload<int, QProcess::ExitStatus>::of(&QProcess::finished), this,
            [finish](int code, QProcess::ExitStatus status) { finish(status == QProcess::NormalExit ? code : -1); });
    connect(process, &QProcess::errorOccurred, this, [finish](QProcess::ProcessError error) {
        if (error == QProcess::FailedToStart) finish(-1); // finished() is not emitted then
    });
    process->start("pkexec", {WIFI_FIX_HELPER, on ? "on" : "off"});
}

void Backend::setWifiAddress(const QString &text) {
    const QHostAddress address(text.trimmed());
    if (address.protocol() != QAbstractSocket::IPv4Protocol) {
        updateStatus("WiFi: That is not an address. It looks like 192.168.0.20.", false);
        return;
    }
    rememberWifiAddress(address.toString(), true);
    if (m_wifiRunning) startWifiClient();
}

void Backend::setWifiPassword(const QString &password) {
    m_wifiPassword = password.trimmed();
    m_settings.setValue("wifiPassword", m_wifiPassword);
    m_settings.sync();
    // Keep it from other users of this PC
    QFile::setPermissions(m_settings.fileName(), QFile::ReadOwner | QFile::WriteOwner);
    emit wifiPasswordChanged();

    if (m_wifiRunning) startWifiClient();
}

void Backend::toggleBluetooth() {
    m_bluetoothRunning = !m_bluetoothRunning;

    if (m_bluetoothRunning) {
        bool started = m_bluetoothServer->startServer();
        if (started) {
            updateStatus("Bluetooth Listening (Waiting for Tablet...)", false);
        } else {
            // startServer() already emitted serverError with the reason.
            m_bluetoothRunning = false;
        }
    } else {
        m_bluetoothServer->stopServer();
        m_stylus->releasePen();
        updateStatus("Bluetooth Stopped", false);
    }

    emit bluetoothStatusChanged();
}

void Backend::toggleDebug(bool enable) {
    InkBridge::debugMode = enable;
    qDebug() << "Debug Mode:" << enable;
}

void Backend::resetDefaults() {
    // Go through the setters so the pen input is updated as well.
    setPressureCurve(PressureCurve());
    setPenButton(0);
    setSwapAxis(false);
    setKeepProportions(false);
    qDebug() << "Defaults Reset";
}

void Backend::updateStatus(QString msg, bool connected) {
    m_status = msg;
    m_connected = connected;
    emit connectionStatusChanged();
    emit isConnectedChanged();
}

void Backend::postStatus(const QString &msg, bool connected) {
    QMetaObject::invokeMethod(this, [=, this] { updateStatus(msg, connected); }, Qt::QueuedConnection);
}

// --- NEW: Auto-Connect Implementation ---

void Backend::startAutoConnect() {
    if (m_autoScanRunning) {
        qDebug() << "[AutoConnect] Already running. Ignoring start request.";
        return;
    }
    
    qDebug() << "[AutoConnect] Starting background service...";
    m_autoScanRunning = true;
    updateStatus("Scanning for tablet...", false);
    
    m_autoScanThread = std::thread(&Backend::autoConnectLoop, this);
}

void Backend::stopAutoConnect() {
    qDebug() << "[AutoConnect] Stopping background service...";
    m_autoScanRunning = false;
    InkBridge::stop_acc = true; // Break the blocking capture loop
    
    if (m_autoScanThread.joinable()) {
        m_autoScanThread.join();
        qDebug() << "[AutoConnect] Thread joined and stopped.";
    }
}

bool Backend::trySwitchToAccessoryMode(libusb_device *dev, libusb_device_handle *handle) {
            uint16_t protocolVer = 0;
            
            // 1. Check if device supports AOA
            int res = libusb_control_transfer(handle, AOA_READ_TYPE, AOA_GET_PROTOCOL, 0, 0, (unsigned char*)&protocolVer, 2, 1000);
            
            // If error or version < 1, it's not an AOA-compatible device
            if (res < 0 || protocolVer < 1) return false;

            qDebug() << "[AutoConnect] Found Android Device (Protocol v" << protocolVer << "). Switching...";

            // 2. Define your strings (Must match what's in your Android App's accessory_filter.xml if you have one, 
            //    or simply match the Config struct in linux-adk.h)
            const char* manuf = "dzadobrischi";
            const char* model = "InkBridgeHost";
            const char* desc  = "InkBridge Desktop Client";
            const char* ver   = "1.0";
            const char* url   = "https://github.com/dagaza/InkBridge";
            const char* serial= "INKBRIDGE001";

            // 3. Send Strings (Index 0-5)
            auto sendString = [&](uint16_t idx, const char* str) {
                libusb_control_transfer(handle, AOA_WRITE_TYPE, AOA_SEND_STRING, 0, idx, (unsigned char*)str, strlen(str) + 1, 1000);
            };

            sendString(0, manuf);
            sendString(1, model);
            sendString(2, desc);
            sendString(3, ver);
            sendString(4, url);
            sendString(5, serial);

            // 4. Send Start Command (This causes the device to disconnect and reappear as 0x18D1)
            libusb_control_transfer(handle, AOA_WRITE_TYPE, AOA_START, 0, 0, nullptr, 0, 1000);
            
            return true; // We successfully sent the switch command
        }

void Backend::autoConnectLoop() {
    qDebug() << "[AutoConnect] Thread started. Loop entering...";

    while (m_autoScanRunning) {
        
        // 1. Scan
        qDebug() << "[AutoConnect] Scanning USB bus..."; // Comment out to reduce spam if too frequent
        QString deviceId = scanForInkBridgeDevice();

        if (!deviceId.isEmpty()) {
            qDebug() << "[AutoConnect] >>> DEVICE FOUND: " << deviceId;
            
            // 2. Connect
            postStatus("Tablet found! Connecting...", false);

            InkBridge::stop_acc = false; 
            InkBridge::UsbConnection connection;
            connection.onConnected = [this] { postStatus("Connected via USB", true); };

            qDebug() << "[AutoConnect] Engaging Capture Mode (Blocking)...";
            // This line blocks until the device is unplugged or error occurs
            int res = connection.startCapture(deviceId.toStdString(), m_stylus);

            qDebug() << "[AutoConnect] <<< DISCONNECTED. Return Code:" << res;

            // 3. Handle Disconnect
            postStatus("Disconnected (Code " + QString::number(res) + "). Scanning...", false);
            
            // Cooldown to prevent crazy loops
            std::this_thread::sleep_for(std::chrono::seconds(1));

        } else {
            // 4. Wait
            // No device found, sleep for 1s
            std::this_thread::sleep_for(std::chrono::seconds(1));
        }
    }
    qDebug() << "[AutoConnect] Loop exited.";
}

void Backend::forceUsbReset() {
    qDebug() << "[Backend] User requested Manual USB Reset.";
    
    // 1. Tell the background loop to stop capturing momentarily
    InkBridge::stop_acc = true; 
    
    // 2. Find the device again to get a fresh handle for resetting
    // We reuse the scanning logic essentially, but just to find the VID/PID
    libusb_context *ctx = nullptr;
    if (libusb_init(&ctx) < 0) return;

    libusb_device **devs = nullptr;
    ssize_t cnt = libusb_get_device_list(ctx, &devs);
    
    for (ssize_t i = 0; i < cnt; i++) {
        libusb_device *dev = devs[i];
        struct libusb_device_descriptor desc;
        if (libusb_get_device_descriptor(dev, &desc) < 0) continue;

        // Check for Google Accessory ID (The one we are currently connected to)
        if (desc.idVendor == 0x18d1 && (desc.idProduct == 0x2d00 || desc.idProduct == 0x2d01)) {
             
             // Open it momentarily
             libusb_device_handle *handle = nullptr;
             if (libusb_open(dev, &handle) == 0) {
                 qDebug() << "[Backend] Resetting Device: " << Qt::hex << desc.idVendor << ":" << desc.idProduct;
                 
                 // THE MAGIC COMMAND: Simulates a physical unplug
                 libusb_reset_device(handle);
                 
                 libusb_close(handle);
                 break; // Done
             }
        }
    }

    libusb_free_device_list(devs, 1);
    libusb_exit(ctx);
    
    // 3. Reset the stop flag so the loop can reconnect naturally
    // We give it a small delay so the loop in the other thread has time to fail and reset
    QTimer::singleShot(2000, this, [this](){
        InkBridge::stop_acc = false;
    });
}

QString Backend::scanForInkBridgeDevice() {
    libusb_context *ctx = nullptr;
    libusb_device **devs = nullptr;
    QString foundId = "";

    // 1. Initialize LibUSB
    if (libusb_init(&ctx) < 0) {
        qCritical() << "[AutoConnect] libusb_init failed!";
        return "";
    }

    QString requestedId;
    {
        std::lock_guard<std::mutex> lock(m_requestedUsbMutex);
        requestedId = m_requestedUsbId;
        m_requestedUsbId.clear();
    }

    // 2. Get Device List
    ssize_t cnt = libusb_get_device_list(ctx, &devs);
    if (cnt < 0) { 
        libusb_exit(ctx); 
        return ""; 
    }

    for (ssize_t i = 0; i < cnt; i++) {
        libusb_device *dev = devs[i];
        struct libusb_device_descriptor desc;
        if (libusb_get_device_descriptor(dev, &desc) < 0) continue;

        // ======================================================
        // PATH A: The "Happy Path" (Already Connected)
        // ======================================================
        // If the device is ALREADY a Google Accessory (0x18D1), we are done.
        // We catch PIDs: 0x2D00 (Accessory), 0x2D01 (Accessory + ADB)
        if (desc.idVendor == 0x18d1 && (desc.idProduct == 0x2d00 || desc.idProduct == 0x2d01)) {
             char idStr[16]; // Increased buffer size for safety
             snprintf(idStr, sizeof(idStr), "%04x:%04x", desc.idVendor, desc.idProduct);
             foundId = QString(idStr);
             
             qDebug() << "[AutoConnect] Found active accessory:" << foundId;
             break; // Stop scanning immediately
        }

        // ======================================================
        // PATH B: The "Wake Up" Path (Needs Handshake)
        // ======================================================
        
        // FILTER 1: Skip Hubs (Class 0x09)
        if (desc.bDeviceClass == 0x09) continue; 

        // FILTER 2: Only probe brands that make little besides phones and
        // tablets. Lenovo, ASUS and others also make mice, keyboards and docks,
        // so those are contacted only when picked in the device list.
        static constexpr uint16_t AUTO_VENDORS[] = {
            0x18d1, // Google
            0x04e8, // Samsung
            0x2717, // Xiaomi
            0x22b8, // Motorola
            0x12d1, // Huawei
            0x339b, // Honor
            0x2a70, // OnePlus
            0x22d9, // Oppo, Realme
            0x2d95, // Vivo
            0x0fce, // Sony
            0x1004, // LG
            0x0bb4, // HTC
            0x2e04, // Nokia
            0x1bbb, // TCL, Alcatel
            0x2ae5, // Fairphone
            0x1949, // Amazon
        };
        const bool isAutoVendor = std::find(std::begin(AUTO_VENDORS), std::end(AUTO_VENDORS),
                                            desc.idVendor) != std::end(AUTO_VENDORS);
        const QString deviceId = QString::asprintf("%04x:%04x", desc.idVendor, desc.idProduct);
        const bool isRequested = deviceId == requestedId;

        if (!isAutoVendor && !isRequested) continue;

        // Now it is safe to open and check
        libusb_device_handle *handle = nullptr;
        int err = libusb_open(dev, &handle);
        if (err == 0) {
            // Attempt to switch (Handshake)
            // If successful, the device will disconnect and reappear as Path A in ~2 seconds.
            bool switched = trySwitchToAccessoryMode(dev, handle);
            
            libusb_close(handle);
            
            if (switched) {
                qDebug() << "[AutoConnect] Handshake sent. Waiting for re-enumeration...";
                // We don't return an ID here. We return "" and let the loop run again.
                // The next scan (in 1-2 seconds) will catch it in Path A.
                std::this_thread::sleep_for(std::chrono::milliseconds(2000));
                
                // Optional: Break here to save CPU, since the device is rebooting anyway
                break; 
            }
            if (isRequested) {
                postStatus("That device does not support Android accessory mode.", false);
            }
        } else if (isRequested) {
            postStatus(QString("Cannot open that device: %1. Are the udev rules installed?")
                           .arg(libusb_error_name(err)), false);
        }
    }

    libusb_free_device_list(devs, 1);
    libusb_exit(ctx);
    return foundId;
}