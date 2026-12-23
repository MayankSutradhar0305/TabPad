package com.tabpad.midi

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import com.tabpad.core.MidiDeviceDescriptor
import java.util.UUID

data class BleScanCandidate(
    val name: String,
    val address: String,
    val device: BluetoothDevice
)

/**
 * BLE MIDI transport discovery & native AMidi binding via MidiManager.openBluetoothDevice.
 */
class BleMidiTransport(private val context: Context) {
    companion object {
        val BLE_MIDI_SERVICE_UUID: UUID = UUID.fromString("03B80E5A-EDE8-4B33-A751-6CE34EC4C700")

        fun requiredPermissions(): Array<String> {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
            }
        }
    }

    private val midiManager: MidiManager? = context.getSystemService(Context.MIDI_SERVICE) as? MidiManager
    private val btManager: BluetoothManager? = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = btManager?.adapter
    private val handler = Handler(Looper.getMainLooper())

    private var scanning = false
    private var activeCallback: ScanCallback? = null

    fun hasBlePermissions(): Boolean {
        return requiredPermissions().all { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun isBluetoothReady(): Boolean = adapter?.isEnabled == true

    @SuppressLint("MissingPermission")
    fun bondedCandidates(): List<BleScanCandidate> {
        if (!hasBlePermissions()) return emptyList()
        val bonded = adapter?.bondedDevices ?: return emptyList()
        return bonded.map { dev ->
            BleScanCandidate(
                name = dev.name ?: dev.address,
                address = dev.address,
                device = dev
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan(
        onDevicesUpdated: (List<BleScanCandidate>) -> Unit,
        onStatusMessage: (String) -> Unit
    ) {
        if (!hasBlePermissions()) {
            onStatusMessage("Grant Bluetooth/Location permission first")
            return
        }
        val btAdapter = adapter
        if (btAdapter == null || !btAdapter.isEnabled) {
            onStatusMessage("Turn on Bluetooth on tablet")
            return
        }
        val scanner = btAdapter.bluetoothLeScanner ?: run {
            onStatusMessage("BLE scanner unavailable")
            return
        }
        stopScan()
        scanning = true
        onStatusMessage("Scanning BLE MIDI devices...")

        val found = LinkedHashMap<String, BleScanCandidate>()
        bondedCandidates().forEach { c -> found[c.address] = c }
        onDevicesUpdated(found.values.toList())

        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val dev = result.device ?: return
                val name = dev.name ?: result.scanRecord?.deviceName ?: dev.address
                if (!found.containsKey(dev.address)) {
                    found[dev.address] = BleScanCandidate(name, dev.address, dev)
                    onDevicesUpdated(found.values.toList())
                }
            }
        }
        activeCallback = cb

        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(BLE_MIDI_SERVICE_UUID)).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        scanner.startScan(listOf(filter), settings, cb)

        handler.postDelayed({
            stopScan()
            onStatusMessage(
                if (found.isEmpty()) "No BLE MIDI devices found" else "Found ${found.size} device(s)"
            )
        }, 7000L)
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        handler.removeCallbacksAndMessages(null)
        activeCallback?.let { cb ->
            try {
                adapter?.bluetoothLeScanner?.stopScan(cb)
            } catch (_: Throwable) {
            }
        }
        activeCallback = null
        scanning = false
    }

    @SuppressLint("MissingPermission")
    fun openBleDevice(
        candidate: BleScanCandidate,
        onOpened: (MidiDevice?, MidiDeviceDescriptor?, String) -> Unit
    ) {
        val mgr = midiManager ?: run {
            onOpened(null, null, "Android MIDI service unavailable")
            return
        }
        stopScan()
        mgr.openBluetoothDevice(candidate.device, { device ->
            if (device == null) {
                onOpened(null, null, "BLE MIDI connection failed")
                return@openBluetoothDevice
            }
            val info = device.info
            val hasInput = info.ports.any { it.type == MidiDeviceInfo.PortInfo.TYPE_INPUT }
            if (!hasInput) {
                try { device.close() } catch (_: Throwable) {}
                onOpened(null, null, "BLE device exposes no MIDI input port")
                return@openBluetoothDevice
            }
            val desc = MidiDeviceDescriptor(
                id = info.id,
                name = candidate.name,
                product = "BLE MIDI",
                manufacturer = "Bluetooth LE",
                isUsb = false,
                isBle = true,
                isPeripheralPreferred = false,
                inputPortCount = info.inputPortCount,
                outputPortCount = info.outputPortCount
            )
            onOpened(device, desc, "Connected to ${candidate.name}")
        }, handler)
    }
}
