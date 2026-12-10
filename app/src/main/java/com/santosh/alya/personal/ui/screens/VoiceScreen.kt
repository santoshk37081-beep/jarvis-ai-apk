package com.santosh.alya.personal.ui.screens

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.santosh.alya.personal.avatar.AlyaAvatarImage
import com.santosh.alya.personal.avatar.AvatarConfig
import com.santosh.alya.personal.ui.theme.*
import com.santosh.alya.personal.viewmodel.VoiceState

@Composable
fun VoiceScreen(
    avatar: AvatarConfig,
    voiceState: VoiceState,
    lastSpoken: String,
    isMuted: Boolean,
    pitch: Float,
    speed: Float,
    languageTag: String,
    animQuality: AnimationQuality,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onStartListening: () -> Unit,
    onStopAll: () -> Unit,
    onToggleMute: () -> Unit,
    onPitchChange: (Float) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onLanguageChange: (String) -> Unit
) {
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

        Spacer(Modifier.height(14.dp))

        // Concentric Neon Rings + Large Mic Button
        AnimatedNeonRings(
            isActive = voiceState == VoiceState.LISTENING || voiceState == VoiceState.SPEAKING,
            animationQuality = animQuality,
            ringSize = 230.dp,
            accentColor = if (voiceState == VoiceState.SPEAKING) AlyaColors.PurpleGlow else AlyaColors.NeonCyan
        ) {
            Box(
                modifier = Modifier
                    .size(134.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(listOf(AlyaColors.ElectricBlue, AlyaColors.CardBg))
                    )
                    .border(2.dp, AlyaColors.NeonCyan, CircleShape)
                    .clickable {
                        if (voiceState == VoiceState.LISTENING) onStopAll() else onStartListening()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Mic,
                    contentDescription = "Microphone",
                    tint = AlyaColors.WhiteText,
                    modifier = Modifier.size(56.dp)
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        AudioWaveformBars(
            isActive = voiceState == VoiceState.LISTENING || voiceState == VoiceState.SPEAKING,
            barCount = 26,
            modifier = Modifier.fillMaxWidth(0.82f)
        )

        Spacer(Modifier.height(14.dp))

        val statusLabel = when (voiceState) {
            VoiceState.IDLE -> "Ready to listen"
            VoiceState.LISTENING -> "Listening..."
            VoiceState.THINKING -> "Processing..."
            VoiceState.SPEAKING -> "ALYA is speaking..."
        }
        Text(statusLabel, color = AlyaColors.WhiteText, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (voiceState == VoiceState.LISTENING) "Speak now" else "Tap the microphone to talk",
            color = AlyaColors.SecondaryText,
            fontSize = 13.sp
        )

        Spacer(Modifier.height(14.dp))

        // Avatar + Last Spoken Bubble
        GlassCard(modifier = Modifier.fillMaxWidth(), shape = SoftCardShape) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AlyaAvatarImage(config = avatar, modifier = Modifier.size(44.dp))
                Spacer(Modifier.width(12.dp))
                Text(
                    text = lastSpoken,
                    color = AlyaColors.WhiteText,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Start
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        // Large Stop Button + Mute
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .clip(BevelCardShape)
                    .background(AlyaColors.CardBg)
                    .border(1.5.dp, AlyaColors.NeonCyan, BevelCardShape)
                    .clickable { onStopAll() },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Stop, contentDescription = "Stop", tint = AlyaColors.NeonCyan)
                Spacer(Modifier.width(8.dp))
                Text("Stop", color = AlyaColors.WhiteText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }

            Row(
                modifier = Modifier
                    .height(54.dp)
                    .clip(BevelCardShape)
                    .background(AlyaColors.CardBg)
                    .border(
                        1.5.dp,
                        if (isMuted) AlyaColors.ErrorRed else AlyaColors.ElectricBlue,
                        BevelCardShape
                    )
                    .clickable { onToggleMute() }
                    .padding(horizontal = 18.dp),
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

        Spacer(Modifier.height(16.dp))

        // Voice Controls (Pitch, Speed, Language)
        GlassCard(modifier = Modifier.fillMaxWidth(), shape = SoftCardShape) {
            Text("Voice Controls", color = AlyaColors.NeonCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))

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
        }
    }
}
