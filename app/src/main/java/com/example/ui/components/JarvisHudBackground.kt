package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.min

/**
 * Ambient ARC-HUD background canvas with subtle rotating holographic reticles,
 * soft radial plasma drift, and delicate scanline glow.
 */
@Composable
fun JarvisHudBackground(
    modifier: Modifier = Modifier,
    intense: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val bg = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary

    val transition = rememberInfiniteTransition(label = "hud_bg")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hud_drift"
    )
    val reticleAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 42000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "hud_reticle"
    )
    val scanY by transition.animateFloat(
        initialValue = -0.1f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (intense) 3800 else 7200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "hud_scan"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bg)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val minDim = min(w, h)
            val center = Offset(w * 0.5f, h * (if (intense) 0.36f else 0.42f))

            // Top ambient plasma bloom
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primary.copy(alpha = (if (intense) 0.16f else 0.08f) + drift * 0.03f),
                        tertiary.copy(alpha = 0.04f),
                        Color.Transparent
                    ),
                    center = Offset(w * (0.35f + 0.3f * drift), h * 0.18f),
                    radius = minDim * 0.85f
                ),
                center = Offset(w * (0.35f + 0.3f * drift), h * 0.18f),
                radius = minDim * 0.85f
            )

            // Secondary warm telemetry corner bloom
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        secondary.copy(alpha = if (intense) 0.10f else 0.04f),
                        Color.Transparent
                    ),
                    center = Offset(w * (0.85f - 0.2f * drift), h * 0.78f),
                    radius = minDim * 0.65f
                ),
                center = Offset(w * (0.85f - 0.2f * drift), h * 0.78f),
                radius = minDim * 0.65f
            )

            // Ultra-fine concentric holographic grid rings
            val ringAlpha = if (intense) 0.12f else 0.055f
            drawCircle(
                color = primary.copy(alpha = ringAlpha),
                radius = minDim * 0.46f,
                center = center,
                style = Stroke(width = 1f)
            )
            rotate(reticleAngle, pivot = center) {
                drawCircle(
                    color = primary.copy(alpha = ringAlpha * 1.15f),
                    radius = minDim * 0.56f,
                    center = center,
                    style = Stroke(
                        width = 1.2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 22f), 0f)
                    )
                )
            }

            // Delicate horizontal holographic scanline
            val yPos = h * scanY
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        primary.copy(alpha = if (intense) 0.08f else 0.03f),
                        Color.Transparent
                    ),
                    startY = yPos - 70f,
                    endY = yPos + 70f
                ),
                topLeft = Offset(0f, yPos - 70f),
                size = androidx.compose.ui.geometry.Size(w, 140f)
            )
        }
        content()
    }
}
