package com.santosh.alya.personal.viewmodel

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.santosh.alya.personal.*
import com.santosh.alya.personal.avatar.AvatarConfig
import com.santosh.alya.personal.avatar.AvatarManager
import com.santosh.alya.personal.ui.theme.AnimationQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

enum class VoiceState { IDLE, LISTENING, THINKING, SPEAKING }

data class VoiceOption(
    val name: String,
    val label: String,
    val localeTag: String
)

data class UiMessage(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val mood: String = "HAPPY"
)

data class SystemMonitorState(
    val aiCoreReady: Boolean = false,
    val voiceReady: Boolean = false,
    val visionReady: Boolean = false,
    val networkOnline: Boolean = false,
    val memoryCount: Int = 0,
    val memoryDbBytes: Long = 0L,
    val ramUsedMb: Long = 0L,
    val ramTotalMb: Long = 0L,
    val accessibilityOn: Boolean = false,
    val overlayOn: Boolean = false,
    val errorLogs: List<String> = emptyList()
)

class AlyaMainViewModel(application: Application) : AndroidViewModel(application), TextToSpeech.OnInitListener {

    private val ctx: Context get() = getApplication<Application>().applicationContext
    private val prefs = ctx.getSharedPreferences("alya_personal_prefs", Context.MODE_PRIVATE)
    val db = AlyaDatabase(ctx)
    val executor = PhoneActionExecutor(ctx)
    private val gemini = GeminiClient(db, executor)

    private val _avatar = MutableStateFlow(AvatarManager.load(ctx))
    val avatar: StateFlow<AvatarConfig> = _avatar.asStateFlow()

    private val _messages = MutableStateFlow<List<UiMessage>>(emptyList())
    val messages: StateFlow<List<UiMessage>> = _messages.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _voiceState = MutableStateFlow(VoiceState.IDLE)
    val voiceState: StateFlow<VoiceState> = _voiceState.asStateFlow()

    private val _lastSpoken = MutableStateFlow("Hello! I'm ALYA. How can I help you today?")
    val lastSpoken: StateFlow<String> = _lastSpoken.asStateFlow()

    private val _apiKey = MutableStateFlow(prefs.getString("gemini_api_key", "") ?: "")
    val apiKey: StateFlow<String> = _apiKey.asStateFlow()

    private val _emotionEnabled = MutableStateFlow(prefs.getBoolean("emotion_enabled", true))
    val emotionEnabled: StateFlow<Boolean> = _emotionEnabled.asStateFlow()

    private val _batteryAlerts = MutableStateFlow(prefs.getBoolean("battery_alerts", true))
    val batteryAlerts: StateFlow<Boolean> = _batteryAlerts.asStateFlow()

    private val _voicePitch = MutableStateFlow(prefs.getFloat("voice_pitch", 1.00f))
    val voicePitch: StateFlow<Float> = _voicePitch.asStateFlow()

    private val _voiceSpeed = MutableStateFlow(prefs.getFloat("voice_speed", 1.00f))
    val voiceSpeed: StateFlow<Float> = _voiceSpeed.asStateFlow()

    private val _voiceLang = MutableStateFlow(prefs.getString("voice_lang", "hi-IN") ?: "hi-IN")
    val voiceLang: StateFlow<String> = _voiceLang.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _continuousMicMode = MutableStateFlow(false)
    val continuousMicMode: StateFlow<Boolean> = _continuousMicMode.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<VoiceOption>> = _availableVoices.asStateFlow()

    private val _selectedVoiceName = MutableStateFlow(prefs.getString("selected_voice_name", "") ?: "")
    val selectedVoiceName: StateFlow<String> = _selectedVoiceName.asStateFlow()

    private val _musicGuardEnabled = MutableStateFlow(prefs.getBoolean("music_guard", true))
    val musicGuardEnabled: StateFlow<Boolean> = _musicGuardEnabled.asStateFlow()

