package dev.confusionengine.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.confusionengine.app.BuildConfig
import dev.confusionengine.app.settings.CloudPresets
import dev.confusionengine.app.settings.EngineChoice

@Composable
fun SettingsPane(
    state: UiState,
    viewModel: ConfusionEngineViewModel,
    onAdultRequest: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionLabel("Engine")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EngineTile(
                selected = state.engineChoice == EngineChoice.AUTO,
                title = "Auto",
                subtitle = "Best available",
                modifier = Modifier.weight(1f),
                onClick = { viewModel.setEngineChoice(EngineChoice.AUTO) },
            )
            EngineTile(
                selected = state.engineChoice == EngineChoice.LOCAL,
                title = "On-device",
                subtitle = "Offline ONNX",
                modifier = Modifier.weight(1f),
                onClick = { viewModel.setEngineChoice(EngineChoice.LOCAL) },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EngineTile(
                selected = state.engineChoice == EngineChoice.A1111,
                title = "A1111 / Forge",
                subtitle = "Your PC",
                modifier = Modifier.weight(1f),
                onClick = { viewModel.setEngineChoice(EngineChoice.A1111) },
            )
            EngineTile(
                selected = state.engineChoice == EngineChoice.CLOUD,
                title = "Cloud BYOK",
                subtitle = "Hosted API",
                modifier = Modifier.weight(1f),
                onClick = { viewModel.setEngineChoice(EngineChoice.CLOUD) },
            )
        }
        OutlinedButton(onClick = viewModel::openSetup) { Text("Run setup again") }
        Text(
            "In use: ${state.engineLabel}. ${state.engineNote}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        SectionLabel("A1111 / Forge / SD.Next")
        Panel {
            SettingField(
                value = state.remoteUrl,
                label = "Server URL",
                placeholder = "http://192.168.1.20:7860",
                keyboard = KeyboardType.Uri,
                onChange = viewModel::setRemoteUrl,
            )
            SettingField(
                value = state.remoteAuth,
                label = "Basic auth user:password or bearer token (optional)",
                secret = true,
                onChange = viewModel::setRemoteAuth,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = viewModel::testRemote) { Text("Test connection") }
            }
            Text(
                "Start the server with --api (and --api-auth user:pass if you set auth). " +
                    "This path supports Civitai checkpoints, LoRAs, and reference images.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionLabel("Cloud (OpenAI-compatible)")
        Panel {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CloudPresets.all.take(2).forEach { preset ->
                    OutlinedButton(onClick = { viewModel.applyCloudPreset(preset) }) {
                        Text(preset.label)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CloudPresets.all.drop(2).forEach { preset ->
                    OutlinedButton(onClick = { viewModel.applyCloudPreset(preset) }) {
                        Text(preset.label)
                    }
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
                value = state.cloudKey,
                label = "API key",
                secret = true,
                onChange = viewModel::setCloudKey,
            )
            SettingField(
                value = state.cloudModel,
                label = "Model name",
                placeholder = "gpt-image-1",
                onChange = viewModel::setCloudModel,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = viewModel::testCloud) { Text("Check settings") }
                OutlinedButton(onClick = viewModel::testCloudRender) { Text("Test render") }
            }
            Text(
                "Text-to-image only; negative prompts and LoRAs are ignored by most cloud APIs. " +
                    "Pick a model that accepts the selected size and returns b64_json or a URL.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionLabel("Prompt compiler (optional)")
        Panel {
            SettingField(
                value = state.llmBaseUrl,
                label = "LLM base URL",
                placeholder = "https://api.openai.com/v1",
                keyboard = KeyboardType.Uri,
                onChange = viewModel::setLlmBaseUrl,
            )
            SettingField(
                value = state.llmKey,
                label = "LLM API key",
                secret = true,
                onChange = viewModel::setLlmKey,
            )
            SettingField(
                value = state.llmModel,
                label = "LLM model name",
                placeholder = "gpt-4o-mini",
                onChange = viewModel::setLlmModel,
            )
            Text(
                "Used only when the switch on the Create tab is on. The literal composition is " +
                    "always the fallback, so generation still works without this.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionLabel("Catalog")
        Panel {
            SettingField(
                value = state.catalogUrl,
                label = "Catalog JSON URL",
                placeholder = "Blank = bundled catalog",
                keyboard = KeyboardType.Uri,
                onChange = viewModel::setCatalogUrl,
            )
            OutlinedButton(onClick = viewModel::refreshCatalog, enabled = !state.catalogBusy) {
                Text(if (state.catalogBusy) "Loading…" else "Reload catalog")
            }
            Text(
                "The catalog lists ONNX bundles with a direct zip URL and SHA-256. " +
                    "Point this at your own JSON to run a private model list.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionLabel("Output")
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = state.autoSave, onCheckedChange = viewModel::setAutoSave)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Save every image automatically")
                    Text(
                        "Pictures/ConfusionEngine, visible in the gallery and any file manager.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        SectionLabel("Safety")
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = state.adultMode,
                    onCheckedChange = { enabled ->
                        if (enabled) onAdultRequest() else viewModel.setAdultMode(false)
                    },
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Adult mode (18+)")
                    Text(
                        "Adds child-exclusion negatives. Minors and named real people are always rejected. " +
                            "Prompt filtering is best-effort; output checking is still required before you share.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        SectionLabel("Models")
        Panel {
            Text(
                state.activeModel?.name ?: "No local model installed",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "Import ONNX bundles, switch the active model, or refresh the catalog.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { viewModel.selectScreen(Screen.MODELS) }) {
                Text("Manage models")
            }
        }

        SectionLabel("About")
        Panel {
            Text(
                "Confusion Engine ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "Source: GPL-3.0-or-later. Model weights keep their own licenses; the app never bundles " +
                    "weights. SD1.5-class OpenRAIL-M models permit adult content but carry use restrictions, " +
                    "including no minors and no real people.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "This build is for sideloading. Google Play does not accept explicit-content apps, and " +
                    "F-Droid's main repository may decline them; host your own F-Droid repo or APK.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = viewModel::dismissMessage) { Text("Dismiss notices") }
        }
    }
}

@Composable
private fun EngineTile(
    selected: Boolean,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Tile(
        selected = selected,
        title = title,
        subtitle = subtitle,
        modifier = modifier,
        onClick = onClick,
    )
}
