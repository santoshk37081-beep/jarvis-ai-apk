package com.santosh.alya.personal.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.santosh.alya.personal.avatar.AlyaAvatarImage
import com.santosh.alya.personal.avatar.AvatarConfig
import com.santosh.alya.personal.ui.theme.*
import com.santosh.alya.personal.viewmodel.VoiceOption
import com.santosh.alya.personal.viewmodel.VoiceState

@Composable
fun VoiceScreen(
    avatar: AvatarConfig,
    voiceState: VoiceState,
    continuousMicMode: Boolean,
    lastSpoken: String,
    isMuted: Boolean,
    pitch: Float,
    speed: Float,
    languageTag: String,
    availableVoices: List<VoiceOption>,
    selectedVoiceName: String,
    musicGuardEnabled: Boolean,
    ownerLockEnabled: Boolean,
    wakeWords: String,
    voiceProfileStatus: String,
    animQuality: AnimationQuality,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onStartListening: () -> Unit,
    onStopAll: () -> Unit,
    onToggleMute: () -> Unit,
    onPitchChange: (Float) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onResetNatural: () -> Unit,
    onLanguageChange: (String) -> Unit,
    onSelectVoice: (String) -> Unit,
    onTestVoice: () -> Unit,
    onSetMusicGuard: (Boolean) -> Unit,
    onSetOwnerLock: (Boolean) -> Unit,
    onSetWakeWords: (String) -> Unit,
    onEnrollVoice: () -> Unit
) {
    val ctx = LocalContext.current
    var showVoicePicker by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = AlyaColors.WhiteText)
            }
            Text("Voice Assistant", color = AlyaColors.WhiteText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Outlined.Settings, contentDescription = "Voice Settings", tint = AlyaColors.NeonCyan)
            }
        }

        Spacer(Modifier.height(10.dp))

        // Concentric Neon Rings + Continuous Mic Button
        AnimatedNeonRings(
            isActive = voiceState == VoiceState.LISTENING || voiceState == VoiceState.SPEAKING || continuousMicMode,
            animationQuality = animQuality,
            ringSize = 220.dp,
            accentColor = if (voiceState == VoiceState.SPEAKING) AlyaColors.PurpleGlow else AlyaColors.NeonCyan
        ) {
            Box(
                modifier = Modifier
                    .size(130.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            if (continuousMicMode) listOf(AlyaColors.SuccessGreen, AlyaColors.ElectricBlue)
                            else listOf(AlyaColors.ElectricBlue, AlyaColors.CardBg)
                        )
                    )
                    .border(2.dp, if (continuousMicMode) AlyaColors.SuccessGreen else AlyaColors.NeonCyan, CircleShape)
                    .clickable {
                        if (continuousMicMode) onStopAll() else onStartListening()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Mic,
                    contentDescription = "Microphone",
                    tint = AlyaColors.WhiteText,
                    modifier = Modifier.size(54.dp)
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        AudioWaveformBars(
            isActive = voiceState == VoiceState.LISTENING || voiceState == VoiceState.SPEAKING,
            barCount = 26,
            modifier = Modifier.fillMaxWidth(0.82f)
        )

        Spacer(Modifier.height(12.dp))

        val statusLabel = when {
            voiceState == VoiceState.LISTENING -> "Listening..."
            voiceState == VoiceState.THINKING -> "Processing..."
            voiceState == VoiceState.SPEAKING -> "ALYA is speaking..."
            continuousMicMode -> "Continuous Mic ON"
            else -> "Ready to listen"
        }
        Text(statusLabel, color = AlyaColors.WhiteText, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (continuousMicMode) "Hands-free ON • Tap Stop when finished" else "Tap Mic once for Continuous Listening",
            color = if (continuousMicMode) AlyaColors.SuccessGreen else AlyaColors.SecondaryText,
            fontSize = 12.5.sp
        )

        Spacer(Modifier.height(12.dp))

        GlassCard(modifier = Modifier.fillMaxWidth(), shape = SoftCardShape) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AlyaAvatarImage(config = avatar, modifier = Modifier.size(44.dp))
                Spacer(Modifier.width(12.dp))
                Text(text = lastSpoken, color = AlyaColors.WhiteText, fontSize = 13.sp, textAlign = TextAlign.Start)
            }
        }

        Spacer(Modifier.height(14.dp))

        // Large Stop + Mute Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .clip(BevelCardShape)
                    .background(AlyaColors.CardBg)
                    .border(1.5.dp, AlyaColors.ErrorRed, BevelCardShape)
                    .clickable { onStopAll() },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Stop, contentDescription = "Stop", tint = AlyaColors.ErrorRed)
                Spacer(Modifier.width(8.dp))
                Text("Stop Mic", color = AlyaColors.WhiteText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }

            Row(
                modifier = Modifier
                    .height(52.dp)
                    .clip(BevelCardShape)
                    .background(AlyaColors.CardBg)
                    .border(1.5.dp, if (isMuted) AlyaColors.ErrorRed else AlyaColors.NeonCyan, BevelCardShape)
                    .clickable { onToggleMute() }
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (isMuted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                    contentDescription = "Mute",
                    tint = if (isMuted) AlyaColors.ErrorRed else AlyaColors.NeonCyan
                )
                Spacer(Modifier.width(6.dp))
                Text(if (isMuted) "Muted" else "Mute", color = AlyaColors.WhiteText, fontSize = 13.sp)
            }
        }

        Spacer(Modifier.height(14.dp))

        // Voice Controls & Custom Voice Selector
        GlassCard(modifier = Modifier.fillMaxWidth(), shape = SoftCardShape) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Voice & Tone", color = AlyaColors.NeonCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = onResetNatural) {
                    Text("Reset Natural (1.0x)", color = AlyaColors.SuccessGreen, fontSize = 11.5.sp)
                }
            }

            Text("Voice Pitch: ${String.format(java.util.Locale.US, "%.2fx", pitch)}", color = AlyaColors.SecondaryText, fontSize = 12.sp)
            Slider(value = pitch, onValueChange = onPitchChange, valueRange = 0.6f..1.4f)

            Text("Speech Speed: ${String.format(java.util.Locale.US, "%.2fx", speed)}", color = AlyaColors.SecondaryText, fontSize = 12.sp)
            Slider(value = speed, onValueChange = onSpeedChange, valueRange = 0.6f..1.5f)

            Spacer(Modifier.height(6.dp))
            Text("Language", color = AlyaColors.SecondaryText, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("hi-IN" to "Hindi", "en-IN" to "English (IN)", "en-US" to "English (US)").forEach { (tag, label) ->
                    val sel = languageTag == tag
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (sel) AlyaColors.ElectricBlue else AlyaColors.SecondaryBg)
                            .border(1.dp, AlyaColors.NeonCyan.copy(alpha = if (sel) 0.9f else 0.3f), RoundedCornerShape(12.dp))
                            .clickable { onLanguageChange(tag) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(label, color = AlyaColors.WhiteText, fontSize = 11.sp)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text("Custom Voice (Girl / Natural / Any Installed)", color = AlyaColors.NeonCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))

            val currentLabel = availableVoices.firstOrNull { it.name == selectedVoiceName }?.label ?: "System Default Voice"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(AlyaColors.SecondaryBg)
                    .border(1.dp, AlyaColors.NeonCyan.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .clickable { showVoicePicker = true }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(currentLabel, color = AlyaColors.WhiteText, fontSize = 12.5.sp)
                Text("Change", color = AlyaColors.NeonCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onTestVoice, modifier = Modifier.weight(1f)) {
                    Text("Test Voice", color = AlyaColors.WhiteText, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = {
                        try {
                            ctx.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (_: Exception) {}
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Install More Voices", color = AlyaColors.NeonCyan, fontSize = 11.5.sp)
                }
            }
        }

        }

        Spacer(Modifier.height(14.dp))

        // Owner Voice Lock & Music Guard
        GlassCard(modifier = Modifier.fillMaxWidth(), shape = SoftCardShape) {
            Text("Owner Voice Lock & Music Guard", color = AlyaColors.NeonCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Music Guard (Ignore Songs)", color = AlyaColors.WhiteText, fontSize = 12.5.sp)
                Switch(checked = musicGuardEnabled, onCheckedChange = onSetMusicGuard)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Owner Wake-Word Lock", color = AlyaColors.WhiteText, fontSize = 12.5.sp)
                Switch(checked = ownerLockEnabled, onCheckedChange = onSetOwnerLock)
            }
            Spacer(Modifier.height(6.dp))
            var wakeDraft by remember(wakeWords) { mutableStateOf(wakeWords) }
            OutlinedTextField(
                value = wakeDraft,
                onValueChange = { wakeDraft = it; onSetWakeWords(it) },
                label = { Text("Wake Words (comma separated)", fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(voiceProfileStatus, color = AlyaColors.SuccessGreen, fontSize = 11.sp, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Button(onClick = onEnrollVoice) {
                    Text("Enroll My Voice", fontSize = 11.5.sp)
                }
            }
        }
    }

    if (showVoicePicker) {
        AlertDialog(
            onDismissRequest = { showVoicePicker = false },
            containerColor = AlyaColors.SecondaryBg,
            title = { Text("Select Voice (${availableVoices.size} found)", color = AlyaColors.WhiteText) },
            text = {
                Column(modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    if (availableVoices.isEmpty()) {
                        Text("No Hindi/English TTS voices found. Tap 'Install More Voices' to download Google/Samsung voices.", color = AlyaColors.SecondaryText, fontSize = 12.sp)
                    } else {
                        availableVoices.forEach { v ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectVoice(v.name)
                                        showVoicePicker = false
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = v.name == selectedVoiceName, onClick = {
                                    onSelectVoice(v.name)
                                    showVoicePicker = false
                                })
                                Spacer(Modifier.width(8.dp))
                                Text(v.label, color = AlyaColors.WhiteText, fontSize = 12.5.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showVoicePicker = false }) { Text("Close", color = AlyaColors.NeonCyan) }
            }
        )
    }
}
