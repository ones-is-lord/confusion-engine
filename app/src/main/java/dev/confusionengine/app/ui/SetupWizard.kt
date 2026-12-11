package dev.confusionengine.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.confusionengine.app.R
import dev.confusionengine.app.settings.CloudPresets
import dev.confusionengine.app.settings.EngineChoice

private enum class SetupMode(val label: String) {
    DOWNLOAD("Download a model"),
    A1111("My PC"),
    CLOUD("Cloud key"),
    PREVIEW("Preview only"),
}

/**
 * First-run walkthrough. Three pages: what the app is, what this device can do,
 * and how it should generate. The last page is the only one that changes
 * settings, and it can be skipped.
 */
@Composable
fun SetupWizard(
    state: UiState,
    viewModel: ConfusionEngineViewModel,
    onDismiss: () -> Unit,
) {
    var step by remember { mutableIntStateOf(0) }
    var mode by remember { mutableStateOf(SetupMode.DOWNLOAD) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().heightIn(max = 640.dp),
            shape = RoundedCornerShape(22.dp),
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(3) { index ->
                        Surface(
                            modifier = Modifier.width(28.dp).height(4.dp),
                            shape = RoundedCornerShape(2.dp),
                            color = if (index <= step) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant,
                        ) {}
                    }
                }
                Spacer(Modifier.height(14.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when (step) {
                        0 -> WelcomePage()
                        1 -> DevicePage(state)
                        else -> EnginePage(
                            state = state,
                            viewModel = viewModel,
                            mode = mode,
                            onModeChange = { mode = it },
                        )
                    }
                }

                state.message?.let { message ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = { if (step == 0) onDismiss() else step -= 1 },
                    ) {
                        Text(if (step == 0) "Skip" else "Back")
                    }
                    if (step < 2) {
                        Button(onClick = { step += 1 }) { Text("Next") }
                    } else {
                        Button(onClick = onDismiss) { Text("Start") }
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomePage() {
    Image(
        painter = painterResource(R.drawable.wordmark),
        contentDescription = "Confusion Engine",
        modifier = Modifier.fillMaxWidth().height(104.dp),
        alignment = Alignment.Center,
        contentScale = ContentScale.Fit,
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OnixMascot(mood = OnixMood.IDLE, size = 96.dp, decorative = true)
        Text(
            "Confusion Engine draws illustration on the device, in three tiers: what you " +
                "want, who is in it, and what happens.",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    Text(
        "Prompts are checked for minors and named real people. Adult content and fictional " +
            "violence are allowed; each model you install keeps its own licence.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
        "Results save to Pictures/ConfusionEngine and appear in Gallery.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun DevicePage(state: UiState) {
    val profile = state.profile
    val plan = state.plan
    Text("This device", style = MaterialTheme.typography.titleSmall)
    if (profile == null) {
        Text("Scanning…", style = MaterialTheme.typography.bodySmall)
        return
    }
    Text(
        "${profile.totalRamMb / 1024} GB RAM · ${profile.cores} cores · ${profile.abi}",
        style = MaterialTheme.typography.bodyMedium,
    )
    Text(
        "${profile.soc} · Android API ${profile.sdk} · " +
            "${profile.freeStorageMb / 1024} GB free",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    plan?.let {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Recommended", style = MaterialTheme.typography.labelLarge)
                Text(
                    "${it.modelLabel} · ${it.width}×${it.height} · ${it.steps} steps",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "${it.qualityLabel} · about ${it.secondsPerImage}s per image · " +
                        "${it.storageNeededMb} MB storage",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    it.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    Text(
        "These numbers are a pre-flight estimate from RAM, cores and storage, not a benchmark.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun EnginePage(
    state: UiState,
    viewModel: ConfusionEngineViewModel,
    mode: SetupMode,
    onModeChange: (SetupMode) -> Unit,
) {
    Text("How should it generate?", style = MaterialTheme.typography.titleSmall)

    SetupMode.entries.forEach { option ->
        Tile(
            selected = mode == option,
            modifier = Modifier.fillMaxWidth(),
            title = option.label,
            subtitle = when (option) {
                SetupMode.DOWNLOAD -> "Offline ONNX on this phone"
                SetupMode.A1111 -> "A1111 or Forge on your PC, over Wi-Fi"
                SetupMode.CLOUD -> "Hosted API with your own key"
                SetupMode.PREVIEW -> "Placeholder images, no setup"
            },
            onClick = { onModeChange(option) },
        )
    }

    Spacer(Modifier.height(4.dp))

    when (mode) {
        SetupMode.DOWNLOAD -> DownloadSection(state, viewModel)
        SetupMode.A1111 -> A1111Section(state, viewModel)
        SetupMode.CLOUD -> CloudSection(state, viewModel)
        SetupMode.PREVIEW -> Text(
            "The preview renderer needs no model and no network. It draws a placeholder so " +
                "you can try the prompts, styles and gallery. Switch engine any time in Settings.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DownloadSection(state: UiState, viewModel: ConfusionEngineViewModel) {
    val ram = state.profile?.totalRamMb ?: 0
    val fitted = state.catalog.filter { it.fits(ram) }
    val published = fitted.filter { it.configured }

    if (state.catalogBusy) {
        Text("Reading the catalog…", style = MaterialTheme.typography.bodySmall)
    }

    if (published.isEmpty()) {
        Text(
            "No model download is published for this build yet, so there is nothing to fetch " +
                "automatically. Host your own ONNX zip and point Settings → Catalog URL at a " +
                "JSON file that lists it, or import a bundle from Models.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    fitted.forEach { entry ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(entry.name, style = MaterialTheme.typography.bodyMedium)
                Text(
                    "${entry.totalMb} MB · needs ${entry.minRamMb / 1024} GB RAM · ${entry.baseModel}" +
                        if (entry.recommendedSteps > 0) " · ${entry.recommendedSteps} steps" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (entry.configured) {
                OutlinedButton(onClick = {
                    viewModel.setEngineChoice(EngineChoice.AUTO)
                    viewModel.installCatalog(entry)
                }) { Text("Get") }
            } else {
                Text(
                    "not published",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    state.download?.let { download ->
        Text(download.label, style = MaterialTheme.typography.bodySmall)
        LinearProgressIndicator(
            progress = download.progress,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    Text(
        "An ONNX bundle is text_encoder/, unet/ and vae_decoder/ graphs plus tokenizer " +
            "vocab.json and merges.txt. See docs/MODELS.md for the export recipe.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun A1111Section(state: UiState, viewModel: ConfusionEngineViewModel) {
    SettingField(
        value = state.remoteUrl,
        label = "Server URL",
        placeholder = "http://192.168.1.20:7860",
        keyboard = KeyboardType.Uri,
        onChange = viewModel::setRemoteUrl,
    )
    SettingField(
        value = state.remoteAuth,
        label = "Auth (optional)",
        secret = true,
        onChange = viewModel::setRemoteAuth,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = viewModel::testRemote) { Text("Test connection") }
    }
    Text(
        "Start A1111 with --api. This path supports Civitai checkpoints, LoRAs and " +
            "reference images, and needs no model on the phone.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (state.engineChoice != EngineChoice.A1111) {
        TextButton(onClick = { viewModel.setEngineChoice(EngineChoice.A1111) }) {
            Text("Use this engine")
        }
    } else {
        Text(
            "Selected.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun CloudSection(state: UiState, viewModel: ConfusionEngineViewModel) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CloudPresets.all.take(2).forEach { preset ->
            OutlinedButton(onClick = { viewModel.applyCloudPreset(preset) }) { Text(preset.label) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CloudPresets.all.drop(2).forEach { preset ->
            OutlinedButton(onClick = { viewModel.applyCloudPreset(preset) }) { Text(preset.label) }
        }
    }
    SettingField(
        value = state.cloudBaseUrl,
        label = "Base URL",
        placeholder = "https://api.openai.com/v1",
        keyboard = KeyboardType.Uri,
        onChange = viewModel::setCloudBaseUrl,
    )
    SettingField(
        value = state.cloudModel,
        label = "Model",
        placeholder = "gpt-image-1",
        onChange = viewModel::setCloudModel,
    )
    SettingField(
        value = state.cloudKey,
        label = "API key",
        secret = true,
        onChange = viewModel::setCloudKey,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = viewModel::testCloud) { Text("Check") }
        OutlinedButton(onClick = viewModel::testCloudRender) { Text("Test render") }
    }
    Text(
        "There is no free, keyless image API that permits this app's content policy. Every " +
            "provider needs a key; some give free credits on sign-up. A test render spends one " +
            "real request at 1024×1024.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (state.engineChoice != EngineChoice.CLOUD) {
        TextButton(onClick = { viewModel.setEngineChoice(EngineChoice.CLOUD) }) {
            Text("Use this engine")
        }
    } else {
        Text(
            "Selected.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}
