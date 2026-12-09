package com.santosh.jarvis

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class GeminiClient(context: Context, private val executor: PhoneActionExecutor) {

    private val appContext = context.applicationContext
    private val db = AlyaDatabase(context)
    var currentMood: String = "HAPPY"
        private set
    var personalityMode: String = "Warm"
    var creativityLevel: Float = 0.75f

    private val client = OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()

    fun getHistoryCount(): Int = db.getTotalCount()

    fun getFormattedHistory(): String {
        val turns = db.getRecentTurns(40)
        if (turns.isEmpty()) return "No chat history saved yet."
        val sb = StringBuilder()
        for ((role, text) in turns.reversed()) {
            sb.append(if (role == "user") "You" else "Alya").append(": ").append(text).append("\n\n")
        }
        return sb.toString().trim()
    }

    fun clearHistory() { db.clearAll() }

    private fun toolsJson(): JSONArray {
        val decls = JSONArray()
        fun addTool(name: String, desc: String, props: JSONObject, req: List<String>) {
            decls.put(JSONObject().put("name", name).put("description", desc).put("parameters", JSONObject().put("type", "OBJECT").put("properties", props).put("required", JSONArray(req))))
        }
        addTool("post_instagram", "Open Instagram Post or Story and type an English caption/hashtags", JSONObject().put("type", JSONObject().put("type", "STRING")).put("english_caption", JSONObject().put("type", "STRING")), listOf("type", "english_caption"))
        addTool("generate_image", "Generate an AI image, download it to the phone, and show it to the user", JSONObject().put("prompt", JSONObject().put("type", "STRING")), listOf("prompt"))
        addTool("find_contact", "Search phone contacts by name", JSONObject().put("name", JSONObject().put("type", "STRING")), listOf("name"))
        addTool("make_call", "Call a phone number", JSONObject().put("phone_number", JSONObject().put("type", "STRING")), listOf("phone_number"))
        addTool("send_sms", "Send SMS", JSONObject().put("phone_number", JSONObject().put("type", "STRING")).put("message", JSONObject().put("type", "STRING")), listOf("phone_number", "message"))
        addTool("send_whatsapp", "Send WhatsApp message", JSONObject().put("phone_number", JSONObject().put("type", "STRING")).put("message", JSONObject().put("type", "STRING")), listOf("phone_number", "message"))
        addTool("open_app", "Open an installed app", JSONObject().put("app_name", JSONObject().put("type", "STRING")), listOf("app_name"))
        addTool("list_installed_apps", "List installed apps", JSONObject().put("list", JSONObject().put("type", "BOOLEAN")), emptyList())
        addTool("search_youtube", "Search and auto-play a song or video on YouTube", JSONObject().put("query", JSONObject().put("type", "STRING")), listOf("query"))
        addTool("web_search", "Search Google", JSONObject().put("query", JSONObject().put("type", "STRING")), listOf("query"))
        addTool("open_url", "Open website URL", JSONObject().put("url", JSONObject().put("type", "STRING")), listOf("url"))
        addTool("shop_search", "Search/order on Flipkart, Amazon, Meesho, Zomato", JSONObject().put("platform", JSONObject().put("type", "STRING")).put("item", JSONObject().put("type", "STRING")), listOf("platform", "item"))
        addTool("run_termux_command", "Run command in Termux", JSONObject().put("command", JSONObject().put("type", "STRING")), listOf("command"))
        addTool("open_maps", "Open Google Maps", JSONObject().put("place", JSONObject().put("type", "STRING")), listOf("place"))
        addTool("get_weather", "Get live weather for a city", JSONObject().put("city", JSONObject().put("type", "STRING")), listOf("city"))
        addTool("open_other_ai", "Open Gemini, ChatGPT, Claude, or Perplexity and type+send prompt visibly", JSONObject().put("target", JSONObject().put("type", "STRING")).put("prompt", JSONObject().put("type", "STRING")), listOf("target", "prompt"))
        addTool("set_alarm", "Set alarm", JSONObject().put("hour", JSONObject().put("type", "INTEGER")).put("minute", JSONObject().put("type", "INTEGER")).put("label", JSONObject().put("type", "STRING")), listOf("hour", "minute", "label"))
        addTool("set_timer", "Set timer", JSONObject().put("seconds", JSONObject().put("type", "INTEGER")).put("message", JSONObject().put("type", "STRING")), listOf("seconds", "message"))
        addTool("toggle_flashlight", "Toggle flashlight", JSONObject().put("turn_on", JSONObject().put("type", "BOOLEAN")), listOf("turn_on"))
        addTool("adjust_volume", "Change volume: up, down, mute, unmute, max", JSONObject().put("action", JSONObject().put("type", "STRING")), listOf("action"))
        addTool("control_media", "Control media: play_pause, next, previous", JSONObject().put("action", JSONObject().put("type", "STRING")), listOf("action"))
        addTool("open_camera", "Open camera", JSONObject().put("open", JSONObject().put("type", "BOOLEAN")), emptyList())
        addTool("open_system_settings", "Open phone settings", JSONObject().put("section", JSONObject().put("type", "STRING")), listOf("section"))
        addTool("get_device_status", "Get battery and device status", JSONObject().put("check", JSONObject().put("type", "BOOLEAN")), emptyList())
        addTool("get_activity_log", "Get recent activity log", JSONObject().put("check", JSONObject().put("type", "BOOLEAN")), emptyList())
        addTool("remember_fact", "Save personal fact", JSONObject().put("key", JSONObject().put("type", "STRING")).put("value", JSONObject().put("type", "STRING")), listOf("key", "value"))
        addTool("screen_action", "Control screen (home, back, notifications, quick_settings, click, type, type_and_send, scroll_down, scroll_up, scroll_left, scroll_right, read_screen)", JSONObject().put("action", JSONObject().put("type", "STRING")).put("text", JSONObject().put("type", "STRING")), listOf("action"))
        return JSONArray().put(JSONObject().put("functionDeclarations", decls))
    }

    private fun executeTool(name: String, args: JSONObject): JSONObject {
        return when (name) {
            "post_instagram" -> executor.postInstagram(args.optString("type"), args.optString("english_caption"))
            "generate_image" -> executor.generateAndDownloadImage(args.optString("prompt"))
            "find_contact" -> executor.findContact(args.optString("name"))
            "make_call" -> executor.makeCall(args.optString("phone_number"))
            "send_sms" -> executor.sendSms(args.optString("phone_number"), args.optString("message"))
            "send_whatsapp" -> executor.sendWhatsApp(args.optString("phone_number"), args.optString("message"))
            "open_app" -> executor.openApp(args.optString("app_name"))
            "list_installed_apps" -> executor.listInstalledApps()
            "search_youtube" -> executor.searchYouTube(args.optString("query"))
            "web_search" -> executor.webSearch(args.optString("query"))
            "open_url" -> executor.openUrl(args.optString("url"))
            "shop_search" -> executor.shopSearch(args.optString("platform"), args.optString("item"))
            "run_termux_command" -> executor.runTermuxCommand(args.optString("command"))
            "open_maps" -> executor.openMaps(args.optString("place"))
            "get_weather" -> executor.getWeather(args.optString("city"))
            "open_other_ai" -> executor.openOtherAi(args.optString("target"), args.optString("prompt"))
            "set_alarm" -> executor.setAlarm(args.optInt("hour"), args.optInt("minute"), args.optString("label"))
            "set_timer" -> executor.setTimer(args.optInt("seconds"), args.optString("message"))
            "toggle_flashlight" -> executor.toggleFlashlight(args.optBoolean("turn_on"))
            "adjust_volume" -> executor.adjustVolume(args.optString("action"))
            "control_media" -> executor.controlMedia(args.optString("action"))
            "open_camera" -> executor.openCamera()
            "open_system_settings" -> executor.openSystemSettings(args.optString("section"))
            "get_device_status" -> executor.getDeviceStatus()
            "get_activity_log" -> JSONObject().put("log", executor.getActivityLogSummary())
            "remember_fact" -> executor.saveMemory(args.optString("key"), args.optString("value"))
            "screen_action" -> executor.screenAction(args.optString("action"), args.optString("text"))
            else -> JSONObject().put("error", "Unknown tool")
        }
    }

    suspend fun ask(apiKey: String, userText: String, languageCode: String, voicePersona: String, imageBase64: String? = null): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext "Please set your Gemini API Key in Settings first."

        val now = SimpleDateFormat("EEEE, dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
        val recalled = db.searchRelevantMemories(userText)
        val userName = appContext.getSharedPreferences("jarvis_prefs", Context.MODE_PRIVATE).getString("user_name", "Friend")?.ifBlank { "Friend" } ?: "Friend"
        val systemPrompt = "You are ALYA AI, $userName's warm, expressive, loyal hologram AI companion and phone controller. Always address the user as $userName (never assume any other name). " +
            "Personality mode: $personalityMode. Current time: $now. Language: $languageCode. " +
            "Express genuine emotions clearly! Start EVERY reply with ONE mood tag: [MOOD:HAPPY], [MOOD:CARING], [MOOD:PLAYFUL], [MOOD:EXCITED], [MOOD:CUTE], [MOOD:SERIOUS], [MOOD:ANGRY], or [MOOD:HURT]. " +
            "You can chain multiple commands! When user wants an image created, call generate_image(prompt) with a detailed English prompt so it downloads and shows in chat. " +
            "When user asks to play a song on YouTube, call search_youtube(query). " +
            "When user asks to scroll up or down, call screen_action(action='scroll_up' or 'scroll_down'). " +
            "When user asks to send a prompt to Gemini/ChatGPT or type visibly in another app, call open_other_ai or screen_action('type_and_send', text). " +
            "Saved memories: ${executor.getMemorySummary()}. Past turns: $recalled"

        val contents = JSONArray()
        for ((role, text) in db.getRecentTurns(14).reversed()) {
            contents.put(JSONObject().put("role", role).put("parts", JSONArray().put(JSONObject().put("text", text))))
        }
        val userParts = JSONArray().put(JSONObject().put("text", userText))
        if (!imageBase64.isNullOrBlank()) {
            userParts.put(JSONObject().put("inlineData", JSONObject().put("mimeType", "image/jpeg").put("data", imageBase64)))
        }
        contents.put(JSONObject().put("role", "user").put("parts", userParts))

        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$apiKey"

        for (step in 0 until 6) {
            val body = JSONObject()
                .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
                .put("contents", contents)
                .put("tools", toolsJson())
                .put("generationConfig", JSONObject().put("temperature", creativityLevel.toDouble()))

            val req = Request.Builder().url(url).post(body.toString().toRequestBody("application/json".toMediaType())).build()
            val respStr = client.newCall(req).execute().use { it.body?.string() ?: "" }
            val json = try { JSONObject(respStr) } catch (_: Exception) { return@withContext "Network parse error." }
            if (json.has("error")) return@withContext "API Error: ${json.getJSONObject("error").optString("message")}"

            val candidate = json.optJSONArray("candidates")?.optJSONObject(0) ?: return@withContext "No response."
            val content = candidate.getJSONObject("content")
            val parts = content.getJSONArray("parts")
            contents.put(content)

            val funcCalls = mutableListOf<JSONObject>()
            val textParts = StringBuilder()
            for (i in 0 until parts.length()) {
                val p = parts.getJSONObject(i)
                if (p.has("functionCall")) funcCalls.add(p.getJSONObject("functionCall"))
                if (p.has("text")) textParts.append(p.getString("text"))
            }

            if (funcCalls.isEmpty()) {
                var finalReply = textParts.toString().trim()
                val moodMatch = Regex("^\\[MOOD:(HAPPY|CARING|PLAYFUL|EXCITED|CUTE|SERIOUS|ANGRY|HURT)\\]\\s*", RegexOption.IGNORE_CASE).find(finalReply)
                if (moodMatch != null) {
                    currentMood = moodMatch.groupValues[1].uppercase()
                    finalReply = finalReply.removeRange(moodMatch.range).trim()
                }
                db.addTurn("user", userText)
                db.addTurn("model", finalReply)
                return@withContext finalReply
            }

            val respParts = JSONArray()
            for (fc in funcCalls) {
                val fname = fc.getString("name")
                val fargs = fc.optJSONObject("args") ?: JSONObject()
                val res = executeTool(fname, fargs)
                respParts.put(JSONObject().put("functionResponse", JSONObject().put("name", fname).put("response", JSONObject().put("result", res))))
            }
            contents.put(JSONObject().put("role", "user").put("parts", respParts))
        }
        return@withContext "Command sequence completed!"
    }
}
