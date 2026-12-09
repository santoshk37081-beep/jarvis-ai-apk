package com.santosh.jarvis

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var tvChat: TextView
    private lateinit var tvHomePreview: TextView
    private lateinit var tvHudStatus: TextView
    private lateinit var tvHistoryCount: TextView
    private lateinit var tvHistoryContent: TextView
    private lateinit var tabChat: ScrollView
    private lateinit var tabHome: ScrollView
    private lateinit var tabHistory: LinearLayout
    private lateinit var tabSettings: ScrollView
    private lateinit var etPrompt: EditText
    private lateinit var spinnerLang: Spinner
    private lateinit var spinnerVoice: Spinner
    private lateinit var hologramView: JarvisHologramView
    private lateinit var navHome: Button
    private lateinit var navChat: Button
    private lateinit var navHistory: Button
    private lateinit var navSettings: Button

    private lateinit var tts: TextToSpeech
    private lateinit var executor: PhoneActionExecutor
    private lateinit var gemini: GeminiClient
    private var lastCodeBlock: String = ""
    private var autoReplyMic: Boolean = false
    private var speechRecognizer: SpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())



    private val languages = listOf(
        "hi-IN", "en-IN", "en-US", "de-DE", "ja-JP", "es-ES",
        "fr-FR", "ar-SA", "ko-KR", "ru-RU", "pt-BR", "it-IT"
    )
    private val personas = listOf("Female Voice", "Male Voice")

    private val cameraLauncher = registerForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp: Bitmap? ->
        if (bmp != null) {
            val baos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 80, baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            sendMessage("Look at me through the camera. Tell me who/what you see and talk to me warmly!", b64)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvChat = findViewById(R.id.tvChat)
        tvHomePreview = findViewById(R.id.tvHomePreview)
        tvHudStatus = findViewById(R.id.tvHudStatus)
        tvHistoryCount = findViewById(R.id.tvHistoryCount)
        tvHistoryContent = findViewById(R.id.tvHistoryContent)
        tabHome = findViewById(R.id.tabHome)
        tabChat = findViewById(R.id.tabChat)
        tabHistory = findViewById(R.id.tabHistory)
        tabSettings = findViewById(R.id.tabSettings)
        etPrompt = findViewById(R.id.etPrompt)
        spinnerLang = findViewById(R.id.spinnerLang)
        spinnerVoice = findViewById(R.id.spinnerVoice)
        hologramView = findViewById(R.id.hologramView)
        navHome = findViewById(R.id.navHome)
        navChat = findViewById(R.id.navChat)
        navHistory = findViewById(R.id.navHistory)
        navSettings = findViewById(R.id.navSettings)

        spinnerLang.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, languages)
        spinnerVoice.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, personas)

        tts = TextToSpeech(this, this)
        executor = PhoneActionExecutor(this)
        gemini = GeminiClient(this, executor)

        requestRuntimePermissions()
        refreshHudStatus()
        switchTab(0)

        hologramView.setOnClickListener { startSingleListen() }
        findViewById<Button>(R.id.navMicOrb).setOnClickListener { startSingleListen() }
        findViewById<Button>(R.id.btnLookCamera).setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                cameraLauncher.launch(null)
            } else {
                requestRuntimePermissions()
            }
        }

        navHome.setOnClickListener { switchTab(0) }
        navChat.setOnClickListener { switchTab(1) }
        navHistory.setOnClickListener { switchTab(2) }
        navSettings.setOnClickListener { switchTab(3) }
        findViewById<Button>(R.id.btnTopMenu).setOnClickListener { switchTab(2) }
        findViewById<Button>(R.id.btnTopSettings).setOnClickListener { switchTab(3) }

        findViewById<Button>(R.id.btnSettingsApiKey).setOnClickListener { showApiKeyDialog() }
        findViewById<Button>(R.id.btnSettingsMemory).setOnClickListener { showMemoryDialog() }
        findViewById<Button>(R.id.btnAccessibility).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        findViewById<Button>(R.id.btnEnableKeyboard).setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }

        findViewById<LinearLayout>(R.id.cardCodeStudio).setOnClickListener { showCodeStudioDialog() }
        findViewById<LinearLayout>(R.id.cardMultiAi).setOnClickListener { showMultiAiDialog() }
        findViewById<LinearLayout>(R.id.cardWeather).setOnClickListener { sendMessage("Tell me the current live weather in my city") }
        findViewById<LinearLayout>(R.id.cardScreenControl).setOnClickListener {
            sendMessage("Read my current screen and tell me if there is any new message.")
        }

        findViewById<Button>(R.id.btnSend).setOnClickListener {
            val text = etPrompt.text.toString().trim()
            if (text.isNotEmpty()) {
                etPrompt.setText("")
                sendMessage(text)
            }
        }

        val btnAutoMic = findViewById<Button>(R.id.btnAutoMic)
        btnAutoMic.setOnClickListener {
            autoReplyMic = !autoReplyMic
            btnAutoMic.text = if (autoReplyMic) "Auto Reply: ON" else "Auto Reply: OFF"
            if (autoReplyMic) startSingleListen()
        }

        findViewById<Button>(R.id.btnQuickStopVoice).setOnClickListener {
            tts.stop()
            autoReplyMic = false
            btnAutoMic.text = "Auto Reply: OFF"
            speechRecognizer?.cancel()
            hologramView.hudState = JarvisHologramView.HudState.IDLE
        }

        findViewById<Button>(R.id.btnQuickCopyCode).setOnLongClickListener {
            if (lastCodeBlock.contains("<html", true) || lastCodeBlock.contains("<body", true)) {
                val wv = android.webkit.WebView(this).apply {
                    settings.javaScriptEnabled = true
                    loadDataWithBaseURL(null, lastCodeBlock, "text/html", "utf-8", null)
                }
                AlertDialog.Builder(this).setTitle("Alya Live Mini-App").setView(wv).setPositiveButton("Close", null).show()
            } else {
                Toast.makeText(this, "Generate an HTML app to run live", Toast.LENGTH_SHORT).show()
            }
            true
        }
        findViewById<Button>(R.id.btnQuickCopyCode).setOnClickListener {
            if (lastCodeBlock.isBlank()) Toast.makeText(this, "No code generated yet", Toast.LENGTH_SHORT).show()
            else {
                val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cb.setPrimaryClip(ClipData.newPlainText("Alya Code", lastCodeBlock))
                Toast.makeText(this, "Code copied to clipboard!", Toast.LENGTH_SHORT).show()
            }
        }
        findViewById<Button>(R.id.btnQuickShareCode).setOnClickListener {
            if (lastCodeBlock.isBlank()) Toast.makeText(this, "Generate code first to share", Toast.LENGTH_SHORT).show()
            else {
                val share = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, lastCodeBlock) }
                startActivity(Intent.createChooser(share, "Share Code"))
            }
        }
        findViewById<Button>(R.id.btnQuickTorch).setOnClickListener {
            val next = !executor.torchOn
            executor.toggleFlashlight(next)
            appendChat("\nAlya: Flashlight turned ${if (next) "ON" else "OFF"}.")
        }
        findViewById<Button>(R.id.btnQuickBattery).setOnClickListener { sendMessage("Check my full phone status and battery") }

        findViewById<Button>(R.id.btnClearHistory).setOnClickListener {
            gemini.clearHistory()
            executor.clearActivityLog()
            refreshHistoryView()
            Toast.makeText(this, "History cleared", Toast.LENGTH_SHORT).show()
        }
    }

    private fun resetIdleCheck() {}

    private fun switchTab(idx: Int) {
        tabHome.visibility = if (idx == 0) View.VISIBLE else View.GONE
        tabChat.visibility = if (idx == 1) View.VISIBLE else View.GONE
        tabHistory.visibility = if (idx == 2) View.VISIBLE else View.GONE
        tabSettings.visibility = if (idx == 3) View.VISIBLE else View.GONE

        val active = Color.parseColor("#38BDF8")
        val inactive = Color.parseColor("#94A3B8")
        navHome.setTextColor(if (idx == 0) active else inactive)
        navChat.setTextColor(if (idx == 1) active else inactive)
        navHistory.setTextColor(if (idx == 2) active else inactive)
        navSettings.setTextColor(if (idx == 3) active else inactive)

        if (idx == 2) refreshHistoryView()
    }

    private fun refreshHistoryView() {
        val count = gemini.getHistoryCount()
        tvHistoryCount.text = "Memory: $count (Unlimited) • Activity Log"
        tvHistoryContent.text = "=== Activity Log ===\n${executor.getActivityLogSummary()}\n\n=== Chat History ===\n${gemini.getFormattedHistory()}"
    }

    override fun onResume() { super.onResume(); refreshHudStatus() }

    private fun refreshHudStatus() {
        val bat = executor.getDeviceStatus().optInt("battery_percent", 0)
        val acc = if (JarvisAccessibilityService.instance != null) "ACCESS: ON" else "ACCESS: OFF"
        tvHudStatus.text = "BAT: $bat% • $acc • MOOD: ${gemini.currentMood}"
    }

    private fun startSingleListen() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestRuntimePermissions()
            return
        }
        tts.stop()
        hologramView.hudState = JarvisHologramView.HudState.LISTENING
        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) { hologramView.hudState = JarvisHologramView.HudState.LISTENING }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onError(error: Int) {
                        hologramView.hudState = if (gemini.currentMood == "ANGRY") JarvisHologramView.HudState.ANGRY else JarvisHologramView.HudState.IDLE
                    }
                    override fun onResults(results: Bundle?) {
                        val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim() ?: ""
                        etPrompt.setText("")
                        if (spoken.isNotBlank()) sendMessage(spoken)
                        else hologramView.hudState = JarvisHologramView.HudState.IDLE
                    }
                    override fun onPartialResults(partialResults: Bundle?) {
                        val p = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (!p.isNullOrBlank()) etPrompt.setText(p)
                    }
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }
        }
        val lang = spinnerLang.selectedItem.toString()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 5500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 4800L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 4000L)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        try {
            speechRecognizer?.startListening(intent)
        } catch (_: Exception) {
            hologramView.hudState = JarvisHologramView.HudState.IDLE
        }
    }

    private fun requestRuntimePermissions() {
        val perms = arrayOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.SEND_SMS,
            Manifest.permission.CAMERA
        )
        val missing = perms.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) ActivityCompat.requestPermissions(this, missing.toTypedArray(), 101)
    }

    private fun showApiKeyDialog() {
        val prefs = getSharedPreferences("jarvis_prefs", MODE_PRIVATE)
        val input = EditText(this).apply { hint = "Paste Gemini API Key"; setText(prefs.getString("api_key", "")) }
        AlertDialog.Builder(this)
            .setTitle("Gemini API Key")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                prefs.edit().putString("api_key", input.text.toString().trim()).apply()
                Toast.makeText(this, "API Key saved", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showMemoryDialog() {
        val mem = executor.getMemorySummary()
        AlertDialog.Builder(this)
            .setTitle("Alya AI Personal Facts")
            .setMessage(if (mem == "{}") "No personal facts saved yet." else mem)
            .setPositiveButton("OK", null)
            .setNeutralButton("Clear All") { _, _ ->
                executor.clearMemories()
                Toast.makeText(this, "All memories cleared", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun showCodeStudioDialog() {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 24, 40, 12) }
        val langs = arrayOf("Python", "Kotlin", "JavaScript", "HTML/CSS", "Java", "C++", "SQL", "Bash")
        val langSpinner = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, langs) }
        val taskInput = EditText(this).apply { hint = "What code to build? (e.g. Calculator, App)" }
        layout.addView(langSpinner)
        layout.addView(taskInput)

        AlertDialog.Builder(this)
            .setTitle("Alya AI Code & Termux Studio")
            .setView(layout)
            .setPositiveButton("Generate Code") { _, _ ->
                val codeLang = langSpinner.selectedItem.toString()
                val task = taskInput.text.toString().trim().ifEmpty { "a useful example program" }
                sendMessage("Write complete working $codeLang code for: $task")
            }
            .setNeutralButton("Run in Termux") { _, _ ->
                val cmd = taskInput.text.toString().trim().ifEmpty { "cd ~/jarvis_android_app && git status" }
                executor.runTermuxCommand(cmd)
                Toast.makeText(this, "Sent to Termux (also copied)", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showMultiAiDialog() {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 24, 40, 12) }
        val targets = arrayOf("ChatGPT", "Claude", "Gemini", "Perplexity", "Image AI")
        val targetSpinner = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, targets) }
        val promptInput = EditText(this).apply { hint = "What task or photo prompt to send?" }
        layout.addView(targetSpinner)
        layout.addView(promptInput)

        AlertDialog.Builder(this)
            .setTitle("Multi-AI Bridge")
            .setView(layout)
            .setPositiveButton("Open AI") { _, _ ->
                val t = targetSpinner.selectedItem.toString()
                val p = promptInput.text.toString().trim()
                executor.openOtherAi(t, p)
                Toast.makeText(this, "Opening $t (prompt copied)", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun sendMessage(text: String, imageBase64: String? = null) {
        appendChat("\nYou: $text")
        val prefs = getSharedPreferences("jarvis_prefs", MODE_PRIVATE)
        val apiKey = prefs.getString("api_key", "") ?: ""
        val lang = spinnerLang.selectedItem.toString()
        val persona = spinnerVoice.selectedItem.toString()

        hologramView.hudState = JarvisHologramView.HudState.THINKING
        CoroutineScope(Dispatchers.Main).launch {
            val reply = gemini.ask(apiKey, text, lang, persona, imageBase64)
            extractCodeBlock(reply)?.let { lastCodeBlock = it }
            val displayReply = reply.replace("```", "")
            appendChat("\nAlya: $displayReply")
            tvHomePreview.text = "Alya: $displayReply"
            refreshHudStatus()
            speak(reply, lang, persona)
        }
    }

    private fun extractCodeBlock(text: String): String? {
        val start = text.indexOf("```")
        if (start == -1) return null
        val afterFirst = text.indexOf('\n', start)
        if (afterFirst == -1) return null
        val end = text.indexOf("```", afterFirst)
        if (end == -1) return null
        return text.substring(afterFirst + 1, end).trim()
    }

    private fun appendChat(line: String) {
        tvChat.append("$line\n")
        tabChat.post { tabChat.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun speak(text: String, lang: String, persona: String) {
        val spokenOnly = text
            .replace(Regex("```[\\s\\S]*?```"), " I have written the code on screen. You can copy or share it. ")
            .replace("*", "").replace("#", "").replace("`", "")
        tts.language = Locale.forLanguageTag(lang)
        val basePitch = if (persona.contains("Female")) 1.18f else 0.88f
        when (gemini.currentMood) {
            "ANGRY" -> { tts.setPitch(basePitch - 0.08f); tts.setSpeechRate(1.06f) }
            "HAPPY" -> { tts.setPitch(basePitch + 0.06f); tts.setSpeechRate(1.03f) }
            else -> { tts.setPitch(basePitch); tts.setSpeechRate(0.96f) }
        }
        tts.speak(spokenOnly.take(600), TextToSpeech.QUEUE_FLUSH, null, "alya_utt")
    }

    override fun onInit(status: Int) {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                runOnUiThread {
                    hologramView.hudState = if (gemini.currentMood == "ANGRY") JarvisHologramView.HudState.ANGRY else JarvisHologramView.HudState.THINKING
                }
            }
            override fun onDone(utteranceId: String?) {
                runOnUiThread {
                    hologramView.hudState = if (gemini.currentMood == "ANGRY") JarvisHologramView.HudState.ANGRY else JarvisHologramView.HudState.IDLE
                    if (autoReplyMic) mainHandler.postDelayed({ startSingleListen() }, 350)
                }
            }
            override fun onError(utteranceId: String?) { runOnUiThread { hologramView.hudState = JarvisHologramView.HudState.IDLE } }
        })
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        speechRecognizer?.destroy()
        tts.shutdown()
        super.onDestroy()
    }
}
