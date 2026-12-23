package com.tabpad.midi.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.tabpad.core.MidiEncoder
import com.tabpad.midi.NativeMidiBridge
import kotlin.math.roundToInt

/**
 * Custom View XY Pad (X = CC 74 default, Y = CC 71 default).
 * Obeys hot-path rules: unbuffered dispatch, zero alloc on touch/draw, MIDI before invalidate.
 */
class XyPadView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface ValueListener {
        fun onXyChanged(x7: Int, y7: Int)
    }

    var valueListener: ValueListener? = null
    @Volatile var unbufferedDispatchEnabled: Boolean = true
    @Volatile var springToCenter: Boolean = false
    @Volatile var channel1to16: Int = 1
    @Volatile var ccX: Int = MidiEncoder.CC_FILTER_CUTOFF
    @Volatile var ccY: Int = MidiEncoder.CC_RESONANCE
    @Volatile var dotColor: Int = 0xFF4096FF.toInt()
    @Volatile var showCornerLabels: Boolean = true

    private var normX = 0.5f
    private var normY = 0.5f
    private var lastSentX = -1
    private var lastSentY = -1
    private var activePointerId = -1

    private val density = resources.displayMetrics.density
    private val cornerRadius = 14f * density
    private val boundsRect = RectF()

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0B0B0E.toInt()
        style = Paint.Style.FILL
    }
    private val gridPaint = Paint().apply {
        color = 0xFF1D1D23.toInt()
        strokeWidth = 1f * density
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF26262C.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val crosshairPaint = Paint().apply {
        color = 0x55FFFFFF
        strokeWidth = 1.2f * density
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val puckPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val puckRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
    }
    private val cornerLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFA8A8B6.toInt()
        textSize = 12f * density
        typeface = Typeface.MONOSPACE
    }

    init {
        isFocusable = false
        isClickable = true
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    fun setNormalizedPosition(nx: Float, ny: Float, emitMidi: Boolean) {
        normX = nx.coerceIn(0f, 1f)
        normY = ny.coerceIn(0f, 1f)
        if (emitMidi) emitCurrent(force = false)
        invalidate()
    }

    fun syncExternalXy(x7: Int, y7: Int) {
        if (activePointerId >= 0) return
        val cx = x7.coerceIn(0, 127)
        val cy = y7.coerceIn(0, 127)
        if (lastSentX != cx || lastSentY != cy) {
            normX = cx / 127f
            normY = 1f - (cy / 127f)
            lastSentX = cx
            lastSentY = cy
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        if (activePointerId >= 0) {
            onReleased()
        }
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        boundsRect.set(1f, 1f, (w - 1f).coerceAtLeast(2f), (h - 1f).coerceAtLeast(2f))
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
                if (idx >= 0) {
                    updateFromPoint(event.getX(idx), event.getY(idx))
                }
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val idx = event.actionIndex
                if (event.getPointerId(idx) == activePointerId) {
                    onReleased()
                }
                return true
            }
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                onReleased()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun updateFromPoint(px: Float, py: Float) {
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        val nx = (px / w).coerceIn(0f, 1f)
        val ny = (py / h).coerceIn(0f, 1f)
        normX = nx
        normY = ny
        emitCurrent(force = false)
        invalidate()
    }

    private fun onReleased() {
        activePointerId = -1
        if (springToCenter) {
            normX = 0.5f
            normY = 0.5f
            emitCurrent(force = true)
            invalidate()
        }
    }

    private fun emitCurrent(force: Boolean) {
        val x7 = (normX * 127f).roundToInt().coerceIn(0, 127)
        val y7 = ((1f - normY) * 127f).roundToInt().coerceIn(0, 127)
        val chIdx = MidiEncoder.clampChannelIndex(channel1to16)
        val status = MidiEncoder.STATUS_CONTROL_CHANGE or chIdx

        var changed = false
        if (force || x7 != lastSentX) {
            lastSentX = x7
            NativeMidiBridge.nativeSubmitShortMessage(status, ccX and 0x7F, x7, 3, true, x7)
            changed = true
        }
        if (force || y7 != lastSentY) {
            lastSentY = y7
            NativeMidiBridge.nativeSubmitShortMessage(status, ccY and 0x7F, y7, 3, true, y7)
            changed = true
        }
        if (changed) {
            valueListener?.onXyChanged(x7, y7)
        }
    }

    fun syncThemeColors(): Boolean {
        val nextBg = TabPadColors.panelArgb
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
        canvas.drawRoundRect(boundsRect, cornerRadius, cornerRadius, bgPaint)

        val steps = if (w > 500f) 8 else 4
        for (i in 1 until steps) {
            val gx = w * (i.toFloat() / steps)
            val gy = h * (i.toFloat() / steps)
            canvas.drawLine(gx, 0f, gx, h, gridPaint)
            canvas.drawLine(0f, gy, w, gy, gridPaint)
        }

        val cx = normX * w
        val cy = normY * h
        canvas.drawLine(cx, 0f, cx, h, crosshairPaint)
        canvas.drawLine(0f, cy, w, cy, crosshairPaint)

        val r = if (w > 500f) 20f * density else 13f * density
        glowPaint.color = Color.argb(90, Color.red(dotColor), Color.green(dotColor), Color.blue(dotColor))
        canvas.drawCircle(cx, cy, r * 1.65f, glowPaint)

        puckPaint.color = dotColor
        canvas.drawCircle(cx, cy, r, puckPaint)
        canvas.drawCircle(cx, cy, r, puckRingPaint)

        if (showCornerLabels) {
            val xLabel = if (ccX == 74) "X = CC74" else "X = CC"
            val yLabel = if (ccY == 71) "Y = CC71" else "Y = CC"
            canvas.drawText(yLabel, 14f * density, 22f * density, cornerLabelPaint)
            canvas.drawText(xLabel, 14f * density, h - 12f * density, cornerLabelPaint)
        }

        canvas.drawRoundRect(boundsRect, cornerRadius, cornerRadius, borderPaint)
    }
}
