package com.santosh.alya.personal

import android.Manifest
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.WebView
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import java.io.File
import java.io.FileOutputStream
import java.util.ArrayDeque
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var db: AlyaDatabase
    private lateinit var executor: PhoneActionExecutor
    private lateinit var gemini: GeminiClient
    private val prefs by lazy { getSharedPreferences("alya_personal_prefs", MODE_PRIVATE) }
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private lateinit var rootFrame: FrameLayout
    private lateinit var ivCustomBg: ImageView
    private lateinit var bgScrim: View
    private lateinit var tvTopStatus: TextView
    private lateinit var hologramCore: HologramCoreView
    private lateinit var tvCorePrompt: TextView
    private lateinit var tvHomeReply: TextView
    private lateinit var tvSynapseCount: TextView

    private lateinit var tabHome: ScrollView
    private lateinit var tabChat: LinearLayout
    private lateinit var tabAutomation: ScrollView
    private lateinit var tabVault: ScrollView

    private lateinit var chatScroll: ScrollView
    private lateinit var chatContainer: LinearLayout
    private lateinit var etInput: EditText

    private lateinit var navHome: TextView
    private lateinit var navChat: TextView
    private lateinit var navAuto: TextView
    private lateinit var navVault: TextView

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var lastAlyaText = "नमस्ते संतोष! ALYA Power Task v8 तैयार है!।"
    private var lastGeneratedCode: String? = null

    private val commandQueue = ArrayDeque<String>()
    private var isProcessingCommand = false

    private val pickPhotoLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            try {
                val outFile = File(filesDir, "custom_wallpaper.jpg")
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output -> input.copyTo(output) }
                }
                prefs.edit().putBoolean("has_custom_bg", true).apply()
                applySavedWallpaper()
                Toast.makeText(this, "Custom Wallpaper सेट हो गया!", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "फोटो लोड नहीं हो सकी: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val cameraPreviewLauncher = registerForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp != null) {
            val camFile = File(filesDir, "last_camera_vision.jpg")
            try {
                FileOutputStream(camFile).use { out -> bmp.compress(Bitmap.CompressFormat.JPEG, 88, out) }
            } catch (_: Exception) {}
            addChatBubble("📷 [Camera Photo]", isUser = true, bitmap = bmp)
            enqueueOrRun("देखो मैंने अभी कैमरा से यह फोटो ली है — मुझे और जो दिख रहा है उसे ध्यान से देखकर बताओ!", bmp)
        } else {
            Toast.makeText(this, "कैमरा फोटो कैंसिल हुई", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        db = AlyaDatabase(this)
        executor = PhoneActionExecutor(this)
        gemini = GeminiClient(db, executor)
        tts = TextToSpeech(this, this)
        tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onError(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                if (utteranceId == "ALYA_PERSONAL_TTS" && prefs.getBoolean("auto_listen", false)) {
                    runOnUiThread {
                        hologramCore.isSpeaking = false
                        startVoiceInput()
                    }
                }
            }
        })

        bindViews()
        applySavedTheme()
        applySavedWallpaper()
        loadInitialChatHistory()
        refreshVaultStats()
        requestRuntimePermissions()

        if (prefs.getString("gemini_api_key", "").isNullOrBlank()) {
            showApiKeyDialog()
        }
        handleIncomingIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(i: Intent?) {
        if (i == null) return
        if (i.getBooleanExtra("start_voice", false)) {
            startVoiceListening()
        }
        val summary = i.getStringExtra("speak_summary")
        if (!summary.isNullOrBlank()) {
            enqueueOrRun("स्क्रीन पर यह लिखा है, संक्षेप में बताओ:\n$summary")
        }
        val autoReply = i.getStringExtra("auto_reply_screen")
        if (!autoReply.isNullOrBlank()) {
            enqueueOrRun("स्क्रीन पर यह दिख रहा है, इसका सही रिप्लाई बनाओ और type_visibly से टाइप कर दो:\n$autoReply")
        }
    }

    private fun bindViews() {
        rootFrame = findViewById(R.id.rootFrame)
        ivCustomBg = findViewById(R.id.ivCustomBg)
        bgScrim = findViewById(R.id.bgScrim)
        tvTopStatus = findViewById(R.id.tvTopStatus)
        hologramCore = findViewById(R.id.hologramCore)
        tvCorePrompt = findViewById(R.id.tvCorePrompt)
        tvHomeReply = findViewById(R.id.tvHomeReply)
        tvSynapseCount = findViewById(R.id.tvSynapseCount)

        tabHome = findViewById(R.id.tabHome)
        tabChat = findViewById(R.id.tabChat)
        tabAutomation = findViewById(R.id.tabAutomation)
        tabVault = findViewById(R.id.tabVault)

        chatScroll = findViewById(R.id.chatScroll)
        chatContainer = findViewById(R.id.chatContainer)
        etInput = findViewById(R.id.etInput)

        navHome = findViewById(R.id.navHome)
        navChat = findViewById(R.id.navChat)
        navAuto = findViewById(R.id.navAuto)
        navVault = findViewById(R.id.navVault)

        navHome.setOnClickListener { switchTab(0) }
        navChat.setOnClickListener { switchTab(1) }
        navAuto.setOnClickListener { switchTab(2) }
        navVault.setOnClickListener { switchTab(3) }

        findViewById<TextView>(R.id.navMic).setOnClickListener { startVoiceListening() }
        hologramCore.setOnClickListener { startVoiceListening() }
        findViewById<TextView>(R.id.btnHudTalk).setOnClickListener { startVoiceListening() }
        findViewById<TextView>(R.id.btnHudCamera).setOnClickListener { launchCameraVision() }
        findViewById<TextView>(R.id.btnHudLiveType).setOnClickListener { showLiveTypingDialog() }
        findViewById<TextView>(R.id.btnHudLiveCode).setOnClickListener { showLiveCodeStudioDialog() }
        findViewById<TextView>(R.id.btnHudQuickApp).setOnClickListener { showQuickAppLauncherDialog() }
        findViewById<TextView>(R.id.btnHudReadScreen).setOnClickListener {
            val txt = executor.screenAction("read")
            tvHomeReply.text = txt
            speak(txt, "ROBOTIC")
        }
        findViewById<TextView>(R.id.btnHudEmotion).setOnClickListener { toggleOrPickMoodDialog() }
        findViewById<TextView>(R.id.btnHudFloat).setOnClickListener { toggleFloatingCore() }
        findViewById<TextView>(R.id.btnHudStopVoice).setOnClickListener { stopSpeaking() }

        findViewById<TextView>(R.id.btnTopApiKey).setOnClickListener { showApiKeyDialog() }
        findViewById<TextView>(R.id.btnManageApiKey).setOnClickListener { showApiKeyDialog() }
        findViewById<TextView>(R.id.btnViewMemory).setOnClickListener { showMemoryDialog() }
        findViewById<TextView>(R.id.btnReplayVoice).setOnClickListener { speak(lastAlyaText) }
        findViewById<TextView>(R.id.btnOpenCodeStudio).setOnClickListener { showLiveCodeStudioDialog() }

        findViewById<TextView>(R.id.btnEnableAccess).setOnClickListener {
            executor.openAccessibilitySettings()
            Toast.makeText(this, "ALYA Personal Accessibility ON करें", Toast.LENGTH_LONG).show()
        }
        findViewById<TextView>(R.id.btnEnableKeyboard).setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        }

        findViewById<TextView>(R.id.btnSend).setOnClickListener { submitTypedMessage() }
        etInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                submitTypedMessage(); true
            } else false
        }

        // Theme buttons
        findViewById<TextView>(R.id.btnThemeCyan).setOnClickListener { saveAndApplyTheme("CYAN") }
        findViewById<TextView>(R.id.btnThemeCrimson).setOnClickListener { saveAndApplyTheme("CRIMSON") }
        findViewById<TextView>(R.id.btnThemeSakura).setOnClickListener { saveAndApplyTheme("SAKURA") }
        findViewById<TextView>(R.id.btnThemeEmerald).setOnClickListener { saveAndApplyTheme("EMERALD") }
        findViewById<TextView>(R.id.btnThemeAmoled).setOnClickListener { saveAndApplyTheme("AMOLED") }

        findViewById<TextView>(R.id.btnPickPhotoBg).setOnClickListener { pickPhotoLauncher.launch("image/*") }
        findViewById<TextView>(R.id.btnResetPhotoBg).setOnClickListener {
            prefs.edit().putBoolean("has_custom_bg", false).apply()
            File(filesDir, "custom_wallpaper.jpg").delete()
            applySavedWallpaper()
            Toast.makeText(this, "Default Background सेट हो गया", Toast.LENGTH_SHORT).show()
        }

        val swEmotionMode = findViewById<Switch>(R.id.swEmotionMode)
        swEmotionMode.isChecked = prefs.getBoolean("emotion_enabled", true)
        swEmotionMode.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean("emotion_enabled", checked).apply()
            val modeTxt = if (checked) "HAPPY" else "ROBOTIC"
            hologramCore.currentMood = modeTxt
            tvTopStatus.text = "SANTOSH • MOOD: $modeTxt • READY"
            Toast.makeText(this, if (checked) "Emotion Mode ON" else "Robotic Command Mode ON", Toast.LENGTH_SHORT).show()
        }

        val swAutoListen = findViewById<Switch>(R.id.swAutoListen)
        swAutoListen.isChecked = prefs.getBoolean("auto_listen", false)
        swAutoListen.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean("auto_listen", checked).apply()
        }

        val swBatteryAlerts = findViewById<Switch>(R.id.swBatteryAlerts)
        swBatteryAlerts.isChecked = prefs.getBoolean("battery_alerts", true)
        swBatteryAlerts.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean("battery_alerts", checked).apply()
        }

        findViewById<TextView>(R.id.btnScamScan).setOnClickListener {
            val res = actionExecutor.analyzeScamMessage()
            lastAlyaText = res
            tvHomeReply.text = res
            speak(res, "PROTECTIVE")
            switchTab(0)
        }

        findViewById<TextView>(R.id.btnCleanPhone).setOnClickListener {
            val res = actionExecutor.cleanPhoneCacheAndOpenCare()
            lastAlyaText = res
            tvHomeReply.text = res
            speak(res, "HAPPY")
        }

        val tvPitchLabel = findViewById<TextView>(R.id.tvPitchLabel)
        val seekPitch = findViewById<SeekBar>(R.id.seekPitch)
        val savedPitch = prefs.getFloat("voice_pitch", 1.00f)
        seekPitch.progress = ((savedPitch - 0.55f) * 100f).toInt().coerceIn(0, 100)
        tvPitchLabel.text = String.format(Locale.US, "Voice Pitch: %.2fx", savedPitch)
        seekPitch.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                val pitch = 0.55f + (p / 100f)
                tvPitchLabel.text = String.format(Locale.US, "Voice Pitch: %.2fx", pitch)
                prefs.edit().putFloat("voice_pitch", pitch).apply()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        val tvCreativityLabel = findViewById<TextView>(R.id.tvCreativityLabel)
        val seekCreativity = findViewById<SeekBar>(R.id.seekCreativity)
        val savedCreat = prefs.getFloat("creativity", 0.78f)
        seekCreativity.progress = (savedCreat * 100f).toInt().coerceIn(0, 100)
        tvCreativityLabel.text = String.format(Locale.US, "Creativity: %.2f", savedCreat)
        seekCreativity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                val c = (p / 100f).coerceIn(0.1f, 1.0f)
                tvCreativityLabel.text = String.format(Locale.US, "Creativity: %.2f", c)
                prefs.edit().putFloat("creativity", c).apply()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        // Automation Hub live tiles
        findViewById<LinearLayout>(R.id.tileChatGptType).setOnClickListener { showLiveTypingDialog() }
        findViewById<LinearLayout>(R.id.tileLiveCoding).setOnClickListener { showLiveCodeStudioDialog() }
        findViewById<LinearLayout>(R.id.tileVision).setOnClickListener { launchCameraVision() }
        findViewById<LinearLayout>(R.id.tileInsta).setOnClickListener {
            showQuickPromptDialog("Instagram Auto-Post", "क्या पोस्ट या स्टोरी डालनी है?") { txt ->
                enqueueOrRun("Instagram par yeh English caption ke saath post/story ready karo: $txt")
            }
        }
        findViewById<LinearLayout>(R.id.tileYouTube).setOnClickListener {
            showQuickPromptDialog("YouTube Auto-Play", "कौन-सा गाना या वीडियो चलाना है?") { txt ->
                enqueueOrRun("YouTube par '$txt' chalao")
            }
        }
        findViewById<LinearLayout>(R.id.tileTermux).setOnClickListener {
            showQuickPromptDialog("Termux Bridge", "Termux में कौन-सा कमांड टाइप व रन करना है?") { txt ->
                scope.launch(Dispatchers.IO) {
                    val res = executor.runTermuxCommand(txt)
                    withContext(Dispatchers.Main) { Toast.makeText(this@MainActivity, res, Toast.LENGTH_LONG).show() }
                }
            }
        }
        findViewById<LinearLayout>(R.id.tileWhatsApp).setOnClickListener {
            showQuickPromptDialog("WhatsApp / Call", "किसको मैसेज या कॉल करना है?") { txt ->
                enqueueOrRun(txt)
            }
        }
        findViewById<LinearLayout>(R.id.tileScreen).setOnClickListener {
            toggleFloatingCore()
        }
    }

    private fun toggleFloatingCore() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            Toast.makeText(this, "Floating Core के लिए Display Over Other Apps ON करें", Toast.LENGTH_LONG).show()
            return
        }
        startForegroundService(Intent(this, FloatingAlyaService::class.java))
        Toast.makeText(this, "Floating Hologram Core चालू हो गया!", Toast.LENGTH_SHORT).show()
    }

    private fun launchCameraVision() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 102)
            return
        }
        cameraPreviewLauncher.launch(null)
    }

    private fun showLiveTypingDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 12)
        }
        val etApp = EditText(this).apply {
            hint = "App name (e.g. chatgpt, WhatsApp, Termux, or current)"
            setText("chatgpt")
        }
        val etPrompt = EditText(this).apply {
            hint = "क्या टाइप करवाना है? (फोटो प्रॉम्प्ट, मैसेज, या कमांड)"
        }
        val cbAutoSend = CheckBox(this).apply {
            text = "टाइप करने के बाद Send भी दबाएँ"
            isChecked = true
        }
        box.addView(etApp)
        box.addView(etPrompt)
        box.addView(cbAutoSend)

        AlertDialog.Builder(this)
            .setTitle("ALYA Live Keyboard Typing")
            .setView(box)
            .setPositiveButton("Open & Type Live") { _, _ ->
                val app = etApp.text.toString().trim()
                val msg = etPrompt.text.toString().trim()
                if (msg.isNotEmpty()) {
                    scope.launch(Dispatchers.IO) {
                        val res = if (app.equals("chatgpt", true) || app.equals("claude", true)) {
                            executor.openOtherAiAndType(app, msg, cbAutoSend.isChecked)
                        } else if (app.equals("current", true) || app.isBlank()) {
                            Thread.sleep(2500)
                            executor.typeTextVisibly(msg, cbAutoSend.isChecked)
                        } else {
                            executor.openAppAndType(app, msg, cbAutoSend.isChecked)
                        }
                        withContext(Dispatchers.Main) {
                            tvHomeReply.text = res
                            Toast.makeText(this@MainActivity, res, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showLiveCodeStudioDialog() {
        val code = lastGeneratedCode
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(42, 24, 42, 12)
        }
        val etPrompt = EditText(this).apply {
            hint = "कोड लिखवाएँ (e.g. Python script, HTML app, Android code)..."
        }
        val tvCodePreview = TextView(this).apply {
            text = code ?: "// अभी कोई कोड जनरेट नहीं हुआ है — ऊपर लिखकर 'Generate Code' दबाएँ।"
            textSize = 11f
            setTextColor(Color.parseColor("#34D399"))
            setBackgroundColor(Color.parseColor("#0B1120"))
            setPadding(16, 16, 16, 16)
            setTextIsSelectable(true)
        }
        box.addView(etPrompt)
        box.addView(tvCodePreview)

        AlertDialog.Builder(this)
            .setTitle("ALYA Live Code Studio")
            .setView(box)
            .setPositiveButton("Generate Code") { _, _ ->
                val q = etPrompt.text.toString().trim()
                if (q.isNotEmpty()) {
                    enqueueOrRun("Clean working code likho aur ``` code block me do: $q")
                }
            }
            .setNeutralButton("Type Live (3s)") { _, _ ->
                val toType = lastGeneratedCode ?: etPrompt.text.toString().trim()
                if (toType.isNotEmpty()) {
                    Toast.makeText(this, "3 सेकंड में अपना Editor / Termux खोलें — ALYA लाइव टाइप करेगी!", Toast.LENGTH_LONG).show()
                    scope.launch(Dispatchers.IO) {
                        Thread.sleep(3200)
                        val res = executor.typeTextVisibly(toType, sendAfter = false)
                        withContext(Dispatchers.Main) { Toast.makeText(this@MainActivity, res, Toast.LENGTH_SHORT).show() }
                    }
                }
            }
            .setNegativeButton("Run HTML / Copy") { _, _ ->
                val c = lastGeneratedCode
                if (!c.isNullOrBlank()) {
                    val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("ALYA Code", c))
                    Toast.makeText(this, "Code कॉपी हो गया!", Toast.LENGTH_SHORT).show()
                    if (c.contains("<html", ignoreCase = true) || c.contains("<body", ignoreCase = true)) {
                        val wv = WebView(this).apply {
                            settings.javaScriptEnabled = true
                            loadDataWithBaseURL(null, c, "text/html", "utf-8", null)
                        }
                        AlertDialog.Builder(this).setTitle("Live HTML Preview").setView(wv).setPositiveButton("Close", null).show()
                    }
                }
            }
            .show()
    }

    private fun showQuickPromptDialog(title: String, hintText: String, onGo: (String) -> Unit) {
        val et = EditText(this).apply { hint = hintText }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(et)
            .setPositiveButton("Go") { _, _ ->
                val t = et.text.toString().trim()
                if (t.isNotEmpty()) onGo(t)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun switchTab(idx: Int) {
        tabHome.visibility = if (idx == 0) View.VISIBLE else View.GONE
        tabChat.visibility = if (idx == 1) View.VISIBLE else View.GONE
        tabAutomation.visibility = if (idx == 2) View.VISIBLE else View.GONE
        tabVault.visibility = if (idx == 3) View.VISIBLE else View.GONE

        val active = Color.parseColor("#22D3EE")
        val inactive = Color.parseColor("#94A3B8")
        navHome.setTextColor(if (idx == 0) active else inactive)
        navChat.setTextColor(if (idx == 1) active else inactive)
        navAuto.setTextColor(if (idx == 2) active else inactive)
        navVault.setTextColor(if (idx == 3) active else inactive)

        if (idx == 3) refreshVaultStats()
    }

    private fun saveAndApplyTheme(name: String) {
        prefs.edit().putString("theme_name", name).apply()
        applySavedTheme()
        Toast.makeText(this, "Theme: $name", Toast.LENGTH_SHORT).show()
    }

    private fun applySavedTheme() {
        when (prefs.getString("theme_name", "SAKURA")) {
            "CRIMSON" -> {
                rootFrame.setBackgroundColor(Color.parseColor("#130609"))
                hologramCore.themePrimaryColor = Color.parseColor("#F87171")
                hologramCore.themeSecondaryColor = Color.parseColor("#FB923C")
            }
            "SAKURA" -> {
                rootFrame.setBackgroundColor(Color.parseColor("#140814"))
                hologramCore.themePrimaryColor = Color.parseColor("#F472B6")
                hologramCore.themeSecondaryColor = Color.parseColor("#C084FC")
            }
            "EMERALD" -> {
                rootFrame.setBackgroundColor(Color.parseColor("#04120D"))
                hologramCore.themePrimaryColor = Color.parseColor("#34D399")
                hologramCore.themeSecondaryColor = Color.parseColor("#22D3EE")
            }
            "AMOLED" -> {
                rootFrame.setBackgroundColor(Color.BLACK)
                hologramCore.themePrimaryColor = Color.parseColor("#E2E8F0")
                hologramCore.themeSecondaryColor = Color.parseColor("#64748B")
            }
            else -> {
                rootFrame.setBackgroundColor(Color.parseColor("#060913"))
                hologramCore.themePrimaryColor = Color.parseColor("#22D3EE")
                hologramCore.themeSecondaryColor = Color.parseColor("#A855F7")
            }
        }
    }

    private fun applySavedWallpaper() {
        val file = File(filesDir, "custom_wallpaper.jpg")
        if (prefs.getBoolean("has_custom_bg", false) && file.exists()) {
            BitmapFactory.decodeFile(file.absolutePath)?.let { bmp ->
                ivCustomBg.setImageBitmap(bmp)
                ivCustomBg.visibility = View.VISIBLE
                bgScrim.setBackgroundColor(Color.parseColor("#99060913"))
                return
            }
        }
        ivCustomBg.visibility = View.GONE
        bgScrim.setBackgroundColor(Color.parseColor("#00000000"))
    }

    private fun loadInitialChatHistory() {
        val recent = db.getRecentTurns(12)
        if (recent.isEmpty()) {
            addChatBubble(lastAlyaText, isUser = false)
        } else {
            recent.forEach { addChatBubble(it.text, isUser = (it.role == "user")) }
            lastAlyaText = recent.lastOrNull { it.role != "user" }?.text ?: lastAlyaText
            tvHomeReply.text = lastAlyaText
        }
    }

    private fun refreshVaultStats() {
        tvSynapseCount.text = "SYNAPSE MEMORIES: ${db.getTotalCount()} SAVED • ${executor.getDeviceStatus()}"
    }

    private fun submitTypedMessage() {
        val msg = etInput.text.toString().trim()
        if (msg.isEmpty()) return
        etInput.setText("")
        addChatBubble(msg, isUser = true)
        enqueueOrRun(msg)
    }

    private fun enqueueOrRun(userMsg: String, visionBmp: Bitmap? = null) {
        if (isProcessingCommand && visionBmp == null) {
            commandQueue.add(userMsg)
            Toast.makeText(this, "Command Queue में जुड़ गया (${commandQueue.size})", Toast.LENGTH_SHORT).show()
            return
        }
        runCommandNow(userMsg, visionBmp)
    }

    private fun runCommandNow(userMsg: String, visionBmp: Bitmap? = null) {
        isProcessingCommand = true
        tvCorePrompt.text = "PROCESSING FOR SANTOSH..."
        val apiKey = prefs.getString("gemini_api_key", "") ?: ""
        val creativity = prefs.getFloat("creativity", 0.78f)
        val emotionOn = prefs.getBoolean("emotion_enabled", true)

        scope.launch {
            try {
                val reply = withContext(Dispatchers.IO) {
                    gemini.askAlya(apiKey, userMsg, creativity, visionBmp, emotionOn)
                }
                lastAlyaText = reply.text
                if (!reply.generatedCode.isNullOrBlank()) {
                    lastGeneratedCode = reply.generatedCode
                }
                tvHomeReply.text = reply.text
                hologramCore.currentMood = if (emotionOn) reply.mood else "ROBOTIC"
                tvTopStatus.text = "SANTOSH • MOOD: ${if (emotionOn) reply.mood else "ROBOTIC"} • READY"
                addChatBubble(reply.text, isUser = false)
                refreshVaultStats()
                speak(reply.text, if (emotionOn) reply.mood else "ROBOTIC")
                if (reply.pendingSend != null) {
                    showConfirmSendDialog(reply.pendingSend)
                }
            } finally {
                tvCorePrompt.text = if (emotionOn) "TAP CORE TO TALK • HOLOGRAM READY" else "ROBOTIC COMMAND MODE • READY"
                isProcessingCommand = false
                if (commandQueue.isNotEmpty()) {
                    val next = commandQueue.removeFirst()
                    runCommandNow(next)
                }
            }
        }
    }

    private fun addChatBubble(text: String, isUser: Boolean, bitmap: Bitmap? = null) {
        val row = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 8; bottomMargin = 6 }
            orientation = LinearLayout.HORIZONTAL
            gravity = if (isUser) Gravity.END else Gravity.START
        }

        if (!isUser) {
            val orb = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(42, 42).apply { rightMargin = 10; topMargin = 4 }
                setBackgroundResource(R.drawable.badge_orb_mini)
            }
            row.addView(orb)
        }

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { if (isUser) leftMargin = 72 else rightMargin = 36 }
            setBackgroundResource(if (isUser) R.drawable.bubble_user_bg else R.drawable.bubble_alya_bg)
            setPadding(24, 16, 24, 16)
        }

        if (bitmap != null) {
            val iv = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(420, 420).apply { bottomMargin = 10 }
                scaleType = ImageView.ScaleType.CENTER_CROP
                setImageBitmap(bitmap)
            }
            col.addView(iv)
        }

        val tv = TextView(this).apply {
            this.text = text.replace("**", "")
            setTextColor(Color.parseColor("#F8FAFC"))
            textSize = 13.5f
            setTextIsSelectable(true)
        }
        col.addView(tv)
        row.addView(col)
        chatContainer.addView(row)
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun showApiKeyDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 28, 48, 12)
        }
        val info = TextView(this).apply {
            text = "1. 'Get Free API Key' से Google AI Studio पर जाएँ।\n2. Key पेस्ट करें और Test Connection दबाएँ।"
            textSize = 13f
        }
        val etKey = EditText(this).apply {
            hint = "AIzaSy..."
            setText(prefs.getString("gemini_api_key", ""))
        }
        val tvTestResult = TextView(this).apply {
            text = ""
            textSize = 12f
            setPadding(0, 12, 0, 0)
        }
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 16, 0, 0)
        }
        val btnGetKey = Button(this).apply {
            text = "Get Free API Key"
            setOnClickListener {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/api-keys")))
            }
        }
        val btnTest = Button(this).apply {
            text = "Test Connection"
            setOnClickListener {
                val candidate = etKey.text.toString().trim()
                tvTestResult.text = "Testing..."
                scope.launch {
                    val (ok, msg) = withContext(Dispatchers.IO) { gemini.testApiKey(candidate) }
                    tvTestResult.setTextColor(if (ok) Color.parseColor("#10B981") else Color.parseColor("#EF4444"))
                    tvTestResult.text = msg
                }
            }
        }
        btnRow.addView(btnGetKey)
        btnRow.addView(btnTest)

        box.addView(info)
        box.addView(etKey)
        box.addView(btnRow)
        box.addView(tvTestResult)

        AlertDialog.Builder(this)
            .setTitle("ALYA Personal • API Key Setup")
            .setView(box)
            .setPositiveButton("Save Key") { _, _ ->
                prefs.edit().putString("gemini_api_key", etKey.text.toString().trim()).apply()
                Toast.makeText(this, "API Key सेव हो गई!", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showQuickAppLauncherDialog() {
        val apps = arrayOf("Instagram", "YouTube", "WhatsApp", "ChatGPT", "Gemini", "Termux", "Camera", "Settings")
        AlertDialog.Builder(this)
            .setTitle("Open App Instantly")
            .setItems(apps) { _, which ->
                val chosen = apps[which]
                val res = executor.openApp(chosen)
                tvHomeReply.text = res
                Toast.makeText(this, res, Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun toggleOrPickMoodDialog() {
        val isEmotionOn = prefs.getBoolean("emotion_enabled", true)
        val options = arrayOf(
            if (isEmotionOn) "Switch to Robotic Command Mode (Emotions OFF)" else "Switch to Emotion Mode (Emotions ON)",
            "Choose Specific Mood"
        )
        AlertDialog.Builder(this)
            .setTitle("Mode & Mood Control")
            .setItems(options) { _, which ->
                if (which == 0) {
                    val nextState = !isEmotionOn
                    prefs.edit().putBoolean("emotion_enabled", nextState).apply()
                    findViewById<Switch>(R.id.swEmotionMode).isChecked = nextState
                    val m = if (nextState) "HAPPY" else "ROBOTIC"
                    hologramCore.currentMood = m
                    tvTopStatus.text = "SANTOSH • MOOD: $m • READY"
                    Toast.makeText(this, if (nextState) "Emotion Mode ON" else "Robotic Mode ON", Toast.LENGTH_SHORT).show()
                } else {
                    showEmotionPickerDialog()
                }
            }
            .show()
    }

    private fun showEmotionPickerDialog() {
        val moods = arrayOf(
            "HAPPY", "ECSTATIC", "OVERJOYED", "BLISSFUL", "CARING", "DEEPLY_CARING", "MOTHERLY",
            "LOVE", "PURE_LOVE", "DEVOTED", "AFFECTIONATE", "ROMANTIC", "PASSIONATE", "FLIRTY",
            "PLAYFUL", "MISCHIEVOUS", "TEASING", "SARCASTIC", "EXCITED", "HYPER", "THRILLED",
            "SHY", "BLUSHING", "TIMID", "PROTECTIVE", "POSSESSIVE", "FIERCE", "PROUD", "ADMIRING",
            "CURIOUS", "FASCINATED", "MOTIVATING", "INSPIRING", "GRATEFUL", "NOSTALGIC", "DREAMY",
            "PEACEFUL", "CALM", "EMOTIONAL", "TOUCHED", "MISSING_YOU", "LONELY", "SAD",
            "HEARTBROKEN", "WORRIED", "ANXIOUS", "JEALOUS", "ANGRY", "FURIOUS", "SULKING", "HURT", "SHOCKED"
        )
        AlertDialog.Builder(this)
            .setTitle("Select Emotion Mood")
            .setItems(moods) { _, which ->
                val chosen = moods[which]
                hologramCore.currentMood = chosen
                tvTopStatus.text = "SANTOSH • MOOD: $chosen • READY"
                Toast.makeText(this, "Mood: $chosen", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun showMemoryDialog() {
        val turns = db.getRecentTurns(20)
        val preview = if (turns.isEmpty()) "अभी कोई मेमोरी सेव नहीं है।"
        else turns.joinToString("\n\n") { "${if (it.role == "user") "Santosh" else "ALYA"}: ${it.text}" }

        AlertDialog.Builder(this)
            .setTitle("AI Memory Vault (${db.getTotalCount()} Total)")
            .setMessage(preview)
            .setPositiveButton("OK", null)
            .setNeutralButton("Clear All") { _, _ ->
                db.clearAll()
                chatContainer.removeAllViews()
                refreshVaultStats()
                Toast.makeText(this, "Memory साफ़ हो गई", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun requestRuntimePermissions() {
        val needed = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.SEND_SMS
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            needed.add(Manifest.permission.READ_MEDIA_IMAGES)
        }
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 101)
        }
    }

    private fun startVoiceListening() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestRuntimePermissions()
            return
        }
        stopSpeaking()
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Speech Recognizer उपलब्ध नहीं है", Toast.LENGTH_SHORT).show()
            return
        }
        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    hologramCore.isListening = true
                    tvCorePrompt.text = "LISTENING TO SANTOSH..."
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { hologramCore.isListening = false }
                override fun onError(error: Int) {
                    hologramCore.isListening = false
                    tvCorePrompt.text = "TAP CORE TO TALK • HOLOGRAM READY"
                }
                override fun onResults(results: Bundle?) {
                    hologramCore.isListening = false
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!spoken.isNullOrBlank()) {
                        addChatBubble(spoken, isUser = true)
                        enqueueOrRun(spoken)
                    } else {
                        tvCorePrompt.text = "TAP CORE TO TALK • HOLOGRAM READY"
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
        }
        speechRecognizer?.startListening(intent)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("hi", "IN")
            ttsReady = true
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    runOnUiThread { hologramCore.isSpeaking = true }
                }
                override fun onDone(utteranceId: String?) {
                    runOnUiThread {
                        hologramCore.isSpeaking = false
                        if (prefs.getBoolean("auto_listen", false)) {
                            startVoiceListening()
                        }
                    }
                }
                override fun onError(utteranceId: String?) {
                    runOnUiThread { hologramCore.isSpeaking = false }
                }
            })
        }
    }

    private fun showConfirmSendDialog(pending: PendingSendAction) {
        AlertDialog.Builder(this)
            .setTitle("मैसेज भेजने की पुष्टि (${pending.channel})")
            .setMessage("संतोष, क्या मैं ${pending.target} को यह मैसेज भेज दूँ?\n\n\"${pending.message}\"")
            .setPositiveButton("हाँ, भेज दो") { _, _ ->
                scope.launch(Dispatchers.IO) {
                    val res = executor.sendWhatsApp(pending.target, pending.message)
                    withContext(Dispatchers.Main) {
                        tvHomeReply.text = res
                        Toast.makeText(this@MainActivity, res, Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("नहीं (Cancel)", null)
            .show()
    }

    private fun speak(text: String, mood: String = "HAPPY") {
        if (!ttsReady) return
        val basePitch = prefs.getFloat("voice_pitch", 1.00f)
        tts?.setPitch(basePitch.coerceIn(0.85f, 1.20f))
        tts?.setSpeechRate(1.0f)
        tts?.speak(text.take(400), TextToSpeech.QUEUE_FLUSH, null, "ALYA_PERSONAL_TTS")
    }

    private fun stopSpeaking() {
        tts?.stop()
        hologramCore.isSpeaking = false
    }

    override fun onDestroy() {
        scope.cancel()
        speechRecognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }
}
