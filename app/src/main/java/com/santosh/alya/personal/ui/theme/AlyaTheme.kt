package com.santosh.alya.personal.ui.theme

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

object AlyaColors {
    val PrimaryBg = Color(0xFF050B24)
    val SecondaryBg = Color(0xFF081638)
    val CardBg = Color(0xFF102451)
    val CardBgGlass = Color(0xCC102451)
    val ElectricBlue = Color(0xFF2F6BFF)
    val NeonCyan = Color(0xFF4FE3FF)
    val PurpleGlow = Color(0xFF9B5CFF)
    val WhiteText = Color(0xFFFFFFFF)
    val SecondaryText = Color(0xFFA9C8EF)
    val SuccessGreen = Color(0xFF22E6A8)
    val ErrorRed = Color(0xFFFF536B)
}

enum class AnimationQuality { LOW, MEDIUM, HIGH }

private val AlyaDarkScheme = darkColorScheme(
    primary = AlyaColors.ElectricBlue,
    secondary = AlyaColors.NeonCyan,
    tertiary = AlyaColors.PurpleGlow,
    background = AlyaColors.PrimaryBg,
    surface = AlyaColors.SecondaryBg,
    surfaceVariant = AlyaColors.CardBg,
    onPrimary = AlyaColors.WhiteText,
    onBackground = AlyaColors.WhiteText,
    onSurface = AlyaColors.WhiteText,
    onSurfaceVariant = AlyaColors.SecondaryText,
    error = AlyaColors.ErrorRed
)

@Composable
fun AlyaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AlyaDarkScheme,
        content = content
    )
}

val BevelCardShape: Shape = CutCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 14.dp, bottomEnd = 14.dp)
val SoftCardShape: Shape = RoundedCornerShape(18.dp)

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = BevelCardShape,
    borderColor: Color = AlyaColors.NeonCyan.copy(alpha = 0.55f),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val bgBrush = Brush.verticalGradient(
        listOf(
            AlyaColors.CardBg.copy(alpha = 0.90f),
            AlyaColors.SecondaryBg.copy(alpha = 0.94f)
        )
    )
    Column(
        modifier = modifier
            .clip(shape)
            .background(bgBrush)
            .border(1.dp, borderColor, shape)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(14.dp),
        content = content
    )
}

@Composable
fun FuturisticBackground(
    animationQuality: AnimationQuality,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "bgParticles")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (animationQuality == AnimationQuality.HIGH) 14000 else 22000, easing = LinearEasing)
        ),
        label = "particlePhase"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(AlyaColors.PrimaryBg, AlyaColors.SecondaryBg, AlyaColors.PrimaryBg)
                )
            )
    ) {
        if (animationQuality != AnimationQuality.LOW) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val count = if (animationQuality == AnimationQuality.HIGH) 22 else 10
                val rad = Math.toRadians(phase.toDouble())
                for (i in 0 until count) {
                    val fx = ((i * 73) % 100) / 100f
                    val fy = ((i * 41) % 100) / 100f
                    val dx = (sin(rad + i) * 14f).toFloat()
                    val dy = (cos(rad + i * 0.7) * 14f).toFloat()
                    drawCircle(
                        color = if (i % 3 == 0) AlyaColors.PurpleGlow.copy(alpha = 0.28f) else AlyaColors.NeonCyan.copy(alpha = 0.22f),
                        radius = if (i % 4 == 0) 3.5f else 2f,
                        center = Offset(size.width * fx + dx, size.height * fy + dy)
                    )
                }
                // Subtle horizon glow
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(AlyaColors.ElectricBlue.copy(alpha = 0.16f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.34f),
                        radius = size.width * 0.65f
                    ),
                    radius = size.width * 0.65f,
                    center = Offset(size.width * 0.5f, size.height * 0.34f)
                )
            }
        }
        content()
    }
}

@Composable
fun AnimatedNeonRings(
    isActive: Boolean,
    animationQuality: AnimationQuality,
    ringSize: Dp = 200.dp,
    accentColor: Color = AlyaColors.NeonCyan,
    centerContent: @Composable BoxScope.() -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "neonRings")
    val pulse by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = if (isActive) 1.07f else 1.01f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isActive) 900 else 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val rot by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isActive) 4500 else 11000, easing = LinearEasing)
        ),
        label = "rot"
    )

    Box(
        modifier = Modifier.size(ringSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = (size.minDimension / 2f) * if (animationQuality == AnimationQuality.LOW) 1f else pulse
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(accentColor.copy(alpha = 0.24f), AlyaColors.PurpleGlow.copy(alpha = 0.10f), Color.Transparent)
                ),
                radius = r
            )
            drawCircle(
                color = accentColor.copy(alpha = 0.65f),
                radius = r * 0.86f,
                style = Stroke(width = 3.5f)
            )
            drawCircle(
                color = AlyaColors.ElectricBlue.copy(alpha = 0.45f),
                radius = r * 0.96f,
                style = Stroke(width = 2f)
            )
            if (animationQuality != AnimationQuality.LOW) {
                val angle = Math.toRadians(rot.toDouble())
                val ox = center.x + (r * 0.86f * cos(angle)).toFloat()
                val oy = center.y + (r * 0.86f * sin(angle)).toFloat()
                drawCircle(color = AlyaColors.WhiteText, radius = 5f, center = Offset(ox, oy))
            }
        }
        centerContent()
    }
}

@Composable
fun AudioWaveformBars(
    isActive: Boolean,
    barCount: Int = 18,
    color: Color = AlyaColors.NeonCyan,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "wave")
    val tick by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 6.283f,
        animationSpec = infiniteRepeatable(animation = tween(1200, easing = LinearEasing)),
        label = "waveTick"
    )
    Row(
        modifier = modifier.height(34.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until barCount) {
            val amp = if (isActive) {
                (0.25f + 0.75f * kotlin.math.abs(sin(tick + i * 0.55f))).coerceIn(0.2f, 1f)
            } else {
                (0.18f + 0.22f * kotlin.math.abs(sin(i * 0.8f))).coerceIn(0.18f, 0.4f)
            }
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight(amp)
                    .clip(CircleShape)
                    .background(if (i % 3 == 0) AlyaColors.PurpleGlow else color)
            )
        }
    }
}
