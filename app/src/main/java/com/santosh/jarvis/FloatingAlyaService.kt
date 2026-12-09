package com.santosh.jarvis

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

class FloatingAlyaService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var rootView: LinearLayout
    private lateinit var quickPanel: LinearLayout
    private var params: WindowManager.LayoutParams? = null
    private var bobAnimator: ObjectAnimator? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 320
        }

        rootView = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val avatar = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(146, 146)
            setImageResource(R.drawable.classic_orb_inner)
            setBackgroundResource(R.drawable.avatar_ring_bg)
            setPadding(8, 8, 8, 8)
            scaleType = ImageView.ScaleType.CENTER_CROP
        }

        bobAnimator = ObjectAnimator.ofFloat(avatar, "translationY", -8f, 8f).apply {
            duration = 1400
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            start()
        }

        quickPanel = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundResource(R.drawable.hud_panel_bg)
            setPadding(16, 12, 16, 12)
            visibility = View.GONE
        }

        fun addChip(label: String, onClick: () -> Unit) {
            val tv = TextView(this).apply {
                text = label
                setTextColor(Color.parseColor("#4FE3FF"))
                textSize = 12f
                setPadding(14, 10, 14, 10)
                setOnClickListener {
                    quickPanel.visibility = View.GONE
                    onClick()
                }
            }
            quickPanel.addView(tv)
        }

        addChip("🎤 Speak") {
            startActivity(Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra("START_VOICE", true)
            })
        }
        addChip("🔊 Read") {
            val txt = JarvisAccessibilityService.instance?.readScreenText() ?: ""
            startActivity(Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra("READ_SCREEN_TEXT", txt)
            })
        }
        addChip("⬆") { JarvisAccessibilityService.instance?.swipeScreen("up") }
        addChip("⬇") { JarvisAccessibilityService.instance?.swipeScreen("down") }
        addChip("✖") { stopSelf() }

        rootView.addView(avatar)
        rootView.addView(quickPanel)

        var initX = 0; var initY = 0
        var touchX = 0f; var touchY = 0f
        var moved = false

        avatar.setOnTouchListener { _, event ->
            val p = params ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = p.x; initY = p.y
                    touchX = event.rawX; touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (kotlin.math.abs(dx) > 10 || kotlin.math.abs(dy) > 10) moved = true
                    p.x = initX + dx
                    p.y = initY + dy
                    windowManager.updateViewLayout(rootView, p)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        quickPanel.visibility = if (quickPanel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                    }
                    true
                }
                else -> false
            }
        }

        windowManager.addView(rootView, params)
    }

    override fun onDestroy() {
        bobAnimator?.cancel()
        try { windowManager.removeView(rootView) } catch (_: Exception) {}
        super.onDestroy()
    }
}
