package com.tabpad.midi

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.tabpad.core.EngineTelemetry
import com.tabpad.core.LatencyStatsSnapshot
import com.tabpad.core.LinkStatus
import com.tabpad.core.LinkType
import com.tabpad.core.MidiDeviceDescriptor
import com.tabpad.core.SendPath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class UsbMidiTransport(
    private val context: Context
) : MidiTransport {

    companion object {
        private const val PREFS_NAME = "tabpad_midi_prefs"
        private const val KEY_DEVICE_KEY = "selected_device_key"
        private const val KEY_SEND_PATH = "send_path"
        private const val ACTION_USB_STATE = "android.hardware.usb.action.USB_STATE"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val midiManager: MidiManager? = context.getSystemService(Context.MIDI_SERVICE) as? MidiManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _status = MutableStateFlow(LinkStatus.NO_DEVICE)
    override val status: StateFlow<LinkStatus> = _status.asStateFlow()

    private val _activeDevice = MutableStateFlow<MidiDeviceDescriptor?>(null)
    override val activeDevice: StateFlow<MidiDeviceDescriptor?> = _activeDevice.asStateFlow()

    private val _availableDevices = MutableStateFlow<List<MidiDeviceDescriptor>>(emptyList())
    override val availableDevices: StateFlow<List<MidiDeviceDescriptor>> = _availableDevices.asStateFlow()

    private val _telemetry = MutableStateFlow(EngineTelemetry())
    override val telemetry: StateFlow<EngineTelemetry> = _telemetry.asStateFlow()

    private val _linkType = MutableStateFlow(LinkType.USB)
    val linkType: StateFlow<LinkType> = _linkType.asStateFlow()

    private val rawTelemetryBuf = LongArray(20)
    private var started = false
    private var openedDevice: MidiDevice? = null
    private var openedDeviceId: Int? = null
    private var pendingOpenDeviceId: Int? = null
    private var openToken = 0
    private var cableConnectedNonMidi = false
    private var wifiConnected = false
    private var wifiLabel = ""
    private var usbReceiverRegistered = false
    private var telemetryJob: Job? = null

    private val deviceCallback = object : MidiManager.DeviceCallback() {
        override fun onDeviceAdded(device: MidiDeviceInfo) {
            if (_linkType.value == LinkType.USB) rescan()
        }

        override fun onDeviceRemoved(device: MidiDeviceInfo) {
            if (device.id == openedDeviceId || device.id == pendingOpenDeviceId) {
                panic()
                closeActiveDevice()
            }
            if (_linkType.value == LinkType.USB) rescan()
        }
    }

    private val usbStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                ACTION_USB_STATE -> {
                    val connected = intent.getBooleanExtra("connected", false)
                    val midiFunc = intent.getBooleanExtra("midi", false)
                    cableConnectedNonMidi = connected && !midiFunc
                    updateLinkStatus()
                    if (connected && midiFunc && _linkType.value == LinkType.USB) {
                        rescan()
                    }
                }
                Intent.ACTION_BATTERY_CHANGED -> {
                    val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
                    val usbPlugged = (plugged and BatteryManager.BATTERY_PLUGGED_USB) != 0
                    if (usbPlugged && openedDevice == null) {
                        cableConnectedNonMidi = true
                        updateLinkStatus()
                    } else if (!usbPlugged) {
                        cableConnectedNonMidi = false
                        updateLinkStatus()
                    }
                }
            }
        }
    }

    override fun start() {
        if (started) return
        started = true

        NativeMidiBridge.nativeStart()
        val savedPath = SendPath.fromCode(prefs.getInt(KEY_SEND_PATH, SendPath.QUEUED.nativeCode))
        NativeMidiBridge.nativeSetSendPath(savedPath.nativeCode)

        val filter = IntentFilter().apply {
            addAction(ACTION_USB_STATE)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        ContextCompat.registerReceiver(context, usbStateReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        usbReceiverRegistered = true
        refreshInitialCableState()

        midiManager?.let { mgr ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                mgr.registerDeviceCallback(
                    MidiManager.TRANSPORT_MIDI_BYTE_STREAM,
                    context.mainExecutor,
                    deviceCallback
                )
            } else {
                @Suppress("DEPRECATION")
                mgr.registerDeviceCallback(deviceCallback, mainHandler)
            }
        }

        rescan()
        startTelemetryPolling()
    }

    override fun stop() {
        if (!started) return
        started = false
        telemetryJob?.cancel()
        telemetryJob = null

        panic()
        closeActiveDevice()

        midiManager?.let { mgr ->
            try {
                mgr.unregisterDeviceCallback(deviceCallback)
            } catch (_: Throwable) {
            }
        }
        if (usbReceiverRegistered) {
            try {
                context.unregisterReceiver(usbStateReceiver)
            } catch (_: Throwable) {
            }
            usbReceiverRegistered = false
        }
        NativeMidiBridge.nativeStop()
    }

    override fun onAppBackgrounded() {
        panic()
    }

    override fun panic() {
        NativeMidiBridge.nativeSendPanic()
    }

    override fun setSendPath(path: SendPath) {
        prefs.edit().putInt(KEY_SEND_PATH, path.nativeCode).apply()
        NativeMidiBridge.nativeSetSendPath(path.nativeCode)
    }

    fun currentSendPath(): SendPath =
        SendPath.fromCode(prefs.getInt(KEY_SEND_PATH, SendPath.QUEUED.nativeCode))

    fun switchToUsbMode() {
        _linkType.value = LinkType.USB
        wifiConnected = false
        wifiLabel = ""
        NativeMidiBridge.nativeClearRtpTarget()
        if (openedDevice != null && _activeDevice.value?.isBle == true) {
            panic()
            closeActiveDevice()
        } else if (_activeDevice.value?.id == -900) {
            _activeDevice.value = null
            updateLinkStatus()
        }
        rescan()
    }

    fun attachExternalBleDevice(device: MidiDevice, descriptor: MidiDeviceDescriptor): Boolean {
        _linkType.value = LinkType.BLE
        wifiConnected = false
        wifiLabel = ""
        NativeMidiBridge.nativeClearRtpTarget()
        panic()
        closeActiveDevice()

        val inPort = device.info.ports.firstOrNull { it.type == MidiDeviceInfo.PortInfo.TYPE_INPUT } ?: run {
            try { device.close() } catch (_: Throwable) {}
            updateLinkStatus()
            return false
        }
        val outPort = device.info.ports.firstOrNull { it.type == MidiDeviceInfo.PortInfo.TYPE_OUTPUT }
        val ok = NativeMidiBridge.nativeAttachDevice(device, inPort.portNumber, outPort?.portNumber ?: -1)
        if (!ok) {
            try { device.close() } catch (_: Throwable) {}
            updateLinkStatus()
            return false
        }
        openedDevice = device
        openedDeviceId = device.info.id
        _activeDevice.value = descriptor
        updateLinkStatus()
        return true
    }

    fun setWifiLinkState(connected: Boolean, label: String) {
        if (connected) {
            _linkType.value = LinkType.WIFI
            if (openedDevice != null) {
                panic()
                closeActiveDevice()
            }
            wifiConnected = true
            wifiLabel = label
            _activeDevice.value = MidiDeviceDescriptor(
                id = -900,
                name = label,
                product = "RTP-MIDI Wi-Fi",
                manufacturer = "RFC 6295",
                isUsb = false,
                isBle = false,
                isPeripheralPreferred = false,
                inputPortCount = 1,
                outputPortCount = 1
            )
        } else {
            wifiConnected = false
            wifiLabel = ""
            if (_linkType.value == LinkType.WIFI) {
                _activeDevice.value = null
            }
        }
        updateLinkStatus()
    }

    override fun selectDevice(deviceId: Int) {
        val mgr = midiManager ?: return
        _linkType.value = LinkType.USB
        val infos = currentMidiDeviceInfos(mgr)
        val info = infos.firstOrNull { it.id == deviceId } ?: return
        val desc = toDescriptor(info)
        prefs.edit().putString(KEY_DEVICE_KEY, desc.storageKey).apply()
        openMidiDevice(mgr, info, desc, forceReopen = true)
    }

    override fun rescan() {
        if (!started) return
        val mgr = midiManager ?: run {
            _availableDevices.value = emptyList()
            updateLinkStatus()
            return
        }

        val infos = currentMidiDeviceInfos(mgr)
        val descriptors = infos.map { toDescriptor(it) }
        _availableDevices.value = descriptors

        if (_linkType.value != LinkType.USB) {
            updateLinkStatus()
            return
        }

        val remembered = prefs.getString(KEY_DEVICE_KEY, null)
        val preferred = UsbDeviceSelector.pickPreferredDevice(descriptors, remembered)
        if (preferred != null) {
            if (openedDevice != null && openedDeviceId == preferred.id) {
                updateLinkStatus()
                return
            }
            val info = infos.firstOrNull { it.id == preferred.id }
            if (info != null) {
                openMidiDevice(mgr, info, preferred, forceReopen = false)
            }
        } else {
            if (openedDevice != null) {
                panic()
                closeActiveDevice()
            }
            refreshInitialCableState()
            updateLinkStatus()
        }
    }

    private fun refreshInitialCableState() {
        val stickyUsb = try {
            context.registerReceiver(null, IntentFilter(ACTION_USB_STATE))
        } catch (_: Throwable) {
            null
        }
        val usbConn = stickyUsb?.getBooleanExtra("connected", false) == true
        val usbMidi = stickyUsb?.getBooleanExtra("midi", false) == true
        if (usbConn) {
            cableConnectedNonMidi = !usbMidi
            return
        }

        val stickyBat = try {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        } catch (_: Throwable) {
            null
        }
        val plugged = stickyBat?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        cableConnectedNonMidi = (plugged and BatteryManager.BATTERY_PLUGGED_USB) != 0 && openedDevice == null
    }

    private fun openMidiDevice(
        mgr: MidiManager,
        info: MidiDeviceInfo,
        desc: MidiDeviceDescriptor,
        forceReopen: Boolean
    ) {
        val inputPort = info.ports.firstOrNull { it.type == MidiDeviceInfo.PortInfo.TYPE_INPUT } ?: return
        val outputPort = info.ports.firstOrNull { it.type == MidiDeviceInfo.PortInfo.TYPE_OUTPUT }

        if (!forceReopen && (pendingOpenDeviceId == info.id || openedDeviceId == info.id)) {
            return
        }
        if (forceReopen) {
            closeActiveDevice()
        }

        openToken++
        val myToken = openToken
        pendingOpenDeviceId = info.id

        mgr.openDevice(info, { device ->
            if (myToken != openToken || !started) {
                try {
                    device?.close()
                } catch (_: Throwable) {
                }
                return@openDevice
            }
            pendingOpenDeviceId = null
            if (device == null) {
                updateLinkStatus()
                return@openDevice
            }

            closeActiveDevice()
            val outPortNum = outputPort?.portNumber ?: -1
            val attached = NativeMidiBridge.nativeAttachDevice(device, inputPort.portNumber, outPortNum)
            if (!attached) {
                try {
                    device.close()
                } catch (_: Throwable) {
                }
                updateLinkStatus()
                return@openDevice
            }

            openedDevice = device
            openedDeviceId = info.id
            _activeDevice.value = desc
            cableConnectedNonMidi = false
            updateLinkStatus()
        }, mainHandler)
    }

    private fun closeActiveDevice() {
        NativeMidiBridge.nativeDetachDevice()
        try {
            openedDevice?.close()
        } catch (_: Throwable) {
        }
        openedDevice = null
        openedDeviceId = null
        _activeDevice.value = null
        updateLinkStatus()
    }

    private fun currentMidiDeviceInfos(mgr: MidiManager): List<MidiDeviceInfo> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            mgr.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM).toList()
        } else {
            @Suppress("DEPRECATION")
            mgr.devices.toList()
        }
    }

    private fun toDescriptor(info: MidiDeviceInfo): MidiDeviceDescriptor {
        val props = info.properties
        val name = props.getString(MidiDeviceInfo.PROPERTY_NAME) ?: "MIDI Device ${info.id}"
        val product = props.getString(MidiDeviceInfo.PROPERTY_PRODUCT) ?: ""
        val manufacturer = props.getString(MidiDeviceInfo.PROPERTY_MANUFACTURER) ?: ""
        val isUsb = info.type == MidiDeviceInfo.TYPE_USB
        val isBle = info.type == MidiDeviceInfo.TYPE_BLUETOOTH
        val pref = name.contains("Peripheral", ignoreCase = true) ||
            product.contains("Peripheral", ignoreCase = true)
        return MidiDeviceDescriptor(
            id = info.id,
            name = name,
            product = product,
            manufacturer = manufacturer,
            isUsb = isUsb,
            isBle = isBle,
            isPeripheralPreferred = pref,
            inputPortCount = info.inputPortCount,
            outputPortCount = info.outputPortCount
        )
    }

    private fun startTelemetryPolling() {
        telemetryJob?.cancel()
        telemetryJob = scope.launch {
            while (isActive) {
                NativeMidiBridge.nativeReadTelemetry(rawTelemetryBuf)
                val snap = EngineTelemetry(
                    txCount = rawTelemetryBuf[0],
                    rxCount = rawTelemetryBuf[1],
                    lastTxNs = rawTelemetryBuf[2],
                    lastRxNs = rawTelemetryBuf[3],
                    stallCount = rawTelemetryBuf[4],
                    droppedNonNoteCount = rawTelemetryBuf[5],
                    currentlyStalled = rawTelemetryBuf[6] != 0L,
                    bpmTenths = rawTelemetryBuf[7].toInt(),
                    clockPlaying = rawTelemetryBuf[8] != 0L,
                    activeRepeatMask = rawTelemetryBuf[17].toInt(),
                    externalPadFeedbackMask = rawTelemetryBuf[18].toInt(),
                    transportFeedbackMask = rawTelemetryBuf[19].toInt(),
                    amidiWriteUs = LatencyStatsSnapshot(
                        minValue = rawTelemetryBuf[9],
                        avgValue = rawTelemetryBuf[10],
                        maxValue = rawTelemetryBuf[11],
                        sampleCount = rawTelemetryBuf[12]
                    ),
                    totalQueueToSendUs = LatencyStatsSnapshot(
                        minValue = rawTelemetryBuf[13],
                        avgValue = rawTelemetryBuf[14],
                        maxValue = rawTelemetryBuf[15],
                        sampleCount = rawTelemetryBuf[16]
                    )
                )
                _telemetry.value = snap
                updateLinkStatus(stalled = snap.currentlyStalled)
                delay(50L)
            }
        }
    }

    private fun updateLinkStatus(stalled: Boolean = _telemetry.value.currentlyStalled) {
        val active = _activeDevice.value
        _status.value = when {
            stalled -> LinkStatus.STALLED
            wifiConnected && _linkType.value == LinkType.WIFI -> LinkStatus.WIFI_CONNECTED
            active != null && active.isBle -> LinkStatus.BLE_CONNECTED
            active != null -> LinkStatus.USB_CONNECTED
            cableConnectedNonMidi && _linkType.value == LinkType.USB -> LinkStatus.CABLE_NOT_MIDI
            else -> LinkStatus.NO_DEVICE
        }
    }
}
