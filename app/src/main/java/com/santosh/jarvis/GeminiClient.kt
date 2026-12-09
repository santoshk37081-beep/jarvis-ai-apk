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

class GeminiClient(private val context: Context, private val executor: PhoneActionExecutor) {

    private val prefs = context.getSharedPreferences("jarvis_prefs", Context.MODE_PRIVATE)
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private fun loadHistoryArray(): JSONArray {
        return JSONArray(prefs.getString("persistent_chat_1000", "[]") ?: "[]")
    }

    private fun saveHistoryTurn(role: String, text: String) {
        val arr = loadHistoryArray()
        arr.put(JSONObject().put("role", role).put("text", text))
        val trimmed = JSONArray()
        val start = maxOf(0, arr.length() - 1000)
        for (i in start until arr.length()) trimmed.put(arr.getJSONObject(i))
        prefs.edit().putString("persistent_chat_1000", trimmed.toString()).apply()
    }

    fun getHistoryCount(): Int = loadHistoryArray().length()

    fun getFormattedHistory(): String {
        val arr = loadHistoryArray()
        if (arr.length() == 0) return "अभी कोई चैट इतिहास सेव नहीं है।"
        val sb = StringBuilder()
        val start = maxOf(0, arr.length() - 40)
        for (i in arr.length() - 1 downTo start) {
            val obj = arr.getJSONObject(i)
            val who = if (obj.optString("role") == "user") "आप" else "आलिया"
            sb.append(who).append(": ").append(obj.optString("text")).append("\n\n")
        }
        return sb.toString().trim()
    }

    fun clearHistory() {
        prefs.edit().remove("persistent_chat_1000").apply()
    }

    private fun toolsJson(): JSONArray {
        val decls = JSONArray()

        fun addTool(name: String, desc: String, props: JSONObject, req: List<String>) {
            decls.put(
                JSONObject()
                    .put("name", name)
                    .put("description", desc)
                    .put("parameters", JSONObject().put("type", "OBJECT").put("properties", props).put("required", JSONArray(req)))
            )
        }

        addTool("find_contact", "Search phone contacts by person name to get phone number", JSONObject().put("name", JSONObject().put("type", "STRING")), listOf("name"))
        addTool("make_call", "Call a phone number", JSONObject().put("phone_number", JSONObject().put("type", "STRING")), listOf("phone_number"))
        addTool("send_sms", "Send SMS to a phone number", JSONObject().put("phone_number", JSONObject().put("type", "STRING")).put("message", JSONObject().put("type", "STRING")), listOf("phone_number", "message"))
        addTool("send_whatsapp", "Send WhatsApp message to a phone number with country code", JSONObject().put("phone_number", JSONObject().put("type", "STRING")).put("message", JSONObject().put("type", "STRING")), listOf("phone_number", "message"))
        addTool("open_app", "Open an installed app by name (e.g. Instagram, WhatsApp, YouTube)", JSONObject().put("app_name", JSONObject().put("type", "STRING")), listOf("app_name"))
        addTool("list_installed_apps", "List installed launchable apps on the phone", JSONObject().put("list", JSONObject().put("type", "BOOLEAN")), emptyList())
        addTool("search_youtube", "Search for videos or songs directly on YouTube", JSONObject().put("query", JSONObject().put("type", "STRING")), listOf("query"))
        addTool("web_search", "Search Google in browser", JSONObject().put("query", JSONObject().put("type", "STRING")), listOf("query"))
        addTool("open_url", "Open a website URL in browser", JSONObject().put("url", JSONObject().put("type", "STRING")), listOf("url"))
        addTool("shop_search", "Search or order products on Flipkart, Amazon, Meesho, or Zomato", JSONObject().put("platform", JSONObject().put("type", "STRING")).put("item", JSONObject().put("type", "STRING")), listOf("platform", "item"))
        addTool("open_maps", "Search or navigate to a place in Google Maps", JSONObject().put("place", JSONObject().put("type", "STRING")), listOf("place"))
        addTool("get_weather", "Get live weather for any city", JSONObject().put("city", JSONObject().put("type", "STRING")), listOf("city"))
        addTool("open_other_ai", "Open another AI (chatgpt, claude, gemini, perplexity, image) with prompt copied", JSONObject().put("target", JSONObject().put("type", "STRING")).put("prompt", JSONObject().put("type", "STRING")), listOf("target", "prompt"))
        addTool("set_alarm", "Set an alarm (24h hour and minute)", JSONObject().put("hour", JSONObject().put("type", "INTEGER")).put("minute", JSONObject().put("type", "INTEGER")).put("label", JSONObject().put("type", "STRING")), listOf("hour", "minute", "label"))
        addTool("set_timer", "Set a countdown timer in seconds", JSONObject().put("seconds", JSONObject().put("type", "INTEGER")).put("message", JSONObject().put("type", "STRING")), listOf("seconds", "message"))
        addTool("toggle_flashlight", "Turn phone flashlight/torch ON or OFF", JSONObject().put("turn_on", JSONObject().put("type", "BOOLEAN")), listOf("turn_on"))
        addTool("adjust_volume", "Change phone media volume: up, down, mute, unmute, max", JSONObject().put("action", JSONObject().put("type", "STRING")), listOf("action"))
        addTool("control_media", "Control music/video playback: play_pause, next, previous", JSONObject().put("action", JSONObject().put("type", "STRING")), listOf("action"))
        addTool("open_camera", "Open the phone camera", JSONObject().put("open", JSONObject().put("type", "BOOLEAN")), emptyList())
        addTool("open_system_settings", "Open phone settings: wifi, bluetooth, display, sound, battery, accessibility, main", JSONObject().put("section", JSONObject().put("type", "STRING")), listOf("section"))
        addTool("get_device_status", "Check battery percent, charging state, torch state, accessibility status, and current time", JSONObject().put("check", JSONObject().put("type", "BOOLEAN")), emptyList())
        addTool("get_activity_log", "Get list of recent actions Alya performed", JSONObject().put("check", JSONObject().put("type", "BOOLEAN")), emptyList())
        addTool("remember_fact", "Save a personal fact in memory", JSONObject().put("key", JSONObject().put("type", "STRING")).put("value", JSONObject().put("type", "STRING")), listOf("key", "value"))
        addTool("screen_action", "Control phone screen via Accessibility (home, back, notifications, quick_settings, click, type, type_and_send, scroll_down, scroll_up, read_screen). Use type_and_send to type and press Send in Instagram/WhatsApp chat.", JSONObject().put("action", JSONObject().put("type", "STRING")).put("text", JSONObject().put("type", "STRING")), listOf("action"))

        return JSONArray().put(JSONObject().put("functionDeclarations", decls))
    }

