package com.tabpad.core

/**
 * Allocation-free MIDI 1.0 channel message and Panic sequence encoder.
 * All channel arguments are 1-based (1..16).
 */
object MidiEncoder {
    const val STATUS_NOTE_OFF: Int = 0x80
    const val STATUS_NOTE_ON: Int = 0x90
    const val STATUS_POLY_AFTERTOUCH: Int = 0xA0
    const val STATUS_CONTROL_CHANGE: Int = 0xB0
    const val STATUS_CHANNEL_PRESSURE: Int = 0xD0
    const val STATUS_PITCH_BEND: Int = 0xE0

    const val CC_MOD_WHEEL: Int = 1
    const val CC_VOLUME: Int = 7
    const val CC_FILTER_CUTOFF: Int = 74
    const val CC_RESONANCE: Int = 71
    const val CC_ALL_SOUND_OFF: Int = 120
    const val CC_ALL_NOTES_OFF: Int = 123

    const val REALTIME_CLOCK: Int = 0xF8
    const val REALTIME_START: Int = 0xFA
    const val REALTIME_CONTINUE: Int = 0xFB
    const val REALTIME_STOP: Int = 0xFC

    const val PANIC_BYTE_COUNT: Int = 16 * 6

    fun clampChannelIndex(channel1to16: Int): Int {
        return when {
            channel1to16 < 1 -> 0
            channel1to16 > 16 -> 15
            else -> channel1to16 - 1
        }
    }

    fun clamp7Bit(value: Int): Int {
        return when {
            value < 0 -> 0
            value > 127 -> 127
            else -> value
        }
    }

    fun clamp14Bit(value: Int): Int {
        return when {
            value < 0 -> 0
            value > 16383 -> 16383
            else -> value
        }
    }

    fun encodeNoteOn(channel1to16: Int, note: Int, velocity: Int, out: ByteArray, offset: Int = 0): Int {
        out[offset] = (STATUS_NOTE_ON or clampChannelIndex(channel1to16)).toByte()
        out[offset + 1] = clamp7Bit(note).toByte()
        out[offset + 2] = clamp7Bit(velocity).toByte()
        return 3
    }

    fun encodeNoteOff(channel1to16: Int, note: Int, velocity: Int = 0, out: ByteArray, offset: Int = 0): Int {
        out[offset] = (STATUS_NOTE_OFF or clampChannelIndex(channel1to16)).toByte()
        out[offset + 1] = clamp7Bit(note).toByte()
        out[offset + 2] = clamp7Bit(velocity).toByte()
        return 3
    }

    fun encodeCc(channel1to16: Int, cc: Int, value: Int, out: ByteArray, offset: Int = 0): Int {
        out[offset] = (STATUS_CONTROL_CHANGE or clampChannelIndex(channel1to16)).toByte()
        out[offset + 1] = clamp7Bit(cc).toByte()
        out[offset + 2] = clamp7Bit(value).toByte()
        return 3
    }

    fun encodePitchBend(channel1to16: Int, value14Bit: Int, out: ByteArray, offset: Int = 0): Int {
        val v = clamp14Bit(value14Bit)
        out[offset] = (STATUS_PITCH_BEND or clampChannelIndex(channel1to16)).toByte()
        out[offset + 1] = (v and 0x7F).toByte()
        out[offset + 2] = ((v ushr 7) and 0x7F).toByte()
        return 3
    }

    fun encodePolyAftertouch(channel1to16: Int, note: Int, pressure: Int, out: ByteArray, offset: Int = 0): Int {
        out[offset] = (STATUS_POLY_AFTERTOUCH or clampChannelIndex(channel1to16)).toByte()
        out[offset + 1] = clamp7Bit(note).toByte()
        out[offset + 2] = clamp7Bit(pressure).toByte()
        return 3
    }

    fun encodeChannelPressure(channel1to16: Int, pressure: Int, out: ByteArray, offset: Int = 0): Int {
        out[offset] = (STATUS_CHANNEL_PRESSURE or clampChannelIndex(channel1to16)).toByte()
        out[offset + 1] = clamp7Bit(pressure).toByte()
        return 2
    }

    /**
     * Writes CC 120 (All Sound Off) and CC 123 (All Notes Off) for channels 1..16 into [out].
     */
    fun encodePanicSequence(out: ByteArray, offset: Int = 0): Int {
        var pos = offset
        for (ch in 1..16) {
            pos += encodeCc(ch, CC_ALL_SOUND_OFF, 0, out, pos)
            pos += encodeCc(ch, CC_ALL_NOTES_OFF, 0, out, pos)
        }
        return pos - offset
    }
}
