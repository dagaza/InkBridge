#ifndef WIFIDIRECTCLIENT_H
#define WIFIDIRECTCLIENT_H

#include <QByteArray>
#include <QElapsedTimer>
#include <QHostAddress>
#include <QObject>
#include <QTcpSocket>
#include <QTimer>
#include <functional>
#include "packetdecoder.h"

/**
 * Connects to the InkBridge app over the tablet's Wi-Fi Direct network.
 *
 * The tablet listens and this PC connects, so no port has to be opened in the
 * PC's firewall. Keeps trying until stopped, and reconnects when the link drops.
 *
 * Meant to live in its own thread so that UI work cannot delay pen input:
 * start() and stop() may be called from any thread, signals are delivered
 * across threads by Qt, and the decoder and onStreamEnded run in this object's
 * thread.
 */
class WifiDirectClient : public QObject
{
    Q_OBJECT

public:
    // Android always gives the owner of a Wi-Fi Direct group this address.
    explicit WifiDirectClient(const QHostAddress &tablet = QHostAddress("192.168.49.1"),
                              quint16 port = 4545, QObject *parent = nullptr);

    void start(const QString &password);
    void stop();

    // Set these up before the client is started.
    PacketDecoder decoder;
    std::function<void()> onStreamEnded;

    // Password proof, see WifiHandshake.kt. Public for the tests.
    static QByteArray proof(const QString &password, const QByteArray &role,
                            const QByteArray &tabletNonce, const QByteArray &pcNonce);

signals:
    void connected();
    void disconnected();
    void passwordRejected(); // Not retried until start() is called again
    void statusChanged(QString message);

private:
    enum class State { Idle, Waiting, Connecting, AwaitHello, AwaitResult, Streaming };

    void tryConnect();
    void dropAndRetry();
    void onReadyRead();
    bool handleHello();
    bool handleResult();
    void checkLink();
    void setStatus(const QString &message);

    const QHostAddress m_tablet;
    const quint16      m_port;
    State              m_state = State::Idle;
    QString            m_password;
    QString            m_status;
    QByteArray         m_buffer; // Handshake bytes received so far
    QByteArray         m_tabletNonce;
    QByteArray         m_pcNonce;

    // Children, so that they move to the worker thread together with this.
    QTcpSocket   *m_socket;
    QTimer       *m_retryTimer;
    QTimer       *m_deadline;  // For connecting and the handshake
    QTimer       *m_linkTimer; // Sends keep-alives and notices a dead link
    QElapsedTimer m_lastData;
};

#endif // WIFIDIRECTCLIENT_H
