package com.tabpad.midi.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.tabpad.core.ChordMode
import com.tabpad.core.MidiEncoder
import com.tabpad.core.PadGridMath
import com.tabpad.core.ScaleMath
import com.tabpad.core.ScaleType
import com.tabpad.core.VelocityMode
import com.tabpad.midi.NativeMidiBridge

/**
 * 8x5 Isomorphic keyboard grid custom View (scale-locked or chromatic).
 * Strictly obeys Hot-Path Rules 1-9:
 * - Zero alloc on onTouchEvent / onDraw
 * - 10-pointer tracking remembering exact chord notes for each held pointer
 * - Hold mode + vertical expression / aftertouch support
 */
class KeysGridView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface KeyListener {
        fun onKeyTriggered(note: Int, label: String, velocity: Int)
    }

    companion object {
        private const val COLS = ScaleMath.COLS
        private const val ROWS = ScaleMath.ROWS
        private const val CELLS = ScaleMath.CELL_COUNT
        private const val MAX_POINTERS = 10
        private const val MAX_CHORD_NOTES = 4
    }

    var keyListener: KeyListener? = null

    @Volatile var unbufferedDispatchEnabled: Boolean = true
    @Volatile var palmRejectionEnabled: Boolean = true
    @Volatile var palmThresholdPx: Float = 110f
    @Volatile var hapticsEnabled: Boolean = false
    @Volatile var aftertouchMode: Int = 0

    @Volatile private var channel1to16: Int = 1
    @Volatile private var rootPitchClass: Int = 0
    @Volatile private var octave: Int = 3
    @Volatile private var scaleType: ScaleType = ScaleType.MINOR
    @Volatile private var chordMode: ChordMode = ChordMode.SINGLE
    @Volatile private var holdEnabled: Boolean = false
    @Volatile private var velocityMode: VelocityMode = VelocityMode.FIXED
    @Volatile private var fixedVelocity: Int = 100
    @Volatile private var contactSoftPx: Float = 10f
    @Volatile private var contactHardPx: Float = 55f
    @Volatile private var mirroredLayout: Boolean = false

    // Preallocated cell metadata
    private val cellNotes = IntArray(CELLS) { 48 }
    private val cellChordCounts = IntArray(CELLS) { 1 }
    private val cellChordNotes = Array(CELLS) { IntArray(MAX_CHORD_NOTES) }
    private val cellIsRoot = BooleanArray(CELLS)
    private val cellLabels = Array(CELLS) { "C3" }
    private val cellDegreeLabels = Array(CELLS) { "1" }
    private val cellDownCount = IntArray(CELLS)
    private val cellLatched = BooleanArray(CELLS)
    private val cellLatchedCount = IntArray(CELLS)
    private val cellLatchedNotes = Array(CELLS) { IntArray(MAX_CHORD_NOTES) }
    private val cellLatchedChannel = IntArray(CELLS) { 1 }

    // Pointer tracking slots
    private val pointerIds = IntArray(MAX_POINTERS) { -1 }
    private val pointerActive = BooleanArray(MAX_POINTERS)
    private val pointerCell = IntArray(MAX_POINTERS) { -1 }
    private val pointerNoteCount = IntArray(MAX_POINTERS)
    private val pointerNotes = Array(MAX_POINTERS) { IntArray(MAX_CHORD_NOTES) }
    private val pointerChannel = IntArray(MAX_POINTERS) { 1 }
    private val pointerLastAt = IntArray(MAX_POINTERS) { -1 }

    private val density = resources.displayMetrics.density
    private val gapPx = 8f * density
    private val cornerRadius = 12f * density
    private var cellWidth = 80f
    private var cellHeight = 80f
    private val cellRects = Array(CELLS) { RectF() }
    private val cellDirtyRects = Array(CELLS) { Rect() }

    private val bgPaint = Paint().apply {
        color = 0xFF000000.toInt()
        style = Paint.Style.FILL
    }
    private val normalFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF131317.toInt()
        style = Paint.Style.FILL
    }
    private val rootFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF241A08.toInt()
        style = Paint.Style.FILL
    }
    private val litFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFB020.toInt()
        style = Paint.Style.FILL
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x77FFB020
        style = Paint.Style.FILL
    }
    private val normalBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF2A2A31.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val rootBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF8A6414.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val litBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val degreePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 12f * density
        typeface = Typeface.MONOSPACE
    }
    private val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 23f * density
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    init {
        isFocusable = false
        isClickable = true
        setLayerType(LAYER_TYPE_HARDWARE, null)
        recomputeCells()
    }

    fun applyConfiguration(
        channel: Int,
        root: Int,
        oct: Int,
        scale: ScaleType,
        chord: ChordMode,
        hold: Boolean,
        velMode: VelocityMode,
        fixedVel: Int,
        softPx: Float,
        hardPx: Float,
        aftertouch: Int,
        unbuffered: Boolean,
        palmReject: Boolean,
        palmThresh: Float,
        haptics: Boolean,
        mirrored: Boolean
    ) {
        val prevHold = holdEnabled
        val prevMirror = mirroredLayout
        val nextFixed = fixedVel.coerceIn(1, 127)
        val geometryChanged = (channel1to16 != channel.coerceIn(1, 16)) ||
            (rootPitchClass != root.coerceIn(0, 11)) ||
            (octave != oct.coerceIn(0, 8)) ||
            (scaleType != scale) ||
            (chordMode != chord) ||
            (mirroredLayout != mirrored)

        channel1to16 = channel.coerceIn(1, 16)
        rootPitchClass = root.coerceIn(0, 11)
        octave = oct.coerceIn(0, 8)
        scaleType = scale
        chordMode = chord
        holdEnabled = hold
        velocityMode = velMode
        fixedVelocity = nextFixed
        contactSoftPx = softPx
        contactHardPx = hardPx
        aftertouchMode = aftertouch
        unbufferedDispatchEnabled = unbuffered
        palmRejectionEnabled = palmReject
        palmThresholdPx = palmThresh
        hapticsEnabled = haptics
        mirroredLayout = mirrored

        val themeChanged = syncThemeColors()
        if (geometryChanged) {
            recomputeCells()
            if (prevMirror != mirrored && width > 0 && height > 0) {
                computeRects(width, height)
            }
            invalidate()
        } else if (themeChanged) {
            invalidate()
        }
        if (prevHold && !hold) {
            releaseAllActiveNotes()
        }
    }

    fun syncThemeColors(): Boolean {
        val nextBg = TabPadColors.bgArgb
        val nextBorder = TabPadColors.borderArgb
        if (bgPaint.color == nextBg && normalBorderPaint.color == nextBorder) return false
        bgPaint.color = nextBg
        normalBorderPaint.color = nextBorder
        return true
    }

    override fun onDetachedFromWindow() {
        releaseAllUnlatchedPointers()
        super.onDetachedFromWindow()
    }

    private fun recomputeCells() {
        val chordBuf = IntArray(MAX_CHORD_NOTES)
        for (r in 0 until ROWS) {
            for (c in 0 until COLS) {
                val cell = r * COLS + c
                val info = ScaleMath.cellInfo(r, c, rootPitchClass, octave, scaleType)
                cellNotes[cell] = info.note
                cellIsRoot[cell] = info.isRoot
                cellLabels[cell] = info.displayName
                cellDegreeLabels[cell] = info.degreeLabel

                val cnt = ScaleMath.resolveCellChordNotes(r, c, rootPitchClass, octave, scaleType, chordMode, chordBuf)
                cellChordCounts[cell] = cnt
                for (i in 0 until cnt) {
                    cellChordNotes[cell][i] = chordBuf[i]
                }
            }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        computeRects(w, h)
    }

    private fun computeRects(w: Int, h: Int) {
        cellWidth = ((w - gapPx * (COLS - 1)) / COLS.toFloat()).coerceAtLeast(8f)
        cellHeight = ((h - gapPx * (ROWS - 1)) / ROWS.toFloat()).coerceAtLeast(8f)
        val glow = (8f * density).toInt()
        for (r in 0 until ROWS) {
            val visRow = (ROWS - 1) - r
            for (c in 0 until COLS) {
                val cell = r * COLS + c
                val drawCol = if (mirroredLayout) (COLS - 1 - c) else c
                val left = drawCol * (cellWidth + gapPx)
                val top = visRow * (cellHeight + gapPx)
                cellRects[cell].set(left, top, left + cellWidth, top + cellHeight)
                cellDirtyRects[cell].set(
                    (left - glow).toInt().coerceAtLeast(0),
                    (top - glow).toInt().coerceAtLeast(0),
                    (left + cellWidth + glow).toInt().coerceAtMost(w),
                    (top + cellHeight + glow).toInt().coerceAtMost(h)
                )
            }
        }
    }

    private fun hitTestCell(x: Float, y: Float): Int {
        val raw = ScaleMath.hitTestKeyCell(x, y, 0f, 0f, cellWidth, cellHeight, gapPx)
        if (!mirroredLayout) return raw
        val r = raw / COLS
        val c = raw % COLS
        return r * COLS + (COLS - 1 - c)
    }

    override fun performClick(): Boolean = super.performClick()

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN && unbufferedDispatchEnabled) {
            requestUnbufferedDispatch(event)
        }
        when (action) {
            MotionEvent.ACTION_DOWN,
            MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = event.actionIndex
                val major = event.getTouchMajor(idx)
                if (palmRejectionEnabled && major > palmThresholdPx) return true
                handlePointerDown(event.getPointerId(idx), event.getX(idx), event.getY(idx), major, idx, event)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                handleMove(event)
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                handlePointerUp(event.getPointerId(event.actionIndex))
                return true
            }
            MotionEvent.ACTION_UP -> {
                handlePointerUp(event.getPointerId(event.actionIndex))
                releaseAllUnlatchedPointers()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                releaseAllUnlatchedPointers()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun handlePointerDown(
        pid: Int,
        x: Float,
        y: Float,
        major: Float,
        actionIdx: Int,
        event: MotionEvent
    ) {
        val cell = hitTestCell(x, y)
        val rect = cellRects[cell]
        val normY = ((y - rect.top) / rect.height().coerceAtLeast(1f)).coerceIn(0f, 1f)
        val tool = event.getToolType(actionIdx)
        val sty = if (tool == MotionEvent.TOOL_TYPE_STYLUS || tool == MotionEvent.TOOL_TYPE_ERASER) {
            event.getPressure(actionIdx)
        } else {
            -1f
        }
        val vel = PadGridMath.resolveVelocity(
            mode = velocityMode,
            fullLevelToggle = false,
            sixteenLevelsToggle = false,
            padIndex0to15 = 0,
            fixedVelocity = fixedVelocity,
            normYTopToBottom = normY,
            invertPosition = false,
            touchMajorPx = major,
            contactMinPx = contactSoftPx,
            contactMaxPx = contactHardPx,
            stylusPressure = sty
        )

        if (holdEnabled) {
            if (cellLatched[cell]) {
                val cnt = cellLatchedCount[cell]
                val statusOff = MidiEncoder.STATUS_NOTE_OFF or MidiEncoder.clampChannelIndex(cellLatchedChannel[cell])
                for (i in 0 until cnt) {
                    NativeMidiBridge.nativeSubmitShortMessage(statusOff, cellLatchedNotes[cell][i], 0, 3, false, 0)
                }
                cellLatched[cell] = false
                cellLatchedCount[cell] = 0
            } else {
                val cnt = cellChordCounts[cell]
                val ch = channel1to16
                val statusOn = MidiEncoder.STATUS_NOTE_ON or MidiEncoder.clampChannelIndex(ch)
                cellLatchedChannel[cell] = ch
                cellLatchedCount[cell] = cnt
                for (i in 0 until cnt) {
                    val n = cellChordNotes[cell][i]
                    cellLatchedNotes[cell][i] = n
                    NativeMidiBridge.nativeSubmitShortMessage(statusOn, n, vel, 3, false, 0)
                }
                cellLatched[cell] = true
                keyListener?.onKeyTriggered(cellNotes[cell], cellLabels[cell], vel)
            }
            @Suppress("DEPRECATION")
            invalidate(cellDirtyRects[cell])
            if (hapticsEnabled) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            return
        }

        var slot = findSlotForPointer(pid)
        if (slot < 0) slot = findFreeSlot()
        if (slot < 0) return

        val cnt = cellChordCounts[cell]
        val ch = channel1to16
        val statusOn = MidiEncoder.STATUS_NOTE_ON or MidiEncoder.clampChannelIndex(ch)
        for (i in 0 until cnt) {
            val n = cellChordNotes[cell][i]
            NativeMidiBridge.nativeSubmitShortMessage(statusOn, n, vel, 3, false, 0)
            pointerNotes[slot][i] = n
        }
        pointerIds[slot] = pid
        pointerActive[slot] = true
        pointerCell[slot] = cell
        pointerNoteCount[slot] = cnt
        pointerChannel[slot] = ch
        pointerLastAt[slot] = -1
        cellDownCount[cell]++

        @Suppress("DEPRECATION")
        invalidate(cellDirtyRects[cell])
        if (hapticsEnabled) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        keyListener?.onKeyTriggered(cellNotes[cell], cellLabels[cell], vel)
    }

    private fun handleMove(event: MotionEvent) {
        if (aftertouchMode <= 0) return
        for (i in 0 until event.pointerCount) {
            val slot = findSlotForPointer(event.getPointerId(i))
            if (slot < 0 || !pointerActive[slot]) continue
            val atVal = (event.getPressure(i).coerceIn(0f, 1f) * 127f).toInt().coerceIn(0, 127)
            if (atVal != pointerLastAt[slot]) {
                pointerLastAt[slot] = atVal
                val chIdx = MidiEncoder.clampChannelIndex(pointerChannel[slot])
                if (aftertouchMode == 1) {
                    val cnt = pointerNoteCount[slot]
                    for (k in 0 until cnt) {
                        NativeMidiBridge.nativeSubmitShortMessage(
                            MidiEncoder.STATUS_POLY_AFTERTOUCH or chIdx,
                            pointerNotes[slot][k],
                            atVal,
                            3,
                            true,
                            atVal
                        )
                    }
                } else {
                    NativeMidiBridge.nativeSubmitShortMessage(
                        MidiEncoder.STATUS_CHANNEL_PRESSURE or chIdx,
                        atVal,
                        0,
                        2,
                        true,
                        atVal
                    )
                }
            }
        }
    }

    private fun handlePointerUp(pid: Int) {
        val slot = findSlotForPointer(pid)
        if (slot < 0 || !pointerActive[slot]) return
        val cell = pointerCell[slot]
        val cnt = pointerNoteCount[slot]
        val statusOff = MidiEncoder.STATUS_NOTE_OFF or MidiEncoder.clampChannelIndex(pointerChannel[slot])
        for (i in 0 until cnt) {
            NativeMidiBridge.nativeSubmitShortMessage(statusOff, pointerNotes[slot][i], 0, 3, false, 0)
        }
        pointerActive[slot] = false
        pointerIds[slot] = -1
        pointerCell[slot] = -1
        pointerNoteCount[slot] = 0
        if (cell in 0 until CELLS) {
            if (cellDownCount[cell] > 0) cellDownCount[cell]--
            @Suppress("DEPRECATION")
            invalidate(cellDirtyRects[cell])
        }
    }

    private fun releaseAllUnlatchedPointers() {
        var any = false
        for (slot in 0 until MAX_POINTERS) {
            if (pointerActive[slot]) {
                val statusOff = MidiEncoder.STATUS_NOTE_OFF or MidiEncoder.clampChannelIndex(pointerChannel[slot])
                val cnt = pointerNoteCount[slot]
                for (i in 0 until cnt) {
                    NativeMidiBridge.nativeSubmitShortMessage(statusOff, pointerNotes[slot][i], 0, 3, false, 0)
                }
                pointerActive[slot] = false
                pointerIds[slot] = -1
                pointerCell[slot] = -1
                pointerNoteCount[slot] = 0
                any = true
            }
        }
        for (i in 0 until CELLS) cellDownCount[i] = 0
        if (any) invalidate()
    }

    fun releaseAllActiveNotes() {
        releaseAllUnlatchedPointers()
        var anyLatched = false
        for (c in 0 until CELLS) {
            if (cellLatched[c]) {
                val statusOff = MidiEncoder.STATUS_NOTE_OFF or MidiEncoder.clampChannelIndex(cellLatchedChannel[c])
                val cnt = cellLatchedCount[c]
                for (i in 0 until cnt) {
                    NativeMidiBridge.nativeSubmitShortMessage(statusOff, cellLatchedNotes[c][i], 0, 3, false, 0)
                }
                cellLatched[c] = false
                cellLatchedCount[c] = 0
                anyLatched = true
            }
        }
        if (anyLatched) invalidate()
    }

    private fun findSlotForPointer(pid: Int): Int {
        for (i in 0 until MAX_POINTERS) {
            if (pointerIds[i] == pid) return i
        }
        return -1
    }

    private fun findFreeSlot(): Int {
        for (i in 0 until MAX_POINTERS) {
            if (!pointerActive[i]) return i
        }
        return -1
    }

    override fun onDraw(canvas: Canvas) {
        syncThemeColors()
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        val inset = 10f * density
        for (cell in 0 until CELLS) {
            val r = cellRects[cell]
            val lit = cellDownCount[cell] > 0 || cellLatched[cell]
            val isRoot = cellIsRoot[cell]
            when {
                lit -> {
                    canvas.drawRoundRect(
                        r.left - 3f * density,
                        r.top - 3f * density,
                        r.right + 3f * density,
                        r.bottom + 3f * density,
                        cornerRadius + 3f * density,
                        cornerRadius + 3f * density,
                        glowPaint
                    )
                    canvas.drawRoundRect(r, cornerRadius, cornerRadius, litFillPaint)
                    canvas.drawRoundRect(r, cornerRadius, cornerRadius, litBorderPaint)
                    degreePaint.color = 0xAA000000.toInt()
                    namePaint.color = 0xFF000000.toInt()
                }
                isRoot -> {
                    canvas.drawRoundRect(r, cornerRadius, cornerRadius, rootFillPaint)
                    canvas.drawRoundRect(r, cornerRadius, cornerRadius, rootBorderPaint)
                    degreePaint.color = 0xCCFFD27A.toInt()
                    namePaint.color = 0xFFFFD27A.toInt()
                }
                else -> {
                    canvas.drawRoundRect(r, cornerRadius, cornerRadius, normalFillPaint)
                    canvas.drawRoundRect(r, cornerRadius, cornerRadius, normalBorderPaint)
                    degreePaint.color = 0xB8A8A8B6.toInt()
                    namePaint.color = 0xFFECECF1.toInt()
                }
            }

            canvas.drawText(cellDegreeLabels[cell], r.left + inset, r.top + inset + 10f * density, degreePaint)
            canvas.drawText(cellLabels[cell], r.left + inset, r.bottom - inset - 4f * density, namePaint)
        }
    }
}
