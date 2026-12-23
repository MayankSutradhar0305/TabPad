package com.tabpad.core

enum class ScaleType(
    val id: String,
    val label: String,
    val intervals: IntArray,
    val rowStepDegrees: Int
) {
    MAJOR("major", "MAJOR", intArrayOf(0, 2, 4, 5, 7, 9, 11), 3),
    MINOR("minor", "MINOR", intArrayOf(0, 2, 3, 5, 7, 8, 10), 3),
    DORIAN("dorian", "DORIAN", intArrayOf(0, 2, 3, 5, 7, 9, 10), 3),
    HARMONIC_MINOR("harm_minor", "HARM MIN", intArrayOf(0, 2, 3, 5, 7, 8, 11), 3),
    PENTATONIC("penta", "PENTATONIC", intArrayOf(0, 3, 5, 7, 10), 2),
    BLUES("blues", "BLUES", intArrayOf(0, 3, 5, 6, 7, 10), 2),
    CHROMATIC("chromatic", "CHROMATIC", intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11), 5);

    companion object {
        fun fromId(id: String): ScaleType = entries.firstOrNull { it.id == id } ?: MINOR
    }
}

enum class ChordMode(val code: Int, val label: String) {
    SINGLE(0, "SINGLE"),
    TRIAD(1, "TRIAD"),
    SEVENTH(2, "7TH");

    companion object {
        fun fromCode(code: Int): ChordMode = entries.firstOrNull { it.code == code } ?: SINGLE
    }
}

data class KeyCellInfo(
    val note: Int,
    val degree1Based: Int,
    val isRoot: Boolean,
    val displayName: String,
    val degreeLabel: String
)

object ScaleMath {
    const val COLS = 8
    const val ROWS = 5
    const val CELL_COUNT = COLS * ROWS

    private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

    fun noteName(midiNote: Int): String {
        val n = midiNote.coerceIn(0, 127)
        val oct = (n / 12) - 1
        return "${NOTE_NAMES[n % 12]}$oct"
    }

    fun noteForDegreeOffset(
        rootPitchClass: Int,
        octave: Int,
        scale: ScaleType,
        degreeOffset: Int
    ): Int {
        val iv = scale.intervals
        val len = iv.size
        val octShift = Math.floorDiv(degreeOffset, len)
        val degreeInScale = Math.floorMod(degreeOffset, len)
        val baseC = 12 * (octave.coerceIn(0, 8) + 1)
        return (baseC + rootPitchClass.coerceIn(0, 11) + 12 * octShift + iv[degreeInScale]).coerceIn(0, 127)
    }

    fun cellInfo(
        rowFromBottom0to4: Int,
        col0to7: Int,
        rootPitchClass: Int,
        octave: Int,
        scale: ScaleType
    ): KeyCellInfo {
        val degreeOffset = col0to7 + rowFromBottom0to4 * scale.rowStepDegrees
        val len = scale.intervals.size
        val degreeInScale = Math.floorMod(degreeOffset, len)
        val note = noteForDegreeOffset(rootPitchClass, octave, scale, degreeOffset)
        return KeyCellInfo(
            note = note,
            degree1Based = degreeInScale + 1,
            isRoot = degreeInScale == 0,
            displayName = noteName(note),
            degreeLabel = "${degreeInScale + 1}"
        )
    }

