package com.tabpad.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RepeatSchedulerTest {
    @Test
    fun emitsDriftFreeTriggersAndGatesWithFakeClockAt120Bpm16th() {
        val scheduler = RepeatScheduler()
        // At 120.0 BPM, 1 beat = 500ms, 1/16 step = 125ms = 125_000_000 ns
        val stepNs = RepeatMath.stepIntervalNs(1200, RepeatRate.SIXTEENTH, triplet = false)
        assertEquals(125_000_000L, stepNs)

        var now = 0L
        scheduler.setSlot(0, active = true, channel = 10, note = 36, velocity = 110, nowNs = now)

        val e0 = scheduler.advance(now, 1200, RepeatRate.SIXTEENTH, triplet = false)
        assertEquals(1, e0.size)
        assertTrue(e0[0].isNoteOn)
        assertEquals(36, e0[0].note)

        // Halfway -> gate closes at 62.5 ms
        now = 63_000_000L
        val eGateOff = scheduler.advance(now, 1200, RepeatRate.SIXTEENTH, triplet = false)
        assertEquals(1, eGateOff.size)
        assertFalse(eGateOff[0].isNoteOn)

        // At 125.0 ms -> exact second trigger
        now = 125_000_000L
        val e1 = scheduler.advance(now, 1200, RepeatRate.SIXTEENTH, triplet = false)
        assertEquals(1, e1.size)
        assertTrue(e1[0].isNoteOn)

        // Release slot cleanly
        scheduler.setSlot(0, active = false, channel = 10, note = 36, velocity = 110, nowNs = now)
        val released = scheduler.advance(now + 65_000_000L, 1200, RepeatRate.SIXTEENTH, triplet = false)
        assertEquals(1, released.size)
        assertFalse(released[0].isNoteOn)
    }

    @Test
    fun calculatesExactTripletIntervalsAndTickDividers() {
        // At 120.0 BPM, 1 beat = 500ms, 1/8T = 500/3 ms = 166_666_666 ns
        val eighthTriplet = RepeatMath.stepIntervalNs(1200, RepeatRate.EIGHTH, triplet = true)
        assertTrue(eighthTriplet in 166_666_660L..166_666_670L)

        // Every repeat rate is an exact integer number of 24 PPQN ticks!
        assertEquals(24, RepeatMath.ticksPerStep(RepeatRate.QUARTER, false))
        assertEquals(16, RepeatMath.ticksPerStep(RepeatRate.QUARTER, true))
        assertEquals(6, RepeatMath.ticksPerStep(RepeatRate.SIXTEENTH, false))
        assertEquals(4, RepeatMath.ticksPerStep(RepeatRate.SIXTEENTH, true))
        assertEquals(2, RepeatMath.ticksPerStep(RepeatRate.THIRTY_SECOND, true))
    }

    @Test
    fun tapTempoComputesAccurateBpm() {
        // 4 taps 500ms apart = 120.0 BPM
        val bpm = RepeatMath.computeTapTempoTenths(longArrayOf(1000L, 1500L, 2000L, 2500L), 4)
        assertEquals(1200, bpm)
    }
}
