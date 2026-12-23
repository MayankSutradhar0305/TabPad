package com.tabpad.midi

import android.os.ParcelFileDescriptor
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random

/**
 * Pure Kotlin RFC 6295 RTP-MIDI command payload parser & handshake packet decoder (unit-testable).
 */
object RtpMidiCodec {
    fun isAppleMidiCommand(buf: ByteArray, len: Int, c1: Char, c2: Char): Boolean {
        return len >= 12 &&
            buf[0] == 0xFF.toByte() &&
            buf[1] == 0xFF.toByte() &&
            buf[2] == c1.code.toByte() &&
            buf[3] == c2.code.toByte()
    }

    fun isRtpMidiPacket(buf: ByteArray, len: Int): Boolean {
        return len >= 13 &&
            (buf[0].toInt() and 0xC0) == 0x80 &&
            (buf[1].toInt() and 0x7F) == 97
    }

    /**
     * Extracts raw MIDI 1.0 stream bytes out of an incoming RFC 6295 RTP-MIDI packet.
     */
    fun extractMidiBytes(buf: ByteArray, packetLen: Int, outMidi: ByteArray): Int {
        if (!isRtpMidiPacket(buf, packetLen)) return 0
        val flags = buf[12].toInt() and 0xFF
        val bigLen = (flags and 0x80) != 0
        val zFlag = (flags and 0x20) != 0
        var pos = if (bigLen) 14 else 13
        if (pos > packetLen) return 0

        val sectionLen = if (bigLen) {
            ((flags and 0x0F) shl 8) or (buf[13].toInt() and 0xFF)
        } else {
            flags and 0x0F
        }
        val end = (pos + sectionLen).coerceAtMost(packetLen)
        if (sectionLen <= 0 || pos >= end) return 0

        var outPos = 0
        var runningStatus = 0
        var needDelta = zFlag

        while (pos < end && outPos < outMidi.size) {
            if (needDelta) {
                while (pos < end) {
                    val dtByte = buf[pos++].toInt() and 0xFF
                    if ((dtByte and 0x80) == 0) break
                }
                if (pos >= end) break
            }
            needDelta = true

            val first = buf[pos].toInt() and 0xFF
            if (first >= 0xF8) {
                outMidi[outPos++] = first.toByte()
                pos++
                continue
            }
            val status: Int
            if ((first and 0x80) != 0) {
                status = first
                runningStatus = first
                pos++
            } else {
                if (runningStatus == 0) break
                status = runningStatus
            }

            if (status == 0xF0) {
                // Skip SysEx cleanly until 0xF7
                while (pos < end && (buf[pos].toInt() and 0xFF) != 0xF7) pos++
                if (pos < end) pos++
                continue
            }
            if (status == 0xF6) {
                if (outPos < outMidi.size) outMidi[outPos++] = status.toByte()
                continue
            }

            val msgType = status and 0xF0
            val dataCount = if (status == 0xF1 || status == 0xF3 || msgType == 0xC0 || msgType == 0xD0) 1 else 2
            if (pos + dataCount > end || outPos + 1 + dataCount > outMidi.size) break
            outMidi[outPos++] = status.toByte()
            for (k in 0 until dataCount) {
                outMidi[outPos++] = buf[pos++]
            }
        }
        return outPos
    }
}

/**
 * Wi-Fi RFC 6295 / AppleMIDI (RTP-MIDI) transport behind MidiTransport.
 * Compatible with Tobias Erichsen rtpMIDI on Windows -> REAPER.
 * Zero-allocation C++ UDP send once handshake completes via ParcelFileDescriptor.
 */
