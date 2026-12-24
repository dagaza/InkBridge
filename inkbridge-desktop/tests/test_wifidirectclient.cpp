#include <QtTest>
#include <QTcpServer>
#include <QThread>
#include "wifidirectclient.h"

static const QString PASSWORD = "test-pass-2345";

// Plays the tablet's side of the protocol.
class FakeTablet : public QTcpServer
{
public:
    QString password = PASSWORD;
    bool    knowsPassword = true; // false: accepts anybody, but cannot prove itself
    char    version = 2;
    QTcpSocket *peer = nullptr;
    int     handshakes = 0;

    FakeTablet() {
        listen(QHostAddress::LocalHost);
        connect(this, &QTcpServer::newConnection, this, [this] {
            peer = nextPendingConnection();
            m_nonce = QByteArray(16, char(++handshakes));
            peer->write(QByteArray("INKB") + version + m_nonce);
        });
    }

    // Waits for the PC's answer and replies. Appends `extra` to the same write.
    bool finishHandshake(const QByteArray &extra = {}) {
        if (!QTest::qWaitFor([this] { return peer && peer->bytesAvailable() >= 53; }, 3000)) return false;
        const QByteArray reply = peer->read(53);
        const QByteArray pcNonce = reply.mid(5, 16);
        const bool ok = !knowsPassword ||
            reply.mid(21) == WifiDirectClient::proof(password, "pc", m_nonce, pcNonce);
        const QByteArray mac = knowsPassword && ok
            ? WifiDirectClient::proof(password, "tablet", m_nonce, pcNonce) : QByteArray(32, 0);
        peer->write(QByteArray(1, ok ? 1 : 0) + mac + extra);
        return ok;
    }

private:
    QByteArray m_nonce;
};

static QByteArray packet(int x) {
    const PenPacket p{2, 2, x, 0, 2048, 0, 0};
    return QByteArray(reinterpret_cast<const char *>(&p), sizeof(p));
}

class TestWifiDirectClient : public QObject
{
    Q_OBJECT

private slots:
    // Same values as in WifiHandshakeTest.kt, so the two apps cannot drift apart.
    void proofMatchesAndroid() {
        QByteArray tabletNonce, pcNonce;
        for (int i = 0; i < 16; ++i) { tabletNonce += char(i); pcNonce += char(16 + i); }
        QCOMPARE(WifiDirectClient::proof(PASSWORD, "pc", tabletNonce, pcNonce).toHex(),
                 QByteArray("adac3af7e7f56c42af81a05cc16d48f469f41589b86abcd88a6ebc038d0d71d4"));
        QCOMPARE(WifiDirectClient::proof(PASSWORD, "tablet", tabletNonce, pcNonce).toHex(),
                 QByteArray("910becd04e3e06d5817f8f2d315fb9fde6af699f039f51e9bf18673c4e28b8de"));
    }

    void streamsAndReconnectsFromWorkerThread() {
        FakeTablet tablet;
        QThread thread;
        auto *client = new WifiDirectClient(tablet.serverAddress(), tablet.serverPort());
        std::atomic<int> sum{0}, ended{0};
        std::atomic<bool> rightThread{true};
        client->decoder.onEvent = [&](AccessoryEventData &e) {
            sum += e.x;
            if (QThread::currentThread() != &thread) rightThread = false;
        };
        client->onStreamEnded = [&] { ++ended; };
        QSignalSpy connectedSpy(client, &WifiDirectClient::connected);
        QSignalSpy disconnectedSpy(client, &WifiDirectClient::disconnected);
        connect(&thread, &QThread::finished, client, &QObject::deleteLater);
        client->moveToThread(&thread);
        thread.start();

        client->start(PASSWORD);
        // Pen data glued to the handshake, then split in the middle of a packet
        QVERIFY(tablet.finishHandshake(packet(1) + packet(2).left(9)));
        QTRY_COMPARE(connectedSpy.count(), 1);
        tablet.peer->write(packet(2).mid(9) + packet(4));
        QTRY_COMPARE(sum.load(), 7);

        QTcpSocket *first = tablet.peer;
        tablet.peer = nullptr;
        first->abort();
        QTRY_COMPARE(disconnectedSpy.count(), 1);
        QCOMPARE(ended.load(), 1);
        QVERIFY(tablet.finishHandshake(packet(8)));
        QTRY_COMPARE(sum.load(), 15);
        QTRY_COMPARE(connectedSpy.count(), 2);

        client->stop();
        QTRY_COMPARE(ended.load(), 2);
        QTest::qWait(1300);
        QCOMPARE(tablet.handshakes, 2); // stop() really stops the retries
        QVERIFY(rightThread);
        thread.quit();
        thread.wait();
    }

    void wrongPasswordIsReportedOnceAndNotRetried() {
        FakeTablet tablet;
        WifiDirectClient client(tablet.serverAddress(), tablet.serverPort());
        QSignalSpy rejected(&client, &WifiDirectClient::passwordRejected);
        QSignalSpy connectedSpy(&client, &WifiDirectClient::connected);
        client.start("wrong");
        QVERIFY(!tablet.finishHandshake());
        QTRY_COMPARE(rejected.count(), 1);
        QTest::qWait(1300);
        QCOMPARE(tablet.handshakes, 1);
        QCOMPARE(connectedSpy.count(), 0);
    }

    void ignoresHostThatCannotProveItself() {
        FakeTablet rogue;
        rogue.knowsPassword = false;
        WifiDirectClient client(rogue.serverAddress(), rogue.serverPort());
        int events = 0;
        client.decoder.onEvent = [&](AccessoryEventData &) { ++events; };
        QSignalSpy connectedSpy(&client, &WifiDirectClient::connected);
        client.start(PASSWORD);
        QVERIFY(rogue.finishHandshake(packet(1)));
        QTest::qWait(300);
        QCOMPARE(events, 0);
        QCOMPARE(connectedSpy.count(), 0);
    }

    void reportsVersionMismatch() {
        FakeTablet tablet;
        tablet.version = 3;
        WifiDirectClient client(tablet.serverAddress(), tablet.serverPort());
        QSignalSpy status(&client, &WifiDirectClient::statusChanged);
        client.start(PASSWORD);
        QTRY_VERIFY(!status.isEmpty() && status.last().first().toString().contains("Update both apps"));
    }

    // Out of range: no FIN ever arrives, the data just stops.
    void noticesSilentTablet() {
        FakeTablet tablet;
        WifiDirectClient client(tablet.serverAddress(), tablet.serverPort());
        QSignalSpy disconnectedSpy(&client, &WifiDirectClient::disconnected);
        client.start(PASSWORD);
        QVERIFY(tablet.finishHandshake());
        QTRY_COMPARE_WITH_TIMEOUT(disconnectedSpy.count(), 1, 6000);
        QVERIFY(tablet.peer->bytesAvailable() >= 2); // keep-alives were sent
    }
};

QTEST_GUILESS_MAIN(TestWifiDirectClient)
#include "test_wifidirectclient.moc"
