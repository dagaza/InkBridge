#include <QtTest>
#include <linux/input-event-codes.h>
#include <map>
#include <mutex>
#include "virtualstylus.h"
#include "uinput.h"

// --- Fake uinput: remembers the current value of every key and axis ---------
static std::mutex g_lock;
static std::map<std::pair<int, int>, int> g_state;
static int g_touchReleases = 0;

int init_uinput_stylus(const char*, Error*) { return 3; }
void send_uinput_event(int, int type, int code, int value, Error*) {
    std::lock_guard<std::mutex> lock(g_lock);
    int& current = g_state[{type, code}];
    if (type == EV_KEY && code == BTN_TOUCH && current == 1 && value == 0) ++g_touchReleases;
    current = value;
}
static int key(int code) { std::lock_guard<std::mutex> l(g_lock); return g_state[{EV_KEY, code}]; }
static int axis(int code) { std::lock_guard<std::mutex> l(g_lock); return g_state[{EV_ABS, code}]; }
static int releases() { std::lock_guard<std::mutex> l(g_lock); return g_touchReleases; }

class TestVirtualStylus : public QObject
{
    Q_OBJECT
    static constexpr int PEN = 2;

    DisplayScreenTranslator* m_display = nullptr;
    PressureTranslator* m_pressure = nullptr;
    VirtualStylus* m_stylus = nullptr;

    void send(int action, int tiltX = 0, int tiltY = 0, int x = 16383, int y = 16383) {
        AccessoryEventData e{PEN, action, 0.5f, x, y, tiltX, tiltY};
        m_stylus->handleAccessoryEventData(&e);
    }

private slots:
    void init() {
        { std::lock_guard<std::mutex> l(g_lock); g_state.clear(); g_touchReleases = 0; }
        m_display = new DisplayScreenTranslator;
        m_pressure = new PressureTranslator;
        m_stylus = new VirtualStylus(m_display, m_pressure);
        m_stylus->initializeStylus();
        m_stylus->setTotalDesktopGeometry(QRect(0, 0, 1000, 1000));
        m_stylus->setTargetScreen(QRect(0, 0, 1000, 1000));
    }
    void cleanup() { delete m_stylus; delete m_pressure; delete m_display; }

    void motionlessPenStaysDownWhileHeartbeatsArrive() {
        send(ACTION_DOWN);
        for (int i = 0; i < 20; ++i) { // 2 s, longer than the stream timeout
            QTest::qSleep(100);
            m_stylus->noteStreamAlive();
        }
        QCOMPARE(key(BTN_TOUCH), 1);
        QCOMPARE(releases(), 0);
    }

    void penLiftsWhenStreamDies() {
        send(ACTION_DOWN);
        QTRY_COMPARE_WITH_TIMEOUT(key(BTN_TOUCH), 0, 2500);
        QCOMPARE(key(BTN_TOOL_PEN), 0);
    }

    // Fingers never send a hover-exit, so heartbeats must not keep them alive.
    void idleToolLeavesProximityDespiteHeartbeats() {
        send(ACTION_DOWN);
        send(ACTION_UP);
        QCOMPARE(key(BTN_TOOL_PEN), 1);
        for (int i = 0; i < 6; ++i) { QTest::qSleep(50); m_stylus->noteStreamAlive(); }
        QCOMPARE(key(BTN_TOOL_PEN), 0);
    }

    void releasePenLiftsImmediately() {
        send(ACTION_DOWN);
        m_stylus->releasePen();
        QCOMPARE(key(BTN_TOUCH), 0);
        QCOMPARE(key(BTN_TOOL_PEN), 0);
    }

    void swapAxisRotatesTiltWithPosition() {
        send(ACTION_DOWN, 30, 10, 0, 0);
        QCOMPARE(axis(ABS_TILT_X), 30);
        QCOMPARE(axis(ABS_TILT_Y), 10);

        m_stylus->setSwapAxis(true); // (x, y) -> (y, -x)
        send(ACTION_MOVE, 30, 10, 0, 0);
        QCOMPARE(axis(ABS_X), 0);
        QVERIFY(axis(ABS_Y) > 65000);
        QCOMPARE(axis(ABS_TILT_X), 10);
        QCOMPARE(axis(ABS_TILT_Y), -30);
    }
};

QTEST_MAIN(TestVirtualStylus)
#include "test_virtualstylus.moc"
