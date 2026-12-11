package dev.confusionengine.app.ui

import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.confusionengine.app.R

/**
 * Onix, the Confusion Engine mascot. Every mood is one static illustration:
 * the mascot reacts to app state and never animates on its own.
 */
enum class OnixMood(@DrawableRes val art: Int, val description: String) {
    IDLE(R.drawable.onix_idle, "Onix, the Confusion Engine mascot, waiting"),
    CURIOUS(R.drawable.onix_curious, "Onix looking curious"),
    THINKING(R.drawable.onix_thinking, "Onix thinking"),
    EXCITED(R.drawable.onix_excited, "Onix excited"),
    CHEER(R.drawable.onix_cheer, "Onix cheering"),
    CONFUSED(R.drawable.onix_confused, "Onix confused"),
    ERROR(R.drawable.onix_error, "Onix looking annoyed"),
    SLEEPING(R.drawable.onix_sleeping, "Onix asleep"),
}

@Composable
fun OnixMascot(
    mood: OnixMood,
    modifier: Modifier = Modifier,
    size: Dp? = null,
    decorative: Boolean = false,
) {
    // Callers either pin a size or hand over a fill/aspectRatio modifier; the
    // art is square, so ContentScale.Fit keeps it undistorted either way.
    val sized = if (size != null) modifier.size(size) else modifier
    Image(
        painter = painterResource(mood.art),
        contentDescription = if (decorative) null else mood.description,
        modifier = sized,
        contentScale = ContentScale.Fit,
    )
}

/**
 * True when the user has turned animations off system-wide ("Remove
 * animations" in accessibility settings). Evaluated once per composition.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }.getOrDefault(1f) == 0f
    }
}
