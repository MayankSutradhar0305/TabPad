package com.tabpad.midi.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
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
import com.tabpad.core.ContactCalibrationMath
import com.tabpad.core.EngineTelemetry
import com.tabpad.core.MidiEncoder
import com.tabpad.core.MidiMonitorMessage
import com.tabpad.midi.BleScanCandidate
import com.tabpad.midi.NativeMidiBridge
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private class TouchSamplePadView(context: Context) : View(context) {
    var onSample: ((touchMajorPx: Float, deliveryMs: Long) -> Unit)? = null
    private val paintBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF14141A.toInt() }
    private val paintBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF4096FF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val rect = RectF()

    init {
        isClickable = true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        rect.set(4f, 4f, (w - 4f).coerceAtLeast(10f), (h - 4f).coerceAtLeast(10f))
    }

    override fun performClick(): Boolean = super.performClick()

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val delivery = (SystemClock.uptimeMillis() - event.eventTime).coerceAtLeast(0L)
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            requestUnbufferedDispatch(event)
            onSample?.invoke(event.getTouchMajor(0), delivery)
            return true
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRoundRect(rect, 18f, 18f, paintBg)
        canvas.drawRoundRect(rect, 18f, 18f, paintBorder)
    }
}

@Composable
fun ContactCalibrationDialog(
    currentSoftPx: Float,
    currentHardPx: Float,
    onApplyCalibration: (softPx: Float, hardPx: Float) -> Unit,
    onDismiss: () -> Unit
) {
    val softSamples = remember { mutableStateListOf<Float>() }
    val hardSamples = remember { mutableStateListOf<Float>() }
    var stage by remember { mutableIntStateOf(0) } // 0=soft, 1=hard, 2=done

    Dialog(onDismissRequest = onDismiss) {
        Surface(color = TabPadColors.PanelDark, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, TabPadColors.BorderDark)) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("CONTACT-SIZE VELOCITY CALIBRATION", color = TabPadColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "Current curve: soft=${currentSoftPx.toInt()} px · hard=${currentHardPx.toInt()} px",
                    color = TabPadColors.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                )

                val statusText = when (stage) {
                    0 -> "STEP 1: Tap LIGHTLY 20 times inside the pad (${softSamples.size}/20)"
                    1 -> "STEP 2: Tap FIRMLY 20 times inside the pad (${hardSamples.size}/20)"
                    else -> {
                        val (s, h) = ContactCalibrationMath.deriveBounds(softSamples, hardSamples)
                        "CALIBRATED: soft=${s.toInt()} px · hard=${h.toInt()} px"
                    }
                }
                Text(
                    text = statusText,
                    color = if (stage == 2) TabPadColors.GreenAccent else TabPadColors.AmberAccent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )

                Box(modifier = Modifier.fillMaxWidth().height(170.dp)) {
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().height(170.dp),
                        factory = { ctx ->
                            TouchSamplePadView(ctx).apply {
                                onSample = { major, _ ->
                                    if (stage == 0 && softSamples.size < 20) {
                                        softSamples.add(major)
                                        if (softSamples.size >= 20) stage = 1
                                    } else if (stage == 1 && hardSamples.size < 20) {
                                        hardSamples.add(major)
                                        if (hardSamples.size >= 20) stage = 2
                                    }
                                }
                            }
                        }
                    )
                    Text(
                        text = if (stage < 2) "TAP HERE" else "READY TO SAVE",
                        color = TabPadColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = {
                        softSamples.clear()
                        hardSamples.clear()
                        stage = 0
                    }) { Text("RESTART", color = TabPadColors.TextMuted) }
                    TextButton(onClick = onDismiss) { Text("CANCEL", color = TabPadColors.TextMuted) }
                    if (stage == 2) {
                        val (s, h) = ContactCalibrationMath.deriveBounds(softSamples, hardSamples)
                        TextButton(onClick = {
                            onApplyCalibration(s, h)
                            onDismiss()
                        }) { Text("SAVE CURVE", color = TabPadColors.GreenAccent, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}

@Composable
fun BlePairingDialog(
    hasPermissions: Boolean,
    bluetoothEnabled: Boolean,
    candidates: List<BleScanCandidate>,
    scanStatus: String,
    onRequestPermissions: () -> Unit,
    onStartScan: () -> Unit,
    onConnectCandidate: (BleScanCandidate) -> Unit,
    onSwitchBackToUsb: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(color = TabPadColors.PanelDark, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, TabPadColors.BorderDark)) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("BLUETOOTH LE MIDI PAIRING", color = TabPadColors.BlueAccent, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text(scanStatus, color = TabPadColors.TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 12.sp)

                if (!hasPermissions) {
                    Text("Bluetooth scan permission is required on Android.", color = TabPadColors.AmberAccent, fontSize = 14.sp)
                } else if (!bluetoothEnabled) {
                    Text("Bluetooth adapter is OFF. Enable Bluetooth in tablet quick settings.", color = TabPadColors.AmberAccent, fontSize = 14.sp)
                }

                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(210.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(candidates) { dev ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable { onConnectCandidate(dev) },
                            color = TabPadColors.CardDark,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, TabPadColors.BorderDark)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(dev.name, color = TabPadColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text(dev.address, color = TabPadColors.TextMuted, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onSwitchBackToUsb) { Text("USE USB", color = TabPadColors.TextMuted) }
                    if (!hasPermissions) {
                        TextButton(onClick = onRequestPermissions) { Text("GRANT PERM", color = TabPadColors.AmberAccent) }
                    } else {
                        TextButton(onClick = onStartScan) { Text("SCAN BLE MIDI", color = TabPadColors.BlueAccent) }
                    }
                    TextButton(onClick = onDismiss) { Text("CLOSE", color = TabPadColors.TextPrimary) }
                }
            }
        }
    }
}

@Composable
fun MidiMonitorDialog(
    onDismiss: () -> Unit
) {
    var monitorOn by remember { mutableStateOf(true) }
    var filterMode by remember { mutableIntStateOf(0) } // 0=ALL, 1=OUT, 2=IN
    var entries by remember { mutableStateOf<List<MidiMonitorMessage>>(emptyList()) }
    val rawPairs = remember { LongArray(512) }

    DisposableEffect(monitorOn) {
        NativeMidiBridge.nativeSetMonitorEnabled(monitorOn)
        onDispose {
            NativeMidiBridge.nativeSetMonitorEnabled(false)
        }
    }

    LaunchedEffect(monitorOn) {
        while (isActive) {
            val count = NativeMidiBridge.nativeReadMonitorEntries(rawPairs, 200)
            val list = ArrayList<MidiMonitorMessage>(count)
            for (i in (count - 1) downTo 0) {
                val meta = rawPairs[i * 2]
                val ts = rawPairs[i * 2 + 1]
                val isRx = meta < 0L
                val len = ((meta ushr 56) and 0x7L).toInt()
                val seq = ((meta ushr 24) and 0xFFFFFFFFL).toInt()
                val b0 = ((meta ushr 16) and 0xFFL).toInt()
                val b1 = ((meta ushr 8) and 0xFFL).toInt()
                val b2 = (meta and 0xFFL).toInt()
                list.add(MidiMonitorMessage(seq, isRx, len, b0, b1, b2, ts))
            }
            entries = list
            delay(100L)
        }
    }

    val filtered = entries.filter {
        when (filterMode) {
            1 -> !it.isRx
            2 -> it.isRx
            else -> true
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(color = TabPadColors.PanelDark, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, TabPadColors.BorderDark)) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("MIDI MONITOR (OFF HOT PATH)", color = TabPadColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    MonitorChip(if (monitorOn) "CAPTURE: ON" else "PAUSED", selected = monitorOn) { monitorOn = !monitorOn }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MonitorChip("ALL (${entries.size})", filterMode == 0) { filterMode = 0 }
                    MonitorChip("OUT ONLY", filterMode == 1) { filterMode = 1 }
                    MonitorChip("IN ONLY", filterMode == 2) { filterMode = 2 }
                    Spacer(modifier = Modifier.weight(1f))
                    MonitorChip("CLEAR", false) {
                        NativeMidiBridge.nativeClearMonitor()
                        entries = emptyList()
                    }
                }
                HorizontalDivider(color = TabPadColors.DividerDark)
                LazyColumn(modifier = Modifier.fillMaxWidth().height(260.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(filtered) { item ->
                        Text(
                            text = item.formatSummary(),
                            color = if (item.isRx) TabPadColors.AmberAccent else TabPadColors.GreenAccent,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("CLOSE", color = TabPadColors.TextPrimary) }
                }
            }
        }
    }
}

@Composable
fun LatencyToolDialog(
    telemetry: EngineTelemetry,
    onDismiss: () -> Unit
) {
    var pulseRunning by remember { mutableStateOf(false) }
    var pulsePeriodMs by remember { mutableIntStateOf(1000) }
    var pulseCount by remember { mutableIntStateOf(0) }
    var flashBeacon by remember { mutableStateOf(false) }
    val tapLogUs = remember { mutableStateListOf<Long>() }
    val tapDeliveryMs = remember { mutableStateListOf<Long>() }

    LaunchedEffect(pulseRunning, pulsePeriodMs) {
        while (isActive && pulseRunning) {
            flashBeacon = true
            pulseCount++
            NativeMidiBridge.nativeSubmitShortMessage(0x99, 36, 120, 3, false, 0)
            delay(80L)
            NativeMidiBridge.nativeSubmitShortMessage(0x89, 36, 0, 3, false, 0)
            flashBeacon = false
            delay((pulsePeriodMs - 80L).coerceAtLeast(100L))
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(color = TabPadColors.PanelDark, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, TabPadColors.BorderDark)) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("LATENCY & LOOPBACK TEST TOOL", color = TabPadColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)

                // Pulse Generator
                Surface(color = TabPadColors.CardDark, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, TabPadColors.BorderDark)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("1. TIMER NOTE PULSE (For REAPER Grid Recording)", color = TabPadColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            listOf(500, 1000, 2000).forEach { ms ->
                                MonitorChip("${ms}ms", pulsePeriodMs == ms) { pulsePeriodMs = ms }
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            MonitorChip(if (pulseRunning) "STOP ($pulseCount)" else "START PULSE", selected = pulseRunning) {
                                pulseRunning = !pulseRunning
                            }
                        }
                        if (pulseRunning) {
                            Text(
                                text = if (flashBeacon) ">>> NOTE 36 PULSE FIRED <<<" else "Waiting next beat...",
                                color = if (flashBeacon) TabPadColors.GreenAccent else TabPadColors.TextMuted,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                // 20-Tap Engine Benchmark
                Surface(color = TabPadColors.CardDark, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, TabPadColors.BorderDark)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("2. TAP-TEST LOGGER (Logs Touch->JNI & AMidi times)", color = TabPadColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Box(modifier = Modifier.fillMaxWidth().height(92.dp)) {
                            AndroidView(
                                modifier = Modifier.fillMaxWidth().height(92.dp),
                                factory = { ctx ->
                                    TouchSamplePadView(ctx).apply {
                                        onSample = { _, deliv ->
                                            val t0 = System.nanoTime()
                                            NativeMidiBridge.nativeSubmitShortMessage(0x99, 36, 100, 3, false, 0)
                                            val hUs = (System.nanoTime() - t0) / 1000L
                                            NativeMidiBridge.nativeSubmitShortMessage(0x89, 36, 0, 3, false, 0)
                                            tapLogUs.add(hUs)
                                            tapDeliveryMs.add(deliv)
                                            if (tapLogUs.size > 20) tapLogUs.removeAt(0)
                                            if (tapDeliveryMs.size > 20) tapDeliveryMs.removeAt(0)
                                        }
                                    }
                                }
                            )
                            Text("TAP PAD (${tapLogUs.size}/20)", color = TabPadColors.TextPrimary, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
                        }
                        if (tapLogUs.isNotEmpty()) {
                            val sortedH = tapLogUs.sorted()
                            val sortedD = tapDeliveryMs.sorted()
                            Text(
                                text = "Handoff us: min=${sortedH.first()} med=${sortedH[sortedH.size / 2]} max=${sortedH.last()}\n" +
                                    "Delivery ms: min=${sortedD.first()} med=${sortedD[sortedD.size / 2]} max=${sortedD.last()}\n" +
                                    "C++ AMidi write avg=${telemetry.amidiWriteUs.avgValue} us (stalls=${telemetry.stallCount})",
                                color = TabPadColors.GreenAccent,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = {
                        tapLogUs.clear()
                        tapDeliveryMs.clear()
                        NativeMidiBridge.nativeResetStats()
                    }) { Text("RESET", color = TabPadColors.TextMuted) }
                    TextButton(onClick = onDismiss) { Text("CLOSE", color = TabPadColors.TextPrimary) }
                }
            }
        }
    }
}

@Composable
fun ReaperWizardDialog(
    onSendTestNote: () -> Unit,
    onSendTestTransport: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(color = TabPadColors.PanelDark, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, TabPadColors.BorderDark)) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("REAPER SETUP WIZARD", color = TabPadColors.GreenAccent, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text("Step 1 · USB Link: Plug USB-C direct -> Android Notification Shade -> USB -> MIDI.", color = TabPadColors.TextPrimary, fontSize = 14.sp)
                Text("Step 2 · REAPER MIDI Inputs: Options -> Preferences -> Audio -> MIDI Devices -> Enable input for \"MIDI function\". Check \"All MIDI Inputs\". Leave \"Control\" OFF unless learning CCs/faders.", color = TabPadColors.TextPrimary, fontSize = 14.sp)
                Text("Step 3 · REAPER Clock Out: Under MIDI Outputs, enable \"MIDI function\" + check \"Send clock to this device\" for Note Repeat lock.", color = TabPadColors.TextPrimary, fontSize = 14.sp)
                Text("Step 4 · Track Arm: New Track -> Input MIDI: MIDI function -> Arm Record + Monitoring ON -> Insert VSTi -> Click TEST NOTE below.", color = TabPadColors.TextMuted, fontSize = 14.sp)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MonitorChip("SEND TEST NOTE (CH10 N36)", selected = true, onClick = onSendTestNote)
                    MonitorChip("SEND PLAY CC102", selected = false, onClick = onSendTestTransport)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("DONE", color = TabPadColors.TextPrimary) }
                }
            }
        }
    }
}

@Composable
private fun MonitorChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) TabPadColors.BlueBg else TabPadColors.ControlDark)
            .border(1.dp, if (selected) TabPadColors.BlueAccent else TabPadColors.BorderControl, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (selected) TabPadColors.BlueText else TabPadColors.TextSecondary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}
