package com.santosh.alya.personal.avatar

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.santosh.alya.personal.ui.theme.AlyaColors

data class AvatarConfig(
    val uriString: String? = null,
    val scale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
)

object AvatarManager {
    private const val PREFS = "alya_personal_prefs"
    private const val KEY_URI = "avatar_uri"
    private const val KEY_SCALE = "avatar_scale"
    private const val KEY_OX = "avatar_offset_x"
    private const val KEY_OY = "avatar_offset_y"

    fun load(context: Context): AvatarConfig {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return AvatarConfig(
            uriString = p.getString(KEY_URI, null),
            scale = p.getFloat(KEY_SCALE, 1f).coerceIn(1f, 2.5f),
            offsetX = p.getFloat(KEY_OX, 0f).coerceIn(-120f, 120f),
            offsetY = p.getFloat(KEY_OY, 0f).coerceIn(-120f, 120f)
        )
    }

    fun save(context: Context, uri: Uri?, scale: Float, offsetX: Float, offsetY: Float): AvatarConfig {
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {}
        }
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        p.edit()
            .putString(KEY_URI, uri?.toString())
            .putFloat(KEY_SCALE, scale.coerceIn(1f, 2.5f))
            .putFloat(KEY_OX, offsetX.coerceIn(-120f, 120f))
            .putFloat(KEY_OY, offsetY.coerceIn(-120f, 120f))
            .apply()
        return load(context)
    }

    fun clearToDefault(context: Context): AvatarConfig {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        p.edit()
            .remove(KEY_URI)
            .putFloat(KEY_SCALE, 1f)
            .putFloat(KEY_OX, 0f)
            .putFloat(KEY_OY, 0f)
            .apply()
        return AvatarConfig()
    }
}

@Composable
fun AlyaAvatarImage(
    config: AvatarConfig,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    contentScale: ContentScale = ContentScale.Crop,
    showPlaceholderLabel: Boolean = false
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.radialGradient(
                    listOf(
                        AlyaColors.ElectricBlue.copy(alpha = 0.45f),
                        AlyaColors.CardBg,
                        AlyaColors.PrimaryBg
                    )
                )
            )
            .border(1.5.dp, AlyaColors.NeonCyan.copy(alpha = 0.7f), shape),
        contentAlignment = Alignment.Center
    ) {
        if (!config.uriString.isNullOrBlank()) {
            AsyncImage(
                model = Uri.parse(config.uriString),
                contentDescription = "ALYA Avatar",
                contentScale = contentScale,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = config.scale,
                        scaleY = config.scale,
                        translationX = config.offsetX,
                        translationY = config.offsetY
                    )
            )
        } else {
            // Default futuristic holographic placeholder (not baked into background)
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = AlyaColors.NeonCyan.copy(alpha = 0.20f),
                    radius = size.minDimension * 0.36f
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = if (showPlaceholderLabel) Icons.Outlined.AutoAwesome else Icons.Outlined.Person,
                    contentDescription = "Default ALYA Avatar",
                    tint = AlyaColors.NeonCyan,
                    modifier = Modifier.size(if (showPlaceholderLabel) 46.dp else 24.dp)
                )
                if (showPlaceholderLabel) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "ALYA AVATAR",
                        color = AlyaColors.WhiteText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tap to choose character from Gallery",
                        color = AlyaColors.SecondaryText,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}
