import QtQuick 2.12
import QtQuick.Controls 2.12

// A quiet text button for the bottom of the sidebar.
Button {
    id: root

    property var theme // The window, for its colors

    implicitHeight: 36

    contentItem: Text {
        text: root.text
        font.pixelSize: 13
        font.weight: Font.Medium
        color: root.hovered ? root.theme.accentCol : root.theme.subTextCol
        horizontalAlignment: Text.AlignHCenter
        verticalAlignment: Text.AlignVCenter
        Behavior on color { ColorAnimation { duration: 150 } }
    }

    background: Rectangle {
        color: root.down ? root.theme.btnDownCol : (root.hovered ? root.theme.btnHoverCol : "transparent")
        radius: 8
        border.color: root.hovered ? Qt.rgba(root.theme.accentCol.r, root.theme.accentCol.g, root.theme.accentCol.b, 0.3) : "transparent"
        Behavior on color { ColorAnimation { duration: 150 } }
    }
}
