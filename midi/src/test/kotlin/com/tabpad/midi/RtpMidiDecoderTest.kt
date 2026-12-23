package com.tabpad.midi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RtpMidiDecoderTest {
    @Test
    fun extractsNoteOnAndClockFromRtpMidiPayloads() {
        // RFC 6295 packet carrying 3-byte Note On 36 Ch 10 (len=3, Z=0)
        val pktNote = byteArrayOf(
            0x80.toByte(), 0x61.toByte(), 0x00, 0x01,
            0x00, 0x00, 0x00, 0x10,
            0x12, 0x34, 0x56, 0x78,
            0x03, // Z=0, B=0, len=3
            0x99.toByte(), 36, 100
        )
        assertTrue(RtpMidiCodec.isRtpMidiPacket(pktNote, pktNote.size))
        val out = ByteArray(16)
        val n = RtpMidiCodec.extractMidiBytes(pktNote, pktNote.size, out)
        assertEquals(3, n)
        assertEquals(0x99.toByte(), out[0])
        assertEquals(36.toByte(), out[1])
        assertEquals(100.toByte(), out[2])

        // Clock 0xF8 packet
        val pktClock = byteArrayOf(
            0x80.toByte(), 0x61.toByte(), 0x00, 0x02,
            0, 0, 0, 0x20, 1, 2, 3, 4,
            0x22, // Z=1, len=2 (1 byte dt=0 + 0xF8)
            0x00, 0xF8.toByte()
        )
        val nc = RtpMidiCodec.extractMidiBytes(pktClock, pktClock.size, out)
        assertEquals(1, nc)
        assertEquals(0xF8.toByte(), out[0])
    }

    @Test
    fun extractsMultiMessageLongHeaderWithInterMessageDeltas() {
        // Construct RFC 6295 Z=0, B=1 packet containing 16 CC messages with 0x00 delta bytes between msg #2..#16
        // 16 * 3 + 15 * 1 = 63 bytes command section
        val cmdLen = 63
        val pkt = ByteArray(14 + cmdLen)
        pkt[0] = 0x80.toByte()
        pkt[1] = 0x61.toByte()
        pkt[12] = (0x80 or ((cmdLen shr 8) and 0x0F)).toByte()
        pkt[13] = (cmdLen and 0xFF).toByte()
        var p = 14
        for (ch in 0 until 16) {
            if (ch > 0) pkt[p++] = 0x00
            pkt[p++] = (0xB0 or ch).toByte()
            pkt[p++] = 123
            pkt[p++] = 0
        }
        assertEquals(pkt.size, p)

        val out = ByteArray(128)
        val n = RtpMidiCodec.extractMidiBytes(pkt, pkt.size, out)
        assertEquals(48, n)
        for (ch in 0 until 16) {
            assertEquals((0xB0 or ch).toByte(), out[ch * 3])
            assertEquals(123.toByte(), out[ch * 3 + 1])
            assertEquals(0.toByte(), out[ch * 3 + 2])
        }
    }
}
