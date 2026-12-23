package com.tabpad.core

import org.junit.Assert.assertEquals
import org.junit.Test

class MidiEncoderTest {
    @Test
    fun noteOnAndOffChannel10Note36() {
        val buf = ByteArray(3)
        val n1 = MidiEncoder.encodeNoteOn(channel1to16 = 10, note = 36, velocity = 100, out = buf)
        assertEquals(3, n1)
        assertEquals(0x99.toByte(), buf[0])
        assertEquals(36.toByte(), buf[1])
        assertEquals(100.toByte(), buf[2])

        val n2 = MidiEncoder.encodeNoteOff(channel1to16 = 10, note = 36, velocity = 0, out = buf)
        assertEquals(3, n2)
        assertEquals(0x89.toByte(), buf[0])
        assertEquals(36.toByte(), buf[1])
        assertEquals(0.toByte(), buf[2])
    }

    @Test
    fun clampsOutOfRangeValues() {
        val buf = ByteArray(3)
        MidiEncoder.encodeCc(channel1to16 = 99, cc = -5, value = 200, out = buf)
        assertEquals(0xBF.toByte(), buf[0])
        assertEquals(0.toByte(), buf[1])
        assertEquals(127.toByte(), buf[2])
    }

    @Test
    fun pitchBend14BitCenterAndExtremes() {
        val buf = ByteArray(3)
        MidiEncoder.encodePitchBend(1, 8192, buf)
        assertEquals(0xE0.toByte(), buf[0])
        assertEquals(0x00.toByte(), buf[1])
        assertEquals(0x40.toByte(), buf[2])

        MidiEncoder.encodePitchBend(1, 16383, buf)
        assertEquals(0x7F.toByte(), buf[1])
        assertEquals(0x7F.toByte(), buf[2])

        MidiEncoder.encodePitchBend(1, 0, buf)
        assertEquals(0x00.toByte(), buf[1])
        assertEquals(0x00.toByte(), buf[2])
    }

    @Test
    fun panicEncodesAllSoundOffAndAllNotesOffOnAll16Channels() {
        val buf = ByteArray(MidiEncoder.PANIC_BYTE_COUNT)
        val written = MidiEncoder.encodePanicSequence(buf)
        assertEquals(96, written)
        for (chIdx in 0 until 16) {
            val base = chIdx * 6
            assertEquals((0xB0 or chIdx).toByte(), buf[base])
            assertEquals(120.toByte(), buf[base + 1])
            assertEquals(0.toByte(), buf[base + 2])
            assertEquals((0xB0 or chIdx).toByte(), buf[base + 3])
            assertEquals(123.toByte(), buf[base + 4])
            assertEquals(0.toByte(), buf[base + 5])
        }
    }
}