    /**
     * Fills [outNotes] (length >= 4) with MIDI notes for [chordMode] strictly locked to [scale].
     * Returns count of notes written (1, 3, or 4).
     */
    fun resolveCellChordNotes(
        rowFromBottom0to4: Int,
        col0to7: Int,
        rootPitchClass: Int,
        octave: Int,
        scale: ScaleType,
        chordMode: ChordMode,
        outNotes: IntArray
    ): Int {
        val baseDeg = col0to7 + rowFromBottom0to4 * scale.rowStepDegrees
        return if (scale == ScaleType.CHROMATIC) {
            when (chordMode) {
                ChordMode.SINGLE -> {
                    outNotes[0] = noteForDegreeOffset(rootPitchClass, octave, scale, baseDeg)
                    1
                }
                ChordMode.TRIAD -> {
                    outNotes[0] = noteForDegreeOffset(rootPitchClass, octave, scale, baseDeg)
                    outNotes[1] = noteForDegreeOffset(rootPitchClass, octave, scale, baseDeg + 4)
                    outNotes[2] = noteForDegreeOffset(rootPitchClass, octave, scale, baseDeg + 7)
                    3
                }
                ChordMode.SEVENTH -> {
                    outNotes[0] = noteForDegreeOffset(rootPitchClass, octave, scale, baseDeg)
                    outNotes[1] = noteForDegreeOffset(rootPitchClass, octave, scale, baseDeg + 4)
                    outNotes[2] = noteForDegreeOffset(rootPitchClass, octave, scale, baseDeg + 7)
                    outNotes[3] = noteForDegreeOffset(rootPitchClass, octave, scale, baseDeg + 10)
                    4
                }
            }
        } else {
            when (chordMode) {
                ChordMode.SINGLE -> {
                    outNotes[0] = noteForDegreeOffset(rootPitchClass, octave, scale, baseDeg)
                    1
                }
                ChordMode.TRIAD -> {
                    outNotes[0] = noteForDegreeOffset(rootPitchClass, octave, scale, baseDeg)
                    outNotes[1] = noteForDegreeOffset(rootPitchClass, octave, scale, baseDeg + 2)
                    outNotes[2] = noteForDegreeOffset(rootPitchClass, octave, scale, baseDeg + 4)
                    3
                }
                ChordMode.SEVENTH -> {
                    outNotes[0] = noteForDegreeOffset(rootPitchClass, octave, scale, baseDeg)
                    outNotes[1] = noteForDegreeOffset(rootPitchClass, octave, scale, baseDeg + 2)
                    outNotes[2] = noteForDegreeOffset(rootPitchClass, octave, scale, baseDeg + 4)
                    outNotes[3] = noteForDegreeOffset(rootPitchClass, octave, scale, baseDeg + 6)
                    4
                }
            }
        }
    }

    fun hitTestKeyCell(
        x: Float,
        y: Float,
        gridLeft: Float,
        gridTop: Float,
        cellWidth: Float,
        cellHeight: Float,
        gap: Float
    ): Int {
        val pitchX = (cellWidth + gap).coerceAtLeast(1f)
        val pitchY = (cellHeight + gap).coerceAtLeast(1f)
        val col = ((x - gridLeft + gap * 0.5f) / pitchX).toInt().coerceIn(0, COLS - 1)
        val visRow = ((y - gridTop + gap * 0.5f) / pitchY).toInt().coerceIn(0, ROWS - 1)
        val rowFromBottom = (ROWS - 1) - visRow
        return rowFromBottom * COLS + col
    }

    fun isNoteInScale(midiNote: Int, rootPitchClass: Int, scale: ScaleType): Boolean {
        val rel = Math.floorMod(midiNote - rootPitchClass, 12)
        return scale.intervals.any { it == rel }
    }
}

object ContactCalibrationMath {
    /**
     * Derives safe [softPx, hardPx] curve bounds from recorded soft & hard tap touchMajor samples.
     */
    fun deriveBounds(softSamples: List<Float>, hardSamples: List<Float>): Pair<Float, Float> {
        if (softSamples.isEmpty() || hardSamples.isEmpty()) return 10f to 55f
        val sortedSoft = softSamples.sorted()
        val sortedHard = hardSamples.sorted()
        val softMedian = sortedSoft[sortedSoft.size / 2]
        val hardMedian = sortedHard[sortedHard.size / 2]
        val softOut = softMedian.coerceIn(2f, 120f)
        val hardOut = maxOf(hardMedian, softOut + 8f).coerceIn(10f, 220f)
        return softOut to hardOut
    }
}
