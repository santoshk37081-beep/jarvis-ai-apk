package com.santosh.jarvis

import android.app.SearchManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.BatteryManager
import android.os.Environment
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PhoneActionExecutor(private val context: Context) {

    var torchOn = false
        private set
    var lastGeneratedImagePath: String? = null
        private set

    private val prefs = context.getSharedPreferences("jarvis_prefs", Context.MODE_PRIVATE)

    fun logActivity(entry: String) {
        val ts = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
        val arr = try { JSONArray(prefs.getString("activity_log", "[]")) } catch (_: Exception) { JSONArray() }
        arr.put("[$ts] $entry")
        val trimmed = JSONArray()
        val start = kotlin.math.max(0, arr.length() - 40)
        for (i in start until arr.length()) trimmed.put(arr.get(i))
        prefs.edit().putString("activity_log", trimmed.toString()).apply()
    }

    fun getActivityLogSummary(): String {
        val arr = try { JSONArray(prefs.getString("activity_log", "[]")) } catch (_: Exception) { JSONArray() }
        if (arr.length() == 0) return "No recent phone actions logged yet."
        val sb = StringBuilder()
        for (i in arr.length() - 1 downTo 0) sb.append(arr.getString(i)).append("\n")
        return sb.toString().trim()
    }

    fun clearActivityLog() { prefs.edit().remove("activity_log").apply() }

    fun saveMemory(key: String, value: String): JSONObject {
        val map = try { JSONObject(prefs.getString("memories", "{}")) } catch (_: Exception) { JSONObject() }
        map.put(key, value)
        prefs.edit().putString("memories", map.toString()).apply()
        logActivity("Remembered: $key")
        return JSONObject().put("status", "saved").put("key", key)
    }

    fun getMemorySummary(): String = prefs.getString("memories", "{}") ?: "{}"
    fun clearMemories() { prefs.edit().remove("memories").apply() }

    fun generateAndDownloadImage(prompt: String): JSONObject {
        return try {
            val encoded = URLEncoder.encode(prompt, "UTF-8")
            val url = URL("https://image.pollinations.ai/prompt/$encoded?width=768&height=768&nologo=true")
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 25000
            conn.readTimeout = 45000
            conn.setRequestProperty("User-Agent", "ALYA-AI-Android/11.0")
            if (conn.responseCode !in 200..299) {
                return JSONObject().put("status", "error").put("message", "Image server returned ${conn.responseCode}")
            }
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "ALYA_AI")
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, "alya_${System.currentTimeMillis()}.jpg")
            conn.inputStream.use { inp ->
                FileOutputStream(outFile).use { out -> inp.copyTo(out) }
            }
            MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf("image/jpeg"), null)
            lastGeneratedImagePath = outFile.absolutePath
            logActivity("Generated & downloaded image: ${outFile.name}")
            JSONObject().put("status", "success").put("image_path", outFile.absolutePath).put("filename", outFile.name)
        } catch (e: Exception) {
            JSONObject().put("status", "error").put("message", e.message ?: "Failed to generate image")
        }
    }

    fun runTermuxCommand(command: String): JSONObject {
        return try {
            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cb.setPrimaryClip(ClipData.newPlainText("Termux Command", command))
            val intent = Intent("com.termux.RUN_COMMAND").apply {
                setClassName("com.termux", "com.termux.app.RunCommandService")
                putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash")
                putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-lc", command))
                putExtra("com.termux.RUN_COMMAND_WORKDIR", "/data/data/com.termux/files/home/jarvis_android_app")
                putExtra("com.termux.RUN_COMMAND_BACKGROUND", false)
            }
            try { context.startService(intent) } catch (_: Exception) { openApp("Termux") }
            logActivity("Termux command: $command")
            JSONObject().put("status", "sent_to_termux").put("command", command)
        } catch (e: Exception) {
            JSONObject().put("status", "error").put("message", e.message)
        }
    }

    fun getWeather(city: String): JSONObject {
        return try {
            val q = URLEncoder.encode(city.ifBlank { "Lucknow" }, "UTF-8")
            val conn = URL("https://wttr.in/$q?format=3").openConnection() as HttpURLConnection
            conn.connectTimeout = 8000; conn.readTimeout = 8000
            conn.setRequestProperty("User-Agent", "curl/7.81.0")
            val text = conn.inputStream.bufferedReader().readText().trim()
            logActivity("Checked weather: $text")
            JSONObject().put("status", "success").put("weather", text)
        } catch (e: Exception) {
            JSONObject().put("status", "error").put("message", "Could not fetch weather")
        }
    }

    fun shopSearch(platform: String, item: String): JSONObject {
        val q = URLEncoder.encode(item, "UTF-8")
        val url = when (platform.lowercase()) {
            "amazon" -> "https://www.amazon.in/s?k=$q"
            "meesho" -> "https://www.meesho.com/search?q=$q"
            "zomato" -> "https://www.zomato.com/search?q=$q"
            else -> "https://www.flipkart.com/search?q=$q"
        }
        openUrl(url)
        logActivity("Shopping on $platform: $item")
        return JSONObject().put("status", "opened").put("platform", platform).put("item", item)
    }

    fun postInstagram(type: String, englishCaption: String): JSONObject {
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText("Instagram Caption", englishCaption))
        val opened = openApp("Instagram")
        Thread {
            try { Thread.sleep(1800) } catch (_: Exception) {}
            val svc = JarvisAccessibilityService.instance
            if (svc != null) {
                if (type.lowercase().contains("story")) svc.clickByText("Your story") else svc.clickByText("Create")
                try { Thread.sleep(1200) } catch (_: Exception) {}
                svc.typeText(englishCaption)
            }
        }.start()
        logActivity("Instagram $type prepared with English caption")
        return JSONObject().put("status", "opened_instagram").put("caption_copied", true).put("open_result", opened)
    }

    fun openOtherAi(target: String, prompt: String): JSONObject {
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText("AI Prompt", prompt))
        val pkg = when (target.lowercase()) {
            "chatgpt" -> "com.openai.chatgpt"
            "claude" -> "com.anthropic.claude"
            "perplexity" -> "ai.perplexity.app.android"
            else -> "com.google.android.apps.bard"
        }
        val launch = context.packageManager.getLaunchIntentForPackage(pkg)
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            if (prompt.isNotBlank()) {
                Thread {
                    try { Thread.sleep(1900) } catch (_: Exception) {}
                    JarvisAccessibilityService.instance?.typeAndSend(prompt)
                }.start()
            }
        } else openUrl("https://gemini.google.com/")
        logActivity("Sent prompt to $target")
        return JSONObject().put("status", "opened").put("target", target).put("prompt_typed", prompt.isNotBlank())
    }

    fun findContact(query: String): JSONObject {
        val results = JSONArray()
        val cursor = context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?", arrayOf("%$query%"), null
        )
        cursor?.use {
            while (it.moveToNext() && results.length() < 5) {
                results.put(JSONObject().put("name", it.getString(0)).put("number", it.getString(1)))
            }
        }
        return JSONObject().put("matches", results)
    }

    fun getDeviceStatus(): JSONObject {
        val bm = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = bm?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = bm?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else 0
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val vol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        return JSONObject().put("battery_percent", pct).put("media_volume", "$vol/$maxVol").put("accessibility_on", JarvisAccessibilityService.instance != null)
    }

    fun toggleFlashlight(turnOn: Boolean): JSONObject {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val camId = cm.cameraIdList.firstOrNull() ?: return JSONObject().put("status", "error")
            cm.setTorchMode(camId, turnOn)
            torchOn = turnOn
            logActivity("Flashlight ${if (turnOn) "ON" else "OFF"}")
            JSONObject().put("status", "success").put("torch", turnOn)
        } catch (e: Exception) { JSONObject().put("status", "error") }
    }

    fun adjustVolume(action: String): JSONObject {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        when (action.lowercase()) {
            "up" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            "down" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            "mute" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
            "unmute" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI)
            "max" -> am.setStreamVolume(AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), AudioManager.FLAG_SHOW_UI)
        }
        return JSONObject().put("status", "done").put("action", action)
    }

    fun controlMedia(action: String): JSONObject {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val keyCode = when (action.lowercase()) {
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        return JSONObject().put("status", "sent").put("action", action)
    }

    fun openCamera(): JSONObject {
        context.startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return JSONObject().put("status", "opened")
    }

    fun openSystemSettings(section: String): JSONObject {
        val action = when (section.lowercase()) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "keyboard" -> Settings.ACTION_INPUT_METHOD_SETTINGS
            "overlay" -> Settings.ACTION_MANAGE_OVERLAY_PERMISSION
            else -> Settings.ACTION_SETTINGS
        }
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return JSONObject().put("status", "opened").put("section", section)
    }

    fun makeCall(number: String): JSONObject {
        context.startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        logActivity("Called $number")
        return JSONObject().put("status", "calling").put("number", number)
    }

    fun sendSms(number: String, message: String): JSONObject {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).apply {
            putExtra("sms_body", message); addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return JSONObject().put("status", "opened_sms")
    }

    fun sendWhatsApp(number: String, message: String): JSONObject {
        val clean = number.replace(Regex("[^0-9+]"), "")
        val url = "https://wa.me/${clean.removePrefix("+")}?text=${URLEncoder.encode(message, "UTF-8")}"
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        logActivity("WhatsApp to $clean")
        return JSONObject().put("status", "opened_whatsapp")
    }

    fun searchYouTube(query: String): JSONObject {
        // Use search intent + auto-tap first video so song actually plays!
        val intent = Intent(Intent.ACTION_SEARCH).apply {
            setPackage("com.google.android.youtube")
            putExtra(SearchManager.QUERY, query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
            Thread {
                try { Thread.sleep(2100) } catch (_: Exception) {}
                JarvisAccessibilityService.instance?.clickFirstYouTubeResult()
            }.start()
        } catch (_: Exception) {
            openUrl("https://www.youtube.com/results?search_query=${URLEncoder.encode(query, "UTF-8")}")
        }
        logActivity("Playing YouTube: $query")
        return JSONObject().put("status", "playing_youtube").put("query", query)
    }

    fun webSearch(query: String): JSONObject {
        openUrl("https://www.google.com/search?q=${URLEncoder.encode(query, "UTF-8")}")
        return JSONObject().put("status", "opened").put("query", query)
    }

    fun openUrl(url: String): JSONObject {
        val u = if (url.startsWith("http")) url else "https://$url"
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return JSONObject().put("status", "opened").put("url", u)
    }

    fun openMaps(place: String): JSONObject {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${URLEncoder.encode(place, "UTF-8")}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return JSONObject().put("status", "opened").put("place", place)
    }

    fun setAlarm(hour: Int, minute: Int, label: String): JSONObject {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour); putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label); addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return JSONObject().put("status", "alarm_set")
    }

    fun setTimer(seconds: Int, message: String): JSONObject {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds); putExtra(AlarmClock.EXTRA_MESSAGE, message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return JSONObject().put("status", "timer_set")
    }

    fun listInstalledApps(): JSONObject {
        val pm = context.packageManager
        val names = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
            .map { pm.getApplicationLabel(it).toString() }.distinct().sorted().take(80)
        return JSONObject().put("apps", JSONArray(names))
    }

    fun openApp(appName: String): JSONObject {
        val pm = context.packageManager
        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        for (app in apps) {
            val label = pm.getApplicationLabel(app).toString()
            if (label.equals(appName, true) || label.lowercase().contains(appName.lowercase())) {
                val launch = pm.getLaunchIntentForPackage(app.packageName)
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launch)
                    return JSONObject().put("status", "opened").put("app", label)
                }
            }
        }
        return JSONObject().put("status", "not_found")
    }

    fun screenAction(action: String, text: String = ""): JSONObject {
        val svc = JarvisAccessibilityService.instance ?: return JSONObject().put("status", "error", ).put("message", "Accessibility OFF")
        val ok = when (action.lowercase()) {
            "home" -> svc.goHome()
            "back" -> svc.goBack()
            "notifications" -> svc.openNotifications()
            "quick_settings" -> svc.openQuickSettings()
            "click" -> svc.clickByText(text)
            "type" -> svc.typeText(text)
            "type_and_send" -> svc.typeAndSend(text)
            "scroll_down" -> svc.swipeScreen("down")
            "scroll_up" -> svc.swipeScreen("up")
            "scroll_left" -> svc.swipeScreen("left")
            "scroll_right" -> svc.swipeScreen("right")
            "read_screen" -> return JSONObject().put("status", "ok").put("screen_text", svc.readScreenText())
            else -> false
        }
        return JSONObject().put("status", if (ok) "success" else "failed").put("action", action)
    }
}
