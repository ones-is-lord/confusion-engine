package dev.confusionengine.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.confusionengine.app.settings.EngineChoice
import dev.confusionengine.app.style.StylePresets

/**
 * Left-side toolbar: one column of square buttons. Style and size are a single
 * tap each; the numeric controls live behind Tune so the column stays square
 * and the labels stay short.
 */
@Composable
fun SideToolbar(
    state: UiState,
    viewModel: ConfusionEngineViewModel,
    onToggle: () -> Unit,
) {
    var showTuning by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .width(68.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ToolButton(label = "‹", onClick = onToggle)

        StylePresets.all.forEach { preset ->
            ToolButton(
                label = shortStyleLabel(preset.id),
                selected = preset.id == state.styleId,
                onClick = { viewModel.setStyle(preset.id) },
            )
        }

        StylePresets.sizes.forEachIndexed { index, _ ->
            ToolButton(
                label = when (index) {
                    0 -> "1:1"
                    1 -> "2:3"
                    else -> "3:2"
                },
                selected = index == state.sizeIndex,
                onClick = { viewModel.setSize(index) },
            )
        }

        ToolButton(label = "Tune", onClick = { showTuning = true })
    }

    if (showTuning) {
        TuningDialog(state, viewModel, onDismiss = { showTuning = false })
    }
}

private fun shortStyleLabel(id: String): String = when (id) {
    "anime_cel" -> "Anime"
    "manga_ink" -> "Manga"
    "american_comic" -> "Comic"
    "illustration" -> "Illust"
    else -> id.take(6)
}

@Composable
private fun ToolButton(
    label: String,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(shape)
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                else MaterialTheme.colorScheme.surface,
            )
            .border(
                BorderStroke(
                    if (selected) 1.5.dp else 1.dp,
                    if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceVariant,
                ),
                shape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
private fun TuningDialog(
    state: UiState,
    viewModel: ConfusionEngineViewModel,
    onDismiss: () -> Unit,
) {
    val batchCap = if (state.resolvedEngine == EngineChoice.CLOUD) {
        1
    } else {
        (state.plan?.batch ?: 1).coerceAtLeast(1)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tuning") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                if (batchCap > 1) {
                    NumberSliderRow(
                        label = "Images",
                        value = state.batch.coerceIn(1, batchCap),
                        range = 1..batchCap,
                        onChange = viewModel::setBatch,
                    )
                }
                Text(
                    "A style sets its own steps and CFG. Moving these sliders overrides that style.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}

/** Re-opens the toolbar after it has been collapsed. */
@Composable
fun ToolbarHandle(onOpen: () -> Unit) {
    Box(
        modifier = Modifier
            .width(20.dp)
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onOpen),
        contentAlignment = Alignment.Center,
    ) {
        Text("›", style = MaterialTheme.typography.titleMedium)
    }
}
