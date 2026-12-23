package com.tabpad.midi.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.tabpad.core.MidiEncoder
import com.tabpad.midi.NativeMidiBridge
import kotlin.math.roundToInt

/**
 * Reusable Pitch Bend (14-bit bipolar, spring-to-center) and Mod Wheel (CC 1) ribbon strip.
 */
class RibbonStripView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class Mode {
        PITCH_BEND,
        MOD_WHEEL
    }

    enum class Orientation {
        HORIZONTAL,
        VERTICAL
    }

    interface ValueListener {
        fun onValueChanged(rawValue: Int) // 0..16383 for PitchBend, 0..127 for ModWheel
    }

    var valueListener: ValueListener? = null
    @Volatile var mode: Mode = Mode.PITCH_BEND
        set(value) {
            if (field != value) {
                field = value
                if (activePointerId < 0) {
                    norm = if (value == Mode.PITCH_BEND) 0.5f else 0f
                    lastSentRaw = -1
                    invalidate()
                }
            }
        }
    @Volatile var orientation: Orientation = Orientation.HORIZONTAL
    @Volatile var unbufferedDispatchEnabled: Boolean = true
    @Volatile var channel1to16: Int = 1
    @Volatile var modCc: Int = MidiEncoder.CC_MOD_WHEEL
    @Volatile var accentColor: Int = 0xFF4096FF.toInt()

    private var norm = 0.5f // 0..1 (horizontal left->right, vertical bottom->top)
    private var lastSentRaw = -1
    private var activePointerId = -1

    private val density = resources.displayMetrics.density
    private val cornerRadius = 12f * density
    private val outerRect = RectF()
    private val fillRect = RectF()
    private val thumbRect = RectF()

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0E0E11.toInt()
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF26262C.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val centerPaint = Paint().apply {
        color = 0xFF52525E.toInt()
        strokeWidth = 2f * density
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    init {
        isFocusable = false
        isClickable = true
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    fun resetDefault() {
        norm = if (mode == Mode.PITCH_BEND) 0.5f else 0f
        invalidate()
    }

    fun syncExternalRawValue(rawValue: Int) {
        if (activePointerId >= 0) return
        val nextNorm = if (mode == Mode.PITCH_BEND) {
            (rawValue.coerceIn(0, 16383) / 16383f)
        } else {
            (rawValue.coerceIn(0, 127) / 127f)
        }
        if (lastSentRaw != rawValue || kotlin.math.abs(norm - nextNorm) > 0.002f) {
            norm = nextNorm
            lastSentRaw = rawValue
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        if (activePointerId >= 0) {
            handleRelease()
        }
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        outerRect.set(1f, 1f, (w - 1f).coerceAtLeast(2f), (h - 1f).coerceAtLeast(2f))
    }

    override fun performClick(): Boolean = super.performClick()

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN && unbufferedDispatchEnabled) {
            requestUnbufferedDispatch(event)
        }
        when (action) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0)
                updateFromPoint(event.getX(0), event.getY(0))
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = event.actionIndex
                activePointerId = event.getPointerId(idx)
                updateFromPoint(event.getX(idx), event.getY(idx))
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val idx = if (activePointerId >= 0) event.findPointerIndex(activePointerId) else 0
                if (idx >= 0) updateFromPoint(event.getX(idx), event.getY(idx))
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val idx = event.actionIndex
                if (event.getPointerId(idx) == activePointerId) handleRelease()
                return true
            }
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                handleRelease()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun updateFromPoint(x: Float, y: Float) {
        val rawNorm = if (orientation == Orientation.HORIZONTAL) {
            x / width.toFloat().coerceAtLeast(1f)
        } else {
            1f - (y / height.toFloat().coerceAtLeast(1f))
        }
        norm = rawNorm.coerceIn(0f, 1f)
        emitCurrent(force = false)
        invalidate()
    }

    private fun handleRelease() {
        activePointerId = -1
        if (mode == Mode.PITCH_BEND) {
            norm = 0.5f
            emitCurrent(force = true)
            invalidate()
        }
    }

    private fun emitCurrent(force: Boolean) {
        val chIdx = MidiEncoder.clampChannelIndex(channel1to16)
        if (mode == Mode.PITCH_BEND) {
            val pb = (norm * 16383f).roundToInt().coerceIn(0, 16383)
            if (force || pb != lastSentRaw) {
                lastSentRaw = pb
                val status = MidiEncoder.STATUS_PITCH_BEND or chIdx
                val lsb = pb and 0x7F
                val msb = (pb ushr 7) and 0x7F
                NativeMidiBridge.nativeSubmitShortMessage(status, lsb, msb, 3, true, pb)
                valueListener?.onValueChanged(pb)
            }
        } else {
            val v7 = (norm * 127f).roundToInt().coerceIn(0, 127)
            if (force || v7 != lastSentRaw) {
                lastSentRaw = v7
                val status = MidiEncoder.STATUS_CONTROL_CHANGE or chIdx
                NativeMidiBridge.nativeSubmitShortMessage(status, modCc and 0x7F, v7, 3, true, v7)
                valueListener?.onValueChanged(v7)
            }
        }
    }

    fun syncThemeColors(): Boolean {
        val nextBg = TabPadColors.controlArgb
        val nextBorder = TabPadColors.borderArgb
        if (bgPaint.color == nextBg && borderPaint.color == nextBorder) return false
        bgPaint.color = nextBg
        borderPaint.color = nextBorder
        return true
    }

    override fun onDraw(canvas: Canvas) {
        syncThemeColors()
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawRoundRect(outerRect, cornerRadius, cornerRadius, bgPaint)

        val pad = 7f * density
        val thumbHalf = 5f * density
        fillPaint.color = Color.argb(90, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
        thumbPaint.color = accentColor

        if (orientation == Orientation.HORIZONTAL) {
            val cx = w * norm
            if (mode == Mode.PITCH_BEND) {
                val mid = w * 0.5f
                canvas.drawLine(mid, pad, mid, h - pad, centerPaint)
                fillRect.set(minOf(mid, cx), pad, maxOf(mid, cx), h - pad)
            } else {
                fillRect.set(pad, pad, cx.coerceAtLeast(pad), h - pad)
            }
            canvas.drawRoundRect(fillRect, 4f * density, 4f * density, fillPaint)
            val tx = cx.coerceIn(pad + thumbHalf, (w - pad - thumbHalf).coerceAtLeast(pad + thumbHalf))
            thumbRect.set(tx - thumbHalf, pad, tx + thumbHalf, h - pad)
            canvas.drawRoundRect(thumbRect, thumbHalf, thumbHalf, thumbPaint)
        } else {
            val cy = h * (1f - norm)
            if (mode == Mode.PITCH_BEND) {
                val mid = h * 0.5f
                canvas.drawLine(pad, mid, w - pad, mid, centerPaint)
                fillRect.set(pad, minOf(mid, cy), w - pad, maxOf(mid, cy))
            } else {
                fillRect.set(pad, cy.coerceAtMost(h - pad), w - pad, h - pad)
            }
            canvas.drawRoundRect(fillRect, 4f * density, 4f * density, fillPaint)
            val ty = cy.coerceIn(pad + thumbHalf, (h - pad - thumbHalf).coerceAtLeast(pad + thumbHalf))
            thumbRect.set(pad, ty - thumbHalf, w - pad, ty + thumbHalf)
            canvas.drawRoundRect(thumbRect, thumbHalf, thumbHalf, thumbPaint)
        }

        canvas.drawRoundRect(outerRect, cornerRadius, cornerRadius, borderPaint)
    }
}
