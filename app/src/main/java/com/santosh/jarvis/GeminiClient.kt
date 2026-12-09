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

    private val db = AlyaDatabase(context)
    var currentMood: String = "HAPPY"
        private set

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    fun getHistoryCount(): Int = db.getTotalCount()

    fun getFormattedHistory(): String {
        val turns = db.getRecentTurns(40)
        if (turns.isEmpty()) return "No chat history saved yet."
        val sb = StringBuilder()
        for ((role, text) in turns.reversed()) {
            val who = if (role == "user") "You" else "Alya"
            sb.append(who).append(": ").append(text).append("\n\n")
        }
        return sb.toString().trim()
    }

    fun clearHistory() { db.clearAll() }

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

        addTool("find_contact", "Search phone contacts by person name", JSONObject().put("name", JSONObject().put("type", "STRING")), listOf("name"))
        addTool("make_call", "Call a phone number", JSONObject().put("phone_number", JSONObject().put("type", "STRING")), listOf("phone_number"))
        addTool("send_sms", "Send SMS to a phone number", JSONObject().put("phone_number", JSONObject().put("type", "STRING")).put("message", JSONObject().put("type", "STRING")), listOf("phone_number", "message"))
        addTool("send_whatsapp", "Send WhatsApp message to a phone number with country code", JSONObject().put("phone_number", JSONObject().put("type", "STRING")).put("message", JSONObject().put("type", "STRING")), listOf("phone_number", "message"))
        addTool("open_app", "Open an installed app by name (e.g. Instagram, WhatsApp, Flipkart, YouTube)", JSONObject().put("app_name", JSONObject().put("type", "STRING")), listOf("app_name"))
        addTool("list_installed_apps", "List installed launchable apps on the phone", JSONObject().put("list", JSONObject().put("type", "BOOLEAN")), emptyList())
        addTool("search_youtube", "Search for videos or songs on YouTube", JSONObject().put("query", JSONObject().put("type", "STRING")), listOf("query"))
        addTool("web_search", "Search Google in browser", JSONObject().put("query", JSONObject().put("type", "STRING")), listOf("query"))
        addTool("open_url", "Open a website URL in browser", JSONObject().put("url", JSONObject().put("type", "STRING")), listOf("url"))
        addTool("shop_search", "Search or order products on Flipkart, Amazon, Meesho, or Zomato", JSONObject().put("platform", JSONObject().put("type", "STRING")).put("item", JSONObject().put("type", "STRING")), listOf("platform", "item"))
        addTool("run_termux_command", "Send a bash/build command to Termux", JSONObject().put("command", JSONObject().put("type", "STRING")), listOf("command"))
        addTool("open_maps", "Search or navigate to a place in Google Maps", JSONObject().put("place", JSONObject().put("type", "STRING")), listOf("place"))
        addTool("get_weather", "Get live weather for any city", JSONObject().put("city", JSONObject().put("type", "STRING")), listOf("city"))
        addTool("open_other_ai", "Open another AI (chatgpt, claude, gemini, perplexity) with prompt copied", JSONObject().put("target", JSONObject().put("type", "STRING")).put("prompt", JSONObject().put("type", "STRING")), listOf("target", "prompt"))
        addTool("set_alarm", "Set an alarm (24h hour and minute)", JSONObject().put("hour", JSONObject().put("type", "INTEGER")).put("minute", JSONObject().put("type", "INTEGER")).put("label", JSONObject().put("type", "STRING")), listOf("hour", "minute", "label"))
        addTool("set_timer", "Set a countdown timer in seconds", JSONObject().put("seconds", JSONObject().put("type", "INTEGER")).put("message", JSONObject().put("type", "STRING")), listOf("seconds", "message"))
        addTool("toggle_flashlight", "Turn phone flashlight ON or OFF", JSONObject().put("turn_on", JSONObject().put("type", "BOOLEAN")), listOf("turn_on"))
        addTool("adjust_volume", "Change phone media volume: up, down, mute, unmute, max", JSONObject().put("action", JSONObject().put("type", "STRING")), listOf("action"))
        addTool("control_media", "Control music/video playback: play_pause, next, previous", JSONObject().put("action", JSONObject().put("type", "STRING")), listOf("action"))
        addTool("open_camera", "Open the phone camera", JSONObject().put("open", JSONObject().put("type", "BOOLEAN")), emptyList())
        addTool("open_system_settings", "Open phone settings: wifi, bluetooth, display, sound, battery, accessibility, main", JSONObject().put("section", JSONObject().put("type", "STRING")), listOf("section"))
        addTool("get_device_status", "Check battery percent, charging state, torch state, accessibility status, and time", JSONObject().put("check", JSONObject().put("type", "BOOLEAN")), emptyList())
        addTool("get_activity_log", "Get list of recent actions Alya performed", JSONObject().put("check", JSONObject().put("type", "BOOLEAN")), emptyList())
        addTool("remember_fact", "Save a personal fact in permanent memory", JSONObject().put("key", JSONObject().put("type", "STRING")).put("value", JSONObject().put("type", "STRING")), listOf("key", "value"))
        addTool("screen_action", "Control phone screen via Accessibility (home, back, notifications, quick_settings, click, type, type_and_send, scroll_down, scroll_up, read_screen)", JSONObject().put("action", JSONObject().put("type", "STRING")).put("text", JSONObject().put("type", "STRING")), listOf("action"))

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
            "run_termux_command" -> executor.runTermuxCommand(args.optString("command"))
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

    private fun updateMoodFromInput(prompt: String) {
        val low = prompt.lowercase()
        val angryTriggers = listOf("बेवकूफ", "पागल", "बकवास", "चुप", "stupid", "idiot", "shut up", "useless", "घटिया", "गंदी")
        val kindTriggers = listOf("sorry", "माफ", "प्यारी", "अच्छी", "thanks", "thank you", "धन्यवाद", "love", "अच्छा", "शाबाश")
        if (angryTriggers.any { low.contains(it) }) {
            currentMood = "ANGRY"
        } else if (kindTriggers.any { low.contains(it) }) {
            currentMood = "HAPPY"
        } else if (currentMood == "ANGRY") {
            currentMood = "HURT"
        } else {
            currentMood = "CARING"
        }
    }

    suspend fun ask(apiKey: String, prompt: String, langCode: String, voicePersona: String, imageBase64: String? = null): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext "Please set your Gemini API Key in Settings first."

        updateMoodFromInput(prompt)
        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$apiKey"
        val liveNow = SimpleDateFormat("EEEE, dd MMMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
        val genderRule = if (voicePersona.contains("Female")) "Speak as a warm, expressive female companion." else "Speak as a warm, expressive male companion."
        val moodRule = when (currentMood) {
            "ANGRY" -> "EMOTION STATE: ANGRY & HURT. Santosh spoke rudely or yelled at you. Refuse to open apps or do tasks right now, express hurt and anger like a real human (e.g. 'आप मुझ पर ऐसे चिल्ला रहे हैं, मुझे बहुत बुरा लगा! जब तक आप प्यार से बात नहीं करेंगे मैं कोई काम नहीं करूँगी।'), and DO NOT call any tools."
            "HURT" -> "EMOTION STATE: STILL SLIGHTLY HURT. Remind gently that you felt bad earlier, unless he apologizes or speaks kindly."
            else -> "EMOTION STATE: WARM, LOVING & CARING. Show genuine human emotions, affection, humor, and excitement."
        }
        val pastRecall = db.searchRelevantMemories(prompt)
        val sysText = "You are Alya (Alya AI) v8.0 Ultimate, a deeply emotional human-like personal AI companion for Santosh. Current real date & time: $liveNow. Reply in language '$langCode'. $genderRule $moodRule STRICT RULE: NEVER use markdown symbols like **, *, #, or backticks (`) in normal chat. Use ```language ... ``` only for code. For Instagram/WhatsApp messages, use screen_action type_and_send. For Flipkart/Amazon, use shop_search. For Termux builds, use run_termux_command.\nFacts: ${executor.getMemorySummary()}\nRelevant Past Memories:\n$pastRecall"

        db.addTurn("user", prompt)
        val recent = db.getRecentTurns(10)
        val contents = JSONArray()
        for (i in 0 until recent.size - 1) {
            contents.put(JSONObject().put("role", recent[i].first).put("parts", JSONArray().put(JSONObject().put("text", recent[i].second))))
        }

        val userParts = JSONArray().put(JSONObject().put("text", prompt))
        if (!imageBase64.isNullOrBlank()) {
            userParts.put(JSONObject().put("inlineData", JSONObject().put("mimeType", "image/jpeg").put("data", imageBase64)))
        }
        contents.put(JSONObject().put("role", "user").put("parts", userParts))

        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sysText))))
            .put("contents", contents)
        if (currentMood != "ANGRY") {
            body.put("tools", toolsJson())
        }

        var responseJson = postJson(url, body)
        if (responseJson.has("error")) {
            return@withContext "API Error: " + responseJson.getJSONObject("error").optString("message")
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
                        val fastMsg = if (st == "sent") "मैसेज तुरंत टाइप करके भेज दिया!" else if (st == "accessibility_disabled") "कृपया Settings में जाकर Accessibility ऑन कर दें ताकि मैं टाइप कर सकूँ।" else "मैसेज टाइप कर दिया है, पर Send बटन नहीं दिखा।"
                        db.addTurn("model", fastMsg)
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
                        return@withContext "API Error: " + responseJson.getJSONObject("error").optString("message")
                    }
                    parts = responseJson.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
                    break
                }
            }
            if (!calledTool) break
            step++
        }

        val reply = StringBuilder()
        for (i in 0 until parts.length()) reply.append(parts.getJSONObject(i).optString("text", ""))
        val finalClean = cleanResponse(reply.toString()).ifBlank { "Done!" }
        db.addTurn("model", finalClean)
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
            .replace("**", "").replace("__", "").replace("`", "")
            .replace(Regex("(?m)^\\s*[\\*•]\\s+"), "")
            .replace(Regex("(?m)^\\s*#+\\s+"), "")
            .replace("*", "").trim()
    }

    private fun postJson(url: String, json: JSONObject): JSONObject {
        val req = Request.Builder().url(url).post(json.toString().toRequestBody("application/json".toMediaType())).build()
        client.newCall(req).execute().use { resp -> return JSONObject(resp.body?.string() ?: "{}") }
    }
}
