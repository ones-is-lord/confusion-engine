package dev.confusionengine.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import dev.confusionengine.app.style.StylePresets

private data class PromptStarter(
    val title: String,
    val prompt: String,
)

private val starters = listOf(
    PromptStarter(
        "Rooftop chase at dusk",
        "A caped courier sprints across rain-slick rooftops, neon signs reflecting in puddles, " +
            "dynamic low-angle shot, dramatic speed lines",
    ),
    PromptStarter(
        "Quiet ramen counter",
        "A lone traveler at a late-night ramen counter, steam curling under warm lantern light, " +
            "cozy slice-of-life mood, soft rim lighting",
    ),
    PromptStarter(
        "Mecha standoff",
        "Two weathered mecha face each other in a flooded industrial yard, sparks and spray, " +
            "heavy ink shadows, cinematic wide shot",
    ),
    PromptStarter(
        "Forest shrine",
        "An overgrown forest shrine at dawn, paper lanterns and moss-covered stone, " +
            "dappled light through cedar branches, painterly illustration",
    ),
    PromptStarter(
        "Space-station market",
        "A crowded orbital market lit by holographic signs, traders and cargo drones, " +
            "busy composition, retro-futurist detail",
    ),
    PromptStarter(
        "Character sheet",
        "Full-body character sheet of an original masked vigilante, front and three-quarter view, " +
            "clean lineart, flat cel colors, neutral background",
    ),
)

@Composable
fun ExplorePane(state: UiState, viewModel: ConfusionEngineViewModel) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // The pixel question mark is Explore's mark: discovery, not help.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.pixel_question_mark),
                contentDescription = null,
                modifier = Modifier.size(46.dp),
                contentScale = ContentScale.Fit,
            )
            Column {
                Text("Explore", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Prompt starters and style presets. Tap one to load it into Create.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        SectionLabel("Featured styles")
        StylePresets.all.forEach { preset ->
            Panel {
                Text(preset.label, style = MaterialTheme.typography.titleSmall)
                Text(
                    preset.positive,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${preset.steps} steps · CFG ${preset.guidance}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = {
                        viewModel.setStyle(preset.id)
                        viewModel.selectScreen(Screen.GENERATE)
                    }) {
                        Text(if (preset.id == state.styleId) "In use" else "Use")
                    }
                }
            }
        }

        SectionLabel("Prompt starters")
        starters.forEach { starter ->
            Panel {
                Text(starter.title, style = MaterialTheme.typography.titleSmall)
                Text(
                    starter.prompt,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = {
                    viewModel.setPrimaryPrompt(starter.prompt)
                    viewModel.selectScreen(Screen.GENERATE)
                }) { Text("Use prompt") }
            }
        }

        SectionLabel("Categories")
        Text(
            "Anime · Manga · American comic · Illustration · Character sheets · Covers · " +
                "Panels · Posters",
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            "Categories are prompt hints, not filters. The style tiles above set the " +
                "checkpoint look and sampler defaults; the prompt still carries the subject.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
