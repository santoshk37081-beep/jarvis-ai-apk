package com.santosh.alya.personal.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.santosh.alya.personal.FloatingAlyaService
import com.santosh.alya.personal.avatar.AlyaAvatarImage
import com.santosh.alya.personal.avatar.AvatarConfig
import com.santosh.alya.personal.ui.theme.*
import com.santosh.alya.personal.viewmodel.SystemMonitorState

@Composable
fun SettingsScreen(
    avatar: AvatarConfig,
    apiKey: String,
    personality: String,
    animQuality: AnimationQuality,
    lowPerfMode: Boolean,
    emotionEnabled: Boolean,
    batteryAlerts: Boolean,
    onOpenAvatarStudio: () -> Unit,
    onOpenMonitor: () -> Unit,
    onOpenVoice: () -> Unit,
    onSaveApiKey: (String, (Boolean, String) -> Unit) -> Unit,
    onSetPersonality: (String) -> Unit,
    onSetAnimQuality: (AnimationQuality) -> Unit,
    onSetLowPerfMode: (Boolean) -> Unit,
    onSetEmotionEnabled: (Boolean) -> Unit,
    onSetBatteryAlerts: (Boolean) -> Unit
) {
    val ctx = LocalContext.current
    var showApiDialog by remember { mutableStateOf(false) }
    var showPersonalityDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Settings, contentDescription = null, tint = AlyaColors.NeonCyan)
            Spacer(Modifier.width(8.dp))
            Text("Settings", color = AlyaColors.WhiteText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(14.dp))

        // Profile Card
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = SoftCardShape,
            onClick = onOpenAvatarStudio
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AlyaAvatarImage(config = avatar, modifier = Modifier.size(56.dp))
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("ALYA AI", color = AlyaColors.WhiteText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("v12.0 VoiceGuard • Personal", color = AlyaColors.SecondaryText, fontSize = 12.sp)
                    Text("Tap to customize character avatar", color = AlyaColors.NeonCyan, fontSize = 11.sp)
                }
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = AlyaColors.NeonCyan)
            }
        }

        Spacer(Modifier.height(14.dp))

        SettingsRow(Icons.Outlined.Image, "Avatar Customization", "Choose, crop & sync gallery avatar") { onOpenAvatarStudio() }
        SettingsRow(Icons.Outlined.Key, "AI Model & Gemini API Key", if (apiKey.isBlank()) "Not configured" else "Key saved") { showApiDialog = true }
        SettingsRow(Icons.Outlined.AutoAwesome, "AI Personality", personality) { showPersonalityDialog = true }
        SettingsRow(Icons.Outlined.Mic, "Voice & Language Settings", "Pitch, speed, Hindi/English") { onOpenVoice() }
        SettingsRow(Icons.Outlined.Memory, "System Monitor & Logs", "Real RAM, Network & AI status") { onOpenMonitor() }

        Spacer(Modifier.height(10.dp))

        // Animation Quality + Modes
        GlassCard(modifier = Modifier.fillMaxWidth(), shape = SoftCardShape) {
            Text("Animation & Performance", color = AlyaColors.NeonCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AnimationQuality.entries.forEach { q ->
                    val sel = animQuality == q
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) AlyaColors.ElectricBlue else AlyaColors.SecondaryBg)
                            .border(1.dp, AlyaColors.NeonCyan.copy(alpha = if (sel) 0.9f else 0.3f), RoundedCornerShape(10.dp))
                            .clickable { onSetAnimQuality(q) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(q.name, color = AlyaColors.WhiteText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Low Performance Mode (6GB RAM)", color = AlyaColors.WhiteText, fontSize = 13.sp)
                Switch(checked = lowPerfMode, onCheckedChange = onSetLowPerfMode)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Emotion Mode (OFF = Task Mode)", color = AlyaColors.WhiteText, fontSize = 13.sp)
                Switch(checked = emotionEnabled, onCheckedChange = onSetEmotionEnabled)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Charging & 100% Voice Alerts", color = AlyaColors.WhiteText, fontSize = 13.sp)
                Switch(checked = batteryAlerts, onCheckedChange = onSetBatteryAlerts)
            }
        }

        Spacer(Modifier.height(10.dp))

        SettingsRow(Icons.Outlined.Layers, "Floating Core Overlay", "Start/Grant overlay service") {
            if (!Settings.canDrawOverlays(ctx)) {
                ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
            } else {
                ctx.startForegroundService(Intent(ctx, FloatingAlyaService::class.java))
                Toast.makeText(ctx, "Floating ALYA Core started!", Toast.LENGTH_SHORT).show()
            }
        }
        SettingsRow(Icons.Outlined.AccessibilityNew, "Accessibility & Live Typing", "Enable screen reading & typing") {
            ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        SettingsRow(Icons.Outlined.Info, "About ALYA", "Version 10.0 • Samsung Galaxy F23") { showAboutDialog = true }
    }

    if (showApiDialog) {
        var keyDraft by remember { mutableStateOf(apiKey) }
        var statusMsg by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showApiDialog = false },
            containerColor = AlyaColors.SecondaryBg,
            title = { Text("Gemini API Key", color = AlyaColors.WhiteText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = keyDraft,
                        onValueChange = { keyDraft = it },
                        label = { Text("Paste API Key from aistudio.google.com") },
                        singleLine = true
                    )
                    if (statusMsg.isNotBlank()) Text(statusMsg, color = AlyaColors.NeonCyan, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    statusMsg = "Testing..."
                    onSaveApiKey(keyDraft) { ok, msg ->
                        statusMsg = if (ok) "Connected: $msg" else "Error: $msg"
                    }
                }) { Text("Save & Test", color = AlyaColors.NeonCyan) }
            },
            dismissButton = {
                TextButton(onClick = { showApiDialog = false }) { Text("Close") }
            }
        )
    }

    if (showPersonalityDialog) {
        val options = listOf("Caring & Smart", "Concise Task Mode", "Technical Coder", "Friendly Companion")
        AlertDialog(
            onDismissRequest = { showPersonalityDialog = false },
            containerColor = AlyaColors.SecondaryBg,
            title = { Text("AI Personality", color = AlyaColors.WhiteText) },
            text = {
                Column {
                    options.forEach { opt ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSetPersonality(opt); showPersonalityDialog = false }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = personality == opt, onClick = { onSetPersonality(opt); showPersonalityDialog = false })
                            Spacer(Modifier.width(8.dp))
                            Text(opt, color = AlyaColors.WhiteText)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPersonalityDialog = false }) { Text("Done") }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            containerColor = AlyaColors.SecondaryBg,
            title = { Text("About ALYA AI", color = AlyaColors.WhiteText) },
            text = {
                Text(
                    "ALYA AI v12.0-VoiceGuard\nPersonal AI Assistant built with Jetpack Compose, Material 3, Gemini Multimodal AI, SQLite Memory, and User-Customizable Gallery Avatar.",
                    color = AlyaColors.SecondaryText,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) { Text("OK", color = AlyaColors.NeonCyan) }
            }
        )
    }
}

