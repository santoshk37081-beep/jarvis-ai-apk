package com.santosh.jarvis

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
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
import java.util.ArrayDeque
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var rootBgFrame: FrameLayout
    private lateinit var ivCustomBg: ImageView
    private lateinit var bgScrim: View
    private lateinit var tvHologramOrb: TextView
    private lateinit var rootContainer: LinearLayout
    private lateinit var chatContainer: LinearLayout
    private lateinit var tvHomePreview: TextView
    private lateinit var tvHudStatus: TextView
    private lateinit var tvAiBrainInfo: TextView
    private lateinit var tvFilesList: TextView
    private lateinit var scrollChat: ScrollView
    private lateinit var tabHome: ScrollView
    private lateinit var tabChat: LinearLayout
    private lateinit var tabFiles: LinearLayout
    private lateinit var tabMore: ScrollView
    private lateinit var composerBar: LinearLayout
    private lateinit var etPrompt: EditText
    private lateinit var etFileSearch: EditText
    private lateinit var spinnerLang: Spinner
    private lateinit var spinnerVoice: Spinner
    private lateinit var spinnerTheme: Spinner
    private lateinit var navHome: TextView
    private lateinit var navChat: TextView
    private lateinit var navFiles: TextView
    private lateinit var navMore: TextView
    private lateinit var swFloatingAlya: Switch
    private lateinit var swAutoNextCmd: Switch
    private lateinit var swVoiceMod: Switch

    private lateinit var tts: TextToSpeech
    private lateinit var executor: PhoneActionExecutor
    private lateinit var gemini: GeminiClient
    private var lastCodeBlock: String = ""
    private var lastReply: String = ""
    private var customPitch: Float = 1.15f
    private var speechRecognizer: SpeechRecognizer? = null
    private var currentFileDir: File = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    private val commandQueue = ArrayDeque<Pair<String, String?>>()
    private var isProcessingQueue = false

    private val languages = listOf("hi-IN", "en-IN", "en-US", "de-DE", "ja-JP", "es-ES", "fr-FR", "ar-SA", "ko-KR", "ru-RU", "pt-BR", "it-IT")
    private val personas = listOf("Female Voice", "Male Voice")
    private val themes = listOf("Hologram Navy (#070A22)", "Sakura Night (#18071E)", "Electric Cobalt (#040D2B)", "Emerald Matrix (#031712)", "Crimson Shadow (#1C050C)", "AMOLED Black (#000000)")

    private val cameraLauncher = registerForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp: Bitmap? ->
        if (bmp != null) {
            val baos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 80, baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            sendMessage("Look through camera. Read any bill/medicine/text in simple Hindi and warn if anything looks suspicious!", b64)
        }
    }

    private val galleryBgLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                contentResolver.openInputStream(uri)?.use { inp ->
                    val outFile = File(filesDir, "custom_bg.jpg")
                    java.io.FileOutputStream(outFile).use { out -> inp.copyTo(out) }
                }
                applySavedCustomBg()
                Toast.makeText(this, "Custom photo wallpaper applied!", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                Toast.makeText(this, "Could not load photo", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        rootBgFrame = findViewById(R.id.rootBgFrame)
        ivCustomBg = findViewById(R.id.ivCustomBg)
        bgScrim = findViewById(R.id.bgScrim)
        tvHologramOrb = findViewById(R.id.tvHologramOrb)
        rootContainer = findViewById(R.id.rootContainer)

        ObjectAnimator.ofFloat(tvHologramOrb, "scaleX", 0.96f, 1.05f).apply {
            duration = 1500; repeatMode = ValueAnimator.REVERSE; repeatCount = ValueAnimator.INFINITE; start()
        }
        ObjectAnimator.ofFloat(tvHologramOrb, "scaleY", 0.96f, 1.05f).apply {
            duration = 1500; repeatMode = ValueAnimator.REVERSE; repeatCount = ValueAnimator.INFINITE; start()
        }
        applySavedCustomBg()
        chatContainer = findViewById(R.id.chatContainer)
        tvHomePreview = findViewById(R.id.tvHomePreview)
        tvHudStatus = findViewById(R.id.tvHudStatus)
        tvAiBrainInfo = findViewById(R.id.tvAiBrainInfo)
        tvFilesList = findViewById(R.id.tvFilesList)
        scrollChat = findViewById(R.id.scrollChat)
        tabHome = findViewById(R.id.tabHome)
        tabChat = findViewById(R.id.tabChat)
        tabFiles = findViewById(R.id.tabFiles)
        tabMore = findViewById(R.id.tabMore)
        composerBar = findViewById(R.id.composerBar)
        etPrompt = findViewById(R.id.etPrompt)
        etFileSearch = findViewById(R.id.etFileSearch)
        spinnerLang = findViewById(R.id.spinnerLang)
        spinnerVoice = findViewById(R.id.spinnerVoice)
        spinnerTheme = findViewById(R.id.spinnerTheme)
        navHome = findViewById(R.id.navHome)
        navChat = findViewById(R.id.navChat)
        navFiles = findViewById(R.id.navFiles)
        navMore = findViewById(R.id.navMore)
        swFloatingAlya = findViewById(R.id.swFloatingAlya)
        swAutoNextCmd = findViewById(R.id.swAutoNextCmd)
        swVoiceMod = findViewById(R.id.swVoiceMod)

        spinnerLang.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, languages)
        spinnerVoice.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, personas)
        spinnerTheme.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, themes)

        val savedTheme = getSharedPreferences("jarvis_prefs", MODE_PRIVATE).getInt("theme_idx", 0)
        if (savedTheme in themes.indices) spinnerTheme.setSelection(savedTheme)
        spinnerTheme.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                getSharedPreferences("jarvis_prefs", MODE_PRIVATE).edit().putInt("theme_idx", pos).apply()
                val bg = when (pos) {
                    1 -> Color.parseColor("#18071E")
                    2 -> Color.parseColor("#040D2B")
                    3 -> Color.parseColor("#031712")
                    4 -> Color.parseColor("#1C050C")
                    5 -> Color.parseColor("#000000")
                    else -> Color.parseColor("#070A22")
                }
                rootBgFrame.setBackgroundColor(bg)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        tts = TextToSpeech(this, this)
        executor = PhoneActionExecutor(this)
        gemini = GeminiClient(this, executor)

        val savedName = getSharedPreferences("jarvis_prefs", MODE_PRIVATE).getString("user_name", "")?.trim() ?: ""
        val greetName = if (savedName.isNotEmpty()) savedName else "Friend"
        tvHomePreview.text = "Alya: Ready for your command, $greetName!"
        addChatBubble("Hello $greetName! ALYA AI v16 Final is ready.", isUser = false)
        if (savedName.isEmpty() || (getSharedPreferences("jarvis_prefs", MODE_PRIVATE).getString("api_key", "") ?: "").isBlank()) {
            showApiKeyDialog()
        }
        requestRuntimePermissions()
        refreshHudStatus()
        switchTab(0)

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

        swFloatingAlya.setOnCheckedChangeListener { _, isChecked -> toggleFloatingAlya(isChecked) }
        findViewById<View>(R.id.btnHomeFloating).setOnClickListener { swFloatingAlya.isChecked = !swFloatingAlya.isChecked }

        // Bottom Nav + Top Buttons
        navHome.setOnClickListener { switchTab(0) }
        navChat.setOnClickListener { switchTab(1) }
        navFiles.setOnClickListener { switchTab(2) }
        navMore.setOnClickListener { switchTab(3) }
        findViewById<View>(R.id.btnTopSettings).setOnClickListener { switchTab(3) }
        findViewById<View>(R.id.btnTopMenu).setOnClickListener { switchTab(2) }
        findViewById<View>(R.id.cardHomeReply).setOnClickListener { switchTab(1) }

        // Classic Home Buttons
        findViewById<View>(R.id.btnHomeVoice).setOnClickListener { startSingleListen() }
        findViewById<View>(R.id.btnMic).setOnClickListener { startSingleListen() }
        findViewById<View>(R.id.btnHomeCamera).setOnClickListener { launchCameraVision() }
        findViewById<View>(R.id.btnTopStopVoice).setOnClickListener { tts.stop(); speechRecognizer?.cancel(); refreshHudStatus() }

        findViewById<View>(R.id.cardCodeTermux).setOnClickListener { showCodeStudioDialog() }
        findViewById<View>(R.id.cardMultiAi).setOnClickListener { showMultiAiOrImageDialog() }
        findViewById<View>(R.id.cardWeather).setOnClickListener { sendMessage("Tell me the current live weather in my city") }
        findViewById<View>(R.id.cardInstaPost).setOnClickListener { showInstaAndScreenDialog() }

        // Horizontal Strip
        findViewById<View>(R.id.quickTorch).setOnClickListener { val next = !executor.torchOn; executor.toggleFlashlight(next); Toast.makeText(this, "Torch ${if (next) "ON" else "OFF"}", Toast.LENGTH_SHORT).show() }
        findViewById<View>(R.id.quickCopyCode).setOnClickListener { copyOrRunCode(longPress = false) }
        findViewById<View>(R.id.quickCopyCode).setOnLongClickListener { copyOrRunCode(longPress = true); true }
        findViewById<View>(R.id.quickHisab).setOnClickListener { showQuickInputDialog("Voice Hisab", "e.g. Today 150 rupees petrol") { e -> sendMessage("Save this expense to memory and tell total: $e") } }
        findViewById<View>(R.id.quickYouTube).setOnClickListener { showQuickInputDialog("Play Song on YouTube", "Song name...") { q -> sendMessage("Play $q song on YouTube") } }
        findViewById<View>(R.id.quickStatus).setOnClickListener { sendMessage("Check my full phone status and battery") }

        // Chat Actions
        findViewById<View>(R.id.btnChatReplay).setOnClickListener { if (lastReply.isNotBlank()) speak(lastReply, spinnerLang.selectedItem.toString(), spinnerVoice.selectedItem.toString()) }
        findViewById<View>(R.id.btnChatCopyCode).setOnClickListener { copyOrRunCode(longPress = false) }
        findViewById<View>(R.id.btnChatCopyCode).setOnLongClickListener { copyOrRunCode(longPress = true); true }

        // Files
        val catAll = findViewById<TextView>(R.id.fileCatAll)
        val catImg = findViewById<TextView>(R.id.fileCatImg)
        val catDoc = findViewById<TextView>(R.id.fileCatDoc)
        val catAudio = findViewById<TextView>(R.id.fileCatAudio)
        fun selectFileCat(active: TextView, dir: File) {
            listOf(catAll, catImg, catDoc, catAudio).forEach {
                it.setBackgroundResource(if (it == active) R.drawable.pill_active_bg else R.drawable.pill_outline_bg)
                it.setTextColor(Color.parseColor(if (it == active) "#4FE3FF" else "#E2E8F0"))
            }
            currentFileDir = dir; refreshFilesList()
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

        // Settings
        findViewById<View>(R.id.btnPickCustomPhoto).setOnClickListener { galleryBgLauncher.launch("image/*") }
        findViewById<View>(R.id.btnResetCustomPhoto).setOnClickListener {
            File(filesDir, "custom_bg.jpg").delete()
            applySavedCustomBg()
            Toast.makeText(this, "Reset to theme background", Toast.LENGTH_SHORT).show()
        }
        findViewById<View>(R.id.btnSettingsApiKey).setOnClickListener { showApiKeyDialog() }
        findViewById<View>(R.id.btnAccessibility).setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        findViewById<View>(R.id.btnEnableKeyboard).setOnClickListener { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        findViewById<View>(R.id.btnSettingsMemory).setOnClickListener { showMemoryDialog() }
        findViewById<View>(R.id.btnAboutAlya).setOnClickListener {
            AlertDialog.Builder(this).setTitle("About ALYA AI v16.0 Final")
                .setMessage("Classic UI + Instagram Auto-Post/Story, Command Queue, Auto-Next Listen, Visible Typing, YouTube Auto-Play, Image Download, Scroll Up/Down, Floating Alya.")
                .setPositiveButton("OK", null).show()
        }

        findViewById<View>(R.id.btnSend).setOnClickListener {
            val text = etPrompt.text.toString().trim()
            if (text.isNotEmpty()) { etPrompt.setText(""); sendMessage(text) }
        }

        handleExtraIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleExtraIntent(intent)
    }

    private fun handleExtraIntent(i: Intent?) {
        i?.getStringExtra("READ_SCREEN_TEXT")?.let { scr ->
            if (scr.isNotBlank()) sendMessage("Read this screen text clearly in simple Hindi and warn if any scam/fraud link is present: $scr")
        }
        if (i?.getBooleanExtra("START_VOICE", false) == true) startSingleListen()
    }

    private fun copyOrRunCode(longPress: Boolean) {
        if (lastCodeBlock.isBlank()) { Toast.makeText(this, "No code generated yet", Toast.LENGTH_SHORT).show(); return }
        if (longPress && (lastCodeBlock.contains("<html", true) || lastCodeBlock.contains("<body", true))) {
            val wv = WebView(this).apply { settings.javaScriptEnabled = true; loadDataWithBaseURL(null, lastCodeBlock, "text/html", "utf-8", null) }
            AlertDialog.Builder(this).setTitle("Alya Live Mini-App").setView(wv).setPositiveButton("Close", null).show()
        } else {
            (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Alya Code", lastCodeBlock))
            Toast.makeText(this, "Code copied! (Long-press for HTML app)", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showInstaAndScreenDialog() {
        val opts = arrayOf("Post on Instagram (English Caption)", "Instagram Story (English)", "Scroll Down", "Scroll Up", "Read Current Screen in Hindi")
        AlertDialog.Builder(this).setTitle("Instagram & Screen Control").setItems(opts) { _, which ->
            when (which) {
                0 -> showQuickInputDialog("Instagram Post", "Topic in Hindi/English...") { t -> sendMessage("Write an attractive English caption with hashtags and post it on Instagram: $t") }
                1 -> showQuickInputDialog("Instagram Story", "Story topic...") { t -> sendMessage("Write a short English caption and open Instagram Story: $t") }
                2 -> executor.screenAction("scroll_down")
                3 -> executor.screenAction("scroll_up")
                4 -> sendMessage("Read my current screen in simple Hindi")
            }
        }.show()
    }

    private fun showMultiAiOrImageDialog() {
        val opts = arrayOf("Generate & Download AI Image", "Ask Gemini App (Type & Send)", "Ask ChatGPT App (Type & Send)")
        AlertDialog.Builder(this).setTitle("Image & Multi-AI").setItems(opts) { _, which ->
            when (which) {
                0 -> showQuickInputDialog("Generate Image", "Describe image...") { p -> sendMessage("Generate and download an image of: $p") }
                1 -> showQuickInputDialog("Ask Gemini", "Prompt to type visibly...") { p -> executor.openOtherAi("Gemini", p) }
                2 -> showQuickInputDialog("Ask ChatGPT", "Prompt to type visibly...") { p -> executor.openOtherAi("ChatGPT", p) }
            }
        }.show()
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
        } else stopService(Intent(this, FloatingAlyaService::class.java))
    }

    private fun addChatBubble(message: String, isUser: Boolean, imagePath: String? = null) {
        val row = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 10; bottomMargin = 6 }
            orientation = LinearLayout.HORIZONTAL; gravity = if (isUser) Gravity.END else Gravity.START
        }
        if (!isUser) {
            val avatar = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(68, 68).apply { rightMargin = 14 }
                setImageResource(R.drawable.classic_orb_inner); setBackgroundResource(R.drawable.avatar_ring_bg); setPadding(4, 4, 4, 4); scaleType = ImageView.ScaleType.CENTER_CROP
            }
            row.addView(avatar)
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { if (isUser) leftMargin = 80 else rightMargin = 40 }
            setBackgroundResource(if (isUser) R.drawable.bubble_user_bg else R.drawable.bubble_alya_bg); setPadding(24, 16, 24, 16)
        }
        if (!imagePath.isNullOrBlank() && File(imagePath).exists()) {
            BitmapFactory.decodeFile(imagePath)?.let { bmp ->
                col.addView(ImageView(this).apply { layoutParams = LinearLayout.LayoutParams(520, 520).apply { bottomMargin = 12 }; scaleType = ImageView.ScaleType.CENTER_CROP; setImageBitmap(bmp) })
            }
        }
        col.addView(TextView(this).apply { text = message.replace("**", ""); setTextColor(Color.parseColor("#F8FAFC")); textSize = 14f; setLineSpacing(6f, 1f); setTextIsSelectable(true) })
        row.addView(col); chatContainer.addView(row); scrollChat.post { scrollChat.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun launchCameraVision() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) cameraLauncher.launch(null)
        else requestRuntimePermissions()
    }

    private fun switchTab(idx: Int) {
        tabHome.visibility = if (idx == 0) View.VISIBLE else View.GONE
        tabChat.visibility = if (idx == 1) View.VISIBLE else View.GONE
        tabFiles.visibility = if (idx == 2) View.VISIBLE else View.GONE
        tabMore.visibility = if (idx == 3) View.VISIBLE else View.GONE
        composerBar.visibility = if (idx == 0 || idx == 1) View.VISIBLE else View.GONE

        val active = Color.parseColor("#4FE3FF"); val inactive = Color.parseColor("#94A3B8")
        navHome.setTextColor(if (idx == 0) active else inactive)
        navChat.setTextColor(if (idx == 1) active else inactive)
        navFiles.setTextColor(if (idx == 2) active else inactive)
        navMore.setTextColor(if (idx == 3) active else inactive)
        if (idx == 2) refreshFilesList()
        if (idx == 3) tvAiBrainInfo.text = "Model: Gemini 3.5 Flash-Lite\nMemory: ${gemini.getHistoryCount()} turns (Unlimited)\nMood: ${gemini.currentMood}\nQueue: ${commandQueue.size} pending"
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

    private fun applySavedCustomBg() {
        val f = File(filesDir, "custom_bg.jpg")
        if (f.exists()) {
            val bmp = BitmapFactory.decodeFile(f.absolutePath)
            if (bmp != null) {
                ivCustomBg.setImageBitmap(bmp)
                ivCustomBg.visibility = View.VISIBLE
                bgScrim.visibility = View.VISIBLE
                return
            }
        }
        ivCustomBg.visibility = View.GONE
        bgScrim.visibility = View.GONE
    }

    private fun refreshHudStatus() {
        val bat = executor.getDeviceStatus().optInt("battery_percent", 0)
        val acc = if (JarvisAccessibilityService.instance != null) "ACCESS: ON" else "ACCESS: OFF"
        tvHudStatus.text = "BAT: $bat% • $acc • MOOD: ${gemini.currentMood}"
        val orbRes = when (gemini.currentMood) {
            "ANGRY", "HURT" -> R.drawable.orb_angry
            "CARING", "CUTE", "PLAYFUL" -> R.drawable.orb_caring
            else -> R.drawable.classic_orb_inner
        }
        tvHologramOrb.setBackgroundResource(orbRes)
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

    private fun showApiKeyDialog() {
        val prefs = getSharedPreferences("jarvis_prefs", MODE_PRIVATE)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(44, 24, 44, 12)
        }
        val guide = TextView(this).apply {
            text = "Welcome to ALYA AI!\n1. Enter your name so Alya knows who you are.\n2. Tap 'Get Free API Key' below to open Google AI Studio, create a key, and paste it here.\n3. Turn on Accessibility & Mic for full control."
            textSize = 13f
            setPadding(0, 0, 0, 16)
        }
        val nameInput = EditText(this).apply {
            hint = "Your Name (e.g. Santosh, Rahul...)"
            setText(prefs.getString("user_name", ""))
        }
        val keyInput = EditText(this).apply {
            hint = "Paste Gemini API Key (AIza...)"
            setText(prefs.getString("api_key", ""))
        }
        val btnGetKey = Button(this).apply {
            text = "Get Free Gemini API Key (Open Website)"
            setOnClickListener {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/api-keys")))
            }
        }
        val btnAccQuick = Button(this).apply {
            text = "Open Accessibility Settings"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
        layout.addView(guide)
        layout.addView(nameInput)
        layout.addView(keyInput)
        layout.addView(btnGetKey)
        layout.addView(btnAccQuick)

        AlertDialog.Builder(this)
            .setTitle("ALYA AI Setup & Key Guide")
            .setView(layout)
            .setPositiveButton("Save & Start") { _, _ ->
                val uname = nameInput.text.toString().trim().ifEmpty { "Friend" }
                val akey = keyInput.text.toString().trim()
                prefs.edit().putString("user_name", uname).putString("api_key", akey).apply()
                tvHomePreview.text = "Alya: Ready for your command, $uname!"
                Toast.makeText(this, "Welcome, $uname! Saved.", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Later", null)
            .show()
    }

    private fun showMemoryDialog() {
        val msg = "Saved Facts:\n${executor.getMemorySummary()}\n\nRecent Chat (${gemini.getHistoryCount()} total):\n${gemini.getFormattedHistory()}"
        AlertDialog.Builder(this).setTitle("Unlimited Memory").setMessage(msg)
            .setPositiveButton("OK", null).setNeutralButton("Clear All") { _, _ -> gemini.clearHistory(); executor.clearMemories() }.show()
    }

    private fun showCodeStudioDialog() {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 24, 40, 12) }
        val langs = arrayOf("Python", "Kotlin", "JavaScript", "HTML/CSS", "Bash")
        val langSpinner = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, langs) }
        val taskInput = EditText(this).apply { hint = "What code or Termux command?" }
        layout.addView(langSpinner); layout.addView(taskInput)
        AlertDialog.Builder(this).setTitle("Code & Termux").setView(layout)
            .setPositiveButton("Generate Code") { _, _ -> sendMessage("Write complete working ${langSpinner.selectedItem} code for: ${taskInput.text.toString().trim().ifEmpty { "example app" }}") }
            .setNeutralButton("Run in Termux") { _, _ -> executor.runTermuxCommand(taskInput.text.toString().trim().ifEmpty { "cd ~/jarvis_android_app && git status" }) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun sendMessage(text: String, imageBase64: String? = null) {
        addChatBubble(text, isUser = true)
        commandQueue.addLast(Pair(text, imageBase64))
        if (!isProcessingQueue) processNextInQueue()
        else Toast.makeText(this, "Added to Command Queue (${commandQueue.size})", Toast.LENGTH_SHORT).show()
    }

    private fun processNextInQueue() {
        val next = commandQueue.pollFirst() ?: run { isProcessingQueue = false; return }
        isProcessingQueue = true
        val (text, imageBase64) = next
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
            if (commandQueue.isNotEmpty()) processNextInQueue()
            else isProcessingQueue = false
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
        } else { tts.setPitch(basePitch); tts.setSpeechRate(0.98f) }
        tts.speak(spokenOnly.take(600), TextToSpeech.QUEUE_FLUSH, null, "alya_utt")
    }

    override fun onInit(status: Int) {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { runOnUiThread { tvHudStatus.text = "SPEAKING... • MOOD: ${gemini.currentMood}" } }
            override fun onDone(utteranceId: String?) {
                runOnUiThread {
                    refreshHudStatus()
                    if (swAutoNextCmd.isChecked && commandQueue.isEmpty() && !isProcessingQueue) {
                        startSingleListen()
                    }
                }
            }
            override fun onError(utteranceId: String?) { runOnUiThread { refreshHudStatus() } }
        })
    }

    override fun onDestroy() { speechRecognizer?.destroy(); tts.shutdown(); super.onDestroy() }
}
