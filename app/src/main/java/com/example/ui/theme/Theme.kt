package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

data class PulseExtraColors(
    val outgoingBubble: Color,
    val incomingBubble: Color,
    val seenBlue: Color,
    val onlineGreen: Color,
    val storyCoral: Color,
    val storyViolet: Color,
    val storyAmber: Color,
    val isDark: Boolean
)

val LocalPulseColors = staticCompositionLocalOf {
    PulseExtraColors(
        outgoingBubble = DarkOutgoingBubble,
        incomingBubble = DarkIncomingBubble,
        seenBlue = SeenBlue,
        onlineGreen = OnlineGreen,
        storyCoral = PulseCoral,
        storyViolet = PulseViolet,
        storyAmber = PulseAmber,
        isDark = true
    )
}

private val PulseDarkColorScheme = darkColorScheme(
    primary = PulseEmerald,
    onPrimary = Color(0xFF00241A),
    primaryContainer = Color(0xFF00513F),
    onPrimaryContainer = Color(0xFF8EF7D8),
    secondary = PulseCoral,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF4F1326),
    onSecondaryContainer = Color(0xFFFFD9E1),
    tertiary = PulseAmber,
    onTertiary = Color(0xFF2B1700),
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnBackground,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerLow = DarkSurface,
    surfaceContainerHigh = DarkSurfaceVariant,
    outline = DarkOutline,
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF3A0005)
)

private val PulseLightColorScheme = lightColorScheme(
    primary = PulseEmeraldDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC8F7EA),
    onPrimaryContainer = Color(0xFF002117),
    secondary = PulseCoral,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE3EC),
    onSecondaryContainer = Color(0xFF400016),
    tertiary = PulseAmber,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnBackground,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerLow = LightSurface,
    surfaceContainerHigh = LightSurfaceVariant,
    outline = LightOutline,
    error = Color(0xFFBA1A1A),
    onError = Color.White
)

private val PulseShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PulseGramTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) PulseDarkColorScheme else PulseLightColorScheme
    val extraColors = PulseExtraColors(
        outgoingBubble = if (darkTheme) DarkOutgoingBubble else LightOutgoingBubble,
        incomingBubble = if (darkTheme) DarkIncomingBubble else LightIncomingBubble,
        seenBlue = SeenBlue,
        onlineGreen = OnlineGreen,
        storyCoral = PulseCoral,
        storyViolet = PulseViolet,
        storyAmber = PulseAmber,
        isDark = darkTheme
    )

    CompositionLocalProvider(LocalPulseColors provides extraColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PulseTypography,
            shapes = PulseShapes,
            content = content
        )
    }
}
