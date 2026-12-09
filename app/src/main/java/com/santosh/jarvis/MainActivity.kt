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
import android.os.Environment
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.text.Editable
import android.text.TextWatcher
import android.util.Base64
import android.view.View
import android.webkit.WebView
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
import java.io.File
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var tvChat: TextView
    private lateinit var tvHomePreview: TextView
    private lateinit var tvHudStatus: TextView
    private lateinit var tvAiBrainInfo: TextView
    private lateinit var tvFilesList: TextView
    private lateinit var scrollChat: ScrollView
    private lateinit var tabHome: ScrollView
    private lateinit var tabChat: LinearLayout
    private lateinit var tabTools: ScrollView
    private lateinit var tabFiles: LinearLayout
    private lateinit var tabMore: ScrollView
    private lateinit var etPrompt: EditText
    private lateinit var etFileSearch: EditText
    private lateinit var spinnerLang: Spinner
    private lateinit var spinnerVoice: Spinner
    private lateinit var spinnerTheme: Spinner
    private lateinit var navHome: Button
    private lateinit var navChat: Button
    private lateinit var navTools: Button
    private lateinit var navFiles: Button
    private lateinit var navMore: Button

    private lateinit var tts: TextToSpeech
    private lateinit var executor: PhoneActionExecutor
    private lateinit var gemini: GeminiClient
    private var lastCodeBlock: String = ""
    private var lastReply: String = ""
    private var speechRecognizer: SpeechRecognizer? = null
    private var currentFileDir: File = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

    private val languages = listOf("hi-IN", "en-IN", "en-US", "de-DE", "ja-JP", "es-ES", "fr-FR", "ar-SA", "ko-KR", "ru-RU", "pt-BR", "it-IT")
    private val personas = listOf("Female Voice", "Male Voice")
    private val themes = listOf("Cyber Purple & Cyan", "Sakura Pink", "Electric Blue")

    private val cameraLauncher = registerForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp: Bitmap? ->
        if (bmp != null) {
            val baos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 80, baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            sendMessage("Look at me through the camera. Tell me who or what you see and talk to me warmly!", b64)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvChat = findViewById(R.id.tvChat)
        tvHomePreview = findViewById(R.id.tvHomePreview)
        tvHudStatus = findViewById(R.id.tvHudStatus)
        tvAiBrainInfo = findViewById(R.id.tvAiBrainInfo)
        tvFilesList = findViewById(R.id.tvFilesList)
        scrollChat = findViewById(R.id.scrollChat)
        tabHome = findViewById(R.id.tabHome)
        tabChat = findViewById(R.id.tabChat)
        tabTools = findViewById(R.id.tabTools)
        tabFiles = findViewById(R.id.tabFiles)
        tabMore = findViewById(R.id.tabMore)
        etPrompt = findViewById(R.id.etPrompt)
        etFileSearch = findViewById(R.id.etFileSearch)
        spinnerLang = findViewById(R.id.spinnerLang)
        spinnerVoice = findViewById(R.id.spinnerVoice)
        spinnerTheme = findViewById(R.id.spinnerTheme)
        navHome = findViewById(R.id.navHome)
        navChat = findViewById(R.id.navChat)
        navTools = findViewById(R.id.navTools)
        navFiles = findViewById(R.id.navFiles)
        navMore = findViewById(R.id.navMore)

        spinnerLang.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, languages)
        spinnerVoice.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, personas)
        spinnerTheme.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, themes)

        tts = TextToSpeech(this, this)
        executor = PhoneActionExecutor(this)
        gemini = GeminiClient(this, executor)

        requestRuntimePermissions()
        refreshHudStatus()
        switchTab(0)

        // 5-Tab Bottom Navigation
        navHome.setOnClickListener { switchTab(0) }
        navChat.setOnClickListener { switchTab(1) }
        navTools.setOnClickListener { switchTab(2) }
        navFiles.setOnClickListener { switchTab(3) }
        navMore.setOnClickListener { switchTab(4) }
        findViewById<Button>(R.id.btnTopSettings).setOnClickListener { switchTab(4) }

        // Home Actions
        findViewById<Button>(R.id.btnHomeVoice).setOnClickListener { startSingleListen() }
        findViewById<Button>(R.id.btnMic).setOnClickListener { startSingleListen() }
        findViewById<Button>(R.id.btnHomeCamera).setOnClickListener { launchCameraVision() }
        findViewById<Button>(R.id.btnAttachCamera).setOnClickListener { launchCameraVision() }
        findViewById<Button>(R.id.btnHomeType).setOnClickListener { etPrompt.requestFocus() }
        findViewById<Button>(R.id.btnHomeFiles).setOnClickListener { switchTab(3) }

        findViewById<Button>(R.id.btnTopStopVoice).setOnClickListener {
            tts.stop()
            speechRecognizer?.cancel()
        }

        // Chat Actions
        findViewById<Button>(R.id.btnChatReplay).setOnClickListener {
            if (lastReply.isNotBlank()) speak(lastReply, spinnerLang.selectedItem.toString(), spinnerVoice.selectedItem.toString())
        }
        findViewById<Button>(R.id.btnChatCopyCode).setOnClickListener {
            if (lastCodeBlock.isBlank()) Toast.makeText(this, "No code generated yet", Toast.LENGTH_SHORT).show()
            else {
                val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cb.setPrimaryClip(ClipData.newPlainText("Alya Code", lastCodeBlock))
                Toast.makeText(this, "Code copied!", Toast.LENGTH_SHORT).show()
            }
        }
        findViewById<Button>(R.id.btnChatCopyCode).setOnLongClickListener {
            if (lastCodeBlock.contains("<html", true) || lastCodeBlock.contains("<body", true)) {
                val wv = WebView(this).apply { settings.javaScriptEnabled = true; loadDataWithBaseURL(null, lastCodeBlock, "text/html", "utf-8", null) }
                AlertDialog.Builder(this).setTitle("Alya Live Mini-App").setView(wv).setPositiveButton("Close", null).show()
            } else {
                Toast.makeText(this, "Generate HTML app to run live", Toast.LENGTH_SHORT).show()
            }
            true
        }

        // Tools Screen Actions
        findViewById<Button>(R.id.toolCoding).setOnClickListener { showCodeStudioDialog() }
        findViewById<Button>(R.id.toolWebSearch).setOnClickListener { showQuickInputDialog("Web Search", "Search Google for...") { q -> sendMessage("Search Google for $q") } }
        findViewById<Button>(R.id.toolFiles).setOnClickListener { switchTab(3) }
        findViewById<Button>(R.id.toolImageGen).setOnClickListener { showMultiAiDialog() }
        findViewById<Button>(R.id.toolCalculator).setOnClickListener { showQuickInputDialog("Calculator", "e.g. 1250 * 18 / 100") { expr -> sendMessage("Calculate: $expr") } }
        findViewById<Button>(R.id.toolTranslator).setOnClickListener { showQuickInputDialog("Translator", "Text & target language...") { txt -> sendMessage("Translate this clearly: $txt") } }
        findViewById<Button>(R.id.toolKnowledge).setOnClickListener { showMemoryDialog() }
        findViewById<Button>(R.id.toolPhoneControls).setOnClickListener { showPhoneControlsDialog() }
        findViewById<Button>(R.id.toolWeather).setOnClickListener { sendMessage("Tell me the current live weather in my city") }

        // Files Screen Actions
        findViewById<Button>(R.id.fileCatAll).setOnClickListener { currentFileDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS); refreshFilesList() }
        findViewById<Button>(R.id.fileCatImg).setOnClickListener { currentFileDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES); refreshFilesList() }
        findViewById<Button>(R.id.fileCatDoc).setOnClickListener { currentFileDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS); refreshFilesList() }
        findViewById<Button>(R.id.fileCatAudio).setOnClickListener { currentFileDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC); refreshFilesList() }
        etFileSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { refreshFilesList() }
            override fun afterTextChanged(s: Editable?) {}
        })

        // More / Settings Actions
        findViewById<Button>(R.id.btnSettingsApiKey).setOnClickListener { showApiKeyDialog() }
        findViewById<Button>(R.id.btnAccessibility).setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        findViewById<Button>(R.id.btnEnableKeyboard).setOnClickListener { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        findViewById<Button>(R.id.btnSettingsMemory).setOnClickListener { showMemoryDialog() }
        findViewById<Button>(R.id.btnAboutAlya).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("About ALYA AI v9.0")
                .setMessage("Personal Anime AI Assistant\nModel: Gemini 3.5 Flash-Lite\nMemory: Unlimited SQLite\nFeatures: Voice, Camera Vision, Screen Control, Alya Keyboard, Termux Bridge, 25+ Tools.")
                .setPositiveButton("OK", null).show()
        }

        findViewById<Button>(R.id.btnSend).setOnClickListener {
            val text = etPrompt.text.toString().trim()
            if (text.isNotEmpty()) { etPrompt.setText(""); sendMessage(text) }
        }
    }

    private fun launchCameraVision() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            cameraLauncher.launch(null)
        } else requestRuntimePermissions()
    }

    private fun switchTab(idx: Int) {
        tabHome.visibility = if (idx == 0) View.VISIBLE else View.GONE
        tabChat.visibility = if (idx == 1) View.VISIBLE else View.GONE
        tabTools.visibility = if (idx == 2) View.VISIBLE else View.GONE
        tabFiles.visibility = if (idx == 3) View.VISIBLE else View.GONE
        tabMore.visibility = if (idx == 4) View.VISIBLE else View.GONE

        val active = Color.parseColor("#4FE3FF")
        val inactive = Color.parseColor("#94A3B8")
        navHome.setTextColor(if (idx == 0) active else inactive)
        navChat.setTextColor(if (idx == 1) active else inactive)
        navTools.setTextColor(if (idx == 2) active else inactive)
        navFiles.setTextColor(if (idx == 3) active else inactive)
        navMore.setTextColor(if (idx == 4) active else inactive)

        if (idx == 3) refreshFilesList()
        if (idx == 4) tvAiBrainInfo.text = "Model: Gemini 3.5 Flash-Lite\nMemory: ${gemini.getHistoryCount()} saved turns (Unlimited)\nMood: ${gemini.currentMood}\nAccessibility: ${if (JarvisAccessibilityService.instance != null) "ON" else "OFF"}"
    }

    private fun refreshFilesList() {
        val q = etFileSearch.text.toString().trim().lowercase()
        val files = currentFileDir.listFiles()?.filter { q.isBlank() || it.name.lowercase().contains(q) }?.take(40)
        if (files.isNullOrEmpty()) {
            tvFilesList.text = "No files found in ${currentFileDir.name}."
            return
        }
        val sb = StringBuilder()
        for (f in files) {
            val sizeKb = f.length() / 1024
            sb.append(if (f.isDirectory) "[Folder] " else "[File] ").append(f.name).append(" (").append(sizeKb).append(" KB)\n")
        }
        tvFilesList.text = sb.toString()
    }

    override fun onResume() { super.onResume(); refreshHudStatus() }

    private fun refreshHudStatus() {
        val bat = executor.getDeviceStatus().optInt("battery_percent", 0)
        val acc = if (JarvisAccessibilityService.instance != null) "ACCESS: ON" else "ACCESS: OFF"
        tvHudStatus.text = "BAT: $bat% • $acc • MOOD: ${gemini.currentMood}"
    }

    private fun startSingleListen() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestRuntimePermissions(); return
        }
        tts.stop()
        tvHudStatus.text = "LISTENING..."
        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) { tvHudStatus.text = "LISTENING..." }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onError(error: Int) { refreshHudStatus() }
                    override fun onResults(results: Bundle?) {
                        val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim() ?: ""
                        etPrompt.setText("")
                        if (spoken.isNotBlank()) sendMessage(spoken) else refreshHudStatus()
                    }
                    override fun onPartialResults(partialResults: Bundle?) {
                        partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { if (it.isNotBlank()) etPrompt.setText(it) }
                    }
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, spinnerLang.selectedItem.toString())
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 5500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 4800L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 4000L)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        try { speechRecognizer?.startListening(intent) } catch (_: Exception) { refreshHudStatus() }
    }

    private fun requestRuntimePermissions() {
        val perms = arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE, Manifest.permission.SEND_SMS, Manifest.permission.CAMERA)
        val missing = perms.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) ActivityCompat.requestPermissions(this, missing.toTypedArray(), 101)
    }

    private fun showQuickInputDialog(title: String, hintText: String, onGo: (String) -> Unit) {
        val input = EditText(this).apply { hint = hintText }
        AlertDialog.Builder(this).setTitle(title).setView(input)
            .setPositiveButton("Run") { _, _ -> input.text.toString().trim().let { if (it.isNotEmpty()) onGo(it) } }
            .setNegativeButton("Cancel", null).show()
    }

    private fun showPhoneControlsDialog() {
        val opts = arrayOf("Toggle Torch", "Read Screen Messages", "Flipkart Search", "Device Status & Battery", "Activity Log")
        AlertDialog.Builder(this).setTitle("Phone Controls").setItems(opts) { _, which ->
            when (which) {
                0 -> { val next = !executor.torchOn; executor.toggleFlashlight(next); Toast.makeText(this, "Torch ${if (next) "ON" else "OFF"}", Toast.LENGTH_SHORT).show() }
                1 -> sendMessage("Read my current screen and tell me if there is any new message.")
                2 -> showQuickInputDialog("Flipkart Search", "Product name...") { item -> executor.shopSearch("flipkart", item) }
                3 -> sendMessage("Check my full phone status and battery")
                4 -> AlertDialog.Builder(this).setTitle("Activity Log").setMessage(executor.getActivityLogSummary()).setPositiveButton("OK", null).show()
            }
        }.show()
    }

    private fun showApiKeyDialog() {
        val prefs = getSharedPreferences("jarvis_prefs", MODE_PRIVATE)
        val input = EditText(this).apply { hint = "Paste Gemini API Key"; setText(prefs.getString("api_key", "")) }
        AlertDialog.Builder(this).setTitle("Gemini API Key").setView(input)
            .setPositiveButton("Save") { _, _ -> prefs.edit().putString("api_key", input.text.toString().trim()).apply(); Toast.makeText(this, "API Key saved", Toast.LENGTH_SHORT).show() }
            .setNegativeButton("Cancel", null).show()
    }

    private fun showMemoryDialog() {
        val msg = "Saved Facts:\n${executor.getMemorySummary()}\n\nRecent Chat (${gemini.getHistoryCount()} total):\n${gemini.getFormattedHistory()}"
        AlertDialog.Builder(this).setTitle("Unlimited Memory & Knowledge").setMessage(msg)
            .setPositiveButton("OK", null)
            .setNeutralButton("Clear All") { _, _ -> gemini.clearHistory(); executor.clearMemories(); Toast.makeText(this, "Cleared", Toast.LENGTH_SHORT).show() }
            .show()
    }

    private fun showCodeStudioDialog() {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 24, 40, 12) }
        val langs = arrayOf("Python", "Kotlin", "JavaScript", "HTML/CSS", "Java", "C++", "SQL", "Bash")
        val langSpinner = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, langs) }
        val taskInput = EditText(this).apply { hint = "What code to build?" }
        layout.addView(langSpinner); layout.addView(taskInput)
        AlertDialog.Builder(this).setTitle("Coding Assistant & Termux").setView(layout)
            .setPositiveButton("Generate Code") { _, _ -> sendMessage("Write complete working ${langSpinner.selectedItem} code for: ${taskInput.text.toString().trim().ifEmpty { "example app" }}") }
            .setNeutralButton("Run in Termux") { _, _ -> executor.runTermuxCommand(taskInput.text.toString().trim().ifEmpty { "cd ~/jarvis_android_app && git status" }); Toast.makeText(this, "Sent to Termux", Toast.LENGTH_SHORT).show() }
            .setNegativeButton("Cancel", null).show()
    }

    private fun showMultiAiDialog() {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 24, 40, 12) }
        val targets = arrayOf("ChatGPT", "Claude", "Gemini", "Perplexity", "Image AI")
        val targetSpinner = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, targets) }
        val promptInput = EditText(this).apply { hint = "What task or photo prompt?" }
        layout.addView(targetSpinner); layout.addView(promptInput)
        AlertDialog.Builder(this).setTitle("Image & Multi-AI Bridge").setView(layout)
            .setPositiveButton("Open AI") { _, _ -> executor.openOtherAi(targetSpinner.selectedItem.toString(), promptInput.text.toString().trim()); Toast.makeText(this, "Opening AI (prompt copied)", Toast.LENGTH_SHORT).show() }
            .setNegativeButton("Cancel", null).show()
    }

    private fun sendMessage(text: String, imageBase64: String? = null) {
        appendChat("\nYou: $text")
        val apiKey = getSharedPreferences("jarvis_prefs", MODE_PRIVATE).getString("api_key", "") ?: ""
        val lang = spinnerLang.selectedItem.toString()
        val persona = spinnerVoice.selectedItem.toString()
        tvHudStatus.text = "THINKING..."
        CoroutineScope(Dispatchers.Main).launch {
            val reply = gemini.ask(apiKey, text, lang, persona, imageBase64)
            lastReply = reply
            extractCodeBlock(reply)?.let { lastCodeBlock = it }
            val displayReply = reply.replace("```", "")
            appendChat("\nAlya: $displayReply")
            tvHomePreview.text = "Alya: $displayReply"
            refreshHudStatus()
            speak(reply, lang, persona)
        }
    }

    private fun extractCodeBlock(text: String): String? {
        val start = text.indexOf("```"); if (start == -1) return null
        val afterFirst = text.indexOf('\n', start); if (afterFirst == -1) return null
        val end = text.indexOf("```", afterFirst); if (end == -1) return null
        return text.substring(afterFirst + 1, end).trim()
    }

    private fun appendChat(line: String) {
        tvChat.append("$line\n")
        scrollChat.post { scrollChat.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun speak(text: String, lang: String, persona: String) {
        val spokenOnly = text.replace(Regex("```[\\s\\S]*?```"), " I have written the code on screen. ").replace("*", "").replace("#", "").replace("`", "")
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
            override fun onStart(utteranceId: String?) { runOnUiThread { tvHudStatus.text = "SPEAKING... • MOOD: ${gemini.currentMood}" } }
            override fun onDone(utteranceId: String?) { runOnUiThread { refreshHudStatus() } }
            override fun onError(utteranceId: String?) { runOnUiThread { refreshHudStatus() } }
        })
    }

    override fun onDestroy() { speechRecognizer?.destroy(); tts.shutdown(); super.onDestroy() }
}
