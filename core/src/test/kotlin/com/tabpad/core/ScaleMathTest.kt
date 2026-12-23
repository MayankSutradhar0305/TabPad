package com.tabpad.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScaleMathTest {
    @Test
    fun scaleLockedGridsNeverEmitOutOfKeyNotesAcrossEveryScaleAndCell() {
        for (scale in ScaleType.entries) {
            for (root in 0..11) {
                for (row in 0 until ScaleMath.ROWS) {
                    for (col in 0 until ScaleMath.COLS) {
                        val info = ScaleMath.cellInfo(row, col, root, octave = 3, scale = scale)
                        assertTrue(
                            "Note ${info.note} out of scale ${scale.label} root=$root",
                            ScaleMath.isNoteInScale(info.note, root, scale)
                        )

                        val chordBuf = IntArray(4)
                        val count = ScaleMath.resolveCellChordNotes(
                            row, col, root, octave = 3, scale = scale, chordMode = ChordMode.SEVENTH, outNotes = chordBuf
                        )
                        for (i in 0 until count) {
                            assertTrue(
                                "Chord note ${chordBuf[i]} out of scale ${scale.label}",
                                ScaleMath.isNoteInScale(chordBuf[i], root, scale)
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun sPenVelocityCoversFull1To127RangeAndCalibrationDerivesCurve() {
        assertEquals(1, PadGridMath.sPenVelocity(0.0f, 100))
        assertEquals(1, PadGridMath.sPenVelocity(0.02f, 100))
        assertEquals(127, PadGridMath.sPenVelocity(0.92f, 100))
        assertEquals(127, PadGridMath.sPenVelocity(1.0f, 100))
        assertEquals(100, PadGridMath.sPenVelocity(-1f, 100))

        val soft = List(20) { 12f + (it % 3) }
        val hard = List(20) { 48f + (it % 5) }
        val (sOut, hOut) = ContactCalibrationMath.deriveBounds(soft, hard)
        assertTrue(sOut < hOut && hOut >= sOut + 8f)
    }
}
