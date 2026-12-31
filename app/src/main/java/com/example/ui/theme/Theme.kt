package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.ThemeMode

private val JarvisDarkColorScheme = darkColorScheme(
    primary = ArcCyan,
    onPrimary = Color(0xFF02161E),
    primaryContainer = ArcCyanSoft,
    onPrimaryContainer = Color(0xFF9DF2FF),
    secondary = TelemetryAmber,
    onSecondary = Color(0xFF281A00),
    secondaryContainer = TelemetryAmberSoft,
    onSecondaryContainer = Color(0xFFFFE082),
    tertiary = CobaltBlue,
    onTertiary = Color.White,
    background = MidnightCanvas,
    onBackground = TextPrimaryDark,
    surface = DeepNavySurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ElevatedGlass,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = MidnightCanvas,
    surfaceContainerLow = DeepNavySurface,
    surfaceContainer = ElevatedGlass,
    surfaceContainerHigh = ElevatedGlassHigh,
    surfaceContainerHighest = Color(0xFF1E3054),
    outline = GlassBorder,
    outlineVariant = Color(0xFF162541),
    error = AlertRed,
    onError = Color.White
)

private val JarvisLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = Color.White,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = Color(0xFF002D38),
    secondary = LightSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE7B8),
    onSecondaryContainer = Color(0xFF341D00),
    tertiary = CobaltBlue,
    onTertiary = Color.White,
    background = LightCanvas,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightElevated,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightCanvas,
    surfaceContainer = LightElevated,
    surfaceContainerHigh = LightElevatedHigh,
    surfaceContainerHighest = Color(0xFFD0DFEF),
    outline = LightBorder,
    outlineVariant = Color(0xFFDCE6F4),
    error = Color(0xFFDC2626),
    onError = Color.White
)

private val JarvisShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun JarvisTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> JarvisDarkColorScheme
        else -> JarvisLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = JarvisTypography,
        shapes = JarvisShapes,
        content = content
    )
}
