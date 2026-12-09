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

        addTool("make_call", "Call a phone number", JSONObject().put("phone_number", JSONObject().put("type", "STRING")), listOf("phone_number"))
        addTool("send_sms", "Send SMS to a phone number", JSONObject().put("phone_number", JSONObject().put("type", "STRING")).put("message", JSONObject().put("type", "STRING")), listOf("phone_number", "message"))
        addTool("open_app", "Open an installed app by name (e.g., WhatsApp, YouTube, Camera)", JSONObject().put("app_name", JSONObject().put("type", "STRING")), listOf("app_name"))
        addTool("set_alarm", "Set an alarm on the phone (24h hour and minute)", JSONObject().put("hour", JSONObject().put("type", "INTEGER")).put("minute", JSONObject().put("type", "INTEGER")).put("label", JSONObject().put("type", "STRING")), listOf("hour", "minute", "label"))
        addTool("remember_fact", "Save a personal fact in memory", JSONObject().put("key", JSONObject().put("type", "STRING")).put("value", JSONObject().put("type", "STRING")), listOf("key", "value"))
        addTool("screen_action", "Control phone screen via Accessibility (home, back, notifications, click)", JSONObject().put("action", JSONObject().put("type", "STRING")).put("text", JSONObject().put("type", "STRING")), listOf("action"))

        return JSONArray().put(JSONObject().put("functionDeclarations", decls))
    }

    suspend fun ask(apiKey: String, prompt: String, langCode: String, voicePersona: String): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext "कृपया पहले API Key बटन दबाकर अपनी Gemini API Key डालें।"

        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$apiKey"
        val sysText = "You are J.A.R.V.I.S., a native Android personal AI agent. Reply in language '$langCode' (for hi-IN use natural Hindi). Voice: $voicePersona. Use tools whenever the user asks to call, SMS, open apps, set alarms, remember info, or control screen.\nMemory: ${executor.getMemorySummary()}"

        val contents = JSONArray().put(
            JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", prompt)))
        )

        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sysText))))
            .put("contents", contents)
            .put("tools", toolsJson())

        var responseJson = postJson(url, body)
        if (responseJson.has("error")) {
            return@withContext "API त्रुटि: " + responseJson.getJSONObject("error").optString("message")
        }

        var parts = responseJson.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
        for (i in 0 until parts.length()) {
            val part = parts.getJSONObject(i)
            if (part.has("functionCall")) {
                val fc = part.getJSONObject("functionCall")
                val name = fc.getString("name")
                val args = fc.optJSONObject("args") ?: JSONObject()
                val result = when (name) {
                    "make_call" -> executor.makeCall(args.optString("phone_number"))
                    "send_sms" -> executor.sendSms(args.optString("phone_number"), args.optString("message"))
                    "open_app" -> executor.openApp(args.optString("app_name"))
                    "set_alarm" -> executor.setAlarm(args.optInt("hour", 7), args.optInt("minute", 0), args.optString("label", "Jarvis"))
                    "remember_fact" -> executor.saveMemory(args.optString("key"), args.optString("value"))
                    "screen_action" -> executor.screenAction(args.optString("action"), args.optString("text"))
                    else -> JSONObject().put("error", "unknown")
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
                parts = responseJson.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
                break
            }
        }

        val reply = StringBuilder()
        for (i in 0 until parts.length()) {
            reply.append(parts.getJSONObject(i).optString("text", ""))
        }
        reply.toString().ifBlank { "कार्य पूरा हो गया।" }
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
