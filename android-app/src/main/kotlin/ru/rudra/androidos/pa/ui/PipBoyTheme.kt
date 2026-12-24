package ru.rudra.androidos.pa.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Shared Pip-Boy visual tokens. The production screens apply them through
 * [PipBoyTheme] themselves, so the runtime look does not depend on the host
 * wrapping its content in a theme (MainActivity stays free to choose its own
 * root). The palette follows the CaptureWidget amber (0xFFFFB300) on a
 * near-black background — one CRT-style language for widget, app and Studio.
 */
object PipBoyTokens {
    val Amber = Color(0xFFFFB300)
    val AmberMuted = Color(0xFFC9931F)
    val OnAmber = Color(0xFF221700)

    val Background = Color(0xFF0E1116)
    val Surface = Color(0xFF171B22)
    val SurfaceHigh = Color(0xFF232833)
    val Outline = Color(0xFF3A4150)

    val TextPrimary = Color(0xFFECEFF4)
    val TextSecondary = Color(0xFF9AA3B2)

    val Danger = Color(0xFFE5544B)
    val DangerContainer = Color(0xFF3A1714)
    val OnDangerContainer = Color(0xFFFFB4AB)

    val AmberContainer = Color(0xFF3A2E10)
    val OnAmberContainer = Color(0xFFFFD97A)
}

/** Dark color scheme for the production surfaces: amber accents on near-black. */
fun pipBoyColorScheme() = darkColorScheme(
    primary = PipBoyTokens.Amber,
    onPrimary = PipBoyTokens.OnAmber,
    primaryContainer = PipBoyTokens.AmberContainer,
    onPrimaryContainer = PipBoyTokens.OnAmberContainer,
    secondary = PipBoyTokens.AmberMuted,
    onSecondary = PipBoyTokens.OnAmber,
    secondaryContainer = PipBoyTokens.AmberContainer,
    onSecondaryContainer = PipBoyTokens.OnAmberContainer,
    tertiary = PipBoyTokens.Amber,
    onTertiary = PipBoyTokens.OnAmber,
    tertiaryContainer = PipBoyTokens.AmberContainer,
    onTertiaryContainer = PipBoyTokens.OnAmberContainer,
    background = PipBoyTokens.Background,
    onBackground = PipBoyTokens.TextPrimary,
    surface = PipBoyTokens.Surface,
    onSurface = PipBoyTokens.TextPrimary,
    surfaceVariant = PipBoyTokens.SurfaceHigh,
    onSurfaceVariant = PipBoyTokens.TextSecondary,
    error = PipBoyTokens.Danger,
    onError = Color(0xFF2A0B08),
    errorContainer = PipBoyTokens.DangerContainer,
    onErrorContainer = PipBoyTokens.OnDangerContainer,
    outline = PipBoyTokens.Outline,
    outlineVariant = PipBoyTokens.SurfaceHigh,
)

/**
 * Wraps content into the production Pip-Boy scheme. Applied inside every
 * production screen (Inbox/Today/Tasks), so Studio previews show the real
 * look even when its own chrome is toggled to the light theme.
 */
@Composable
fun PipBoyTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = pipBoyColorScheme(), content = content)
}
