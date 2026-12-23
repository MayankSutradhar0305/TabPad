package com.tabpad.midi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.tabpad.core.ChordMode
import com.tabpad.core.ScaleType
import com.tabpad.core.VelocityMode

private val ROOT_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

@Composable
fun KeysPage(
    channel1to16: Int,
    rootPitchClass: Int,
    octave: Int,
    scaleType: ScaleType,
    chordMode: ChordMode,
    holdEnabled: Boolean,
    velocityMode: VelocityMode,
    fixedVelocity: Int,
    contactSoftPx: Float,
    contactHardPx: Float,
    aftertouchMode: Int,
    unbufferedDispatch: Boolean,
    palmRejection: Boolean,
    palmThresholdPx: Float,
    hapticsEnabled: Boolean,
    mirroredLayout: Boolean,
    onRootChange: (Int) -> Unit,
    onOctaveChange: (Int) -> Unit,
    onScaleChange: (ScaleType) -> Unit,
    onChordModeChange: (ChordMode) -> Unit,
    onHoldChange: (Boolean) -> Unit,
    onViewReady: (KeysGridView?) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TabPadColors.BgBlack)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Keys Control Strip matching Keys.dc.html
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 12 Roots
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                ROOT_NAMES.forEachIndexed { idx, name ->
                    KeyChip(
                        text = name,
                        selected = rootPitchClass == idx,
                        minWidthDp = 40,
                        onClick = { onRootChange(idx) }
                    )
                }
            }

            // Scales + Chromatic
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ScaleType.entries.forEach { sc ->
                    KeyChip(
                        text = sc.label,
                        selected = scaleType == sc,
                        minWidthDp = 64,
                        onClick = { onScaleChange(sc) }
                    )
                }
            }

            // Octave - / +
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                KeyChip(text = "-", selected = false, minWidthDp = 44) {
                    onOctaveChange((octave - 1).coerceAtLeast(0))
                }
                Text(
                    text = "OCT $octave",
                    color = TabPadColors.TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                KeyChip(text = "+", selected = false, minWidthDp = 44) {
                    onOctaveChange((octave + 1).coerceAtMost(8))
                }
            }

            // Chord Mode
            KeyChip(
                text = "CHORD: ${chordMode.label}",
                selected = chordMode != ChordMode.SINGLE,
                minWidthDp = 96,
                onClick = {
                    val next = ChordMode.entries[(chordMode.ordinal + 1) % ChordMode.entries.size]
                    onChordModeChange(next)
                }
            )

            // Hold
            KeyChip(
                text = "HOLD",
                selected = holdEnabled,
                minWidthDp = 76,
                onClick = { onHoldChange(!holdEnabled) }
            )
        }

        // 8x5 KeysGridView + 2 Vertical Ribbons (PITCH & MOD), mirrored cleanly for left-handed play
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!mirroredLayout) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    KeysGridAndroidView(
                        channel1to16, rootPitchClass, octave, scaleType, chordMode, holdEnabled,
                        velocityMode, fixedVelocity, contactSoftPx, contactHardPx, aftertouchMode,
                        unbufferedDispatch, palmRejection, palmThresholdPx, hapticsEnabled, mirroredLayout, onViewReady
                    )
                }
                VerticalRibbonColumn("PITCH", RibbonStripView.Mode.PITCH_BEND, 0xFF4096FF.toInt(), unbufferedDispatch, channel1to16)
                VerticalRibbonColumn("MOD", RibbonStripView.Mode.MOD_WHEEL, 0xFFFFB020.toInt(), unbufferedDispatch, channel1to16)
            } else {
                VerticalRibbonColumn("MOD", RibbonStripView.Mode.MOD_WHEEL, 0xFFFFB020.toInt(), unbufferedDispatch, channel1to16)
                VerticalRibbonColumn("PITCH", RibbonStripView.Mode.PITCH_BEND, 0xFF4096FF.toInt(), unbufferedDispatch, channel1to16)
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    KeysGridAndroidView(
                        channel1to16, rootPitchClass, octave, scaleType, chordMode, holdEnabled,
                        velocityMode, fixedVelocity, contactSoftPx, contactHardPx, aftertouchMode,
                        unbufferedDispatch, palmRejection, palmThresholdPx, hapticsEnabled, mirroredLayout, onViewReady
                    )
                }
            }
        }
    }
}

@Composable
private fun KeysGridAndroidView(
    channel1to16: Int,
    rootPitchClass: Int,
    octave: Int,
    scaleType: ScaleType,
    chordMode: ChordMode,
    holdEnabled: Boolean,
    velocityMode: VelocityMode,
    fixedVelocity: Int,
    contactSoftPx: Float,
    contactHardPx: Float,
    aftertouchMode: Int,
    unbufferedDispatch: Boolean,
    palmRejection: Boolean,
    palmThresholdPx: Float,
    hapticsEnabled: Boolean,
    mirroredLayout: Boolean,
    onViewReady: (KeysGridView?) -> Unit
) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            KeysGridView(ctx).also { view ->
                view.applyConfiguration(
                    channel = channel1to16, root = rootPitchClass, oct = octave, scale = scaleType,
                    chord = chordMode, hold = holdEnabled, velMode = velocityMode, fixedVel = fixedVelocity,
                    softPx = contactSoftPx, hardPx = contactHardPx, aftertouch = aftertouchMode,
                    unbuffered = unbufferedDispatch, palmReject = palmRejection, palmThresh = palmThresholdPx,
                    haptics = hapticsEnabled, mirrored = mirroredLayout
                )
                onViewReady(view)
            }
        },
        update = { view ->
            view.applyConfiguration(
                channel = channel1to16, root = rootPitchClass, oct = octave, scale = scaleType,
                chord = chordMode, hold = holdEnabled, velMode = velocityMode, fixedVel = fixedVelocity,
                softPx = contactSoftPx, hardPx = contactHardPx, aftertouch = aftertouchMode,
                unbuffered = unbufferedDispatch, palmReject = palmRejection, palmThresh = palmThresholdPx,
                haptics = hapticsEnabled, mirrored = mirroredLayout
            )
        }
    )
}

@Composable
private fun VerticalRibbonColumn(
    label: String,
    stripMode: RibbonStripView.Mode,
    accent: Int,
    unbuffered: Boolean,
    channel1to16: Int
) {
    Column(modifier = Modifier.width(84.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = TabPadColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Spacer(modifier = Modifier.height(6.dp))
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                RibbonStripView(ctx).apply {
                    mode = stripMode
                    orientation = RibbonStripView.Orientation.VERTICAL
                    unbufferedDispatchEnabled = unbuffered
                    this.channel1to16 = channel1to16
                    accentColor = accent
                }
            },
            update = { view ->
                view.unbufferedDispatchEnabled = unbuffered
                view.channel1to16 = channel1to16
                if (view.syncThemeColors()) view.invalidate()
            }
        )
    }
}

@Composable
private fun KeyChip(text: String, selected: Boolean, minWidthDp: Int, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) TabPadColors.AmberBg else TabPadColors.ControlDark)
            .border(1.dp, if (selected) TabPadColors.AmberAccent else TabPadColors.BorderControl, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) TabPadColors.AmberAccent else TabPadColors.TextSecondary,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
    }
}
