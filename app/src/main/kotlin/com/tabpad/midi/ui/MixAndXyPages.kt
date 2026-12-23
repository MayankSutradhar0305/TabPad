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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.tabpad.core.MidiEncoder
import com.tabpad.midi.NativeMidiBridge

@Composable
fun MixPage(
    faderChannel: Int,
    faderValues: IntArray,
    faderLabels: List<String>,
    faderExternalSyncGen: Int,
    muteStates: BooleanArray,
    soloStates: BooleanArray,
    armStates: BooleanArray,
    unbufferedDispatch: Boolean,
    fourteenBitFaders: Boolean,
    onFaderChanged: (Int, Int) -> Unit,
    onToggleMute: (Int) -> Unit,
    onToggleSolo: (Int) -> Unit,
    onToggleArm: (Int) -> Unit,
    onTransportCc: (cc: Int, pressed: Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TabPadColors.BgBlack)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Track Headers Row (aligned 8 columns matching MixerFadersView geometry)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (i in 0 until MixerFadersView.TRACK_COUNT) {
                Surface(
                    modifier = Modifier.weight(1f),
                    color = TabPadColors.PanelDark,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, TabPadColors.DividerDark)
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = faderLabels.getOrNull(i) ?: "TRACK ${i + 1}",
                            color = TabPadColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "CC ${20 + i}${if (fourteenBitFaders) "/${52 + i}" else ""} · ch$faderChannel",
                            color = TabPadColors.TextMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        // Custom View 8-Fader Bank
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    MixerFadersView(ctx).apply {
                        unbufferedDispatchEnabled = unbufferedDispatch
                        this.faderChannel = faderChannel
                        set14BitEnabled(fourteenBitFaders)
                        setFaderValues(faderValues)
                        faderListener = object : MixerFadersView.FaderListener {
                            override fun onFaderChanged(trackIndex0to7: Int, value0to127: Int) {
                                onFaderChanged(trackIndex0to7, value0to127)
                            }
                        }
                    }
                },
                update = { view ->
                    view.unbufferedDispatchEnabled = unbufferedDispatch
                    view.faderChannel = faderChannel
                    view.set14BitEnabled(fourteenBitFaders)
                    val themeChanged = view.syncThemeColors()
                    if (view.tag != faderExternalSyncGen) {
                        view.tag = faderExternalSyncGen
                        view.setFaderValues(faderValues)
                    } else if (themeChanged) {
                        view.invalidate()
                    }
                }
            )
        }

        // Mute / Solo / Arm Button Trio Row + Extra Transport CCs (107-110 for full REAPER Learn coverage)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (i in 0 until MixerFadersView.TRACK_COUNT) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    ChannelFlagButton(
                        label = "M",
                        active = muteStates[i],
                        activeColor = TabPadColors.AmberAccent,
                        activeBg = TabPadColors.AmberBg,
                        modifier = Modifier.weight(1f),
                        onClick = { onToggleMute(i) }
                    )
                    ChannelFlagButton(
                        label = "S",
                        active = soloStates[i],
                        activeColor = TabPadColors.BlueAccent,
                        activeBg = TabPadColors.BlueBg,
                        modifier = Modifier.weight(1f),
                        onClick = { onToggleSolo(i) }
                    )
                    ChannelFlagButton(
                        label = "R",
                        active = armStates[i],
                        activeColor = TabPadColors.RedAccent,
                        activeBg = TabPadColors.PanicBg,
                        modifier = Modifier.weight(1f),
                        onClick = { onToggleArm(i) }
                    )
                }
            }
        }

        // Secondary Transport Row so UNDO 107 / REDO 108 / MKR- 109 / MKR+ 110 are directly learnable in REAPER
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "DAW ACTIONS",
                color = TabPadColors.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            val extras = listOf(
                107 to "UNDO (CC107)",
                108 to "REDO (CC108)",
                109 to "PREV MKR (CC109)",
                110 to "NEXT MKR (CC110)"
            )
            extras.forEach { (cc, text) ->
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(TabPadColors.ControlDark)
                        .border(1.dp, TabPadColors.BorderControl, RoundedCornerShape(10.dp))
                        .clickable {
                            onTransportCc(cc, true)
                            onTransportCc(cc, false)
                        }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text, color = TabPadColors.TextSecondary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "M=Ch2 · S=Ch3 · R=Ch4 (CC20-27)",
                color = TabPadColors.TextMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun ChannelFlagButton(
    label: String,
    active: Boolean,
    activeColor: Color,
    activeBg: Color,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) activeBg else TabPadColors.ControlDark)
            .border(1.dp, if (active) activeColor else TabPadColors.BorderControl, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) activeColor else TabPadColors.TextSecondary,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp
        )
    }
}

