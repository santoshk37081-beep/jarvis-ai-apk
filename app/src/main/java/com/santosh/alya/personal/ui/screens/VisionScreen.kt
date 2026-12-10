package com.santosh.alya.personal.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.santosh.alya.personal.ui.theme.*
import java.io.File

@Composable
fun VisionScreen(
    visionUri: Uri?,
    visionResult: String,
    visionBusy: Boolean,
    visionReady: Boolean,
    onSetImage: (Uri?) -> Unit,
    onRunVision: (String) -> Unit,
    onSaveResult: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    val ctx = LocalContext.current
    var cameraTempUri by remember { mutableStateOf<Uri?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onSetImage(uri) }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { ok -> if (ok && cameraTempUri != null) onSetImage(cameraTempUri) }

    val launchCamera = {
        val file = File(ctx.cacheDir, "vision_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        cameraTempUri = uri
        cameraLauncher.launch(uri)
    }

    val camPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchCamera()
        else Toast.makeText(ctx, "Camera permission is required to capture photos.", Toast.LENGTH_SHORT).show()
    }

    val openCameraSafely = {
        val granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) launchCamera() else camPermLauncher.launch(Manifest.permission.CAMERA)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.PhotoCamera, contentDescription = null, tint = AlyaColors.NeonCyan)
                Spacer(Modifier.width(8.dp))
                Text("ALYA Vision", color = AlyaColors.WhiteText, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = AlyaColors.NeonCyan)
            }
        }

        if (!visionReady) {
            Spacer(Modifier.height(6.dp))
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                borderColor = AlyaColors.ErrorRed
            ) {
                Text(
                    "Vision Engine Offline: Configure Gemini API Key & Internet in Settings.",
                    color = AlyaColors.ErrorRed,
                    fontSize = 11.5.sp
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Camera / Image Preview Frame
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(AlyaColors.CardBg)
                .border(1.5.dp, AlyaColors.NeonCyan.copy(alpha = 0.7f), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (visionUri != null) {
                AsyncImage(
                    model = visionUri,
                    contentDescription = "Vision Preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.CenterFocusWeak, contentDescription = null, tint = AlyaColors.NeonCyan, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("Select Gallery Image or Capture Photo", color = AlyaColors.SecondaryText, fontSize = 12.sp)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Camera | Gallery Switcher
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(AlyaColors.CardBg)
                    .border(1.dp, AlyaColors.NeonCyan.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    .clickable { openCameraSafely() },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.PhotoCamera, contentDescription = null, tint = AlyaColors.NeonCyan, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Camera", color = AlyaColors.WhiteText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(AlyaColors.CardBg)
                    .border(1.dp, AlyaColors.ElectricBlue.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                    .clickable {
                        galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Image, contentDescription = null, tint = AlyaColors.NeonCyan, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Gallery", color = AlyaColors.WhiteText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(Modifier.height(12.dp))

        // 4 Functional Vision Rows
        VisionOptionRow(Icons.Outlined.ImageSearch, "Analyze Image") {
            onRunVision("Analyze this image thoroughly: identify key objects, context, and actionable insights.")
        }
        Spacer(Modifier.height(8.dp))
        VisionOptionRow(Icons.Outlined.TextSnippet, "Read Text (OCR)") {
            onRunVision("Extract and transcribe every visible text in this image accurately.")
        }
        Spacer(Modifier.height(8.dp))
        VisionOptionRow(Icons.Outlined.AutoAwesome, "Describe Image") {
            onRunVision("Give a clear, detailed description of this image in simple language.")
        }
        Spacer(Modifier.height(8.dp))
        VisionOptionRow(Icons.Outlined.Description, "Scan Document") {
            onRunVision("Scan this document image, extract structured key fields/dates/amounts, and summarize it.")
        }

        if (visionBusy) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = AlyaColors.NeonCyan, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Analyzing image with Vision AI...", color = AlyaColors.NeonCyan, fontSize = 13.sp)
            }
        }

        if (visionResult.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            GlassCard(modifier = Modifier.fillMaxWidth(), shape = SoftCardShape) {
                Text("Vision Result", color = AlyaColors.NeonCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(visionResult, color = AlyaColors.WhiteText, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(onClick = { onSaveResult(visionResult) }) {
                        Text("Save Result", color = AlyaColors.SuccessGreen)
                    }
                    TextButton(onClick = { onSetImage(null) }) {
                        Text("Remove Image", color = AlyaColors.ErrorRed)
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Bottom Capture / Retake Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AlyaColors.CardBg)
                    .border(1.dp, AlyaColors.NeonCyan.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            ) {
                Icon(Icons.Outlined.Image, contentDescription = "Select Image", tint = AlyaColors.WhiteText)
            }

            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(AlyaColors.WhiteText, AlyaColors.NeonCyan)))
                    .border(3.dp, AlyaColors.ElectricBlue, CircleShape)
                    .clickable { openCameraSafely() }
            )

            IconButton(
                onClick = { openCameraSafely() },
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AlyaColors.CardBg)
                    .border(1.dp, AlyaColors.NeonCyan.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Retake Photo", tint = AlyaColors.WhiteText)
            }
        }
    }
}

@Composable
private fun VisionOptionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(BevelCardShape)
            .background(AlyaColors.CardBg)
            .border(1.dp, AlyaColors.ElectricBlue.copy(alpha = 0.6f), BevelCardShape)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = label, tint = AlyaColors.NeonCyan, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(label, color = AlyaColors.WhiteText, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = AlyaColors.SecondaryText)
    }
}
