package com.rhythmcoders.riyasakhi.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

// Every surface is set, so nothing falls back to Material's default purple tints.
// surfaceContainerHighest is what cards use.
private val LightScheme = lightColorScheme(
    primary = Brand,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEFE0),
    onPrimaryContainer = Color(0xFF002115),
    secondary = Color(0xFF4A635A),
    secondaryContainer = Color(0xFFDDEDE5),
    onSecondaryContainer = Color(0xFF0C2018),
    background = Color(0xFFF4F7F5),
    surface = Color(0xFFF4F7F5),
    onSurfaceVariant = Color(0xFF47534D),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFEAF0ED),
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color.White,
    outline = Color(0xFF727D77),
    outlineVariant = Color(0xFFCBD5CF),
)
private val DarkScheme = darkColorScheme(
    primary = BrandDark,
    onPrimary = Color(0xFF003826),
    primaryContainer = Color(0xFF00513A),
    onPrimaryContainer = Color(0xFFCDEFE0),
    secondary = Color(0xFFB1CCC0),
    secondaryContainer = Color(0xFF30463D),
    onSecondaryContainer = Color(0xFFCDE9DC),
    background = Color(0xFF0F1412),
    surface = Color(0xFF0F1412),
    onSurfaceVariant = Color(0xFFBEC9C3),
    surfaceContainerLowest = Color(0xFF151C19),
    surfaceContainerLow = Color(0xFF1A221F),
    surfaceContainer = Color(0xFF1A221F),
    surfaceContainerHigh = Color(0xFF222B27),
    surfaceContainerHighest = Color(0xFF1C2522),
    outline = Color(0xFF89938D),
    outlineVariant = Color(0xFF3F4944),
)

private val AppShapes = Shapes(
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
)

private val LocalStatusColors = staticCompositionLocalOf { LightStatusColors }

object RiyasakhiColors {
    val status: StatusColors
        @Composable @ReadOnlyComposable get() = LocalStatusColors.current
}

@Composable
fun RiyasakhiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalStatusColors provides if (darkTheme) DarkStatusColors else LightStatusColors,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkScheme else LightScheme,
            shapes = AppShapes,
            content = content,
        )
    }
}
