import QtQuick 2.12
import QtQuick.Controls 2.12
import QtQuick.Layouts 1.12

// A row of buttons of which one is selected.
RowLayout {
    id: root

    property var theme              // The window, for its colors
    property var options: []
    property int currentIndex: -1   // -1: none of them
    signal chosen(int index)

    spacing: 8

    Repeater {
        model: root.options
        delegate: Button {
            id: choice
            readonly property bool selected: index === root.currentIndex

            text: modelData
            Layout.preferredHeight: 36
            leftPadding: 14
            rightPadding: 14
            onClicked: root.chosen(index)

            contentItem: Text {
                text: choice.text
                font.pixelSize: 13
                font.weight: choice.selected ? Font.DemiBold : Font.Normal
                color: choice.selected ? "white" : root.theme.textCol
                horizontalAlignment: Text.AlignHCenter
                verticalAlignment: Text.AlignVCenter
            }
            background: Rectangle {
                radius: 8
                color: choice.selected ? root.theme.accentCol
                     : choice.down ? root.theme.btnDownCol
                     : choice.hovered ? root.theme.btnHoverCol : "transparent"
                border.width: 1
                border.color: choice.selected ? root.theme.accentCol : root.theme.borderCol
            }
        }
    }
}
