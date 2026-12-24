#ifndef DEBUGFLAG_H
#define DEBUGFLAG_H

#include <atomic>

namespace InkBridge {
    // Verbose event logging. Read from the input threads, written from the UI.
    inline std::atomic<bool> debugMode{false};
}

#endif // DEBUGFLAG_H