@Composable
fun XyPage(
    channel1to16: Int,
    ccX: Int,
    ccY: Int,
    modCc: Int,
    xVal: Int,
    yVal: Int,
    pitchVal: Int,
    modVal: Int,
    springToCenter: Boolean,
    unbufferedDispatch: Boolean,
    mirroredLayout: Boolean,
    onXyChanged: (Int, Int) -> Unit,
    onSpringChange: (Boolean) -> Unit,
    onPitchChanged: (Int) -> Unit,
    onModChanged: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(TabPadColors.BgBlack)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!mirroredLayout) {
            XySurfaceBox(Modifier.weight(1f).fillMaxHeight(), unbufferedDispatch, channel1to16, ccX, ccY, xVal, yVal, springToCenter, onXyChanged)
            XySideControlsColumn(channel1to16, ccX, ccY, modCc, xVal, yVal, pitchVal, modVal, springToCenter, unbufferedDispatch, onSpringChange, onPitchChanged, onModChanged)
        } else {
            XySideControlsColumn(channel1to16, ccX, ccY, modCc, xVal, yVal, pitchVal, modVal, springToCenter, unbufferedDispatch, onSpringChange, onPitchChanged, onModChanged)
            XySurfaceBox(Modifier.weight(1f).fillMaxHeight(), unbufferedDispatch, channel1to16, ccX, ccY, xVal, yVal, springToCenter, onXyChanged)
        }
    }
}

@Composable
private fun XySurfaceBox(
    modifier: Modifier,
    unbufferedDispatch: Boolean,
    channel1to16: Int,
    ccX: Int,
    ccY: Int,
    xVal: Int,
    yVal: Int,
    springToCenter: Boolean,
    onXyChanged: (Int, Int) -> Unit
) {
    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                XyPadView(ctx).apply {
                    unbufferedDispatchEnabled = unbufferedDispatch
                    this.channel1to16 = clampCh(channel1to16)
                    this.ccX = ccX
                    this.ccY = ccY
                    this.springToCenter = springToCenter
                    showCornerLabels = true
                    dotColor = 0xFF4096FF.toInt()
                    syncExternalXy(xVal, yVal)
                    valueListener = object : XyPadView.ValueListener {
                        override fun onXyChanged(x7: Int, y7: Int) {
                            onXyChanged(x7, y7)
                        }
                    }
                }
            },
            update = { view ->
                view.unbufferedDispatchEnabled = unbufferedDispatch
                view.channel1to16 = clampCh(channel1to16)
                view.ccX = ccX
                view.ccY = ccY
                view.springToCenter = springToCenter
                view.syncExternalXy(xVal, yVal)
                if (view.syncThemeColors()) view.invalidate()
            }
        )
    }
}

