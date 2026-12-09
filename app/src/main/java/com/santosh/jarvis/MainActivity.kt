package com.santosh.jarvis

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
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
    private var autoMicEnabled: Boolean = false
    private var speechRecognizer: SpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private val languages = listOf("hi-IN", "en-IN", "en-US", "ja-JP", "es-ES", "fr-FR", "de-DE", "ar-SA")
    private val personas = listOf("Female Voice", "Male Voice")

    private val speechLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        hologramView.hudState = JarvisHologramView.HudState.IDLE
        val matches = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        val spoken = matches?.firstOrNull()
        if (!spoken.isNullOrBlank()) sendMessage(spoken)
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

        hologramView.setOnClickListener { startVoiceInput() }
        findViewById<Button>(R.id.navMicOrb).setOnClickListener { startVoiceInput() }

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
            autoMicEnabled = !autoMicEnabled
            btnAutoMic.text = if (autoMicEnabled) "Hey Alya: ON" else "Auto Mic: OFF"
            if (autoMicEnabled) {
                ContextCompat.startForegroundService(this, Intent(this, AlyaKeepAliveService::class.java))
                Toast.makeText(this, "अब 'Okay Alya' या 'Hey Alya' बोलें", Toast.LENGTH_SHORT).show()
                startContinuousListening()
            } else {
                stopService(Intent(this, AlyaKeepAliveService::class.java))
                stopContinuousListening()
            }
        }

        findViewById<Button>(R.id.btnQuickStopVoice).setOnClickListener {
            tts.stop()
            autoMicEnabled = false
            btnAutoMic.text = "Auto Mic: OFF"
            stopService(Intent(this, AlyaKeepAliveService::class.java))
            stopContinuousListening()
        }

        findViewById<Button>(R.id.btnQuickCopyCode).setOnClickListener {
            if (lastCodeBlock.isBlank()) {
                Toast.makeText(this, "No code generated yet", Toast.LENGTH_SHORT).show()
            } else {
                val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cb.setPrimaryClip(ClipData.newPlainText("Alya Code", lastCodeBlock))
                Toast.makeText(this, "Code copied to clipboard!", Toast.LENGTH_SHORT).show()
            }
        }
        findViewById<Button>(R.id.btnQuickShareCode).setOnClickListener {
            if (lastCodeBlock.isBlank()) {
                Toast.makeText(this, "Generate code first to share", Toast.LENGTH_SHORT).show()
            } else {
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, lastCodeBlock)
                }
                startActivity(Intent.createChooser(share, "Share Code"))
            }
        }
        findViewById<Button>(R.id.btnQuickTorch).setOnClickListener {
            val next = !executor.torchOn
            executor.toggleFlashlight(next)
            appendChat("\nआलिया: टॉर्च ${if (next) "ऑन" else "ऑफ"} कर दिया है।")
        }
        findViewById<Button>(R.id.btnQuickBattery).setOnClickListener { sendMessage("Check my full phone status and battery") }

        findViewById<Button>(R.id.btnClearHistory).setOnClickListener {
            gemini.clearHistory()
            executor.clearActivityLog()
            refreshHistoryView()
            Toast.makeText(this, "History cleared", Toast.LENGTH_SHORT).show()
        }
    }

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
        tvHistoryCount.text = "Memory: $count / 1000  •  Activity Log"
        tvHistoryContent.text = "=== Activity Log ===\n${executor.getActivityLogSummary()}\n\n=== Chat History ===\n${gemini.getFormattedHistory()}"
    }

    override fun onResume() {
        super.onResume()
        refreshHudStatus()
    }

    private fun refreshHudStatus() {
        val bat = executor.getDeviceStatus().optInt("battery_percent", 0)
        val acc = if (JarvisAccessibilityService.instance != null) "ACCESS: ON" else "ACCESS: OFF"
        tvHudStatus.text = "BAT: $bat%  •  $acc"
    }

    private fun startVoiceInput() {
        if (autoMicEnabled) {
            startContinuousListening()
            return
        }
        hologramView.hudState = JarvisHologramView.HudState.LISTENING
        val lang = spinnerLang.selectedItem.toString()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 5000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 4500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 4000L)
        }
        speechLauncher.launch(intent)
    }

    private fun setBeepMute(mute: Boolean) {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val flag = if (mute) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE
            am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, flag, 0)
            am.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, flag, 0)
        } catch (_: Exception) {}
    }

    private fun startContinuousListening() {
        if (!autoMicEnabled) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestRuntimePermissions()
            return
        }
        tts.stop()
        hologramView.hudState = JarvisHologramView.HudState.LISTENING
        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        mainHandler.postDelayed({ setBeepMute(false) }, 250)
                        hologramView.hudState = JarvisHologramView.HudState.LISTENING
                    }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onError(error: Int) {
                        setBeepMute(false)
                        if (autoMicEnabled) mainHandler.postDelayed({ startContinuousListening() }, 1600)
                        else hologramView.hudState = JarvisHologramView.HudState.IDLE
                    }
                    override fun onResults(results: Bundle?) {
                        setBeepMute(false)
                        val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim() ?: ""
                        val lower = spoken.lowercase()
                        val wakeVariants = listOf("alya", "alia", "aliya", "aaliyah", "आलिया", "अलिया", "अलीया", "आलीया")
                        val hasWakeWord = wakeVariants.any { lower.contains(it) }
                        if (spoken.isNotBlank() && hasWakeWord) {
                            var cleanCmd = spoken
                                .replace(Regex("(?i)(hey|okay|ok)?\s*(alya|alia|aliya|aaliyah)"), "")
                            for (w in listOf("ओके आलिया", "हे आलिया", "आलिया", "अलिया", "अलीया", "आलीया")) {
                                cleanCmd = cleanCmd.replace(w, "")
                            }
                            cleanCmd = cleanCmd.trim()
                            if (cleanCmd.isBlank()) {
                                val bringFront = Intent(this@MainActivity, MainActivity::class.java).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                                }
                                startActivity(bringFront)
                                val greet = "हाँ जी संतोष जी, बोलिए!"
                                appendChat("\nआलिया: $greet")
                                speak(greet, spinnerLang.selectedItem.toString(), spinnerVoice.selectedItem.toString())
                            } else {
                                sendMessage(cleanCmd)
                            }
                        } else if (autoMicEnabled) {
                            mainHandler.postDelayed({ startContinuousListening() }, 1400)
                        }
                    }
                    override fun onPartialResults(partialResults: Bundle?) { val p = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull(); if (!p.isNullOrBlank()) etPrompt.setText(p) }
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }
        }
        val lang = spinnerLang.selectedItem.toString()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 5000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 4500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 4000L)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        try {
            setBeepMute(true)
            speechRecognizer?.startListening(intent)
        } catch (_: Exception) {
            setBeepMute(false)
            if (autoMicEnabled) mainHandler.postDelayed({ startContinuousListening() }, 1200)
        }
    }

    private fun stopContinuousListening() {
        mainHandler.removeCallbacksAndMessages(null)
        speechRecognizer?.stopListening()
        speechRecognizer?.cancel()
        hologramView.hudState = JarvisHologramView.HudState.IDLE
    }

    private fun requestRuntimePermissions() {
        val perms = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.SEND_SMS,
            Manifest.permission.CAMERA
        )
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = perms.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) ActivityCompat.requestPermissions(this, missing.toTypedArray(), 101)
    }

    private fun showApiKeyDialog() {
        val prefs = getSharedPreferences("jarvis_prefs", MODE_PRIVATE)
        val input = EditText(this).apply {
            hint = "Paste Gemini API Key"
            setText(prefs.getString("api_key", ""))
        }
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
            .setTitle("Alya AI Personal Memory")
            .setMessage(if (mem == "{}") "अभी कोई पर्सनल मेमोरी सेव नहीं है।" else mem)
            .setPositiveButton("OK", null)
            .setNeutralButton("Clear All") { _, _ ->
                executor.clearMemories()
                Toast.makeText(this, "All memories cleared", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun showCodeStudioDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 24, 40, 12)
        }
        val langs = arrayOf("Python", "Kotlin", "JavaScript", "HTML/CSS", "Java", "C++", "SQL", "Bash")
        val langSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, langs)
        }
        val taskInput = EditText(this).apply {
            hint = "What code to build? (e.g. Calculator, Login Page, App)"
        }
        layout.addView(langSpinner)
        layout.addView(taskInput)

        AlertDialog.Builder(this)
            .setTitle("Alya AI Code Studio")
            .setView(layout)
            .setPositiveButton("Generate Code") { _, _ ->
                val codeLang = langSpinner.selectedItem.toString()
                val task = taskInput.text.toString().trim().ifEmpty { "एक उपयोगी उदाहरण प्रोग्राम" }
                sendMessage("$codeLang में पूरा और वर्किंग कोड लिखो: $task")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showMultiAiDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 24, 40, 12)
        }
        val targets = arrayOf("ChatGPT", "Claude", "Gemini", "Perplexity", "Image AI")
        val targetSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, targets)
        }
        val promptInput = EditText(this).apply {
            hint = "What task or photo prompt to send?"
        }
        layout.addView(targetSpinner)
        layout.addView(promptInput)

        AlertDialog.Builder(this)
            .setTitle("Multi-AI Bridge")
            .setView(layout)
            .setPositiveButton("Open AI") { _, _ ->
                val t = targetSpinner.selectedItem.toString()
                val p = promptInput.text.toString().trim()
                executor.openOtherAi(t, p)
                Toast.makeText(this, "$t खुल रहा है (प्रॉम्प्ट कॉपी हो गया)", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun sendMessage(text: String) {
        appendChat("\nआप: $text")
        val prefs = getSharedPreferences("jarvis_prefs", MODE_PRIVATE)
        val apiKey = prefs.getString("api_key", "") ?: ""
        val lang = spinnerLang.selectedItem.toString()
        val persona = spinnerVoice.selectedItem.toString()

        hologramView.hudState = JarvisHologramView.HudState.THINKING
        CoroutineScope(Dispatchers.Main).launch {
            val reply = gemini.ask(apiKey, text, lang, persona)
            extractCodeBlock(reply)?.let { lastCodeBlock = it }
            val displayReply = reply.replace("```", "")
            appendChat("\nआलिया: $displayReply")
            tvHomePreview.text = "आलिया: $displayReply"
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
            .replace(Regex("```[\\s\\S]*?```"), " मैंने कोड स्क्रीन पर लिख दिया है। आप Copy Code या Share Code बटन से उपयोग कर सकते हैं। ")
            .replace("*", "")
            .replace("#", "")
            .replace("`", "")
        tts.language = Locale.forLanguageTag(lang)
        val isExcited = spokenOnly.contains("!") || spokenOnly.contains("वाह") || spokenOnly.contains("बिल्कुल")
        val basePitch = if (persona.contains("Female")) 1.18f else 0.88f
        tts.setPitch(if (isExcited) basePitch + 0.06f else basePitch)
        tts.setSpeechRate(if (isExcited) 1.04f else 0.96f)
        tts.speak(spokenOnly.take(600), TextToSpeech.QUEUE_FLUSH, null, "alya_utt")
    }

    override fun onInit(status: Int) {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { runOnUiThread { hologramView.hudState = JarvisHologramView.HudState.THINKING } }
            override fun onDone(utteranceId: String?) {
                runOnUiThread {
                    hologramView.hudState = JarvisHologramView.HudState.IDLE
                    if (autoMicEnabled) mainHandler.postDelayed({ startContinuousListening() }, 450)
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
