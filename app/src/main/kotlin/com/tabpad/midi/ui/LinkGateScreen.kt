package com.tabpad.midi.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import com.tabpad.core.EngineTelemetry
import com.tabpad.core.LatencyStatsSnapshot
import com.tabpad.core.LinkStatus
import com.tabpad.core.MidiDeviceDescriptor
import com.tabpad.core.SendPath
import com.tabpad.midi.NativeMidiBridge
import com.tabpad.midi.UsbMidiTransport
import kotlinx.coroutines.delay

private val BgBlack = Color(0xFF000000)
private val PanelDark = Color(0xFF0B0B0E)
private val CardDark = Color(0xFF101014)
private val BorderDark = Color(0xFF26262C)
private val TextPrimary = Color(0xFFECECF1)
private val TextMuted = Color(0xFFA8A8B6)
private val GreenAccent = Color(0xFF34E87A)
private val AmberAccent = Color(0xFFFFB020)
private val BlueAccent = Color(0xFF4096FF)
private val RedAccent = Color(0xFFFF5A50)
private val GreyAccent = Color(0xFF7D7D8C)

private val TabPadDarkScheme = darkColorScheme(
    background = BgBlack,
    surface = PanelDark,
    onBackground = TextPrimary,
    onSurface = TextPrimary
)

@Composable
fun LinkGateScreen(
    transport: UsbMidiTransport,
    initialUnbuffered: Boolean,
    initialDebugOverlay: Boolean,
    onUnbufferedChanged: (Boolean) -> Unit,
    onDebugOverlayChanged: (Boolean) -> Unit,
    onPadViewReady: (FullScreenPadView) -> Unit
) {
    MaterialTheme(colorScheme = TabPadDarkScheme) {
        val status by transport.status.collectAsState()
        val activeDevice by transport.activeDevice.collectAsState()
        val devices by transport.availableDevices.collectAsState()
        val telemetry by transport.telemetry.collectAsState()

        var unbuffered by remember { mutableStateOf(initialUnbuffered) }
        var debugOverlay by remember { mutableStateOf(initialDebugOverlay) }
        var sendPath by remember { mutableStateOf(transport.currentSendPath()) }
        var showSettings by remember { mutableStateOf(false) }
        var showUsbGuide by remember { mutableStateOf(false) }
        var showDevicePicker by remember { mutableStateOf(false) }

        var padViewRef by remember { mutableStateOf<FullScreenPadView?>(null) }
        var deliveryStats by remember { mutableStateOf(LatencyStatsSnapshot()) }
        var handoffStats by remember { mutableStateOf(LatencyStatsSnapshot()) }
        var nowMonoNs by remember { mutableLongStateOf(0L) }

        LaunchedEffect(debugOverlay, padViewRef) {
            while (true) {
                nowMonoNs = NativeMidiBridge.nativeNowMonotonicNs()
                if (debugOverlay) {
                    padViewRef?.let { pv ->
                        deliveryStats = pv.readDeliveryMsStats()
                        handoffStats = pv.readHandoffUsStats()
                    }
                }
                delay(80L) // ~12.5 Hz non-hot-path UI refresh
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(BgBlack)
        ) {
            Phase0TopBar(
                status = status,
                activeDevice = activeDevice,
                telemetry = telemetry,
                nowMonoNs = nowMonoNs,
                onStatusClick = {
                    if (status == LinkStatus.CABLE_NOT_MIDI || status == LinkStatus.NO_DEVICE) {
                        showUsbGuide = true
                    } else {
                        showDevicePicker = true
                    }
                },
                onDevicesClick = { showDevicePicker = true },
                onPanicClick = {
                    padViewRef?.releaseVisualAndNotesOnInterrupt()
                    transport.panic()
                },
                onSettingsClick = { showSettings = true }
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(BgBlack)
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        FullScreenPadView(ctx).also { view ->
                            view.unbufferedDispatchEnabled = unbuffered
                            padViewRef = view
                            onPadViewReady(view)
                        }
                    },
                    update = { view ->
                        view.unbufferedDispatchEnabled = unbuffered
                    }
                )

                if (debugOverlay) {
                    LatencyOverlayCard(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(24.dp),
                        sendPath = sendPath,
                        unbuffered = unbuffered,
                        delivery = deliveryStats,
                        handoff = handoffStats,
                        telemetry = telemetry
                    )
                }
            }
        }

        if (showUsbGuide) {
            UsbGuideDialog(
                status = status,
                onRescan = { transport.rescan() },
                onOpenPicker = {
                    showUsbGuide = false
                    showDevicePicker = true
                },
                onDismiss = { showUsbGuide = false }
            )
        }

        if (showDevicePicker) {
            DevicePickerDialog(
                devices = devices,
                activeDeviceId = activeDevice?.id,
                onPick = { dev ->
                    transport.selectDevice(dev.id)
                    showDevicePicker = false
                },
                onRescan = { transport.rescan() },
                onOpenUsbGuide = {
                    showDevicePicker = false
                    showUsbGuide = true
                },
                onDismiss = { showDevicePicker = false }
            )
        }

        if (showSettings) {
            Phase0SettingsDialog(
                status = status,
                activeDevice = activeDevice,
                sendPath = sendPath,
                unbuffered = unbuffered,
                debugOverlay = debugOverlay,
                telemetry = telemetry,
                onSendPathChange = { path ->
                    sendPath = path
                    transport.setSendPath(path)
                },
                onUnbufferedChange = { en ->
                    unbuffered = en
                    onUnbufferedChanged(en)
                },
                onDebugOverlayChange = { en ->
                    debugOverlay = en
                    onDebugOverlayChanged(en)
                },
                onResetStats = {
                    padViewRef?.resetLatencyStats()
                    NativeMidiBridge.nativeResetStats()
                    deliveryStats = LatencyStatsSnapshot()
                    handoffStats = LatencyStatsSnapshot()
                },
                onOpenDevicePicker = {
                    showSettings = false
                    showDevicePicker = true
                },
                onOpenUsbGuide = {
                    showSettings = false
                    showUsbGuide = true
                },
                onDismiss = { showSettings = false }
            )
        }
    }
}

