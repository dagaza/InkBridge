#include "packetdecoder.h"

#include <algorithm>
#include <cstring>

static_assert(sizeof(PenPacket) == 22, "Wire format must match the Android app");

static constexpr uint8_t HEARTBEAT_BYTE = 127;
static constexpr float   PRESSURE_SCALE = 4096.0f; // Android sends pressure * 4096

void PacketDecoder::feed(const void* data, std::size_t size)
{
    const uint8_t* in = static_cast<const uint8_t*>(data);

    // Finish the packet left over from the previous read first.
    if (m_pendingSize > 0) {
        const std::size_t take = std::min(size, m_pending.size() - m_pendingSize);
        std::memcpy(m_pending.data() + m_pendingSize, in, take);
        m_pendingSize += take;
        in   += take;
        size -= take;
        if (m_pendingSize < m_pending.size()) return;
        m_pendingSize = 0;
        decode(m_pending.data());
    }

    while (size >= sizeof(PenPacket)) {
        decode(in);
        in   += sizeof(PenPacket);
        size -= sizeof(PenPacket);
    }

    if (size > 0) {
        std::memcpy(m_pending.data(), in, size);
        m_pendingSize = size;
    }
}

void PacketDecoder::decode(const uint8_t* raw)
{
    if (std::all_of(raw, raw + sizeof(PenPacket),
                    [](uint8_t b) { return b == HEARTBEAT_BYTE; })) {
        if (onHeartbeat) onHeartbeat();
        return;
    }

    PenPacket packet;
    std::memcpy(&packet, raw, sizeof(packet));

    if (packet.toolType == TABLET_SIZE_TOOL_TYPE) {
        if (onTabletSize) onTabletSize(packet.x, packet.y);
        return;
    }

    AccessoryEventData event;
    event.toolType = packet.toolType;
    event.action   = packet.action;
    event.x        = packet.x;
    event.y        = packet.y;
    event.pressure = static_cast<float>(packet.pressure) / PRESSURE_SCALE;
    event.tiltX    = packet.tiltX;
    event.tiltY    = packet.tiltY;
    ++m_eventCount;
    if (onEvent) onEvent(event);
}
