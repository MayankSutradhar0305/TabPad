package com.tabpad.midi.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.tabpad.core.BankId
import com.tabpad.core.DefaultPadLabels
import com.tabpad.core.LatencyAccumulator
import com.tabpad.core.LatencyStatsSnapshot
import com.tabpad.core.MidiEncoder
import com.tabpad.core.NoteTriggerMode
import com.tabpad.core.PadGridMath
import com.tabpad.core.VelocityMode
import com.tabpad.midi.NativeMidiBridge

/**
 * Hardware-accelerated 4x4 performance pad View (Pad 1 = bottom-left, Pad 16 = top-right).
 * Supports Momentary, Latch, Note Repeat (with Hold + dynamic drag expression),
 * S Pen pressure velocity & poly/channel aftertouch (Phase 3 ready), contact size calibration,
 * external MIDI LED feedback (Phase 4 ready), and mirrored left-hand column layout.
 */
class PadGridView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface PadFeedbackListener {
        fun onPadTriggered(padIndex0to15: Int, note: Int, channel: Int, velocity: Int, selectedOnly: Boolean)
        fun onPadEditRequested(padIndex0to15: Int)
        fun onPalmRejected(touchMajorPx: Float)
        fun onContactSample(touchMajorPx: Float)
    }

    companion object {
        private const val MAX_POINTERS = 10
        private const val PAD_COUNT = 16
        private val PAD_NUM_LABELS = Array(PAD_COUNT) { "${it + 1}" }
        private val NOTE_STRINGS = Array(128) { n -> "$n ${com.tabpad.core.TabPadPreset.noteNameWithOctave(n)}" }
        private val SIXTEEN_VEL_LABELS = Array(PAD_COUNT) { "${((it + 1) * 8).coerceAtMost(127)}" }
    }

    var feedbackListener: PadFeedbackListener? = null

    @Volatile var unbufferedDispatchEnabled: Boolean = true
    @Volatile var palmRejectionEnabled: Boolean = true
    @Volatile var palmThresholdPx: Float = 110f
    @Volatile var hapticsEnabled: Boolean = false
    @Volatile var aftertouchMode: Int = 0 // 0=Off, 1=Poly AT, 2=Channel Pressure

    @Volatile private var activeVelocityMode: VelocityMode = VelocityMode.FIXED
    @Volatile private var fullLevelToggle: Boolean = false
    @Volatile private var sixteenLevelsToggle: Boolean = false
    @Volatile private var noteRepeatToggle: Boolean = false
    @Volatile private var repeatHoldToggle: Boolean = false
    @Volatile private var editModeToggle: Boolean = false
    @Volatile private var fixedVelocity: Int = 100
    @Volatile private var invertPositionVelocity: Boolean = false
    @Volatile private var contactSoftPx: Float = 8f
    @Volatile private var contactHardPx: Float = 65f
    @Volatile private var selectedPadIndex: Int = 0
    @Volatile private var bankAccentColor: Int = BankId.A.accentArgb.toInt()
    @Volatile private var mirroredLayout: Boolean = false
    @Volatile private var externalFeedbackMask: Int = 0

    private val padNotes = IntArray(PAD_COUNT) { 36 + it }
    private val padChannels = IntArray(PAD_COUNT) { 10 }
    private val padLabels = Array(PAD_COUNT) { DefaultPadLabels.BANK_A[it] }
    private val padCustomColors = IntArray(PAD_COUNT) { 0 }
    private val padTriggerModes = Array(PAD_COUNT) { NoteTriggerMode.MOMENTARY }

    private val padDownCount = IntArray(PAD_COUNT)
    private val padFlashVelocity = IntArray(PAD_COUNT)
    private val padLatched = BooleanArray(PAD_COUNT)
    private val padLatchedNote = IntArray(PAD_COUNT) { -1 }
    private val padLatchedChannel = IntArray(PAD_COUNT) { -1 }
    private val repeatSlotActive = BooleanArray(PAD_COUNT)

    // Preallocated pointer tracking arrays (zero alloc on touch)
    private val pointerIds = IntArray(MAX_POINTERS) { -1 }
    private val pointerActive = BooleanArray(MAX_POINTERS)
    private val pointerPad = IntArray(MAX_POINTERS) { -1 }
    private val pointerNote = IntArray(MAX_POINTERS) { -1 }
    private val pointerChannel = IntArray(MAX_POINTERS) { -1 }
    private val pointerIsRepeat = BooleanArray(MAX_POINTERS)
    private val pointerLastVel = IntArray(MAX_POINTERS)
    private val pointerLastAt = IntArray(MAX_POINTERS) { -1 }

    private val deliveryMsStats = LatencyAccumulator()
    private val handoffUsStats = LatencyAccumulator()

    private val density = resources.displayMetrics.density
    private val gapPx = 8f * density
    private val cornerRadius = 14f * density
    private var gridLeft = 0f
    private var gridTop = 0f
    private var cellSize = 100f
    private val padRects = Array(PAD_COUNT) { RectF() }
    private val padDirtyRects = Array(PAD_COUNT) { Rect() }

    private val bgPaint = Paint().apply {
        color = 0xFF000000.toInt()
        style = Paint.Style.FILL
    }
    private val idleFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF131317.toInt()
        style = Paint.Style.FILL
    }
    private val idleBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF2A2A31.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val editSelectedBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
    }
    private val editIdleBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF6E6E7C.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val accentBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val activeGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val activeFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val activeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFB020.toInt()
        textSize = 10f * density
        textAlign = Paint.Align.RIGHT
        typeface = Typeface.MONOSPACE
    }
    private val topMetaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xC8ECECF1.toInt()
        textSize = 13f * density
        typeface = Typeface.MONOSPACE
    }
    private val topHintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xC8ECECF1.toInt()
        textSize = 13f * density
        textAlign = Paint.Align.RIGHT
        typeface = Typeface.MONOSPACE
    }
    private val padTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFECECF1.toInt()
        textSize = 25f * density
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    init {
        isFocusable = false
        isClickable = true
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    fun applyConfiguration(
        bank: BankId,
        baseNote: Int,
        padChannel: Int,
        velocityMode: VelocityMode,
        fullLevel: Boolean,
        sixteenLevels: Boolean,
        noteRepeat: Boolean,
        repeatHold: Boolean,
        editMode: Boolean,
        fixedVel: Int,
        invertPos: Boolean,
        contactSoft: Float,
        contactHard: Float,
        aftertouchModeCode: Int,
        selectedPad: Int,
        unbuffered: Boolean,
        palmRejection: Boolean,
        palmThreshPx: Float,
        haptics: Boolean,
        mirrored: Boolean,
        feedbackMask: Int,
        customLabels: Array<String>? = null,
        customNotes: IntArray? = null,
        customChannels: IntArray? = null,
        customColors: IntArray? = null,
        customTriggerModes: Array<NoteTriggerMode>? = null
    ) {
        val prevEdit = editModeToggle
        val prevRepeat = noteRepeatToggle
        val prevRepeatHold = repeatHoldToggle
        val prevMirrored = mirroredLayout
        val nextAccent = bank.accentArgb.toInt()
        val nextFixed = fixedVel.coerceIn(1, 127)
        val nextSelected = selectedPad.coerceIn(0, PAD_COUNT - 1)

        var changed = (bankAccentColor != nextAccent) ||
            (activeVelocityMode != velocityMode) ||
            (fullLevelToggle != fullLevel) ||
            (sixteenLevelsToggle != sixteenLevels) ||
            (noteRepeatToggle != noteRepeat) ||
            (repeatHoldToggle != repeatHold) ||
            (editModeToggle != editMode) ||
            (fixedVelocity != nextFixed) ||
            (invertPositionVelocity != invertPos) ||
            (mirroredLayout != mirrored) ||
            (externalFeedbackMask != feedbackMask) ||
            (editMode && selectedPadIndex != nextSelected)

        bankAccentColor = nextAccent
        activeVelocityMode = velocityMode
        fullLevelToggle = fullLevel
        sixteenLevelsToggle = sixteenLevels
        noteRepeatToggle = noteRepeat
        repeatHoldToggle = repeatHold
        editModeToggle = editMode
        fixedVelocity = nextFixed
        invertPositionVelocity = invertPos
        contactSoftPx = contactSoft
        contactHardPx = contactHard
        aftertouchMode = aftertouchModeCode
        selectedPadIndex = nextSelected
        unbufferedDispatchEnabled = unbuffered
        palmRejectionEnabled = palmRejection
        palmThresholdPx = palmThreshPx
        hapticsEnabled = haptics
        mirroredLayout = mirrored
        externalFeedbackMask = feedbackMask

        val defLabels = DefaultPadLabels.labelsForBank(bank)
        for (i in 0 until PAD_COUNT) {
            val nn = customNotes?.getOrNull(i)?.coerceIn(0, 127) ?: PadGridMath.noteForBankPad(baseNote, i)
            val nc = customChannels?.getOrNull(i)?.coerceIn(1, 16) ?: padChannel.coerceIn(1, 16)
            val nl = customLabels?.getOrNull(i)?.ifBlank { defLabels[i] } ?: defLabels[i]
            val ncol = customColors?.getOrNull(i) ?: 0
            val nm = customTriggerModes?.getOrNull(i) ?: NoteTriggerMode.MOMENTARY
            if (padNotes[i] != nn || padChannels[i] != nc || padLabels[i] != nl || padCustomColors[i] != ncol || padTriggerModes[i] != nm) {
                padNotes[i] = nn
                padChannels[i] = nc
                padLabels[i] = nl
                padCustomColors[i] = ncol
                padTriggerModes[i] = nm
                changed = true
            }
        }

        if ((!prevEdit && editMode) || (prevRepeat && !noteRepeat)) {
            releaseAllActiveNotes()
            changed = true
        } else if (prevRepeatHold && !repeatHold && noteRepeat) {
            for (i in 0 until PAD_COUNT) {
                if (repeatSlotActive[i] && padDownCount[i] == 0) {
                    NativeMidiBridge.nativeSetRepeatSlot(i, false, padChannels[i], padNotes[i], 0)
                    repeatSlotActive[i] = false
                    padLatched[i] = false
                    changed = true
                }
            }
        }
        if (prevMirrored != mirrored && width > 0 && height > 0) {
            computePadGeometry(width, height)
            changed = true
        }
        if (syncThemeColors()) {
            changed = true
        }
        if (changed) {
            invalidate()
        }
    }

    fun syncThemeColors(): Boolean {
        val nextBg = TabPadColors.bgArgb
        val nextBorder = TabPadColors.borderArgb
        if (bgPaint.color == nextBg && idleBorderPaint.color == nextBorder) return false
        bgPaint.color = nextBg
        idleBorderPaint.color = nextBorder
        return true
    }

    override fun onDetachedFromWindow() {
        releaseAllRemainingPointers()
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val side = minOf(w, h).coerceAtLeast(200)
        setMeasuredDimension(side, side)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        computePadGeometry(w, h)
    }

    private fun computePadGeometry(w: Int, h: Int) {
        val side = minOf(w, h).toFloat().coerceAtLeast(64f)
        gridLeft = (w - side) * 0.5f
        gridTop = (h - side) * 0.5f
        cellSize = ((side - gapPx * 3f) / 4f).coerceAtLeast(8f)

        val glowMargin = (10f * density).toInt()
        for (padIdx in 0 until PAD_COUNT) {
            val logicalRow = padIdx / 4
            val rawCol = padIdx % 4
            val col = if (mirroredLayout) (3 - rawCol) else rawCol
            val visRow = 3 - logicalRow
            val left = gridLeft + col * (cellSize + gapPx)
            val top = gridTop + visRow * (cellSize + gapPx)
            padRects[padIdx].set(left, top, left + cellSize, top + cellSize)
            padDirtyRects[padIdx].set(
                (left - glowMargin).toInt().coerceAtLeast(0),
                (top - glowMargin).toInt().coerceAtLeast(0),
                (left + cellSize + glowMargin).toInt().coerceAtMost(w),
                (top + cellSize + glowMargin).toInt().coerceAtMost(h)
            )
        }
    }

    private fun hitTestPadAccountingMirror(x: Float, y: Float): Int {
        val raw = PadGridMath.hitTestPad(x, y, gridLeft, gridTop, cellSize, gapPx)
        if (!mirroredLayout) return raw
        val row = raw / 4
        val col = raw % 4
        return row * 4 + (3 - col)
    }

    override fun performClick(): Boolean = super.performClick()

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val deliveryMs = (SystemClock.uptimeMillis() - event.eventTime).coerceAtLeast(0L)
        deliveryMsStats.record(deliveryMs)

        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN && unbufferedDispatchEnabled) {
            requestUnbufferedDispatch(event)
        }

        when (action) {
            MotionEvent.ACTION_DOWN,
            MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = event.actionIndex
                val touchMajor = event.getTouchMajor(idx)
                if (palmRejectionEnabled && touchMajor > palmThresholdPx) {
                    feedbackListener?.onPalmRejected(touchMajor)
                    return true
                }
                feedbackListener?.onContactSample(touchMajor)
                val pid = event.getPointerId(idx)
                handlePointerDown(pid, event.getX(idx), event.getY(idx), touchMajor, idx, event)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                handlePointersMove(event)
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val idx = event.actionIndex
                handlePointerUp(event.getPointerId(idx))
                return true
            }
            MotionEvent.ACTION_UP -> {
                val idx = event.actionIndex
                handlePointerUp(event.getPointerId(idx))
                releaseAllRemainingPointers()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                releaseAllRemainingPointers()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun handlePointerDown(
        pid: Int,
        x: Float,
        y: Float,
        touchMajor: Float,
        actionIdx: Int,
        event: MotionEvent
    ) {
        val padIdx = hitTestPadAccountingMirror(x, y)

        if (editModeToggle) {
            selectedPadIndex = padIdx
            feedbackListener?.onPadTriggered(padIdx, padNotes[padIdx], padChannels[padIdx], 0, selectedOnly = true)
            feedbackListener?.onPadEditRequested(padIdx)
            invalidate()
            return
        }

        var slot = findSlotForPointer(pid)
        if (slot < 0) slot = findFreeSlot()
        if (slot < 0) return

        val is16Levels = sixteenLevelsToggle || activeVelocityMode == VelocityMode.SIXTEEN_LEVELS
        val triggerNote = if (is16Levels) padNotes[selectedPadIndex] else padNotes[padIdx]
        val triggerChannel = if (is16Levels) padChannels[selectedPadIndex] else padChannels[padIdx]

        val normY = PadGridMath.normalizedYWithinPad(y, gridTop, padIdx, cellSize, gapPx)
        val tool = event.getToolType(actionIdx)
        val stylusPressure = if (tool == MotionEvent.TOOL_TYPE_STYLUS || tool == MotionEvent.TOOL_TYPE_ERASER) {
            event.getPressure(actionIdx)
        } else {
            -1f
        }
        val velocity = PadGridMath.resolveVelocity(
            mode = activeVelocityMode,
            fullLevelToggle = fullLevelToggle,
            sixteenLevelsToggle = sixteenLevelsToggle,
            padIndex0to15 = padIdx,
            fixedVelocity = fixedVelocity,
            normYTopToBottom = normY,
            invertPosition = invertPositionVelocity,
            touchMajorPx = touchMajor,
            contactMinPx = contactSoftPx,
            contactMaxPx = contactHardPx,
            stylusPressure = stylusPressure
        )

        if (noteRepeatToggle) {
            val t0 = System.nanoTime()
            if (repeatHoldToggle && repeatSlotActive[padIdx]) {
                NativeMidiBridge.nativeSetRepeatSlot(padIdx, false, triggerChannel, triggerNote, 0)
                repeatSlotActive[padIdx] = false
                padLatched[padIdx] = false
            } else {
                NativeMidiBridge.nativeSetRepeatSlot(padIdx, true, triggerChannel, triggerNote, velocity)
                repeatSlotActive[padIdx] = true
                if (repeatHoldToggle) {
                    padLatched[padIdx] = true
                }
            }
            handoffUsStats.record((System.nanoTime() - t0) / 1000L)

            if (!pointerActive[slot]) {
                pointerIds[slot] = pid
                pointerActive[slot] = true
                pointerPad[slot] = padIdx
                pointerNote[slot] = triggerNote
                pointerChannel[slot] = triggerChannel
                pointerIsRepeat[slot] = true
                pointerLastVel[slot] = velocity
                padDownCount[padIdx]++
                padFlashVelocity[padIdx] = velocity
            }
            if (!is16Levels) selectedPadIndex = padIdx
            @Suppress("DEPRECATION")
            invalidate(padDirtyRects[padIdx])
            if (hapticsEnabled) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            feedbackListener?.onPadTriggered(padIdx, triggerNote, triggerChannel, velocity, selectedOnly = false)
            return
        }

        // Handle Latch pads cleanly (momentary OFF on second tap)
        if (padTriggerModes[padIdx] == NoteTriggerMode.LATCH) {
            val t0 = System.nanoTime()
            if (padLatched[padIdx]) {
                val offNote = padLatchedNote[padIdx].let { if (it in 0..127) it else triggerNote }
                val offCh = padLatchedChannel[padIdx].let { if (it in 1..16) it else triggerChannel }
                val statusOff = MidiEncoder.STATUS_NOTE_OFF or MidiEncoder.clampChannelIndex(offCh)
                NativeMidiBridge.nativeSubmitShortMessage(statusOff, offNote, 0, 3, false, 0)
                padLatched[padIdx] = false
                padLatchedNote[padIdx] = -1
                padLatchedChannel[padIdx] = -1
            } else {
                val statusOn = MidiEncoder.STATUS_NOTE_ON or MidiEncoder.clampChannelIndex(triggerChannel)
                NativeMidiBridge.nativeSubmitShortMessage(statusOn, triggerNote, velocity, 3, false, 0)
                padLatched[padIdx] = true
                padLatchedNote[padIdx] = triggerNote
                padLatchedChannel[padIdx] = triggerChannel
                padFlashVelocity[padIdx] = velocity
            }
            handoffUsStats.record((System.nanoTime() - t0) / 1000L)
            if (!is16Levels) selectedPadIndex = padIdx
            @Suppress("DEPRECATION")
            invalidate(padDirtyRects[padIdx])
            if (hapticsEnabled) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            feedbackListener?.onPadTriggered(padIdx, triggerNote, triggerChannel, velocity, selectedOnly = false)
            return
        }

        // Standard Momentary trigger: Note On BEFORE state & draw
        val statusByte = MidiEncoder.STATUS_NOTE_ON or MidiEncoder.clampChannelIndex(triggerChannel)
        val t0 = System.nanoTime()
        NativeMidiBridge.nativeSubmitShortMessage(statusByte, triggerNote, velocity, 3, false, 0)
        handoffUsStats.record((System.nanoTime() - t0) / 1000L)

        if (!pointerActive[slot]) {
            pointerIds[slot] = pid
            pointerActive[slot] = true
            pointerPad[slot] = padIdx
            pointerNote[slot] = triggerNote
            pointerChannel[slot] = triggerChannel
            pointerIsRepeat[slot] = false
            pointerLastVel[slot] = velocity
            pointerLastAt[slot] = -1
            padDownCount[padIdx]++
            padFlashVelocity[padIdx] = velocity
        }
        if (!is16Levels) selectedPadIndex = padIdx

        @Suppress("DEPRECATION")
        invalidate(padDirtyRects[padIdx])

        if (hapticsEnabled) {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
        feedbackListener?.onPadTriggered(padIdx, triggerNote, triggerChannel, velocity, selectedOnly = false)
    }

    private fun handlePointersMove(event: MotionEvent) {
        if (editModeToggle) return
        val ptrCount = event.pointerCount
        for (i in 0 until ptrCount) {
            val pid = event.getPointerId(i)
            val slot = findSlotForPointer(pid)
            if (slot < 0 || !pointerActive[slot]) continue

            val padIdx = pointerPad[slot]
            if (padIdx !in 0 until PAD_COUNT) continue

            // Dynamic repeat velocity modulation on slide/pressure
            if (pointerIsRepeat[slot] && repeatSlotActive[padIdx]) {
                val y = event.getY(i)
                val normY = PadGridMath.normalizedYWithinPad(y, gridTop, padIdx, cellSize, gapPx)
                val sty = if (event.getToolType(i) == MotionEvent.TOOL_TYPE_STYLUS) event.getPressure(i) else -1f
                val v = PadGridMath.resolveVelocity(
                    mode = activeVelocityMode,
                    fullLevelToggle = fullLevelToggle,
                    sixteenLevelsToggle = sixteenLevelsToggle,
                    padIndex0to15 = padIdx,
                    fixedVelocity = fixedVelocity,
                    normYTopToBottom = normY,
                    invertPosition = invertPositionVelocity,
                    touchMajorPx = event.getTouchMajor(i),
                    contactMinPx = contactSoftPx,
                    contactMaxPx = contactHardPx,
                    stylusPressure = sty
                )
                if (v != pointerLastVel[slot]) {
                    pointerLastVel[slot] = v
                    NativeMidiBridge.nativeSetRepeatSlot(padIdx, true, pointerChannel[slot], pointerNote[slot], v)
                }
            }

            // Phase 3 Aftertouch (Poly = 1, Channel = 2) when active (primarily S Pen or pressure)
            if (aftertouchMode > 0 && !pointerIsRepeat[slot]) {
                val tool = event.getToolType(i)
                val rawP = if (tool == MotionEvent.TOOL_TYPE_STYLUS) {
                    event.getPressure(i)
                } else {
                    (event.getPressure(i)).coerceIn(0f, 1f)
                }
                val atVal = (rawP * 127f).toInt().coerceIn(0, 127)
                if (atVal != pointerLastAt[slot]) {
                    pointerLastAt[slot] = atVal
                    val chIdx = MidiEncoder.clampChannelIndex(pointerChannel[slot])
                    if (aftertouchMode == 1) {
                        NativeMidiBridge.nativeSubmitShortMessage(
                            MidiEncoder.STATUS_POLY_AFTERTOUCH or chIdx,
                            pointerNote[slot],
                            atVal,
                            3,
                            true,
                            atVal
                        )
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
    }

    private fun handlePointerUp(pid: Int) {
        val slot = findSlotForPointer(pid)
        if (slot < 0 || !pointerActive[slot]) return

        val padIdx = pointerPad[slot]
        val note = pointerNote[slot]
        val ch = pointerChannel[slot]
        val isRep = pointerIsRepeat[slot]

        if (!isRep && note in 0..127 && ch in 1..16) {
            val statusByte = MidiEncoder.STATUS_NOTE_OFF or MidiEncoder.clampChannelIndex(ch)
            val t0 = System.nanoTime()
            NativeMidiBridge.nativeSubmitShortMessage(statusByte, note, 0, 3, false, 0)
            handoffUsStats.record((System.nanoTime() - t0) / 1000L)
        }

        pointerActive[slot] = false
        pointerIds[slot] = -1
        pointerPad[slot] = -1
        pointerNote[slot] = -1
        pointerChannel[slot] = -1
        pointerIsRepeat[slot] = false
        pointerLastAt[slot] = -1

        if (padIdx in 0 until PAD_COUNT) {
            if (padDownCount[padIdx] > 0) padDownCount[padIdx]--
            if (isRep && !repeatHoldToggle && padDownCount[padIdx] == 0) {
                NativeMidiBridge.nativeSetRepeatSlot(padIdx, false, ch, note, 0)
                repeatSlotActive[padIdx] = false
            }
            @Suppress("DEPRECATION")
            invalidate(padDirtyRects[padIdx])
        }
    }

    private fun releaseAllRemainingPointers() {
        var any = false
        for (slot in 0 until MAX_POINTERS) {
            if (pointerActive[slot]) {
                val padIdx = pointerPad[slot]
                val note = pointerNote[slot]
                val ch = pointerChannel[slot]
                val isRep = pointerIsRepeat[slot]
                if (!isRep && note in 0..127 && ch in 1..16) {
                    val statusByte = MidiEncoder.STATUS_NOTE_OFF or MidiEncoder.clampChannelIndex(ch)
                    val t0 = System.nanoTime()
                    NativeMidiBridge.nativeSubmitShortMessage(statusByte, note, 0, 3, false, 0)
                    handoffUsStats.record((System.nanoTime() - t0) / 1000L)
                } else if (isRep && !repeatHoldToggle && padIdx in 0 until PAD_COUNT) {
                    NativeMidiBridge.nativeSetRepeatSlot(padIdx, false, ch, note, 0)
                    repeatSlotActive[padIdx] = false
                }
                pointerActive[slot] = false
                pointerIds[slot] = -1
                pointerPad[slot] = -1
                pointerNote[slot] = -1
                pointerChannel[slot] = -1
                pointerIsRepeat[slot] = false
                pointerLastAt[slot] = -1
                any = true
            }
        }
        for (i in 0 until PAD_COUNT) padDownCount[i] = 0
        if (any) invalidate()
    }

    fun releaseAllActiveNotes() {
        releaseAllRemainingPointers()
        var clearedLatchOrRepeat = false
        for (i in 0 until PAD_COUNT) {
            if (padLatched[i]) {
                val n = padLatchedNote[i]
                val c = padLatchedChannel[i]
                if (n in 0..127 && c in 1..16) {
                    NativeMidiBridge.nativeSubmitShortMessage(
                        MidiEncoder.STATUS_NOTE_OFF or MidiEncoder.clampChannelIndex(c),
                        n,
                        0,
                        3,
                        false,
                        0
                    )
                }
                padLatched[i] = false
                padLatchedNote[i] = -1
                padLatchedChannel[i] = -1
                clearedLatchOrRepeat = true
            }
            if (repeatSlotActive[i]) {
                repeatSlotActive[i] = false
                clearedLatchOrRepeat = true
            }
        }
        NativeMidiBridge.nativeClearAllRepeatSlots()
        if (clearedLatchOrRepeat) invalidate()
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

    fun readDeliveryMsStats(): LatencyStatsSnapshot = deliveryMsStats.snapshot()

    fun readHandoffUsStats(): LatencyStatsSnapshot = handoffUsStats.snapshot()

    fun resetLatencyStats() {
        deliveryMsStats.reset()
        handoffUsStats.reset()
    }

    override fun onDraw(canvas: Canvas) {
        syncThemeColors()
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val padInset = 12f * density
        val barInset = 8f * density
        val barHeight = 5f * density
        val is16Levels = sixteenLevelsToggle || activeVelocityMode == VelocityMode.SIXTEEN_LEVELS

        for (i in 0 until PAD_COUNT) {
            val rect = padRects[i]
            val accent = if (padCustomColors[i] != 0) padCustomColors[i] else bankAccentColor
            val extFbLit = (externalFeedbackMask and (1 shl i)) != 0
            val isLit = padDownCount[i] > 0 || padLatched[i] || repeatSlotActive[i] || extFbLit
            val vel = if (extFbLit && padDownCount[i] == 0) 110 else padFlashVelocity[i].coerceIn(1, 127)

            if (isLit) {
                val intensity = 0.28f + 0.72f * (vel / 127f)
                val r = Color.red(accent)
                val g = Color.green(accent)
                val b = Color.blue(accent)

                activeGlowPaint.color = Color.argb((120 * intensity).toInt(), r, g, b)
                canvas.drawRoundRect(
                    rect.left - 4f * density,
                    rect.top - 4f * density,
                    rect.right + 4f * density,
                    rect.bottom + 4f * density,
                    cornerRadius + 4f * density,
                    cornerRadius + 4f * density,
                    activeGlowPaint
                )

                val fillAlpha = (95 + (160 * (vel / 127f)).toInt()).coerceIn(95, 255)
                activeFillPaint.color = Color.argb(fillAlpha, r, g, b)
                canvas.drawRoundRect(rect, cornerRadius, cornerRadius, activeFillPaint)
                canvas.drawRoundRect(rect, cornerRadius, cornerRadius, activeBorderPaint)

                val brightBg = vel >= 70
                topMetaPaint.color = if (brightBg) 0xCC000000.toInt() else 0xFFECECF1.toInt()
                topHintPaint.color = if (brightBg) 0xCC000000.toInt() else 0xFFECECF1.toInt()
                padTitlePaint.color = if (brightBg) 0xFF000000.toInt() else 0xFFECECF1.toInt()
            } else {
                canvas.drawRoundRect(rect, cornerRadius, cornerRadius, idleFillPaint)

                accentBarPaint.color = Color.argb(102, Color.red(accent), Color.green(accent), Color.blue(accent))
                canvas.drawRoundRect(
                    rect.left + barInset,
                    rect.bottom - barHeight - 4f * density,
                    rect.right - barInset,
                    rect.bottom - 4f * density,
                    barHeight * 0.5f,
                    barHeight * 0.5f,
                    accentBarPaint
                )

                val borderPaint = when {
                    editModeToggle && selectedPadIndex == i -> editSelectedBorderPaint
                    editModeToggle -> editIdleBorderPaint
                    else -> idleBorderPaint
                }
                canvas.drawRoundRect(rect, cornerRadius, cornerRadius, borderPaint)

                topMetaPaint.color = 0xC8A8A8B6.toInt()
                topHintPaint.color = 0xC8A8A8B6.toInt()
                padTitlePaint.color = 0xFFECECF1.toInt()
            }

            canvas.drawText(
                PAD_NUM_LABELS[i],
                rect.left + padInset,
                rect.top + padInset + 11f * density,
                topMetaPaint
            )

            val hintText = if (is16Levels) "vel" else NOTE_STRINGS[padNotes[i].coerceIn(0, 127)]
            canvas.drawText(
                hintText,
                rect.right - padInset,
                rect.top + padInset + 11f * density,
                topHintPaint
            )

            if (padTriggerModes[i] == NoteTriggerMode.LATCH) {
                canvas.drawText("LATCH", rect.right - padInset, rect.bottom - padInset - 8f * density, badgePaint)
            }

            val labelText = if (is16Levels) SIXTEEN_VEL_LABELS[i] else padLabels[i]
            canvas.drawText(
                labelText,
                rect.left + padInset,
                rect.bottom - padInset - 6f * density,
                padTitlePaint
            )
        }
    }
}