@Composable
private fun Phase0TopBar(
    status: LinkStatus,
    activeDevice: MidiDeviceDescriptor?,
    telemetry: EngineTelemetry,
    nowMonoNs: Long,
    onStatusClick: () -> Unit,
    onDevicesClick: () -> Unit,
    onPanicClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    val (accent, bg) = when (status) {
        LinkStatus.NO_DEVICE -> GreyAccent to CardDark
        LinkStatus.CABLE_NOT_MIDI -> AmberAccent to Color(0xFF221808)
        LinkStatus.USB_CONNECTED -> GreenAccent to Color(0xFF08160E)
        LinkStatus.BLE_CONNECTED -> BlueAccent to Color(0xFF0A1626)
        LinkStatus.WIFI_CONNECTED -> BlueAccent to Color(0xFF0A1626)
        LinkStatus.STALLED -> RedAccent to Color(0xFF240C0B)
    }

    val txLit = telemetry.lastTxNs > 0L && nowMonoNs > telemetry.lastTxNs && (nowMonoNs - telemetry.lastTxNs) < 150_000_000L
    val rxLit = telemetry.lastRxNs > 0L && nowMonoNs > telemetry.lastRxNs && (nowMonoNs - telemetry.lastRxNs) < 150_000_000L

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(BgBlack)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .height(44.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(bg)
                .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
                .clickable(onClick = onStatusClick)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Column {
                Text(
                    text = status.label,
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                if (activeDevice != null) {
                    Text(
                        text = activeDevice.name,
                        color = TextMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text("TX", color = TextMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (txLit) GreenAccent else Color(0xFF2B3A31))
            )
            Text("RX", color = TextMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (rxLit) AmberAccent else Color(0xFF2B3A31))
            )
        }

        Surface(
            color = CardDark,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, BorderDark)
        ) {
            Text(
                text = "PHASE 0 · LINK GATE",
                color = TextMuted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        Surface(
            color = CardDark,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, BorderDark)
        ) {
            val bpmText = if (telemetry.bpmTenths > 0) {
                "${telemetry.bpmTenths / 10}.${telemetry.bpmTenths % 10}"
            } else {
                "--.-"
            }
            Text(
                text = "$bpmText BPM",
                color = TextPrimary,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp)
            )
        }

        OutlinedButton(
            onClick = onDevicesClick,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, BorderDark),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = CardDark, contentColor = TextPrimary),
            modifier = Modifier.height(48.dp)
        ) {
            Text("DEVICES", fontWeight = FontWeight.Bold)
        }

        OutlinedButton(
            onClick = onPanicClick,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, RedAccent),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFF160807), contentColor = RedAccent),
            modifier = Modifier.height(48.dp)
        ) {
            Text("PANIC", fontWeight = FontWeight.Bold)
        }

        OutlinedButton(
            onClick = onSettingsClick,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, BorderDark),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = CardDark, contentColor = TextPrimary),
            modifier = Modifier.height(48.dp)
        ) {
            Text("SETTINGS", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun LatencyOverlayCard(
    modifier: Modifier,
    sendPath: SendPath,
    unbuffered: Boolean,
    delivery: LatencyStatsSnapshot,
    handoff: LatencyStatsSnapshot,
    telemetry: EngineTelemetry
) {
    Surface(
        modifier = modifier,
        color = Color(0xE00B0B0E),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, BorderDark)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "LATENCY OVERLAY · ${sendPath.label} · UNBUF=${if (unbuffered) "ON" else "OFF"}",
                color = BlueAccent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = "Delivery (ms): min=${delivery.minValue} avg=${delivery.avgValue} max=${delivery.maxValue} (n=${delivery.sampleCount})",
                color = TextPrimary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = "Touch->JNI (us): min=${handoff.minValue} avg=${handoff.avgValue} max=${handoff.maxValue}",
                color = TextPrimary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = "AMidi Write (us): min=${telemetry.amidiWriteUs.minValue} avg=${telemetry.amidiWriteUs.avgValue} max=${telemetry.amidiWriteUs.maxValue}",
                color = TextPrimary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = "Enqueue->End (us): min=${telemetry.totalQueueToSendUs.minValue} avg=${telemetry.totalQueueToSendUs.avgValue} max=${telemetry.totalQueueToSendUs.maxValue}",
                color = TextMuted,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = "TX=${telemetry.txCount} RX=${telemetry.rxCount} STALLS=${telemetry.stallCount} DROPS=${telemetry.droppedNonNoteCount}",
                color = if (telemetry.stallCount > 0) RedAccent else GreenAccent,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun UsbGuideDialog(
    status: LinkStatus,
    onRescan: () -> Unit,
    onOpenPicker: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = PanelDark,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, BorderDark)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "ENABLE USB MIDI ON ANDROID",
                    color = AmberAccent,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Current status: ${status.label}",
                    color = TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp
                )
                Text("1. Plug a USB-C data cable directly from the tablet into your PC.", color = TextPrimary, fontSize = 15.sp)
                Text("2. Pull down the tablet notification shade, tap the USB charging/transfer entry, and choose MIDI.", color = TextPrimary, fontSize = 15.sp)
                Text("3. If MIDI is not shown in the shade, open Settings -> Developer options -> Default USB configuration -> MIDI.", color = TextMuted, fontSize = 14.sp)
                Text("4. In REAPER: Preferences -> Audio -> MIDI Devices -> enable input for \"MIDI function\" (leave Control unchecked until CC mapping).", color = TextPrimary, fontSize = 15.sp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onOpenPicker) { Text("DEVICE PICKER", color = TextMuted) }
                    TextButton(onClick = onRescan) { Text("RESCAN USB", color = BlueAccent) }
                    TextButton(onClick = onDismiss) { Text("CLOSE", color = TextPrimary) }
                }
            }
        }
    }
}

