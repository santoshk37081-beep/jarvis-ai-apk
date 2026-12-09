package com.santosh.jarvis

import android.Manifest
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
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PhoneActionExecutor(private val context: Context) {

    private val prefs = context.getSharedPreferences("jarvis_prefs", Context.MODE_PRIVATE)
    var torchOn: Boolean = false
        private set

    fun saveMemory(key: String, value: String): JSONObject {
        val mem = JSONObject(prefs.getString("memories", "{}") ?: "{}")
        mem.put(key, value)
        prefs.edit().putString("memories", mem.toString()).apply()
        return JSONObject().put("saved", true).put("key", key)
    }

    fun getMemorySummary(): String = prefs.getString("memories", "{}") ?: "{}"

    fun clearMemories() {
        prefs.edit().remove("memories").apply()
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
        val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        return JSONObject().put("status", "volume_updated").put("level", current)
    }

    fun openCamera(): JSONObject {
        val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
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
        return JSONObject().put("status", "calling").put("number", clean)
    }

    fun sendSms(number: String, message: String): JSONObject {
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            SmsManager.getDefault().sendTextMessage(number, null, message, null, null)
            return JSONObject().put("status", "sent").put("to", number)
        }
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).apply {
            putExtra("sms_body", message)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
        return JSONObject().put("status", "opened_sms_app").put("to", number)
    }

    fun sendWhatsApp(number: String, message: String): JSONObject {
        val digits = number.filter { it.isDigit() }
        val url = "https://wa.me/$digits?text=" + Uri.encode(message)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
        return JSONObject().put("status", "opened_whatsapp").put("to", digits)
    }

    fun searchYouTube(query: String): JSONObject {
        val url = "https://www.youtube.com/results?search_query=" + Uri.encode(query)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
        return JSONObject().put("status", "searched_youtube").put("query", query)
    }

    fun webSearch(query: String): JSONObject {
        val url = "https://www.google.com/search?q=" + Uri.encode(query)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
        return JSONObject().put("status", "searched_web").put("query", query)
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
                    return JSONObject().put("status", "opened").put("app", label)
                }
            }
        }
        return JSONObject().put("status", "not_found").put("app", appName)
    }

    fun screenAction(action: String, text: String = ""): JSONObject {
        val svc = JarvisAccessibilityService.instance
            ?: return JSONObject().put("status", "accessibility_disabled")
        return when (action.lowercase()) {
            "home" -> JSONObject().put("status", if (svc.goHome()) "success" else "failed")
            "back" -> JSONObject().put("status", if (svc.goBack()) "success" else "failed")
            "notifications" -> JSONObject().put("status", if (svc.openNotifications()) "success" else "failed")
            "quick_settings" -> JSONObject().put("status", if (svc.openQuickSettings()) "success" else "failed")
            "click" -> JSONObject().put("status", if (svc.clickByText(text)) "success" else "not_found")
            "type" -> JSONObject().put("status", if (svc.typeText(text)) "success" else "failed")
            "scroll_down" -> JSONObject().put("status", if (svc.scrollScreen(true)) "success" else "failed")
            "scroll_up" -> JSONObject().put("status", if (svc.scrollScreen(false)) "success" else "failed")
            "read_screen" -> JSONObject().put("status", "ok").put("screen_text", svc.readScreenText())
            else -> JSONObject().put("status", "unknown_action")
        }
    }
}
