package dev.confusionengine.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.confusionengine.app.R

/** First-run introduction. Skippable, shown once per install. */
@Composable
fun OnboardingDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("GENERATE. EXPLORE. GET LOST.") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Image(
                    painter = painterResource(R.drawable.wordmark),
                    contentDescription = "Confusion Engine",
                    modifier = Modifier.fillMaxWidth().height(112.dp),
                    alignment = Alignment.Center,
                    contentScale = ContentScale.Fit,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OnixMascot(mood = OnixMood.IDLE, size = 64.dp, decorative = true)
                    Text(
                        "Confusion Engine makes illustration on your phone, with no web wrapper.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text(
                    "Pick an engine in Settings: on-device ONNX, your own A1111/Forge server, " +
                        "or an OpenAI-compatible API with your own key.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "Prompts are checked for minor and real-person references. Generated images " +
                        "are not scanned by the app; the model you install carries its own license " +
                        "terms.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "Results are saved to Pictures/ConfusionEngine and appear in Gallery.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Start creating") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Skip") }
        },
    )
}
