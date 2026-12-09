package com.santosh.jarvis

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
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
    private lateinit var tvHudStatus: TextView
    private lateinit var scrollChat: ScrollView
    private lateinit var etPrompt: EditText
    private lateinit var spinnerLang: Spinner
    private lateinit var spinnerVoice: Spinner
    private lateinit var hologramView: JarvisHologramView
    private lateinit var tts: TextToSpeech
    private lateinit var executor: PhoneActionExecutor
    private lateinit var gemini: GeminiClient
    private var lastCodeBlock: String = ""

    private val languages = listOf("hi-IN", "en-IN", "en-US", "ja-JP", "es-ES", "fr-FR", "de-DE", "ar-SA")
    private val personas = listOf("Male Voice", "Female Voice")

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
        tvHudStatus = findViewById(R.id.tvHudStatus)
        scrollChat = findViewById(R.id.scrollChat)
        etPrompt = findViewById(R.id.etPrompt)
        spinnerLang = findViewById(R.id.spinnerLang)
        spinnerVoice = findViewById(R.id.spinnerVoice)
        hologramView = findViewById(R.id.hologramView)

        spinnerLang.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, languages)
        spinnerVoice.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, personas)

        tts = TextToSpeech(this, this)
        executor = PhoneActionExecutor(this)
        gemini = GeminiClient(executor)

        requestRuntimePermissions()
        refreshHudStatus()

        hologramView.setOnClickListener { startVoiceInput() }
        findViewById<Button>(R.id.btnMic).setOnClickListener { startVoiceInput() }
        findViewById<Button>(R.id.btnSettings).setOnClickListener { showApiKeyDialog() }
        findViewById<Button>(R.id.btnMemory).setOnClickListener { showMemoryDialog() }
        findViewById<Button>(R.id.btnAccessibility).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        findViewById<Button>(R.id.btnSend).setOnClickListener {
            val text = etPrompt.text.toString().trim()
            if (text.isNotEmpty()) {
                etPrompt.setText("")
                sendMessage(text)
            }
        }

        findViewById<Button>(R.id.btnQuickCode).setOnClickListener { showCodeStudioDialog() }
        findViewById<Button>(R.id.btnQuickCopyCode).setOnClickListener {
            if (lastCodeBlock.isBlank()) {
                Toast.makeText(this, "अभी कोई कोड नहीं बना है", Toast.LENGTH_SHORT).show()
            } else {
                val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cb.setPrimaryClip(ClipData.newPlainText("Alya Code", lastCodeBlock))
                Toast.makeText(this, "कोड क्लिपबोर्ड पर कॉपी हो गया!", Toast.LENGTH_SHORT).show()
            }
        }
        findViewById<Button>(R.id.btnQuickShareCode).setOnClickListener {
            if (lastCodeBlock.isBlank()) {
                Toast.makeText(this, "शेयर करने के लिए पहले कोड बनाएँ", Toast.LENGTH_SHORT).show()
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
        findViewById<Button>(R.id.btnQuickBattery).setOnClickListener { sendMessage("मेरे फोन का पूरा स्टेटस और बैटरी बताओ") }
        findViewById<Button>(R.id.btnQuickStopVoice).setOnClickListener {
            tts.stop()
            hologramView.hudState = JarvisHologramView.HudState.IDLE
        }
        findViewById<Button>(R.id.btnQuickClear).setOnClickListener {
            gemini.clearHistory()
            tvChat.text = "Alya AI v3.0 एडवांस तैयार है।"
        }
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
        hologramView.hudState = JarvisHologramView.HudState.LISTENING
        val lang = spinnerLang.selectedItem.toString()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
        }
        speechLauncher.launch(intent)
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
        val input = EditText(this).apply {
            hint = "Gemini API Key पेस्ट करें"
            setText(prefs.getString("api_key", ""))
        }
        AlertDialog.Builder(this)
            .setTitle("Gemini API Key")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                prefs.edit().putString("api_key", input.text.toString().trim()).apply()
                Toast.makeText(this, "API Key सेव हो गई", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showMemoryDialog() {
        val mem = executor.getMemorySummary()
        AlertDialog.Builder(this)
            .setTitle("Alya AI Memory")
            .setMessage(if (mem == "{}") "अभी कोई पर्सनल मेमोरी सेव नहीं है।" else mem)
            .setPositiveButton("OK", null)
            .setNeutralButton("Clear All") { _, _ ->
                executor.clearMemories()
                Toast.makeText(this, "सारी मेमोरी साफ हो गई", Toast.LENGTH_SHORT).show()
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
            hint = "क्या कोड बनाना है? (जैसे: Calculator, Login Page, API)"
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
        scrollChat.post { scrollChat.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun speak(text: String, lang: String, persona: String) {
        val spokenOnly = text
            .replace(Regex("```[\\s\\S]*?```"), " मैंने कोड स्क्रीन पर लिख दिया है। आप Copy Code या Share Code बटन से उपयोग कर सकते हैं। ")
            .replace("*", "")
            .replace("#", "")
            .replace("`", "")
        tts.language = Locale.forLanguageTag(lang)
        tts.setPitch(if (persona.contains("Female")) 1.2f else 0.85f)
        tts.speak(spokenOnly.take(600), TextToSpeech.QUEUE_FLUSH, null, "jarvis_utt")
    }

    override fun onInit(status: Int) {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { runOnUiThread { hologramView.hudState = JarvisHologramView.HudState.THINKING } }
            override fun onDone(utteranceId: String?) { runOnUiThread { hologramView.hudState = JarvisHologramView.HudState.IDLE } }
            override fun onError(utteranceId: String?) { runOnUiThread { hologramView.hudState = JarvisHologramView.HudState.IDLE } }
        })
    }

    override fun onDestroy() {
        tts.shutdown()
        super.onDestroy()
    }
}
