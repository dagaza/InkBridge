#include "pressuretranslator.h"
#include "constants.h"

#include <QStringList>
#include <algorithm>
#include <cmath>

// Keeps points apart, so that the curve stays a function of the input.
static constexpr double MIN_GAP = 0.02;

PressureCurve::PressureCurve()
    : PressureCurve({{0, 0}, {1.0 / 3, 1.0 / 3}, {2.0 / 3, 2.0 / 3}, {1, 1}}) {}

PressureCurve::PressureCurve(const QVector<QPointF> &points) : m_points(points) { updateSlopes(); }

PressureCurve PressureCurve::soft() { return PressureCurve({{0, 0}, {0.25, 0.45}, {0.6, 0.8}, {1, 1}}); }
PressureCurve PressureCurve::firm() { return PressureCurve({{0, 0}, {0.4, 0.2}, {0.75, 0.55}, {1, 1}}); }

// The sliders gave output = t ^ (50 / sensitivity), where t is the pressure above
// the minimum. The inner points are the ones that turned out to fit best.
PressureCurve PressureCurve::fromSliders(int sensitivity, int minPressure)
{
    const double exponent = std::clamp(sensitivity / 50.0, 0.2, 2.0);
    const double start = std::clamp(minPressure / 100.0, 0.0, 0.6);
    if (exponent == 1 && start == 0) return PressureCurve();
    const auto point = [&](double y) { return QPointF(start + (1 - start) * std::pow(y, exponent), y); };
    return PressureCurve({{start, 0}, point(0.16), point(0.44), {1, 1}});
}

// Monotone cubic interpolation (Fritsch-Carlson): smooth, and unlike an
// ordinary spline it never overshoots between two points.
void PressureCurve::updateSlopes()
{
    std::array<double, POINT_COUNT - 1> secant;
    for (int i = 0; i < POINT_COUNT - 1; ++i) {
        const QPointF d = m_points[i + 1] - m_points[i];
        secant[i] = d.y() / d.x();
    }
    m_slopes.front() = secant.front();
    m_slopes.back()  = secant.back();
    for (int i = 1; i < POINT_COUNT - 1; ++i) m_slopes[i] = (secant[i - 1] + secant[i]) / 2;

    for (int i = 0; i < POINT_COUNT - 1; ++i) {
        if (secant[i] <= 0) {
            m_slopes[i] = m_slopes[i + 1] = 0;
            continue;
        }
        const double length = std::hypot(m_slopes[i] / secant[i], m_slopes[i + 1] / secant[i]);
        if (length > 3) {
            m_slopes[i]     *= 3 / length;
            m_slopes[i + 1] *= 3 / length;
        }
    }
}

double PressureCurve::evaluate(double input) const
{
    if (input < m_points.first().x()) return 0;
    if (input >= m_points.last().x()) return m_points.last().y();

    int i = 0;
    while (input >= m_points[i + 1].x()) ++i;
    const QPointF a = m_points[i], b = m_points[i + 1];
    const double h = b.x() - a.x();
    const double t = (input - a.x()) / h, t2 = t * t, t3 = t2 * t;
    const double y = (2 * t3 - 3 * t2 + 1) * a.y() + (t3 - 2 * t2 + t) * h * m_slopes[i]
                   + (3 * t2 - 2 * t3) * b.y()     + (t3 - t2) * h * m_slopes[i + 1];
    return std::clamp(y, 0.0, 1.0);
}

void PressureCurve::movePoint(int index, QPointF target)
{
    if (index < 0 || index >= POINT_COUNT) return;
    const bool first = index == 0, last = index == POINT_COUNT - 1;
    const double minX = first ? 0 : m_points[index - 1].x() + MIN_GAP;
    const double maxX = last  ? 1 : m_points[index + 1].x() - MIN_GAP;
    const double minY = first ? 0 : m_points[index - 1].y();
    const double maxY = last  ? 1 : m_points[index + 1].y();
    // min/max instead of clamp: rounding may leave no room between neighbors
    m_points[index] = QPointF(std::max(minX, std::min(target.x(), maxX)),
                              std::max(minY, std::min(target.y(), maxY)));
    updateSlopes();
}

QString PressureCurve::toString() const
{
    QStringList parts;
    for (const QPointF &p : m_points)
        parts << QString::number(p.x(), 'g', 17) + ' ' + QString::number(p.y(), 'g', 17);
    return parts.join("; ");
}

PressureCurve PressureCurve::fromString(const QString &text)
{
    const QStringList parts = text.split(';');
    if (parts.size() != POINT_COUNT) return PressureCurve();

    QVector<QPointF> points;
    for (const QString &part : parts) {
        const QStringList xy = part.trimmed().split(' ');
        bool okX = false, okY = false;
        const QPointF p(xy.value(0).toDouble(&okX), xy.value(1).toDouble(&okY));
        const QPointF previous = points.isEmpty() ? QPointF(-1, 0) : points.last();
        const bool valid = okX && okY && p.x() >= 0 && p.x() <= 1 && p.y() <= 1
                        && p.x() - previous.x() > MIN_GAP / 2 && p.y() >= previous.y();
        if (!valid) return PressureCurve();
        points << p;
    }
    return PressureCurve(points);
}

void PressureTranslator::setCurve(const PressureCurve &curve)
{
    std::lock_guard<std::mutex> lock(m_mutex);
    m_curve = curve;
}

int PressureTranslator::getResultingPressure(AccessoryEventData * accessoryEventData)
{
    std::lock_guard<std::mutex> lock(m_mutex);
    return static_cast<int>(m_curve.evaluate(accessoryEventData->pressure) * ABS_MAX_VAL);
}
