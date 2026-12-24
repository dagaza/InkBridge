#include <QtTest>
#include <QNetworkDatagram>
#include <QTcpServer>
#include <QThread>
#include <QUdpSocket>
#include "wificlient.h"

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
    bool    spoofedToken = false;

    int     answers = 0; // To the PC's search

    explicit FakeTablet(const QString &address = "127.0.0.1", quint16 port = 0) {
        listen(QHostAddress(address), port);
        m_search.bind(QHostAddress(address), serverPort());
        connect(&m_search, &QUdpSocket::readyRead, this, [this] {
            while (m_search.hasPendingDatagrams()) {
                const QNetworkDatagram question = m_search.receiveDatagram();
                QByteArray data = question.data();
                if (data.size() != 14 || data.left(6) != QByteArray("INKB\x02Q")) continue;
                data[5] = 'A';
                if (spoofedToken) data[13] = char(data[13] + 1);
                // Not makeReply(): Qt 5 sends that from 127.0.0.1 whatever the address
                m_search.writeDatagram(data, question.senderAddress(), quint16(question.senderPort()));
                ++answers;
            }
        });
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
            reply.mid(21) == WifiClient::proof(password, "pc", m_nonce, pcNonce);
        const QByteArray mac = knowsPassword && ok
            ? WifiClient::proof(password, "tablet", m_nonce, pcNonce) : QByteArray(32, 0);
        peer->write(QByteArray(1, ok ? 1 : 0) + mac + extra);
        return ok;
    }

private:
    QByteArray m_nonce;
    QUdpSocket m_search;
};

static QByteArray packet(int x) {
    const PenPacket p{2, 2, x, 0, 2048, 0, 0};
    return QByteArray(reinterpret_cast<const char *>(&p), sizeof(p));
}

// As on the tablet's own network: connects there without searching.
static void useDirect(WifiClient &client) {
    client.directAddresses = [] { return QList<QHostAddress>{QHostAddress("127.0.0.1")}; };
    client.probeAddresses = [] { return QList<QHostAddress>(); };
}

// As on a home network where these addresses can be reached by broadcast.
static void useSearch(WifiClient &client, const QStringList &addresses) {
    client.directAddresses = [] { return QList<QHostAddress>(); };
    client.probeAddresses = [addresses] {
        QList<QHostAddress> list;
        for (const QString &a : addresses) list << QHostAddress(a);
        return list;
    };
}

class TestWifiClient : public QObject
{
    Q_OBJECT

private slots:
    // Same values as in WifiHandshakeTest.kt, so the two apps cannot drift apart.
    void proofMatchesAndroid() {
        QByteArray tabletNonce, pcNonce;
        for (int i = 0; i < 16; ++i) { tabletNonce += char(i); pcNonce += char(16 + i); }
        QCOMPARE(WifiClient::proof(PASSWORD, "pc", tabletNonce, pcNonce).toHex(),
                 QByteArray("adac3af7e7f56c42af81a05cc16d48f469f41589b86abcd88a6ebc038d0d71d4"));
        QCOMPARE(WifiClient::proof(PASSWORD, "tablet", tabletNonce, pcNonce).toHex(),
                 QByteArray("910becd04e3e06d5817f8f2d315fb9fde6af699f039f51e9bf18673c4e28b8de"));
    }

    void streamsAndReconnectsFromWorkerThread() {
        FakeTablet tablet;
        QThread thread;
        auto *client = new WifiClient(tablet.serverPort());
        useDirect(*client);
        std::atomic<int> sum{0}, ended{0};
        std::atomic<bool> rightThread{true};
        client->decoder.onEvent = [&](AccessoryEventData &e) {
            sum += e.x;
            if (QThread::currentThread() != &thread) rightThread = false;
        };
        client->onStreamEnded = [&] { ++ended; };
        QSignalSpy connectedSpy(client, &WifiClient::connected);
        QSignalSpy disconnectedSpy(client, &WifiClient::disconnected);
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
        WifiClient client(tablet.serverPort());
        useDirect(client);
        QSignalSpy rejected(&client, &WifiClient::passwordRejected);
        QSignalSpy connectedSpy(&client, &WifiClient::connected);
        client.start("wrong");
        QVERIFY(!tablet.finishHandshake());
        QTRY_COMPARE(rejected.count(), 1); // After looking for other tablets
        QTest::qWait(1300);
        QCOMPARE(tablet.handshakes, 1);
        QCOMPARE(connectedSpy.count(), 0);
    }

    void ignoresHostThatCannotProveItself() {
        FakeTablet rogue;
        rogue.knowsPassword = false;
        WifiClient client(rogue.serverPort());
        useDirect(client);
        int events = 0;
        client.decoder.onEvent = [&](AccessoryEventData &) { ++events; };
        QSignalSpy connectedSpy(&client, &WifiClient::connected);
        client.start(PASSWORD);
        QVERIFY(rogue.finishHandshake(packet(1)));
        QTest::qWait(300);
        QCOMPARE(events, 0);
        QCOMPARE(connectedSpy.count(), 0);
    }

    void findsTabletBySearching() {
        FakeTablet tablet;
        WifiClient client(tablet.serverPort());
        useSearch(client, {"127.0.0.1"});
        QSignalSpy connectedSpy(&client, &WifiClient::connected);
        client.start(PASSWORD);
        QVERIFY(tablet.finishHandshake());
        QTRY_COMPARE(connectedSpy.count(), 1);
        QCOMPARE(connectedSpy.first().first().toString(), QString("127.0.0.1"));
    }

