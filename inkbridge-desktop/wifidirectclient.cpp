#include "wifidirectclient.h"

#include <QCryptographicHash>
#include <QDebug>
#include <QMessageAuthenticationCode>
#include <QNetworkProxy>
#include <QRandomGenerator>

// Handshake format: see WifiHandshake.kt, which must match.
static const QByteArray MAGIC        = "INKB";
static constexpr char   VERSION      = 2;
static constexpr int    NONCE_SIZE   = 16;
static constexpr int    MAC_SIZE     = 32;
static constexpr int    HELLO_SIZE   = 4 + 1 + NONCE_SIZE;
static constexpr int    RESULT_SIZE  = 1 + MAC_SIZE;

static constexpr int RETRY_MS     = 1000;
static constexpr int DEADLINE_MS  = 4000;
static constexpr int KEEPALIVE_MS = 1000;
// The tablet sends something at least every 100 ms, so this means it is gone.
static constexpr int LINK_TIMEOUT_MS = 3000;

WifiDirectClient::WifiDirectClient(const QHostAddress &tablet, quint16 port, QObject *parent)
    : QObject(parent), m_tablet(tablet), m_port(port)
    , m_socket(new QTcpSocket(this)), m_retryTimer(new QTimer(this))
    , m_deadline(new QTimer(this)), m_linkTimer(new QTimer(this))
{
    m_socket->setProxy(QNetworkProxy::NoProxy);
    m_retryTimer->setSingleShot(true);
    m_deadline->setSingleShot(true);

    connect(m_retryTimer, &QTimer::timeout, this, &WifiDirectClient::tryConnect);
    connect(m_deadline,   &QTimer::timeout, this, &WifiDirectClient::dropAndRetry);
    connect(m_linkTimer,  &QTimer::timeout, this, &WifiDirectClient::checkLink);
    connect(m_socket, &QTcpSocket::readyRead, this, &WifiDirectClient::onReadyRead);
    connect(m_socket, &QTcpSocket::connected, this, [this] {
        m_socket->setSocketOption(QAbstractSocket::LowDelayOption, 1);
        m_state = State::AwaitHello;
        m_deadline->start(DEADLINE_MS);
    });
    // Refused, unreachable and closed connections all end up here.
    connect(m_socket, &QTcpSocket::stateChanged, this, [this](QAbstractSocket::SocketState state) {
        if (state == QAbstractSocket::UnconnectedState) dropAndRetry();
    });
}

void WifiDirectClient::start(const QString &password)
{
    QMetaObject::invokeMethod(this, [this, password] {
        stop();
        m_password = password;
        m_state = State::Waiting;
        tryConnect();
    });
}

void WifiDirectClient::stop()
{
    QMetaObject::invokeMethod(this, [this] {
        const bool wasStreaming = m_state == State::Streaming;
        m_state = State::Idle; // First, so that closing the socket doesn't trigger a retry
        m_status.clear();
        m_retryTimer->stop();
        m_deadline->stop();
        m_linkTimer->stop();
        m_socket->abort();
        if (wasStreaming) {
            if (onStreamEnded) onStreamEnded();
            emit disconnected();
        }
    });
}

void WifiDirectClient::tryConnect()
{
    if (m_state != State::Waiting) return;
    setStatus("WiFi Direct: Waiting for the tablet. Join the network it shows in this PC's WiFi settings.");
    m_buffer.clear();
    m_state = State::Connecting;
    m_deadline->start(DEADLINE_MS);
    m_socket->connectToHost(m_tablet, m_port);
}

void WifiDirectClient::dropAndRetry()
{
    if (m_state == State::Idle || m_state == State::Waiting) return;
    const bool wasStreaming = m_state == State::Streaming;
    m_state = State::Waiting; // First: abort() reports a state change right away
    m_deadline->stop();
    m_linkTimer->stop();
    m_socket->abort();
    m_retryTimer->start(RETRY_MS);
    if (wasStreaming) {
        if (onStreamEnded) onStreamEnded();
        m_status.clear();
        emit disconnected();
    }
}

void WifiDirectClient::onReadyRead()
{
    if (m_state != State::Streaming) {
        m_buffer += m_socket->readAll();
        if (m_state == State::AwaitHello && !handleHello()) return;
        if (m_state == State::AwaitResult && !handleResult()) return;
        if (m_state != State::Streaming) return;
        decoder.feed(m_buffer.constData(), m_buffer.size());
        m_buffer.clear();
        return;
    }
    m_lastData.start();
    const QByteArray data = m_socket->readAll();
    decoder.feed(data.constData(), data.size());
}

// Both return true once their message has arrived and is valid.
bool WifiDirectClient::handleHello()
{
    if (m_buffer.size() < HELLO_SIZE) return false;
    if (!m_buffer.startsWith(MAGIC)) {
        dropAndRetry(); // Some other service
        return false;
    }
    if (m_buffer.at(MAGIC.size()) != VERSION) {
        setStatus("WiFi Direct: The tablet runs a different version of InkBridge. Update both apps.");
        dropAndRetry();
        return false;
    }
    m_tabletNonce = m_buffer.mid(MAGIC.size() + 1, NONCE_SIZE);
    m_buffer.remove(0, HELLO_SIZE);

    quint32 random[NONCE_SIZE / sizeof(quint32)];
    QRandomGenerator::system()->fillRange(random);
    m_pcNonce = QByteArray(reinterpret_cast<const char *>(random), NONCE_SIZE);

    m_socket->write(MAGIC + VERSION + m_pcNonce + proof(m_password, "pc", m_tabletNonce, m_pcNonce));
    m_state = State::AwaitResult;
    return true;
}

bool WifiDirectClient::handleResult()
{
    if (m_buffer.size() < RESULT_SIZE) return false;
    if (m_buffer.at(0) != 1) {
        stop();
        emit passwordRejected();
        return false;
    }
    // The tablet has to prove itself too, or any host at this address could
    // move the pointer.
    if (m_buffer.mid(1, MAC_SIZE) != proof(m_password, "tablet", m_tabletNonce, m_pcNonce)) {
        qWarning() << "[WiFi] Host at the tablet's address does not know the password.";
        dropAndRetry();
        return false;
    }
    m_buffer.remove(0, RESULT_SIZE);
    m_deadline->stop();
    m_state = State::Streaming;
    decoder.reset();
    m_lastData.start();
    m_linkTimer->start(KEEPALIVE_MS);
    emit connected();
    return true;
}

void WifiDirectClient::checkLink()
{
    if (m_lastData.elapsed() > LINK_TIMEOUT_MS) {
        qDebug() << "[WiFi] Tablet went silent, reconnecting.";
        dropAndRetry();
        return;
    }
    m_socket->write("\0", 1);
}

void WifiDirectClient::setStatus(const QString &message)
{
    if (m_status == message) return;
    m_status = message;
    emit statusChanged(message);
}

QByteArray WifiDirectClient::proof(const QString &password, const QByteArray &role,
                                   const QByteArray &tabletNonce, const QByteArray &pcNonce)
{
    return QMessageAuthenticationCode::hash(role + tabletNonce + pcNonce, password.toUtf8(),
                                            QCryptographicHash::Sha256);
}
