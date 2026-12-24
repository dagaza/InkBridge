#ifndef BACKEND_H
#define BACKEND_H

#include <QObject>
#include <QStringList>
#include <QRect>
#include <QVector>
#include <QScreen>
#include <QGuiApplication>
#include <QDebug>
#include <QSettings>
#include <QThread>
#include <QTimer>
#include <QVariantList> 
#include <atomic> // REQUIRED
#include <mutex>
#include <thread> // REQUIRED
#include <chrono> // REQUIRED
#include <libusb-1.0/libusb.h>
#include "wificlient.h"
#include "virtualstylus.h"
#include "accessory.h"
#include "displayscreentranslator.h"
#include "pressuretranslator.h"
#include "bluetoothserver.h"
#include "packetdecoder.h"

class Backend : public QObject
{
    Q_OBJECT
    Q_PROPERTY(QStringList screenList READ screenList NOTIFY screenListChanged)
    Q_PROPERTY(QVariantList screenGeometries READ screenGeometries NOTIFY screenListChanged)
    Q_PROPERTY(QString connectionStatus READ connectionStatus NOTIFY connectionStatusChanged)
    Q_PROPERTY(bool isConnected READ isConnected NOTIFY isConnectedChanged)
    Q_PROPERTY(QStringList usbDevices READ usbDevices NOTIFY usbDevicesChanged)
    Q_PROPERTY(bool isWifiRunning READ isWifiRunning NOTIFY wifiStatusChanged)
    Q_PROPERTY(QVariantList pressurePoints READ pressurePoints NOTIFY pressureCurveChanged)
    Q_PROPERTY(QVariantList pressureCurveSamples READ pressureCurveSamples NOTIFY pressureCurveChanged)
    Q_PROPERTY(int pressurePreset READ pressurePreset WRITE setPressurePreset NOTIFY pressureCurveChanged)
    // Wi-Fi that keeps losing the tablet: what to tell the user (empty: nothing),
    // whether "Fix it" can be offered, and whether the fix is in place.
    Q_PROPERTY(QString wifiProblem READ wifiProblem NOTIFY wifiFixChanged)
    Q_PROPERTY(bool wifiFixOffered READ wifiFixOffered NOTIFY wifiFixChanged)
    Q_PROPERTY(bool wifiFixInstalled READ wifiFixInstalled NOTIFY wifiFixChanged)
    Q_PROPERTY(bool wifiFixBusy READ wifiFixBusy NOTIFY wifiFixChanged)
    Q_PROPERTY(int penButton READ penButton WRITE setPenButton NOTIFY settingsChanged)
    Q_PROPERTY(bool swapAxis READ swapAxis NOTIFY settingsChanged)
    Q_PROPERTY(bool isBluetoothRunning READ isBluetoothRunning NOTIFY bluetoothStatusChanged)
    Q_PROPERTY(bool keepProportions READ keepProportions WRITE setKeepProportions NOTIFY settingsChanged)
    Q_PROPERTY(QString proportionsInfo READ proportionsInfo NOTIFY proportionsInfoChanged)
    Q_PROPERTY(int selectedScreen READ selectedScreen NOTIFY selectedScreenChanged)
    Q_PROPERTY(bool darkMode READ darkMode WRITE setDarkMode NOTIFY settingsChanged)
    Q_PROPERTY(QString wifiAddress READ wifiAddress NOTIFY wifiAddressChanged)
    Q_PROPERTY(bool wifiAddressNeeded READ wifiAddressNeeded NOTIFY wifiAddressChanged)
    Q_PROPERTY(QString wifiPassword READ wifiPassword WRITE setWifiPassword NOTIFY wifiPasswordChanged)
    Q_PROPERTY(QString inputError READ inputError NOTIFY inputErrorChanged)


public:
    explicit Backend(QObject *parent = nullptr);
    ~Backend();

    QStringList screenList() const;
    QVariantList screenGeometries() const;
    QString connectionStatus() const;
    bool isConnected() const;
    QStringList usbDevices() const;
    bool isWifiRunning() const;
    QVariantList pressurePoints() const;       // QPointF each
    QVariantList pressureCurveSamples() const; // Output for evenly spaced inputs
    int pressurePreset() const;                // 0 soft, 1 linear, 2 firm, -1 custom
    int penButton() const { return m_penButton; } // VirtualStylus::PenButton
    Q_INVOKABLE double applyPressureCurve(double input) const { return m_pressureCurve.evaluate(input); }
    Q_INVOKABLE double currentPressure() const { return m_stylus->currentPressure(); }
    bool swapAxis() const;
    int selectedScreen() const { return m_selectedScreen; }
    bool darkMode() const { return m_darkMode; }
    bool keepProportions() const { return m_keepProportions; }
    QString wifiProblem() const { return m_wifiProblem; }
    bool wifiFixOffered() const { return m_wifiFixOffered; }
    bool wifiFixInstalled() const;
    bool wifiFixBusy() const { return m_wifiFixBusy; }
    QString proportionsInfo() const; // What the setting does with this tablet and screen
    QString wifiPassword() const { return m_wifiPassword; }
    QString wifiAddress() const { return m_wifiAddress; }
    bool wifiAddressNeeded() const { return m_wifiAddressNeeded; } // Not found by itself
    // Why the virtual tablet could not be created; empty when it works.
    QString inputError() const { return m_inputError; }

