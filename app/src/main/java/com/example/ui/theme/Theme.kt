package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val ObsidianColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnElectricCyan,
    primaryContainer = ElectricCyanDim,
    onPrimaryContainer = OnElectricCyanContainer,
    secondary = SignalEmerald,
    onSecondary = OnSignalEmerald,
    secondaryContainer = SignalEmeraldDim,
    onSecondaryContainer = OnSignalEmeraldContainer,
    tertiary = WarmAmber,
    onTertiary = OnWarmAmber,
    tertiaryContainer = WarmAmberDim,
    onTertiaryContainer = OnWarmAmberContainer,
    error = SignalCoral,
    onError = OnSignalCoral,
    errorContainer = SignalCoralDim,
    onErrorContainer = OnSignalCoralContainer,
    background = ObsidianVoid,
    onBackground = TextPrimary,
    surface = ConsoleBase,
    onSurface = TextPrimary,
    surfaceVariant = ConsoleSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ConsoleSurfaceLow,
    surfaceContainer = ConsoleSurface,
    surfaceContainerHigh = ConsoleSurfaceHigh,
    surfaceContainerHighest = ConsoleSurfaceHighest,
    outline = HairlineStrong,
    outlineVariant = HairlineSubtle
)

private val ConsoleShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun PocketLmTheme(content: @Composable () -> Unit) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = ObsidianColorScheme,
        typography = AppTypography,
        shapes = ConsoleShapes,
        content = content
    )
}
