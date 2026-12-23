package com.tabpad.core

/**
 * Pure MIDI Clock (24 PPQN) BPM estimator averaging the last 48 tick intervals without allocations.
 */
class ClockTracker {
    companion object {
        const val WINDOW_TICKS: Int = 48
        private const val BUFFER_LEN: Int = WINDOW_TICKS + 1
        private const val PPQN: Double = 24.0
        private const val MAX_TICK_GAP_NS: Long = 500_000_000L // > 500ms means clock paused/stopped
        private const val MIN_BPM_TENTHS: Int = 200 // 20.0 BPM
        private const val MAX_BPM_TENTHS: Int = 4000 // 400.0 BPM
    }

    private val timestampsNs = LongArray(BUFFER_LEN)
    private var head = 0
    private var count = 0

    var bpmTenths: Int = 0
        private set

    var isPlaying: Boolean = false
        private set

    fun reset() {
        head = 0
        count = 0
        bpmTenths = 0
        isPlaying = false
    }

    fun onRealtimeByte(statusByte: Int, timestampNs: Long) {
        when (statusByte and 0xFF) {
            MidiEncoder.REALTIME_START -> {
                isPlaying = true
                count = 0
                head = 0
            }
            MidiEncoder.REALTIME_CONTINUE -> {
                isPlaying = true
            }
            MidiEncoder.REALTIME_STOP -> {
                isPlaying = false
                count = 0
                head = 0
            }
            MidiEncoder.REALTIME_CLOCK -> {
                onClockTick(timestampNs)
            }
        }
    }

    fun onClockTick(timestampNs: Long) {
        if (count > 0) {
            val prevIdx = (head - 1 + BUFFER_LEN) % BUFFER_LEN
            val dt = timestampNs - timestampsNs[prevIdx]
            if (dt <= 0L || dt > MAX_TICK_GAP_NS) {
                count = 0
                head = 0
            }
        }

        timestampsNs[head] = timestampNs
        head = (head + 1) % BUFFER_LEN
        if (count < BUFFER_LEN) {
            count++
        }

        if (count >= 2) {
            val oldestIdx = if (count < BUFFER_LEN) 0 else head
            val newestIdx = (head - 1 + BUFFER_LEN) % BUFFER_LEN
            val intervals = count - 1
            val spanNs = timestampsNs[newestIdx] - timestampsNs[oldestIdx]
            if (spanNs > 0L) {
                val bpm = (60_000_000_000.0 * intervals) / (PPQN * spanNs.toDouble())
                val tenths = (bpm * 10.0 + 0.5).toInt()
                if (tenths in MIN_BPM_TENTHS..MAX_BPM_TENTHS) {
                    bpmTenths = tenths
                }
            }
        }
    }
}
