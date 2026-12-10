package com.santosh.alya.personal

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.santosh.alya.personal.ui.screens.*
import com.santosh.alya.personal.ui.theme.*
import com.santosh.alya.personal.viewmodel.AlyaMainViewModel

class MainActivity : ComponentActivity() {

    private val vm: AlyaMainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)

        setContent {
            AlyaTheme {
                AlyaAppRoot(vm = vm)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(i: Intent?) {
        if (i == null) return
        if (i.getBooleanExtra("start_voice", false)) {
            vm.startVoiceListening()
        }
        val summary = i.getStringExtra("speak_summary")
        if (!summary.isNullOrBlank()) {
            vm.sendChatMessage("स्क्रीन पर यह लिखा है, संक्षेप में बताओ:\n$summary", speakReply = true)
        }
        val autoReply = i.getStringExtra("auto_reply_screen")
        if (!autoReply.isNullOrBlank()) {
            vm.sendChatMessage("स्क्रीन पर यह दिख रहा है, इसका सही रिप्लाई बनाओ और type_visibly से टाइप कर दो:\n$autoReply", speakReply = true)
        }
    }
}

@Composable
private fun AlyaAppRoot(vm: AlyaMainViewModel) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: "home"
    val ctx = LocalContext.current

    val avatar by vm.avatar.collectAsState()
    val messages by vm.messages.collectAsState()
    val isGenerating by vm.isGenerating.collectAsState()
    val voiceState by vm.voiceState.collectAsState()
    val continuousMicMode by vm.continuousMicMode.collectAsState()
    val availableVoices by vm.availableVoices.collectAsState()
    val selectedVoiceName by vm.selectedVoiceName.collectAsState()
    val musicGuardEnabled by vm.musicGuardEnabled.collectAsState()
    val ownerLockEnabled by vm.ownerLockEnabled.collectAsState()
    val wakeWords by vm.wakeWords.collectAsState()
    val voiceProfileStatus by vm.voiceProfileStatus.collectAsState()
    val lastSpoken by vm.lastSpoken.collectAsState()
    val apiKey by vm.apiKey.collectAsState()
    val emotionEnabled by vm.emotionEnabled.collectAsState()
    val batteryAlerts by vm.batteryAlerts.collectAsState()
    val voicePitch by vm.voicePitch.collectAsState()
    val voiceSpeed by vm.voiceSpeed.collectAsState()
    val voiceLang by vm.voiceLang.collectAsState()
    val isMuted by vm.isMuted.collectAsState()
    val personality by vm.personality.collectAsState()
    val animQuality by vm.animQuality.collectAsState()
    val lowPerfMode by vm.lowPerfMode.collectAsState()
    val pendingSend by vm.pendingSend.collectAsState()
    val visionUri by vm.visionUri.collectAsState()
    val visionResult by vm.visionResult.collectAsState()
    val visionBusy by vm.visionBusy.collectAsState()
    val systemStatus by vm.systemStatus.collectAsState()
    val allMemories by vm.allMemories.collectAsState()

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) vm.startVoiceListening()
        else Toast.makeText(ctx, "Microphone permission is required for Voice Assistant.", Toast.LENGTH_SHORT).show()
    }

    val startVoiceSafely = {
        val granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) vm.startVoiceListening() else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    val showBottomBar = currentRoute in listOf("home", "tools", "memory", "settings", "vision")

    FuturisticBackground(animationQuality = animQuality) {
        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            bottomBar = {
                if (showBottomBar) {
                    AlyaBottomBar(
                        currentRoute = currentRoute,
                        onNavigate = { route ->
                            if (route != currentRoute) {
                                nav.navigate(route) {
                                    popUpTo("home") { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        }
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                NavHost(navController = nav, startDestination = "home") {
                    composable("home") {
                        HomeScreen(
                            avatar = avatar,
                            systemStatus = systemStatus,
                            voiceState = voiceState,
                            lastSpoken = lastSpoken,
                            animQuality = animQuality,
                            onOpenAvatarStudio = { nav.navigate("avatar") },
                            onOpenChat = { nav.navigate("chat") },
                            onOpenVoice = {
                                nav.navigate("voice")
                                startVoiceSafely()
                            },
                            onOpenVision = { nav.navigate("vision") },
                            onOpenMonitor = {
                                vm.refreshSystemStatus()
                                nav.navigate("monitor")
                            }
                        )
                    }
                    composable("chat") {
                        ChatScreen(
                            avatar = avatar,
                            messages = messages,
                            isGenerating = isGenerating,
                            onBack = { nav.popBackStack() },
                            onOpenVoiceCall = {
                                nav.navigate("voice")
                                startVoiceSafely()
                            },
                            onSend = { txt, uri -> vm.sendChatMessage(txt, uri) },
                            onRegenerate = { vm.regenerateLast() },
                            onStop = { vm.stopGeneration() },
                            onNewChat = { vm.startNewChatSession() },
                            onClearAll = { vm.clearAllMemory() }
                        )
                    }
                    composable("voice") {
                        VoiceScreen(
                            avatar = avatar,
                            voiceState = voiceState,
                            continuousMicMode = continuousMicMode,
                            lastSpoken = lastSpoken,
                            isMuted = isMuted,
                            pitch = voicePitch,
                            speed = voiceSpeed,
                            languageTag = voiceLang,
                            availableVoices = availableVoices,
                            selectedVoiceName = selectedVoiceName,
                            musicGuardEnabled = musicGuardEnabled,
                            ownerLockEnabled = ownerLockEnabled,
                            wakeWords = wakeWords,
                            voiceProfileStatus = voiceProfileStatus,
                            animQuality = animQuality,
                            onBack = { nav.popBackStack() },
                            onOpenSettings = { nav.navigate("settings") },
                            onStartListening = { startVoiceSafely() },
                            onStopAll = { vm.stopGeneration(); vm.stopVoiceListening() },
                            onToggleMute = { vm.toggleMute() },
                            onPitchChange = { vm.setVoicePitch(it) },
                            onSpeedChange = { vm.setVoiceSpeed(it) },
                            onResetNatural = { vm.resetNaturalVoice() },
                            onLanguageChange = { vm.setVoiceLang(it) },
                            onSelectVoice = { vm.selectVoice(it) },
                            onTestVoice = { vm.speakText("नमस्ते संतोष, मेरी आवाज़ अब एकदम साफ़ और नेचुरल है।") },
                            onSetMusicGuard = { vm.setMusicGuard(it) },
                            onSetOwnerLock = { vm.setOwnerLock(it) },
                            onSetWakeWords = { vm.setWakeWords(it) },
                            onEnrollVoice = { vm.enrollOwnerVoice() }
                        )
                    }
                    composable("vision") {
                        VisionScreen(
                            visionUri = visionUri,
                            visionResult = visionResult,
                            visionBusy = visionBusy,
                            visionReady = systemStatus.visionReady,
                            onSetImage = { vm.setVisionImage(it) },
                            onRunVision = { prompt -> vm.runVisionTask(prompt) },
                            onSaveResult = { res ->
                                vm.db.addTurn("assistant", "[Vision] $res")
                                vm.loadHistory()
                                Toast.makeText(ctx, "Vision result saved to AI Memory!", Toast.LENGTH_SHORT).show()
                            },
                            onOpenSettings = { nav.navigate("settings") }
                        )
                    }
                    composable("tools") {
                        ToolsScreen(
                            executor = vm.executor,
                            onAskAlya = { prompt ->
                                nav.navigate("chat")
                                vm.sendChatMessage(prompt)
                            }
                        )
                    }
                    composable("memory") {
                        MemoryScreen(
                            memories = allMemories,
                            systemStatus = systemStatus,
                            personality = personality,
                            onEditMemory = { id, txt -> vm.updateMemoryItem(id, txt) },
                            onDeleteMemory = { id -> vm.deleteMemoryItem(id) },
                            onClearAll = { vm.clearAllMemory() },
                            onOpenSettings = { nav.navigate("settings") }
                        )
                    }
                    composable("settings") {
                        SettingsScreen(
                            avatar = avatar,
                            apiKey = apiKey,
                            personality = personality,
                            animQuality = animQuality,
                            lowPerfMode = lowPerfMode,
                            emotionEnabled = emotionEnabled,
                            batteryAlerts = batteryAlerts,
                            onOpenAvatarStudio = { nav.navigate("avatar") },
                            onOpenMonitor = {
                                vm.refreshSystemStatus()
                                nav.navigate("monitor")
                            },
                            onOpenVoice = { nav.navigate("voice") },
                            onSaveApiKey = { k, cb -> vm.saveApiKey(k, cb) },
                            onSetPersonality = { vm.setPersonality(it) },
                            onSetAnimQuality = { vm.setAnimationQuality(it) },
                            onSetLowPerfMode = { vm.setLowPerfMode(it) },
                            onSetEmotionEnabled = { vm.setEmotionEnabled(it) },
                            onSetBatteryAlerts = { vm.setBatteryAlerts(it) }
                        )
                    }
                    composable("avatar") {
                        AvatarStudioScreen(
                            currentAvatar = avatar,
                            onBack = { nav.popBackStack() },
                            onApply = { uri, s, ox, oy -> vm.updateAvatar(uri, s, ox, oy) },
                            onRestoreDefault = { vm.restoreDefaultAvatar() }
                        )
                    }
                    composable("monitor") {
                        SystemMonitorScreen(
                            status = systemStatus,
                            onRefresh = { vm.refreshSystemStatus() },
                            onBack = { nav.popBackStack() }
                        )
                    }
                }
            }
        }
    }

    if (pendingSend != null) {
        val p = pendingSend!!
        AlertDialog(
            onDismissRequest = { vm.confirmPendingSend(false) },
            containerColor = AlyaColors.SecondaryBg,
            title = { Text("Confirm ${p.channel} Send", color = AlyaColors.WhiteText) },
            text = {
                Text(
                    "Send to ${p.target}?\n\nMessage: ${p.message}",
                    color = AlyaColors.SecondaryText
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.confirmPendingSend(true) }) {
                    Text("Send Now", color = AlyaColors.NeonCyan)
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.confirmPendingSend(false) }) {
                    Text("Cancel", color = AlyaColors.ErrorRed)
                }
            }
        )
    }
}

@Composable
private fun AlyaBottomBar(
    currentRoute: String,
    onNavigate: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(AlyaColors.SecondaryBg.copy(alpha = 0.96f))
            .border(1.dp, AlyaColors.NeonCyan.copy(alpha = 0.45f), RoundedCornerShape(26.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically
    ) {
        BottomNavItem(Icons.Outlined.Home, "Home", currentRoute == "home") { onNavigate("home") }
        BottomNavItem(Icons.Outlined.GridView, "Tools", currentRoute == "tools") { onNavigate("tools") }

        // Central Glowing AI Core Button
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(AlyaColors.NeonCyan, AlyaColors.ElectricBlue)))
                .border(2.dp, AlyaColors.WhiteText.copy(alpha = 0.85f), CircleShape)
                .clickable { onNavigate("chat") },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.AutoAwesome, contentDescription = "AI Core", tint = AlyaColors.WhiteText, modifier = Modifier.size(26.dp))
        }

        BottomNavItem(Icons.Outlined.Psychology, "Memory", currentRoute == "memory") { onNavigate("memory") }
        BottomNavItem(Icons.Outlined.Settings, "Settings", currentRoute == "settings") { onNavigate("settings") }
    }
}

@Composable
private fun BottomNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) AlyaColors.NeonCyan else AlyaColors.SecondaryText,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            color = if (selected) AlyaColors.NeonCyan else AlyaColors.SecondaryText,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}
