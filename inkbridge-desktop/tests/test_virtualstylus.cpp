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
static int g_rightPresses = 0;

int init_uinput_stylus(const char*, Error*) { return 3; }
void send_uinput_event(int, int type, int code, int value, Error*) {
    std::lock_guard<std::mutex> lock(g_lock);
    int& current = g_state[{type, code}];
    if (type == EV_KEY && code == BTN_TOUCH && current == 1 && value == 0) ++g_touchReleases;
    if (type == EV_KEY && code == BTN_STYLUS2 && current == 0 && value == 1) ++g_rightPresses;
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
        { std::lock_guard<std::mutex> l(g_lock); g_state.clear(); g_touchReleases = 0; g_rightPresses = 0; }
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

    void penButton_data() {
        QTest::addColumn<int>("function");
        QTest::addColumn<int>("expectedKey");
        using B = VirtualStylus::PenButton;
        QTest::newRow("eraser")  << int(B::Eraser)      << BTN_TOOL_RUBBER;
        QTest::newRow("right")   << int(B::RightClick)  << BTN_STYLUS2;
        QTest::newRow("middle")  << int(B::MiddleClick) << BTN_STYLUS;
        QTest::newRow("nothing") << int(B::Nothing)     << 0;
    }
    void penButton() {
        QFETCH(int, function);
        QFETCH(int, expectedKey);
        m_stylus->setPenButton(VirtualStylus::PenButton(function));
        for (int action : {ACTION_HOVER_MOVE, ACTION_MOVE}) {
            send(action | 32);
            for (int code : {BTN_TOOL_RUBBER, BTN_STYLUS, BTN_STYLUS2})
                QCOMPARE(key(code), int(code == expectedKey));
            QCOMPARE(key(BTN_TOOL_PEN), int(expectedKey != BTN_TOOL_RUBBER));
            send(action);
            for (int code : {BTN_TOOL_RUBBER, BTN_STYLUS, BTN_STYLUS2}) QCOMPARE(key(code), 0);
            QCOMPARE(key(BTN_TOOL_PEN), 1);
        }
    }

    void heldButtonIsOneClickAndEndsWithThePen() {
        m_stylus->setPenButton(VirtualStylus::PenButton::RightClick);
        send(ACTION_HOVER_MOVE | 32);
        for (int i = 0; i < 5; ++i) { QTest::qSleep(100); m_stylus->noteStreamAlive(); }
        send(ACTION_HOVER_MOVE | 32);
        QCOMPARE(key(BTN_STYLUS2), 1);
        QCOMPARE(g_rightPresses, 1);
        send(10 | 32); // Hover exit with the button still held
        QCOMPARE(key(BTN_STYLUS2), 0);
        QCOMPARE(key(BTN_TOOL_PEN), 0);
    }

    void changingTheSettingReleasesTheOldButton() {
        m_stylus->setPenButton(VirtualStylus::PenButton::RightClick);
        send(ACTION_HOVER_MOVE | 32);
        m_stylus->setPenButton(VirtualStylus::PenButton::MiddleClick);
        send(ACTION_HOVER_MOVE | 32);
        QCOMPARE(key(BTN_STYLUS2), 0);
        QCOMPARE(key(BTN_STYLUS), 1);
    }

    void curveIsAppliedToStrokes() {
        send(ACTION_DOWN); // Pressure 0.5
        QVERIFY(qAbs(axis(ABS_PRESSURE) - 32767) < 5);
        QCOMPARE(m_stylus->currentPressure(), 0.5f);
        m_pressure->setCurve(PressureCurve::soft());
        send(ACTION_MOVE);
        QVERIFY(axis(ABS_PRESSURE) > 40000);
        send(ACTION_UP);
        QCOMPARE(m_stylus->currentPressure(), 0.0f);
    }

    void releasePenLiftsImmediately() {
        send(ACTION_DOWN);
        m_stylus->releasePen();
        QCOMPARE(key(BTN_TOUCH), 0);
        QCOMPARE(key(BTN_TOOL_PEN), 0);
    }

    // Draws a line of the same physical length along each tablet axis and
    // returns how long they come out on the screen, in screen pixels.
    QSizeF drawnSquare(QSize tablet, QSize screen, bool swap) {
        const int side = 200; // Tablet pixels, short enough to stay on every tablet
        const int cx = 16384, cy = 16384;
        const int dx = side * 32767 / tablet.width(), dy = side * 32767 / tablet.height();
        const auto pixels = [&](int code, int extent) { return axis(code) * double(extent) / 65535; };

        send(ACTION_DOWN, 0, 0, cx, cy);
        const double x0 = pixels(ABS_X, screen.width()), y0 = pixels(ABS_Y, screen.height());
        send(ACTION_MOVE, 0, 0, cx + dx, cy);
        const double alongX = swap ? pixels(ABS_Y, screen.height()) - y0 : pixels(ABS_X, screen.width()) - x0;
        send(ACTION_MOVE, 0, 0, cx, cy + dy);
        const double alongY = swap ? pixels(ABS_X, screen.width()) - x0 : pixels(ABS_Y, screen.height()) - y0;
        return QSizeF(qAbs(alongX), qAbs(alongY));
    }

    void keepProportions_data() {
        QTest::addColumn<QSize>("tablet");
        QTest::addColumn<QSize>("screen");
        QTest::addColumn<bool>("swap");
        QTest::newRow("16:10 tablet, 16:9 screen") << QSize(2560, 1600) << QSize(1920, 1080) << false;
        QTest::newRow("4:3 tablet, ultrawide")     << QSize(2048, 1536) << QSize(3440, 1440) << false;
        QTest::newRow("phone, 4:3 screen")         << QSize(2400, 1080) << QSize(1600, 1200) << false;
        QTest::newRow("same shape")                << QSize(1280, 720)  << QSize(1920, 1080) << false;
        QTest::newRow("swapped, portrait screen")  << QSize(2560, 1600) << QSize(1080, 1920) << true;
        QTest::newRow("swapped, landscape screen") << QSize(2560, 1600) << QSize(1920, 1080) << true;
    }
    void keepProportions() {
        QFETCH(QSize, tablet);
        QFETCH(QSize, screen);
        QFETCH(bool, swap);
        m_stylus->setTotalDesktopGeometry(QRect(QPoint(), screen));
        m_stylus->setTargetScreen(QRect(QPoint(), screen));
        m_stylus->setTabletSize(tablet.width(), tablet.height());
        m_stylus->setSwapAxis(swap);
        m_stylus->setKeepProportions(true);

        const QSizeF drawn = drawnSquare(tablet, screen, swap);
        QVERIFY2(qAbs(drawn.width() / drawn.height() - 1) < 0.01,
                 qPrintable(QString("%1 x %2").arg(drawn.width()).arg(drawn.height())));

        // Every corner of the screen is reachable from inside the tablet, and
        // one direction uses the tablet completely.
        const QSizeF area = m_stylus->activeArea();
        QVERIFY(area.width() <= 1 && area.height() <= 1);
        QCOMPARE(qMax(area.width(), area.height()), 1.0);
        const int left = qRound((1 - area.width()) / 2 * 32767), top = qRound((1 - area.height()) / 2 * 32767);
        send(ACTION_MOVE, 0, 0, left, top);
        const int x0 = axis(ABS_X), y0 = axis(ABS_Y);
        send(ACTION_MOVE, 0, 0, 32767 - left, 32767 - top);
        QVERIFY(qAbs(axis(ABS_X) - x0) > 65350);
        QVERIFY(qAbs(axis(ABS_Y) - y0) > 65350);
    }

    void withoutTheLockNothingChanges() {
        m_stylus->setTabletSize(2560, 1600);
        QCOMPARE(m_stylus->activeArea(), QSizeF(1, 1));
        send(ACTION_DOWN, 0, 0, 0, 32767);
        QCOMPARE(axis(ABS_X), 0);
        QVERIFY(axis(ABS_Y) > 65000);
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
