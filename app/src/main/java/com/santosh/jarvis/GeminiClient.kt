package com.santosh.jarvis

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class GeminiClient(private val executor: PhoneActionExecutor) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val chatHistory = mutableListOf<JSONObject>()

    fun clearHistory() {
        chatHistory.clear()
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
        addTool("open_app", "Open an installed app by name", JSONObject().put("app_name", JSONObject().put("type", "STRING")), listOf("app_name"))
        addTool("search_youtube", "Search for videos or songs directly on YouTube", JSONObject().put("query", JSONObject().put("type", "STRING")), listOf("query"))
        addTool("web_search", "Search Google in browser", JSONObject().put("query", JSONObject().put("type", "STRING")), listOf("query"))
        addTool("open_maps", "Search or navigate to a place in Google Maps", JSONObject().put("place", JSONObject().put("type", "STRING")), listOf("place"))
        addTool("set_alarm", "Set an alarm (24h hour and minute)", JSONObject().put("hour", JSONObject().put("type", "INTEGER")).put("minute", JSONObject().put("type", "INTEGER")).put("label", JSONObject().put("type", "STRING")), listOf("hour", "minute", "label"))
        addTool("set_timer", "Set a countdown timer in seconds", JSONObject().put("seconds", JSONObject().put("type", "INTEGER")).put("message", JSONObject().put("type", "STRING")), listOf("seconds", "message"))
        addTool("toggle_flashlight", "Turn phone flashlight/torch ON or OFF", JSONObject().put("turn_on", JSONObject().put("type", "BOOLEAN")), listOf("turn_on"))
        addTool("adjust_volume", "Change phone media volume: up, down, mute, unmute, max", JSONObject().put("action", JSONObject().put("type", "STRING")), listOf("action"))
        addTool("open_camera", "Open the phone camera", JSONObject().put("open", JSONObject().put("type", "BOOLEAN")), emptyList())
        addTool("open_system_settings", "Open phone settings: wifi, bluetooth, display, sound, battery, accessibility, main", JSONObject().put("section", JSONObject().put("type", "STRING")), listOf("section"))
        addTool("get_device_status", "Check battery percent, charging state, torch state, accessibility status, and current time", JSONObject().put("check", JSONObject().put("type", "BOOLEAN")), emptyList())
        addTool("remember_fact", "Save a personal fact in memory", JSONObject().put("key", JSONObject().put("type", "STRING")).put("value", JSONObject().put("type", "STRING")), listOf("key", "value"))
        addTool("screen_action", "Control phone screen via Accessibility (home, back, notifications, quick_settings, click, type, scroll_down, scroll_up, read_screen)", JSONObject().put("action", JSONObject().put("type", "STRING")).put("text", JSONObject().put("type", "STRING")), listOf("action"))

        return JSONArray().put(JSONObject().put("functionDeclarations", decls))
    }

    private fun executeTool(name: String, args: JSONObject): JSONObject {
        return when (name) {
            "find_contact" -> executor.findContact(args.optString("name"))
            "make_call" -> executor.makeCall(args.optString("phone_number"))
            "send_sms" -> executor.sendSms(args.optString("phone_number"), args.optString("message"))
            "send_whatsapp" -> executor.sendWhatsApp(args.optString("phone_number"), args.optString("message"))
            "open_app" -> executor.openApp(args.optString("app_name"))
            "search_youtube" -> executor.searchYouTube(args.optString("query"))
            "web_search" -> executor.webSearch(args.optString("query"))
            "open_maps" -> executor.openMaps(args.optString("place"))
            "set_alarm" -> executor.setAlarm(args.optInt("hour", 7), args.optInt("minute", 0), args.optString("label", "Alya"))
            "set_timer" -> executor.setTimer(args.optInt("seconds", 60), args.optString("message", "Alya Timer"))
            "toggle_flashlight" -> executor.toggleFlashlight(args.optBoolean("turn_on", true))
            "adjust_volume" -> executor.adjustVolume(args.optString("action", "up"))
            "open_camera" -> executor.openCamera()
            "open_system_settings" -> executor.openSystemSettings(args.optString("section", "main"))
            "get_device_status" -> executor.getDeviceStatus()
            "remember_fact" -> executor.saveMemory(args.optString("key"), args.optString("value"))
            "screen_action" -> executor.screenAction(args.optString("action"), args.optString("text"))
            else -> JSONObject().put("error", "unknown_tool")
        }
    }

    suspend fun ask(apiKey: String, prompt: String, langCode: String, voicePersona: String): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext "कृपया पहले API Key बटन दबाकर अपनी Gemini API Key डालें।"

        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$apiKey"
        val sysText = "You are Alya (Alya AI) v3.0 Advanced, a futuristic native Android AI agent and expert coding assistant. Reply in language '$langCode' (for hi-IN use natural Hindi). Voice: $voicePersona. STRICT RULE: In normal conversation and app names, NEVER use markdown symbols like **, *, #, or backticks (`). Write plain, direct, clean text without any stars or dots around words. Only use ```language ... ``` blocks when the user asks for programming code. If user gives a person name for call/SMS/WhatsApp, first call find_contact then call/message them. Use your tools whenever asked.\nMemory: ${executor.getMemorySummary()}"

        chatHistory.add(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", prompt))))
        while (chatHistory.size > 12) chatHistory.removeAt(0)

        val contents = JSONArray()
        for (item in chatHistory) contents.put(item)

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
        while (step < 3) {
            var calledTool = false
            for (i in 0 until parts.length()) {
                val part = parts.getJSONObject(i)
                if (part.has("functionCall")) {
                    calledTool = true
                    val fc = part.getJSONObject("functionCall")
                    val name = fc.getString("name")
                    val args = fc.optJSONObject("args") ?: JSONObject()
                    val result = executeTool(name, args)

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
        chatHistory.add(JSONObject().put("role", "model").put("parts", JSONArray().put(JSONObject().put("text", finalClean))))
        finalClean
    }

    private fun cleanResponse(raw: String): String {
        if (raw.contains("```")) {
            val parts = raw.split("```")
            val sb = StringBuilder()
            for (i in parts.indices) {
                if (i % 2 == 0) {
                    sb.append(cleanPlainSegment(parts[i]))
                } else {
                    sb.append("\n```").append(parts[i]).append("```\n")
                }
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
