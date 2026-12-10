package com.santosh.alya.personal

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import java.net.URLEncoder

class PhoneActionExecutor(private val context: Context) {

    fun typeTextVisibly(text: String, sendAfter: Boolean = false): String {
        val acc = JarvisAccessibilityService.instance
        if (acc != null) {
            val ok = acc.typeTextVisibly(text, sendAfter)
            if (ok) return "संतोष, मैंने स्क्रीन पर लाइव टाइप कर दिया है!"
        }
        val kbOk = AlyaKeyboardService.typeViaKeyboard(text, sendAfter)
        if (kbOk) return "संतोष, मैंने ALYA Keyboard से टाइप कर दिया है!"
        return "लाइव टाइपिंग के लिए कृपया Settings में ALYA Accessibility या ALYA Keyboard चालू करें।"
    }

    fun openAppAndType(appQuery: String, textToType: String, sendAfter: Boolean): String {
        val opened = openApp(appQuery)
        if (!opened.startsWith("Opening")) return opened
        try { Thread.sleep(2200) } catch (_: Exception) {}
        val typed = typeTextVisibly(textToType, sendAfter)
        return "$opened -> $typed"
    }

    fun openOtherAiAndType(aiName: String, prompt: String, sendAfter: Boolean): String {
        val lower = aiName.lowercase()
        val pkg = when {
            lower.contains("gemini") || lower.contains("bard") -> "com.google.android.apps.bard"
            lower.contains("chatgpt") || lower.contains("gpt") -> "com.openai.chatgpt"
            lower.contains("claude") -> "com.anthropic.claude"
            lower.contains("perplexity") -> "ai.perplexity.app.android"
            else -> "com.openai.chatgpt"
        }
        val launch = context.packageManager.getLaunchIntentForPackage(pkg)
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            if (prompt.isNotBlank()) {
                try { Thread.sleep(2600) } catch (_: Exception) {}
                val typed = typeTextVisibly(prompt, sendAfter)
                return "$aiName खोला गया और प्रॉम्प्ट लाइव टाइप किया: $typed"
            }
            return "$aiName खोल दिया संतोष!"
        }
        val url = "https://chatgpt.com/"
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "ब्राउज़र में $aiName खोल दिया।"
    }

    fun runTermuxCommand(command: String): String {
        val launch = context.packageManager.getLaunchIntentForPackage("com.termux")
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            try { Thread.sleep(1600) } catch (_: Exception) {}
            val acc = JarvisAccessibilityService.instance
            if (acc != null && command.isNotBlank()) {
                acc.typeTextVisibly(command, sendAfter = true)
                return "Termux में कमांड लाइव टाइप कर दिया: $command"
            }
            return "Termux खोल दिया संतोष!"
        }
        return "फोन में Termux ऐप नहीं मिला।"
    }

    fun postInstagram(caption: String, isStory: Boolean): String {
        val intent = context.packageManager.getLaunchIntentForPackage("com.instagram.android")
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            try { Thread.sleep(2200) } catch (_: Exception) {}
            val acc = JarvisAccessibilityService.instance
            if (acc != null) {
                if (isStory) acc.clickByText("Your story") else acc.clickByText("Create")
                if (caption.isNotBlank()) {
                    try { Thread.sleep(1000) } catch (_: Exception) {}
                    acc.typeTextVisibly(caption, sendAfter = false)
                }
            }
            return "Instagram खोला गया${if (isStory) " (Story)" else " (Post)"} — कैप्शन: $caption"
        }
        return "Instagram ऐप नहीं मिला।"
    }

    fun searchYouTubeAndPlay(query: String): String {
        val intent = Intent(Intent.ACTION_SEARCH).apply {
            setPackage("com.google.android.youtube")
            putExtra("query", query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            try { Thread.sleep(2400) } catch (_: Exception) {}
            val acc = JarvisAccessibilityService.instance
            if (acc != null) {
                val tapped = acc.clickByText(query.split(" ").firstOrNull() ?: "")
                if (!tapped) {
                    acc.clickFirstVideoCard()
                }
            }
            "YouTube पर '$query' चला दिया संतोष!"
        } catch (_: Exception) {
            val url = "https://www.youtube.com/results?search_query=${URLEncoder.encode(query, "UTF-8")}"
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "YouTube ब्राउज़र में '$query' खोल दिया।"
        }
    }

    fun sendWhatsApp(nameOrPhone: String, message: String): String {
        val phone = findContactPhone(nameOrPhone) ?: nameOrPhone.filter { it.isDigit() || it == '+' }
        if (phone.isNotBlank()) {
            val url = "https://wa.me/${phone.replace("+", "")}?text=${URLEncoder.encode(message, "UTF-8")}"
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            try { Thread.sleep(2200) } catch (_: Exception) {}
            JarvisAccessibilityService.instance?.clickSendButton()
            return "$nameOrPhone को WhatsApp मैसेज तैयार/भेज दिया।"
        }
        return openAppAndType("WhatsApp", message, true)
    }

    fun makeCall(nameOrPhone: String): String {
        val phone = findContactPhone(nameOrPhone) ?: nameOrPhone.filter { it.isDigit() || it == '+' }
        if (phone.isBlank()) return "$nameOrPhone का नंबर नहीं मिला।"
        val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$phone")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            "$nameOrPhone को कॉल लगा दी संतोष!"
        } catch (_: Exception) {
            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "$nameOrPhone का डायलर खोल दिया।"
        }
    }

    fun findContactPhone(name: String): String? {
        return try {
            val cursor: Cursor? = context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
                arrayOf("%$name%"),
                null
            )
            cursor?.use {
                if (it.moveToFirst()) return it.getString(1)
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    fun openApp(appName: String): String {
        val pm = context.packageManager
        val q = appName.trim().lowercase()
        val knownPackages = mapOf(
            "instagram" to "com.instagram.android",
            "insta" to "com.instagram.android",
            "youtube" to "com.google.android.youtube",
            "yt" to "com.google.android.youtube",
            "whatsapp" to "com.whatsapp",
            "termux" to "com.termux",
            "chatgpt" to "com.openai.chatgpt",
            "gpt" to "com.openai.chatgpt",
            "gemini" to "com.google.android.apps.bard",
            "chrome" to "com.android.chrome",
            "telegram" to "org.telegram.messenger",
            "facebook" to "com.facebook.katana",
            "snapchat" to "com.snapchat.android",
            "spotify" to "com.spotify.music",
            "play store" to "com.android.vending",
            "maps" to "com.google.android.apps.maps",
            "gmail" to "com.google.android.gm"
        )
        for ((key, pkg) in knownPackages) {
            if (q.contains(key)) {
                val direct = pm.getLaunchIntentForPackage(pkg)
                if (direct != null) {
                    direct.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(direct)
                    return "Opening $key"
                }
            }
        }
        if (q.contains("camera")) return openCameraApp()
        if (q.contains("setting")) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return "Opening Settings"
        }
        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        for (app in apps) {
            val label = pm.getApplicationLabel(app).toString().lowercase()
            if (label.contains(q)) {
                val launch = pm.getLaunchIntentForPackage(app.packageName)
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launch)
                    return "Opening $label"
                }
            }
        }
        return "$appName ऐप फोन में नहीं मिला।"
    }

    fun setAlarm(hour: Int, minute: Int, label: String): String {
        val i = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(i)
        return "अलार्म सेट कर दिया: $hour:$minute"
    }

    fun openUrl(url: String): String {
        val fixed = if (url.startsWith("http")) url else "https://www.google.com/search?q=${URLEncoder.encode(url, "UTF-8")}"
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fixed)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "खोल दिया: $fixed"
    }

    fun getDeviceStatus(): String {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val bat = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val acc = if (JarvisAccessibilityService.isConnected()) "ON" else "OFF"
        return "Battery: $bat%, Accessibility: $acc"
    }

    fun screenAction(action: String, target: String = "", text: String = ""): String {
        val acc = JarvisAccessibilityService.instance
            ?: return "कृपया पहले Accessibility में ALYA Personal को ON करें।"
        return when (action.lowercase()) {
            "read" -> acc.readScreenText()
            "scroll_up" -> { acc.scrollScreen(true); "स्क्रीन ऊपर स्क्रॉल की।" }
            "scroll_down" -> { acc.scrollScreen(false); "स्क्रीन नीचे स्क्रॉल की।" }
            "click" -> if (acc.clickByText(target)) "'$target' पर टैप कर दिया।" else "'$target' स्क्रीन पर नहीं मिला।"
            "type" -> typeTextVisibly(text, sendAfter = false)
            "type_send" -> typeTextVisibly(text, sendAfter = true)
            "back" -> { acc.goBack(); "वापस आ गई।" }
            "home" -> { acc.goHome(); "होम स्क्रीन पर आ गई।" }
            else -> "स्क्रीन एक्शन पूरा हुआ।"
        }
    }

    fun openCameraApp(): String {
        val i = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(i)
        return "कैमरा खोल दिया संतोष!"
    }

    fun generateAndDownloadImage(prompt: String): Pair<String, String?> {
        return try {
            val encoded = URLEncoder.encode(prompt, "UTF-8")
            val urlStr = "https://image.pollinations.ai/prompt/$encoded?width=1024&height=1024&nologo=true"
            val conn = java.net.URL(urlStr).openConnection() as java.net.HttpURLConnection
            conn.connectTimeout = 25000
            conn.readTimeout = 45000
            conn.instanceFollowRedirects = true
            val bytes = conn.inputStream.use { it.readBytes() }
            if (bytes.size < 1000) return "इमेज डाउनलोड नहीं हो सकी।" to null

            val fileName = "ALYA_${System.currentTimeMillis()}.jpg"
            val values = android.content.ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ALYA_AI")
                }
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            }
            val cacheFile = java.io.File(context.filesDir, fileName)
            cacheFile.writeBytes(bytes)
            if (uri != null) {
                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "image/jpeg")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                try { context.startActivity(viewIntent) } catch (_: Exception) {}
            }
            "फोटो बनकर Gallery (Pictures/ALYA_AI) में सेव हो गई!" to cacheFile.absolutePath
        } catch (e: Exception) {
            "फोटो बनाने में दिक्कत आई: ${e.message}" to null
        }
    }

    fun analyzeScamMessage(rawText: String = ""): String {
        val textToCheck = when {
            rawText.isNotBlank() -> rawText
            else -> JarvisAccessibilityService.instance?.readScreenText()?.takeIf { it.isNotBlank() }
                ?: readClipboardText(rawOnly = true)
        }
        if (textToCheck.isBlank()) {
            return "स्क्रीन या क्लिपबोर्ड पर कोई मैसेज नहीं मिला। कृपया मैसेज खोलकर फिर Scam Scan करें।"
        }
        val lower = textToCheck.lowercase()
        val redFlags = mutableListOf<String>()
        val urgentTerms = listOf("kyc", "pan card", "aadhaar", "account block", "suspended", "sim block", "electricity", "disconnect")
        val lureTerms = listOf("lottery", "kbc", "winner", "prize", "won rs", "cashback", "spin & win", "free gift", "claim now")
        val trapTerms = listOf("otp", "upi pin", "cvv", "anydesk", "teamviewer", "quicksupport", "apk", "verify now", "refund link")
        val linkTerms = listOf("bit.ly", "tinyurl", "t.co/", ".xyz", ".top", ".buzz", "http://")

        if (urgentTerms.any { lower.contains(it) }) redFlags.add("डराने/KYC या अकाउंट बंद करने की धमकी")
        if (lureTerms.any { lower.contains(it) }) redFlags.add("लॉटरी/इनाम/कैशबैक का लालच")
        if (trapTerms.any { lower.contains(it) }) redFlags.add("OTP/PIN/रिमोट ऐप या APK का खतरा")
        if (linkTerms.any { lower.contains(it) }) redFlags.add("संदिग्ध/शॉर्ट लिंक मौजूद है")

        return if (redFlags.isNotEmpty()) {
            "⚠️ सावधान संतोष! यह फर्जी या स्कैमिंग मैसेज लग रहा है!\nमुख्य खतरे:\n• ${redFlags.joinToString("\n• ")}\nकिसी भी लिंक पर क्लिक न करें और OTP/PIN न दें।"
        } else {
            "✅ स्कैन पूरा: इस टेक्स्ट में कोई बड़ा स्कैम या फ़िशिंग पैटर्न नहीं मिला।"
        }
    }

    fun cleanPhoneCacheAndOpenCare(): String {
        var freedBytes = 0L
        fun deleteDirContents(dir: java.io.File?) {
            if (dir == null || !dir.exists()) return
            dir.listFiles()?.forEach { child ->
                if (child.isDirectory) {
                    deleteDirContents(child)
                    child.delete()
                } else {
                    freedBytes += child.length()
                    child.delete()
                }
            }
        }
        try {
            deleteDirContents(context.cacheDir)
            deleteDirContents(context.externalCacheDir)
        } catch (_: Exception) {}
        val freedKb = (freedBytes / 1024L).coerceAtLeast(1L)
        try {
            val samsungCare = context.packageManager.getLaunchIntentForPackage("com.samsung.android.lool")
            if (samsungCare != null) {
                samsungCare.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(samsungCare)
            } else {
                context.startActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        } catch (_: Exception) {}
        return "ALYA कैश (${freedKb} KB) साफ कर दिया और फोन क्लीनर/स्टोरेज खोल दिया संतोष!"
    }

    fun setFlashlight(turnOn: Boolean): String {
        return try {
            val camMgr = context.getSystemService(Context.CAMERA_SERVICE) as android.hardware.camera2.CameraManager
            val camId = camMgr.cameraIdList.firstOrNull() ?: return "फ्लैशलाइट नहीं मिली।"
            camMgr.setTorchMode(camId, turnOn)
            if (turnOn) "फ्लैशलाइट चालू कर दी।" else "फ्लैशलाइट बंद कर दी।"
        } catch (e: Exception) {
            "फ्लैशलाइट कंट्रोल नहीं हो सकी: ${e.message}"
        }
    }

    fun setAlarm(hour: Int, minute: Int, label: String): String {
        return try {
            val i = Intent(android.provider.AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(android.provider.AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
                putExtra(android.provider.AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
                putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, label.ifBlank { "ALYA Alarm" })
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(i)
            "अलार्म सेट कर दिया संतोष ($hour:${minute.toString().padStart(2, '0')})।"
        } catch (e: Exception) {
            "अलार्म सेट नहीं हो सका: ${e.message}"
        }
    }

    fun setTimer(seconds: Int, label: String): String {
        return try {
            val i = Intent(android.provider.AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(android.provider.AlarmClock.EXTRA_LENGTH, seconds.coerceAtLeast(1))
                putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, label.ifBlank { "ALYA Timer" })
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(i)
            "टाइमर (${seconds}s) सेट कर दिया संतोष!"
        } catch (e: Exception) {
            "टाइमर सेट नहीं हो सका: ${e.message}"
        }
    }

    fun adjustVolume(dir: String): String {
        return try {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
            when (dir.lowercase()) {
                "up", "increase" -> {
                    audio.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_RAISE, android.media.AudioManager.FLAG_SHOW_UI)
                    "वॉल्यूम बढ़ा दिया।"
                }
                "down", "decrease" -> {
                    audio.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_LOWER, android.media.AudioManager.FLAG_SHOW_UI)
                    "वॉल्यूम कम कर दिया।"
                }
                "mute", "silent" -> {
                    audio.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_MUTE, android.media.AudioManager.FLAG_SHOW_UI)
                    "आवाज़ म्यूट कर दी।"
                }
                else -> "वॉल्यूम अपडेट किया।"
            }
        } catch (_: Exception) {
            "वॉल्यूम कंट्रोल नहीं हो सका।"
        }
    }

    fun openSystemSettings(panel: String): String {
        val action = when (panel.lowercase()) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "storage", "clean" -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "$panel सेटिंग्स खोल दी संतोष!"
    }

    fun readClipboardText(rawOnly: Boolean = false): String {
        return try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
            if (rawOnly) clip else if (clip.isBlank()) "क्लिपबोर्ड खाली है।" else "क्लिपबोर्ड टेक्स्ट: ${clip.take(300)}"
        } catch (_: Exception) {
            ""
        }
    }

    fun openAccessibilitySettings(): String {
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "Accessibility Settings खोल दी।"
    }
}
