package com.tabpad.midi

import com.tabpad.core.MidiDeviceDescriptor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UsbDeviceSelectorTest {
    private val otherUsb = MidiDeviceDescriptor(
        id = 1,
        name = "External Synth",
        product = "Synth",
        manufacturer = "Vendor",
        isUsb = true,
        isBle = false,
        isPeripheralPreferred = false,
        inputPortCount = 1,
        outputPortCount = 1
    )

    private val peripheralUsb = MidiDeviceDescriptor(
        id = 2,
        name = "Android USB Peripheral Port",
        product = "Tab S4",
        manufacturer = "Samsung",
        isUsb = true,
        isBle = false,
        isPeripheralPreferred = true,
        inputPortCount = 1,
        outputPortCount = 1
    )

    private val rxOnly = MidiDeviceDescriptor(
        id = 3,
        name = "Rx Only",
        product = "Rx",
        manufacturer = "X",
        isUsb = true,
        isBle = false,
        isPeripheralPreferred = true,
        inputPortCount = 0,
        outputPortCount = 1
    )

    @Test
    fun prefersPeripheralUsbOverGenericUsb() {
        val chosen = UsbDeviceSelector.pickPreferredDevice(
            candidates = listOf(rxOnly, otherUsb, peripheralUsb),
            rememberedStorageKey = null
        )
        assertEquals(2, chosen?.id)
    }

    @Test
    fun honorsRememberedSelectionWhenPresent() {
        val chosen = UsbDeviceSelector.pickPreferredDevice(
            candidates = listOf(otherUsb, peripheralUsb),
            rememberedStorageKey = otherUsb.storageKey
        )
        assertEquals(1, chosen?.id)
    }

    @Test
    fun ignoresDevicesWithoutInputPort() {
        val chosen = UsbDeviceSelector.pickPreferredDevice(
            candidates = listOf(rxOnly),
            rememberedStorageKey = null
        )
        assertNull(chosen)
    }
}
