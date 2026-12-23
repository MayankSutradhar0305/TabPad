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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tabpad.core.AppTheme
import com.tabpad.core.BankId
import com.tabpad.core.EngineTelemetry
import com.tabpad.core.LatencyStatsSnapshot
import com.tabpad.core.LinkStatus
import com.tabpad.core.LinkType
import com.tabpad.core.MidiDeviceDescriptor
import com.tabpad.core.SendPath
import com.tabpad.core.TabPadPreset
import com.tabpad.core.TempoSource
import com.tabpad.core.VelocityMode

@Composable
fun SettingsScreen(
    status: LinkStatus,
    linkType: LinkType,
    activeDevice: MidiDeviceDescriptor?,
    activePreset: TabPadPreset,
    appTheme: AppTheme,
    sendPath: SendPath,
    unbufferedDispatch: Boolean,
    debugOverlay: Boolean,
    hapticsEnabled: Boolean,
    palmRejectionEnabled: Boolean,
    palmThresholdPx: Float,
    lastPalmMajorPx: Float,
    invertPositionVelocity: Boolean,
    aftertouchMode: Int,
    contactSoftPx: Float,
    contactHardPx: Float,
    mirroredLayout: Boolean,
    fourteenBitFaders: Boolean,
    feedbackFollowEnabled: Boolean,
    padChannel: Int,
    faderChannel: Int,
    fixedVelocity: Int,
    padOctaveOffset: Int,
    canUndoPanel: Boolean,
    velocityMode: VelocityMode,
    tempoSource: TempoSource,
    bankBaseNotes: IntArray,
    deliveryStats: LatencyStatsSnapshot,
    handoffStats: LatencyStatsSnapshot,
    telemetry: EngineTelemetry,
    onSelectUsbLink: () -> Unit,
    onOpenBlePairing: () -> Unit,
    onOpenWifiDialog: () -> Unit,
    onThemeChange: (AppTheme) -> Unit,
    onSendPathChange: (SendPath) -> Unit,
    onUnbufferedChange: (Boolean) -> Unit,
    onDebugOverlayChange: (Boolean) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onPalmRejectionChange: (Boolean) -> Unit,
    onPalmThresholdChange: (Float) -> Unit,
    onInvertPositionChange: (Boolean) -> Unit,
    onAftertouchModeChange: (Int) -> Unit,
    onMirroredLayoutChange: (Boolean) -> Unit,
    onFourteenBitFadersChange: (Boolean) -> Unit,
    onFeedbackFollowChange: (Boolean) -> Unit,
    onOpenContactCalibration: () -> Unit,
    onPadChannelChange: (Int) -> Unit,
    onFaderChannelChange: (Int) -> Unit,
    onFixedVelocityChange: (Int) -> Unit,
    onShiftPanelOctave: (Int) -> Unit,
    onUndoPanelEdit: () -> Unit,
    onResetPanelDefaults: () -> Unit,
    onVelocityModeChange: (VelocityMode) -> Unit,
    onTempoSourceChange: (TempoSource) -> Unit,
    onBankBaseNoteChange: (BankId, Int) -> Unit,
    onOpenPresets: () -> Unit,
    onExportLayout: () -> Unit,
    onImportLayout: () -> Unit,
    onOpenMidiMonitor: () -> Unit,
    onOpenLatencyTool: () -> Unit,
    onOpenReaperWizard: () -> Unit,
    onOpenDevicePicker: () -> Unit,
    onRescanUsb: () -> Unit,
    onResetLatencyStats: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(TabPadColors.BgBlack)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Column 1: Connection, Link Type, Tools & Wizard
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ConnectionCard(
                status = status,
                activeDevice = activeDevice,
                onOpenDevicePicker = onOpenDevicePicker,
                onRescanUsb = onRescanUsb
            )
            LinkTypeCard(
                linkType = linkType,
                onPickUsb = onSelectUsbLink,
                onPickBle = onOpenBlePairing,
                onPickWifi = onOpenWifiDialog
            )
            ToolsCard(
                onOpenMidiMonitor = onOpenMidiMonitor,
                onOpenLatencyTool = onOpenLatencyTool,
                onOpenReaperWizard = onOpenReaperWizard
            )
        }

        // Column 2: Touch and Latency + Latency Monitor
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = TabPadColors.PanelDark,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, TabPadColors.DividerDark)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "TOUCH AND LATENCY",
                        color = TabPadColors.TextMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp
                    )
                    ToggleSettingRow(
                        title = "Send path",
                        hint = "Ring buffer + sender thread vs direct AMidi",
                        leftLabel = "QUEUED",
                        rightLabel = "DIRECT",
                        leftActive = sendPath == SendPath.QUEUED,
                        onLeft = { onSendPathChange(SendPath.QUEUED) },
                        onRight = { onSendPathChange(SendPath.DIRECT) }
                    )
                    ToggleSettingRow(
                        title = "Unbuffered touch",
                        hint = "Call requestUnbufferedDispatch on down",
                        leftLabel = "ON",
                        rightLabel = "OFF",
                        leftActive = unbufferedDispatch,
                        onLeft = { onUnbufferedChange(true) },
                        onRight = { onUnbufferedChange(false) }
                    )
                    ToggleSettingRow(
                        title = "Debug overlay",
                        hint = "Show live min/avg/max timing on PADS",
                        leftLabel = "ON",
                        rightLabel = "OFF",
                        leftActive = debugOverlay,
                        onLeft = { onDebugOverlayChange(true) },
                        onRight = { onDebugOverlayChange(false) }
                    )
                    ToggleSettingRow(
                        title = "Haptics",
                        hint = "Off by default",
                        leftLabel = "OFF",
                        rightLabel = "LIGHT",
                        leftActive = !hapticsEnabled,
                        onLeft = { onHapticsChange(false) },
                        onRight = { onHapticsChange(true) }
                    )
                    ToggleSettingRow(
                        title = "Invert Pos Velocity",
                        hint = "Bottom loud vs top loud in Position mode",
                        leftLabel = "OFF",
                        rightLabel = "ON",
                        leftActive = !invertPositionVelocity,
                        onLeft = { onInvertPositionChange(false) },
                        onRight = { onInvertPositionChange(true) }
                    )
                    HorizontalDivider(color = Color(0xFF1A1A20))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Aftertouch mode", color = TabPadColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("S Pen / pressure sweep on held pads/keys", color = TabPadColors.TextMuted, fontSize = 12.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            SettingsChip("OFF", aftertouchMode == 0, { onAftertouchModeChange(0) })
                            SettingsChip("POLY", aftertouchMode == 1, { onAftertouchModeChange(1) })
                            SettingsChip("CHAN", aftertouchMode == 2, { onAftertouchModeChange(2) })
                        }
                    }
                    HorizontalDivider(color = Color(0xFF1A1A20))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Contact size curve", color = TabPadColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("Soft=${contactSoftPx.toInt()}px · Hard=${contactHardPx.toInt()}px", color = TabPadColors.TextMuted, fontSize = 12.sp)
                        }
                        SettingsChip("CALIBRATE", selected = false, onClick = onOpenContactCalibration)
                    }
                    ToggleSettingRow(
                        title = "Palm rejection",
                        hint = "Ignore touches > ${palmThresholdPx.toInt()} px (last=${lastPalmMajorPx.toInt()})",
                        leftLabel = "ON",
                        rightLabel = "OFF",
                        leftActive = palmRejectionEnabled,
                        onLeft = { onPalmRejectionChange(true) },
                        onRight = { onPalmRejectionChange(false) }
                    )
                    if (palmRejectionEnabled) {
                        Slider(
                            value = palmThresholdPx,
                            onValueChange = onPalmThresholdChange,
                            valueRange = 40f..240f,
                            colors = SliderDefaults.colors(
                                thumbColor = TabPadColors.BlueAccent,
                                activeTrackColor = TabPadColors.BlueAccent,
                                inactiveTrackColor = TabPadColors.BorderDark
                            )
                        )
                    }
                }
            }

            LatencyMonitorCard(
                deliveryStats = deliveryStats,
                handoffStats = handoffStats,
                telemetry = telemetry,
                onResetStats = onResetLatencyStats
            )
        }

        // Column 3: MIDI Map, Presets & Controllers
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = TabPadColors.PanelDark,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, TabPadColors.DividerDark)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "MIDI MAP & PRESETS",
                        color = TabPadColors.TextMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp
                    )
                    StepperSettingRow(
                        title = "Panel octave",
                        hint = "Shifts all 64 pads & Keys by ±12 semitones",
                        valueText = if (padOctaveOffset > 0) "+$padOctaveOffset" else "$padOctaveOffset",
                        onMinus = { onShiftPanelOctave(-1) },
                        onPlus = { onShiftPanelOctave(1) }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SettingsChip(
                            text = "UNDO LAST EDIT",
                            selected = canUndoPanel,
                            enabled = canUndoPanel,
                            onClick = onUndoPanelEdit,
                            modifier = Modifier.weight(1f)
                        )
                        SettingsChip(
                            text = "RESET TO DEFAULT",
                            selected = false,
                            onClick = onResetPanelDefaults,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    StepperSettingRow(
                        title = "Pad channel",
                        hint = "Drums default to channel 10",
                        valueText = "$padChannel",
                        onMinus = { onPadChannelChange((padChannel - 1).coerceAtLeast(1)) },
                        onPlus = { onPadChannelChange((padChannel + 1).coerceAtMost(16)) }
                    )
                    StepperSettingRow(
                        title = "Fader / Keys / XY Ch",
                        hint = "Mute, Solo, Arm fixed on Ch 2, 3, 4",
                        valueText = "$faderChannel",
                        onMinus = { onFaderChannelChange((faderChannel - 1).coerceAtLeast(1)) },
                        onPlus = { onFaderChannelChange((faderChannel + 1).coerceAtMost(16)) }
                    )
                    StepperSettingRow(
                        title = "Fixed velocity",
                        hint = "Velocity sent in FIXED mode",
                        valueText = "$fixedVelocity",
                        onMinus = { onFixedVelocityChange((fixedVelocity - 5).coerceAtLeast(1)) },
                        onPlus = { onFixedVelocityChange((fixedVelocity + 5).coerceAtMost(127)) }
                    )
                    BankId.entries.forEach { bank ->
                        val base = bankBaseNotes[bank.index]
                        StepperSettingRow(
                            title = "Bank ${bank.letter} base note",
                            hint = "Range $base..${(base + 15).coerceAtMost(127)}",
                            valueText = "$base",
                            onMinus = { onBankBaseNoteChange(bank, (base - 1).coerceAtLeast(0)) },
                            onPlus = { onBankBaseNoteChange(bank, (base + 1).coerceAtMost(112)) }
                        )
                    }
                    HorizontalDivider(color = TabPadColors.DividerDark)
                    Text("Tempo Source", color = TabPadColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TempoSource.entries.forEach { src ->
                            SettingsChip(
                                text = src.label,
                                selected = tempoSource == src,
                                onClick = { onTempoSourceChange(src) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    HorizontalDivider(color = TabPadColors.DividerDark)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Preset: ${activePreset.name}", color = TabPadColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text("JSON saved in app storage", color = TabPadColors.TextMuted, fontSize = 12.sp)
                        }
                        SettingsChip(text = "MANAGE PRESETS", selected = true, onClick = onOpenPresets)
                    }
                    HorizontalDivider(color = TabPadColors.DividerDark)
                    Text("Default Velocity Mode", color = TabPadColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(VelocityMode.FIXED, VelocityMode.FULL_LEVEL, VelocityMode.POSITION).forEach { mode ->
                            SettingsChip(
                                text = mode.chipLabel,
                                selected = velocityMode == mode,
                                onClick = { onVelocityModeChange(mode) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(VelocityMode.CONTACT_SIZE, VelocityMode.S_PEN_PRESSURE, VelocityMode.SIXTEEN_LEVELS).forEach { mode ->
                            SettingsChip(
                                text = mode.chipLabel,
                                selected = velocityMode == mode,
                                onClick = { onVelocityModeChange(mode) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Surface(
                color = TabPadColors.PanelDark,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, TabPadColors.DividerDark)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "STAGE POLISH, LAYOUT & THEME",
                        color = TabPadColors.TextMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp
                    )
                    ToggleSettingRow(
                        title = "Mirrored layout",
                        hint = "Left-handed layout swap for PADS, KEYS, XY",
                        leftLabel = "STD",
                        rightLabel = "MIRROR",
                        leftActive = !mirroredLayout,
                        onLeft = { onMirroredLayoutChange(false) },
                        onRight = { onMirroredLayoutChange(true) }
                    )
                    ToggleSettingRow(
                        title = "Fader precision",
                        hint = "Standard 7-bit or paired MSB/LSB 14-bit CCs",
                        leftLabel = "7-BIT",
                        rightLabel = "14-BIT",
                        leftActive = !fourteenBitFaders,
                        onLeft = { onFourteenBitFadersChange(false) },
                        onRight = { onFourteenBitFadersChange(true) }
                    )
                    ToggleSettingRow(
                        title = "REAPER LED feedback",
                        hint = "Light pads, transport & faders from DAW input",
                        leftLabel = "ON",
                        rightLabel = "OFF",
                        leftActive = feedbackFollowEnabled,
                        onLeft = { onFeedbackFollowChange(true) },
                        onRight = { onFeedbackFollowChange(false) }
                    )
                    HorizontalDivider(color = TabPadColors.DividerDark)
                    Text("Color Theme", color = TabPadColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    AppTheme.entries.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            pair.forEach { t ->
                                SettingsChip(
                                    text = t.label,
                                    selected = appTheme == t,
                                    onClick = { onThemeChange(t) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = TabPadColors.DividerDark)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SettingsChip("EXPORT LAYOUT", false, onExportLayout, Modifier.weight(1f))
                        SettingsChip("IMPORT LAYOUT", false, onImportLayout, Modifier.weight(1f))
                    }
                }
            }

            Surface(
                color = TabPadColors.PanelDark,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, TabPadColors.DividerDark)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "CONTROLLERS",
                        color = TabPadColors.TextMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp
                    )
                    Text(
                        "Faders CC 20-27 · XY CC 74 / 71 · Mod CC 1\nTransport CC 102-110 · Panic CC 120 + CC 123",
                        color = TabPadColors.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun ConnectionCard(
    status: LinkStatus,
    activeDevice: MidiDeviceDescriptor?,
    onOpenDevicePicker: () -> Unit,
    onRescanUsb: () -> Unit
) {
    val (accent, bg, border) = when (status) {
        LinkStatus.USB_CONNECTED -> Triple(TabPadColors.GreenAccent, TabPadColors.GreenBg, TabPadColors.GreenBorder)
        LinkStatus.BLE_CONNECTED, LinkStatus.WIFI_CONNECTED -> Triple(TabPadColors.BlueAccent, TabPadColors.BlueBg, TabPadColors.BlueAccent)
        LinkStatus.CABLE_NOT_MIDI -> Triple(TabPadColors.AmberAccent, TabPadColors.AmberBg, TabPadColors.AmberAccent.copy(alpha = 0.5f))
        LinkStatus.STALLED -> Triple(TabPadColors.RedAccent, TabPadColors.PanicBg, TabPadColors.PanicBorder)
        else -> Triple(TabPadColors.GreyAccent, TabPadColors.PanelDark, TabPadColors.BorderDark)
    }

    Surface(
        color = bg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, border)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("CONNECTION", color = TabPadColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(accent))
                Text(status.label.uppercase(), color = TabPadColors.TextPrimary, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                text = "Port: ${activeDevice?.name ?: "No active MIDI output port"}",
                color = TabPadColors.TextMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsChip(text = "PICK DEVICE", selected = false, onClick = onOpenDevicePicker)
                SettingsChip(text = "RESCAN USB", selected = false, onClick = onRescanUsb)
            }
        }
    }
}

@Composable
private fun LinkTypeCard(
    linkType: LinkType,
    onPickUsb: () -> Unit,
    onPickBle: () -> Unit,
    onPickWifi: () -> Unit
) {
    Surface(
        color = TabPadColors.PanelDark,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, TabPadColors.DividerDark)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("LINK TYPE", color = TabPadColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            LinkChoiceTile(
                title = "USB MIDI",
                subtitle = "Tablet in peripheral mode. Lowest latency.",
                selected = linkType == LinkType.USB,
                onClick = onPickUsb
            )
            LinkChoiceTile(
                title = "BLUETOOTH MIDI",
                subtitle = "BLE MIDI wireless via native AMidi device.",
                selected = linkType == LinkType.BLE,
                onClick = onPickBle
            )
            LinkChoiceTile(
                title = "WI-FI MIDI (RTP-MIDI)",
                subtitle = "RFC 6295 wireless UDP to rtpMIDI / REAPER.",
                selected = linkType == LinkType.WIFI,
                onClick = onPickWifi
            )
        }
    }
}

@Composable
private fun LinkChoiceTile(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) TabPadColors.BlueBg else TabPadColors.ControlDark,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (selected) TabPadColors.BlueAccent else TabPadColors.BorderDark),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, color = if (selected) Color.White else TabPadColors.TextSecondary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(subtitle, color = TabPadColors.TextMuted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun ToolsCard(
    onOpenMidiMonitor: () -> Unit,
    onOpenLatencyTool: () -> Unit,
    onOpenReaperWizard: () -> Unit
) {
    Surface(
        color = TabPadColors.PanelDark,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, TabPadColors.DividerDark)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("DIAGNOSTICS & WIZARD", color = TabPadColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SettingsChip("MIDI MONITOR", false, onOpenMidiMonitor, Modifier.weight(1f))
                SettingsChip("LATENCY TOOL", false, onOpenLatencyTool, Modifier.weight(1f))
            }
            SettingsChip("OPEN REAPER SETUP WIZARD", true, onOpenReaperWizard, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun LatencyMonitorCard(
    deliveryStats: LatencyStatsSnapshot,
    handoffStats: LatencyStatsSnapshot,
    telemetry: EngineTelemetry,
    onResetStats: () -> Unit
) {
    Surface(
        color = TabPadColors.PanelDark,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, TabPadColors.DividerDark)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("LATENCY MONITOR", color = TabPadColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                SettingsChip(text = "RESET", selected = false, onClick = onResetStats)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricBox(
                    title = "Delivery delay",
                    value = if (deliveryStats.sampleCount > 0) "${deliveryStats.avgValue} ms (max ${deliveryStats.maxValue})" else "-- ms",
                    modifier = Modifier.weight(1f)
                )
                MetricBox(
                    title = "AMidi write",
                    value = if (telemetry.amidiWriteUs.sampleCount > 0) "${telemetry.amidiWriteUs.avgValue} us (max ${telemetry.amidiWriteUs.maxValue})" else "-- us",
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = "Handoff avg=${handoffStats.avgValue} us · Queue->End avg=${telemetry.totalQueueToSendUs.avgValue} us · TX=${telemetry.txCount} Stalls=${telemetry.stallCount}",
                color = TabPadColors.TextMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun MetricBox(title: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(TabPadColors.CardDark)
            .border(1.dp, TabPadColors.BorderDark, RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Text(title, color = TabPadColors.TextMuted, fontSize = 13.sp)
        Text(value, color = TabPadColors.TextPrimary, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    }
}

@Composable
private fun ToggleSettingRow(
    title: String,
    hint: String,
    leftLabel: String,
    rightLabel: String,
    leftActive: Boolean,
    onLeft: () -> Unit,
    onRight: () -> Unit
) {
    HorizontalDivider(color = Color(0xFF1A1A20))
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, color = TabPadColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(hint, color = TabPadColors.TextMuted, fontSize = 12.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SettingsChip(text = leftLabel, selected = leftActive, onClick = onLeft)
            SettingsChip(text = rightLabel, selected = !leftActive, onClick = onRight)
        }
    }
}

@Composable
private fun StepperSettingRow(
    title: String,
    hint: String,
    valueText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    HorizontalDivider(color = Color(0xFF1A1A20))
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, color = TabPadColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(hint, color = TabPadColors.TextMuted, fontSize = 12.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SettingsChip(text = "-", selected = false, onClick = onMinus)
            Text(
                text = valueText,
                color = TabPadColors.TextPrimary,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                modifier = Modifier.width(42.dp),
                textAlign = TextAlign.Center
            )
            SettingsChip(text = "+", selected = false, onClick = onPlus)
        }
    }
}

@Composable
private fun SettingsChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .alpha(if (enabled) 1f else 0.42f)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) TabPadColors.BlueBg else TabPadColors.ControlDark)
            .border(1.dp, if (selected) TabPadColors.BlueAccent else TabPadColors.BorderControl, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) TabPadColors.BlueText else TabPadColors.TextSecondary,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}