@Composable
private fun DevicePickerDialog(
    devices: List<MidiDeviceDescriptor>,
    activeDeviceId: Int?,
    onPick: (MidiDeviceDescriptor) -> Unit,
    onRescan: () -> Unit,
    onOpenUsbGuide: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = PanelDark,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, BorderDark)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "MIDI OUTPUT DEVICES",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                val sendable = devices.filter { it.inputPortCount > 0 }
                if (sendable.isEmpty()) {
                    Text(
                        text = "No writable MIDI ports detected yet.",
                        color = AmberAccent,
                        fontSize = 14.sp
                    )
                } else {
                    sendable.forEach { dev ->
                        val isSelected = dev.id == activeDeviceId
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(dev) },
                            color = if (isSelected) Color(0xFF0A1626) else CardDark,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (isSelected) BlueAccent else BorderDark)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = dev.name + if (dev.isPeripheralPreferred) " [Peripheral]" else "",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    text = "inPorts=${dev.inputPortCount} outPorts=${dev.outputPortCount} · ${dev.product}",
                                    color = TextMuted,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onOpenUsbGuide) { Text("USB GUIDE", color = AmberAccent) }
                    TextButton(onClick = onRescan) { Text("RESCAN", color = BlueAccent) }
                    TextButton(onClick = onDismiss) { Text("CLOSE", color = TextPrimary) }
                }
            }
        }
    }
}

