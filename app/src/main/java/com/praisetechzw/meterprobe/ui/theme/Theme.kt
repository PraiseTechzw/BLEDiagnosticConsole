package com.praisetechzw.meterprobe.ui.theme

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

private val DarkColorScheme = darkColorScheme(
    primary = CyanAccent,
    onPrimary = OnAccentDark,
    primaryContainer = ColorTokens.PrimaryContainer,
    onPrimaryContainer = CyanAccent,
    secondary = TxGreen,
    onSecondary = OnAccentDark,
    secondaryContainer = ColorTokens.SecondaryContainer,
    onSecondaryContainer = TxGreen,
    tertiary = RxBlue,
    onTertiary = OnAccentDark,
    tertiaryContainer = ColorTokens.TertiaryContainer,
    onTertiaryContainer = RxBlue,
    background = DarkBackground,
    onBackground = TextPrimary,
    surface = DarkSurface,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceVariant,
    onSurfaceVariant = TextGray,
    surfaceContainerLowest = InsetWell,
    surfaceContainerLow = DarkBackground,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = SurfaceVariant,
    surfaceContainerHighest = SurfaceElevated,
    outline = OutlineGray,
    outlineVariant = SubtleDivider,
    error = ErrorRed,
    onError = OnAccentDark
)

private object ColorTokens {
    val PrimaryContainer = androidx.compose.ui.graphics.Color(0xFF0A2E38)
    val SecondaryContainer = androidx.compose.ui.graphics.Color(0xFF093129)
    val TertiaryContainer = androidx.compose.ui.graphics.Color(0xFF0E293B)
}

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BleDiagnosticTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
        }
    }

    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
