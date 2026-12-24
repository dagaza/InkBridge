import QtQuick 2.12
import QtQuick.Layouts 1.12

// Shows the pressure curve and lets the user drag its points. The curve itself
// is computed by the backend (PressureCurve), so what is drawn here is exactly
// what is applied to the pen.
Item {
    id: root

    property var theme // The window, for its colors
    readonly property var points: backend.pressurePoints
    readonly property real handleRadius: 8

    implicitWidth: 260
    implicitHeight: 260

    Rectangle {
        id: graph
        anchors.fill: parent
        anchors.margins: root.handleRadius // Room for handles on the edge
        color: root.theme.isDark ? "#0d0d0d" : "#f0f0f0"
        radius: 4

        function toX(value) { return value * width }
        function toY(value) { return (1 - value) * height }

        Canvas {
            id: canvas
            anchors.fill: parent

            property var samples: backend.pressureCurveSamples
            property color lineColor: root.theme.accentCol
            property color gridColor: root.theme.borderCol
            onSamplesChanged: requestPaint()
            onGridColorChanged: requestPaint()

            onPaint: {
                var ctx = getContext("2d");
                ctx.reset();

                ctx.strokeStyle = gridColor;
                ctx.lineWidth = 1;
                ctx.beginPath();
                for (var g = 1; g < 4; g++) {
                    ctx.moveTo(graph.toX(g / 4), 0); ctx.lineTo(graph.toX(g / 4), height);
                    ctx.moveTo(0, graph.toY(g / 4)); ctx.lineTo(width, graph.toY(g / 4));
                }
                ctx.stroke();

                ctx.strokeStyle = lineColor;
                ctx.lineWidth = 2.5;
                ctx.lineJoin = "round";
                ctx.beginPath();
                for (var i = 0; i < samples.length; i++) {
                    var x = graph.toX(i / (samples.length - 1)), y = graph.toY(samples[i]);
                    if (i === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y);
                }
                ctx.stroke();
            }
        }

        // Where the pen is on the curve right now
        Rectangle {
            id: live
            property real input: 0
            visible: input > 0
            x: graph.toX(input) - width / 2
            y: graph.toY(backend.applyPressureCurve(input)) - height / 2
            width: 12
            height: 12
            radius: 6
            color: root.theme.successCol

            Timer {
                interval: 33
                repeat: true
                running: backend.isConnected && root.visible
                onTriggered: live.input = backend.currentPressure()
                onRunningChanged: if (!running) live.input = 0
            }
        }

        Repeater {
            model: root.points.length
            delegate: Rectangle {
                x: graph.toX(root.points[index].x) - width / 2
                y: graph.toY(root.points[index].y) - height / 2
                width: root.handleRadius * 2
                height: width
                radius: root.handleRadius
                color: dragArea.dragged === index ? root.theme.accentCol : "white"
                border.color: root.theme.accentCol
                border.width: 2
            }
        }
    }

    MouseArea {
        id: dragArea
        anchors.fill: parent
        preventStealing: true // Dragging down must not scroll the page
        hoverEnabled: true
        cursorShape: nearest(mouseX, mouseY) >= 0 ? Qt.PointingHandCursor : Qt.ArrowCursor

        property int dragged: -1

        function nearest(mx, my) {
            var best = -1, bestDistance = 20;
            for (var i = 0; i < root.points.length; i++) {
                var dx = graph.x + graph.toX(root.points[i].x) - mx;
                var dy = graph.y + graph.toY(root.points[i].y) - my;
                var distance = Math.sqrt(dx * dx + dy * dy);
                if (distance < bestDistance) { best = i; bestDistance = distance; }
            }
            return best;
        }

        onPressed: dragged = nearest(mouse.x, mouse.y)
        onReleased: dragged = -1
        onCanceled: dragged = -1
        onPositionChanged: {
            if (dragged >= 0)
                backend.movePressurePoint(dragged, (mouse.x - graph.x) / graph.width,
                                          1 - (mouse.y - graph.y) / graph.height);
        }
    }
}