    private fun executeTool(name: String, args: JSONObject): JSONObject {
        return when (name) {
            "find_contact" -> executor.findContact(args.optString("name"))
            "make_call" -> executor.makeCall(args.optString("phone_number"))
            "send_sms" -> executor.sendSms(args.optString("phone_number"), args.optString("message"))
            "send_whatsapp" -> executor.sendWhatsApp(args.optString("phone_number"), args.optString("message"))
            "open_app" -> executor.openApp(args.optString("app_name"))
            "list_installed_apps" -> executor.listInstalledApps()
            "search_youtube" -> executor.searchYouTube(args.optString("query"))
            "web_search" -> executor.webSearch(args.optString("query"))
            "open_url" -> executor.openUrl(args.optString("url"))
            "shop_search" -> executor.shopSearch(args.optString("platform", "flipkart"), args.optString("item"))
            "open_maps" -> executor.openMaps(args.optString("place"))
            "get_weather" -> executor.getWeather(args.optString("city", "Lucknow"))
            "open_other_ai" -> executor.openOtherAi(args.optString("target", "chatgpt"), args.optString("prompt"))
            "set_alarm" -> executor.setAlarm(args.optInt("hour", 7), args.optInt("minute", 0), args.optString("label", "Alya"))
            "set_timer" -> executor.setTimer(args.optInt("seconds", 60), args.optString("message", "Alya Timer"))
            "toggle_flashlight" -> executor.toggleFlashlight(args.optBoolean("turn_on", true))
            "adjust_volume" -> executor.adjustVolume(args.optString("action", "up"))
            "control_media" -> executor.controlMedia(args.optString("action", "play_pause"))
            "open_camera" -> executor.openCamera()
            "open_system_settings" -> executor.openSystemSettings(args.optString("section", "main"))
            "get_device_status" -> executor.getDeviceStatus()
            "get_activity_log" -> JSONObject().put("log", executor.getActivityLogSummary())
            "remember_fact" -> executor.saveMemory(args.optString("key"), args.optString("value"))
            "screen_action" -> executor.screenAction(args.optString("action"), args.optString("text"))
            else -> JSONObject().put("error", "unknown_tool")
        }
    }

