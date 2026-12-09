package com.santosh.jarvis

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import org.json.JSONObject

class PhoneActionExecutor(private val context: Context) {

    private val prefs = context.getSharedPreferences("jarvis_prefs", Context.MODE_PRIVATE)

    fun saveMemory(key: String, value: String): JSONObject {
        val mem = JSONObject(prefs.getString("memories", "{}") ?: "{}")
        mem.put(key, value)
        prefs.edit().putString("memories", mem.toString()).apply()
        return JSONObject().put("saved", true).put("key", key)
    }

    fun getMemorySummary(): String {
        return prefs.getString("memories", "{}") ?: "{}"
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
        val ok = when (action.lowercase()) {
            "home" -> svc.goHome()
            "back" -> svc.goBack()
            "notifications" -> svc.openNotifications()
            "click" -> svc.clickByText(text)
            else -> false
        }
        return JSONObject().put("status", if (ok) "success" else "failed")
    }
}
