package com.tabpad.midi

import com.tabpad.core.EngineTelemetry
import com.tabpad.core.LinkStatus
import com.tabpad.core.MidiDeviceDescriptor
import com.tabpad.core.SendPath
import kotlinx.coroutines.flow.StateFlow

/**
 * Abstract transport boundary keeping USB, BLE MIDI (Phase 3), and Wi-Fi (Phase 4)
 * decoupled from UI surfaces and touch hot paths.
 */
interface MidiTransport {
    val status: StateFlow<LinkStatus>
    val activeDevice: StateFlow<MidiDeviceDescriptor?>
    val availableDevices: StateFlow<List<MidiDeviceDescriptor>>
    val telemetry: StateFlow<EngineTelemetry>

    fun start()
    fun stop()
    fun rescan()
    fun selectDevice(deviceId: Int)
    fun setSendPath(path: SendPath)
    fun panic()
    fun onAppBackgrounded()
}