    // --- NEW: Auto-Connect Public Methods ---
    Q_INVOKABLE void startAutoConnect();
    Q_INVOKABLE void stopAutoConnect();
    // NEW: The "Software Eject" button
    Q_INVOKABLE void forceUsbReset();

    bool isBluetoothRunning() const;


public slots:
    void refreshScreens();
    void refreshUsbDevices();
    void selectScreen(int index);
    void connectDevice(int deviceIndex);
    void setupInputDevice();
    void movePressurePoint(int index, double x, double y);
    void setPressurePreset(int preset);
    void setPenButton(int function);
    void setSwapAxis(bool swap);
    void setDarkMode(bool dark);
    void setKeepProportions(bool keep);
    void setWifiPassword(const QString &password);
    void setWifiAddress(const QString &address);
    void applyWifiFix() { runWifiFix(true); } // Asks for an administrator's password
    void undoWifiFix() { runWifiFix(false); }
    void dismissWifiProblem();
    void toggleWifi();
    void toggleDebug(bool enable);
    void resetDefaults();
    void toggleBluetooth();

signals:
    void screenListChanged();
    void connectionStatusChanged();
    void isConnectedChanged();
    void usbDevicesChanged();
    void wifiStatusChanged();
    void settingsChanged();
    void pressureCurveChanged();
    void bluetoothStatusChanged();
    void selectedScreenChanged();
    void inputErrorChanged();
    void proportionsInfoChanged();
    void wifiPasswordChanged();
    void wifiAddressChanged();
    void wifiFixChanged();

private:
    VirtualStylus *m_stylus;
    DisplayScreenTranslator *m_displayTranslator;
    PressureTranslator *m_pressureTranslator;
    WifiClient *m_wifiClient; // Lives in m_wifiThread
    QThread m_wifiThread;
    QString m_wifiPassword;         // As shown on the tablet
    QString m_wifiAddress;          // Of the tablet on the home network, last known
    bool m_wifiAddressNeeded = false;
    void startWifiClient();
    void rememberWifiAddress(const QString &address, bool needed);

    QString m_wifiProblem;
    bool m_wifiFixOffered = false;
    bool m_wifiFixBusy = false;
    bool m_wifiProblemDismissed = false; // Until the next start
    void reportWifiProblem(bool wireless, const QString &driver);
    void setWifiProblem(const QString &text, bool offerFix);
    void runWifiFix(bool on);
    BluetoothServer *m_bluetoothServer;
        
    QVector<QRect> m_screenRects;
    QVariantList m_screenGeometriesVariant;
    QStringList m_screenNames;
    QStringList m_usbDeviceIds;
    QStringList m_usbDeviceNames;
    
    QString m_status;
    bool m_connected;
    bool m_wifiRunning;
    bool m_bluetoothRunning;
    bool trySwitchToAccessoryMode(libusb_device *dev, libusb_device_handle *handle);
    
    PressureCurve m_pressureCurve;
    void setPressureCurve(const PressureCurve &curve);
    int m_penButton = 0;
    bool m_swapAxis;
    bool m_darkMode = false;
    bool m_keepProportions = false;
    QString m_inputError;

    QSettings m_settings;
    int m_selectedScreen = 0;
    QString m_preferredScreen; // Kept while that monitor is unplugged

    // Device picked by the user, for brands auto-connect does not know.
    // Set by the UI, consumed by the auto-connect thread.
    std::mutex m_requestedUsbMutex;
    QString m_requestedUsbId;

    void loadSettings();
    void applyScreen(int index);
    void postStatus(const QString &msg, bool connected); // From any thread

    void updateStatus(QString msg, bool connected);

    PacketDecoder m_bluetoothDecoder;

    // --- NEW: Auto-Connect Private Members ---
    std::atomic<bool> m_autoScanRunning;
    std::thread m_autoScanThread;
    
    // These were missing from your header, causing the error:
    void autoConnectLoop();
    QString scanForInkBridgeDevice();
};

#endif // BACKEND_H