#ifndef VIRTUALSTYLUS_H
#define VIRTUALSTYLUS_H
#include <QObject>
#include <QScreen>
#include <QRect>
#include <QSize>
#include <QSizeF>
#include <mutex>
#include <thread>
#include <atomic>
#include "accessory.h"
#include "displayscreentranslator.h"
#include "pressuretranslator.h"

class Error; // Forward declaration — full type only needed in .cpp

// We inherit from QObject for parent-child memory management,
// but we now use std::thread for the watchdog to avoid QTimer threading issues.
class VirtualStylus : public QObject
{
    Q_OBJECT
public:
    // What the button on the side of the pen does. The values are stored in
    // the settings file and used as list positions by the UI.
    enum class PenButton { Eraser = 0, RightClick = 1, MiddleClick = 2, Nothing = 3 };

    // Constructor
    explicit VirtualStylus(DisplayScreenTranslator * accessoryScreen,
                           PressureTranslator *pressureTranslator,
                           QObject *parent = nullptr);
    // Destructor (Required to stop the thread safely)
    ~VirtualStylus();

    void handleAccessoryEventData(AccessoryEventData * accessoryEventData);
    // Creates the virtual tablet. Returns an empty string or the reason it failed.
    QString initializeStylus();
    void destroyStylus();

    // Called for idle heartbeats: the tablet is still there, but the pen has
    // not moved. Keeps a motionless stroke from being treated as a dead link.
    void noteStreamAlive();

    // Lift the pen immediately. Called whenever a connection ends.
    void releasePen();

    // --- GEOMETRY SETTERS ---
    void setTargetScreen(QRect geometry);
    void setTotalDesktopGeometry(QRect geometry);
    void setInputResolution(int width, int height);
    void setSwapAxis(bool swap);
    void setPenButton(PenButton function);

    // Pressure before the curve is applied, 0 when not touching.
    float currentPressure() const { return m_currentPressure; }

    // Use only the part of the tablet that has the same shape as the screen, so
    // that circles stay circles. The whole screen remains reachable.
    void setKeepProportions(bool keep);
    void setTabletSize(int width, int height); // As reported by the tablet
    QSize tabletSize() const;                  // Empty until it has been
    // Share of the tablet's own width and height in use, 0 to 1 each.
    QSizeF activeArea() const;

signals:
    void tabletSizeChanged(); // May be emitted from an input thread

private:
    int  fd       = -1;
    bool swapAxis = false; // Protected by m_mutex
    bool keepProportions = false; // Protected by m_mutex
    QSize m_tabletSize;           // Protected by m_mutex
    QSizeF activeAreaLocked() const; // Must be called with m_mutex held

    // --- THREADING & WATCHDOG ---
    // We use a mutex to ensure the 'Watchdog Thread' and 'USB Thread'
    // don't try to write to the file descriptor (fd) at the exact same time.
    mutable std::mutex    m_mutex;
    std::thread           m_watchdogThread;
    std::atomic<bool>     m_watchdogRunning;
    std::atomic<int64_t>  m_lastEventTime; // Last pen event, in nanoseconds
    std::atomic<int64_t>  m_lastAliveTime; // Last pen event or heartbeat

    bool isPenActive = false; // Protected by m_mutex
    PenButton m_penButton = PenButton::Eraser; // Protected by m_mutex
    bool m_buttonPressed = false; // Pen button, whatever it does; protected by m_mutex
    int  m_clickKey = 0;          // Key held down for a click, or 0; protected by m_mutex
    std::atomic<float> m_currentPressure{0};
    bool m_isTouching = false; // Nib is on the surface; protected by m_mutex
    int  m_activeTool = -1;   // -1 = None, 1 = Pen, 2 = Eraser; protected by m_mutex

    void watchdogLoop();         // Background loop checking for timeouts
    void performWatchdogReset(); // Logic to force-lift the pen on timeout
    bool watchdogExpired() const;
    void liftPenLocked();        // Must be called with m_mutex held

    // --- TOOL SWAP HELPERS ---
    // These implement the kernel-mandated three-phase proximity protocol.
    // Must be called with m_mutex already held.
    void sendProximityOut(Error* err); // Phase 1: de-assert old tool, sync
    void sendProximityIn(int tool, Error* err); // Phase 2: assert new tool, sync

    DisplayScreenTranslator * displayScreenTranslator;
    PressureTranslator      * pressureTranslator;

    void displayEventDebugInfo(AccessoryEventData * accessoryEventData);

    // --- VARIABLES ---
    QRect targetScreenGeometry;
    QRect totalDesktopGeometry;
    int   inputWidth  = 0;
    int   inputHeight = 0;
};

#endif // VIRTUALSTYLUS_H