package dev.confusionengine.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// ---------------------------------------------------------------------------
// Confusion Engine design tokens (from the official brand spec)
// ---------------------------------------------------------------------------

/** Void Black — main background. */
val VOID_BLACK = Color(0xFF080808)

/** Ink Black — cards and panels. */
val INK_BLACK = Color(0xFF111111)

/** Graphite — secondary surfaces. */
val GRAPHITE = Color(0xFF1B1B1F)

/** Charcoal — borders and dividers. */
val CHARCOAL = Color(0xFF29292F)

/** Primary text. */
val TEXT_PRIMARY = Color(0xFFF5F1EB)

/** Secondary text. */
val TEXT_SECONDARY = Color(0xFFA5A0A0)

/** Electric Magenta — primary accent. */
val ACCENT_MAGENTA = Color(0xFFFF00A8)

/** Inferno Orange — highlights. */
val ACCENT_ORANGE = Color(0xFFFF6500)

/** Acid Yellow — attention elements. */
val ACCENT_YELLOW = Color(0xFFF5FF00)

/** Radioactive Green — primary interactive accent. */
val ACCENT_GREEN = Color(0xFF39FF14)

/** Electric Cyan — secondary accent. */
val ACCENT_CYAN = Color(0xFF00E5FF)

/** Ultraviolet — special highlights. */
val ACCENT_VIOLET = Color(0xFF9D00FF)

/** The neon rainbow accents. */
val RAINBOW = listOf(
    ACCENT_MAGENTA,
    ACCENT_ORANGE,
    ACCENT_YELLOW,
    ACCENT_GREEN,
    ACCENT_CYAN,
    ACCENT_VIOLET,
)

/** Signal red for failures. Distinct from the magenta accent. */
val SIGNAL_RED = Color(0xFFFF3B5C)

private val ConfusionEngineColors = darkColorScheme(
    primary = ACCENT_GREEN,
    onPrimary = Color(0xFF080808),
    secondary = ACCENT_CYAN,
    onSecondary = Color(0xFF080808),
    background = VOID_BLACK,
    onBackground = TEXT_PRIMARY,
    surface = INK_BLACK,
    onSurface = TEXT_PRIMARY,
    surfaceVariant = GRAPHITE,
    onSurfaceVariant = TEXT_SECONDARY,
    error = SIGNAL_RED,
    onError = Color(0xFF080808),
    errorContainer = Color(0xFF3A0C16),
    onErrorContainer = Color(0xFFFFC2CB),
)

@Composable
fun ConfusionEngineTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = ConfusionEngineColors, content = content)
}
