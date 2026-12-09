package com.santosh.jarvis

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Build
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
import android.view.Gravity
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

    private lateinit var rootContainer: LinearLayout
    private lateinit var chatContainer: LinearLayout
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
    private lateinit var composerBar: LinearLayout
    private lateinit var etPrompt: EditText
    private lateinit var etFileSearch: EditText
    private lateinit var spinnerLang: Spinner
    private lateinit var spinnerVoice: Spinner
    private lateinit var spinnerTheme: Spinner
    private lateinit var navHomeText: TextView
    private lateinit var navChatText: TextView
    private lateinit var navToolsText: TextView
    private lateinit var navFilesText: TextView
    private lateinit var navMoreText: TextView
    private lateinit var swFloatingAlya: Switch
    private lateinit var swVoiceMod: Switch

    private lateinit var tts: TextToSpeech
    private lateinit var executor: PhoneActionExecutor
    private lateinit var gemini: GeminiClient
    private var lastCodeBlock: String = ""
    private var lastReply: String = ""
    private var customPitch: Float = 1.15f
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

        rootContainer = findViewById(R.id.rootContainer)
        chatContainer = findViewById(R.id.chatContainer)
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
        composerBar = findViewById(R.id.composerBar)
        etPrompt = findViewById(R.id.etPrompt)
        etFileSearch = findViewById(R.id.etFileSearch)
        spinnerLang = findViewById(R.id.spinnerLang)
        spinnerVoice = findViewById(R.id.spinnerVoice)
        spinnerTheme = findViewById(R.id.spinnerTheme)
        navHomeText = findViewById(R.id.navHomeText)
        navChatText = findViewById(R.id.navChatText)
        navToolsText = findViewById(R.id.navToolsText)
        navFilesText = findViewById(R.id.navFilesText)
        navMoreText = findViewById(R.id.navMoreText)
        swFloatingAlya = findViewById(R.id.swFloatingAlya)
        swVoiceMod = findViewById(R.id.swVoiceMod)

        spinnerLang.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, languages)
        spinnerVoice.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, personas)
        spinnerTheme.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, themes)

        spinnerTheme.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                val bg = when (pos) { 1 -> Color.parseColor("#18071E"); 2 -> Color.parseColor("#040D2B"); else -> Color.parseColor("#070A22") }
                rootContainer.setBackgroundColor(bg)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        tts = TextToSpeech(this, this)
        executor = PhoneActionExecutor(this)
        gemini = GeminiClient(this, executor)

        addChatBubble("ALYA AI v11.0 ready! I can type visibly, play YouTube songs, scroll up/down, create & download images, and float over any app!", isUser = false)
        requestRuntimePermissions()
        refreshHudStatus()
        switchTab(0)

        // Sliders & Personality Pills in AI Brain
        val tvCreat = findViewById<TextView>(R.id.tvCreativityLabel)
        findViewById<SeekBar>(R.id.seekCreativity).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                gemini.creativityLevel = (p / 100f).coerceIn(0.1f, 1.0f)
                tvCreat.text = "Creativity Level: ${String.format(Locale.US, "%.2f", gemini.creativityLevel)}"
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        val tvPitch = findViewById<TextView>(R.id.tvPitchLabel)
        findViewById<SeekBar>(R.id.seekPitch).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                customPitch = 0.7f + (p / 100f) * 0.8f
                tvPitch.text = "Voice Pitch: ${String.format(Locale.US, "%.2fx", customPitch)}"
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        val pAna = findViewById<TextView>(R.id.pAnalytical)
        val pWarm = findViewById<TextView>(R.id.pWarm)
        val pPlay = findViewById<TextView>(R.id.pPlayful)
        val pCute = findViewById<TextView>(R.id.pCute)
        fun selectPersonality(active: TextView, mode: String) {
            listOf(pAna, pWarm, pPlay, pCute).forEach {
                it.setBackgroundResource(if (it == active) R.drawable.pill_active_bg else R.drawable.pill_outline_bg)
                it.setTextColor(Color.parseColor(if (it == active) "#4FE3FF" else "#E2E8F0"))
            }
            gemini.personalityMode = mode
        }
        pAna.setOnClickListener { selectPersonality(pAna, "Analytical") }
        pWarm.setOnClickListener { selectPersonality(pWarm, "Warm") }
        pPlay.setOnClickListener { selectPersonality(pPlay, "Playful") }
        pCute.setOnClickListener { selectPersonality(pCute, "Cute & Caring") }

        swFloatingAlya.setOnCheckedChangeListener { _, isChecked -> toggleFloatingAlya(isChecked) }
        findViewById<View>(R.id.btnHomeFloating).setOnClickListener {
            swFloatingAlya.isChecked = !swFloatingAlya.isChecked
        }

        // 5-Tab Navigation
        findViewById<View>(R.id.navHome).setOnClickListener { switchTab(0) }
        findViewById<View>(R.id.navChat).setOnClickListener { switchTab(1) }
        findViewById<View>(R.id.navTools).setOnClickListener { switchTab(2) }
        findViewById<View>(R.id.navMore).setOnClickListener { switchTab(3) }
        findViewById<View>(R.id.navFiles).setOnClickListener { switchTab(4) }
        findViewById<View>(R.id.btnTopSettings).setOnClickListener { switchTab(3) }
        findViewById<View>(R.id.cardHomeReply).setOnClickListener { switchTab(1) }

        // Home & Composer Actions
        findViewById<View>(R.id.btnHomeVoice).setOnClickListener { startSingleListen() }
        findViewById<View>(R.id.btnMic).setOnClickListener { startSingleListen() }
        findViewById<View>(R.id.btnHomeCamera).setOnClickListener { launchCameraVision() }
        findViewById<View>(R.id.btnAttachCamera).setOnClickListener { launchCameraVision() }
        findViewById<View>(R.id.btnHomeFiles).setOnClickListener { switchTab(4) }
        findViewById<View>(R.id.btnTopStopVoice).setOnClickListener { tts.stop(); speechRecognizer?.cancel(); refreshHudStatus() }

        // Chat Quick Chips
        findViewById<View>(R.id.chipQuickImage).setOnClickListener {
            showQuickInputDialog("Generate & Download Image", "Describe image (e.g. cute anime girl in rain)...") { p -> sendMessage("Generate and download an image of: $p") }
        }
        findViewById<View>(R.id.chipQuickMusic).setOnClickListener {
            showQuickInputDialog("Play Song on YouTube", "Song name...") { q -> sendMessage("Play $q song on YouTube") }
        }
        findViewById<View>(R.id.chipQuickGemini).setOnClickListener {
            showQuickInputDialog("Ask Gemini App (Type & Send)", "Prompt to type visibly in Gemini...") { p -> executor.openOtherAi("Gemini", p) }
        }

        findViewById<View>(R.id.btnChatReplay).setOnClickListener {
            if (lastReply.isNotBlank()) speak(lastReply, spinnerLang.selectedItem.toString(), spinnerVoice.selectedItem.toString())
        }
        findViewById<View>(R.id.btnChatCopyCode).setOnClickListener {
            if (lastCodeBlock.isBlank()) Toast.makeText(this, "No code generated yet", Toast.LENGTH_SHORT).show()
            else {
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Alya Code", lastCodeBlock))
                Toast.makeText(this, "Code copied!", Toast.LENGTH_SHORT).show()
            }
        }
        findViewById<View>(R.id.btnChatCopyCode).setOnLongClickListener {
            if (lastCodeBlock.contains("<html", true) || lastCodeBlock.contains("<body", true)) {
                val wv = WebView(this).apply { settings.javaScriptEnabled = true; loadDataWithBaseURL(null, lastCodeBlock, "text/html", "utf-8", null) }
                AlertDialog.Builder(this).setTitle("Alya Live Mini-App").setView(wv).setPositiveButton("Close", null).show()
            } else Toast.makeText(this, "Generate HTML app to run live", Toast.LENGTH_SHORT).show()
            true
        }

        // Tools Screen
        findViewById<View>(R.id.toolCoding).setOnClickListener { showCodeStudioDialog() }
        findViewById<View>(R.id.toolImageGen).setOnClickListener {
            showQuickInputDialog("Image Studio", "Describe image to generate & download...") { p -> sendMessage("Generate and download an image of: $p") }
        }
        findViewById<View>(R.id.toolWebSearch).setOnClickListener {
            showQuickInputDialog("YouTube / Web Search", "Song or search query...") { q -> sendMessage("Play or search: $q") }
        }
        findViewById<View>(R.id.toolTranslator).setOnClickListener { showQuickInputDialog("Translator", "Text & target language...") { txt -> sendMessage("Translate clearly: $txt") } }

        findViewById<View>(R.id.toolKnowledge).setOnClickListener { showMemoryDialog() }
        findViewById<View>(R.id.toolPhoneControls).setOnClickListener { showPhoneControlsDialog() }
        
        findViewById<View>(R.id.toolPhotoEdit).setOnClickListener {
            showQuickInputDialog("Photo & Video Studio", "e.g. Trim video or apply warm filter...") { task ->
                sendMessage("Help me edit photo/video or give exact Termux ffmpeg command for: $task")
            }
        }
        findViewById<View>(R.id.toolHisab).setOnClickListener {
            showQuickInputDialog("Voice Hisab (Expense)", "e.g. Today 150 rupees petrol") { exp ->
                sendMessage("Save this expense to memory and tell my total: $exp")
            }
        }
        findViewById<View>(R.id.toolWeather).setOnClickListener { sendMessage("Tell me the current live weather in my city") }

        // Files Screen
        val catAll = findViewById<TextView>(R.id.fileCatAll)
        val catImg = findViewById<TextView>(R.id.fileCatImg)
        val catDoc = findViewById<TextView>(R.id.fileCatDoc)
        val catAudio = findViewById<TextView>(R.id.fileCatAudio)
        fun selectFileCat(active: TextView, dir: File) {
            listOf(catAll, catImg, catDoc, catAudio).forEach {
                it.setBackgroundResource(if (it == active) R.drawable.pill_active_bg else R.drawable.pill_outline_bg)
                it.setTextColor(Color.parseColor(if (it == active) "#4FE3FF" else "#E2E8F0"))
            }
            currentFileDir = dir
            refreshFilesList()
        }
        catAll.setOnClickListener { selectFileCat(catAll, Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)) }
        catImg.setOnClickListener { selectFileCat(catImg, File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "ALYA_AI")) }
        catDoc.setOnClickListener { selectFileCat(catDoc, Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)) }
        catAudio.setOnClickListener { selectFileCat(catAudio, Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)) }

        etFileSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { refreshFilesList() }
            override fun afterTextChanged(s: Editable?) {}
        })

        // AI Brain / Settings Actions
        findViewById<View>(R.id.btnSettingsApiKey).setOnClickListener { showApiKeyDialog() }
        findViewById<View>(R.id.btnAccessibility).setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        findViewById<View>(R.id.btnEnableKeyboard).setOnClickListener { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        findViewById<View>(R.id.btnSettingsMemory).setOnClickListener { showMemoryDialog() }
        findViewById<View>(R.id.btnAboutAlya).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("About ALYA AI v11.0")
                .setMessage("Final Showcase Edition\nFeatures: Floating Animated Alya, Visible Typing + Send, YouTube Auto-Play, Scroll Up/Down, Auto-Download AI Images, 7 Emotions, Alya Keyboard, Termux Bridge.")
                .setPositiveButton("OK", null).show()
        }

        findViewById<View>(R.id.btnSend).setOnClickListener {
            val text = etPrompt.text.toString().trim()
            if (text.isNotEmpty()) { etPrompt.setText(""); sendMessage(text) }
        }

        intent.getStringExtra("READ_SCREEN_TEXT")?.let { scr ->
            if (scr.isNotBlank()) sendMessage("Read this screen text clearly in simple Hindi and tell me who said what: $scr")
        }
        if (intent.getBooleanExtra("START_VOICE", false)) {
            startSingleListen()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra("READ_SCREEN_TEXT")?.let { scr ->
            if (scr.isNotBlank()) sendMessage("Read this screen text clearly in simple Hindi and tell me who said what: $scr")
        }
        if (intent.getBooleanExtra("START_VOICE", false)) startSingleListen()
    }

    private fun toggleFloatingAlya(enable: Boolean) {
        if (enable) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
                swFloatingAlya.isChecked = false
                Toast.makeText(this, "Allow 'Display over other apps' for Floating Alya", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                return
            }
            startService(Intent(this, FloatingAlyaService::class.java))
            Toast.makeText(this, "Floating Alya ON", Toast.LENGTH_SHORT).show()
        } else {
            stopService(Intent(this, FloatingAlyaService::class.java))
        }
    }

    private fun addChatBubble(message: String, isUser: Boolean, imagePath: String? = null) {
        val row = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 10; bottomMargin = 6 }
            orientation = LinearLayout.HORIZONTAL
            gravity = if (isUser) Gravity.END else Gravity.START
        }

        if (!isUser) {
            val avatar = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(68, 68).apply { rightMargin = 14 }
                setImageResource(R.drawable.alya_avatar)
                setBackgroundResource(R.drawable.avatar_ring_bg)
                setPadding(4, 4, 4, 4)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            row.addView(avatar)
        }

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                if (isUser) leftMargin = 80 else rightMargin = 40
            }
            setBackgroundResource(if (isUser) R.drawable.bubble_user_bg else R.drawable.bubble_alya_bg)
            setPadding(24, 16, 24, 16)
        }

        if (!imagePath.isNullOrBlank() && File(imagePath).exists()) {
            val bmp = BitmapFactory.decodeFile(imagePath)
            if (bmp != null) {
                val imgView = ImageView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(520, 520).apply { bottomMargin = 12 }
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setImageBitmap(bmp)
                }
                col.addView(imgView)
            }
        }

        val bubble = TextView(this).apply {
            text = message
            setTextColor(Color.parseColor("#F8FAFC"))
            textSize = 14f
            setLineSpacing(6f, 1f)
            setTextIsSelectable(true)
        }
        col.addView(bubble)
        row.addView(col)
        chatContainer.addView(row)
        scrollChat.post { scrollChat.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun launchCameraVision() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) cameraLauncher.launch(null)
        else requestRuntimePermissions()
    }

    private fun switchTab(idx: Int) {
        tabHome.visibility = if (idx == 0) View.VISIBLE else View.GONE
        tabChat.visibility = if (idx == 1) View.VISIBLE else View.GONE
        tabTools.visibility = if (idx == 2) View.VISIBLE else View.GONE
        tabMore.visibility = if (idx == 3) View.VISIBLE else View.GONE
        tabFiles.visibility = if (idx == 4) View.VISIBLE else View.GONE
        composerBar.visibility = if (idx == 0 || idx == 1) View.VISIBLE else View.GONE

        val active = Color.parseColor("#4FE3FF")
        val inactive = Color.parseColor("#94A3B8")
        navHomeText.setTextColor(if (idx == 0) active else inactive)
        navChatText.setTextColor(if (idx == 1) active else inactive)
        navToolsText.setTextColor(if (idx == 2) active else inactive)
        navMoreText.setTextColor(if (idx == 3) active else inactive)
        navFilesText.setTextColor(if (idx == 4) active else inactive)

        if (idx == 4) refreshFilesList()
        if (idx == 3) tvAiBrainInfo.text = "Model: Gemini 3.5 Flash-Lite\nMemory: ${gemini.getHistoryCount()} turns (Unlimited)\nMood: ${gemini.currentMood} (${gemini.personalityMode})\nAccessibility: ${if (JarvisAccessibilityService.instance != null) "ON" else "OFF"}"
    }

    private fun refreshFilesList() {
        if (!currentFileDir.exists()) currentFileDir.mkdirs()
        val q = etFileSearch.text.toString().trim().lowercase()
        val files = currentFileDir.listFiles()?.filter { q.isBlank() || it.name.lowercase().contains(q) }?.take(40)
        if (files.isNullOrEmpty()) { tvFilesList.text = "No files found in ${currentFileDir.name}."; return }
        val sb = StringBuilder()
        for (f in files) sb.append(if (f.isDirectory) "📂 " else "📄 ").append(f.name).append(" (").append(f.length() / 1024).append(" KB)\n")
        tvFilesList.text = sb.toString()
    }

    override fun onResume() { super.onResume(); refreshHudStatus() }

    private fun refreshHudStatus() {
        val bat = executor.getDeviceStatus().optInt("battery_percent", 0)
        val acc = if (JarvisAccessibilityService.instance != null) "ACCESS: ON" else "ACCESS: OFF"
        tvHudStatus.text = "BAT: $bat% • $acc • MOOD: ${gemini.currentMood}"
    }

    private fun startSingleListen() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { requestRuntimePermissions(); return }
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
        val opts = arrayOf("Scroll Down", "Scroll Up", "Toggle Torch", "Read Screen", "Flipkart Search", "Device Status")
        AlertDialog.Builder(this).setTitle("Phone Controls").setItems(opts) { _, which ->
            when (which) {
                0 -> executor.screenAction("scroll_down")
                1 -> executor.screenAction("scroll_up")
                2 -> { val next = !executor.torchOn; executor.toggleFlashlight(next) }
                3 -> sendMessage("Read my current screen")
                4 -> showQuickInputDialog("Flipkart Search", "Product name...") { item -> executor.shopSearch("flipkart", item) }
                5 -> sendMessage("Check my full phone status and battery")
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
            .setNeutralButton("Clear All") { _, _ -> gemini.clearHistory(); executor.clearMemories() }.show()
    }

    private fun showCodeStudioDialog() {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 24, 40, 12) }
        val langs = arrayOf("Python", "Kotlin", "JavaScript", "HTML/CSS", "Bash")
        val langSpinner = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, langs) }
        val taskInput = EditText(this).apply { hint = "What code or Termux command?" }
        layout.addView(langSpinner); layout.addView(taskInput)
        AlertDialog.Builder(this).setTitle("Code Helper & Termux").setView(layout)
            .setPositiveButton("Generate Code") { _, _ -> sendMessage("Write complete working ${langSpinner.selectedItem} code for: ${taskInput.text.toString().trim().ifEmpty { "example app" }}") }
            .setNeutralButton("Run in Termux") { _, _ -> executor.runTermuxCommand(taskInput.text.toString().trim().ifEmpty { "cd ~/jarvis_android_app && git status" }) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun sendMessage(text: String, imageBase64: String? = null) {
        addChatBubble(text, isUser = true)
        switchTab(1)
        val apiKey = getSharedPreferences("jarvis_prefs", MODE_PRIVATE).getString("api_key", "") ?: ""
        val lang = spinnerLang.selectedItem.toString()
        val persona = spinnerVoice.selectedItem.toString()
        val prevImg = executor.lastGeneratedImagePath
        tvHudStatus.text = "THINKING..."
        CoroutineScope(Dispatchers.Main).launch {
            val reply = gemini.ask(apiKey, text, lang, persona, imageBase64)
            lastReply = reply
            extractCodeBlock(reply)?.let { lastCodeBlock = it }
            val newImg = if (executor.lastGeneratedImagePath != prevImg) executor.lastGeneratedImagePath else null
            val displayReply = reply.replace("```", "")
            addChatBubble(displayReply, isUser = false, imagePath = newImg)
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

    private fun speak(text: String, lang: String, persona: String) {
        val spokenOnly = text.replace(Regex("```[\\s\\S]*?```"), " I have written the code on screen. ").replace("*", "").replace("#", "").replace("`", "")
        tts.language = Locale.forLanguageTag(lang)
        val basePitch = if (persona.contains("Female")) customPitch else (customPitch - 0.30f).coerceAtLeast(0.6f)
        if (swVoiceMod.isChecked) {
            when (gemini.currentMood) {
                "ANGRY", "HURT" -> { tts.setPitch(basePitch - 0.10f); tts.setSpeechRate(1.06f) }
                "HAPPY", "EXCITED", "PLAYFUL" -> { tts.setPitch(basePitch + 0.08f); tts.setSpeechRate(1.04f) }
                "CUTE", "CARING" -> { tts.setPitch(basePitch + 0.05f); tts.setSpeechRate(0.95f) }
                else -> { tts.setPitch(basePitch); tts.setSpeechRate(0.96f) }
            }
        } else {
            tts.setPitch(basePitch); tts.setSpeechRate(0.98f)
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
