package com.tabpad.core

import kotlin.math.roundToInt

/**
 * Allocation-free math for the 4x4 Pad Grid (Pad 1 = index 0 bottom-left, Pad 16 = index 15 top-right).
 */
object PadGridMath {
    const val GRID_COLS = 4
    const val GRID_ROWS = 4
    const val PADS_PER_BANK = 16
    const val POSITION_MIN_VEL = 20
    const val POSITION_MAX_VEL = 127

    fun noteForBankPad(baseNote: Int, padIndex0to15: Int): Int {
        val clampedIdx = padIndex0to15.coerceIn(0, PADS_PER_BANK - 1)
        return (baseNote + clampedIdx).coerceIn(0, 127)
    }

    /**
     * 16 Levels velocity curve: pads 1..16 map to 8, 16, 24, ..., 120, 127.
     */
    fun sixteenLevelVelocity(padIndex0to15: Int): Int {
        val padNumber = padIndex0to15.coerceIn(0, PADS_PER_BANK - 1) + 1
        return (padNumber * 8).coerceIn(1, 127)
    }

    /**
     * Position velocity inside a pad box. normY = 0 at top edge of pad, 1 at bottom edge.
     */
    fun positionVelocity(normYTopToBottom: Float, invert: Boolean): Int {
        val clampedY = normYTopToBottom.coerceIn(0f, 1f)
        val effY = if (invert) 1f - clampedY else clampedY
        val vel = POSITION_MAX_VEL - (POSITION_MAX_VEL - POSITION_MIN_VEL) * effY
        return vel.roundToInt().coerceIn(POSITION_MIN_VEL, POSITION_MAX_VEL)
    }

    fun resolveVelocity(
        mode: VelocityMode,
        fullLevelToggle: Boolean,
        sixteenLevelsToggle: Boolean,
        padIndex0to15: Int,
        fixedVelocity: Int,
        normYTopToBottom: Float,
        invertPosition: Boolean,
        touchMajorPx: Float = 0f,
        contactMinPx: Float = 8f,
        contactMaxPx: Float = 65f,
        stylusPressure: Float = -1f
    ): Int {
        if (sixteenLevelsToggle || mode == VelocityMode.SIXTEEN_LEVELS) {
            return sixteenLevelVelocity(padIndex0to15)
        }
        if (fullLevelToggle || mode == VelocityMode.FULL_LEVEL) {
            return 127
        }
        return when (mode) {
            VelocityMode.FIXED -> fixedVelocity.coerceIn(1, 127)
            VelocityMode.FULL_LEVEL -> 127
            VelocityMode.POSITION -> positionVelocity(normYTopToBottom, invertPosition)
            VelocityMode.CONTACT_SIZE -> contactSizeVelocity(touchMajorPx, contactMinPx, contactMaxPx)
            VelocityMode.S_PEN_PRESSURE -> sPenVelocity(stylusPressure, fixedVelocity)
            VelocityMode.SIXTEEN_LEVELS -> sixteenLevelVelocity(padIndex0to15)
        }
    }

    fun contactSizeVelocity(touchMajorPx: Float, softPx: Float, hardPx: Float): Int {
        val span = (hardPx - softPx).coerceAtLeast(1f)
        val norm = ((touchMajorPx - softPx) / span).coerceIn(0f, 1f)
        return (16 + norm * 111f).roundToInt().coerceIn(1, 127)
    }

    fun sPenVelocity(pressure: Float, fallbackFixedVelocity: Int): Int {
        if (pressure < 0f) return fallbackFixedVelocity.coerceIn(1, 127)
        // Normalize typical Wacom EMR S Pen usable range (0.02..0.92) across full 1..127 MIDI velocity
        val norm = ((pressure - 0.02f) / 0.90f).coerceIn(0f, 1f)
        return (1f + norm * 126f).roundToInt().coerceIn(1, 127)
    }

    /**
     * Maps pointer (x, y) to pad index 0..15 arithmetically, splitting inter-pad gaps 50/50
     * so there are no dead zones inside the grid container.
     */
    fun hitTestPad(
        x: Float,
        y: Float,
        gridLeft: Float,
        gridTop: Float,
        cellSize: Float,
        gap: Float
    ): Int {
        val pitch = (cellSize + gap).coerceAtLeast(1f)
        val colFloat = (x - gridLeft + gap * 0.5f) / pitch
        val rowFloat = (y - gridTop + gap * 0.5f) / pitch
        val col = colFloat.toInt().coerceIn(0, GRID_COLS - 1)
        val visRow = rowFloat.toInt().coerceIn(0, GRID_ROWS - 1)
        val logicalRowFromBottom = (GRID_ROWS - 1) - visRow
        return logicalRowFromBottom * GRID_COLS + col
    }

    fun normalizedYWithinPad(
        y: Float,
        gridTop: Float,
        padIndex0to15: Int,
        cellSize: Float,
        gap: Float
    ): Float {
        val logicalRowFromBottom = padIndex0to15.coerceIn(0, PADS_PER_BANK - 1) / GRID_COLS
        val visRow = (GRID_ROWS - 1) - logicalRowFromBottom
        val padTop = gridTop + visRow * (cellSize + gap)
        return ((y - padTop) / cellSize.coerceAtLeast(1f)).coerceIn(0f, 1f)
    }
}
