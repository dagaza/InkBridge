#ifndef PRESSURETRANSLATOR_H
#define PRESSURETRANSLATOR_H

#include <QPointF>
#include <QString>
#include <QVector>
#include <array>
#include <mutex>
#include "accessory.h"

/**
 * Maps pen pressure to output pressure, both 0 to 1, with a smooth curve
 * through four points.
 *
 * The first point is where the pen starts to register: anything lighter gives
 * no pressure at all. From the last point on, the output stays at its height.
 * Points never overlap or go down, so pressing harder never draws thinner.
 */
class PressureCurve
{
public:
    static constexpr int POINT_COUNT = 4;

    PressureCurve(); // Linear: output equals input
    static PressureCurve soft(); // Light touch goes a long way
    static PressureCurve firm(); // For heavy hands

    // Closest match for the two sliders (0 to 100) that older versions had.
    static PressureCurve fromSliders(int sensitivity, int minPressure);

    double evaluate(double input) const;
    const QVector<QPointF> &points() const { return m_points; }
    // Moves a point as far towards the target as its neighbors allow.
    void movePoint(int index, QPointF target);

    // For the settings file. An invalid string gives the linear curve.
    QString toString() const;
    static PressureCurve fromString(const QString &text);

    bool operator==(const PressureCurve &other) const { return m_points == other.m_points; }

private:
    explicit PressureCurve(const QVector<QPointF> &points);
    void updateSlopes();

    QVector<QPointF> m_points;
    std::array<double, POINT_COUNT> m_slopes{};
};

// Set by the UI thread, used by the input threads.
class PressureTranslator
{
public:
    void setCurve(const PressureCurve &curve);
    int getResultingPressure(AccessoryEventData * accessoryEventData);

private:
    std::mutex m_mutex;
    PressureCurve m_curve;
};

#endif // PRESSURETRANSLATOR_H
