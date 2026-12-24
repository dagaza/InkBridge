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

echo "Installing device permissions..."
install -Dm644 "$DESKTOP/assets/70-inkbridge.rules" /etc/udev/rules.d/70-inkbridge.rules
rm -f /etc/udev/rules.d/99-inkbridge.rules # Installed by earlier versions
sh "$DESKTOP/packaging/postinst"

echo "Installing the launcher..."
install -Dm644 "$DESKTOP/assets/inkbridge.png" /usr/share/icons/hicolor/512x512/apps/inkbridge.png
install -Dm644 "$DESKTOP/assets/inkbridge.desktop" /usr/share/applications/inkbridge.desktop

if [ -x "$BINARY" ]; then
    echo "Installing the program..."
    install -Dm755 "$BINARY" /usr/bin/InkBridge
elif ! command -v InkBridge >/dev/null; then
    echo "Note: InkBridge is not built yet. Build it (see README.md), then run this again."
fi

echo "Done. If your tablet is already plugged in, unplug it and plug it back in."
