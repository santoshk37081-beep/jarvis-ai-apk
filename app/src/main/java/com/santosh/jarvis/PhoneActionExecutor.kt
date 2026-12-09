package com.santosh.jarvis

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import org.json.JSONObject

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

    fun getBatteryInfo(): JSONObject {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val charging = bm.isCharging
        return JSONObject().put("battery_percent", level).put("is_charging", charging)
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

    fun openMaps(place: String): JSONObject {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(place))).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
        return JSONObject().put("status", "opened_maps").put("place", place)
    }

    fun webSearch(query: String): JSONObject {
        val url = "https://www.google.com/search?q=" + Uri.encode(query)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
        return JSONObject().put("status", "searched_web").put("query", query)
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

    fun openApp(appName: String): JSONObject {
        val pm = context.packageManager
        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        val target = appName.lowercase()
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
