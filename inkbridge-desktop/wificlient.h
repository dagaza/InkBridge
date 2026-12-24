#ifndef WIFICLIENT_H
#define WIFICLIENT_H

#include <QByteArray>
#include <QElapsedTimer>
#include <QHostAddress>
#include <QObject>
#include <QTcpSocket>
#include <QTimer>
#include <QUdpSocket>
#include <functional>
#include "packetdecoder.h"

/**
 * Connects to the InkBridge app on the tablet over Wi-Fi, either on the tablet's
 * own Wi-Fi Direct network or on a network that both devices are on.
 *
 * The tablet listens and this PC connects, so no port has to be opened in the
 * PC's firewall. Keeps trying until stopped, and reconnects when the link drops.
 *
 * On a shared network the tablet is found by broadcasting a question that it
 * answers. Where that is blocked, the user can enter the tablet's address.
 *
 * Meant to live in its own thread so that UI work cannot delay pen input:
 * start() and stop() may be called from any thread, signals are delivered
 * across threads by Qt, and the decoder and onStreamEnded run in this object's
 * thread.
 */
class WifiClient : public QObject
{
    Q_OBJECT

public:
    explicit WifiClient(quint16 port = 4545, QObject *parent = nullptr);

    // knownAddress: where the tablet was last time, or what the user entered.
    void start(const QString &password, const QHostAddress &knownAddress = {});
    void stop();

    // Set these up before the client is started.
    PacketDecoder decoder;
    std::function<void()> onStreamEnded;

    // Where to look for the tablet. Replaced by the tests.
    std::function<QList<QHostAddress>()> directAddresses; // Connect without asking
    std::function<QList<QHostAddress>()> probeAddresses;  // Ask who is there

    int linkTimeoutMs = 3000; // Shortened by the tests

    static bool isDirectAddress(const QHostAddress &address); // On a Wi-Fi Direct network?

    // Password proof, see WifiHandshake.kt. Public for the tests.
    static QByteArray proof(const QString &password, const QByteArray &role,
                            const QByteArray &tabletNonce, const QByteArray &pcNonce);

signals:
    void connected(QString tabletAddress);
    void notFound(); // Still looking, but the user may have to help
    void disconnected();
    void passwordRejected(); // Not retried until start() is called again
    void statusChanged(QString message);
    // The tablet went silent in the middle of drawing, twice within minutes, on
    // a shared network. Typical of Wi-Fi drivers that fail to set up a direct
    // link (TDLS), which tablets start when there is much traffic.
    void losesTabletWhileDrawing(QString networkInterface);

private:
    enum class State { Idle, Waiting, Connecting, AwaitHello, AwaitResult, Streaming };

    void tryConnect();
    void connectTo(const QHostAddress &address, bool answered);
    void sendProbe();
    void onProbeAnswer();
    void updateSearchStatus();
    void dropAndRetry();
    void onReadyRead();
    bool handleHello();
    bool handleResult();
    void checkLink();
    void noteSilence();
    void setStatus(const QString &message);

    const quint16      m_port;
    State              m_state = State::Idle;
    QString            m_password;
    QString            m_status;
    QByteArray         m_buffer; // Handshake bytes received so far
    QByteArray         m_tabletNonce;
    QByteArray         m_pcNonce;

    QHostAddress        m_known;
    bool                m_knownTried = false;
    QHostAddress        m_target;           // Connected or connecting to this
    bool                m_targetAnswered = false; // It answered a probe, so it is there
    QList<QHostAddress> m_queue;            // To try next
    QList<QHostAddress> m_answered;         // Answered a probe while we were busy
    QList<QHostAddress> m_rejectedBy;       // Tablets that did not accept the password
    int                 m_emptyRounds = 0;
    bool                m_versionMismatch = false;
    bool                m_notFoundReported = false;
    QByteArray          m_probeToken;       // Only answers to our own question count
    QElapsedTimer       m_searchTime;

    // Children, so that they move to the worker thread together with this.
    QTcpSocket   *m_socket;
    QUdpSocket   *m_probeSocket;
    QTimer       *m_retryTimer;
    QTimer       *m_deadline;  // For connecting and the handshake
    QTimer       *m_linkTimer; // Sends keep-alives and notices a dead link
    QElapsedTimer m_lastData;
    QElapsedTimer m_lastPen;      // Invalid until the pen is used
    QElapsedTimer m_firstSilence; // While drawing
};

#endif // WIFICLIENT_H
