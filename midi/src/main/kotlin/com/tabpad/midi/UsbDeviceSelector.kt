package com.tabpad.midi

import com.tabpad.core.MidiDeviceDescriptor

/**
 * Deterministic selection policy for MIDI devices:
 * 1. Exact remembered selection (matching storageKey)
 * 2. USB peripheral port whose name/product contains "Peripheral" (case-insensitive)
 * 3. First available USB MIDI device with at least one input port
 */
object UsbDeviceSelector {
    fun pickPreferredDevice(
        candidates: List<MidiDeviceDescriptor>,
        rememberedStorageKey: String?,
        explicitDeviceId: Int? = null
    ): MidiDeviceDescriptor? {
        val sendable = candidates.filter { it.inputPortCount > 0 }
        if (sendable.isEmpty()) return null

        if (explicitDeviceId != null) {
            sendable.firstOrNull { it.id == explicitDeviceId }?.let { return it }
        }

        if (!rememberedStorageKey.isNullOrBlank()) {
            sendable.firstOrNull { it.storageKey == rememberedStorageKey }?.let { return it }
        }

        sendable.firstOrNull { it.isUsb && it.isPeripheralPreferred }?.let { return it }
        sendable.firstOrNull { it.isUsb }?.let { return it }
        return sendable.first()
    }
}
