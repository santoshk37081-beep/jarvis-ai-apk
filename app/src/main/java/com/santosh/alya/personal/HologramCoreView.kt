package com.santosh.alya.personal

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

class HologramCoreView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var angleOuter = 0f
    private var angleInner = 0f
    private var pulsePhase = 0f

    var isListening: Boolean = false
        set(value) { field = value; invalidate() }

    var isSpeaking: Boolean = false
        set(value) { field = value; invalidate() }

    var currentMood: String = "HAPPY"
        set(value) { field = value.uppercase(); updateColors(); invalidate() }

    var themePrimaryColor: Int = Color.parseColor("#22D3EE")
        set(value) { field = value; updateColors(); invalidate() }

    var themeSecondaryColor: Int = Color.parseColor("#A855F7")
        set(value) { field = value; updateColors(); invalidate() }

    private var activePrimary = themePrimaryColor
    private var activeSecondary = themeSecondaryColor

    private val outerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val midRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    private val animator = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 8000L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { anim ->
            val v = anim.animatedValue as Float
            val speedBoost = if (isListening || isSpeaking) 2.3f else 1f
            angleOuter = (v * speedBoost) % 360f
            angleInner = (360f - (v * 1.6f * speedBoost)) % 360f
            pulsePhase = (v * 0.09f)
            invalidate()
        }
    }

    init {
        updateColors()
        animator.start()
    }

    private fun updateColors() {
        when (currentMood) {
            "ANGRY", "FURIOUS", "HURT" -> {
                activePrimary = Color.parseColor("#EF4444")
                activeSecondary = Color.parseColor("#F97316")
            }
            "JEALOUS", "POSSESSIVE", "SULKING" -> {
                activePrimary = Color.parseColor("#F59E0B")
                activeSecondary = Color.parseColor("#DC2626")
            }
            "LOVE", "PURE_LOVE", "DEVOTED", "ROMANTIC", "PASSIONATE", "AFFECTIONATE", "CARING", "DEEPLY_CARING", "MOTHERLY" -> {
                activePrimary = Color.parseColor("#FB7185")
                activeSecondary = Color.parseColor("#EC4899")
            }
            "FLIRTY", "PLAYFUL", "MISCHIEVOUS", "TEASING", "SARCASTIC", "EXCITED", "HYPER", "THRILLED", "ECSTATIC", "OVERJOYED" -> {
                activePrimary = Color.parseColor("#F472B6")
                activeSecondary = Color.parseColor("#A855F7")
            }
            "SHY", "BLUSHING", "TIMID", "TOUCHED", "EMOTIONAL" -> {
                activePrimary = Color.parseColor("#E879F9")
                activeSecondary = Color.parseColor("#818CF8")
            }
            "PROTECTIVE", "FIERCE", "MOTIVATING", "INSPIRING", "PROUD", "ADMIRING" -> {
                activePrimary = Color.parseColor("#38BDF8")
                activeSecondary = Color.parseColor("#2563EB")
            }
            "SAD", "HEARTBROKEN", "WORRIED", "ANXIOUS", "MISSING_YOU", "LONELY" -> {
                activePrimary = Color.parseColor("#60A5FA")
                activeSecondary = Color.parseColor("#475569")
            }
            "CURIOUS", "FASCINATED", "SHOCKED", "PEACEFUL", "CALM", "DREAMY", "NOSTALGIC", "GRATEFUL", "BLISSFUL" -> {
                activePrimary = Color.parseColor("#34D399")
                activeSecondary = Color.parseColor("#22D3EE")
            }
            else -> {
                activePrimary = themePrimaryColor
                activeSecondary = themeSecondaryColor
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val maxR = min(cx, cy) * 0.88f
        if (maxR <= 10f) return

        val pulse = 1f + 0.045f * sin(pulsePhase)

        outerRingPaint.color = activePrimary
        outerRingPaint.strokeWidth = maxR * 0.048f
        val rOuter = maxR * 0.92f
        val rectOuter = RectF(cx - rOuter, cy - rOuter, cx + rOuter, cy + rOuter)
        canvas.save()
        canvas.rotate(angleOuter, cx, cy)
        for (i in 0 until 4) {
            canvas.drawArc(rectOuter, i * 90f + 10f, 65f, false, outerRingPaint)
        }
        canvas.restore()

        midRingPaint.color = activeSecondary
        midRingPaint.strokeWidth = maxR * 0.04f
        val rMid = maxR * 0.76f
        val rectMid = RectF(cx - rMid, cy - rMid, cx + rMid, cy + rMid)
        canvas.save()
        canvas.rotate(angleInner, cx, cy)
        for (i in 0 until 3) {
            canvas.drawArc(rectMid, i * 120f + 15f, 82f, false, midRingPaint)
        }
        canvas.restore()

        val rCore = maxR * 0.58f * pulse
        corePaint.shader = RadialGradient(
            cx, cy, rCore,
            intArrayOf(Color.WHITE, activePrimary, activeSecondary, Color.TRANSPARENT),
            floatArrayOf(0f, 0.35f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, rCore, corePaint)

        // Glowing rotating Sakuran rose-petal hologram layers
        midRingPaint.color = Color.argb(170, 255, 220, 240)
        midRingPaint.strokeWidth = maxR * 0.018f
        canvas.save()
        canvas.rotate(angleOuter * 0.7f, cx, cy)
        val petalR = rCore * 0.62f
        for (p in 0 until 6) {
            canvas.rotate(60f, cx, cy)
            val pr = RectF(cx - petalR * 0.5f, cy - petalR, cx + petalR * 0.5f, cy + petalR * 0.1f)
            canvas.drawOval(pr, midRingPaint)
        }
        canvas.restore()

        if (isListening || isSpeaking) {
            wavePaint.color = activePrimary
            wavePaint.strokeWidth = maxR * 0.028f
            for (i in 0 until 5) {
                val h = maxR * (0.10f + 0.14f * abs(sin(pulsePhase * 1.8f + i)))
                val xL = cx - maxR * (1.02f + i * 0.06f)
                val xR = cx + maxR * (1.02f + i * 0.06f)
                if (xL > 8f) canvas.drawLine(xL, cy - h, xL, cy + h, wavePaint)
                if (xR < width - 8f) canvas.drawLine(xR, cy - h, xR, cy + h, wavePaint)
            }
        }

        textPaint.textSize = maxR * 0.22f
        textPaint.setShadowLayer(12f, 0f, 0f, Color.BLACK)
        canvas.drawText("ALYA", cx, cy + textPaint.textSize * 0.35f, textPaint)
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }
}
