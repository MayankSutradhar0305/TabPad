package com.tabpad.core

import org.junit.Assert.assertEquals
import org.junit.Test

class LatencyStatsTest {
    @Test
    fun tracksMinAvgMaxWithoutDriftAndResets() {
        val stats = LatencyAccumulator()
        stats.record(100L)
        stats.record(200L)
        stats.record(300L)
        stats.record(-10L) // ignored

        val snap = stats.snapshot()
        assertEquals(100L, snap.minValue)
        assertEquals(200L, snap.avgValue)
        assertEquals(300L, snap.maxValue)
        assertEquals(3L, snap.sampleCount)

        stats.reset()
        val empty = stats.snapshot()
        assertEquals(0L, empty.minValue)
        assertEquals(0L, empty.avgValue)
        assertEquals(0L, empty.maxValue)
        assertEquals(0L, empty.sampleCount)
    }
}