@Composable
private fun XySideControlsColumn(
    channel1to16: Int,
    ccX: Int,
    ccY: Int,
    modCc: Int,
    xVal: Int,
    yVal: Int,
    pitchVal: Int,
    modVal: Int,
    springToCenter: Boolean,
    unbufferedDispatch: Boolean,
    onSpringChange: (Boolean) -> Unit,
    onPitchChanged: (Int) -> Unit,
    onModChanged: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(0.32f),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
            AxisCard(title = "X AXIS", meta = "CC $ccX · ch $channel1to16", value = xVal, modifier = Modifier.weight(1f))
            AxisCard(title = "Y AXIS", meta = "CC $ccY · ch $channel1to16", value = yVal, modifier = Modifier.weight(1f))

            Text("ON RELEASE", color = TabPadColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReleaseModeChip("HOLD VALUE", selected = !springToCenter, modifier = Modifier.weight(1f)) {
                    onSpringChange(false)
                }
                ReleaseModeChip("SPRING TO CENTRE", selected = springToCenter, modifier = Modifier.weight(1f)) {
                    onSpringChange(true)
                }
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("PITCH BEND", color = TabPadColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Text("PB $pitchVal", color = TabPadColors.TextMuted, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                }
                Spacer(modifier = Modifier.height(6.dp))
                AndroidView(
                    modifier = Modifier.fillMaxWidth().height(58.dp),
                    factory = { ctx ->
                        RibbonStripView(ctx).apply {
                            mode = RibbonStripView.Mode.PITCH_BEND
                            orientation = RibbonStripView.Orientation.HORIZONTAL
                            unbufferedDispatchEnabled = unbufferedDispatch
                            this.channel1to16 = channel1to16
                            accentColor = 0xFF4096FF.toInt()
                            valueListener = object : RibbonStripView.ValueListener {
                                override fun onValueChanged(rawValue: Int) {
                                    onPitchChanged(rawValue)
                                }
                            }
                        }
                    },
                    update = { view ->
                        view.unbufferedDispatchEnabled = unbufferedDispatch
                        view.channel1to16 = channel1to16
                        if (view.syncThemeColors()) view.invalidate()
                    }
                )
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("MOD WHEEL", color = TabPadColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Text("CC$modCc $modVal", color = TabPadColors.TextMuted, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                }
                Spacer(modifier = Modifier.height(6.dp))
                AndroidView(
                    modifier = Modifier.fillMaxWidth().height(58.dp),
                    factory = { ctx ->
                        RibbonStripView(ctx).apply {
                            mode = RibbonStripView.Mode.MOD_WHEEL
                            orientation = RibbonStripView.Orientation.HORIZONTAL
                            unbufferedDispatchEnabled = unbufferedDispatch
                            this.channel1to16 = channel1to16
                            this.modCc = modCc
                            accentColor = 0xFFFFB020.toInt()
                            syncExternalRawValue(modVal)
                            valueListener = object : RibbonStripView.ValueListener {
                                override fun onValueChanged(rawValue: Int) {
                                    onModChanged(rawValue)
                                }
                            }
                        }
                    },
                    update = { view ->
                        view.unbufferedDispatchEnabled = unbufferedDispatch
                        view.channel1to16 = channel1to16
                        view.modCc = modCc
                        view.syncExternalRawValue(modVal)
                        if (view.syncThemeColors()) view.invalidate()
                    }
                )
            }
        }
    }

private fun clampCh(ch: Int): Int = ch.coerceIn(1, 16)

@Composable
private fun AxisCard(title: String, meta: String, value: Int, modifier: Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = TabPadColors.PanelDark,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, TabPadColors.DividerDark)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(title, color = TabPadColors.TextMuted, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Text(meta, color = TabPadColors.TextMuted, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            }
            Text(
                text = "$value",
                color = TabPadColors.BlueAccent,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 54.sp
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF1A1A20))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth((value / 127f).coerceIn(0f, 1f))
                        .background(TabPadColors.BlueAccent)
                )
            }
        }
    }
}

@Composable
private fun ReleaseModeChip(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) TabPadColors.BlueBg else TabPadColors.ControlDark)
            .border(1.dp, if (selected) TabPadColors.BlueAccent else TabPadColors.BorderControl, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) TabPadColors.BlueText else TabPadColors.TextSecondary,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
    }
}
