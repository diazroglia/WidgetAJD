package com.example.weatherwidget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/**
 * Horizontal bar showing a day's min–max range against the whole forecast's range,
 * tinted from cold to hot. Optionally marks the current temperature with a dot.
 */
class TempRangeBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var scaleMin = 0.0
    private var scaleMax = 1.0
    private var dayMin = 0.0
    private var dayMax = 0.0
    private var current: Double? = null

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x26FFFFFF }
    private val rangePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val dotStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF151B27.toInt()
        style = Paint.Style.STROKE
    }
    private val rect = RectF()

    fun setRange(scaleMin: Double, scaleMax: Double, dayMin: Double, dayMax: Double, current: Double? = null) {
        this.scaleMin = scaleMin
        this.scaleMax = if (scaleMax > scaleMin) scaleMax else scaleMin + 1
        this.dayMin = dayMin
        this.dayMax = dayMax
        this.current = current
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        // Thinner than the view so the current-temperature dot fits without clipping.
        val barHeight = height * 0.4f
        val radius = barHeight / 2
        val top = (height - barHeight) / 2
        val left = paddingLeft + radius
        val usable = width - paddingLeft - paddingRight - 2 * radius

        rect.set(paddingLeft.toFloat(), top, (width - paddingRight).toFloat(), top + barHeight)
        canvas.drawRoundRect(rect, radius, radius, trackPaint)

        val startX = left + usable * fraction(dayMin) - radius
        val endX = left + usable * fraction(dayMax) + radius
        rangePaint.shader = LinearGradient(
            startX, 0f, endX, 0f,
            colorFor(dayMin), colorFor(dayMax),
            Shader.TileMode.CLAMP
        )
        rect.set(startX, top, endX, top + barHeight)
        canvas.drawRoundRect(rect, radius, radius, rangePaint)

        current?.let {
            val x = left + usable * fraction(it.coerceIn(dayMin, dayMax))
            val dotRadius = barHeight * 0.85f
            dotStrokePaint.strokeWidth = barHeight * 0.35f
            canvas.drawCircle(x, height / 2f, dotRadius, dotStrokePaint)
            canvas.drawCircle(x, height / 2f, dotRadius, dotPaint)
        }
    }

    private fun fraction(temp: Double): Float =
        ((temp - scaleMin) / (scaleMax - scaleMin)).coerceIn(0.0, 1.0).toFloat()

    // Color stops in °C: icy blue → teal → green → yellow → orange → red.
    private fun colorFor(temp: Double): Int {
        val stops = doubleArrayOf(0.0, 10.0, 18.0, 24.0, 30.0, 36.0)
        val colors = intArrayOf(
            0xFF5AC8FA.toInt(), 0xFF4FD1C5.toInt(), 0xFF8BD66B.toInt(),
            0xFFFFD43B.toInt(), 0xFFFF9F43.toInt(), 0xFFFF5E57.toInt()
        )
        if (temp <= stops.first()) return colors.first()
        if (temp >= stops.last()) return colors.last()
        val i = stops.indexOfFirst { it > temp }
        val t = ((temp - stops[i - 1]) / (stops[i] - stops[i - 1])).toFloat()
        return blend(colors[i - 1], colors[i], t)
    }

    private fun blend(from: Int, to: Int, t: Float): Int {
        fun channel(shift: Int): Int {
            val a = (from shr shift) and 0xFF
            val b = (to shr shift) and 0xFF
            return (a + (b - a) * t).toInt()
        }
        return Color.argb(255, channel(16), channel(8), channel(0))
    }
}
