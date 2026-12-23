package com.tabpad.midi.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tabpad.core.BankId
import com.tabpad.core.NoteTriggerMode
import com.tabpad.core.PadSlotConfig
import com.tabpad.core.TabPadPreset
import com.tabpad.core.TempoSource

private val PAD_SWATCH_COLORS = listOf<Long?>(
    null, // inherit bank
    0xFFFF453AL,
    0xFFFFB020L,
    0xFF20C9A8L,
    0xFF4096FFL,
    0xFFA855F7L,
    0xFFEC4899L,
    0xFFECECF1L
)

private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

private fun noteDisplay(note: Int): String {
    val n = note.coerceIn(0, 127)
    val octave = (n / 12) - 1
    return "$n (${NOTE_NAMES[n % 12]}$octave)"
}

@Composable
fun PadEditorDialog(
    initialGlobalPadIdx: Int,
    preset: TabPadPreset,
    globalPadChannel: Int,
    canUndo: Boolean,
    onActivePadChanged: (globalPadIdx: Int) -> Unit,
    onAuditionNote: (effectiveNote: Int, channel: Int) -> Unit,
    onUpdatePadSlot: (globalPadIdx: Int, PadSlotConfig) -> Unit,
    onResetSinglePad: (globalPadIdx: Int) -> Unit,
    onUndo: () -> Unit,
    onResetAllDefaults: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedGlobalIdx by remember { mutableIntStateOf(initialGlobalPadIdx.coerceIn(0, 63)) }
    val bank = BankId.fromIndex(selectedGlobalIdx / 16)
    val slotInBank = selectedGlobalIdx % 16
    val currentSlot = preset.pads[selectedGlobalIdx]
    val effectiveNote = TabPadPreset.effectivePadNote(currentSlot.note, preset.padOctaveOffset)
    val effectiveChannel = currentSlot.channel ?: globalPadChannel

    var labelDraft by remember(selectedGlobalIdx, currentSlot.label) { mutableStateOf(currentSlot.label) }
    var pianoWindowBaseNote by remember {
        mutableIntStateOf((((effectiveNote / 12) - 1).coerceIn(0, 8) * 12 + 12).coerceIn(0, 108))
    }

    LaunchedEffect(selectedGlobalIdx, effectiveNote) {
        if (effectiveNote < pianoWindowBaseNote || effectiveNote >= pianoWindowBaseNote + 24) {
            pianoWindowBaseNote = ((effectiveNote / 12) * 12).coerceIn(0, 108)
        }
    }

    fun flushLabelIfChanged() {
        val clean = labelDraft.trim()
        if (clean.isNotEmpty() && clean != currentSlot.label) {
            onUpdatePadSlot(selectedGlobalIdx, currentSlot.copy(label = clean))
        }
    }

    fun switchPad(nextGlobalIdx: Int) {
        flushLabelIfChanged()
        val clamped = nextGlobalIdx.coerceIn(0, 63)
        selectedGlobalIdx = clamped
        onActivePadChanged(clamped)
    }

    Dialog(
        onDismissRequest = {
            flushLabelIfChanged()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 980.dp),
            color = TabPadColors.PanelDark,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, TabPadColors.BorderDark)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header with active pad summary & Undo / Reset / Audition / Done
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "BANK ${bank.letter} · PAD ${slotInBank + 1} (${currentSlot.label}) -> ${noteDisplay(effectiveNote)}" +
                                if (preset.padOctaveOffset != 0) "  [PANEL OCT ${if (preset.padOctaveOffset > 0) "+" else ""}${preset.padOctaveOffset}]" else "",
                            color = TabPadColors.bankAccent(bank),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Tap any pad below to switch target, then tap a Piano Roll key to assign & preview on Ch $effectiveChannel",
                            color = TabPadColors.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        SmallDialogChip("PLAY NOTE", selected = true) {
                            onAuditionNote(effectiveNote, effectiveChannel)
                        }
                        SmallDialogChip("UNDO", enabled = canUndo, selected = canUndo) {
                            onUndo()
                        }
                        SmallDialogChip("RESET PAD") {
                            onResetSinglePad(selectedGlobalIdx)
                        }
                        SmallDialogChip("RESET ALL") {
                            onResetAllDefaults()
                        }
                        SmallDialogChip("DONE", selected = true) {
                            flushLabelIfChanged()
                            onDismiss()
                        }
                    }
                }

                HorizontalDivider(color = TabPadColors.DividerDark)

                // Quick Bank & Pad Button Selector (switch between any of 64 pads without closing)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("SELECT PAD:", color = TabPadColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    BankId.entries.forEach { b ->
                        val bankStart = b.index * 16
                        val isBank = bank == b
                        SmallDialogChip(
                            label = "BANK ${b.letter}",
                            selected = isBank,
                            accent = TabPadColors.bankAccent(b)
                        ) {
                            switchPad(bankStart + slotInBank)
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Text("PAD ${slotInBank + 1}/16", color = TabPadColors.TextMuted, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                }

                val activeBankStart = bank.index * 16
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (rowStart in listOf(8, 0)) { // Top row pads 9..16, bottom row pads 1..8
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (offset in 0 until 8) {
                                val slotIdx = rowStart + offset
                                val gIdx = activeBankStart + slotIdx
                                val slot = preset.pads[gIdx]
                                val effNote = TabPadPreset.effectivePadNote(slot.note, preset.padOctaveOffset)
                                val isSel = gIdx == selectedGlobalIdx
                                val padAccent = slot.colorArgb?.let { Color(it) } ?: TabPadColors.bankAccent(bank)
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSel) padAccent.copy(alpha = 0.24f) else TabPadColors.ControlDark)
                                        .border(
                                            width = if (isSel) 2.dp else 1.dp,
                                            color = if (isSel) padAccent else TabPadColors.BorderControl,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        .clickable {
                                            switchPad(gIdx)
                                            onAuditionNote(effNote, slot.channel ?: globalPadChannel)
                                        }
                                        .padding(horizontal = 4.dp, vertical = 3.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "${slotIdx + 1} ${slot.label}",
                                        color = if (isSel) Color.White else TabPadColors.TextPrimary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = "$effNote ${TabPadPreset.noteNameWithOctave(effNote)}",
                                        color = if (isSel) padAccent else TabPadColors.TextMuted,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = TabPadColors.DividerDark)

                // Piano Roll Octave Range Bar + Note Stepper
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("PIANO ROLL", color = TabPadColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    SmallDialogChip("- OCT") { pianoWindowBaseNote = (pianoWindowBaseNote - 12).coerceAtLeast(0) }
                    listOf(24 to "C1", 36 to "C2 DRUM", 48 to "C3", 60 to "C4", 72 to "C5", 84 to "C6").forEach { (startMidi, lbl) ->
                        val activeRange = pianoWindowBaseNote == startMidi
                        SmallDialogChip(lbl, selected = activeRange) { pianoWindowBaseNote = startMidi }
                    }
                    SmallDialogChip("+ OCT") { pianoWindowBaseNote = (pianoWindowBaseNote + 12).coerceAtMost(108) }
                    Spacer(modifier = Modifier.weight(1f))
                    SmallDialogChip("-12") {
                        val nextEff = (effectiveNote - 12).coerceAtLeast(0)
                        val nextBase = (nextEff - preset.padOctaveOffset * 12).coerceIn(0, 127)
                        onUpdatePadSlot(selectedGlobalIdx, currentSlot.copy(note = nextBase))
                        onAuditionNote(nextEff, effectiveChannel)
                    }
                    SmallDialogChip("-1") {
                        val nextEff = (effectiveNote - 1).coerceAtLeast(0)
                        val nextBase = (nextEff - preset.padOctaveOffset * 12).coerceIn(0, 127)
                        onUpdatePadSlot(selectedGlobalIdx, currentSlot.copy(note = nextBase))
                        onAuditionNote(nextEff, effectiveChannel)
                    }
                    SmallDialogChip("+1") {
                        val nextEff = (effectiveNote + 1).coerceAtMost(127)
                        val nextBase = (nextEff - preset.padOctaveOffset * 12).coerceIn(0, 127)
                        onUpdatePadSlot(selectedGlobalIdx, currentSlot.copy(note = nextBase))
                        onAuditionNote(nextEff, effectiveChannel)
                    }
                    SmallDialogChip("+12") {
                        val nextEff = (effectiveNote + 12).coerceAtMost(127)
                        val nextBase = (nextEff - preset.padOctaveOffset * 12).coerceIn(0, 127)
                        onUpdatePadSlot(selectedGlobalIdx, currentSlot.copy(note = nextBase))
                        onAuditionNote(nextEff, effectiveChannel)
                    }
                }

                // 2-Octave Labeled Piano Roll (White + Black keys with note names & MIDI numbers)
                val usedNotesInBank = remember(preset, activeBankStart) {
                    preset.pads.subList(activeBankStart, activeBankStart + 16)
                        .map { TabPadPreset.effectivePadNote(it.note, preset.padOctaveOffset) }
                        .toSet()
                }
                PianoRollKeyboard(
                    startMidiNote = pianoWindowBaseNote,
                    selectedEffectiveNote = effectiveNote,
                    usedBankNotes = usedNotesInBank,
                    highlightAccent = TabPadColors.bankAccent(bank),
                    onSelectMidiNote = { tappedEff ->
                        val nextSlotNote = (tappedEff - preset.padOctaveOffset * 12).coerceIn(0, 127)
                        onUpdatePadSlot(selectedGlobalIdx, currentSlot.copy(note = nextSlotNote))
                        onAuditionNote(TabPadPreset.effectivePadNote(nextSlotNote, preset.padOctaveOffset), effectiveChannel)
                    }
                )

                HorizontalDivider(color = TabPadColors.DividerDark)

                // Compact Label, Channel, Trigger Mode, Accent Color row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = labelDraft,
                        onValueChange = { if (it.length <= 14) labelDraft = it },
                        label = { Text("Pad Label") },
                        singleLine = true,
                        modifier = Modifier.width(160.dp)
                    )
                    SmallDialogChip("SET", selected = labelDraft.trim() != currentSlot.label) {
                        flushLabelIfChanged()
                    }

                    // Channel
                    Column {
                        Text("CH", color = TabPadColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(
                            if (currentSlot.channel == null) "G($globalPadChannel)" else "Ch ${currentSlot.channel}",
                            color = TabPadColors.TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                    }
                    SmallDialogChip("G", selected = currentSlot.channel == null) {
                        onUpdatePadSlot(selectedGlobalIdx, currentSlot.copy(channel = null))
                    }
                    SmallDialogChip("-") {
                        val cur = currentSlot.channel ?: globalPadChannel
                        onUpdatePadSlot(selectedGlobalIdx, currentSlot.copy(channel = (cur - 1).coerceAtLeast(1)))
                    }
                    SmallDialogChip("+") {
                        val cur = currentSlot.channel ?: globalPadChannel
                        onUpdatePadSlot(selectedGlobalIdx, currentSlot.copy(channel = (cur + 1).coerceAtMost(16)))
                    }

                    // Trigger Mode
                    SmallDialogChip("MOM", selected = currentSlot.triggerMode == NoteTriggerMode.MOMENTARY) {
                        onUpdatePadSlot(selectedGlobalIdx, currentSlot.copy(triggerMode = NoteTriggerMode.MOMENTARY))
                    }
                    SmallDialogChip("LATCH", selected = currentSlot.triggerMode == NoteTriggerMode.LATCH) {
                        onUpdatePadSlot(selectedGlobalIdx, currentSlot.copy(triggerMode = NoteTriggerMode.LATCH))
                    }

                    // Color swatches
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        PAD_SWATCH_COLORS.forEach { argb ->
                            val swatch = argb?.let { Color(it) } ?: TabPadColors.bankAccent(bank)
                            val picked = currentSlot.colorArgb == argb
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(
                                        width = if (picked) 2.5.dp else 1.dp,
                                        color = if (picked) Color.White else TabPadColors.BorderDark,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        onUpdatePadSlot(selectedGlobalIdx, currentSlot.copy(colorArgb = argb))
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (argb == null) {
                                    Text("DEF", color = Color.Black, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PianoRollKeyboard(
    startMidiNote: Int,
    selectedEffectiveNote: Int,
    usedBankNotes: Set<Int>,
    highlightAccent: Color,
    onSelectMidiNote: (Int) -> Unit
) {
    val notes = remember(startMidiNote) {
        (startMidiNote..((startMidiNote + 23).coerceAtMost(127))).toList()
    }
    val whiteNotes = remember(notes) { notes.filter { !TabPadPreset.isBlackKey(it) } }
    val whiteCount = whiteNotes.size.coerceAtLeast(1)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(126.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF060608))
            .border(1.dp, TabPadColors.BorderDark, RoundedCornerShape(10.dp))
            .padding(4.dp)
    ) {
        val whiteWidth = maxWidth / whiteCount
        val blackWidth = (whiteWidth * 0.64f).coerceAtLeast(22.dp)
        val totalHeight = maxHeight
        val blackHeight = totalHeight * 0.60f

        // White keys layer
        Row(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            whiteNotes.forEach { midi ->
                val isSelected = midi == selectedEffectiveNote
                val isUsed = usedBankNotes.contains(midi)
                val keyBg = when {
                    isSelected -> highlightAccent
                    isUsed -> Color(0xFFD6DAE6)
                    else -> Color(0xFFF3F4F8)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp, topStart = 3.dp, topEnd = 3.dp))
                        .background(keyBg)
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) Color.White else Color(0xFF3A3A44),
                            shape = RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp, topStart = 3.dp, topEnd = 3.dp)
                        )
                        .clickable { onSelectMidiNote(midi) }
                        .padding(bottom = 6.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (isUsed && !isSelected) {
                            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(highlightAccent))
                            Spacer(modifier = Modifier.height(2.dp))
                        }
                        Text(
                            text = TabPadPreset.noteNameWithOctave(midi),
                            color = Color.Black,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "$midi",
                            color = if (isSelected) Color.Black else Color(0xFF454552),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // Black keys overlay aligned precisely at seams between preceding white keys
        whiteNotes.forEachIndexed { whiteIdx, whiteMidi ->
            val sharpMidi = whiteMidi + 1
            if (sharpMidi <= 127 && notes.contains(sharpMidi) && TabPadPreset.isBlackKey(sharpMidi)) {
                val isSelected = sharpMidi == selectedEffectiveNote
                val isUsed = usedBankNotes.contains(sharpMidi)
                val xOffset = whiteWidth * (whiteIdx + 1) - (blackWidth * 0.5f)
                Box(
                    modifier = Modifier
                        .offset(x = xOffset)
                        .width(blackWidth)
                        .height(blackHeight)
                        .clip(RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp, topStart = 2.dp, topEnd = 2.dp))
                        .background(
                            when {
                                isSelected -> highlightAccent
                                isUsed -> Color(0xFF282B36)
                                else -> Color(0xFF141418)
                            }
                        )
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) Color.White else Color(0xFF464652),
                            shape = RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp, topStart = 2.dp, topEnd = 2.dp)
                        )
                        .clickable { onSelectMidiNote(sharpMidi) }
                        .padding(bottom = 5.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (isUsed && !isSelected) {
                            Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(highlightAccent))
                            Spacer(modifier = Modifier.height(2.dp))
                        }
                        Text(
                            text = TabPadPreset.noteNameWithOctave(sharpMidi),
                            color = if (isSelected) Color.Black else Color(0xFFF2F2F7),
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "$sharpMidi",
                            color = if (isSelected) Color.Black else Color(0xFFA8A8B6),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BpmAndClockDialog(
    bpmTenths: Int,
    reaperClockBpmTenths: Int,
    tempoSource: TempoSource,
    onBpmTenthsChange: (Int) -> Unit,
    onTempoSourceChange: (TempoSource) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = TabPadColors.PanelDark,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, TabPadColors.BorderDark)
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("TEMPO & CLOCK SYNC", color = TabPadColors.TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)

                val displayTenths = if (tempoSource == TempoSource.REAPER_CLOCK && reaperClockBpmTenths > 0) {
                    reaperClockBpmTenths
                } else {
                    bpmTenths
                }
                Text(
                    text = "${displayTenths / 10}.${displayTenths % 10} BPM",
                    color = TabPadColors.AmberAccent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold
                )

                Text("TEMPO SOURCE", color = TabPadColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TempoSource.entries.forEach { src ->
                        SmallDialogChip(src.label, selected = tempoSource == src) {
                            onTempoSourceChange(src)
                        }
                    }
                }

                if (tempoSource != TempoSource.REAPER_CLOCK) {
                    Slider(
                        value = bpmTenths.toFloat(),
                        onValueChange = { onBpmTenthsChange(it.toInt().coerceIn(200, 3000)) },
                        valueRange = 400f..2400f,
                        colors = SliderDefaults.colors(
                            thumbColor = TabPadColors.AmberAccent,
                            activeTrackColor = TabPadColors.AmberAccent,
                            inactiveTrackColor = TabPadColors.BorderDark
                        )
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmallDialogChip("-10") { onBpmTenthsChange((bpmTenths - 100).coerceAtLeast(200)) }
                        SmallDialogChip("-1") { onBpmTenthsChange((bpmTenths - 10).coerceAtLeast(200)) }
                        SmallDialogChip("+1") { onBpmTenthsChange((bpmTenths + 10).coerceAtMost(3000)) }
                        SmallDialogChip("+10") { onBpmTenthsChange((bpmTenths + 100).coerceAtMost(3000)) }
                    }
                } else {
                    val rxBpm = if (reaperClockBpmTenths > 0) {
                        "${reaperClockBpmTenths / 10}.${reaperClockBpmTenths % 10} BPM"
                    } else {
                        "Waiting for MIDI Clock (F8) from REAPER..."
                    }
                    Text(rxBpm, color = TabPadColors.GreenAccent, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("DONE", color = TabPadColors.TextPrimary) }
                }
            }
        }
    }
}

@Composable
fun PresetsDialog(
    presets: List<TabPadPreset>,
    activePresetId: String,
    onSelectPreset: (TabPadPreset) -> Unit,
    onSaveCurrent: () -> Unit,
    onSaveAsNew: (String) -> Unit,
    onRenamePreset: (String, String) -> Unit,
    onDuplicatePreset: (String) -> Unit,
    onDeletePreset: (String) -> Unit,
    onExportJsonClick: (String) -> Unit,
    onImportJsonClick: () -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    var renamingId by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = TabPadColors.PanelDark,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, TabPadColors.BorderDark)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("PRESETS (JSON STORAGE)", color = TabPadColors.TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallDialogChip("SAVE CURRENT", selected = true) { onSaveCurrent() }
                    SmallDialogChip("IMPORT JSON") { onImportJsonClick() }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { if (it.length <= 28) newName = it },
                        label = { Text("New preset name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    SmallDialogChip("SAVE NEW") {
                        onSaveAsNew(newName.ifBlank { "Custom Kit" })
                        newName = ""
                    }
                }

                HorizontalDivider(color = TabPadColors.DividerDark)

                presets.forEach { preset ->
                    val isActive = preset.id == activePresetId
                    Surface(
                        color = if (isActive) TabPadColors.BlueBg else TabPadColors.CardDark,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (isActive) TabPadColors.BlueAccent else TabPadColors.BorderDark),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (renamingId == preset.id) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = renameText,
                                        onValueChange = { renameText = it },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    SmallDialogChip("OK", selected = true) {
                                        onRenamePreset(preset.id, renameText)
                                        renamingId = null
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable { onSelectPreset(preset) },
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = preset.name,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                    Text(
                                        text = "Ch ${preset.padChannel} · ${preset.bpmTenths / 10} BPM",
                                        color = TabPadColors.TextMuted,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SmallDialogChip("LOAD", selected = isActive) { onSelectPreset(preset) }
                                SmallDialogChip("RENAME") {
                                    renamingId = preset.id
                                    renameText = preset.name
                                }
                                SmallDialogChip("DUP") { onDuplicatePreset(preset.id) }
                                SmallDialogChip("EXPORT") { onExportJsonClick(preset.id) }
                                if (preset.id != "default" && preset.id != TabPadPreset.SITALA_808_ID) {
                                    SmallDialogChip("DEL") { onDeletePreset(preset.id) }
                                }
                            }
                        }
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
private fun SmallDialogChip(
    label: String,
    selected: Boolean = false,
    enabled: Boolean = true,
    accent: Color = TabPadColors.BlueAccent,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(38.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.22f) else TabPadColors.ControlDark)
            .border(1.dp, if (selected) accent else TabPadColors.BorderControl, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else TabPadColors.TextSecondary,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}