class RtpMidiTransport(
    private val onLinkStateChanged: (connected: Boolean, label: String) -> Unit
) {
    private val running = AtomicBoolean(false)
    private val sessionEstablished = AtomicBoolean(false)

    private var controlSocket: DatagramSocket? = null
    private var dataSocket: DatagramSocket? = null
    private var dataPfd: ParcelFileDescriptor? = null
    private var workerThread: Thread? = null

    private val localSsrc: Int = Random.nextInt()
    @Volatile private var initiatorToken: Int = Random.nextInt()
    @Volatile private var remoteHost: InetAddress? = null
    @Volatile private var remoteControlPort: Int = 5004
    @Volatile private var remoteDataPort: Int = 5005
    private val startTimeMs = System.currentTimeMillis()

    val isConnected: Boolean get() = sessionEstablished.get()

    fun connect(hostIp: String, controlPort: Int = 5004) {
        disconnect()
        val trimmed = hostIp.trim()
        if (trimmed.isBlank()) {
            onLinkStateChanged(false, "Enter PC IP address")
            return
        }

        running.set(true)
        workerThread = Thread({
            try {
                val targetAddr = InetAddress.getByName(trimmed)
                remoteHost = targetAddr
                remoteControlPort = controlPort
                remoteDataPort = controlPort + 1

                val ctrlSock = DatagramSocket(null).apply { reuseAddress = true; bind(InetSocketAddress(controlPort)) }
                val datSock = DatagramSocket(null).apply { reuseAddress = true; bind(InetSocketAddress(controlPort + 1)) }
                controlSocket = ctrlSock
                dataSocket = datSock
                ctrlSock.soTimeout = 150
                datSock.soTimeout = 150

                val pfd = ParcelFileDescriptor.fromDatagramSocket(datSock)
                dataPfd = pfd

                onLinkStateChanged(false, "RTP inviting $trimmed:$controlPort...")
                initiatorToken = Random.nextInt()
                val inv = buildInvitePacket(initiatorToken, localSsrc, "TabPadMIDI")
                ctrlSock.send(DatagramPacket(inv, inv.size, targetAddr, controlPort))

                val rxBuf = ByteArray(1024)
                val midiScratch = ByteArray(256)
                var controlDone = false
                var lastInviteMs = System.currentTimeMillis()

                while (running.get()) {
                    val now = System.currentTimeMillis()
                    if (!sessionEstablished.get() && now - lastInviteMs > 1400L) {
                        lastInviteMs = now
                        if (!controlDone) {
                            ctrlSock.send(DatagramPacket(inv, inv.size, targetAddr, controlPort))
                        } else {
                            datSock.send(DatagramPacket(inv, inv.size, targetAddr, controlPort + 1))
                        }
                    }

                    try {
                        val dp = DatagramPacket(rxBuf, rxBuf.size)
                        ctrlSock.receive(dp)
                        if (RtpMidiCodec.isAppleMidiCommand(rxBuf, dp.length, 'O', 'K')) {
                            controlDone = true
                            datSock.send(DatagramPacket(inv, inv.size, dp.address, controlPort + 1))
                        } else if (RtpMidiCodec.isAppleMidiCommand(rxBuf, dp.length, 'I', 'N')) {
                            val tok = readInt32(rxBuf, 8)
                            val ok = buildOkPacket(tok, localSsrc, "TabPadMIDI")
                            ctrlSock.send(DatagramPacket(ok, ok.size, dp.address, dp.port))
                            remoteHost = dp.address
                            remoteControlPort = dp.port
                            remoteDataPort = dp.port + 1
                        } else if (RtpMidiCodec.isAppleMidiCommand(rxBuf, dp.length, 'B', 'Y')) {
                            NativeMidiBridge.nativeClearRtpTarget()
                            sessionEstablished.set(false)
                            onLinkStateChanged(false, "RTP peer disconnected")
                        }
                    } catch (_: Throwable) {
                    }

                    try {
                        val dp = DatagramPacket(rxBuf, rxBuf.size)
                        datSock.receive(dp)
                        if (RtpMidiCodec.isAppleMidiCommand(rxBuf, dp.length, 'O', 'K')) {
                            remoteHost = dp.address
                            remoteDataPort = dp.port
                            val resolvedIp = dp.address.hostAddress ?: trimmed
                            NativeMidiBridge.nativeSetRtpTarget(pfd.fd, resolvedIp, remoteDataPort, localSsrc, startTimeMs)
                            sessionEstablished.set(true)
                            onLinkStateChanged(true, "RTP $resolvedIp:$remoteDataPort")
                        } else if (RtpMidiCodec.isAppleMidiCommand(rxBuf, dp.length, 'I', 'N')) {
                            val tok = readInt32(rxBuf, 8)
                            val ok = buildOkPacket(tok, localSsrc, "TabPadMIDI")
                            datSock.send(DatagramPacket(ok, ok.size, dp.address, dp.port))
                            remoteHost = dp.address
                            remoteDataPort = dp.port
                            val resolvedIp = dp.address.hostAddress ?: trimmed
                            NativeMidiBridge.nativeSetRtpTarget(pfd.fd, resolvedIp, remoteDataPort, localSsrc, startTimeMs)
                            sessionEstablished.set(true)
                            onLinkStateChanged(true, "RTP $resolvedIp:$remoteDataPort")
                        } else if (RtpMidiCodec.isAppleMidiCommand(rxBuf, dp.length, 'C', 'K')) {
                            handleClockSync(datSock, rxBuf, dp.length, dp.address, dp.port)
                        } else if (RtpMidiCodec.isAppleMidiCommand(rxBuf, dp.length, 'B', 'Y')) {
                            NativeMidiBridge.nativeClearRtpTarget()
                            sessionEstablished.set(false)
                            onLinkStateChanged(false, "RTP peer disconnected")
                        } else if (RtpMidiCodec.isRtpMidiPacket(rxBuf, dp.length)) {
                            val nMidi = RtpMidiCodec.extractMidiBytes(rxBuf, dp.length, midiScratch)
                            if (nMidi > 0) {
                                NativeMidiBridge.nativeInjectExternalRxMidi(midiScratch, nMidi)
                            }
                        }
                    } catch (_: Throwable) {
                    }
                }
            } catch (t: Throwable) {
                NativeMidiBridge.nativeClearRtpTarget()
                sessionEstablished.set(false)
                onLinkStateChanged(false, "RTP error: ${t.message ?: "failed"}")
            }
        }, "TabPadRtpMidi").apply {
            priority = Thread.MAX_PRIORITY - 1
            start()
        }
    }

    private fun handleClockSync(sock: DatagramSocket, buf: ByteArray, len: Int, addr: InetAddress, port: Int) {
        if (len < 36) return
        val count = buf[8].toInt() and 0xFF
        if (count >= 2) return
        val reply = buf.copyOf(36)
        reply[4] = ((localSsrc ushr 24) and 0xFF).toByte()
        reply[5] = ((localSsrc ushr 16) and 0xFF).toByte()
        reply[6] = ((localSsrc ushr 8) and 0xFF).toByte()
        reply[7] = (localSsrc and 0xFF).toByte()
        reply[8] = (count + 1).toByte()
        val ts10k = (System.currentTimeMillis() - startTimeMs) * 10L
        val off = if (count == 0) 20 else 28
        ByteBuffer.wrap(reply, off, 8).putLong(ts10k)
        sock.send(DatagramPacket(reply, reply.size, addr, port))
    }

    fun disconnect() {
        running.set(false)
        NativeMidiBridge.nativeClearRtpTarget()
        val wasConn = sessionEstablished.getAndSet(false)
        val host = remoteHost
        val cSock = controlSocket
        val dSock = dataSocket
        val pfd = dataPfd
        controlSocket = null
        dataSocket = null
        dataPfd = null
        val prev = workerThread
        workerThread = null

        if (wasConn && host != null && (cSock != null || dSock != null)) {
            val bye = buildByePacket(initiatorToken, localSsrc)
            val cp = remoteControlPort
            val dp = remoteDataPort
            Thread({
                try { cSock?.send(DatagramPacket(bye, bye.size, host, cp)) } catch (_: Throwable) {}
                try { dSock?.send(DatagramPacket(bye, bye.size, host, dp)) } catch (_: Throwable) {}
                try { pfd?.close() } catch (_: Throwable) {}
                try { cSock?.close() } catch (_: Throwable) {}
                try { dSock?.close() } catch (_: Throwable) {}
            }, "TabPadRtpBye").start()
        } else {
            try { pfd?.close() } catch (_: Throwable) {}
            try { cSock?.close() } catch (_: Throwable) {}
            try { dSock?.close() } catch (_: Throwable) {}
        }

        prev?.interrupt()
        if (prev != null && Thread.currentThread() != prev) {
            try { prev.join(250) } catch (_: Throwable) {}
        }
        onLinkStateChanged(false, "Wi-Fi RTP-MIDI idle")
    }

    private fun readInt32(buf: ByteArray, offset: Int): Int {
        return ((buf[offset].toInt() and 0xFF) shl 24) or
            ((buf[offset + 1].toInt() and 0xFF) shl 16) or
            ((buf[offset + 2].toInt() and 0xFF) shl 8) or
            (buf[offset + 3].toInt() and 0xFF)
    }

    private fun buildInvitePacket(token: Int, ssrc: Int, name: String): ByteArray {
        val nameBytes = name.toByteArray(Charsets.UTF_8)
        val bb = ByteBuffer.allocate(16 + nameBytes.size + 1)
        bb.put(0xFF.toByte()).put(0xFF.toByte()).put('I'.code.toByte()).put('N'.code.toByte())
        bb.putInt(2) // AppleMIDI protocol version 2
        bb.putInt(token)
        bb.putInt(ssrc)
        bb.put(nameBytes).put(0)
        return bb.array()
    }

    private fun buildOkPacket(token: Int, ssrc: Int, name: String): ByteArray {
        val nameBytes = name.toByteArray(Charsets.UTF_8)
        val bb = ByteBuffer.allocate(16 + nameBytes.size + 1)
        bb.put(0xFF.toByte()).put(0xFF.toByte()).put('O'.code.toByte()).put('K'.code.toByte())
        bb.putInt(2)
        bb.putInt(token)
        bb.putInt(ssrc)
        bb.put(nameBytes).put(0)
        return bb.array()
    }

    private fun buildByePacket(token: Int, ssrc: Int): ByteArray {
        val bb = ByteBuffer.allocate(16)
        bb.put(0xFF.toByte()).put(0xFF.toByte()).put('B'.code.toByte()).put('Y'.code.toByte())
        bb.putInt(2)
        bb.putInt(token)
        bb.putInt(ssrc)
        return bb.array()
    }
}
