#ifndef PACKETDECODER_H
#define PACKETDECODER_H

#include <array>
#include <cstddef>
#include <cstdint>
#include <functional>
#include "accessory.h"
#include "protocol.h"

/**
 * Turns a raw byte stream into pen events.
 *
 * TCP and RFCOMM are byte streams: a read may end in the middle of a packet.
 * The unfinished tail is kept and completed by the next feed(), because
 * dropping it would shift every later packet out of alignment.
 *
 * Use one decoder per connection, or call reset() when a new one starts.
 */
class PacketDecoder
{
public:
    std::function<void(AccessoryEventData&)> onEvent;
    std::function<void()> onHeartbeat; // Idle keep-alive (all bytes 127)
    std::function<void(int width, int height)> onTabletSize;

    void feed(const void* data, std::size_t size);
    void reset() { m_pendingSize = 0; }
    unsigned eventCount() const { return m_eventCount; } // Pen events so far

private:
    void decode(const uint8_t* raw);

    std::array<uint8_t, sizeof(PenPacket)> m_pending{};
    std::size_t m_pendingSize = 0;
    unsigned m_eventCount = 0;
};

#endif // PACKETDECODER_H
