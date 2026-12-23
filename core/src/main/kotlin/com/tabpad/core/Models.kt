package com.tabpad.core

enum class SendPath(val nativeCode: Int, val label: String) {
    QUEUED(0, "QUEUED"),
    DIRECT(1, "DIRECT");

    companion object {
        fun fromCode(code: Int): SendPath = if (code == DIRECT.nativeCode) DIRECT else QUEUED
    }
}

enum class LinkType(val label: String) {
    USB("USB MIDI"),
    BLE("BLUETOOTH MIDI"),
    WIFI("WI-FI MIDI")
}

enum class LinkStatus(val label: String) {
    NO_DEVICE("No MIDI device"),
    CABLE_NOT_MIDI("Cable connected — set USB to MIDI"),
    USB_CONNECTED("USB MIDI connected"),
    BLE_CONNECTED("BLE MIDI connected"),
    WIFI_CONNECTED("Wi-Fi MIDI connected"),
    STALLED("MIDI stalled")
}

data class MidiDeviceDescriptor(
    val id: Int,
    val name: String,
    val product: String,
    val manufacturer: String,
    val isUsb: Boolean,
    val isBle: Boolean,
    val isPeripheralPreferred: Boolean,
    val inputPortCount: Int,
    val outputPortCount: Int
) {
    val storageKey: String
        get() = "$name|$product|$manufacturer|$isUsb|$isBle"
}

data class LatencyStatsSnapshot(
    val minValue: Long = 0L,
    val avgValue: Long = 0L,
    val maxValue: Long = 0L,
    val sampleCount: Long = 0L
)

data class MidiMonitorMessage(
    val seq: Int,
    val isRx: Boolean,
    val len: Int,
    val b0: Int,
    val b1: Int,
    val b2: Int,
    val timestampNs: Long
) {
    fun formatSummary(): String {
        val dir = if (isRx) "IN " else "OUT"
        val status = b0 and 0xFF
        val type = status and 0xF0
        val ch = (status and 0x0F) + 1
        val detail = when {
            status == 0xF8 -> "Clock"
            status == 0xFA -> "Start"
            status == 0xFB -> "Continue"
            status == 0xFC -> "Stop"
            type == 0x90 -> if (b2 > 0) "Ch$ch NoteOn n=$b1 v=$b2" else "Ch$ch NoteOff n=$b1"
            type == 0x80 -> "Ch$ch NoteOff n=$b1"
            type == 0xB0 -> "Ch$ch CC$b1=$b2"
            type == 0xE0 -> "Ch$ch PB=${b1 or (b2 shl 7)}"
            type == 0xA0 -> "Ch$ch PolyAT n=$b1 p=$b2"
            type == 0xD0 -> "Ch$ch ChPres=$b1"
            else -> "%02X %02X %02X".format(b0, b1, b2)
        }
        return "#$seq $dir $detail"
    }
}

data class EngineTelemetry(
    val txCount: Long = 0L,
    val rxCount: Long = 0L,
    val lastTxNs: Long = 0L,
    val lastRxNs: Long = 0L,
    val stallCount: Long = 0L,
    val droppedNonNoteCount: Long = 0L,
    val currentlyStalled: Boolean = false,
    val bpmTenths: Int = 0,
    val clockPlaying: Boolean = false,
    val activeRepeatMask: Int = 0,
    val externalPadFeedbackMask: Int = 0,
    val transportFeedbackMask: Int = 0,
    val handoffUs: LatencyStatsSnapshot = LatencyStatsSnapshot(),
    val amidiWriteUs: LatencyStatsSnapshot = LatencyStatsSnapshot(),
    val totalQueueToSendUs: LatencyStatsSnapshot = LatencyStatsSnapshot()
)
