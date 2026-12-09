package com.santosh.jarvis

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.telephony.SmsManager
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class PhoneActionExecutor(private val context: Context) {

    private val prefs = context.getSharedPreferences("jarvis_prefs", Context.MODE_PRIVATE)
    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
    var torchOn: Boolean = false
        private set

    fun logActivity(entry: String) {
        val arr = JSONArray(prefs.getString("activity_log", "[]") ?: "[]")
        val ts = SimpleDateFormat("dd MMM hh:mm a", Locale.getDefault()).format(Date())
        arr.put("$ts - $entry")
        val trimmed = JSONArray()
        val start = maxOf(0, arr.length() - 200)
        for (i in start until arr.length()) trimmed.put(arr.getString(i))
        prefs.edit().putString("activity_log", trimmed.toString()).apply()
    }

    fun getActivityLogSummary(): String {
        val arr = JSONArray(prefs.getString("activity_log", "[]") ?: "[]")
        if (arr.length() == 0) return "अभी तक कोई ऑटो-कार्य लॉग नहीं है।"
        val sb = StringBuilder()
        val start = maxOf(0, arr.length() - 25)
        for (i in arr.length() - 1 downTo start) {
            sb.append(arr.getString(i)).append("\n")
        }
        return sb.toString().trim()
    }

    fun clearActivityLog() {
        prefs.edit().remove("activity_log").apply()
    }

    fun saveMemory(key: String, value: String): JSONObject {
        val mem = JSONObject(prefs.getString("memories", "{}") ?: "{}")
        mem.put(key, value)
        prefs.edit().putString("memories", mem.toString()).apply()
        logActivity("याद रखा: $key")
        return JSONObject().put("saved", true).put("key", key)
    }

    fun getMemorySummary(): String = prefs.getString("memories", "{}") ?: "{}"

    fun clearMemories() {
        prefs.edit().remove("memories").apply()
    }

    fun getWeather(city: String): JSONObject {
        return try {
            val cleanCity = city.ifBlank { "Lucknow" }
            val req = Request.Builder().url("https://wttr.in/" + Uri.encode(cleanCity) + "?format=j1").build()
            http.newCall(req).execute().use { resp ->
                val root = JSONObject(resp.body?.string() ?: "{}")
                val cur = root.getJSONArray("current_condition").getJSONObject(0)
                val tempC = cur.optString("temp_C")
                val feelsC = cur.optString("FeelsLikeC")
                val hum = cur.optString("humidity")
                val desc = cur.getJSONArray("weatherDesc").getJSONObject(0).optString("value")
                logActivity("मौसम देखा: $cleanCity ($tempC°C)")
                JSONObject().put("city", cleanCity).put("temp_c", tempC).put("feels_like_c", feelsC).put("humidity", hum).put("condition", desc)
            }
        } catch (e: Exception) {
            JSONObject().put("status", "error").put("message", e.message)
        }
    }

    fun openOtherAi(target: String, prompt: String): JSONObject {
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        if (prompt.isNotBlank()) {
            cb.setPrimaryClip(ClipData.newPlainText("Alya AI Prompt", prompt))
        }
        val url = when (target.lowercase()) {
            "chatgpt" -> "https://chatgpt.com/"
            "claude" -> "https://claude.ai/"
            "perplexity" -> "https://www.perplexity.ai/?q=" + Uri.encode(prompt)
            "image", "photo" -> "https://gemini.google.com/app"
            else -> "https://gemini.google.com/app"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
        context.startActivity(intent)
        logActivity("Multi-AI खोला: $target")
        return JSONObject().put("status", "opened_ai").put("target", target).put("prompt_copied", prompt.isNotBlank())
    }

    fun findContact(query: String): JSONObject {
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return JSONObject().put("status", "contacts_permission_missing")

        val results = JSONArray()
        val cursor = context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("%$query%"),
            null
        )
        cursor?.use {
            while (it.moveToNext() && results.length() < 5) {
                val name = it.getString(0) ?: ""
                val num = it.getString(1) ?: ""
                results.put(JSONObject().put("name", name).put("number", num))
            }
        }
        return JSONObject().put("matches", results)
    }

    fun getDeviceStatus(): JSONObject {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val charging = bm.isCharging
        val now = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
        return JSONObject()
            .put("battery_percent", level)
            .put("is_charging", charging)
            .put("torch_on", torchOn)
            .put("accessibility_enabled", JarvisAccessibilityService.instance != null)
            .put("current_time", now)
    }

    fun toggleFlashlight(turnOn: Boolean): JSONObject {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val camId = cm.cameraIdList.firstOrNull() ?: return JSONObject().put("status", "no_camera")
            cm.setTorchMode(camId, turnOn)
            torchOn = turnOn
            logActivity("टॉर्च: ${if (turnOn) "ON" else "OFF"}")
            JSONObject().put("status", if (turnOn) "flashlight_on" else "flashlight_off")
        } catch (e: Exception) {
            JSONObject().put("status", "error").put("message", e.message)
        }
    }

    fun adjustVolume(action: String): JSONObject {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        when (action.lowercase()) {
            "up" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            "down" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            "mute" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
            "unmute" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI)
            "max" -> {
                val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                am.setStreamVolume(AudioManager.STREAM_MUSIC, maxVol, AudioManager.FLAG_SHOW_UI)
            }
        }
        return JSONObject().put("status", "volume_updated").put("level", am.getStreamVolume(AudioManager.STREAM_MUSIC))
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
        return JSONObject().put("status", "media_controlled").put("action", action)
    }

    fun openCamera(): JSONObject {
        val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
        context.startActivity(intent)
        return JSONObject().put("status", "camera_opened")
    }

    fun openSystemSettings(section: String): JSONObject {
        val act = when (section.lowercase()) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "battery" -> Intent.ACTION_POWER_USAGE_SUMMARY
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(act).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
        context.startActivity(intent)
        return JSONObject().put("status", "opened_settings").put("section", section)
    }

    fun makeCall(number: String): JSONObject {
        val clean = number.trim()
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        val intent = Intent(if (hasPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL).apply {
            data = Uri.parse("tel:$clean")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
        logActivity("कॉल किया: $clean")
        return JSONObject().put("status", "calling").put("number", clean)
    }

    fun sendSms(number: String, message: String): JSONObject {
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            SmsManager.getDefault().sendTextMessage(number, null, message, null, null)
            logActivity("SMS भेजा: $number")
            return JSONObject().put("status", "sent").put("to", number)
        }
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).apply {
            putExtra("sms_body", message)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
        logActivity("SMS ऐप खोला: $number")
        return JSONObject().put("status", "opened_sms_app").put("to", number)
    }

    fun sendWhatsApp(number: String, message: String): JSONObject {
        val digits = number.filter { it.isDigit() }
        val url = "https://wa.me/$digits?text=" + Uri.encode(message)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
        context.startActivity(intent)
        logActivity("WhatsApp खोला: $digits")
        return JSONObject().put("status", "opened_whatsapp").put("to", digits)
    }

    fun searchYouTube(query: String): JSONObject {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(query))).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
        logActivity("YouTube सर्च: $query")
        return JSONObject().put("status", "searched_youtube").put("query", query)
    }

    fun webSearch(query: String): JSONObject {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query))).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
        return JSONObject().put("status", "searched_web").put("query", query)
    }

    fun shopSearch(platform: String, item: String): JSONObject {
        val q = Uri.encode(item)
        val url = when (platform.lowercase()) {
            "amazon" -> "https://www.amazon.in/s?k=$q"
            "meesho" -> "https://www.meesho.com/search?q=$q"
            "zomato" -> "https://www.zomato.com/search?q=$q"
            else -> "https://www.flipkart.com/search?q=$q"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
        context.startActivity(intent)
        logActivity("Shopping ($platform): $item")
        return JSONObject().put("status", "opened_shopping").put("platform", platform).put("item", item)
    }

    fun openUrl(url: String): JSONObject {
        val clean = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(clean)).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
        context.startActivity(intent)
        return JSONObject().put("status", "opened_url").put("url", clean)
    }

    fun openMaps(place: String): JSONObject {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(place))).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
        return JSONObject().put("status", "opened_maps").put("place", place)
    }

    fun setAlarm(hour: Int, minute: Int, label: String): JSONObject {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
        logActivity("अलार्म सेट: $hour:$minute")
        return JSONObject().put("status", "alarm_set").put("hour", hour).put("minute", minute)
    }

    fun setTimer(seconds: Int, message: String): JSONObject {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, message)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
        return JSONObject().put("status", "timer_set").put("seconds", seconds)
    }

    fun listInstalledApps(): JSONObject {
        val pm = context.packageManager
        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        val names = JSONArray()
        for (app in apps) {
            if (pm.getLaunchIntentForPackage(app.packageName) != null) {
                names.put(pm.getApplicationLabel(app).toString())
                if (names.length() >= 45) break
            }
        }
        return JSONObject().put("apps", names)
    }

    fun openApp(appName: String): JSONObject {
        val pm = context.packageManager
        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        val target = appName.lowercase().trim()
        for (app in apps) {
            val label = pm.getApplicationLabel(app).toString().lowercase()
            if (label.contains(target) || app.packageName.lowercase().contains(target)) {
                val launch = pm.getLaunchIntentForPackage(app.packageName)
                if (launch != null) {
                    launch.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    context.startActivity(launch)
                    logActivity("ऐप खोला: $label")
                    return JSONObject().put("status", "opened").put("app", label)
                }
            }
        }
        return JSONObject().put("status", "not_found").put("app", appName)
    }

    fun screenAction(action: String, text: String = ""): JSONObject {
        val svc = JarvisAccessibilityService.instance
            ?: return JSONObject().put("status", "accessibility_disabled")
        logActivity("स्क्रीन कार्य: $action $text".trim())
        return when (action.lowercase()) {
            "home" -> JSONObject().put("status", if (svc.goHome()) "success" else "failed")
            "back" -> JSONObject().put("status", if (svc.goBack()) "success" else "failed")
            "notifications" -> JSONObject().put("status", if (svc.openNotifications()) "success" else "failed")
            "quick_settings" -> JSONObject().put("status", if (svc.openQuickSettings()) "success" else "failed")
            "click" -> JSONObject().put("status", if (svc.clickByText(text)) "success" else "not_found")
            "type" -> JSONObject().put("status", if (svc.typeText(text)) "success" else "failed")
            "type_and_send" -> JSONObject().put("status", if (svc.typeAndSend(text)) "sent" else "typed_but_send_not_found")
            "scroll_down" -> JSONObject().put("status", if (svc.scrollScreen(true)) "success" else "failed")
            "scroll_up" -> JSONObject().put("status", if (svc.scrollScreen(false)) "success" else "failed")
            "read_screen" -> JSONObject().put("status", "ok").put("screen_text", svc.readScreenText())
            else -> JSONObject().put("status", "unknown_action")
        }
    }
}
