package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun JarvisOrb(
    modifier: Modifier = Modifier,
    size: Dp = 156.dp,
    active: Boolean = false,
    speaking: Boolean = false,
    listening: Boolean = false,
    rmsLevel: Float = 0f
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary

    val accent = when {
        speaking -> secondary
        listening -> primary
        active -> primary
        else -> primary
    }

    val transition = rememberInfiniteTransition(label = "jarvis_orb")
    val outerAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when {
                    listening -> 3200
                    speaking -> 3800
                    active -> 4500
                    else -> 15000
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "outer_angle"
    )
    val midAngle by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (active || speaking || listening) 2900 else 10500,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "mid_angle"
    )
    val tickAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 28000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "tick_angle"
    )
    val pulseA by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (listening || speaking) 1600 else 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_a"
    )
    val pulseB by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (listening || speaking) 1600 else 2800,
                delayMillis = if (listening || speaking) 800 else 1400,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_b"
    )
    val breathe by transition.animateFloat(
        initialValue = 0.96f,
        targetValue = if (active || speaking || listening) 1.07f else 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (active || speaking || listening) 880 else 2400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )
    val rmsScale by animateFloatAsState(
        targetValue = 1f + (rmsLevel.coerceIn(0f, 1f) * 0.16f),
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 420f),
        label = "rms_scale"
    )

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_jarvis_core_1798701788455)
    } else {
        null
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val center = Offset(w / 2f, h / 2f)
            val radius = minOf(w, h) / 2f

            // Ambient radial plasma glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accent.copy(alpha = if (active || speaking || listening) 0.42f else 0.22f),
                        tertiary.copy(alpha = 0.12f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius * (1.02f + rmsLevel * 0.12f)
                ),
                radius = radius * (1.02f + rmsLevel * 0.12f),
                center = center
            )

            // Sonar expanding radar rings during active / voice states
            if (listening || speaking || active) {
                listOf(pulseA, pulseB).forEach { p ->
                    val r = radius * (0.68f + p * 0.34f)
                    val a = (1f - p) * (if (listening || speaking) 0.55f else 0.28f)
                    drawCircle(
                        color = accent.copy(alpha = a),
                        radius = r,
                        center = center,
                        style = Stroke(width = (2.4f * (1f - p)).coerceAtLeast(0.8f))
                    )
                }
            }

            // Outer precision compass degree ticks
            rotate(tickAngle, pivot = center) {
                val tickCount = 36
                val outerR = radius * 0.96f
                for (i in 0 until tickCount) {
                    val isMajor = i % 3 == 0
                    val innerR = radius * (if (isMajor) 0.89f else 0.925f)
                    val rad = (i * (360.0 / tickCount)) * PI / 180.0
                    val start = Offset(
                        center.x + (innerR * cos(rad)).toFloat(),
                        center.y + (innerR * sin(rad)).toFloat()
                    )
                    val end = Offset(
                        center.x + (outerR * cos(rad)).toFloat(),
                        center.y + (outerR * sin(rad)).toFloat()
                    )
                    drawLine(
                        color = (if (isMajor) accent else primary).copy(
                            alpha = if (isMajor) 0.65f else 0.24f
                        ),
                        start = start,
                        end = end,
                        strokeWidth = if (isMajor) 2.2f else 1.1f,
                        cap = StrokeCap.Round
                    )
                }
            }

            // Rotating segmented ARC ring 1
            rotate(outerAngle, pivot = center) {
                val strokeW = (radius * 0.036f).coerceAtLeast(2.5f)
                val pad = radius * 0.12f
                val arcSize = Size(w - pad * 2f, h - pad * 2f)
                drawArc(
                    color = accent.copy(alpha = 0.92f),
                    startAngle = 0f,
                    sweepAngle = 78f,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
                drawArc(
                    color = secondary.copy(alpha = 0.72f),
                    startAngle = 148f,
                    sweepAngle = 46f,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = arcSize,
                    style = Stroke(width = strokeW * 0.72f, cap = StrokeCap.Round)
                )
                drawArc(
                    color = primary.copy(alpha = 0.55f),
                    startAngle = 242f,
                    sweepAngle = 64f,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = arcSize,
                    style = Stroke(width = strokeW * 0.8f, cap = StrokeCap.Round)
                )
            }

            // Counter-rotating inner harmonic ring 2
            rotate(midAngle, pivot = center) {
                val strokeW = (radius * 0.024f).coerceAtLeast(1.8f)
                val pad = radius * 0.20f
                val arcSize = Size(w - pad * 2f, h - pad * 2f)
                drawArc(
                    color = tertiary.copy(alpha = 0.70f),
                    startAngle = 24f,
                    sweepAngle = 112f,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
                drawArc(
                    color = accent.copy(alpha = 0.45f),
                    startAngle = 200f,
                    sweepAngle = 98f,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
            }
        }

        AsyncImage(
            model = R.drawable.img_jarvis_core_1798701788455,
            contentDescription = "هسته هوشمند جارویس",
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size * 0.65f)
                .scale(breathe * rmsScale)
                .clip(CircleShape)
        )
    }
}