    private val _ownerLockEnabled = MutableStateFlow(prefs.getBoolean("owner_lock", false))
    val ownerLockEnabled: StateFlow<Boolean> = _ownerLockEnabled.asStateFlow()

    private val _wakeWords = MutableStateFlow(prefs.getString("wake_words", "alya,आलिया") ?: "alya,आलिया")
    val wakeWords: StateFlow<String> = _wakeWords.asStateFlow()

    private val _voiceProfileStatus = MutableStateFlow(prefs.getString("voice_profile_status", "Not Enrolled") ?: "Not Enrolled")
    val voiceProfileStatus: StateFlow<String> = _voiceProfileStatus.asStateFlow()

    private val _personality = MutableStateFlow(prefs.getString("ai_personality", "Caring & Smart") ?: "Caring & Smart")
    val personality: StateFlow<String> = _personality.asStateFlow()

    private val _animQuality = MutableStateFlow(
        try {
            AnimationQuality.valueOf(prefs.getString("anim_quality", "MEDIUM") ?: "MEDIUM")
        } catch (_: Exception) {
            AnimationQuality.MEDIUM
        }
    )
    val animQuality: StateFlow<AnimationQuality> = _animQuality.asStateFlow()

    private val _lowPerfMode = MutableStateFlow(prefs.getBoolean("low_perf_mode", false))
    val lowPerfMode: StateFlow<Boolean> = _lowPerfMode.asStateFlow()

    private val _pendingSend = MutableStateFlow<PendingSendAction?>(null)
    val pendingSend: StateFlow<PendingSendAction?> = _pendingSend.asStateFlow()

    private val _visionUri = MutableStateFlow<Uri?>(null)
    val visionUri: StateFlow<Uri?> = _visionUri.asStateFlow()

    private val _visionResult = MutableStateFlow("")
    val visionResult: StateFlow<String> = _visionResult.asStateFlow()

    private val _visionBusy = MutableStateFlow(false)
    val visionBusy: StateFlow<Boolean> = _visionBusy.asStateFlow()

    private val _systemStatus = MutableStateFlow(SystemMonitorState())
    val systemStatus: StateFlow<SystemMonitorState> = _systemStatus.asStateFlow()

    private val _allMemories = MutableStateFlow<List<ChatTurn>>(emptyList())
    val allMemories: StateFlow<List<ChatTurn>> = _allMemories.asStateFlow()

    private val _errorLogs = MutableStateFlow<List<String>>(emptyList())
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var activeJob: Job? = null

