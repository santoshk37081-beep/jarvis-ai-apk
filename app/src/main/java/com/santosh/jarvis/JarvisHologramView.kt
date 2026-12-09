package com.santosh.jarvis

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class JarvisHologramView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var isActiveMode: Boolean = false
    private var angle = 0f

    private val ringPaint1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        color = Color.parseColor("#38BDF8")
    }
    private val ringPaint2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.parseColor("#0EA5E9")
    }
    private val ringPaint3 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.parseColor("#7DD3FC")
    }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#22D3EE")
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
        val speed = if (isActiveMode) 2.5f else 1f
        val pulse = 1f + 0.06f * sin(Math.toRadians((angle * 4f).toDouble())).toFloat()

        // Glowing core radial gradient
        corePaint.shader = RadialGradient(
            cx, cy, maxR * 0.65f * pulse,
            intArrayOf(
                Color.parseColor("#BAE6FD"),
                Color.parseColor("#0284C7"),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, maxR * 0.65f * pulse, corePaint)

        // Outer rotating arc segments
        val r1 = maxR
        rect.set(cx - r1, cy - r1, cx + r1, cy + r1)
        canvas.drawArc(rect, angle * speed, 75f, false, ringPaint1)
        canvas.drawArc(rect, angle * speed + 120f, 75f, false, ringPaint1)
        canvas.drawArc(rect, angle * speed + 240f, 75f, false, ringPaint1)

        // Middle counter-rotating dashed arc
        val r2 = maxR * 0.78f
        rect.set(cx - r2, cy - r2, cx + r2, cy + r2)
        canvas.drawArc(rect, -angle * 1.4f * speed, 140f, false, ringPaint2)
        canvas.drawArc(rect, -angle * 1.4f * speed + 180f, 140f, false, ringPaint2)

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

        // Side holographic waveform bars
        val barCount = 7
        val amp = if (isActiveMode) 22f else 8f
        for (i in 0 until barCount) {
            val h = 6f + amp * kotlin.math.abs(sin(Math.toRadians((angle * 5f + i * 45f).toDouble())).toFloat())
            val offsetX = maxR + 22f + i * 11f
            if (cx + offsetX < width - 12f) {
                canvas.drawLine(cx + offsetX, cy - h, cx + offsetX, cy + h, wavePaint)
                canvas.drawLine(cx - offsetX, cy - h, cx - offsetX, cy + h, wavePaint)
            }
        }
    }
}
