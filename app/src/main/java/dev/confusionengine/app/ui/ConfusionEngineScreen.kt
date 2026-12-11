package dev.confusionengine.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.annotation.DrawableRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.confusionengine.app.R
import dev.confusionengine.app.settings.EngineChoice
import dev.confusionengine.app.style.StylePresets
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfusionEngineScreen(viewModel: ConfusionEngineViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showAdultConfirm by remember { mutableStateOf(false) }
    var toolbarVisible by remember { mutableStateOf(true) }
    var showSwipeMenu by remember { mutableStateOf(false) }
    val onSwipe: () -> Unit = { showSwipeMenu = true }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (state.screen == Screen.MODELS) {
                        IconButton(onClick = { viewModel.selectScreen(Screen.SETTINGS) }) {
                            Icon(Icons.Filled.ArrowBack, contentDescription = "Back to settings")
                        }
                    }
                },
                title = {
                    Column {
                        Text("Confusion Engine", fontWeight = FontWeight.Bold)
                        Text(
                            state.engineLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            "GENERATE. EXPLORE. GET LOST.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.background) {
                Screen.values().filter { it.inBottomBar }.forEach { screen ->
                    NavigationBarItem(
                        selected = state.screen == screen,
                        onClick = { viewModel.selectScreen(screen) },
                        icon = {
                            Icon(
                                painter = painterResource(screenIcon(screen)),
                                contentDescription = null,
                                tint = if (state.screen == screen) {
                                    screenAccent(screen)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        },
                        label = { Text(screen.label) },
                    )
                }
            }
        },
    ) { padding ->
        Row(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (toolbarVisible && state.screen == Screen.GENERATE) {
                SideToolbar(
                    state = state,
                    viewModel = viewModel,
                    onToggle = { toolbarVisible = false },
                )
            } else if (state.screen == Screen.GENERATE) {
                ToolbarHandle(onOpen = { toolbarVisible = true })
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .pointerInput(state.screen) {
                        if (state.screen != Screen.GENERATE) return@pointerInput
                        var accumulated = 0f
                        detectVerticalDragGestures(
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                accumulated += dragAmount
                                if (accumulated > 120f) onSwipe()
                            }
                        )
                    },
            ) {
                state.message?.let { message ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f))
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            message,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        TextButton(onClick = viewModel::dismissMessage) { Text("OK") }
                    }
                }

                when (state.screen) {
                    Screen.GENERATE -> GeneratePane(
                        state = state,
                        viewModel = viewModel,
                        onAdultRequest = { showAdultConfirm = true },
                    )
                    Screen.GALLERY -> GalleryPane(state = state, viewModel = viewModel)
                    Screen.EXPLORE -> ExplorePane(state = state, viewModel = viewModel)
                    Screen.MODELS -> ModelsPane(state = state, viewModel = viewModel)
                    Screen.SETTINGS -> SettingsPane(
                        state = state,
                        viewModel = viewModel,
                        onAdultRequest = { showAdultConfirm = true },
                    )
                }
            }
        }
    }

    if (showSwipeMenu) {
        Popup(
            onDismissRequest = { showSwipeMenu = false },
            properties = PopupProperties(focusable = false),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TextButton(onClick = {
                    viewModel.refreshDevice()
                    showSwipeMenu = false
                }) { Text("Rescan device") }
                TextButton(onClick = {
                    viewModel.loadExample()
                    showSwipeMenu = false
                }) { Text("Load example") }
                TextButton(onClick = {
                    viewModel.refreshCatalog()
                    showSwipeMenu = false
                }) { Text("Refresh catalog") }
            }
        }
    }

    if (state.showOnboarding) {
        SetupWizard(
            state = state,
            viewModel = viewModel,
            onDismiss = viewModel::finishOnboarding,
        )
    }

    if (showAdultConfirm) {
        AlertDialog(
            onDismissRequest = { showAdultConfirm = false },
            title = { Text("Enable adult mode?") },
            text = {
                Text(
                    "Only for adults 18 and over. Prompts are sent only to the engine you chose. " +
                        "Depictions of minors and real people remain blocked.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setAdultMode(true)
                    showAdultConfirm = false
                }) { Text("I'm 18+") }
            },
            dismissButton = {
                TextButton(onClick = { showAdultConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun GeneratePane(
    state: UiState,
    viewModel: ConfusionEngineViewModel,
    onAdultRequest: () -> Unit,
) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        viewModel.setReference(uri)
    }
    var showAdvanced by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
    // Background accent only: the user's art stays the focus.
    RainbowSwirl(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        periodMillis = 90_000,
        strokeWidth = 8.dp,
        alpha = 0.07f,
        arms = 5,
    )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PlanPanel(state, viewModel)
            ResultPanel(state, viewModel)

            // Surface a reference/engine mismatch before the user hits Generate.
            val refSupported = when (state.resolvedEngine) {
                EngineChoice.CLOUD -> false
                EngineChoice.A1111 -> true
                else -> state.activeModel?.hasVaeEncoder == true
            }
            if (state.reference != null && !refSupported) {
                Text(
                    "This engine cannot use a reference image. Switch to A1111 or install a bundle with vae_encoder/.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (state.isGenerating) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        state.status,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(onClick = viewModel::cancelGeneration) { Text("Cancel") }
                }
            } else if (state.status.isNotBlank()) {
                Text(
                    state.status,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            state.error?.let { errorText ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OnixMascot(mood = OnixMood.ERROR, size = 76.dp, decorative = true)
                    Panel(modifier = Modifier.weight(1f)) {
                        Text("Stop", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                        Text(errorText, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (state.warnings.isNotEmpty()) {
                Text(
                    state.warnings.joinToString(" "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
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

            if (!state.isGenerating) {
                SectionLabel("Prompts")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "~${state.tokens} / 75 CLIP tokens",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.truncated) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = viewModel::loadExample) { Text("Load example") }
                }
                if (state.truncated) {
                    Text(
                        "Long prompts are trimmed from the end. Put the most important detail in “This image”.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                OutlinedTextField(
                    value = state.systemPrompt,
                    onValueChange = viewModel::setSystemPrompt,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("System · who the artist is") },
                    placeholder = { Text("A 1960s American comic book artist, bold ink, cel shading") },
                    minLines = 2,
                )
                OutlinedTextField(
                    value = state.sessionPrompt,
                    onValueChange = viewModel::setSessionPrompt,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Session · story, cast, continuity") },
                    placeholder = { Text("The hero Big Pickle defends Open City from the Evil Delicatessen") },
                    minLines = 3,
                )
                OutlinedTextField(
                    value = state.primaryPrompt,
                    onValueChange = viewModel::setPrimaryPrompt,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("This image") },
                    placeholder = { Text("Big Pickle leaps between rooftops at sunset, blimp behind him") },
                    minLines = 3,
                )

                val llmReady = state.llmBaseUrl.isNotBlank() && state.llmModel.isNotBlank()
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(
                            checked = state.useLlmCompiler,
                            onCheckedChange = viewModel::setUseLlmCompiler,
                            enabled = llmReady,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("LLM prompt compiler")
                            Text(
                                if (llmReady) {
                                    "Optional. Rewrites the three tiers into one tight prompt using your key."
                                } else {
                                    "Add an LLM base URL and model in Settings to enable."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Reference image")
                            Text(
                                if (state.reference == null) {
                                    "Optional. Local ONNX needs vae_encoder/model.onnx; A1111 supports it; " +
                                        "cloud is text-to-image only."
                                } else {
                                    "Loaded. Strength ${"%.2f".format(state.strength)} — lower keeps more of the photo."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (state.reference == null) {
                            TextButton(
                                onClick = {
                                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                            ) { Text("Choose") }
                        } else {
                            TextButton(onClick = viewModel::clearReference) { Text("Remove") }
                        }
                    }
                    state.reference?.let { bitmap ->
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "Reference image",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        SliderRow(
                            label = "Reference strength",
                            valueText = "%.2f".format(state.strength),
                            value = state.strength,
                            range = 0.05f..0.95f,
                            steps = 17,
                            onChange = viewModel::setStrength,
                        )
                    }
                }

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
                            Text("Adult mode")
                            Text(
                                "18+. Child and real-person filters stay on, and child negatives are appended.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                TextButton(onClick = { showAdvanced = !showAdvanced }) {
                    Text(if (showAdvanced) "Hide advanced" else "Advanced · negative prompt, LoRA, seed")
                }
                if (showAdvanced) {
                    Panel {
                        OutlinedTextField(
                            value = state.negative,
                            onValueChange = viewModel::setNegative,
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Extra negative prompt") },
                            minLines = 2,
                        )
                        OutlinedTextField(
                            value = state.loraTags,
                            onValueChange = viewModel::setLoraTags,
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("LoRA tags (remote only)") },
                            placeholder = { Text("detail-tweaker:0.7, ink-style") },
                            supportingText = {
                                Text("Comma-separated name or name:weight. A1111 applies them; local ONNX cannot.")
                            },
                            singleLine = true,
                        )
                        Row(verticalAlignment = Alignment.Bottom) {
                            OutlinedTextField(
                                value = state.seedText,
                                onValueChange = viewModel::setSeedText,
                                modifier = Modifier.weight(1f),
                                label = { Text("Seed") },
                                placeholder = { Text("Blank = random") },
                                singleLine = true,
                            )
                            TextButton(onClick = { viewModel.setSeedText("") }) { Text("Random") }
                        }
                        Text(
                            state.lastSeed?.let { "Last seed: $it. Re-enter it to reproduce the run." }
                                ?: "Same seed + same settings = same image on the same engine.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Button(
                    onClick = viewModel::generate,
                    enabled = !state.isGenerating &&
                        state.download == null &&
                        (state.primaryPrompt.isNotBlank() || state.sessionPrompt.isNotBlank() || state.systemPrompt.isNotBlank()),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Text(
                        if (state.isGenerating) "THE ENGINE IS THINKING…" else "GENERATE!",
                    )
                }
                Text(
                    state.engineNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                )


            }

            if (state.results.isNotEmpty()) {
                SectionLabel("This run")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.results) { image ->
                        Image(
                            bitmap = image.bitmap.asImageBitmap(),
                            contentDescription = "Generated image, seed ${image.seed}",
                            modifier = Modifier
                                .size(88.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Crop,
                        )
                    }
                }
            }

            Text(
                "Output folder: Pictures/ConfusionEngine",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun PlanPanel(state: UiState, viewModel: ConfusionEngineViewModel) {
    val plan = state.plan
    val profile = state.profile
    Panel {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("This phone", style = MaterialTheme.typography.labelLarge)
            Text(
                plan?.tier?.name?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Scanning…",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (profile != null) {
            Text(
                "${profile.totalRamMb / 1024} GB RAM · ${profile.cores} cores · " +
                    "${profile.soc} · ${profile.abi}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (plan != null) {
            val size = StylePresets.sizes[state.sizeIndex.coerceIn(0, StylePresets.sizes.lastIndex)]
            val perImage = estimateSeconds(state)
            Text(
                "${plan.modelLabel} · ${size.width}×${size.height} · ${state.steps} steps · " +
                    "${state.batch} image" + (if (state.batch == 1) "" else "s"),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "About ${perImage}s per image · quality " +
                    "★".repeat(plan.qualityStars.coerceIn(0, 5)) +
                    "☆".repeat((5 - plan.qualityStars).coerceIn(0, 5)) +
                    " (${plan.qualityLabel})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Model needs ~${plan.storageNeededMb} MB · " +
                    (profile?.let { "${it.freeStorageMb} MB free" } ?: "checking storage"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                plan.note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        Row {
            TextButton(onClick = viewModel::refreshDevice) { Text("Rescan") }
            TextButton(onClick = viewModel::refreshEnginePreview) { Text("Recheck engine") }
        }
    }
}

@Composable
private fun ResultPanel(state: UiState, viewModel: ConfusionEngineViewModel) {
    val image = state.results.firstOrNull()
    val ratio = image?.let { it.bitmap.width.toFloat() / it.bitmap.height.toFloat() } ?: 1f
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(ratio.coerceIn(0.62f, 1.6f))
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            Image(
                bitmap = image.bitmap.asImageBitmap(),
                contentDescription = "Latest generated image",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        } else {
            if (state.isGenerating) {
                RainbowSwirl(
                    modifier = Modifier.fillMaxSize().padding(20.dp),
                    periodMillis = 9_000,
                    strokeWidth = 7.dp,
                    alpha = 0.7f,
                    arms = 3,
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OnixMascot(
                    mood = if (state.isGenerating) OnixMood.THINKING else OnixMood.IDLE,
                    modifier = Modifier.fillMaxWidth(0.55f).aspectRatio(1f),
                    decorative = true,
                )
                Text(
                    when {
                        state.isGenerating -> "THE ENGINE IS THINKING…"
                        else -> "WHAT'S BREWING IN THAT BRAIN?"
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (image != null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.celebrate) {
                    OnixMascot(mood = OnixMood.EXCITED, size = 44.dp, decorative = true)
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    "Seed ${image.seed}" + (if (image.savedUri != null) " · saved" else ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = { viewModel.saveResult(image) },
                    enabled = image.savedUri == null,
                ) { Text(if (image.savedUri == null) "Save" else "Saved") }
                TextButton(onClick = { viewModel.openResult(image) }) { Text("Open") }
            }
        }
    }
}

/** Scales the device-plan baseline by the chosen steps and pixel count. */
private fun estimateSeconds(state: UiState): Int {
    val plan = state.plan ?: return 0
    val size = StylePresets.sizes[state.sizeIndex.coerceIn(0, StylePresets.sizes.lastIndex)]
    val stepScale = state.steps.toFloat() / plan.steps.coerceAtLeast(1)
    val pixelScale = (size.width * size.height).toFloat() / (plan.width * plan.height)
    return (plan.secondsPerImage * stepScale * pixelScale).roundToInt().coerceAtLeast(1)
}

@DrawableRes
private fun screenIcon(screen: Screen): Int = when (screen) {
    Screen.GENERATE -> R.drawable.ic_nav_create
    Screen.GALLERY -> R.drawable.ic_nav_gallery
    Screen.EXPLORE -> R.drawable.ic_nav_explore
    Screen.SETTINGS -> R.drawable.ic_nav_settings
    Screen.MODELS -> R.drawable.ic_nav_settings
}

/** Glyph colours follow the reference sheet: pencil magenta, image cyan, search yellow, gear violet. */
private fun screenAccent(screen: Screen): Color = when (screen) {
    Screen.GENERATE -> ACCENT_MAGENTA
    Screen.GALLERY -> ACCENT_CYAN
    Screen.EXPLORE -> ACCENT_YELLOW
    Screen.SETTINGS -> ACCENT_VIOLET
    Screen.MODELS -> ACCENT_VIOLET
}
