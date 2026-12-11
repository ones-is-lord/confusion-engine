package dev.confusionengine.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.confusionengine.app.catalog.CatalogEntry
import dev.confusionengine.app.model.ModelFormat
import dev.confusionengine.app.model.ModelKind
import dev.confusionengine.app.model.StoredModel

@Composable
fun ModelsPane(state: UiState, viewModel: ConfusionEngineViewModel) {
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::importModelFile)
    }
    val importFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(viewModel::importModelFolder)
    }
    var pendingDelete by remember { mutableStateOf<StoredModel?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Panel {
            Text("Model storage", style = MaterialTheme.typography.labelLarge)
            Text(
                state.modelRootPath,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "${state.models.sumOf { it.sizeMb }} MB installed. Images are saved to Pictures/ConfusionEngine.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = { showImportDialog = true }) { Text("Add files") }
            Text(
                "Import a folder that contains text_encoder/, unet/ and vae_decoder/. " +
                    "Add vae_encoder/ to enable reference images. A single .safetensors or .onnx " +
                    "file is stored but cannot run on its own.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        state.download?.let { download ->
            Panel {
                Text(download.label, style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(
                    progress = download.progress,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        SectionLabel("Installed")
        if (state.models.isEmpty()) {
            Panel {
                Text("No models yet", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "You can still try the UI in preview mode. For real images, import an ONNX bundle " +
                        "or configure the A1111 remote in Settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        state.models.forEach { model ->
            ModelCard(
                model = model,
                active = state.activeModel?.id == model.id,
                onSelect = { viewModel.selectModel(model) },
                onDelete = { pendingDelete = model },
            )
        }

        SectionLabel("ONNX catalog")
        Text(
            "Only ONNX bundles can be installed. Civitai .safetensors files must be converted to ONNX " +
                "on a desktop first; the app says so instead of downloading something unusable.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                state.catalogUrl.ifBlank { "Bundled catalog" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = viewModel::refreshCatalog, enabled = !state.catalogBusy) {
                Text(if (state.catalogBusy) "Loading…" else "Refresh")
            }
        }
        if (state.catalog.isEmpty() && !state.catalogBusy) {
            Panel {
                Text(
                    "The catalog is empty or could not be loaded. Import a folder from Files instead.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        state.catalog.forEach { entry ->
            CatalogCard(
                entry = entry,
                state = state,
                onInstall = { viewModel.installCatalog(entry) },
            )
        }
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Add files") },
            text = {
                Text("Import a single model file (onnx/safetensors/LoRA) or a folder containing an ONNX bundle.")
            },
            confirmButton = {
                TextButton(onClick = {
                    importFile.launch(arrayOf("*/*"))
                    showImportDialog = false
                }) { Text("Import file") }
            },
            dismissButton = {
                TextButton(onClick = {
                    importFolder.launch(null)
                    showImportDialog = false
                }) { Text("Import folder") }
            },
        )
    }

    pendingDelete?.let { model ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete ${model.name}?") },
            text = { Text("This removes ${model.sizeMb} MB from this device. Generated images are not touched.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteModel(model)
                    pendingDelete = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun ModelCard(
    model: StoredModel,
    active: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
) {
    Panel {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                Text(model.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    "${formatLabel(model.format)} · ${model.sizeMb} MB · ${model.baseModel} · ${model.kind.name.lowercase()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (active) {
                Text("ACTIVE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }
        Text(
            model.note,
            style = MaterialTheme.typography.bodySmall,
            color = if (model.runnableLocally) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        if (model.kind == ModelKind.LORA) {
            Text(
                "LoRAs are passed to remote engines only. Local ONNX cannot apply them at runtime.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = onSelect, enabled = model.runnableLocally) {
                Text(if (active) "Selected" else "Use")
            }
            TextButton(onClick = onDelete) { Text("Delete") }
        }
    }
}

@Composable
private fun CatalogCard(
    entry: CatalogEntry,
    state: UiState,
    onInstall: () -> Unit,
) {
    val fits = state.profile?.let { entry.fits(it.totalRamMb) } ?: true
    Panel {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                Text(entry.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    "${entry.baseModel} · ${entry.sizeMb} MB · needs ${entry.minRamMb / 1024} GB RAM",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                if (fits) "Fits" else "Too big",
                style = MaterialTheme.typography.labelSmall,
                color = if (fits) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
            )
        }
        if (entry.description.isNotBlank()) {
            Text(
                entry.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            "License: ${entry.license}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!fits) {
            Text(
                "This phone reports less RAM than the model wants. Installing may fail or run out of memory.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Button(
            onClick = onInstall,
            enabled = entry.configured && fits && state.download == null,
        ) {
            Text(
                when {
                    !entry.configured -> "Source not configured"
                    !fits -> "Needs more RAM"
                    else -> "Install"
                },
            )
        }
    }
}

private fun formatLabel(format: ModelFormat): String = when (format) {
    ModelFormat.ONNX_BUNDLE -> "ONNX bundle"
    ModelFormat.SAFETENSORS -> "safetensors"
    ModelFormat.OTHER -> "unrecognised format"
}
