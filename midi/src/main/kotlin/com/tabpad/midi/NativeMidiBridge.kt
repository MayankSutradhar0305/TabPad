package com.tabpad.midi

import android.media.midi.MidiDevice

object NativeMidiBridge {
    init {
        System.loadLibrary("tabpad_midi")
    }

    external fun nativeStart()
    external fun nativeStop()
    external fun nativeAttachDevice(midiDevice: MidiDevice, inputPortNum: Int, outputPortNum: Int): Boolean
    external fun nativeDetachDevice()

    external fun nativeSetRtpTarget(udpFd: Int, hostIp: String, dataPort: Int, localSsrc: Int, startTimeMs: Long)
    external fun nativeClearRtpTarget()

    external fun nativeSetSendPath(modeCode: Int)
    external fun nativeConfigureRepeat(bpmTenths: Int, rateCode: Int, triplet: Boolean, tempoSourceCode: Int)
    external fun nativeSetRepeatSlot(slotIdx: Int, active: Boolean, channel: Int, note: Int, velocity: Int)
    external fun nativeClearAllRepeatSlots()

    external fun nativeSetMonitorEnabled(enabled: Boolean)
    external fun nativeReadMonitorEntries(outPairs: LongArray, maxEntries: Int): Int
    external fun nativeClearMonitor()
    external fun nativeConfigureFeedbackMapping(padChannel: Int, faderChannel: Int, activeBankBaseNote: Int)
    external fun nativeInjectExternalRxMidi(data: ByteArray, len: Int)
    external fun nativeReadRxFaderFeedback(out8: IntArray): Int

    external fun nativeSubmitShortMessage(
        b0: Int,
        b1: Int,
        b2: Int,
        len: Int,
        isContinuous: Boolean,
        valueKeyForDedup: Int
    ): Long

    external fun nativeSendPanic()
    external fun nativeResetStats()
    external fun nativeReadTelemetry(out20: LongArray)
    external fun nativeNowMonotonicNs(): Long
}
