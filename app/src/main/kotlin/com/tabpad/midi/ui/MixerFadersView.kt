package com.tabpad.midi.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.tabpad.core.MidiEncoder
import com.tabpad.midi.NativeMidiBridge
import kotlin.math.roundToInt

/**
 * Multi-touch 8-channel vertical fader bank custom View (CC 20..27 default on Channel 1).
 * Tracks up to 10 simultaneous fingers by pointer ID with arithmetic column resolution,
 * unbuffered dispatch, zero allocations on hot path, and per-column dirty invalidation.
 */
class MixerFadersView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface FaderListener {
        fun onFaderChanged(trackIndex0to7: Int, value0to127: Int)
    }

    companion object {
        const val TRACK_COUNT = 8
        private const val MAX_POINTERS = 10
        private val VALUE_STRINGS = Array(128) { "$it" }
    }

    var faderListener: FaderListener? = null
    @Volatile var unbufferedDispatchEnabled: Boolean = true
    @Volatile var faderChannel: Int = 1
    @Volatile var baseCc: Int = 20

    private val faderValues = IntArray(TRACK_COUNT) { 100 }
    private val faderNorm = FloatArray(TRACK_COUNT) { 100f / 127f }

    private val pointerIds = IntArray(MAX_POINTERS) { -1 }
    private val pointerTrack = IntArray(MAX_POINTERS) { -1 }

    private val density = resources.displayMetrics.density
    private val colGap = 8f * density
    private val cornerRadius = 12f * density
    private var colWidth = 100f
    private val trackRects = Array(TRACK_COUNT) { RectF() }
    private val dirtyRects = Array(TRACK_COUNT) { Rect() }
    private val fillRect = RectF()
    private val thumbRect = RectF()

    private val bgPaint = Paint().apply {
        color = 0xFF000000.toInt()
        style = Paint.Style.FILL
    }
    private val trackBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF101014.toInt()
        style = Paint.Style.FILL
    }
    private val tickPaint = Paint().apply {
        color = 0xFF1D1D23.toInt()
        strokeWidth = 1f * density
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF26262C.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x6E20C9A8
        style = Paint.Style.FILL
    }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFECECF1.toInt()
        style = Paint.Style.FILL
    }
    private val valueTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFECECF1.toInt()
        textAlign = Paint.Align.CENTER
        textSize = 18f * density
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }

    init {
        isFocusable = false
        isClickable = true
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    fun setFaderValues(values: IntArray) {
        val n = minOf(values.size, TRACK_COUNT)
        for (i in 0 until n) {
            var busy = false
            for (p in 0 until MAX_POINTERS) {
                if (pointerIds[p] >= 0 && pointerTrack[p] == i) {
                    busy = true
                    break
                }
            }
            if (!busy) {
                val v = values[i].coerceIn(0, 127)
                faderValues[i] = v
                faderNorm[i] = v / 127f
            }
        }
        invalidate()
    }

    override fun onDetachedFromWindow() {
        for (i in 0 until MAX_POINTERS) {
            pointerIds[i] = -1
            pointerTrack[i] = -1
        }
        super.onDetachedFromWindow()
    }

    fun set14BitEnabled(enabled: Boolean) {
        fourteenBitMode = enabled
    }

    @Volatile private var fourteenBitMode: Boolean = false
    private val lastFineLsb = IntArray(TRACK_COUNT) { -1 }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val totalGap = colGap * (TRACK_COUNT - 1)
        colWidth = ((w - totalGap) / TRACK_COUNT.toFloat()).coerceAtLeast(16f)
        val bottomLabelSpace = 34f * density
        val trackTop = 4f * density
        val trackBottom = (h - bottomLabelSpace).coerceAtLeast(trackTop + 40f)

        for (i in 0 until TRACK_COUNT) {
            val left = i * (colWidth + colGap)
            trackRects[i].set(left, trackTop, left + colWidth, trackBottom)
            dirtyRects[i].set(left.toInt().coerceAtLeast(0), 0, (left + colWidth).toInt().coerceAtMost(w), h)
        }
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
                val pid = event.getPointerId(idx)
                val x = event.getX(idx)
                val y = event.getY(idx)
                val col = hitTestColumn(x)
                bindPointerToTrack(pid, col)
                updateFader(col, y)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    val pid = event.getPointerId(i)
                    val track = trackForPointer(pid)
                    if (track in 0 until TRACK_COUNT) {
                        updateFader(track, event.getY(i))
                    }
                }
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val idx = event.actionIndex
                unbindPointer(event.getPointerId(idx))
                return true
            }
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                for (i in 0 until MAX_POINTERS) {
                    pointerIds[i] = -1
                    pointerTrack[i] = -1
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun hitTestColumn(x: Float): Int {
        val pitch = (colWidth + colGap).coerceAtLeast(1f)
        return ((x + colGap * 0.5f) / pitch).toInt().coerceIn(0, TRACK_COUNT - 1)
    }

    private fun bindPointerToTrack(pid: Int, track: Int) {
        for (i in 0 until MAX_POINTERS) {
            if (pointerIds[i] == pid) {
                pointerTrack[i] = track
                return
            }
        }
        for (i in 0 until MAX_POINTERS) {
            if (pointerIds[i] < 0) {
                pointerIds[i] = pid
                pointerTrack[i] = track
                return
            }
        }
    }

    private fun trackForPointer(pid: Int): Int {
        for (i in 0 until MAX_POINTERS) {
            if (pointerIds[i] == pid) return pointerTrack[i]
        }
        return -1
    }

    private fun unbindPointer(pid: Int) {
        for (i in 0 until MAX_POINTERS) {
            if (pointerIds[i] == pid) {
                pointerIds[i] = -1
                pointerTrack[i] = -1
                return
            }
        }
    }

    private fun updateFader(track: Int, y: Float) {
        val rect = trackRects[track]
        val span = (rect.height()).coerceAtLeast(1f)
        val norm = (1f - (y - rect.top) / span).coerceIn(0f, 1f)
        val val7 = (norm * 127f).roundToInt().coerceIn(0, 127)
        val status = MidiEncoder.STATUS_CONTROL_CHANGE or MidiEncoder.clampChannelIndex(faderChannel)
        val ccMsb = (baseCc + track) and 0x7F

        var dirty = false
        if (fourteenBitMode) {
            val val14 = (norm * 16383f).roundToInt().coerceIn(0, 16383)
            val msb = (val14 ushr 7) and 0x7F
            val lsb = val14 and 0x7F
            val ccLsb = (ccMsb + 32) and 0x7F
            if (msb != faderValues[track] || lsb != lastFineLsb[track]) {
                NativeMidiBridge.nativeSubmitShortMessage(status, ccMsb, msb, 3, true, val14)
                NativeMidiBridge.nativeSubmitShortMessage(status, ccLsb, lsb, 3, true, val14)
                faderValues[track] = msb
                lastFineLsb[track] = lsb
                dirty = true
            }
        } else if (val7 != faderValues[track]) {
            NativeMidiBridge.nativeSubmitShortMessage(status, ccMsb, val7, 3, true, val7)
            faderValues[track] = val7
            dirty = true
        }

        faderNorm[track] = norm
        if (dirty) {
            faderListener?.onFaderChanged(track, faderValues[track])
            @Suppress("DEPRECATION")
            invalidate(dirtyRects[track])
        } else {
            @Suppress("DEPRECATION")
            invalidate(dirtyRects[track])
        }
    }

    fun syncThemeColors(): Boolean {
        val nextBg = TabPadColors.bgArgb
        val nextTrack = TabPadColors.panelArgb
        val nextBorder = TabPadColors.borderArgb
        if (bgPaint.color == nextBg && trackBgPaint.color == nextTrack && borderPaint.color == nextBorder) return false
        bgPaint.color = nextBg
        trackBgPaint.color = nextTrack
        borderPaint.color = nextBorder
        return true
    }

    override fun onDraw(canvas: Canvas) {
        syncThemeColors()
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val thumbHalf = 7f * density
        val inset = 6f * density
        for (i in 0 until TRACK_COUNT) {
            val r = trackRects[i]
            canvas.drawRoundRect(r, cornerRadius, cornerRadius, trackBgPaint)

            val trackH = r.height()
            for (step in 1..9) {
                val ty = r.top + trackH * (step / 10f)
                canvas.drawLine(r.left + 2f, ty, r.right - 2f, ty, tickPaint)
            }

            val norm = faderNorm[i].coerceIn(0f, 1f)
            val topY = r.bottom - norm * trackH
            fillRect.set(r.left, topY, r.right, r.bottom)
            canvas.drawRoundRect(fillRect, cornerRadius, cornerRadius, fillPaint)

            val clampedThumbY = topY.coerceIn(r.top + thumbHalf + 2f, (r.bottom - thumbHalf - 2f).coerceAtLeast(r.top + thumbHalf))
            thumbRect.set(r.left + inset, clampedThumbY - thumbHalf, r.right - inset, clampedThumbY + thumbHalf)
            canvas.drawRoundRect(thumbRect, 5f * density, 5f * density, thumbPaint)

            canvas.drawRoundRect(r, cornerRadius, cornerRadius, borderPaint)

            canvas.drawText(
                VALUE_STRINGS[faderValues[i].coerceIn(0, 127)],
                r.centerX(),
                r.bottom + 24f * density,
                valueTextPaint
            )
        }
    }
}