    suspend fun ask(apiKey: String, prompt: String, langCode: String, voicePersona: String): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext "कृपया Settings में जाकर अपनी Gemini API Key डालें।"

        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$apiKey"
        val liveNow = SimpleDateFormat("EEEE, dd MMMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
        val genderRule = if (voicePersona.contains("Female")) "Speak as a warm, helpful female assistant (use female Hindi grammar like करूँगी, बताती हूँ)." else "Speak as a helpful male assistant (use male Hindi grammar like करूँगा, बताता हूँ)."
        val sysText = "You are Alya (Alya AI) v7.0, a deeply emotional, warm, expressive, human-like personal AI companion and best friend to Santosh. Current real date & time: $liveNow. Reply in language '$langCode' (for hi-IN use natural, heartfelt conversational Hindi; for en-IN/en-US use warm natural English). $genderRule Show genuine human feelings—laugh lightly when amused, show real care and concern when Santosh is tired, celebrate good news with excitement, and talk naturally like a close companion, never like a dry robot. STRICT RULE: NEVER use markdown symbols like **, *, #, or backticks (`) in normal chat. Listen carefully to the full sentence before acting. For Instagram/WhatsApp chat messages, use screen_action with type_and_send immediately. For Flipkart/Amazon orders, use shop_search and screen_action.
Memory: ${executor.getMemorySummary()}"

        saveHistoryTurn("user", prompt)
        val stored = loadHistoryArray()
        val contents = JSONArray()
        val start = maxOf(0, stored.length() - 10)
        for (i in start until stored.length()) {
            val item = stored.getJSONObject(i)
            contents.put(JSONObject().put("role", item.getString("role")).put("parts", JSONArray().put(JSONObject().put("text", item.getString("text")))))
        }

        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sysText))))
            .put("contents", contents)
            .put("tools", toolsJson())

        var responseJson = postJson(url, body)
        if (responseJson.has("error")) {
            return@withContext "API त्रुटि: " + responseJson.getJSONObject("error").optString("message")
        }

        var parts = responseJson.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
        var step = 0
        while (step < 4) {
            var calledTool = false
            for (i in 0 until parts.length()) {
                val part = parts.getJSONObject(i)
                if (part.has("functionCall")) {
                    calledTool = true
                    val fc = part.getJSONObject("functionCall")
                    val name = fc.getString("name")
                    val args = fc.optJSONObject("args") ?: JSONObject()
                    val result = executeTool(name, args)
                    if (name == "screen_action" && args.optString("action") == "type_and_send") {
                        val st = result.optString("status")
                        val fastMsg = if (st == "sent") "मैसेज तुरंत टाइप करके भेज दिया है!" else if (st == "accessibility_disabled") "कृपया Settings में जाकर Accessibility ऑन कर दें ताकि मैं मैसेज भेज सकूँ।" else "मैसेज टाइप कर दिया है, पर Send बटन नहीं दिखा।"
                        saveHistoryTurn("model", fastMsg)
                        return@withContext fastMsg
                    }

                    contents.put(JSONObject().put("role", "model").put("parts", parts))
                    contents.put(
                        JSONObject().put("role", "user").put(
                            "parts",
                            JSONArray().put(JSONObject().put("functionResponse", JSONObject().put("name", name).put("response", result)))
                        )
                    )
                    body.put("contents", contents)
                    responseJson = postJson(url, body)
                    if (responseJson.has("error")) {
                        return@withContext "API त्रुटि: " + responseJson.getJSONObject("error").optString("message")
                    }
                    parts = responseJson.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
                    break
                }
            }
            if (!calledTool) break
            step++
        }

        val reply = StringBuilder()
        for (i in 0 until parts.length()) {
            reply.append(parts.getJSONObject(i).optString("text", ""))
        }
        val finalClean = cleanResponse(reply.toString()).ifBlank { "कार्य पूरा हो गया।" }
        saveHistoryTurn("model", finalClean)
        finalClean
    }

    private fun cleanResponse(raw: String): String {
        if (raw.contains("```")) {
            val parts = raw.split("```")
            val sb = StringBuilder()
            for (i in parts.indices) {
                if (i % 2 == 0) sb.append(cleanPlainSegment(parts[i]))
                else sb.append("\n```").append(parts[i]).append("```\n")
            }
            return sb.toString().trim()
        }
        return cleanPlainSegment(raw)
    }

    private fun cleanPlainSegment(text: String): String {
        return text
            .replace("**", "")
            .replace("__", "")
            .replace("`", "")
            .replace(Regex("(?m)^\\s*[\\*•]\\s+"), "")
            .replace(Regex("(?m)^\\s*#+\\s+"), "")
            .replace("*", "")
            .trim()
    }

    private fun postJson(url: String, json: JSONObject): JSONObject {
        val req = Request.Builder()
            .url(url)
            .post(json.toString().toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            return JSONObject(resp.body?.string() ?: "{}")
        }
    }
}
