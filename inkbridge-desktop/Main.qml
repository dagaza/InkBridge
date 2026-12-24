import QtQuick 2.12
import QtQuick.Controls 2.12
import QtQuick.Layouts 1.12
import QtQuick.Window 2.12
import QtGraphicalEffects 1.12

ApplicationWindow {
    id: window
    width: 1200
    height: 960
    minimumWidth: 1080
    minimumHeight: 900
    visible: true
    title: "InkBridge Desktop"
    
    // --- ENHANCED THEME PALETTE ---
    property bool isDark: backend.darkMode
    property color bgCol: isDark ? "#0a0a0a" : "#fafafa"
    property color sidebarCol: isDark ? "#161616" : "#ffffff"
    property color cardCol: isDark ? "#1e1e1e" : "#ffffff"
    property color cardHoverCol: isDark ? "#242424" : "#f8f8f8"
    property color textCol: isDark ? "#e8e8e8" : "#1a1a1a"
    property color subTextCol: isDark ? "#a0a0a0" : "#6b6b6b"
    property color borderCol: isDark ? "#2a2a2a" : "#e5e5e5"
    property color btnHoverCol: isDark ? "#2d2d2d" : "#f0f0f0"
    property color btnDownCol: isDark ? "#1a1a1a" : "#e0e0e0"
    
    // Brand Colors - More vibrant
    property color accentCol: "#0084ff"
    property color accentHoverCol: "#0073e6"
    property color bluetoothCol: "#0082C8"
    property color wifiCol: "#00a8e8"
    property color successCol: "#00c853"
    property color errorCol: "#ff3b30"
    property color warningCol: "#ff9500"
    
    // Animation properties
    property int animDuration: 200
    property int longAnimDuration: 300

    color: bgCol

    // Smooth theme transition
    Behavior on bgCol { ColorAnimation { duration: animDuration } }

    RowLayout {
        anchors.fill: parent
        spacing: 0

        // ============================
        // LEFT SIDEBAR
        // ============================
        Rectangle {
            Layout.fillHeight: true
            Layout.preferredWidth: 280
            color: sidebarCol
            
            Behavior on color { ColorAnimation { duration: animDuration } }
            
            // Subtle gradient overlay for depth
            Rectangle {
                anchors.fill: parent
                gradient: Gradient {
                    GradientStop { position: 0.0; color: Qt.rgba(255, 255, 255, isDark ? 0.01 : 0.03) }
                    GradientStop { position: 1.0; color: "transparent" }
                }
            }
            
            // Border Line
            Rectangle {
                anchors.right: parent.right
                anchors.top: parent.top
                anchors.bottom: parent.bottom
                width: 1
                color: borderCol
                Behavior on color { ColorAnimation { duration: animDuration } }
            }

            ColumnLayout {
                anchors.fill: parent
                anchors.leftMargin: 28
                anchors.rightMargin: 28
                anchors.topMargin: 36
                anchors.bottomMargin: 24
                spacing: 24

                // 1. HEADER
                Item {
                    Layout.fillWidth: true
                    Layout.preferredHeight: 50 // Fixed height for the header bar

                    RowLayout { // Changed to RowLayout (usually better for headers) or keep Column if you stack title under logo
                        anchors.fill: parent
                        anchors.leftMargin: 16 // Give it some breathing room from the edge
                        anchors.rightMargin: 16
                        spacing: 12

                        Image {
                            id: appLogo
                            source: "qrc:/assets/inkbridge_wordmark.svg"

                            // Layout Properties
                            Layout.preferredHeight: 42
                            Layout.alignment: Qt.AlignVCenter // Centers it vertically in the 50px header

                            // Standard Image Properties
                            fillMode: Image.PreserveAspectFit
                            mipmap: true // Smooths edges when downscaling

                            // SVG QUALITY FIX
                            // Only set height. Width is auto-calculated by aspect ratio.
                            sourceSize.height: Layout.preferredHeight * Screen.devicePixelRatio
                        }

                        // Use a "Spacer" if you want the logo on the left and settings on the right
                        Item { Layout.fillWidth: true } 

                        /* Label {
                            text: "Tablet & Stylus Driver App"
                            visible: false 
                            // ... (rest of your label code)
                        }
                        */
                    }
                }

                // 2. ENHANCED STATUS CARD (Simplified)
                Rectangle {
                    Layout.fillWidth: true
                    implicitHeight: 76 // Fixed height now
                    radius: 12
                    color: backend.isConnected ? Qt.rgba(0, 200/255, 83/255, 0.12) : Qt.rgba(160/255, 160/255, 160/255, 0.08)
                    border.color: backend.isConnected ? Qt.rgba(0, 200/255, 83/255, 0.4) : Qt.rgba(160/255, 160/255, 160/255, 0.2)
                    border.width: 1
                    
                    Behavior on color { ColorAnimation { duration: longAnimDuration } }
                    Behavior on border.color { ColorAnimation { duration: longAnimDuration } }

                    RowLayout {
                        anchors.fill: parent
                        anchors.margins: 18
                        spacing: 16
                        
                        // Animated status indicator
                        Item {
                            width: 14
                            height: 14
                            Layout.alignment: Qt.AlignVCenter // Centered vertically now
                            
                            Rectangle {
                                anchors.centerIn: parent
                                width: 14
                                height: 14
                                radius: 7
                                color: backend.isConnected ? successCol : subTextCol
                                
                                Behavior on color { ColorAnimation { duration: longAnimDuration } }
                                
                                // Pulse animation when connected
                                SequentialAnimation on scale {
                                    running: backend.isConnected
                                    loops: Animation.Infinite
                                    NumberAnimation { from: 1.0; to: 1.2; duration: 1000; easing.type: Easing.InOutQuad }
                                    NumberAnimation { from: 1.2; to: 1.0; duration: 1000; easing.type: Easing.InOutQuad }
                                }
                            }
                        }
                        
                        ColumnLayout {
                            Layout.fillWidth: true
                            spacing: 3
                            Layout.alignment: Qt.AlignVCenter
                            
                            Label {
                                text: "STATUS"
                                font.pixelSize: 10
                                font.weight: Font.Bold
                                font.letterSpacing: 0.8
                                color: subTextCol
                                Behavior on color { ColorAnimation { duration: animDuration } }
                            }
                            
                            Label {
                                text: backend.isConnected ? "Connected" : "Disconnected"
                                font.pixelSize: 16
                                font.weight: Font.DemiBold
                                color: backend.isConnected ? successCol : textCol
                                Behavior on color { ColorAnimation { duration: longAnimDuration } }
                            }
                        }
                    }
                }

                // What is happening right now, including connection errors
                Label {
                    Layout.fillWidth: true
                    text: backend.connectionStatus
                    wrapMode: Text.WordWrap
                    font.pixelSize: 12
                    color: subTextCol
                    Behavior on color { ColorAnimation { duration: animDuration } }
                }

                // Shown when the virtual tablet could not be created
                Rectangle {
                    visible: backend.inputError !== ""
                    Layout.fillWidth: true
                    implicitHeight: inputErrorLayout.implicitHeight + 24
                    radius: 10
                    color: Qt.rgba(1, 59/255, 48/255, 0.1)
                    border.color: errorCol
                    border.width: 1

                    ColumnLayout {
                        id: inputErrorLayout
                        anchors.fill: parent
                        anchors.margins: 12
                        spacing: 8

                        Label {
                            Layout.fillWidth: true
                            text: "The pen can't control this PC"
                            wrapMode: Text.WordWrap
                            font.pixelSize: 13
                            font.weight: Font.DemiBold
                            color: errorCol
                        }
                        Label {
                            Layout.fillWidth: true
                            text: backend.inputError + "\n\nRun INSTALL.sh with sudo to set up permissions, then retry."
                            wrapMode: Text.WordWrap
                            font.pixelSize: 12
                            color: textCol
                        }
                        Button {
                            text: "Retry"
                            onClicked: backend.setupInputDevice()
                        }
                    }
                }

                // 3. SEPARATE RESET BUTTON (With Tooltip)
                Button {
                    id: resetBtn
                    visible: backend.isConnected
                    Layout.fillWidth: true
                    Layout.preferredHeight: 44
                    text: "Reset Connection"
                    
                    property color baseColor: "transparent"
                    property color hoverColor: isDark ? Qt.rgba(1,1,1,0.05) : Qt.rgba(0,0,0,0.05)
                    property color borderColor: warningCol

                    contentItem: Text {
                        text: parent.text
                        font.weight: Font.Medium
                        font.pixelSize: 13
                        color: warningCol // Use warning color to indicate this is a "fix" action
                        horizontalAlignment: Text.AlignHCenter
                        verticalAlignment: Text.AlignVCenter
                        Behavior on color { ColorAnimation { duration: animDuration } }
                    }
                    
                    background: Rectangle {
                        color: parent.down ? parent.hoverColor : (parent.hovered ? parent.hoverColor : parent.baseColor)
                        border.color: parent.borderColor
                        border.width: 1
                        radius: 10
                        opacity: parent.enabled ? 1 : 0.5
                        
                        Behavior on color { ColorAnimation { duration: animDuration } }
                    }

                    // --- TOOLTIP ---
                    ToolTip {
                        visible: parent.hovered
                        delay: 500
                        timeout: 5000
                        
                        contentItem: Text {
                            text: "Cuts USB connection and restarts the\nAndroid app to fix connectivity issues."
                            color: isDark ? "#ffffff" : "#000000"
                            font.pixelSize: 12
                        }
                        
                        background: Rectangle {
                            color: isDark ? "#404040" : "#ffffff"
                            border.color: borderCol
                            radius: 4
                            layer.enabled: true
                            layer.effect: DropShadow {
                                transparentBorder: true
                                radius: 4
                                samples: 9
                                color: "#40000000"
                            }
                        }
                    }
                    
                    onClicked: {
                        console.log("Resetting USB...");
                        backend.forceUsbReset();
                    }
                }

                // 3. ENHANCED ACTION BUTTONS
                
                Button {
                    id: wifiDirectBtn
                    visible: true
                    Layout.fillWidth: true
                    Layout.preferredHeight: 48
                    text: backend.isWifiDirectRunning ? "Disconnect WiFi Direct" : "Connect via WiFi Direct"

                    property color wdCol: "#00c853"
                    property color baseColor: backend.isWifiDirectRunning ? errorCol : wdCol
                    property color hoverColor: backend.isWifiDirectRunning ? Qt.darker(errorCol, 1.1) : Qt.darker(wdCol, 1.1)

                    contentItem: Text {
                        text: parent.text
                        font.weight: Font.DemiBold
                        font.pixelSize: 14
                        font.letterSpacing: 0.2
                        color: "white"
                        horizontalAlignment: Text.AlignHCenter
                        verticalAlignment: Text.AlignVCenter
                    }

                    background: Rectangle {
                        color: parent.down ? Qt.darker(parent.baseColor, 1.2) :
                            (parent.hovered ? parent.hoverColor : parent.baseColor)
                        radius: 10
                        Behavior on color { ColorAnimation { duration: animDuration } }
                        layer.enabled: true
                        layer.effect: DropShadow {
                            transparentBorder: true
                            horizontalOffset: 0
                            verticalOffset: 2
                            radius: 8.0
                            samples: 17
                            color: Qt.rgba(0, 0, 0, 0.15)
                        }
                    }

                    scale: down ? 0.97 : 1.0
                    Behavior on scale { NumberAnimation { duration: 100 } }

                    onClicked: backend.toggleWifiDirect()
                }

                // Asked for once, then remembered
                RowLayout {
                    visible: backend.isWifiDirectRunning && !backend.isConnected
                    Layout.fillWidth: true
                    spacing: 8

                    TextField {
                        id: wifiPasswordField
                        Layout.fillWidth: true
                        text: backend.wifiPassword
                        placeholderText: "Password on tablet"
                        inputMethodHints: Qt.ImhNoAutoUppercase | Qt.ImhNoPredictiveText
                        selectByMouse: true
                        font.pixelSize: 13
                        color: textCol
                        placeholderTextColor: subTextCol
                        onAccepted: backend.setWifiPassword(text)
                        background: Rectangle {
                            implicitHeight: 38
                            radius: 8
                            color: isDark ? "#252525" : "#f5f5f5"
                            border.width: 1
                            border.color: wifiPasswordField.activeFocus ? accentCol : borderCol
                        }
                    }
                    Button {
                        text: "OK"
                        enabled: wifiPasswordField.text.trim() !== ""
                        opacity: enabled ? 1 : 0.5
                        Layout.preferredWidth: 48
                        Layout.preferredHeight: 38
                        onClicked: backend.setWifiPassword(wifiPasswordField.text)
                        contentItem: Text {
                            text: parent.text
                            font.pixelSize: 13
                            color: textCol
                            horizontalAlignment: Text.AlignHCenter
                            verticalAlignment: Text.AlignVCenter
                        }
                        background: Rectangle {
                            radius: 8
                            color: parent.down ? btnDownCol : (parent.hovered ? btnHoverCol : "transparent")
                            border.width: 1
                            border.color: borderCol
                        }
                    }
                }

                Button {
                    id: bluetoothBtn
                    visible: true
                    Layout.fillWidth: true
                    Layout.preferredHeight: 48
                    text: backend.isBluetoothRunning ? "Stop Bluetooth" : "Start Bluetooth"

                    property color btCol: "#0082C8"   // Bluetooth blue — add to window properties if preferred
                    property color baseColor: backend.isBluetoothRunning ? errorCol : btCol
                    property color hoverColor: backend.isBluetoothRunning ? Qt.darker(errorCol, 1.1) : Qt.darker(btCol, 1.1)

                    contentItem: Text {
                        text: parent.text
                        font.weight: Font.DemiBold
                        font.pixelSize: 14
                        font.letterSpacing: 0.2
                        color: "white"
                        horizontalAlignment: Text.AlignHCenter
                        verticalAlignment: Text.AlignVCenter
                    }

                    background: Rectangle {
                        color: parent.down ? Qt.darker(parent.baseColor, 1.2) :
                            (parent.hovered ? parent.hoverColor : parent.baseColor)
                        radius: 10

                        Behavior on color { ColorAnimation { duration: animDuration } }

                        layer.enabled: true
                        layer.effect: DropShadow {
                            transparentBorder: true
                            horizontalOffset: 0
                            verticalOffset: 2
                            radius: 8.0
                            samples: 17
                            color: Qt.rgba(0, 0, 0, 0.15)
                        }
                    }

                    scale: down ? 0.97 : 1.0
                    Behavior on scale { NumberAnimation { duration: 100 } }

                    onClicked: backend.toggleBluetooth()
                }

                Item { Layout.fillHeight: true }
                
                // ============================
                // FOOTER WITH SUPPORT BUTTON
                // ============================
                ColumnLayout {
                    Layout.fillWidth: true
                    spacing: 12
                    
                    // New Support Button
                    Button {
                        id: supportBtn
                        Layout.fillWidth: true
                        Layout.preferredHeight: 36
                        text: "Help & Support"
                        
                        contentItem: RowLayout {
                            spacing: 8
                            Item { Layout.fillWidth: true }
                            Text {
                                text: "Help & Support"
                                font.pixelSize: 13
                                font.weight: Font.Medium
                                color: supportBtn.hovered ? accentCol : subTextCol
                                Behavior on color { ColorAnimation { duration: 150 } }
                            }
                            Item { Layout.fillWidth: true }
                        }
                        
                        background: Rectangle {
                            color: supportBtn.down ? btnDownCol : (supportBtn.hovered ? btnHoverCol : "transparent")
                            radius: 8
                            border.color: supportBtn.hovered ? Qt.rgba(accentCol.r, accentCol.g, accentCol.b, 0.3) : "transparent"
                            Behavior on color { ColorAnimation { duration: 150 } }
                        }
                        
                        onClicked: onboarding.visible = true
                    }

                    Rectangle {
                        Layout.fillWidth: true
                        height: 1
                        color: borderCol
                        opacity: 0.5
                    }
                    
                    Label {
                        text: "v1.0.0"
                        font.pixelSize: 11
                        font.weight: Font.Medium
                        color: subTextCol
                        opacity: 0.7
                        Layout.alignment: Qt.AlignHCenter
                    }
                }
            }
        }

        // ============================
        // RIGHT MAIN CONTENT
        // ============================
        ScrollView {
            Layout.fillWidth: true
            Layout.fillHeight: true
            clip: true
            contentWidth: availableWidth
            ScrollBar.horizontal.policy: ScrollBar.AlwaysOff

            Item {
                width: parent.width
                implicitHeight: mainContent.implicitHeight + 60
                
                ColumnLayout {
                    id: mainContent
                    anchors.fill: parent
                    anchors.margins: 32
                    anchors.leftMargin: 48
                    anchors.rightMargin: 48
                    spacing: 32

                    // SECTION 2: MAP TO SCREEN
                    ColumnLayout {
                        Layout.fillWidth: true
                        spacing: 12
                        
                        Label {
                            text: "Map to Screen"
                            font.weight: Font.Bold
                            font.pixelSize: 18
                            font.letterSpacing: -0.3
                            color: textCol
                            Behavior on color { ColorAnimation { duration: animDuration } }
                        }

                        Rectangle {
                            Layout.fillWidth: true
                            height: 280
                            color: cardCol
                            radius: 12
                            border.color: borderCol
                            border.width: 1
                            
                            Behavior on color { ColorAnimation { duration: animDuration } }
                            Behavior on border.color { ColorAnimation { duration: animDuration } }

                            ColumnLayout {
                                anchors.fill: parent
                                anchors.margins: 20
                                spacing: 12

                                Item {
                                    id: screenCanvas
                                    Layout.fillWidth: true
                                    Layout.fillHeight: true
                                    
                                    property var geometries: backend.screenGeometries
                                    property int selectedIndex: backend.selectedScreen

                                    property real minX: 0
                                    property real minY: 0
                                    property real totalW: 1
                                    property real totalH: 1
                                    
                                    onGeometriesChanged: {
                                        if (geometries.length === 0) return;
                                        var mx = geometries[0].x, my = geometries[0].y;
                                        var maxX = mx + geometries[0].width, maxY = my + geometries[0].height;
                                        for (var i = 1; i < geometries.length; i++) {
                                            mx = Math.min(mx, geometries[i].x);
                                            my = Math.min(my, geometries[i].y);
                                            maxX = Math.max(maxX, geometries[i].x + geometries[i].width);
                                            maxY = Math.max(maxY, geometries[i].y + geometries[i].height);
                                        }
                                        minX = mx;
                                        minY = my;
                                        totalW = maxX - mx;
                                        totalH = maxY - my;
                                    }

                                    Rectangle {
                                        anchors.fill: parent
                                        color: isDark ? "#0d0d0d" : "#f0f0f0"
                                        radius: 8
                                        
                                        Behavior on color { ColorAnimation { duration: animDuration } }
                                    }

                                    Repeater {
                                        model: screenCanvas.geometries
                                        delegate: Rectangle {
                                            property real scaleFactor: Math.min((screenCanvas.width - 40) / screenCanvas.totalW, (screenCanvas.height - 40) / screenCanvas.totalH)
                                            property bool isSelected: index === screenCanvas.selectedIndex
                                            
                                            x: 20 + (modelData.x - screenCanvas.minX) * scaleFactor + (screenCanvas.width - 40 - (screenCanvas.totalW * scaleFactor))/2
                                            y: 20 + (modelData.y - screenCanvas.minY) * scaleFactor + (screenCanvas.height - 40 - (screenCanvas.totalH * scaleFactor))/2
                                            width: modelData.width * scaleFactor
                                            height: modelData.height * scaleFactor

                                            color: isSelected ? accentCol : (mouseArea.containsMouse ? Qt.lighter(isDark ? "#2a2a2a" : "#d5d5d5", 1.1) : (isDark ? "#2a2a2a" : "#d5d5d5"))
                                            border.color: isSelected ? "white" : (mouseArea.containsMouse ? accentCol : "transparent")
                                            border.width: isSelected ? 3 : (mouseArea.containsMouse ? 2 : 0)
                                            radius: 6
                                            
                                            scale: mouseArea.containsMouse ? 1.02 : 1.0
                                            
                                            Behavior on color { ColorAnimation { duration: animDuration } }
                                            Behavior on border.color { ColorAnimation { duration: animDuration } }
                                            Behavior on border.width { NumberAnimation { duration: 150 } }
                                            Behavior on scale { NumberAnimation { duration: 150; easing.type: Easing.OutQuad } }

                                            Text {
                                                anchors.centerIn: parent
                                                text: modelData.name
                                                color: isSelected ? "white" : (isDark ? "#e8e8e8" : "#1a1a1a")
                                                font.bold: true
                                                font.pixelSize: 24
                                                style: Text.Outline
                                                styleColor: isSelected ? Qt.rgba(0, 0, 0, 0.3) : Qt.rgba(0, 0, 0, 0.1)
                                            }
                                            
                                            MouseArea {
                                                id: mouseArea
                                                anchors.fill: parent
                                                hoverEnabled: true
                                                cursorShape: Qt.PointingHandCursor
                                                onClicked: backend.selectScreen(index)
                                            }
                                        }
                                    }
                                }
                                
                                Label {
                                    text: "Select the monitor where the tablet cursor should appear"
                                    color: subTextCol
                                    font.pixelSize: 13
                                    Layout.alignment: Qt.AlignHCenter
                                    Behavior on color { ColorAnimation { duration: animDuration } }
                                }
                            }
                        }
                    }

                    // SECTION 3: ADVANCED SETTINGS
                    ColumnLayout {
                        Layout.fillWidth: true
                        spacing: 12
                        
                        Label {
                            text: "Advanced Settings"
                            font.weight: Font.Bold
                            font.pixelSize: 18
                            font.letterSpacing: -0.3
                            color: textCol
                            Behavior on color { ColorAnimation { duration: animDuration } }
                        }

                        Rectangle {
                            Layout.fillWidth: true
                            implicitHeight: settingsLayout.implicitHeight + 32
                            color: cardCol
                            radius: 12
                            border.color: borderCol
                            border.width: 1
                            
                            Behavior on color { ColorAnimation { duration: animDuration } }
                            Behavior on border.color { ColorAnimation { duration: animDuration } }

                            ColumnLayout {
                                id: settingsLayout
                                anchors.fill: parent
                                anchors.margins: 24
                                spacing: 24

                                // Sensitivity
                                RowLayout {
                                    Layout.fillWidth: true
                                    spacing: 20
                                    
                                    Label {
                                        text: "Pressure Sensitivity"
                                        color: textCol
                                        font.pixelSize: 14
                                        font.weight: Font.Medium
                                        Layout.preferredWidth: 160
                                        Behavior on color { ColorAnimation { duration: animDuration } }
                                    }
                                    
                                    Slider {
                                        Layout.fillWidth: true
                                        from: 0
                                        to: 100
                                        value: backend.pressureSensitivity
                                        onMoved: backend.setPressureSensitivity(value)

                                        ToolTip {
                                            visible: parent.hovered || parent.pressed
                                            text: "Adjusts how quickly you reach max thickness. Higher = lighter touch needed."
                                            delay: 500
                                            timeout: 3000
                                        }
                                        
                                        background: Rectangle {
                                            x: parent.leftPadding
                                            y: parent.topPadding + parent.availableHeight / 2 - height / 2
                                            implicitWidth: 200
                                            implicitHeight: 6
                                            width: parent.availableWidth
                                            height: implicitHeight
                                            radius: 3
                                            color: isDark ? "#2a2a2a" : "#e5e5e5"
                                            
                                            Behavior on color { ColorAnimation { duration: animDuration } }

                                            Rectangle {
                                                width: parent.parent.visualPosition * parent.width
                                                height: parent.height
                                                color: accentCol
                                                radius: 3
                                                
                                                Behavior on width { NumberAnimation { duration: 100 } }
                                            }
                                        }
                                        
                                        handle: Rectangle {
                                            x: parent.leftPadding + parent.visualPosition * (parent.availableWidth - width)
                                            y: parent.topPadding + parent.availableHeight / 2 - height / 2
                                            width: 22
                                            height: 22
                                            radius: 11
                                            color: "white"
                                            border.color: accentCol
                                            border.width: 2
                                            
                                            scale: parent.pressed ? 1.1 : 1.0
                                            Behavior on scale { NumberAnimation { duration: 100 } }
                                            
                                            layer.enabled: true
                                            layer.effect: DropShadow {
                                                transparentBorder: true
                                                horizontalOffset: 0
                                                verticalOffset: 1
                                                radius: 4.0
                                                samples: 9
                                                color: Qt.rgba(0, 0, 0, 0.2)
                                            }
                                        }
                                    }
                                    
                                    Label {
                                        text: Math.round(backend.pressureSensitivity) + "%"
                                        color: subTextCol
                                        font.pixelSize: 14
                                        font.weight: Font.Medium
                                        Layout.preferredWidth: 50
                                        horizontalAlignment: Text.AlignRight
                                        Behavior on color { ColorAnimation { duration: animDuration } }
                                    }
                                }

                                // Min Pressure
                                RowLayout {
                                    Layout.fillWidth: true
                                    spacing: 20
                                    
                                    Label {
                                        text: "Minimum Pressure"
                                        color: textCol
                                        font.pixelSize: 14
                                        font.weight: Font.Medium
                                        Layout.preferredWidth: 160
                                        Behavior on color { ColorAnimation { duration: animDuration } }
                                    }
                                    
                                    Slider {
                                        id: minPressureSlider
                                        Layout.fillWidth: true
                                        from: 0
                                        to: 100
                                        value: backend.minPressure
                                        onMoved: backend.setMinPressure(value)

                                        ToolTip {
                                            visible: parent.hovered || parent.pressed
                                            text: "Sets a starting threshold. Prevents 'ghost' strokes from very light touches."
                                            delay: 500
                                            timeout: 3000
                                        }
                                        
                                        background: Rectangle {
                                            x: parent.leftPadding
                                            y: parent.topPadding + parent.availableHeight / 2 - height / 2
                                            implicitWidth: 200
                                            implicitHeight: 6
                                            width: parent.availableWidth
                                            height: implicitHeight
                                            radius: 3
                                            color: isDark ? "#2a2a2a" : "#e5e5e5"
                                            
                                            Behavior on color { ColorAnimation { duration: animDuration } }

                                            Rectangle {
                                                width: parent.parent.visualPosition * parent.width
                                                height: parent.height
                                                color: accentCol
                                                radius: 3
                                                
                                                Behavior on width { NumberAnimation { duration: 100 } }
                                            }
                                        }
                                        
                                        handle: Rectangle {
                                            x: parent.leftPadding + parent.visualPosition * (parent.availableWidth - width)
                                            y: parent.topPadding + parent.availableHeight / 2 - height / 2
                                            width: 22
                                            height: 22
                                            radius: 11
                                            color: "white"
                                            border.color: accentCol
                                            border.width: 2
                                            
                                            scale: parent.pressed ? 1.1 : 1.0
                                            Behavior on scale { NumberAnimation { duration: 100 } }
                                            
                                            layer.enabled: true
                                            layer.effect: DropShadow {
                                                transparentBorder: true
                                                horizontalOffset: 0
                                                verticalOffset: 1
                                                radius: 4.0
                                                samples: 9
                                                color: Qt.rgba(0, 0, 0, 0.2)
                                            }
                                        }
                                    }
                                    
                                    Label {
                                        text: Math.round(backend.minPressure) + "%"
                                        color: subTextCol
                                        font.pixelSize: 14
                                        font.weight: Font.Medium
                                        Layout.preferredWidth: 50
                                        horizontalAlignment: Text.AlignRight
                                        Behavior on color { ColorAnimation { duration: animDuration } }
                                    }
                                }
                                
                                Rectangle {
                                    height: 1
                                    Layout.fillWidth: true
                                    color: borderCol
                                    opacity: 0.6
                                    Behavior on color { ColorAnimation { duration: animDuration } }
                                }

                                // Toggles
                                RowLayout {
                                    Layout.fillWidth: true
                                    spacing: 12
                                    Label {
                                        text: "Fix Rotation (Swap X/Y)"
                                        color: textCol
                                        font.pixelSize: 14
                                        font.weight: Font.Medium
                                        Behavior on color { ColorAnimation { duration: animDuration } }
                                    }
                                    CheckBox {
                                        checked: backend.swapAxis
                                        onToggled: backend.setSwapAxis(checked)
                                        
                                        indicator: Rectangle {
                                            implicitWidth: 22
                                            implicitHeight: 22
                                            x: parent.leftPadding
                                            y: parent.height / 2 - height / 2
                                            radius: 5
                                            border.color: parent.checked ? accentCol : borderCol
                                            border.width: 2
                                            color: parent.checked ? accentCol : "transparent"
                                            
                                            Behavior on color { ColorAnimation { duration: animDuration } }
                                            Behavior on border.color { ColorAnimation { duration: animDuration } }
                                            
                                            Text {
                                                anchors.centerIn: parent
                                                text: "✓"
                                                color: "white"
                                                font.pixelSize: 14
                                                font.bold: true
                                                opacity: parent.parent.checked ? 1 : 0
                                                
                                                Behavior on opacity { NumberAnimation { duration: 150 } }
                                            }
                                        }
                                    }
                                }

                                RowLayout {
                                    Layout.fillWidth: true
                                    spacing: 12
                                    Label {
                                        text: "Keep Proportions"
                                        color: textCol
                                        font.pixelSize: 14
                                        font.weight: Font.Medium
                                        Behavior on color { ColorAnimation { duration: animDuration } }
                                    }
                                    CheckBox {
                                        checked: backend.keepProportions
                                        onToggled: backend.setKeepProportions(checked)
                                        
                                        indicator: Rectangle {
                                            implicitWidth: 22
                                            implicitHeight: 22
                                            x: parent.leftPadding
                                            y: parent.height / 2 - height / 2
                                            radius: 5
                                            border.color: parent.checked ? accentCol : borderCol
                                            border.width: 2
                                            color: parent.checked ? accentCol : "transparent"
                                            
                                            Behavior on color { ColorAnimation { duration: animDuration } }
                                            Behavior on border.color { ColorAnimation { duration: animDuration } }
                                            
                                            Text {
                                                anchors.centerIn: parent
                                                text: "✓"
                                                color: "white"
                                                font.pixelSize: 14
                                                font.bold: true
                                                opacity: parent.parent.checked ? 1 : 0
                                                
                                                Behavior on opacity { NumberAnimation { duration: 150 } }
                                            }
                                        }
                                    }
                                }

                                Label {
                                    Layout.fillWidth: true
                                    text: backend.proportionsInfo
                                    wrapMode: Text.WordWrap
                                    font.pixelSize: 12
                                    color: subTextCol
                                    Behavior on color { ColorAnimation { duration: animDuration } }
                                }

                                Rectangle {
                                    height: 1
                                    Layout.fillWidth: true
                                    color: borderCol
                                    opacity: 0.6
                                    Behavior on color { ColorAnimation { duration: animDuration } }
                                }

                                // Footer Buttons
                                RowLayout {
                                    Layout.fillWidth: true
                                    spacing: 12
                                    
                                    Button {
                                        text: "Reset Defaults"
                                        Layout.preferredWidth: 160
                                        Layout.preferredHeight: 44
                                        
                                        contentItem: Text {
                                            text: parent.text
                                            font.pixelSize: 14
                                            font.weight: Font.Medium
                                            color: textCol
                                            horizontalAlignment: Text.AlignHCenter
                                            verticalAlignment: Text.AlignVCenter
                                            
                                            Behavior on color { ColorAnimation { duration: animDuration } }
                                        }
                                        
                                        background: Rectangle {
                                            color: parent.down ? btnDownCol : (parent.hovered ? btnHoverCol : "transparent")
                                            border.color: borderCol
                                            border.width: 1
                                            radius: 8
                                            
                                            Behavior on color { ColorAnimation { duration: animDuration } }
                                            Behavior on border.color { ColorAnimation { duration: animDuration } }
                                        }
                                        
                                        scale: down ? 0.97 : 1.0
                                        Behavior on scale { NumberAnimation { duration: 100 } }
                                        
                                        onClicked: backend.resetDefaults()
                                    }
                                }
                            }
                        }
                    }

                    // SECTION 4: THEME SETTINGS
                    ColumnLayout {
                        Layout.fillWidth: true
                        spacing: 12
                        
                        Label {
                            text: "Theme Settings"
                            font.weight: Font.Bold
                            font.pixelSize: 18
                            font.letterSpacing: -0.3
                            color: textCol
                            Behavior on color { ColorAnimation { duration: animDuration } }
                        }

                        Rectangle {
                            Layout.fillWidth: true
                            // Removed implicitHeight calculation to let Layout manage it, 
                            // or keep it if you want fixed padding. 
                            // Better approach: use Layout.preferredHeight or let it wrap content with padding.
                            implicitHeight: 80 // Fixed height for a single-row card looks cleaner
                            color: cardCol
                            radius: 12
                            border.color: borderCol
                            border.width: 1
                            
                            Behavior on color { ColorAnimation { duration: animDuration } }
                            Behavior on border.color { ColorAnimation { duration: animDuration } }

                            RowLayout {
                                anchors.fill: parent
                                anchors.leftMargin: 24
                                anchors.rightMargin: 24
                                spacing: 12

                                Label {
                                    text: "Dark Mode"
                                    color: textCol
                                    font.pixelSize: 14
                                    font.weight: Font.Medium
                                    Layout.fillWidth: true
                                    // --- FIX: VERTICAL CENTER ALIGNMENT ---
                                    Layout.alignment: Qt.AlignVCenter 
                                    Behavior on color { ColorAnimation { duration: animDuration } }
                                }
                                
                                Switch {
                                    checked: isDark
                                    onToggled: backend.setDarkMode(checked)
                                    
                                    // --- FIX: VERTICAL CENTER ALIGNMENT ---
                                    Layout.alignment: Qt.AlignVCenter
                                    
                                    indicator: Rectangle {
                                        implicitWidth: 48
                                        implicitHeight: 28
                                        x: parent.leftPadding
                                        y: parent.height / 2 - height / 2
                                        radius: 14
                                        color: parent.checked ? accentCol : (isDark ? "#3a3a3a" : "#cccccc")
                                        
                                        Behavior on color { ColorAnimation { duration: animDuration } }

                                        Rectangle {
                                            x: parent.parent.checked ? parent.width - width - 3 : 3
                                            y: (parent.height - height) / 2
                                            width: 22
                                            height: 22
                                            radius: 11
                                            color: "white"
                                            
                                            Behavior on x { NumberAnimation { duration: animDuration; easing.type: Easing.OutQuad } }
                                            
                                            layer.enabled: true
                                            layer.effect: DropShadow {
                                                transparentBorder: true
                                                horizontalOffset: 0
                                                verticalOffset: 1
                                                radius: 3.0
                                                samples: 7
                                                color: Qt.rgba(0, 0, 0, 0.25)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    
                    // SECTION 5: MANUAL USB CONNECTION
                    // Fallback for brands that auto-connect does not probe (AUTO_VENDORS)
                    ColumnLayout {
                        visible: !backend.isConnected
                        Layout.fillWidth: true
                        spacing: 12
                        
                        Label {
                            text: "Tablet not detected over USB?"
                            font.weight: Font.Bold
                            font.pixelSize: 18
                            font.letterSpacing: -0.3
                            color: textCol
                            Behavior on color { ColorAnimation { duration: animDuration } }
                        }
                        
                        Rectangle {
                            Layout.fillWidth: true
                            implicitHeight: inputLayout.implicitHeight + 24
                            color: cardCol
                            radius: 12
                            border.color: borderCol
                            border.width: 1
                            
                            Behavior on color { ColorAnimation { duration: animDuration } }
                            Behavior on border.color { ColorAnimation { duration: animDuration } }

                            RowLayout {
                                id: inputLayout
                                anchors.fill: parent
                                anchors.margins: 18
                                spacing: 12

                                ComboBox {
                                    id: deviceCombo
                                    Layout.fillWidth: true
                                    Layout.minimumWidth: 200
                                    Layout.preferredHeight: 42
                                    model: backend.usbDevices
                                    
                                    background: Rectangle {
                                        color: isDark ? "#252525" : "#f5f5f5"
                                        radius: 8
                                        border.color: parent.activeFocus ? accentCol : borderCol
                                        border.width: parent.activeFocus ? 2 : 1
                                        
                                        Behavior on color { ColorAnimation { duration: animDuration } }
                                        Behavior on border.color { ColorAnimation { duration: animDuration } }
                                        Behavior on border.width { NumberAnimation { duration: 100 } }
                                    }
                                    
                                    contentItem: Text {
                                        leftPadding: 14
                                        rightPadding: 14
                                        text: parent.displayText
                                        font.pixelSize: 14
                                        color: textCol
                                        verticalAlignment: Text.AlignVCenter
                                        elide: Text.ElideRight
                                    }
                                    
                                    delegate: ItemDelegate {
                                        width: deviceCombo.width
                                        height: 40
                                        
                                        contentItem: Text {
                                            text: modelData
                                            color: textCol
                                            font.pixelSize: 14
                                            elide: Text.ElideRight
                                            verticalAlignment: Text.AlignVCenter
                                            leftPadding: 14
                                        }
                                        
                                        background: Rectangle {
                                            anchors.fill: parent
                                            color: parent.hovered ? btnHoverCol : "transparent"
                                        }
                                    }
                                    
                                    popup: Popup {
                                        y: parent.height + 4
                                        width: parent.width
                                        implicitHeight: Math.min(contentItem.implicitHeight, 300)
                                        padding: 4

                                        contentItem: ListView {
                                            clip: true
                                            implicitHeight: contentHeight
                                            model: deviceCombo.popup.visible ? deviceCombo.delegateModel : null
                                            currentIndex: deviceCombo.highlightedIndex
                                            
                                            ScrollIndicator.vertical: ScrollIndicator { }
                                        }

                                        background: Rectangle {
                                            color: cardCol
                                            border.color: borderCol
                                            border.width: 1
                                            radius: 8
                                            
                                            layer.enabled: true
                                            layer.effect: DropShadow {
                                                transparentBorder: true
                                                horizontalOffset: 0
                                                verticalOffset: 4
                                                radius: 12.0
                                                samples: 25
                                                color: Qt.rgba(0, 0, 0, 0.12)
                                            }
                                        }
                                        
                                        enter: Transition {
                                            NumberAnimation { property: "opacity"; from: 0.0; to: 1.0; duration: 150 }
                                            NumberAnimation { property: "scale"; from: 0.95; to: 1.0; duration: 150; easing.type: Easing.OutQuad }
                                        }
                                        exit: Transition {
                                            NumberAnimation { property: "opacity"; from: 1.0; to: 0.0; duration: 100 }
                                        }
                                    }
                                }

                                Button {
                                    text: "Refresh"
                                    Layout.preferredWidth: 110
                                    Layout.preferredHeight: 42
                                    
                                    contentItem: Text {
                                        text: parent.text
                                        font.pixelSize: 14
                                        font.weight: Font.Medium
                                        color: textCol
                                        horizontalAlignment: Text.AlignHCenter
                                        verticalAlignment: Text.AlignVCenter
                                    }
                                    
                                    background: Rectangle {
                                        color: parent.down ? btnDownCol : (parent.hovered ? btnHoverCol : "transparent")
                                        border.color: borderCol
                                        border.width: 1
                                        radius: 8
                                        
                                        Behavior on color { ColorAnimation { duration: animDuration } }
                                        Behavior on border.color { ColorAnimation { duration: animDuration } }
                                    }
                                    
                                    scale: down ? 0.97 : 1.0
                                    Behavior on scale { NumberAnimation { duration: 100 } }
                                    
                                    onClicked: backend.refreshUsbDevices()
                                }

                                Button {
                                    text: "Connect"
                                    enabled: !backend.isConnected && deviceCombo.currentIndex >= 0
                                    opacity: enabled ? 1 : 0.5
                                    Layout.preferredWidth: 110
                                    Layout.preferredHeight: 42
                                    
                                    contentItem: Text {
                                        text: parent.text
                                        font.pixelSize: 14
                                        font.weight: Font.Medium
                                        color: textCol
                                        horizontalAlignment: Text.AlignHCenter
                                        verticalAlignment: Text.AlignVCenter
                                    }
                                    
                                    background: Rectangle {
                                        color: parent.down ? btnDownCol : (parent.hovered ? btnHoverCol : "transparent")
                                        border.color: borderCol
                                        border.width: 1
                                        radius: 8
                                        
                                        Behavior on color { ColorAnimation { duration: animDuration } }
                                        Behavior on border.color { ColorAnimation { duration: animDuration } }
                                    }
                                    
                                    scale: down ? 0.97 : 1.0
                                    Behavior on scale { NumberAnimation { duration: 100 } }
                                    
                                    onClicked: backend.connectDevice(deviceCombo.currentIndex)
                                }
                            }
                        }
                    }

                    Item {
                        height: 20
                        Layout.fillWidth: true
                    }
                }
            }
        }
    }
        // ============================
    // ONBOARDING COMPONENT
    // ============================
    OnboardingTutorial {
        id: onboarding
        visible: false
        onClosed: visible = false
    }
}
