package dev.confusionengine.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.confusionengine.app.settings.EngineChoice
import dev.confusionengine.app.style.StylePresets

/**
 * Left-side toolbar with all tool and style functions: style tiles, size
 * tiles, steps, guidance, batch. A small toggle hides the toolbar.
 */
@Composable
fun SideToolbar(
    state: UiState,
    viewModel: ConfusionEngineViewModel,
    onToggle: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(76.dp)
            .fillMaxSize()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Small toggle to hide the toolbar.
        TextButton(onClick = onToggle) {
            Text(if (state.screen == Screen.GENERATE) "«" else "»")
        }
        SectionLabel("Style")
        StylePresets.all.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { preset ->
                    Tile(
                        selected = preset.id == state.styleId,
                        title = preset.label,
                        subtitle = "${preset.steps} steps",
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.setStyle(preset.id) },
                    )
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        SectionLabel("Size")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StylePresets.sizes.forEachIndexed { index, size ->
                Tile(
                    selected = index == state.sizeIndex,
                    title = if (index == 0) "Square" else if (size.height > size.width) "Portrait" else "Landscape",
                    subtitle = "${size.width}x${size.height}",
                    modifier = Modifier.weight(1f),
                    onClick = { viewModel.setSize(index) },
                )
            }
        }
        NumberSliderRow(
            label = "Steps",
            value = state.steps,
            range = 1..40,
            onChange = viewModel::setSteps,
        )
        SliderRow(
            label = "Guidance (CFG)",
            valueText = "%.1f".format(state.guidance),
            value = state.guidance,
            range = 1f..12f,
            steps = 21,
            onChange = viewModel::setGuidance,
        )
        val batchCap = if (state.resolvedEngine == EngineChoice.CLOUD) {
            1
        } else {
            (state.plan?.batch ?: 1).coerceAtLeast(1)
        }
        if (batchCap > 1) {
            NumberSliderRow(
                label = "Images",
                value = state.batch.coerceIn(1, batchCap),
                range = 1..batchCap,
                onChange = viewModel::setBatch,
            )
        }
    }
}