    // The router gave the tablet a new address since last time. The old one is a
    // listener that never says anything, like a host that drops packets.
    void outdatedAddressDoesNotGetInTheWay() {
        FakeTablet tablet;
        QTcpServer old;
        old.listen(QHostAddress("127.0.0.9"), tablet.serverPort());
        WifiClient client(tablet.serverPort());
        useSearch(client, {"127.0.0.1"});
        QSignalSpy connectedSpy(&client, &WifiClient::connected);
        QElapsedTimer time;
        time.start();
        client.start(PASSWORD, QHostAddress("127.0.0.9"));
        QVERIFY(tablet.finishHandshake());
        QTRY_COMPARE(connectedSpy.count(), 1);
        QVERIFY2(time.elapsed() < 7000, qPrintable(QString::number(time.elapsed())));
    }

    void enteredAddressWorksWithoutSearching() {
        FakeTablet tablet;
        WifiClient client(tablet.serverPort());
        useSearch(client, {});
        QSignalSpy connectedSpy(&client, &WifiClient::connected);
        client.start(PASSWORD, QHostAddress("127.0.0.1"));
        QVERIFY(tablet.finishHandshake());
        QTRY_COMPARE(connectedSpy.count(), 1);
    }

    void skipsOtherPeoplesTablet() {
        FakeTablet other;
        other.password = "someone-else";
        FakeTablet mine("127.0.0.2", other.serverPort());
        QVERIFY(mine.isListening());
        connect(&other, &QTcpServer::newConnection, &other, [&] { other.finishHandshake(); }, Qt::QueuedConnection);
        WifiClient client(other.serverPort());
        useSearch(client, {"127.0.0.1", "127.0.0.2"});
        QSignalSpy connectedSpy(&client, &WifiClient::connected);
        QSignalSpy rejected(&client, &WifiClient::passwordRejected);
        client.start(PASSWORD);
        QVERIFY2(QTest::qWaitFor([&] { return mine.handshakes > 0; }, 5000), qPrintable(QString("other: %1 answers, %2 handshakes; mine: %3 answers").arg(other.answers).arg(other.handshakes).arg(mine.answers)));
        QVERIFY(mine.finishHandshake());
        QTRY_COMPARE(connectedSpy.count(), 1);
        QCOMPARE(connectedSpy.first().first().toString(), QString("127.0.0.2"));
        QCOMPARE(rejected.count(), 0);
    }

    void ignoresAnswersToQuestionsItDidNotAsk() {
        FakeTablet tablet;
        tablet.spoofedToken = true;
        WifiClient client(tablet.serverPort());
        useSearch(client, {"127.0.0.1"});
        client.start(PASSWORD);
        QTRY_VERIFY(tablet.answers >= 2);
        QCOMPARE(tablet.handshakes, 0);
    }

    void asksForHelpWhenNothingAnswers() {
        WifiClient client(1);
        useSearch(client, {});
        QSignalSpy notFound(&client, &WifiClient::notFound);
        QSignalSpy status(&client, &WifiClient::statusChanged);
        client.start(PASSWORD);
        QTRY_COMPARE_WITH_TIMEOUT(notFound.count(), 1, 9000);
        QVERIFY(status.last().first().toString().contains("enter the address"));
        QTest::qWait(1500);
        QCOMPARE(notFound.count(), 1);
    }

    void reportsVersionMismatch() {
        FakeTablet tablet;
        tablet.version = 3;
        WifiClient client(tablet.serverPort());
        useDirect(client);
        QSignalSpy status(&client, &WifiClient::statusChanged);
        client.start(PASSWORD);
        QTRY_VERIFY(!status.isEmpty() && status.last().first().toString().contains("Update both apps"));
    }

    void noticesLosingTheTabletWhileDrawing_data() {
        QTest::addColumn<bool>("drawing");
        QTest::newRow("drawing") << true;
        QTest::newRow("idle")    << false; // Out of range, tablet asleep etc.
    }
    void noticesLosingTheTabletWhileDrawing() {
        QFETCH(bool, drawing);
        FakeTablet tablet;
        WifiClient client(tablet.serverPort());
        useDirect(client);
        client.linkTimeoutMs = 300;
        QSignalSpy connectedSpy(&client, &WifiClient::connected);
        QSignalSpy disconnectedSpy(&client, &WifiClient::disconnected);
        QSignalSpy pattern(&client, &WifiClient::losesTabletWhileDrawing);
        client.start(PASSWORD);
        for (int i = 1; i <= 2; ++i) {
            tablet.peer = nullptr;
            QVERIFY(tablet.finishHandshake());
            QTRY_COMPARE(connectedSpy.count(), i);
            tablet.peer->write(drawing ? packet(1) : QByteArray(22, 127));
            QCOMPARE(pattern.count(), 0); // Once can happen to anybody
            QTRY_COMPARE(disconnectedSpy.count(), i);
        }
        QCOMPARE(pattern.count(), drawing ? 1 : 0);
        if (drawing) QCOMPARE(pattern.first().first().toString(), QString("lo"));
    }

    // Out of range: no FIN ever arrives, the data just stops.
    void noticesSilentTablet() {
        FakeTablet tablet;
        WifiClient client(tablet.serverPort());
        useDirect(client);
        QSignalSpy disconnectedSpy(&client, &WifiClient::disconnected);
        client.start(PASSWORD);
        QVERIFY(tablet.finishHandshake());
        QTRY_COMPARE_WITH_TIMEOUT(disconnectedSpy.count(), 1, 6000);
        QVERIFY(tablet.peer->bytesAvailable() >= 2); // keep-alives were sent
    }
};

QTEST_GUILESS_MAIN(TestWifiClient)
#include "test_wificlient.moc"
