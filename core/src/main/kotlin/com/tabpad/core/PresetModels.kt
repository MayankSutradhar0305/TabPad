package com.tabpad.core

data class TabPadPreset(
    val id: String,
    val name: String,
    val padChannel: Int = 10,
    val faderChannel: Int = 1,
    val fixedVelocity: Int = 100,
    val velocityMode: VelocityMode = VelocityMode.FIXED,
    val invertPositionVelocity: Boolean = false,
    val bankBaseNotes: List<Int> = listOf(36, 52, 68, 84),
    val padOctaveOffset: Int = 0,
    val bpmTenths: Int = 1200,
    val repeatRate: RepeatRate = RepeatRate.SIXTEENTH,
    val repeatTriplet: Boolean = false,
    val repeatHold: Boolean = false,
    val tempoSource: TempoSource = TempoSource.MANUAL,
    val xySpringToCenter: Boolean = false,
    val xyCcX: Int = MidiEncoder.CC_FILTER_CUTOFF,
    val xyCcY: Int = MidiEncoder.CC_RESONANCE,
    val modCc: Int = MidiEncoder.CC_MOD_WHEEL,
    val pads: List<PadSlotConfig> = default64Pads(),
    val mixerFaders: List<Int> = listOf(100, 90, 80, 75, 70, 64, 60, 100),
    val faderLabels: List<String> = DEFAULT_FADER_LABELS
) {
    companion object {
        const val MIN_OCTAVE_OFFSET = -4
        const val MAX_OCTAVE_OFFSET = 4
        const val SITALA_808_ID = "sitala_808"
        val DEFAULT_FADER_LABELS = listOf("TRACK 1", "TRACK 2", "TRACK 3", "TRACK 4", "TRACK 5", "TRACK 6", "TRACK 7", "TRACK 8")
        private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

        fun clampOctaveOffset(offset: Int): Int = offset.coerceIn(MIN_OCTAVE_OFFSET, MAX_OCTAVE_OFFSET)

        fun effectivePadNote(baseSlotNote: Int, octaveOffset: Int): Int =
            (baseSlotNote + clampOctaveOffset(octaveOffset) * 12).coerceIn(0, 127)

        fun noteNameWithOctave(midiNote: Int): String {
            val n = midiNote.coerceIn(0, 127)
            val octave = (n / 12) - 1
            return "${NOTE_NAMES[n % 12]}$octave"
        }

        fun isBlackKey(midiNote: Int): Boolean {
            return when (midiNote.coerceIn(0, 127) % 12) {
                1, 3, 6, 8, 10 -> true
                else -> false
            }
        }

        fun factoryDefaultPanel(preset: TabPadPreset): TabPadPreset {
            if (preset.id == SITALA_808_ID) {
                return sitalaClean808().copy(name = preset.name)
            }
            return preset.copy(
                padChannel = 10,
                faderChannel = 1,
                fixedVelocity = 100,
                bankBaseNotes = listOf(36, 52, 68, 84),
                padOctaveOffset = 0,
                xyCcX = MidiEncoder.CC_FILTER_CUTOFF,
                xyCcY = MidiEncoder.CC_RESONANCE,
                modCc = MidiEncoder.CC_MOD_WHEEL,
                pads = default64Pads(),
                faderLabels = DEFAULT_FADER_LABELS
            )
        }

        /**
         * Dedicated layout matching REAPER / Decomposer Sitala ("Clean 808", 16 chromatic pads C2..D#3 / 36..51)
         * plus Sitala's 6 knob parameters (Shape, Tuning, Volume, Comp, Tone, Pan) on MIX faders CC 20..25.
         */
        fun sitalaClean808(): TabPadPreset {
            val gold = 0xFFF5B800L
            val coral = 0xFFFF5A50L
            val amber = 0xFFFFB020L
            val teal = 0xFF20C9A8L
            val blue = 0xFF4096FFL
            val purple = 0xFFA855F7L
            val pink = 0xFFEC4899L

            // Bank A (0..15): 1:1 match to Sitala strips 1..16 (36 C2 .. 51 D#3)
            val bankA = listOf(
                PadSlotConfig(0, 36, "KICK", null, gold, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(1, 37, "SNARE", null, coral, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(2, 38, "HAT CL", null, amber, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(3, 39, "HAT OP", null, amber, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(4, 40, "CYMBAL", null, amber, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(5, 41, "TOM LO", null, teal, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(6, 42, "TOM MID", null, teal, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(7, 43, "TOM HI", null, teal, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(8, 44, "CNGA LO", null, blue, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(9, 45, "CNGA MD", null, blue, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(10, 46, "CNGA HI", null, blue, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(11, 47, "CLAP", null, coral, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(12, 48, "CLAVE", null, purple, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(13, 49, "MARACA", null, purple, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(14, 50, "COWBELL", null, pink, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(15, 51, "RIMSHOT", null, pink, NoteTriggerMode.MOMENTARY)
            )

            // Bank B (16..31): Two-handed ergonomic finger-drumming layout over the same 16 Sitala Clean 808 notes (36..51)
            val bankB = listOf(
                PadSlotConfig(16, 36, "KICK", null, gold, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(17, 38, "HAT CL", null, amber, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(18, 37, "SNARE", null, coral, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(19, 47, "CLAP", null, coral, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(20, 39, "HAT OP", null, amber, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(21, 40, "CYMBAL", null, amber, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(22, 51, "RIMSHOT", null, pink, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(23, 50, "COWBELL", null, pink, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(24, 41, "TOM LO", null, teal, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(25, 42, "TOM MID", null, teal, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(26, 43, "TOM HI", null, teal, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(27, 48, "CLAVE", null, purple, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(28, 44, "CNGA LO", null, blue, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(29, 45, "CNGA MD", null, blue, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(30, 46, "CNGA HI", null, blue, NoteTriggerMode.MOMENTARY),
                PadSlotConfig(31, 49, "MARACA", null, purple, NoteTriggerMode.MOMENTARY)
            )

            val defaults = default64Pads()
            val all64 = ArrayList<PadSlotConfig>(64)
            all64.addAll(bankA)
            all64.addAll(bankB)
            // Bank C (52..67) & Bank D (68..83) follow ascending C/D banks cleanly
            for (i in 32 until 64) {
                all64.add(defaults[i].copy(note = (52 + (i - 32)).coerceIn(0, 127)))
            }

            return TabPadPreset(
                id = SITALA_808_ID,
                name = "Sitala Clean 808",
                padChannel = 10,
                faderChannel = 1,
                fixedVelocity = 105,
                velocityMode = VelocityMode.FIXED,
                invertPositionVelocity = false,
                bankBaseNotes = listOf(36, 36, 52, 68),
                padOctaveOffset = 0,
                bpmTenths = 1200,
                repeatRate = RepeatRate.SIXTEENTH,
                repeatTriplet = false,
                repeatHold = false,
                tempoSource = TempoSource.MANUAL,
                xySpringToCenter = false,
                xyCcX = MidiEncoder.CC_FILTER_CUTOFF,
                xyCcY = MidiEncoder.CC_RESONANCE,
                modCc = MidiEncoder.CC_MOD_WHEEL,
                pads = all64,
                mixerFaders = listOf(0, 64, 100, 0, 64, 64, 100, 100),
                faderLabels = listOf("SHAPE", "TUNING", "VOLUME", "COMP", "TONE", "PAN", "SITALA FX", "TRACK 11")
            )
        }

        fun default64Pads(): List<PadSlotConfig> {
            val list = ArrayList<PadSlotConfig>(64)
            for (bankIdx in 0 until 4) {
                val bank = BankId.fromIndex(bankIdx)
                val labels = DefaultPadLabels.labelsForBank(bank)
                for (p in 0 until 16) {
                    list.add(
                        PadSlotConfig(
                            padIndex = bankIdx * 16 + p,
                            note = bank.defaultBaseNote + p,
                            label = labels[p],
                            channel = null,
                            colorArgb = null,
                            triggerMode = NoteTriggerMode.MOMENTARY
                        )
                    )
                }
            }
            return list
        }
    }
}
