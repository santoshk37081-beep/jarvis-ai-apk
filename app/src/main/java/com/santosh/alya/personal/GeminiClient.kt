package com.santosh.alya.personal

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AlyaReply(
    val text: String,
    val mood: String
)

class GeminiClient(private val db: AlyaDatabase) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .build()

    fun testApiKey(apiKey: String): Pair<Boolean, String> {
        if (apiKey.isBlank()) return false to "API Key empty hai."
        return try {
            val bodyJson = JSONObject().apply {
                put("contents", JSONArray().apply {
                    put(JSONObject().apply {
                        put("parts", JSONArray().apply {
                            put(JSONObject().put("text", "Reply with just OK"))
                        })
                    })
                })
            }
            val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$apiKey"
            val req = Request.Builder()
                .url(url)
                .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    true to "Connected! Gemini API Key sahi kaam kar rahi hai."
                } else {
                    val err = resp.body?.string()?.take(180) ?: "HTTP ${resp.code}"
                    false to "API Error (${resp.code}): $err"
                }
            }
        } catch (e: Exception) {
            false to "Network Error: ${e.message}"
        }
    }

    fun askAlya(
        apiKey: String,
        userMessage: String,
        creativity: Float = 0.75f
    ): AlyaReply {
        if (apiKey.isBlank()) {
            return AlyaReply("Santosh, pehle Memory Vault / Settings me jaakar apni Gemini API Key save kar do.", "CARING")
        }

        val recent = db.getRecentTurns(12)
        val relevant = db.searchRelevantMemories(userMessage, 4)

        val memoryBlock = StringBuilder()
        if (relevant.isNotEmpty()) {
            memoryBlock.append("Relevant past memories with Santosh:\n")
            relevant.forEach { memoryBlock.append("- ${it.role}: ${it.text}\n") }
        }

        val systemPrompt = "You are ALYA, Santosh's personal, deeply expressive, loyal, futuristic holographic AI companion. " +
            "You belong exclusively to Santosh and always talk to him warmly and personally by name when natural. " +
            "Respond in natural Hindi / Hinglish (matching Santosh's language), keeping answers warm, emotionally expressive, clear, and concise (no raw markdown asterisks like **). " +
            "Always start your response with exactly one mood tag from: " +
            "[MOOD:HAPPY], [MOOD:CARING], [MOOD:PLAYFUL], [MOOD:EXCITED], [MOOD:SHY], [MOOD:PROTECTIVE], [MOOD:ANGRY], [MOOD:HURT].\n" +
            memoryBlock.toString()

        val contents = JSONArray()
        recent.forEach { turn ->
            contents.put(JSONObject().apply {
                put("role", if (turn.role == "user") "user" else "model")
                put("parts", JSONArray().put(JSONObject().put("text", turn.text)))
            })
        }
        contents.put(JSONObject().apply {
            put("role", "user")
            put("parts", JSONArray().put(JSONObject().put("text", userMessage)))
        })

        val payload = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            })
            put("contents", contents)
            put("generationConfig", JSONObject().apply {
                put("temperature", creativity.toDouble())
                put("maxOutputTokens", 500)
            })
        }

        return try {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$apiKey"
            val req = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string() ?: ""
                if (!resp.isSuccessful) {
                    return AlyaReply("API Error (${resp.code}): कृपया API Key चेक करें।", "HURT")
                }
                val json = JSONObject(raw)
                val replyText = json.getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")
                    .trim()

                val moodRegex = Regex("^\\[MOOD:(HAPPY|CARING|PLAYFUL|EXCITED|SHY|PROTECTIVE|ANGRY|HURT)\\]\\s*")
                val match = moodRegex.find(replyText)
                val detectedMood = match?.groupValues?.get(1) ?: "HAPPY"
                val cleanText = replyText.replace(moodRegex, "").replace("**", "").trim()

                db.addTurn("user", userMessage)
                db.addTurn("assistant", cleanText)

                AlyaReply(cleanText, detectedMood)
            }
        } catch (e: Exception) {
            AlyaReply("कनेक्शन में दिक्कत आई है संतोष: ${e.message}", "HURT")
        }
    }
}
