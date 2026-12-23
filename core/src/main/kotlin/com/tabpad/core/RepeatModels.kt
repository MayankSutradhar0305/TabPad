package com.tabpad.core

enum class RepeatRate(
    val code: Int,
    val label: String,
    val tripletLabel: String,
    val stepsPerBeatStandard: Int,
    val ticks24PpqnStandard: Int,
    val ticks24PpqnTriplet: Int
) {
    QUARTER(0, "1/4", "1/4T", 1, 24, 16),
    EIGHTH(1, "1/8", "1/8T", 2, 12, 8),
    SIXTEENTH(2, "1/16", "1/16T", 4, 6, 4),
    THIRTY_SECOND(3, "1/32", "1/32T", 8, 3, 2);

    companion object {
        fun fromCode(code: Int): RepeatRate = entries.firstOrNull { it.code == code } ?: SIXTEENTH
    }
}

enum class TempoSource(val code: Int, val label: String) {
    MANUAL(0, "MANUAL"),
    TAP(1, "TAP"),
    REAPER_CLOCK(2, "REAPER CLOCK");

    companion object {
        fun fromCode(code: Int): TempoSource = entries.firstOrNull { it.code == code } ?: MANUAL
    }
}

object RepeatMath {
    const val MIN_BPM_TENTHS = 200
    const val MAX_BPM_TENTHS = 3000

    /**
     * Exact step interval in nanoseconds for standard and triplet divisions.
     * Uses tenths of BPM (e.g. 1200 = 120.0 BPM) to match hardware precision without floats.
     */
    fun stepIntervalNs(bpmTenths: Int, rate: RepeatRate, triplet: Boolean): Long {
        val clampedTenths = bpmTenths.coerceIn(MIN_BPM_TENTHS, MAX_BPM_TENTHS).toLong()
        val beatNs = 600_000_000_000L / clampedTenths
        return if (!triplet) {
            beatNs / rate.stepsPerBeatStandard.toLong()
        } else {
            (beatNs * 2L) / (3L * rate.stepsPerBeatStandard.toLong())
        }
    }

    fun ticksPerStep(rate: RepeatRate, triplet: Boolean): Int {
        return if (triplet) rate.ticks24PpqnTriplet else rate.ticks24PpqnStandard
    }

    fun gateDurationNs(stepNs: Long): Long {
        return (stepNs / 2L).coerceIn(3_000_000L, stepNs - 1_000_000L)
    }

    fun computeTapTempoTenths(tapTimesMs: LongArray, count: Int): Int? {
        if (count < 2) return null
        val spanMs = tapTimesMs[count - 1] - tapTimesMs[0]
        if (spanMs <= 0L) return null
        val intervals = count - 1
        val avgBeatMs = spanMs.toDouble() / intervals.toDouble()
        val bpm = 60_000.0 / avgBeatMs
        return (bpm * 10.0 + 0.5).toInt().coerceIn(MIN_BPM_TENTHS, MAX_BPM_TENTHS)
    }
}