    init {
        tts = TextToSpeech(ctx, this)
        loadHistory()
        refreshSystemStatus()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            tts?.language = Locale.forLanguageTag(_voiceLang.value)
            refreshVoices()
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _voiceState.value = VoiceState.SPEAKING
                }
                override fun onDone(utteranceId: String?) {
                    _voiceState.value = VoiceState.IDLE
                    if (_continuousMicMode.value && !_isMuted.value) {
                        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                            if (_continuousMicMode.value) startVoiceListeningInternal()
                        }, 450L)
                    }
                }
                override fun onError(utteranceId: String?) {
                    _voiceState.value = VoiceState.IDLE
                }
            })
        } else {
            logError("TextToSpeech initialization failed (code $status)")
        }
        refreshSystemStatus()
    }

    fun logError(msg: String) {
        val list = (_errorLogs.value + msg).takeLast(30)
        _errorLogs.value = list
        refreshSystemStatus()
    }

    fun loadHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            val turns = db.getRecentTurns(60)
            _allMemories.value = turns
            val mapped = if (turns.isEmpty()) {
                listOf(
                    UiMessage(
                        id = -1L,
                        isUser = false,
                        text = "Hello! \uD83D\uDC4B\nI'm ALYA. What would you like to do today?"
                    )
                )
            } else {
                turns.map { UiMessage(it.id, it.role == "user", it.text, it.timestamp) }
            }
            _messages.value = mapped
            refreshSystemStatus()
        }
    }

    fun refreshSystemStatus() {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork
        val caps = if (net != null) cm.getNetworkCapabilities(net) else null
        val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val totalMb = mi.totalMem / (1024L * 1024L)
        val usedMb = (mi.totalMem - mi.availMem) / (1024L * 1024L)

        val keyOk = _apiKey.value.isNotBlank()
        _systemStatus.value = SystemMonitorState(
            aiCoreReady = keyOk && online,
            voiceReady = ttsReady && SpeechRecognizer.isRecognitionAvailable(ctx),
            visionReady = keyOk && online,
            networkOnline = online,
            memoryCount = db.getTotalCount(),
            memoryDbBytes = db.getDbSizeBytes(ctx),
            ramUsedMb = usedMb,
            ramTotalMb = totalMb,
            accessibilityOn = JarvisAccessibilityService.instance != null,
            overlayOn = Settings.canDrawOverlays(ctx),
            errorLogs = _errorLogs.value
        )
    }

    fun saveApiKey(key: String, onResult: (Boolean, String) -> Unit) {
        val clean = key.trim()
        prefs.edit().putString("gemini_api_key", clean).apply()
        _apiKey.value = clean
        refreshSystemStatus()
        viewModelScope.launch(Dispatchers.IO) {
            val (ok, msg) = gemini.testApiKey(clean)
            withContext(Dispatchers.Main) {
                if (!ok) logError("API test: $msg")
                onResult(ok, msg)
                refreshSystemStatus()
            }
        }
    }

    fun updateAvatar(uri: Uri?, scale: Float, ox: Float, oy: Float) {
        _avatar.value = AvatarManager.save(ctx, uri, scale, ox, oy)
    }

    fun restoreDefaultAvatar() {
        _avatar.value = AvatarManager.clearToDefault(ctx)
    }

    fun setEmotionEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("emotion_enabled", enabled).apply()
        _emotionEnabled.value = enabled
    }

    fun setBatteryAlerts(enabled: Boolean) {
        prefs.edit().putBoolean("battery_alerts", enabled).apply()
        _batteryAlerts.value = enabled
    }

    fun setVoicePitch(pitch: Float) {
        val p = pitch.coerceIn(0.6f, 1.4f)
        prefs.edit().putFloat("voice_pitch", p).apply()
        _voicePitch.value = p
    }

    fun setVoiceSpeed(speed: Float) {
        val s = speed.coerceIn(0.6f, 1.5f)
        prefs.edit().putFloat("voice_speed", s).apply()
        _voiceSpeed.value = s
    }

    fun setVoiceLang(tag: String) {
        prefs.edit().putString("voice_lang", tag).apply()
        _voiceLang.value = tag
        if (ttsReady) tts?.language = Locale.forLanguageTag(tag)
    }

    fun toggleMute() {
        val next = !_isMuted.value
        _isMuted.value = next
        if (next) stopSpeaking()
    }

    fun setPersonality(p: String) {
        prefs.edit().putString("ai_personality", p).apply()
        _personality.value = p
    }

    fun setAnimationQuality(q: AnimationQuality) {
        prefs.edit().putString("anim_quality", q.name).apply()
        _animQuality.value = q
    }

    fun setLowPerfMode(enabled: Boolean) {
        prefs.edit().putBoolean("low_perf_mode", enabled).apply()
        _lowPerfMode.value = enabled
        if (enabled) setAnimationQuality(AnimationQuality.LOW)
    }

    fun sendChatMessage(text: String, attachmentUri: Uri? = null, speakReply: Boolean = false) {
        val clean = text.trim()
        if (clean.isBlank() && attachmentUri == null) return
        val userMsg = UiMessage(System.currentTimeMillis(), true, clean.ifBlank { "Analyze attached image" })
        _messages.value = _messages.value + userMsg
        _isGenerating.value = true
        if (speakReply) _voiceState.value = VoiceState.THINKING

        activeJob?.cancel()
        activeJob = viewModelScope.launch(Dispatchers.IO) {
            val bmp = attachmentUri?.let { decodeSampledBitmap(it) }
            val reply = gemini.askAlya(
                apiKey = _apiKey.value,
                userMessage = userMsg.text,
                creativity = 0.75f,
                visionBitmap = bmp,
                emotionEnabled = _emotionEnabled.value
            )
            withContext(Dispatchers.Main) {
                _isGenerating.value = false
                val aiMsg = UiMessage(System.currentTimeMillis() + 1, false, reply.text, mood = reply.mood)
                _messages.value = _messages.value + aiMsg
                _lastSpoken.value = reply.text
                if (reply.pendingSend != null) {
                    _pendingSend.value = reply.pendingSend
                }
                if (speakReply && !_isMuted.value) {
                    speakText(reply.text)
                } else {
                    _voiceState.value = VoiceState.IDLE
                }
                loadHistory()
            }
        }
    }

    fun stopGeneration() {
        activeJob?.cancel()
        _isGenerating.value = false
        stopSpeaking()
        _voiceState.value = VoiceState.IDLE
    }

    fun regenerateLast() {
        val lastUser = _messages.value.lastOrNull { it.isUser } ?: return
        sendChatMessage(lastUser.text)
    }

    fun startNewChatSession() {
        _messages.value = listOf(
            UiMessage(-1L, false, "Hello! \uD83D\uDC4B\nI'm ALYA. What would you like to do today?")
        )
    }

    fun clearAllMemory() {
        viewModelScope.launch(Dispatchers.IO) {
            db.clearAll()
            withContext(Dispatchers.Main) {
                startNewChatSession()
                _allMemories.value = emptyList()
                refreshSystemStatus()
            }
        }
    }

    fun updateMemoryItem(id: Long, newText: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.updateTurn(id, newText)
            loadHistory()
        }
    }

    fun deleteMemoryItem(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            db.deleteTurn(id)
            loadHistory()
        }
    }

    fun confirmPendingSend(sendIt: Boolean) {
        val p = _pendingSend.value
        _pendingSend.value = null
        if (sendIt && p != null) {
            viewModelScope.launch(Dispatchers.IO) {
                val res = executor.sendWhatsApp(p.target, p.message)
                withContext(Dispatchers.Main) {
                    _lastSpoken.value = res
                    speakText(res)
                }
            }
        }
    }

    fun refreshVoices() {
        if (!ttsReady) return
        val voices = try {
            tts?.voices
                ?.filter { v ->
                    val lang = v.locale.language.lowercase()
                    lang == "hi" || lang == "en"
                }
                ?.sortedWith(compareBy({ it.locale.language != "hi" }, { it.isNetworkConnectionRequired }, { it.name }))
                ?.mapIndexed { idx, v ->
                    val tag = v.locale.toLanguageTag()
                    val net = if (v.isNetworkConnectionRequired) "HD" else "Local"
                    val short = v.name.substringAfterLast("-").take(12)
                    VoiceOption(v.name, "${idx + 1}. $tag ($net • $short)", tag)
                }
                ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
        _availableVoices.value = voices
        val saved = _selectedVoiceName.value
        if (saved.isNotBlank()) {
            applyVoiceByName(saved)
        }
    }

    fun selectVoice(voiceName: String) {
        prefs.edit().putString("selected_voice_name", voiceName).apply()
        _selectedVoiceName.value = voiceName
        applyVoiceByName(voiceName)
    }

    private fun applyVoiceByName(voiceName: String) {
        if (!ttsReady) return
        val match = tts?.voices?.firstOrNull { it.name == voiceName }
        if (match != null) {
            tts?.voice = match
        }
    }

    fun resetNaturalVoice() {
        setVoicePitch(1.00f)
        setVoiceSpeed(1.00f)
    }

    fun setMusicGuard(enabled: Boolean) {
        prefs.edit().putBoolean("music_guard", enabled).apply()
        _musicGuardEnabled.value = enabled
    }

    fun setOwnerLock(enabled: Boolean) {
        prefs.edit().putBoolean("owner_lock", enabled).apply()
        _ownerLockEnabled.value = enabled
    }

    fun setWakeWords(words: String) {
        val clean = words.trim().ifBlank { "alya,आलिया" }
        prefs.edit().putString("wake_words", clean).apply()
        _wakeWords.value = clean
    }

    fun enrollOwnerVoice() {
        viewModelScope.launch(Dispatchers.IO) {
            _voiceProfileStatus.value = "Listening 2s... Speak naturally!"
            try {
                val sampleRate = 16000
                val minBuf = android.media.AudioRecord.getMinBufferSize(
                    sampleRate,
                    android.media.AudioFormat.CHANNEL_IN_MONO,
                    android.media.AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(3200)
                val recorder = android.media.AudioRecord(
                    android.media.MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    android.media.AudioFormat.CHANNEL_IN_MONO,
                    android.media.AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
                val buf = ShortArray(sampleRate * 2)
                recorder.startRecording()
                var totalRead = 0
                while (totalRead < buf.size) {
                    val r = recorder.read(buf, totalRead, buf.size - totalRead)
                    if (r <= 0) break
                    totalRead += r
                }
                recorder.stop()
                recorder.release()

                var zeroCrossings = 0
                var sumSq = 0.0
                for (i in 1 until totalRead) {
                    if ((buf[i - 1] >= 0 && buf[i] < 0) || (buf[i - 1] < 0 && buf[i] >= 0)) zeroCrossings++
                    sumSq += buf[i].toDouble() * buf[i].toDouble()
                }
                val durSec = totalRead.toDouble() / sampleRate.toDouble()
                val estHz = ((zeroCrossings / 2.0) / durSec.coerceAtLeast(0.5)).toInt()
                val rms = kotlin.math.sqrt(sumSq / totalRead.coerceAtLeast(1)).toInt()
                val status = if (rms < 120) {
                    "Too quiet — speak closer & retry"
                } else {
                    "Enrolled (Profile ~${estHz}Hz • RMS $rms)"
                }
                prefs.edit().putString("voice_profile_status", status).putInt("owner_rms", rms).apply()
                _voiceProfileStatus.value = status
            } catch (e: Exception) {
                _voiceProfileStatus.value = "Mic permission needed"
                logError("Voice enroll error: ${e.message}")
            }
        }
    }

    private fun passesVoiceGuard(spokenRaw: String): Pair<Boolean, String> {
        val audioMgr = ctx.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        val musicPlaying = audioMgr.isMusicActive
        val needWake = _ownerLockEnabled.value || (_musicGuardEnabled.value && musicPlaying)
        if (!needWake) return true to spokenRaw

        val triggers = _wakeWords.value.split(",").map { it.trim().lowercase() }.filter { it.isNotBlank() }
        val lower = spokenRaw.lowercase()
        val matched = triggers.firstOrNull { lower.contains(it) }
        if (matched == null) {
            return false to ""
        }
        val stripped = spokenRaw.replace(Regex("(?i)\\b${Regex.escape(matched)}\\b[,:\\s]*"), "").trim()
        return true to stripped.ifBlank { spokenRaw }
    }

    private fun cleanTextForTts(raw: String): String {
        return raw
            .replace(Regex("[\uD83C-\uDBFF\uDC00-\uDFFF]+"), " ")
            .replace(Regex("[*#`~_\\[\\]|<>]+"), " ")
            .replace(Regex("https?://\\S+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun speakText(text: String) {
        val clean = cleanTextForTts(text)
        if (!ttsReady || _isMuted.value || clean.isBlank()) {
            _voiceState.value = VoiceState.IDLE
            if (_continuousMicMode.value && !_isMuted.value) {
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    if (_continuousMicMode.value) startVoiceListeningInternal()
                }, 400L)
            }
            return
        }
        tts?.setPitch(_voicePitch.value)
        tts?.setSpeechRate(_voiceSpeed.value)
        tts?.speak(clean.take(450), TextToSpeech.QUEUE_FLUSH, null, "ALYA_TTS")
    }

    fun stopSpeaking() {
        tts?.stop()
        if (_voiceState.value == VoiceState.SPEAKING) _voiceState.value = VoiceState.IDLE
    }

    fun startVoiceListening() {
        _continuousMicMode.value = true
        startVoiceListeningInternal()
    }

    private fun startVoiceListeningInternal() {
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            logError("SpeechRecognizer not available on this device.")
            _lastSpoken.value = "Speech recognition unavailable on this device."
            _continuousMicMode.value = false
            return
        }
        stopSpeaking()
        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(ctx).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) { _voiceState.value = VoiceState.LISTENING }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onError(error: Int) {
                        _voiceState.value = VoiceState.IDLE
                        if (_continuousMicMode.value && (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY)) {
                            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                                if (_continuousMicMode.value) startVoiceListeningInternal()
                            }, 500L)
                        } else if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                            logError("Voice error code: $error")
                        }
                    }
                    override fun onResults(results: Bundle?) {
                        val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (!spoken.isNullOrBlank()) {
                            val (allowed, cleanedCmd) = passesVoiceGuard(spoken)
                            if (allowed) {
                                sendChatMessage(cleanedCmd, speakReply = true)
                            } else {
                                _lastSpoken.value = "Ignored background/song: \"$spoken\" (Say '${_wakeWords.value.split(',').firstOrNull() ?: "Alya"}' to command)"
                                if (_continuousMicMode.value) {
                                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                                        if (_continuousMicMode.value) startVoiceListeningInternal()
                                    }, 350L)
                                } else {
                                    _voiceState.value = VoiceState.IDLE
                                }
                            }
                        } else if (_continuousMicMode.value) {
                            startVoiceListeningInternal()
                        } else {
                            _voiceState.value = VoiceState.IDLE
                        }
                    }
                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, _voiceLang.value)
        }
        _voiceState.value = VoiceState.LISTENING
        speechRecognizer?.startListening(intent)
    }

    fun stopVoiceListening() {
        _continuousMicMode.value = false
        speechRecognizer?.stopListening()
        _voiceState.value = VoiceState.IDLE
    }

    fun setVisionImage(uri: Uri?) {
        _visionUri.value = uri
        _visionResult.value = ""
    }

    fun runVisionTask(modePrompt: String) {
        val uri = _visionUri.value
        if (uri == null) {
            _visionResult.value = "Please select or capture an image first."
            return
        }
        if (_apiKey.value.isBlank()) {
            _visionResult.value = "Vision engine unavailable: Gemini API Key is not configured in Settings."
            return
        }
        _visionBusy.value = true
        viewModelScope.launch(Dispatchers.IO) {
            val bmp = decodeSampledBitmap(uri)
            if (bmp == null) {
                withContext(Dispatchers.Main) {
                    _visionBusy.value = false
                    _visionResult.value = "Could not load selected image."
                }
                return@launch
            }
            val reply = gemini.askAlya(_apiKey.value, modePrompt, 0.4f, bmp, false)
            withContext(Dispatchers.Main) {
                _visionBusy.value = false
                _visionResult.value = reply.text
                _lastSpoken.value = reply.text
            }
        }
    }

    private fun decodeSampledBitmap(uri: Uri): Bitmap? {
        return try {
            ctx.contentResolver.openInputStream(uri)?.use { stream ->
                val raw = BitmapFactory.decodeStream(stream) ?: return null
                val maxDim = 1024
                if (raw.width <= maxDim && raw.height <= maxDim) return raw
                val ratio = minOf(maxDim.toFloat() / raw.width, maxDim.toFloat() / raw.height)
                Bitmap.createScaledBitmap(raw, (raw.width * ratio).toInt(), (raw.height * ratio).toInt(), true)
            }
        } catch (e: Exception) {
            logError("Image decode error: ${e.message}")
            null
        }
    }

    override fun onCleared() {
        speechRecognizer?.destroy()
        tts?.shutdown()
        super.onCleared()
    }
}