@Composable
private fun SettingsRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(BevelCardShape)
            .background(AlyaColors.CardBg)
            .border(1.dp, AlyaColors.ElectricBlue.copy(alpha = 0.5f), BevelCardShape)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = title, tint = AlyaColors.NeonCyan, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = AlyaColors.WhiteText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = AlyaColors.SecondaryText, fontSize = 11.sp)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = AlyaColors.SecondaryText)
    }
}

@Composable
fun AvatarStudioScreen(
    currentAvatar: AvatarConfig,
    onBack: () -> Unit,
    onApply: (Uri?, Float, Float, Float) -> Unit,
    onRestoreDefault: () -> Unit
) {
    var draftUri by remember(currentAvatar) { mutableStateOf(currentAvatar.uriString?.let { Uri.parse(it) }) }
    var draftScale by remember(currentAvatar) { mutableStateOf(currentAvatar.scale) }
    var draftOx by remember(currentAvatar) { mutableStateOf(currentAvatar.offsetX) }
    var draftOy by remember(currentAvatar) { mutableStateOf(currentAvatar.offsetY) }
    val ctx = LocalContext.current

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) draftUri = uri }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = AlyaColors.WhiteText)
            }
            Text("Avatar Customization", color = AlyaColors.WhiteText, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(14.dp))

        // Live Preview
        AlyaAvatarImage(
            config = AvatarConfig(draftUri?.toString(), draftScale, draftOx, draftOy),
            shape = RoundedCornerShape(24.dp),
            showPlaceholderLabel = true,
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .height(250.dp)
        )

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Outlined.Image, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (draftUri == null) "Choose from Gallery" else "Change Avatar")
            }
            OutlinedButton(
                onClick = {
                    draftUri = null
                    draftScale = 1f
                    draftOx = 0f
                    draftOy = 0f
                    onRestoreDefault()
                    Toast.makeText(ctx, "Default ALYA avatar restored.", Toast.LENGTH_SHORT).show()
                }
            ) {
                Text("Restore Default", color = AlyaColors.ErrorRed)
            }
        }

        Spacer(Modifier.height(14.dp))

        // Crop / Zoom / Position Controls
        GlassCard(modifier = Modifier.fillMaxWidth(), shape = SoftCardShape) {
            Text("Crop & Framing", color = AlyaColors.NeonCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("Zoom: ${String.format(java.util.Locale.US, "%.2fx", draftScale)}", color = AlyaColors.SecondaryText, fontSize = 12.sp)
            Slider(value = draftScale, onValueChange = { draftScale = it }, valueRange = 1f..2.5f)
            Text("Horizontal Pan", color = AlyaColors.SecondaryText, fontSize = 12.sp)
            Slider(value = draftOx, onValueChange = { draftOx = it }, valueRange = -120f..120f)
            Text("Vertical Pan", color = AlyaColors.SecondaryText, fontSize = 12.sp)
            Slider(value = draftOy, onValueChange = { draftOy = it }, valueRange = -120f..120f)
        }

        Spacer(Modifier.height(16.dp))

        Button(
            onClick = {
                onApply(draftUri, draftScale, draftOx, draftOy)
                Toast.makeText(ctx, "Avatar applied across ALYA AI!", Toast.LENGTH_SHORT).show()
                onBack()
            },
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Text("Apply Image Everywhere", fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun SystemMonitorScreen(
    status: SystemMonitorState,
    onRefresh: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = AlyaColors.WhiteText)
                }
                Text("System Monitor", color = AlyaColors.WhiteText, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh", tint = AlyaColors.NeonCyan)
            }
        }

        Spacer(Modifier.height(10.dp))

        MonitorMetricRow("AI Engine (Gemini)", if (status.aiCoreReady) "Connected & Ready" else "API Key or Network Missing", status.aiCoreReady)
        MonitorMetricRow("Voice Engine (STT + TTS)", if (status.voiceReady) "Active" else "Unavailable", status.voiceReady)
        MonitorMetricRow("Vision Engine", if (status.visionReady) "Ready" else "Unavailable", status.visionReady)
        MonitorMetricRow("Network Connection", if (status.networkOnline) "Online" else "Offline", status.networkOnline)
        MonitorMetricRow("System RAM Usage", "${status.ramUsedMb} MB / ${status.ramTotalMb} MB", true)
        MonitorMetricRow("SQLite Memory", "${status.memoryCount} turns (${(status.memoryDbBytes / 1024L).coerceAtLeast(1L)} KB)", true)
        MonitorMetricRow("Accessibility Service", if (status.accessibilityOn) "Enabled" else "Disabled", status.accessibilityOn)
        MonitorMetricRow("Floating Overlay", if (status.overlayOn) "Permitted" else "Not Permitted", status.overlayOn)

        Spacer(Modifier.height(12.dp))
        GlassCard(modifier = Modifier.fillMaxWidth(), shape = SoftCardShape) {
            Text("Error Logs (${status.errorLogs.size})", color = AlyaColors.NeonCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            if (status.errorLogs.isEmpty()) {
                Text("No runtime errors recorded.", color = AlyaColors.SuccessGreen, fontSize = 12.sp)
            } else {
                status.errorLogs.forEach { log ->
                    Text("• $log", color = AlyaColors.ErrorRed, fontSize = 11.5.sp)
                }
            }
        }
    }
}

@Composable
private fun MonitorMetricRow(label: String, value: String, ok: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(AlyaColors.CardBg)
            .border(1.dp, (if (ok) AlyaColors.SuccessGreen else AlyaColors.ErrorRed).copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = AlyaColors.WhiteText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Text(value, color = if (ok) AlyaColors.SuccessGreen else AlyaColors.ErrorRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}
