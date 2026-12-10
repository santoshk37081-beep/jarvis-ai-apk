package com.santosh.alya.personal.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.santosh.alya.personal.ChatTurn
import com.santosh.alya.personal.PhoneActionExecutor
import com.santosh.alya.personal.ui.theme.*
import com.santosh.alya.personal.viewmodel.SystemMonitorState

@Composable
fun ToolsScreen(
    executor: PhoneActionExecutor,
    onAskAlya: (String) -> Unit
) {
    var activeTool by remember { mutableStateOf<String?>(null) }
    var toolInput by remember { mutableStateOf("") }
    var toolOutput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // Header
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.GridView, contentDescription = null, tint = AlyaColors.NeonCyan)
            Spacer(Modifier.width(10.dp))
            Text("AI Tools", color = AlyaColors.WhiteText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(16.dp))

        val tools = listOf(
            Triple("Web Search", Icons.Outlined.Public, "Search web via Google or AI"),
            Triple("Coding Assistant", Icons.Outlined.Code, "Write, debug or explain code"),
            Triple("File Manager", Icons.Outlined.Folder, "Clean cache & open Storage"),
            Triple("Translator", Icons.Outlined.Translate, "Translate Hindi / English"),
            Triple("Calculator", Icons.Outlined.Calculate, "Instant math evaluator"),
            Triple("Notes", Icons.Outlined.EditNote, "Quick personal notes"),
            Triple("Summarizer", Icons.Outlined.Description, "Summarize any long text"),
            Triple("Project Manager", Icons.Outlined.WorkOutline, "Track tasks & steps"),
            Triple("More Tools", Icons.Outlined.Apps, "Scam Scan & Quick Controls")
        )

        tools.chunked(3).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEach { (title, icon, _) ->
                    GlassCard(
                        modifier = Modifier
                            .weight(1f)
                            .height(112.dp),
                        borderColor = AlyaColors.NeonCyan.copy(alpha = 0.5f),
                        onClick = {
                            toolInput = ""
                            toolOutput = ""
                            activeTool = title
                        }
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(icon, contentDescription = title, tint = AlyaColors.NeonCyan, modifier = Modifier.size(30.dp))
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = title,
                                color = AlyaColors.WhiteText,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 2
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        Spacer(Modifier.height(10.dp))

        // Powered by ALYA AI Banner
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(BevelCardShape)
                .background(Brush.horizontalGradient(listOf(AlyaColors.ElectricBlue.copy(alpha = 0.45f), AlyaColors.CardBg)))
                .border(1.5.dp, AlyaColors.NeonCyan, BevelCardShape)
                .padding(14.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = AlyaColors.NeonCyan, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Powered by ALYA AI", color = AlyaColors.WhiteText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }

    if (activeTool != null) {
        val current = activeTool!!
        AlertDialog(
            onDismissRequest = { activeTool = null },
            containerColor = AlyaColors.SecondaryBg,
            title = { Text(current, color = AlyaColors.WhiteText, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (current) {
                        "File Manager" -> {
                            Button(onClick = { toolOutput = executor.cleanPhoneCacheAndOpenCare() }) {
                                Text("Clean Cache & Open Storage")
                            }
                        }
                        "More Tools" -> {
                            Button(onClick = { toolOutput = executor.analyzeScamMessage() }) {
                                Text("Run Scam Message Scan")
                            }
                            Button(onClick = { toolOutput = executor.setFlashlight(true) }) {
                                Text("Flashlight ON")
                            }
                            Button(onClick = { toolOutput = executor.setFlashlight(false) }) {
                                Text("Flashlight OFF")
                            }
                        }
                        else -> {
                            OutlinedTextField(
                                value = toolInput,
                                onValueChange = { toolInput = it },
                                label = {
                                    Text(
                                        when (current) {
                                            "Calculator" -> "Expression (e.g. 250 * 18 + 40)"
                                            "Translator" -> "Text to translate (Hindi <-> English)"
                                            "Web Search" -> "Search query"
                                            else -> "Enter prompt or text"
                                        }
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    if (toolOutput.isNotBlank()) {
                        Text(toolOutput, color = AlyaColors.NeonCyan, fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                if (current != "File Manager" && current != "More Tools") {
                    TextButton(onClick = {
                        when (current) {
                            "Calculator" -> toolOutput = evaluateSimpleMath(toolInput)
                            "Web Search" -> {
                                val q = android.net.Uri.encode(toolInput)
                                toolOutput = executor.openUrl("https://www.google.com/search?q=$q")
                            }
                            else -> {
                                val prompt = "$current: $toolInput"
                                activeTool = null
                                onAskAlya(prompt)
                            }
                        }
                    }) {
                        Text("Run", color = AlyaColors.NeonCyan)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { activeTool = null }) {
                    Text("Close", color = AlyaColors.SecondaryText)
                }
            }
        )
    }
}

private fun evaluateSimpleMath(expr: String): String {
    return try {
        val clean = expr.replace(" ", "")
        if (!clean.matches(Regex("[0-9.+\\-*/()]+"))) return "Use numbers and + - * / only."
        val tokens = Regex("(\\d+\\.?\\d*|[+\\-*/])").findAll(clean).map { it.value }.toList()
        if (tokens.isEmpty()) return "Empty expression"
        var result = tokens[0].toDouble()
        var i = 1
        while (i + 1 < tokens.size) {
            val op = tokens[i]
            val rhs = tokens[i + 1].toDouble()
            result = when (op) {
                "+" -> result + rhs
                "-" -> result - rhs
                "*" -> result * rhs
                "/" -> if (rhs != 0.0) result / rhs else Double.NaN
                else -> result
            }
            i += 2
        }
        "Result: $result"
    } catch (_: Exception) {
        "Invalid math expression"
    }
}

@Composable
fun MemoryScreen(
    memories: List<ChatTurn>,
    systemStatus: SystemMonitorState,
    personality: String,
    onEditMemory: (Long, String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onClearAll: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var editingTurn by remember { mutableStateOf<ChatTurn?>(null) }
    var editText by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }

    val filtered = remember(memories, searchQuery) {
        if (searchQuery.isBlank()) memories
        else memories.filter { it.text.contains(searchQuery, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Psychology, contentDescription = null, tint = AlyaColors.NeonCyan)
                Spacer(Modifier.width(8.dp))
                Text("AI Memory", color = AlyaColors.WhiteText, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = AlyaColors.NeonCyan)
            }
        }

        Spacer(Modifier.height(10.dp))

        // Holographic Neural Brain Visual + Tagline
        GlassCard(modifier = Modifier.fillMaxWidth(), shape = SoftCardShape) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(86.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            brush = Brush.radialGradient(listOf(AlyaColors.NeonCyan.copy(alpha = 0.45f), Color.Transparent)),
                            radius = size.minDimension * 0.48f
                        )
                        val pts = listOf(
                            Offset(0.3f, 0.35f), Offset(0.5f, 0.25f), Offset(0.7f, 0.35f),
                            Offset(0.35f, 0.65f), Offset(0.5f, 0.5f), Offset(0.65f, 0.65f)
                        )
                        pts.forEach { p ->
                            drawLine(
                                color = AlyaColors.NeonCyan.copy(alpha = 0.6f),
                                start = Offset(size.width * 0.5f, size.height * 0.5f),
                                end = Offset(size.width * p.x, size.height * p.y),
                                strokeWidth = 2f
                            )
                            drawCircle(
                                color = AlyaColors.WhiteText,
                                radius = 4.5f,
                                center = Offset(size.width * p.x, size.height * p.y)
                            )
                        }
                    }
                    Icon(Icons.Outlined.Psychology, contentDescription = null, tint = AlyaColors.NeonCyan, modifier = Modifier.size(34.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Your Memory\nYour Intelligence", color = AlyaColors.WhiteText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    val kb = (systemStatus.memoryDbBytes / 1024L).coerceAtLeast(1L)
                    Text(
                        "Stored: ${systemStatus.memoryCount} entries • ${kb} KB SQLite",
                        color = AlyaColors.NeonCyan,
                        fontSize = 11.5.sp
                    )
                    Text("Personality: $personality", color = AlyaColors.SecondaryText, fontSize = 11.sp)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Search Memory
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search saved memory...", color = AlyaColors.SecondaryText, fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = AlyaColors.NeonCyan) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        )

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Saved Conversations (${filtered.size})", color = AlyaColors.SecondaryText, fontSize = 12.sp)
            TextButton(onClick = { confirmClear = true }) {
                Text("Clear Memory", color = AlyaColors.ErrorRed, fontSize = 12.sp)
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered.reversed(), key = { it.id }) { turn ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AlyaColors.CardBg)
                        .border(1.dp, AlyaColors.ElectricBlue.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .clickable {
                            editingTurn = turn
                            editText = turn.text
                        }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (turn.role == "user") "You" else "ALYA",
                            color = if (turn.role == "user") AlyaColors.NeonCyan else AlyaColors.PurpleGlow,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = turn.text,
                            color = AlyaColors.WhiteText,
                            fontSize = 12.5.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { onDeleteMemory(turn.id) }) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = AlyaColors.ErrorRed, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    if (editingTurn != null) {
        AlertDialog(
            onDismissRequest = { editingTurn = null },
            containerColor = AlyaColors.SecondaryBg,
            title = { Text("Edit Memory", color = AlyaColors.WhiteText) },
            text = {
                OutlinedTextField(
                    value = editText,
                    onValueChange = { editText = it },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onEditMemory(editingTurn!!.id, editText)
                    editingTurn = null
                }) { Text("Save", color = AlyaColors.NeonCyan) }
            },
            dismissButton = {
                TextButton(onClick = { editingTurn = null }) { Text("Cancel") }
            }
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = AlyaColors.SecondaryBg,
            title = { Text("Clear All Memory?", color = AlyaColors.WhiteText) },
            text = { Text("This will permanently delete all saved conversations from SQLite.", color = AlyaColors.SecondaryText) },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; onClearAll() }) {
                    Text("Clear", color = AlyaColors.ErrorRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            }
        )
    }
}
