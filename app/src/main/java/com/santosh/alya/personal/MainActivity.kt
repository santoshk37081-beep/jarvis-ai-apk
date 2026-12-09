package com.santosh.alya.personal

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var db: AlyaDatabase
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
    private var lastAlyaText = "नमस्ते संतोष! ALYA Personal v1 तैयार है।"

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        db = AlyaDatabase(this)
        gemini = GeminiClient(db)
        tts = TextToSpeech(this, this)

        bindViews()
        applySavedTheme()
        applySavedWallpaper()
        loadInitialChatHistory()
        refreshVaultStats()
        requestAudioPermissionIfNeeded()

        if (prefs.getString("gemini_api_key", "").isNullOrBlank()) {
            showApiKeyDialog()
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
        findViewById<TextView>(R.id.btnHudAuto).setOnClickListener { switchTab(2) }
        findViewById<TextView>(R.id.btnHudEmotion).setOnClickListener { showEmotionPickerDialog() }
        findViewById<TextView>(R.id.btnHudStopVoice).setOnClickListener { stopSpeaking() }

        findViewById<TextView>(R.id.btnTopApiKey).setOnClickListener { showApiKeyDialog() }
        findViewById<TextView>(R.id.btnManageApiKey).setOnClickListener { showApiKeyDialog() }
        findViewById<TextView>(R.id.btnViewMemory).setOnClickListener { showMemoryDialog() }
        findViewById<TextView>(R.id.btnReplayVoice).setOnClickListener { speak(lastAlyaText) }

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

        // Settings switches & sliders
        val swAutoListen = findViewById<Switch>(R.id.swAutoListen)
        swAutoListen.isChecked = prefs.getBoolean("auto_listen", false)
        swAutoListen.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean("auto_listen", checked).apply()
        }

        val tvPitchLabel = findViewById<TextView>(R.id.tvPitchLabel)
        val seekPitch = findViewById<SeekBar>(R.id.seekPitch)
        val savedPitch = prefs.getFloat("voice_pitch", 1.10f)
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
        val savedCreat = prefs.getFloat("creativity", 0.75f)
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

        // Automation Hub v1 preview tiles (ready for Step 2 wiring)
        val tileIds = listOf(
            R.id.tileInsta to "Instagram Auto-Post",
            R.id.tileYouTube to "YouTube Auto-Play",
            R.id.tileScreen to "Screen Control",
            R.id.tileTermux to "Termux Bridge",
            R.id.tileWhatsApp to "WhatsApp & Calls",
            R.id.tileVision to "Camera Vision"
        )
        tileIds.forEach { (id, title) ->
            findViewById<LinearLayout>(id).setOnClickListener {
                AlertDialog.Builder(this)
                    .setTitle(title)
                    .setMessage("यह मॉड्यूल अगले स्टेप में जुड़ने के लिए तैयार है। बस बता दीजिए कि सबसे पहले कौन-सा मॉड्यूल चालू करना है!")
                    .setPositiveButton("OK", null)
                    .show()
            }
        }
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
        when (prefs.getString("theme_name", "CYAN")) {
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
        tvSynapseCount.text = "SYNAPSE MEMORIES: ${db.getTotalCount()} SAVED"
    }

    private fun submitTypedMessage() {
        val msg = etInput.text.toString().trim()
        if (msg.isEmpty()) return
        etInput.setText("")
        sendMessageToAlya(msg)
    }

    private fun sendMessageToAlya(userMsg: String) {
        addChatBubble(userMsg, isUser = true)
        tvCorePrompt.text = "THINKING..."
        val apiKey = prefs.getString("gemini_api_key", "") ?: ""
        val creativity = prefs.getFloat("creativity", 0.75f)

        scope.launch {
            val reply = withContext(Dispatchers.IO) {
                gemini.askAlya(apiKey, userMsg, creativity)
            }
            lastAlyaText = reply.text
            tvHomeReply.text = reply.text
            hologramCore.currentMood = reply.mood
            tvTopStatus.text = "SANTOSH • MOOD: ${reply.mood} • ONLINE"
            tvCorePrompt.text = "TAP CORE TO TALK • ROTATING 3D ENGINE"

            addChatBubble(reply.text, isUser = false)
            refreshVaultStats()
            speak(reply.text)
        }
    }

    private fun addChatBubble(text: String, isUser: Boolean) {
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

        val tv = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                if (isUser) leftMargin = 72 else rightMargin = 36
            }
            setBackgroundResource(if (isUser) R.drawable.bubble_user_bg else R.drawable.bubble_alya_bg)
            setPadding(24, 16, 24, 16)
            this.text = text.replace("**", "")
            setTextColor(Color.parseColor("#F8FAFC"))
            textSize = 13.5f
            setTextIsSelectable(true)
        }
        row.addView(tv)
        chatContainer.addView(row)
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun showApiKeyDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 28, 48, 12)
        }
        val info = TextView(this).apply {
            text = "1. नीचे 'Get Free API Key' से Google AI Studio पर जाएँ और Key बनाएँ।\n2. Key यहाँ पेस्ट करें और Test Connection से चेक करें।"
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

    private fun showEmotionPickerDialog() {
        val moods = arrayOf("HAPPY", "CARING", "PLAYFUL", "EXCITED", "SHY", "PROTECTIVE", "ANGRY")
        AlertDialog.Builder(this)
            .setTitle("Select Core Emotion Mood")
            .setItems(moods) { _, which ->
                val chosen = moods[which]
                hologramCore.currentMood = chosen
                tvTopStatus.text = "SANTOSH • MOOD: $chosen • ONLINE"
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

    private fun requestAudioPermissionIfNeeded() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 101)
        }
    }

    private fun startVoiceListening() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestAudioPermissionIfNeeded()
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
                    tvCorePrompt.text = "TAP CORE TO TALK • ROTATING 3D ENGINE"
                }
                override fun onResults(results: Bundle?) {
                    hologramCore.isListening = false
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!spoken.isNullOrBlank()) {
                        sendMessageToAlya(spoken)
                    } else {
                        tvCorePrompt.text = "TAP CORE TO TALK • ROTATING 3D ENGINE"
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

    private fun speak(text: String) {
        if (!ttsReady) return
        val pitch = prefs.getFloat("voice_pitch", 1.10f)
        tts?.setPitch(pitch)
        tts?.setSpeechRate(1.0f)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ALYA_PERSONAL_TTS")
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
