package com.santosh.jarvis

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class JarvisHologramView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class HudState { IDLE, LISTENING, THINKING }

    var hudState: HudState = HudState.IDLE
    private var angle = 0f

    private val ringPaint1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4.5f
    }
    private val ringPaint2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val ringPaint3 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 20f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        letterSpacing = 0.14f
    }

    private val rect = RectF()

    private val animator = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 6000L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            angle = it.animatedValue as Float
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f - 8f
        val maxR = min(width, height) * 0.36f

        val (primary, secondary, glow) = when (hudState) {
            HudState.IDLE -> Triple("#38BDF8", "#0EA5E9", "#BAE6FD")
            HudState.LISTENING -> Triple("#10B981", "#34D399", "#A7F3D0")
            HudState.THINKING -> Triple("#A855F7", "#22D3EE", "#E9D5FF")
        }

        ringPaint1.color = Color.parseColor(primary)
        ringPaint2.color = Color.parseColor(secondary)
        ringPaint3.color = Color.parseColor(glow)
        wavePaint.color = Color.parseColor(secondary)
        textPaint.color = Color.parseColor(glow)

        val speed = when (hudState) {
            HudState.IDLE -> 1f
            HudState.LISTENING -> 2.8f
            HudState.THINKING -> 2.2f
        }
        val pulse = 1f + 0.08f * sin(Math.toRadians((angle * 4f).toDouble())).toFloat()

        corePaint.shader = RadialGradient(
            cx, cy, maxR * 0.65f * pulse,
            intArrayOf(
                Color.parseColor(glow),
                Color.parseColor(secondary),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, maxR * 0.65f * pulse, corePaint)

        // Outer rotating arc segments
        val r1 = maxR
        rect.set(cx - r1, cy - r1, cx + r1, cy + r1)
        canvas.drawArc(rect, angle * speed, 72f, false, ringPaint1)
        canvas.drawArc(rect, angle * speed + 120f, 72f, false, ringPaint1)
        canvas.drawArc(rect, angle * speed + 240f, 72f, false, ringPaint1)

        // Middle counter-rotating arc
        val r2 = maxR * 0.78f
        rect.set(cx - r2, cy - r2, cx + r2, cy + r2)
        canvas.drawArc(rect, -angle * 1.4f * speed, 135f, false, ringPaint2)
        canvas.drawArc(rect, -angle * 1.4f * speed + 180f, 135f, false, ringPaint2)

        // Orbital dots on middle ring
        for (k in 0 until 2) {
            val orbRad = Math.toRadians((angle * 1.8f * speed + k * 180f).toDouble())
            val ox = cx + r2 * cos(orbRad).toFloat()
            val oy = cy + r2 * sin(orbRad).toFloat()
            canvas.drawCircle(ox, oy, 4.5f, ringPaint3)
        }

        // Inner tick circle
        val r3 = maxR * 0.56f
        for (i in 0 until 12) {
            val rad = Math.toRadians((i * 30f + angle * 0.8f).toDouble())
            val x1 = cx + (r3 - 5f) * cos(rad).toFloat()
            val y1 = cy + (r3 - 5f) * sin(rad).toFloat()
            val x2 = cx + (r3 + 5f) * cos(rad).toFloat()
            val y2 = cy + (r3 + 5f) * sin(rad).toFloat()
            canvas.drawLine(x1, y1, x2, y2, ringPaint3)
        }

        // Core label
        canvas.drawText("ALYA", cx, cy + 7f, textPaint)

        // Side holographic waveform bars
        val barCount = 8
        val amp = if (hudState == HudState.IDLE) 8f else 24f
        for (i in 0 until barCount) {
            val h = 6f + amp * abs(sin(Math.toRadians((angle * 5f + i * 42f).toDouble())).toFloat())
            val offsetX = maxR + 20f + i * 11f
            if (cx + offsetX < width - 10f) {
                canvas.drawLine(cx + offsetX, cy - h, cx + offsetX, cy + h, wavePaint)
                canvas.drawLine(cx - offsetX, cy - h, cx - offsetX, cy + h, wavePaint)
            }
        }
    }
}
