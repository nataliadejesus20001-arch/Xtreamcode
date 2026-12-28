package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class BroadcastColors(
    val liveGreen: Color = LiveEmerald,
    val liveGreenContainer: Color = LiveEmeraldContainer,
    val warningAmber: Color = BroadcastAmber,
    val warningAmberContainer: Color = BroadcastAmberContainer,
    val offlineRed: Color = SignalCrimson,
    val offlineRedContainer: Color = SignalCrimsonContainer,
    val accentViolet: Color = ElectricViolet,
    val accentVioletContainer: Color = ElectricVioletContainer,
    val borderSubtle: Color = SubtleBorder,
    val borderStrong: Color = StrongBorder,
    val textMuted: Color = TextMuted,
    val surfaceElevated: Color = ElevatedNavySurface
)

val LocalBroadcastColors = staticCompositionLocalOf { BroadcastColors() }

private val DarkBroadcastColorScheme = darkColorScheme(
    primary = SignalCyan,
    onPrimary = OnCyanDark,
    primaryContainer = SignalCyanContainer,
    onPrimaryContainer = SignalCyan,
    secondary = LiveEmerald,
    onSecondary = Color(0xFF022C22),
    secondaryContainer = LiveEmeraldContainer,
    onSecondaryContainer = LiveEmerald,
    tertiary = BroadcastAmber,
    onTertiary = Color(0xFF2B1B02),
    tertiaryContainer = BroadcastAmberContainer,
    onTertiaryContainer = BroadcastAmber,
    error = SignalCrimson,
    onError = Color(0xFF2D0709),
    errorContainer = SignalCrimsonContainer,
    onErrorContainer = SignalCrimson,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = DeepNavySurface,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedNavySurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = DeepNavySurface,
    surfaceContainer = ElevatedNavySurface,
    surfaceContainerHigh = HighNavySurface,
    surfaceContainerHighest = HighNavySurface,
    outline = StrongBorder,
    outlineVariant = SubtleBorder
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun XtreamCoreTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalBroadcastColors provides BroadcastColors()) {
        MaterialTheme(
            colorScheme = DarkBroadcastColorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
