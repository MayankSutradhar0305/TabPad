package com.tabpad.core

import org.junit.Assert.assertEquals
import org.junit.Test

class PadMathTest {
    @Test
    fun bankToNoteMappingFollowsExpectedDefaultsAndClamps() {
        assertEquals(36, PadGridMath.noteForBankPad(BankId.A.defaultBaseNote, 0))
        assertEquals(51, PadGridMath.noteForBankPad(BankId.A.defaultBaseNote, 15))
        assertEquals(52, PadGridMath.noteForBankPad(BankId.B.defaultBaseNote, 0))
        assertEquals(67, PadGridMath.noteForBankPad(BankId.B.defaultBaseNote, 15))
        assertEquals(68, PadGridMath.noteForBankPad(BankId.C.defaultBaseNote, 0))
        assertEquals(84, PadGridMath.noteForBankPad(BankId.D.defaultBaseNote, 0))
        assertEquals(127, PadGridMath.noteForBankPad(120, 15))
    }

    @Test
    fun sixteenLevelsCovers8To127AcrossAll16Pads() {
        val expected = intArrayOf(8, 16, 24, 32, 40, 48, 56, 64, 72, 80, 88, 96, 104, 112, 120, 127)
        for (i in 0 until 16) {
            assertEquals(expected[i], PadGridMath.sixteenLevelVelocity(i))
            assertEquals(
                expected[i],
                PadGridMath.resolveVelocity(
                    mode = VelocityMode.FIXED,
                    fullLevelToggle = false,
                    sixteenLevelsToggle = true,
                    padIndex0to15 = i,
                    fixedVelocity = 100,
                    normYTopToBottom = 0.5f,
                    invertPosition = false
                )
            )
        }
    }

    @Test
    fun positionVelocitySupportsNormalAndInvertedDirections() {
        assertEquals(127, PadGridMath.positionVelocity(0f, invert = false))
        assertEquals(20, PadGridMath.positionVelocity(1f, invert = false))
        assertEquals(20, PadGridMath.positionVelocity(0f, invert = true))
        assertEquals(127, PadGridMath.positionVelocity(1f, invert = true))
    }

    @Test
    fun fullLevelOverridesFixedAndPosition() {
        assertEquals(
            127,
            PadGridMath.resolveVelocity(
                mode = VelocityMode.POSITION,
                fullLevelToggle = true,
                sixteenLevelsToggle = false,
                padIndex0to15 = 0,
                fixedVelocity = 64,
                normYTopToBottom = 1f,
                invertPosition = false
            )
        )
    }

    @Test
    fun halfGapArithmeticEliminatesDeadZonesAndOrdersPad1BottomLeft() {
        val gridLeft = 0f
        val gridTop = 0f
        val cell = 100f
        val gap = 20f

        // Top-left is Pad 13 (index 12); Bottom-left is Pad 1 (index 0); Top-right is Pad 16 (index 15)
        assertEquals(12, PadGridMath.hitTestPad(50f, 50f, gridLeft, gridTop, cell, gap))
        assertEquals(15, PadGridMath.hitTestPad(410f, 50f, gridLeft, gridTop, cell, gap))
        assertEquals(0, PadGridMath.hitTestPad(50f, 410f, gridLeft, gridTop, cell, gap))
        assertEquals(3, PadGridMath.hitTestPad(410f, 410f, gridLeft, gridTop, cell, gap))

        // Inside horizontal gap between col 0 and col 1: cell=100, gap=20 -> midpoint=110
        assertEquals(12, PadGridMath.hitTestPad(109.5f, 50f, gridLeft, gridTop, cell, gap))
        assertEquals(13, PadGridMath.hitTestPad(110.5f, 50f, gridLeft, gridTop, cell, gap))

        // Inside vertical gap between visRow 0 and visRow 1: midpoint=110
        assertEquals(12, PadGridMath.hitTestPad(50f, 109.5f, gridLeft, gridTop, cell, gap))
        assertEquals(8, PadGridMath.hitTestPad(50f, 110.5f, gridLeft, gridTop, cell, gap))
    }
}
