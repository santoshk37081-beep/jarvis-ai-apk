package com.santosh.alya.personal.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.santosh.alya.personal.avatar.AlyaAvatarImage
import com.santosh.alya.personal.avatar.AvatarConfig
import com.santosh.alya.personal.ui.theme.AlyaColors
import com.santosh.alya.personal.viewmodel.UiMessage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatScreen(
    avatar: AvatarConfig,
    messages: List<UiMessage>,
    isGenerating: Boolean,
    onBack: () -> Unit,
    onOpenVoiceCall: () -> Unit,
    onSend: (String, Uri?) -> Unit,
    onRegenerate: () -> Unit,
    onStop: () -> Unit,
    onNewChat: () -> Unit,
    onClearAll: () -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    var attachedUri by remember { mutableStateOf<Uri?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var showEmojiBar by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()

    val pickImageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) attachedUri = uri }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AlyaColors.SecondaryBg.copy(alpha = 0.92f))
                .border(0.5.dp, AlyaColors.NeonCyan.copy(alpha = 0.3f))
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = AlyaColors.WhiteText)
            }
            AlyaAvatarImage(config = avatar, modifier = Modifier.size(38.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Chat with ALYA", color = AlyaColors.WhiteText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (isGenerating) "Thinking..." else "Online • Ready",
                    color = AlyaColors.NeonCyan,
                    fontSize = 11.sp
                )
            }
            IconButton(onClick = onOpenVoiceCall) {
                Icon(Icons.Outlined.Call, contentDescription = "Voice Call", tint = AlyaColors.NeonCyan)
            }
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "More", tint = AlyaColors.WhiteText)
                }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(text = { Text("New Chat") }, onClick = { showMenu = false; onNewChat() })
                    DropdownMenuItem(text = { Text("Regenerate Response") }, onClick = { showMenu = false; onRegenerate() })
                    DropdownMenuItem(text = { Text("Clear Conversation") }, onClick = { showMenu = false; onClearAll() })
                }
            }
        }

        // Message list
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                ChatBubbleRow(
                    msg = msg,
                    avatar = avatar,
                    onCopy = { clipboard.setText(AnnotatedString(msg.text)) }
                )
            }
            if (isGenerating) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 46.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = AlyaColors.NeonCyan,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("ALYA is responding...", color = AlyaColors.SecondaryText, fontSize = 12.sp)
                        Spacer(Modifier.width(12.dp))
                        TextButton(onClick = onStop) {
                            Text("Stop", color = AlyaColors.ErrorRed, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Quick Suggestion Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SuggestionPill("Explain", Icons.Outlined.Lightbulb, Modifier.weight(1f)) {
                onSend("Explain this in simple Hindi and English.", null)
            }
            SuggestionPill("Gaming", Icons.Outlined.SportsEsports, Modifier.weight(1f)) {
                onSend("Suggest best optimization tips for gaming on Samsung Galaxy F23.", null)
            }
            SuggestionPill("Image", Icons.Outlined.Image, Modifier.weight(1f)) {
                pickImageLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        }

        if (attachedUri != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(AlyaColors.CardBg)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Image attached for Vision analysis", color = AlyaColors.NeonCyan, fontSize = 11.sp)
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = "Remove attachment",
                    tint = AlyaColors.ErrorRed,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { attachedUri = null }
                )
            }
        }

        if (showEmojiBar) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AlyaColors.CardBg)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                listOf("👋", "❤️", "✨", "🔥", "🤖", "🙏", "👍").forEach { em ->
                    Text(
                        text = em,
                        fontSize = 20.sp,
                        modifier = Modifier.clickable { inputText += em }
                    )
                }
            }
        }

        // Input Area
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(AlyaColors.CardBg)
                .border(1.dp, AlyaColors.NeonCyan.copy(alpha = 0.5f), RoundedCornerShape(28.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { showEmojiBar = !showEmojiBar }) {
                Icon(Icons.Outlined.SentimentSatisfied, contentDescription = "Emoji", tint = AlyaColors.SecondaryText)
            }
            TextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Type a message...", color = AlyaColors.SecondaryText, fontSize = 14.sp) },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                    unfocusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                    focusedTextColor = AlyaColors.WhiteText,
                    unfocusedTextColor = AlyaColors.WhiteText,
                    focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent
                ),
                modifier = Modifier.weight(1f),
                maxLines = 3
            )
            IconButton(onClick = {
                pickImageLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) {
                Icon(Icons.Outlined.AttachFile, contentDescription = "Attach", tint = AlyaColors.SecondaryText)
            }
            IconButton(onClick = onOpenVoiceCall) {
                Icon(Icons.Outlined.Mic, contentDescription = "Voice", tint = AlyaColors.NeonCyan)
            }
            IconButton(
                onClick = {
                    val toSend = inputText
                    val att = attachedUri
                    inputText = ""
                    attachedUri = null
                    onSend(toSend, att)
                },
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(AlyaColors.ElectricBlue, AlyaColors.NeonCyan)))
            ) {
                Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send", tint = AlyaColors.WhiteText, modifier = Modifier.size(19.dp))
            }
        }
    }
}

@Composable
private fun ChatBubbleRow(msg: UiMessage, avatar: AvatarConfig, onCopy: () -> Unit) {
    val timeStr = remember(msg.timestamp) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(msg.timestamp))
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        if (!msg.isUser) {
            AlyaAvatarImage(config = avatar, modifier = Modifier.size(34.dp))
            Spacer(Modifier.width(8.dp))
        }
        Column(
            modifier = Modifier
                .widthIn(max = 275.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (msg.isUser) AlyaColors.ElectricBlue else AlyaColors.CardBg
                )
                .border(
                    1.dp,
                    if (msg.isUser) AlyaColors.NeonCyan.copy(alpha = 0.55f) else AlyaColors.ElectricBlue.copy(alpha = 0.5f),
                    RoundedCornerShape(16.dp)
                )
                .clickable { onCopy() }
                .padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            Text(text = msg.text, color = AlyaColors.WhiteText, fontSize = 13.5.sp, lineHeight = 19.sp)
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(timeStr, color = AlyaColors.SecondaryText, fontSize = 10.sp)
                if (msg.isUser) {
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Outlined.DoneAll, contentDescription = null, tint = AlyaColors.NeonCyan, modifier = Modifier.size(12.dp))
                }
            }
        }
    }
}

@Composable
private fun SuggestionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(AlyaColors.CardBg)
            .border(1.dp, AlyaColors.NeonCyan.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = AlyaColors.NeonCyan, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, color = AlyaColors.WhiteText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}
