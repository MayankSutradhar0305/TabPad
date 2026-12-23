package com.tabpad.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClockTrackerTest {
    @Test
    fun calculatesExactBpmAcross48TicksAt120Bpm() {
        val tracker = ClockTracker()
        val tickIntervalNs = 1_000_000_000L / 48L // 120 BPM * 24 PPQN / 60 = 48 Hz
        tracker.onRealtimeByte(MidiEncoder.REALTIME_START, 0L)
        assertTrue(tracker.isPlaying)

        var ts = 1_000_000L
        for (i in 0..48) {
            tracker.onRealtimeByte(MidiEncoder.REALTIME_CLOCK, ts)
            ts += tickIntervalNs
        }
        assertEquals(1200, tracker.bpmTenths)

        tracker.onRealtimeByte(MidiEncoder.REALTIME_STOP, ts)
        assertFalse(tracker.isPlaying)
    }

    @Test
    fun adaptsCleanlyAfterTempoStepWithin48TickWindow() {
        val tracker = ClockTracker()
        var ts = 0L
        val ns100 = (60_000_000_000.0 / (100.0 * 24.0)).toLong()
        repeat(50) {
            tracker.onClockTick(ts)
            ts += ns100
        }
        assertEquals(1000, tracker.bpmTenths)

        val ns150 = (60_000_000_000.0 / (150.0 * 24.0)).toLong()
        repeat(49) {
            tracker.onClockTick(ts)
            ts += ns150
        }
        assertEquals(1500, tracker.bpmTenths)
    }
}
