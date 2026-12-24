#include <QtTest>
#include "packetdecoder.h"

class TestPacketDecoder : public QObject
{
    Q_OBJECT

    static QByteArray wire(int count) {
        QByteArray out;
        for (int i = 0; i < count; ++i) {
            const PenPacket p{2, 2, i, -i, 2048, 10, -10};
            out.append(reinterpret_cast<const char*>(&p), sizeof(p));
        }
        return out;
    }

private slots:
    // Every way of slicing the stream must decode to the same events.
    void survivesAnyReadSize() {
        const int count = 300;
        const QByteArray data = wire(count);
        for (int chunk = 1; chunk <= 70; ++chunk) {
            PacketDecoder decoder;
            int next = 0;
            decoder.onEvent = [&](AccessoryEventData& e) {
                QCOMPARE(e.x, next);
                QCOMPARE(e.y, -next);
                QCOMPARE(e.pressure, 0.5f);
                QCOMPARE(e.tiltX, 10);
                QCOMPARE(e.tiltY, -10);
                ++next;
            };
            for (int at = 0; at < data.size(); at += chunk) {
                const QByteArray part = data.mid(at, chunk);
                decoder.feed(part.constData(), part.size());
            }
            QCOMPARE(next, count);
        }
    }

    void heartbeatIsNotAnEvent() {
        PacketDecoder decoder;
        int events = 0, beats = 0;
        decoder.onEvent = [&](AccessoryEventData&) { ++events; };
        decoder.onHeartbeat = [&] { ++beats; };
        const QByteArray data = wire(1) + QByteArray(sizeof(PenPacket), 127) + wire(1);
        decoder.feed(data.constData(), 30); // splits the heartbeat
        decoder.feed(data.constData() + 30, data.size() - 30);
        QCOMPARE(events, 2);
        QCOMPARE(beats, 1);
    }

    void tabletSizeIsNotAnEvent() {
        PacketDecoder decoder;
        int events = 0;
        QSize size;
        decoder.onEvent = [&](AccessoryEventData&) { ++events; };
        decoder.onTabletSize = [&](int w, int h) { size = QSize(w, h); };
        const PenPacket p{TABLET_SIZE_TOOL_TYPE, 64, 2560, 1600, 0, 0, 0};
        decoder.feed(&p, sizeof(p));
        QCOMPARE(size, QSize(2560, 1600));
        QCOMPARE(events, 0);
    }

    void resetForgetsPartialPacket() {
        PacketDecoder decoder;
        int events = 0;
        decoder.onEvent = [&](AccessoryEventData& e) { QCOMPARE(e.x, 0); ++events; };
        const QByteArray data = wire(1);
        decoder.feed(data.constData(), 7);
        decoder.reset(); // connection dropped mid-packet, new one starts
        decoder.feed(data.constData(), data.size());
        QCOMPARE(events, 1);
    }
};

QTEST_APPLESS_MAIN(TestPacketDecoder)
#include "test_packetdecoder.moc"
