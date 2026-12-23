package com.tabpad.core

/**
 * Allocation-free running min/avg/max accumulator for touch and engine timing.
 */
class LatencyAccumulator {
    var minValue: Long = Long.MAX_VALUE
        private set
    var maxValue: Long = 0L
        private set
    var sumValue: Long = 0L
        private set
    var sampleCount: Long = 0L
        private set

    fun record(value: Long) {
        if (value < 0L) return
        if (value < minValue) minValue = value
        if (value > maxValue) maxValue = value
        sumValue += value
        sampleCount++
    }

    fun average(): Long = if (sampleCount == 0L) 0L else sumValue / sampleCount

    fun snapshot(): LatencyStatsSnapshot {
        if (sampleCount == 0L) return LatencyStatsSnapshot()
        return LatencyStatsSnapshot(
            minValue = minValue,
            avgValue = sumValue / sampleCount,
            maxValue = maxValue,
            sampleCount = sampleCount
        )
    }

    fun reset() {
        minValue = Long.MAX_VALUE
        maxValue = 0L
        sumValue = 0L
        sampleCount = 0L
    }
}
