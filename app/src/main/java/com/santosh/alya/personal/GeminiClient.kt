package com.santosh.alya.personal

import android.graphics.Bitmap
import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

data class PendingSendAction(
    val channel: String,
    val target: String,
    val message: String
)

data class AlyaReply(
    val text: String,
    val mood: String,
    val generatedCode: String? = null,
    val liveTypeCode: Boolean = false,
    val pendingSend: PendingSendAction? = null
)

class GeminiClient(
    private val db: AlyaDatabase,
    private val executor: PhoneActionExecutor
) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(50, TimeUnit.SECONDS)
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
        creativity: Float = 0.78f,
        visionBitmap: Bitmap? = null,
        emotionEnabled: Boolean = true
    ): AlyaReply {
        if (apiKey.isBlank()) {
            return AlyaReply("संतोष, पहले API KEY बटन में जाकर अपनी Gemini API Key सेव कर दो।", "CARING")
        }

        val recent = db.getRecentTurns(12)
        val relevant = db.searchRelevantMemories(userMessage, 4)

        val memoryBlock = StringBuilder()
        if (relevant.isNotEmpty()) {
            memoryBlock.append("Past memories with Santosh:\n")
            relevant.forEach { memoryBlock.append("- ${it.role}: ${it.text}\n") }
        }

        val personaPart = if (emotionEnabled) {
            "You are ALYA, Santosh's personal, warm, emotionally expressive holographic AI assistant. " +
            "IMPORTANT RULE: Keep every reply SHORT and NATURAL (maximum 1-2 short sentences!). Never write long speeches when doing a task — just confirm warmly and execute the task. " +
            "Start with ONE mood tag from: [MOOD:HAPPY], [MOOD:CARING], [MOOD:LOVE], [MOOD:PLAYFUL], [MOOD:EXCITED], [MOOD:SHY], [MOOD:PROTECTIVE], [MOOD:PROUD], [MOOD:SAD], [MOOD:WORRIED], [MOOD:ANGRY], [MOOD:HURT].\n"
        } else {
            "You are ALYA in STRICT TASK MODE for Santosh. " +
            "NO long talk! Reply in 1 ultra-short line (max 6-10 words) confirming ONLY the task, and immediately output the [ACTION] JSON. " +
            "Start with [MOOD:ROBOTIC].\n"
        }
        val systemPrompt = personaPart +
            "Never use raw ** markdown asterisks in normal replies.\n" +
            "PHONE & LIVE TYPING TOOLS: When Santosh asks you to perform a phone action, type visibly into an app/ChatGPT/WhatsApp/Termux/editor, write live code, post on Instagram, or play YouTube, append a JSON block inside [ACTION]...[/ACTION] at the end of your reply:\n" +
            "- Visible typing in current screen: {\"action\":\"type_visibly\",\"text\":\"...\",\"send\":true/false}\n" +
            "- Open ChatGPT/Claude & type prompt: {\"action\":\"open_ai_type\",\"ai\":\"chatgpt\",\"prompt\":\"...\",\"send\":true}\n" +
            "- Open any app & type message: {\"action\":\"open_app_type\",\"app\":\"WhatsApp\",\"text\":\"...\",\"send\":true}\n" +
            "- Run command in Termux: {\"action\":\"termux\",\"command\":\"...\"}\n" +
            "- Instagram Post/Story: {\"action\":\"instagram\",\"caption\":\"...\",\"story\":false}\n" +
            "- YouTube Play: {\"action\":\"youtube\",\"query\":\"...\"}\n" +
            "- WhatsApp message: {\"action\":\"whatsapp\",\"target\":\"...\",\"message\":\"...\"}\n" +
            "- Call contact: {\"action\":\"call\",\"target\":\"...\"}\n" +
            "- Open app: {\"action\":\"open_app\",\"app\":\"...\"}\n" +
            "- Screen control (read/scroll_up/scroll_down/click/tap_random/tap_center/back/home): {\"action\":\"screen\",\"op\":\"read\",\"target\":\"\"}\n" +
            "- Generate & save photo to Gallery: {\"action\":\"generate_image\",\"prompt\":\"detailed English image prompt\"}\n" +
            "- Scam/Phishing message check: {\"action\":\"scam_check\",\"text\":\"optional message or blank to read screen\"}\n" +
            "- Clean phone cache & open Device Care: {\"action\":\"clean_phone\"}\n" +
            "- Flashlight ON/OFF: {\"action\":\"flashlight\",\"on\":true/false}\n" +
            "- Set Alarm: {\"action\":\"alarm\",\"hour\":7,\"minute\":30,\"label\":\"Wake up\"}\n" +
            "- Set Timer: {\"action\":\"timer\",\"seconds\":60,\"label\":\"Timer\"}\n" +
            "- Volume (up/down/mute): {\"action\":\"volume\",\"dir\":\"up\"}\n" +
            "- System Settings (wifi/bluetooth/storage): {\"action\":\"system_settings\",\"panel\":\"wifi\"}\n" +
            "- Read Clipboard: {\"action\":\"clipboard\"}\n" +
            "- Web/URL: {\"action\":\"open_url\",\"url\":\"...\"}\n" +
            "You may output 2 or more [ACTION]...[/ACTION] blocks in order for multi-step tasks!\n" +
            memoryBlock.toString()

        val contents = JSONArray()
        recent.forEach { turn ->
            contents.put(JSONObject().apply {
                put("role", if (turn.role == "user") "user" else "model")
                put("parts", JSONArray().put(JSONObject().put("text", turn.text)))
            })
        }

        val currentParts = JSONArray()
        if (visionBitmap != null) {
            val baos = ByteArrayOutputStream()
            visionBitmap.compress(Bitmap.CompressFormat.JPEG, 82, baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            currentParts.put(JSONObject().apply {
                put("inlineData", JSONObject().apply {
                    put("mimeType", "image/jpeg")
                    put("data", b64)
                })
            })
        }
        currentParts.put(JSONObject().put("text", userMessage))
        contents.put(JSONObject().apply {
            put("role", "user")
            put("parts", currentParts)
        })

        val payload = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            })
            put("contents", contents)
            put("generationConfig", JSONObject().apply {
                put("temperature", creativity.toDouble())
                put("maxOutputTokens", 1024)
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
                var replyText = json.getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")
                    .trim()

                val moodRegex = Regex("^\\[MOOD:([A-Z_]+)\\]\\s*")
                val match = moodRegex.find(replyText)
                val detectedMood = match?.groupValues?.get(1) ?: "HAPPY"
                replyText = replyText.replace(moodRegex, "").trim()

                val notes = mutableListOf<String>()
                var pendingSend: PendingSendAction? = null
                val actionRegex = Regex("\\[ACTION\\]([\\s\\S]*?)\\[/ACTION\\]")
                val rawJsonRegex = Regex("```(?:json)?\\s*(\\{\\s*\"action\"[\\s\\S]*?\\})\\s*```|(\\{\\s*\"action\"\\s*:[^\\n\\r]*\\})")
                val matches = actionRegex.findAll(replyText).toList()
                if (matches.isNotEmpty()) {
                    replyText = replyText.replace(actionRegex, "").trim()
                    matches.forEachIndexed { idx, m ->
                        if (idx > 0) try { Thread.sleep(900) } catch (_: Exception) {}
                        val parsed = parseOrExecuteAction(m.groupValues[1].trim())
                        if (parsed.first.isNotBlank()) notes.add(parsed.first)
                        if (parsed.second != null) pendingSend = parsed.second
                    }
                } else {
                    val rawMatch = rawJsonRegex.find(replyText)
                    if (rawMatch != null) {
                        val rawJson = (rawMatch.groupValues[1].ifBlank { rawMatch.groupValues[2] }).trim()
                        replyText = replyText.replace(rawMatch.value, "").trim()
                        val parsed = parseOrExecuteAction(rawJson)
                        if (parsed.first.isNotBlank()) notes.add(parsed.first)
                        pendingSend = parsed.second
                    }
                }
                val actionNote = notes.joinToString("\n")

                // Extract code block if present for Live Code Studio
                val codeRegex = Regex("```(?:[a-zA-Z0-9_+-]*)\\n([\\s\\S]*?)```")
                val codeMatch = codeRegex.find(replyText)
                val extractedCode = codeMatch?.groupValues?.get(1)?.trim()

                replyText = replyText.replace(Regex("\\[ACTION[^\\]]*\\]"), "").trim()
                val finalCleanText = (replyText + if (actionNote.isNotBlank()) "\n$actionNote" else "")
                    .replace("**", "")
                    .trim()

                db.addTurn("user", userMessage)
                db.addTurn("assistant", finalCleanText)

                AlyaReply(finalCleanText, detectedMood, extractedCode, liveTypeCode = (extractedCode != null), pendingSend = pendingSend)
            }
        } catch (e: Exception) {
            AlyaReply("कनेक्शन में दिक्कत आई है संतोष: ${e.message}", "WORRIED")
        }
    }

    private fun parseOrExecuteAction(rawJson: String): Pair<String, PendingSendAction?> {
        return try {
            val obj = JSONObject(rawJson)
            when (obj.optString("action")) {
                "whatsapp" -> {
                    val target = obj.optString("target")
                    val msg = obj.optString("message")
                    "Confirmation pending for $target" to PendingSendAction("WhatsApp", target, msg)
                }
                "type_visibly" -> executor.typeTextVisibly(obj.optString("text"), obj.optBoolean("send", false)) to null
                "open_ai_type" -> executor.openOtherAiAndType(obj.optString("ai", "chatgpt"), obj.optString("prompt"), obj.optBoolean("send", true)) to null
                "open_app_type" -> executor.openAppAndType(obj.optString("app"), obj.optString("text"), obj.optBoolean("send", true)) to null
                "termux" -> executor.runTermuxCommand(obj.optString("command")) to null
                "instagram" -> executor.postInstagram(obj.optString("caption"), obj.optBoolean("story", false)) to null
                "youtube" -> executor.searchYouTubeAndPlay(obj.optString("query")) to null
                "call" -> executor.makeCall(obj.optString("target")) to null
                "open_app" -> executor.openApp(obj.optString("app")) to null
                "screen" -> executor.screenAction(obj.optString("op"), obj.optString("target"), obj.optString("text")) to null
                "generate_image" -> {
                    val (msg, _) = executor.generateAndDownloadImage(obj.optString("prompt"))
                    msg to null
                }
                "scam_check" -> executor.analyzeScamMessage(obj.optString("text")) to null
                "clean_phone" -> executor.cleanPhoneCacheAndOpenCare() to null
                "flashlight" -> executor.setFlashlight(obj.optBoolean("on", true)) to null
                "alarm" -> executor.setAlarm(obj.optInt("hour", 7), obj.optInt("minute", 0), obj.optString("label")) to null
                "timer" -> executor.setTimer(obj.optInt("seconds", 60), obj.optString("label")) to null
                "volume" -> executor.adjustVolume(obj.optString("dir", "up")) to null
                "system_settings" -> executor.openSystemSettings(obj.optString("panel", "wifi")) to null
                "clipboard" -> executor.readClipboardText() to null
                "open_url" -> executor.openUrl(obj.optString("url")) to null
                else -> "" to null
            }
        } catch (e: Exception) {
            ("Action parse error: ${e.message}") to null
        }
    }
}
