package com.santosh.alya.personal

import android.app.*
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.*
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat

class FloatingAlyaService : Service(), android.speech.tts.TextToSpeech.OnInitListener {

    private lateinit var windowManager: WindowManager
    private var rootView: LinearLayout? = null
    private var menuPanel: LinearLayout? = null
    private var menuExpanded = false
    private var floatTts: android.speech.tts.TextToSpeech? = null
    private var floatTtsReady = false
    private var fullChargeAnnounced = false

    private val batteryReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(ctx: android.content.Context?, intent: Intent?) {
            val prefs = getSharedPreferences("alya_personal_prefs", MODE_PRIVATE)
            if (!prefs.getBoolean("battery_alerts", true)) return
            when (intent?.action) {
                Intent.ACTION_POWER_CONNECTED -> {
                    fullChargeAnnounced = false
                    val now = System.currentTimeMillis()
                    if (now - prefs.getLong("last_power_tts", 0L) > 2500L) {
                        prefs.edit().putLong("last_power_tts", now).apply()
                        speakAlert("संतोष, फोन चार्जिंग हो रहा है।")
                    }
                }
                Intent.ACTION_POWER_DISCONNECTED -> {
                    fullChargeAnnounced = false
                    val now = System.currentTimeMillis()
                    if (now - prefs.getLong("last_power_tts", 0L) > 2500L) {
                        prefs.edit().putLong("last_power_tts", now).apply()
                        speakAlert("संतोष, फोन चार्जिंग से हटा दिया गया है, अब चार्जिंग नहीं हो रहा है।")
                    }
                }
                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                    val plugged = intent.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0)
                    val pct = (level * 100) / scale
                    if (pct >= 100 && plugged != 0 && !fullChargeAnnounced) {
                        fullChargeAnnounced = true
                        speakAlert("संतोष, बैटरी 100 प्रतिशत फुल हो गई है, फोन चार्जर से उतार लो!")
                    } else if (pct < 98) {
                        fullChargeAnnounced = false
                    }
                }
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == android.speech.tts.TextToSpeech.SUCCESS) {
            floatTtsReady = true
            floatTts?.language = java.util.Locale("hi", "IN")
            floatTts?.setPitch(1.00f)
            floatTts?.setSpeechRate(1.0f)
        }
    }

    private fun speakAlert(msg: String) {
        if (floatTtsReady) {
            floatTts?.speak(msg, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "ALYA_BATT_TTS")
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        floatTts = android.speech.tts.TextToSpeech(this, this)
        val filter = android.content.IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        registerReceiver(batteryReceiver, filter)
        startForegroundNotification()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createFloatingHud()
    }

    private fun startForegroundNotification() {
        val chId = "alya_personal_float"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(chId, "ALYA Floating Core", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
        val notif = NotificationCompat.Builder(this, chId)
            .setContentTitle("ALYA Hologram Core Active")
            .setContentText("Tap orb for Voice, Read, Scroll & Typing")
            .setSmallIcon(R.mipmap.ic_launcher)
            .build()
        startForeground(2001, notif)
    }

    private fun createFloatingHud() {
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 260
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val orb = HologramCoreView(this).apply {
            layoutParams = LinearLayout.LayoutParams(150, 150)
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.hud_panel_bg)
            setPadding(16, 12, 16, 12)
            visibility = View.GONE
        }

        panel.addView(makeFloatBtn("Speak", "#7C3AED") {
            val i = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra("start_voice", true)
            }
            startActivity(i)
        })
        panel.addView(makeFloatBtn("Read Screen", "#0E7490") {
            val text = JarvisAccessibilityService.instance?.readScreenText() ?: "Accessibility OFF"
            val i = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra("speak_summary", text.take(400))
            }
            startActivity(i)
        })
        panel.addView(makeFloatBtn("See & Reply", "#7C3AED") {
            val text = JarvisAccessibilityService.instance?.readScreenText() ?: ""
            val i = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra("auto_reply_screen", text.take(600))
            }
            startActivity(i)
        })
        panel.addView(makeFloatBtn("Scroll Up", "#1E293B") {
            JarvisAccessibilityService.instance?.scrollScreen(true)
        })
        panel.addView(makeFloatBtn("Scroll Down", "#1E293B") {
            JarvisAccessibilityService.instance?.scrollScreen(false)
        })
        panel.addView(makeFloatBtn("Scam Check", "#B45309") {
            val res = PhoneActionExecutor(this).analyzeScamMessage()
            speakAlert(res.take(220))
        })
        panel.addView(makeFloatBtn("Clean Phone", "#065F46") {
            val res = PhoneActionExecutor(this).cleanPhoneCacheAndOpenCare()
            speakAlert(res.take(180))
        })
        panel.addView(makeFloatBtn("Close", "#991B1B") {
            stopSelf()
        })

        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        orb.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x; initY = params.y
                    touchX = event.rawX; touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (kotlin.math.abs(dx) > 8 || kotlin.math.abs(dy) > 8) moved = true
                    params.x = initX + dx
                    params.y = initY + dy
                    windowManager.updateViewLayout(container, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        menuExpanded = !menuExpanded
                        panel.visibility = if (menuExpanded) View.VISIBLE else View.GONE
                        windowManager.updateViewLayout(container, params)
                    }
                    true
                }
                else -> false
            }
        }

        container.addView(orb)
        container.addView(panel)
        rootView = container
        menuPanel = panel
        windowManager.addView(container, params)
    }

    private fun makeFloatBtn(label: String, hex: String, action: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 11f
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor(hex))
            setPadding(24, 12, 24, 12)
            layoutParams = LinearLayout.LayoutParams(220, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = 8
            }
            setOnClickListener { action() }
        }
    }

    override fun onDestroy() {
        try { unregisterReceiver(batteryReceiver) } catch (_: Exception) {}
        try { floatTts?.shutdown() } catch (_: Exception) {}
        rootView?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        super.onDestroy()
    }
}