@Composable
private fun Phase0SettingsDialog(
    status: LinkStatus,
    activeDevice: MidiDeviceDescriptor?,
    sendPath: SendPath,
    unbuffered: Boolean,
    debugOverlay: Boolean,
    telemetry: EngineTelemetry,
    onSendPathChange: (SendPath) -> Unit,
    onUnbufferedChange: (Boolean) -> Unit,
    onDebugOverlayChange: (Boolean) -> Unit,
    onResetStats: () -> Unit,
    onOpenDevicePicker: () -> Unit,
    onOpenUsbGuide: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = PanelDark,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, BorderDark)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "PHASE 0 · SETTINGS",
                    color = TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Link: ${status.label} (${activeDevice?.name ?: "none"})",
                    color = TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp
                )

                HorizontalDivider(color = BorderDark)

                SettingToggleRow(
                    title = "Send Path",
                    subtitle = "QUEUED uses SPSC ring + audio-prio thread; DIRECT calls AMidi from touch",
                    leftLabel = "QUEUED",
                    rightLabel = "DIRECT",
                    leftSelected = sendPath == SendPath.QUEUED,
                    onLeft = { onSendPathChange(SendPath.QUEUED) },
                    onRight = { onSendPathChange(SendPath.DIRECT) }
                )

                SettingToggleRow(
                    title = "Unbuffered Touch Dispatch",
                    subtitle = "Calls requestUnbufferedDispatch(event) on ACTION_DOWN",
                    leftLabel = "ON",
                    rightLabel = "OFF",
                    leftSelected = unbuffered,
                    onLeft = { onUnbufferedChange(true) },
                    onRight = { onUnbufferedChange(false) }
                )

                SettingToggleRow(
                    title = "Debug Latency Overlay",
                    subtitle = "Show delivery delay and AMidi write min/avg/max on surface",
                    leftLabel = "ON",
                    rightLabel = "OFF",
                    leftSelected = debugOverlay,
                    onLeft = { onDebugOverlayChange(true) },
                    onRight = { onDebugOverlayChange(false) }
                )

                Text(
                    text = "Stats: TX=${telemetry.txCount} RX=${telemetry.rxCount} Stalls=${telemetry.stallCount}",
                    color = TextMuted,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = onOpenDevicePicker, modifier = Modifier.height(48.dp)) {
                        Text("PICK DEVICE")
                    }
                    OutlinedButton(onClick = onOpenUsbGuide, modifier = Modifier.height(48.dp)) {
                        Text("USB GUIDE")
                    }
                    OutlinedButton(onClick = onResetStats, modifier = Modifier.height(48.dp)) {
                        Text("RESET STATS")
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                        Text("DONE")
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    leftLabel: String,
    rightLabel: String,
    leftSelected: Boolean,
    onLeft: () -> Unit,
    onRight: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(subtitle, color = TextMuted, fontSize = 12.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SegmentButton(text = leftLabel, selected = leftSelected, onClick = onLeft)
            SegmentButton(text = rightLabel, selected = !leftSelected, onClick = onRight)
        }
    }
}

@Composable
private fun SegmentButton(text: String, selected: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (selected) BlueAccent else BorderDark),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) Color(0xFF0A1626) else CardDark,
            contentColor = if (selected) BlueAccent else TextMuted
        ),
        modifier = Modifier.height(48.dp)
    ) {
        Text(text, fontWeight = FontWeight.Bold)
    }
}
