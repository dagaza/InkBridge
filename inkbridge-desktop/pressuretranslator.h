#ifndef PRESSURETRANSLATOR_H
#define PRESSURETRANSLATOR_H

#include <atomic>

#include "accessory.h"
class PressureTranslator
{
public:
    PressureTranslator();
    // Written by the UI thread, read by the input threads.
    std::atomic<int> sensitivity{50};
    std::atomic<int> minPressure{0};
    int getResultingPressure(AccessoryEventData * accessoryEventData);
private:
    float getPressureSensitivityPercentage();
};

#endif // PRESSURETRANSLATOR_H
