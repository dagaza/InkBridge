#!/bin/bash
#
# Sets up InkBridge on this computer: device permissions, application launcher
# and, when it has been built, the program itself.
#
#   sudo ./INSTALL.sh

set -euo pipefail

if [ "$EUID" -ne 0 ]; then
    echo "Please run as root: sudo ./INSTALL.sh" >&2
    exit 1
fi

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DESKTOP="$HERE/inkbridge-desktop"
BINARY="$DESKTOP/build/InkBridge"

# Never install a build that is older than the source code it should contain.
if [ -x "$BINARY" ]; then
    CHANGED="$(find "$DESKTOP" \( -path "$DESKTOP/build*" -o -path "$DESKTOP/tests" \) -prune -o \
        -type f \( -name '*.cpp' -o -name '*.c' -o -name '*.h' -o -name '*.qml' -o -name '*.qrc' \) \
        -newer "$BINARY" -print -quit)"
    if [ -n "$CHANGED" ]; then
        echo "The program in inkbridge-desktop/build is older than the source code." >&2
        echo "Build it again (see README.md), then run this again. Nothing was installed." >&2
        exit 1
    fi
fi

echo "Installing device permissions..."
install -Dm644 "$DESKTOP/assets/70-inkbridge.rules" /etc/udev/rules.d/70-inkbridge.rules
rm -f /etc/udev/rules.d/99-inkbridge.rules # Installed by earlier versions
sh "$DESKTOP/packaging/postinst"

echo "Installing the launcher..."
install -Dm644 "$DESKTOP/assets/inkbridge.png" /usr/share/icons/hicolor/512x512/apps/inkbridge.png
install -Dm644 "$DESKTOP/assets/inkbridge.desktop" /usr/share/applications/inkbridge.desktop

install -Dm755 "$DESKTOP/packaging/wifi-fix" /usr/lib/inkbridge/wifi-fix
install -Dm644 "$DESKTOP/packaging/com.github.dagaza.inkbridge.policy" \
    /usr/share/polkit-1/actions/com.github.dagaza.inkbridge.policy

if [ -x "$BINARY" ]; then
    echo "Installing the program..."
    install -Dm755 "$BINARY" /usr/bin/InkBridge
elif ! command -v InkBridge >/dev/null; then
    echo "Note: InkBridge is not built yet. Build it (see README.md), then run this again."
fi

echo "Done. If your tablet is already plugged in, unplug it and plug it back in."
