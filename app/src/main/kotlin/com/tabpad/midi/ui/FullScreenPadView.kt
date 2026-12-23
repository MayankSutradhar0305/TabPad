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
import android.view.MotionEvent
import android.view.View
import com.tabpad.core.LatencyAccumulator
import com.tabpad.core.LatencyStatsSnapshot
import com.tabpad.core.MidiEncoder
import com.tabpad.midi.NativeMidiBridge

/**
 * Phase 0 Link Gate performance View.
 * Strictly obeys Hot-Path Rules 1-9:
 * - Direct View.onTouchEvent with 10-pointer ID tracking
 * - Zero allocations / boxing / lambdas / logging in onTouchEvent and onDraw
 * - MIDI send executes BEFORE state mutation and dirty-rect invalidation
 */
class FullScreenPadView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    companion object {
        private const val MAX_POINTERS = 10
        private const val NOTE_NUMBER = 36
        private const val CHANNEL_STATUS_NOTE_ON = 0x99 // Note On, Ch 10 (0-based 9)
        private const val CHANNEL_STATUS_NOTE_OFF = 0x89 // Note Off, Ch 10 (0-based 9)
        private const val FIXED_VELOCITY = 100
        private const val PAD_TITLE = "PAD 1 · KICK"
        private const val PAD_HINT = "NOTE 36 · CH 10 · VEL 100"
        private val COUNT_LABELS = Array(MAX_POINTERS + 1) { "FINGERS: $it" }
    }

    @Volatile
    var unbufferedDispatchEnabled: Boolean = true

    private val pointerIds = IntArray(MAX_POINTERS) { -1 }
    private val pointerActive = BooleanArray(MAX_POINTERS)
    private var activeCount = 0

    private val deliveryMsStats = LatencyAccumulator()
    private val handoffUsStats = LatencyAccumulator()

    private val density = resources.displayMetrics.density
    private val cornerRadius = 16f * density
    private val marginPx = 14f * density

    private val padRect = RectF()
    private val dirtyRect = Rect()

    private val bgPaint = Paint().apply {
        color = 0xFF000000.toInt()
        style = Paint.Style.FILL
    }
    private val idlePadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF101014.toInt()
        style = Paint.Style.FILL
    }
    private val activePadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFF453A.toInt()
        style = Paint.Style.FILL
    }
    private val idleBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF2A2A31.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val activeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
    }
    private val bottomBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x66FF453A
        style = Paint.Style.FILL
    }
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFECECF1.toInt()
        textAlign = Paint.Align.CENTER
        textSize = 42f * density
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    private val activeTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF000000.toInt()
        textAlign = Paint.Align.CENTER
        textSize = 42f * density
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFA8A8B6.toInt()
        textAlign = Paint.Align.CENTER
        textSize = 18f * density
        typeface = Typeface.MONOSPACE
    }
    private val activeHintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xDD000000.toInt()
        textAlign = Paint.Align.CENTER
        textSize = 18f * density
        typeface = Typeface.MONOSPACE
    }
    private val countPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFECECF1.toInt()
        textAlign = Paint.Align.CENTER
        textSize = 16f * density
        typeface = Typeface.MONOSPACE
    }

    init {
        isFocusable = false
        isClickable = true
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        padRect.set(marginPx, marginPx, (w - marginPx).coerceAtLeast(marginPx + 1f), (h - marginPx).coerceAtLeast(marginPx + 1f))
        dirtyRect.set(0, 0, w, h)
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
                val pid = event.getPointerId(idx)
                handlePointerDown(pid)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val idx = event.actionIndex
                val pid = event.getPointerId(idx)
                handlePointerUp(pid)
                return true
            }
            MotionEvent.ACTION_UP -> {
                val idx = event.actionIndex
                val pid = event.getPointerId(idx)
                handlePointerUp(pid)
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

    private fun handlePointerDown(pid: Int) {
        var slot = findSlotForPointer(pid)
        if (slot < 0) {
            slot = findFreeSlot()
        }
        if (slot < 0) return

        // Rule 3: Hand bytes to AMidi engine BEFORE any visual state update or invalidation
        val t0 = System.nanoTime()
        NativeMidiBridge.nativeSubmitShortMessage(
            CHANNEL_STATUS_NOTE_ON,
            NOTE_NUMBER,
            FIXED_VELOCITY,
            3,
            false,
            0
        )
        val dtUs = (System.nanoTime() - t0) / 1000L
        handoffUsStats.record(dtUs)

        if (!pointerActive[slot]) {
            pointerIds[slot] = pid
            pointerActive[slot] = true
            activeCount++
        }
        @Suppress("DEPRECATION")
        invalidate(dirtyRect)
    }

    private fun handlePointerUp(pid: Int) {
        val slot = findSlotForPointer(pid)
        if (slot < 0 || !pointerActive[slot]) return

        // Rule 3: MIDI Note Off first
        val t0 = System.nanoTime()
        NativeMidiBridge.nativeSubmitShortMessage(
            CHANNEL_STATUS_NOTE_OFF,
            NOTE_NUMBER,
            0,
            3,
            false,
            0
        )
        val dtUs = (System.nanoTime() - t0) / 1000L
        handoffUsStats.record(dtUs)

        pointerActive[slot] = false
        pointerIds[slot] = -1
        if (activeCount > 0) activeCount--
        @Suppress("DEPRECATION")
        invalidate(dirtyRect)
    }

    private fun releaseAllRemainingPointers() {
        var anyReleased = false
        for (i in 0 until MAX_POINTERS) {
            if (pointerActive[i]) {
                val t0 = System.nanoTime()
                NativeMidiBridge.nativeSubmitShortMessage(
                    CHANNEL_STATUS_NOTE_OFF,
                    NOTE_NUMBER,
                    0,
                    3,
                    false,
                    0
                )
                handoffUsStats.record((System.nanoTime() - t0) / 1000L)
                pointerActive[i] = false
                pointerIds[i] = -1
                anyReleased = true
            }
        }
        activeCount = 0
        if (anyReleased) {
            @Suppress("DEPRECATION")
            invalidate(dirtyRect)
        }
    }

    fun releaseVisualAndNotesOnInterrupt() {
        releaseAllRemainingPointers()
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
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val isDown = activeCount > 0
        canvas.drawRoundRect(
            padRect,
            cornerRadius,
            cornerRadius,
            if (isDown) activePadPaint else idlePadPaint
        )
        if (!isDown) {
            val accentHeight = 8f * density
            canvas.drawRoundRect(
                padRect.left + 8f * density,
                padRect.bottom - accentHeight - 6f * density,
                padRect.right - 8f * density,
                padRect.bottom - 6f * density,
                accentHeight / 2f,
                accentHeight / 2f,
                bottomBarPaint
            )
        }
        canvas.drawRoundRect(
            padRect,
            cornerRadius,
            cornerRadius,
            if (isDown) activeBorderPaint else idleBorderPaint
        )

        val cx = padRect.centerX()
        val cy = padRect.centerY()
        canvas.drawText(
            PAD_TITLE,
            cx,
            cy - 8f * density,
            if (isDown) activeTitlePaint else titlePaint
        )
        canvas.drawText(
            PAD_HINT,
            cx,
            cy + 30f * density,
            if (isDown) activeHintPaint else hintPaint
        )

        val safeCount = activeCount.coerceIn(0, MAX_POINTERS)
        countPaint.color = if (isDown) 0xFF000000.toInt() else 0xFFA8A8B6.toInt()
        canvas.drawText(
            COUNT_LABELS[safeCount],
            cx,
            padRect.top + 38f * density,
            countPaint
        )
    }
}
