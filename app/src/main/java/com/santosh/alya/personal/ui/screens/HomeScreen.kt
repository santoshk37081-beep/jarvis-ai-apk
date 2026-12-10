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
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.santosh.alya.personal.avatar.AlyaAvatarImage
import com.santosh.alya.personal.avatar.AvatarConfig
import com.santosh.alya.personal.ui.theme.*
import com.santosh.alya.personal.viewmodel.SystemMonitorState
import com.santosh.alya.personal.viewmodel.VoiceState

@Composable
fun HomeScreen(
    avatar: AvatarConfig,
    systemStatus: SystemMonitorState,
    voiceState: VoiceState,
    lastSpoken: String,
    animQuality: AnimationQuality,
    onOpenAvatarStudio: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenVoice: () -> Unit,
    onOpenVision: () -> Unit,
    onOpenMonitor: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // 2.1 TOP HEADER
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(listOf(AlyaColors.NeonCyan, AlyaColors.ElectricBlue))
                        )
                        .border(1.5.dp, AlyaColors.WhiteText.copy(alpha = 0.7f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = "ALYA Logo",
                        tint = AlyaColors.WhiteText,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "ALYA AI",
                        color = AlyaColors.WhiteText,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "Your Personal AI Assistant",
                        color = AlyaColors.SecondaryText,
                        fontSize = 11.sp
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(AlyaColors.CardBg)
                        .border(
                            1.dp,
                            if (systemStatus.networkOnline) AlyaColors.SuccessGreen else AlyaColors.ErrorRed,
                            RoundedCornerShape(20.dp)
                        )
                        .clickable { onOpenMonitor() }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (systemStatus.networkOnline) AlyaColors.SuccessGreen else AlyaColors.ErrorRed)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (systemStatus.networkOnline) "Online" else "Offline",
                        color = AlyaColors.WhiteText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = onOpenMonitor,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(AlyaColors.CardBg)
                        .border(1.dp, AlyaColors.NeonCyan.copy(alpha = 0.45f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Notifications,
                        contentDescription = "System Notifications",
                        tint = AlyaColors.NeonCyan,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // 2.2 MAIN ANIME CHARACTER AREA (Independently Replaceable)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(295.dp),
            contentAlignment = Alignment.Center
        ) {
            AnimatedNeonRings(
                isActive = voiceState != VoiceState.IDLE,
                animationQuality = animQuality,
                ringSize = 278.dp
            ) {
                AlyaAvatarImage(
                    config = avatar,
                    shape = RoundedCornerShape(26.dp),
                    showPlaceholderLabel = true,
                    modifier = Modifier
                        .fillMaxWidth(0.76f)
                        .height(264.dp)
                        .clickable { onOpenAvatarStudio() }
                )
            }

            // Change Avatar chip (top-left)
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 6.dp, start = 4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(AlyaColors.PrimaryBg.copy(alpha = 0.85f))
                    .border(1.dp, AlyaColors.NeonCyan.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                    .clickable { onOpenAvatarStudio() }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Image, contentDescription = null, tint = AlyaColors.NeonCyan, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(5.dp))
                Text("Change Avatar", color = AlyaColors.WhiteText, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }

            // Floating Speech Bubble (bottom-right)
            GlassCard(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .widthIn(max = 195.dp)
                    .padding(bottom = 6.dp),
                shape = RoundedCornerShape(16.dp),
                borderColor = AlyaColors.PurpleGlow.copy(alpha = 0.75f),
                onClick = onOpenChat
            ) {
                Text(
                    text = "Hello! I'm ALYA",
                    color = AlyaColors.NeonCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = lastSpoken,
                    color = AlyaColors.WhiteText,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                AudioWaveformBars(isActive = voiceState == VoiceState.SPEAKING, barCount = 14)
            }
        }

        Spacer(Modifier.height(14.dp))

        // 2.3 FOUR AI STATUS CARDS (Actual Service States)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatusMiniCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Outlined.Psychology,
                title = "AI Core",
                status = if (systemStatus.aiCoreReady) "Ready" else "Set Key",
                ok = systemStatus.aiCoreReady,
                onClick = onOpenMonitor
            )
            StatusMiniCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Outlined.Mic,
                title = "Voice",
                status = when {
                    voiceState == VoiceState.LISTENING -> "Listening"
                    systemStatus.voiceReady -> "Active"
                    else -> "Limited"
                },
                ok = systemStatus.voiceReady,
                onClick = onOpenVoice
            )
            StatusMiniCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Outlined.Visibility,
                title = "Vision",
                status = if (systemStatus.visionReady) "Ready" else "Offline",
                ok = systemStatus.visionReady,
                onClick = onOpenVision
            )
            StatusMiniCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Outlined.Storage,
                title = "Memory",
                status = "${systemStatus.memoryCount} Saved",
                ok = true,
                onClick = onOpenMonitor
            )
        }

        Spacer(Modifier.height(14.dp))

        // 2.4 THREE QUICK ACTION BUTTONS (Chat, Voice, Camera)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickActionButton(
                modifier = Modifier.weight(1f),
                icon = Icons.Outlined.ChatBubbleOutline,
                label = "Chat",
                highlighted = false,
                onClick = onOpenChat
            )
            QuickActionButton(
                modifier = Modifier.weight(1f),
                icon = Icons.Outlined.Mic,
                label = "Voice",
                highlighted = true,
                onClick = onOpenVoice
            )
            QuickActionButton(
                modifier = Modifier.weight(1f),
                icon = Icons.Outlined.PhotoCamera,
                label = "Camera",
                highlighted = false,
                onClick = onOpenVision
            )
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun StatusMiniCard(
    modifier: Modifier,
    icon: ImageVector,
    title: String,
    status: String,
    ok: Boolean,
    onClick: () -> Unit
) {
    GlassCard(
        modifier = modifier,
        borderColor = if (ok) AlyaColors.NeonCyan.copy(alpha = 0.55f) else AlyaColors.ErrorRed.copy(alpha = 0.6f),
        onClick = onClick
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = title, tint = AlyaColors.NeonCyan, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(6.dp))
            Text(title, color = AlyaColors.WhiteText, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(
                text = status,
                color = if (ok) AlyaColors.SuccessGreen else AlyaColors.ErrorRed,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickActionButton(
    modifier: Modifier,
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    val bg = if (highlighted) {
        Brush.verticalGradient(listOf(AlyaColors.ElectricBlue, AlyaColors.CardBg))
    } else {
        Brush.verticalGradient(listOf(AlyaColors.CardBg, AlyaColors.SecondaryBg))
    }
    Column(
        modifier = modifier
            .height(82.dp)
            .clip(BevelCardShape)
            .background(bg)
            .border(
                width = if (highlighted) 1.8.dp else 1.dp,
                color = if (highlighted) AlyaColors.NeonCyan else AlyaColors.ElectricBlue.copy(alpha = 0.7f),
                shape = BevelCardShape
            )
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = AlyaColors.WhiteText, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, color = AlyaColors.WhiteText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
