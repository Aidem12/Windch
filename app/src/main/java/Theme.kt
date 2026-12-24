package io.github.aidem12.caratulas

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

// The look: dark, rounded and blurred (WavesApp's).
object Palette {
    val Accent = Color(0xFFFA2D48)
    val Background = Color(0xFF0B0B0D)
    val Surface = Color(0xFF1C1C1E)
    val Raised = Color(0xFF2C2C2E)
    val Fill = Color(0x3D767680)          // rgba(118, 118, 128, .24)
    val Sub = Color(0x99EBEBF5)           // rgba(235, 235, 245, .6)
    val Dim = Color(0x61EBEBF5)           // rgba(235, 235, 245, .38)
    val Line = Color(0x12FFFFFF)
    val Pressed = Color(0x21FFFFFF)
}

private val scheme = darkColorScheme(
    primary = Palette.Accent,
    onPrimary = Color.White,
    secondary = Palette.Accent,
    background = Palette.Background,
    onBackground = Color.White,
    surface = Palette.Surface,
    onSurface = Color.White,
    surfaceVariant = Palette.Raised,
    onSurfaceVariant = Palette.Sub,
    surfaceContainer = Palette.Surface,
    surfaceContainerHigh = Palette.Raised,
    surfaceContainerHighest = Palette.Raised,
    surfaceContainerLow = Palette.Surface,
    outline = Palette.Dim,
)

/**
 * Text and icons are white unless they say otherwise. Without this, text with no color of its own came
 * out black (Material's default outside a Surface), which can hardly be seen on the dark background.
 */
@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(
            LocalContentColor provides Color.White,
            LocalTextStyle provides LocalTextStyle.current.copy(color = Color.White),
            content = content,
        )
    }
}
