#include <QtTest>
#include <QRandomGenerator>
#include "pressuretranslator.h"

class TestPressureCurve : public QObject
{
    Q_OBJECT

private slots:
    void defaultChangesNothing() {
        const PressureCurve curve;
        for (int i = 0; i <= 100; ++i) QVERIFY(qAbs(curve.evaluate(i / 100.0) - i / 100.0) < 1e-9);
    }

    void presetsBendTheRightWay() {
        for (double x : {0.1, 0.3, 0.5, 0.7, 0.9}) {
            QVERIFY(PressureCurve::soft().evaluate(x) > x);
            QVERIFY(PressureCurve::firm().evaluate(x) < x);
        }
        QCOMPARE(PressureCurve::soft().evaluate(1), 1.0);
        QCOMPARE(PressureCurve::firm().evaluate(1), 1.0);
    }

    void firstAndLastPointLimitTheRange() {
        PressureCurve curve;
        curve.movePoint(0, {0.1, 0.2});
        curve.movePoint(3, {0.8, 0.9});
        QCOMPARE(curve.evaluate(0.09), 0.0); // Too light to register
        QCOMPARE(curve.evaluate(0.1), 0.2);  // Minimum thickness
        QCOMPARE(curve.evaluate(0.8), 0.9);
        QCOMPARE(curve.evaluate(1.0), 0.9);
    }

    // Whatever the user drags where, pressing harder must never draw thinner,
    // the curve must pass through its points and survive being saved.
    void staysValidForAnyDragging() {
        QRandomGenerator random(1234);
        PressureCurve curve;
        for (int step = 0; step < 3000; ++step) {
            curve.movePoint(random.bounded(4), {random.bounded(1.6) - 0.3, random.bounded(1.6) - 0.3});
            double previous = 0;
            for (int i = 0; i <= 200; ++i) {
                const double y = curve.evaluate(i / 200.0);
                QVERIFY(y >= previous - 1e-9 && y <= 1);
                previous = y;
            }
            for (const QPointF &p : curve.points()) QVERIFY(qAbs(curve.evaluate(p.x()) - p.y()) < 1e-9);
            QVERIFY(PressureCurve::fromString(curve.toString()) == curve);
        }
    }

    // Settings from older versions must keep feeling the same.
    void convertsOldSliders() {
        QVERIFY(PressureCurve::fromSliders(50, 0) == PressureCurve());
        for (int sensitivity = 20; sensitivity <= 100; sensitivity += 10) {
            for (int minimum : {0, 10, 30}) {
                const PressureCurve curve = PressureCurve::fromSliders(sensitivity, minimum);
                double worst = 0;
                for (int i = minimum + 1; i <= 100; ++i) {
                    const double t = (i - minimum) / (100.0 - minimum);
                    worst = qMax(worst, qAbs(curve.evaluate(i / 100.0) - std::pow(t, 50.0 / sensitivity)));
                }
                QVERIFY2(worst < 0.04, qPrintable(QString("%1 %2: %3").arg(sensitivity).arg(minimum).arg(worst)));
            }
        }
        for (int sensitivity : {0, 100})
            for (int minimum : {0, 100}) { // Extremes must still give a usable curve
                const PressureCurve curve = PressureCurve::fromSliders(sensitivity, minimum);
                QVERIFY(PressureCurve::fromString(curve.toString()) == curve);
            }
    }

    void rejectsBrokenSettings() {
        for (const char *text : {"", "nonsense", "0 0; 1 1", "0 0; 0.5 0.9; 0.4 0.95; 1 1", "0 0; 0.3 0.5; 0.6 0.4; 1 1",
                                 "0 0; 0.3 nan; 0.6 0.7; 1 1", "0 0; 0.3 0.3; 0.6 0.6; 7 1"})
            QVERIFY2(PressureCurve::fromString(text) == PressureCurve(), text);
    }
};

QTEST_APPLESS_MAIN(TestPressureCurve)
#include "test_pressurecurve.moc"
