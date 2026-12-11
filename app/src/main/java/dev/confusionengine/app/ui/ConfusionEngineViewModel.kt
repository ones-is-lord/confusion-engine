package dev.confusionengine.app.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.confusionengine.app.catalog.CatalogEntry
import dev.confusionengine.app.catalog.CatalogRepository
import dev.confusionengine.app.device.DeviceAdvisor
import dev.confusionengine.app.device.DeviceProfile
import dev.confusionengine.app.device.DeviceTier
import dev.confusionengine.app.device.GenerationPlan
import dev.confusionengine.app.engine.DiffusionEngine
import dev.confusionengine.app.engine.EngineDefaults
import dev.confusionengine.app.engine.GenerationRequest
import dev.confusionengine.app.engine.LoraRef
import dev.confusionengine.app.engine.MockDiffusionEngine
import dev.confusionengine.app.engine.OnnxDiffusionEngine
import dev.confusionengine.app.engine.OpenAiImageEngine
import dev.confusionengine.app.engine.RemoteSdEngine
import dev.confusionengine.app.model.ModelKind
import dev.confusionengine.app.model.ModelStore
import dev.confusionengine.app.model.StoredModel
import dev.confusionengine.app.output.GalleryItem
import dev.confusionengine.app.output.GalleryStore
import dev.confusionengine.app.output.GenerationIndex
import dev.confusionengine.app.output.GenerationRecord
import dev.confusionengine.app.output.OutputStore
import dev.confusionengine.app.prompt.LlmPromptCompiler
import dev.confusionengine.app.prompt.PromptComposer
import dev.confusionengine.app.style.SizePreset
import dev.confusionengine.app.prompt.PromptStack
import dev.confusionengine.app.safety.PromptGuard
import dev.confusionengine.app.safety.SafetyData
import dev.confusionengine.app.settings.AppSettings
import dev.confusionengine.app.settings.CloudPreset
import dev.confusionengine.app.settings.EngineChoice
import dev.confusionengine.app.style.StylePresets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.min

enum class Screen(val label: String, val inBottomBar: Boolean = true) {
    GENERATE("Create"),
    GALLERY("Gallery"),
    EXPLORE("Explore"),
    SETTINGS("Settings"),
    MODELS("Models", inBottomBar = false),
}

data class DownloadState(val label: String, val progress: Float)

data class GeneratedImage(
    val bitmap: Bitmap,
    val seed: Long,
    val prompt: String,
    val savedUri: Uri? = null,
    val systemPrompt: String = "",
    val sessionPrompt: String = "",
    val primaryPrompt: String = "",
    val negative: String = "",
    val styleId: String = "",
    val sizeIndex: Int = 0,
    val steps: Int = 0,
    val guidance: Float = 0f,
)

data class UiState(
    val screen: Screen = Screen.GENERATE,

    // Three-tier prompt
    val systemPrompt: String = "",
    val sessionPrompt: String = "",
    val primaryPrompt: String = "",
    val negative: String = "",
    val loraTags: String = "",
    val useLlmCompiler: Boolean = false,

    // Style and tuning
    val styleId: String = StylePresets.all.first().id,
    val sizeIndex: Int = 0,
    val steps: Int = 20,
    val guidance: Float = 7f,
    val batch: Int = 1,
    val seedText: String = "",
    val adultMode: Boolean = false,
    val autoSave: Boolean = true,

    // Reference image
    val reference: Bitmap? = null,
    val strength: Float = 0.55f,

    // Hardware
    val profile: DeviceProfile? = null,
    val plan: GenerationPlan? = null,

    // Engines and models
    val engineLabel: String = "Preparing…",
    val engineNote: String = "",
    val resolvedEngine: EngineChoice = EngineChoice.AUTO,
    val modelReady: Boolean = false,
    val models: List<StoredModel> = emptyList(),
    val activeModel: StoredModel? = null,
    val modelRootPath: String = "",
    val catalog: List<CatalogEntry> = emptyList(),
    val catalogBusy: Boolean = false,

    // Settings mirror
    val engineChoice: EngineChoice = EngineChoice.AUTO,
    val remoteUrl: String = "",
    val remoteAuth: String = "",
    val cloudBaseUrl: String = "",
    val cloudKey: String = "",
    val cloudModel: String = "",
    val llmBaseUrl: String = "",
    val llmKey: String = "",
    val llmModel: String = "",
    val catalogUrl: String = "",

    // Runtime
    val isGenerating: Boolean = false,
    /** Briefly true after a finished run so the mascot can react, then cleared. */
    val celebrate: Boolean = false,
    val progress: Float = 0f,
    val status: String = "",
    val warnings: List<String> = emptyList(),
    val error: String? = null,
    val message: String? = null,
    val lastSeed: Long? = null,
    val results: List<GeneratedImage> = emptyList(),
    val download: DownloadState? = null,
    val tokens: Int = 0,
    val truncated: Boolean = false,
    val gallery: List<GalleryItem> = emptyList(),
    val galleryRecords: Map<String, GenerationRecord> = emptyMap(),
    val galleryLoading: Boolean = false,
    val viewerItem: GalleryItem? = null,
    val showOnboarding: Boolean = false,
)

/**
 * One view model for the whole app. It owns the engine lifecycle, so switching
 * between on-device, remote A1111, and cloud BYOK is a single code path.
 */
class ConfusionEngineViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application
    private val settings = AppSettings(application)
    private val safety = SafetyData.load(application)
    private val models = ModelStore(application)
    private val catalogRepository = CatalogRepository(application)
    private val output = OutputStore(application)
    private val gallery = GalleryStore(application)
    private val generationIndex = GenerationIndex(File(application.filesDir, "generation_index.tsv"))

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var engine: DiffusionEngine? = null
    private var engineKey: String = ""
    private var generationJob: Job? = null
    private var planApplied = false

    init {
        _state.update {
            it.copy(
                engineChoice = settings.engineChoice,
                remoteUrl = settings.remoteUrl,
                remoteAuth = settings.remoteAuth,
                cloudBaseUrl = settings.cloudBaseUrl,
                cloudKey = settings.cloudKey,
                cloudModel = settings.cloudModel,
                llmBaseUrl = settings.llmBaseUrl,
                llmKey = settings.llmKey,
                llmModel = settings.llmModel,
                catalogUrl = settings.catalogUrl,
                adultMode = settings.adultMode,
                autoSave = settings.autoSave,
                modelRootPath = models.root.absolutePath,
                showOnboarding = !settings.setupSeen,
            )
        }
        refreshDevice()
        refreshModels()
        refreshCatalog()
    }

    // ---------------------------------------------------------------- navigation

    fun selectScreen(screen: Screen) = _state.update { it.copy(screen = screen) }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    fun finishOnboarding() {
        settings.markSetupSeen()
        _state.update { it.copy(showOnboarding = false) }
    }

    /** Re-runs the first-run walkthrough from Settings. */
    fun openSetup() = _state.update { it.copy(showOnboarding = true) }

    fun applyCloudPreset(preset: CloudPreset) {
        settings.cloudBaseUrl = preset.baseUrl
        settings.cloudModel = preset.model
        _state.update { it.copy(cloudBaseUrl = preset.baseUrl, cloudModel = preset.model) }
    }

    // ----------------------------------------------------------------- gallery

    fun refreshGallery() {
        _state.update { it.copy(galleryLoading = true) }
        viewModelScope.launch {
            val items = withContext(Dispatchers.IO) { gallery.list() }
            val records = withContext(Dispatchers.IO) { generationIndex.load() }
            _state.update { it.copy(gallery = items, galleryRecords = records, galleryLoading = false) }
        }
    }

    fun openGalleryItem(item: GalleryItem) = _state.update { it.copy(viewerItem = item) }

    fun closeGalleryItem() = _state.update { it.copy(viewerItem = null) }

    fun shareGalleryItem(item: GalleryItem) = gallery.share(item.uri)

    fun deleteGalleryItem(item: GalleryItem) {
        viewModelScope.launch {
            val deleted = withContext(Dispatchers.IO) {
                val ok = gallery.delete(item.uri)
                if (ok) generationIndex.remove(item.uri.toString())
                ok
            }
            _state.update {
                it.copy(
                    viewerItem = if (deleted) null else it.viewerItem,
                    message = if (deleted) "Image deleted." else "Could not delete the image.",
                )
            }
            if (deleted) refreshGallery()
        }
    }

    fun regenerateFromGallery(item: GalleryItem) {
        val record = _state.value.galleryRecords[item.uri.toString()]
        if (record == null) {
            _state.update { it.copy(message = "No saved settings for this image.") }
            return
        }
        _state.update {
            withEstimate(
                it.copy(
                    systemPrompt = record.systemPrompt,
                    sessionPrompt = record.sessionPrompt,
                    primaryPrompt = record.primaryPrompt,
                    negative = record.negative,
                    styleId = record.styleId,
                    sizeIndex = record.sizeIndex,
                    steps = record.steps,
                    guidance = record.guidance,
                    viewerItem = null,
                    screen = Screen.GENERATE,
                ),
            )
        }
        generate()
    }

    // ---------------------------------------------------------------- prompts

    fun setSystemPrompt(value: String) = updatePrompt { it.copy(systemPrompt = value) }
    fun setSessionPrompt(value: String) = updatePrompt { it.copy(sessionPrompt = value) }
    fun setPrimaryPrompt(value: String) = updatePrompt { it.copy(primaryPrompt = value) }
    fun setNegative(value: String) = _state.update { it.copy(negative = value) }
    fun setLoraTags(value: String) = _state.update { it.copy(loraTags = value) }

    private fun updatePrompt(block: (UiState) -> UiState) = _state.update { block(it).let(::withEstimate) }

    private fun withEstimate(state: UiState): UiState {
        val style = StylePresets.byId(state.styleId)
        val composed = PromptComposer.compose(
            stack = PromptStack(state.systemPrompt, state.sessionPrompt, state.primaryPrompt),
            stylePositive = style.positive,
            styleNegative = style.negative,
            baseNegative = EngineDefaults.NEGATIVE_BASE,
            extraNegative = if (state.adultMode) EngineDefaults.NEGATIVE_CHILD_EXCLUSION else "",
        )
        return state.copy(tokens = composed.totalTokens, truncated = composed.truncated)
    }

    fun loadExample() {
        _state.update {
            withEstimate(
                it.copy(
                    systemPrompt = "You are a 1960s American comic book artist drawing bold, " +
                        "cel-shaded superhero action with heavy ink lines.",
                    sessionPrompt = "The comic is called \"Big Pickle\". Big Pickle is a caped " +
                        "crimefighter in Open City, battling the Evil Delicatessen, a villain bent on " +
                        "turning the city's heroes into pickle spears. Golden-age throwback, 12-page " +
                        "format, dramatic panel composition.",
                    primaryPrompt = "Big Pickle leaps between rooftop water towers at sunset, cape " +
                        "snapping, the Evil Delicatessen's blimp looming behind him.",
                ),
            )
        }
    }

    // ---------------------------------------------------------------- style and tuning

    fun setStyle(id: String) = updatePrompt {
        val preset = StylePresets.byId(id)
        it.copy(
            styleId = preset.id,
            steps = preset.steps.coerceIn(1, 40),
            guidance = preset.guidance.coerceIn(1f, 12f),
        )
    }
    fun setSize(index: Int) = _state.update { it.copy(sizeIndex = index) }

    fun setSteps(value: Int) {
        _state.update { it.copy(steps = value.coerceIn(1, 40)) }
    }

    fun setGuidance(value: Float) {
        val rounded = (value * 2f).toInt() / 2f
        _state.update { it.copy(guidance = rounded.coerceIn(1f, 12f)) }
    }

    fun setBatch(value: Int) {
        val cap = maxBatch()
        _state.update { it.copy(batch = value.coerceIn(1, cap)) }
    }

    fun setSeedText(value: String) {
        // A1111 stores seeds as a 32-bit integer, so keep the field inside that range.
        _state.update { it.copy(seedText = value.filter { c -> c.isDigit() }.take(10)) }
    }

    fun setUseLlmCompiler(enabled: Boolean) = _state.update { it.copy(useLlmCompiler = enabled) }

    fun setAdultMode(enabled: Boolean) {
        // Prompt-only change: keep the loaded engine rather than reloading weights.
        settings.adultMode = enabled
        updatePrompt { it.copy(adultMode = enabled) }
    }

    fun setAutoSave(enabled: Boolean) {
        settings.autoSave = enabled
        _state.update { it.copy(autoSave = enabled) }
    }

    private fun maxBatch(): Int {
        val planned = _state.value.plan?.batch ?: 1
        // The cloud API renders one image per call in this app. Use the resolved
        // engine (not the raw preference) so AUTO→CLOUD is capped too.
        val engineCap = if (resolveChoice(_state.value) == EngineChoice.CLOUD) 1 else 4
        return min(planned, engineCap).coerceAtLeast(1)
    }

    // ---------------------------------------------------------------- reference image

    fun setReference(uri: Uri?) {
        if (uri == null) return
        if (_state.value.isGenerating) {
            _state.update { it.copy(message = "Wait for the current run to finish before changing the reference.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(status = "Reading reference image…") }
            val bitmap = withContext(Dispatchers.IO) { decodeReference(uri) }
            if (bitmap == null) {
                _state.update { it.copy(status = "", message = "That image could not be read.") }
            } else {
                _state.update {
                    it.copy(
                        reference = bitmap,
                        status = "",
                        message = "Reference loaded. Use only your own adult photo or a fictional " +
                            "character — never a minor or another real person. It is sent only to " +
                            "the engine you chose.",
                    )
                }
            }
        }
    }

    fun clearReference() {
        if (_state.value.isGenerating) {
            _state.update { it.copy(message = "Wait for the current run to finish before changing the reference.") }
            return
        }
        _state.update { it.copy(reference = null) }
    }

    fun setStrength(value: Float) = _state.update {
        it.copy(strength = (Math.round(value * 100f) / 100f).coerceIn(0.05f, 0.95f))
    }

    private fun decodeReference(uri: Uri): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        app.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        while (longest / sample > 1280) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = app.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        }
        val orientation = runCatching {
            app.contentResolver.openInputStream(uri)?.use { stream ->
                android.media.ExifInterface(stream).getAttributeInt(
                    android.media.ExifInterface.TAG_ORIENTATION,
                    android.media.ExifInterface.ORIENTATION_NORMAL,
                )
            }
        }.getOrNull() ?: android.media.ExifInterface.ORIENTATION_NORMAL
        applyExif(decoded, orientation)
    }.getOrNull()

    /** Phone cameras store rotation in EXIF; without this, photos arrive sideways. */
    private fun applyExif(bitmap: Bitmap?, orientation: Int): Bitmap? {
        if (bitmap == null) return null
        val matrix = android.graphics.Matrix()
        when (orientation) {
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            android.media.ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            android.media.ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
        }
        if (matrix.isIdentity) return bitmap
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    // ---------------------------------------------------------------- hardware

    fun refreshDevice() {
        viewModelScope.launch {
            val profile = withContext(Dispatchers.IO) { DeviceAdvisor.scan(app) }
            val plan = withContext(Dispatchers.Default) { DeviceAdvisor.recommend(profile) }
            val firstPlan = !planApplied
            planApplied = true
            _state.update {
                it.copy(
                    profile = profile,
                    plan = plan,
                    steps = if (firstPlan) plan.steps else it.steps.coerceIn(1, 40),
                    guidance = if (firstPlan) plan.guidance else it.guidance.coerceIn(1f, 12f),
                    batch = if (firstPlan) plan.batch else min(it.batch, plan.batch),
                )
            }
            refreshEnginePreview()
        }
    }

    // ---------------------------------------------------------------- models

    fun refreshModels() {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { models.list() }
            val active = withContext(Dispatchers.IO) { models.active() }
            _state.update { it.copy(models = list, activeModel = active) }
            refreshEnginePreview()
        }
    }

    fun selectModel(model: StoredModel) {
        if (_state.value.isGenerating) {
            _state.update { it.copy(message = "Wait for the current run to finish before switching models.") }
            return
        }
        models.select(model)
        applyRecommendations(model)
        resetEngine()
        refreshModels()
        _state.update { it.copy(message = "${model.name} selected.") }
    }

    fun deleteModel(model: StoredModel) {
        if (_state.value.isGenerating) {
            _state.update { it.copy(message = "Wait for the current run to finish before deleting a model.") }
            return
        }
        viewModelScope.launch {
            val deleted = withContext(Dispatchers.IO) { models.delete(model) }
            resetEngine()
            refreshModels()
            _state.update {
                it.copy(message = if (deleted) "${model.name} deleted." else "Could not delete ${model.name}.")
            }
        }
    }

    fun importModelFile(uri: Uri) {
        if (_state.value.isGenerating) {
            _state.update { it.copy(message = "Wait for the current run to finish before importing a model.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(status = "Copying model file…") }
            val kind = if (uri.lastPathSegment?.contains("lora", ignoreCase = true) == true) {
                ModelKind.LORA
            } else {
                ModelKind.CHECKPOINT
            }
            val result = models.importFile(uri, kind)
            _state.update { it.copy(status = "") }
            result.onSuccess { model ->
                _state.update {
                    it.copy(
                        message = if (model.runnableLocally) {
                            "${model.name} imported."
                        } else {
                            "${model.name} imported, but it is not a runnable ONNX bundle yet."
                        },
                    )
                }
                refreshModels()
            }.onFailure { error ->
                _state.update { it.copy(message = "Import failed: ${error.message}") }
            }
        }
    }

    fun importModelFolder(uri: Uri) {
        if (_state.value.isGenerating) {
            _state.update { it.copy(message = "Wait for the current run to finish before importing a model.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(status = "Copying model folder…") }
            val result = models.importTree(uri)
            _state.update { it.copy(status = "") }
            result.onSuccess { model ->
                _state.update {
                    it.copy(
                        message = if (model.runnableLocally) {
                            "${model.name} imported."
                        } else {
                            "${model.name} is not a complete ONNX bundle yet " +
                                "(needs text_encoder/, unet/ and vae_decoder/)."
                        },
                    )
                }
                refreshModels()
            }.onFailure { error ->
                _state.update { it.copy(message = "Import failed: ${error.message}") }
            }
        }
    }

    fun refreshCatalog() {
        if (_state.value.catalogBusy) return
        _state.update { it.copy(catalogBusy = true) }
        viewModelScope.launch {
            val result = catalogRepository.load(settings.catalogUrl)
            _state.update { it.copy(catalogBusy = false) }
            result.onSuccess { entries -> _state.update { it.copy(catalog = entries) } }
                .onFailure { error ->
                    _state.update { it.copy(message = "Catalog unavailable: ${error.message}") }
                }
        }
    }

    fun installCatalog(entry: CatalogEntry) {
        if (_state.value.isGenerating) {
            _state.update { it.copy(message = "Wait for the current run to finish before installing a model.") }
            return
        }
        if (!entry.configured) {
            _state.update {
                it.copy(
                    message = "No download URL is configured for ${entry.name}. " +
                        "Host the zip and add its URL to the catalog, or import a bundle from Files.",
                )
            }
            return
        }
        if (entry.minRamMb > (_state.value.profile?.totalRamMb ?: 0) && _state.value.profile != null) {
            _state.update {
                it.copy(message = "${entry.name} needs at least ${entry.minRamMb / 1024} GB RAM on this phone.")
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(download = DownloadState("Downloading ${entry.name}", 0f)) }
            val result = catalogRepository.install(entry, models) { copied, total ->
                val fraction = if (total > 0) copied.toFloat() / total else 0f
                _state.update { it.copy(download = DownloadState("Downloading ${entry.name}", fraction)) }
            }
            _state.update { it.copy(download = null) }
            result.onSuccess { model ->
                models.select(model)
                applyRecommendations(model)
                resetEngine()
                _state.update {
                    it.copy(
                        message = "${model.name} installed and selected.",
                        screen = Screen.GENERATE,
                    )
                }
                refreshModels()
            }.onFailure { error ->
                _state.update { it.copy(message = "Install failed: ${error.message}") }
            }
        }
    }

    // ---------------------------------------------------------------- settings

    fun setEngineChoice(choice: EngineChoice) {
        if (_state.value.isGenerating) {
            _state.update { it.copy(message = "Wait for the current run to finish before switching engines.") }
            return
        }
        settings.engineChoice = choice
        _state.update { it.copy(engineChoice = choice) }
        setBatch(_state.value.batch)
        resetEngine()
        refreshEnginePreview()
    }

    fun setRemoteUrl(value: String) {
        settings.remoteUrl = value
        _state.update { it.copy(remoteUrl = value) }
        connectionChanged()
    }

    fun setRemoteAuth(value: String) {
        settings.remoteAuth = value
        _state.update { it.copy(remoteAuth = value) }
        connectionChanged()
    }

    fun setCloudBaseUrl(value: String) {
        settings.cloudBaseUrl = value
        _state.update { it.copy(cloudBaseUrl = value) }
        connectionChanged()
    }

    fun setCloudKey(value: String) {
        settings.cloudKey = value
        _state.update { it.copy(cloudKey = value) }
        connectionChanged()
    }

    fun setCloudModel(value: String) {
        settings.cloudModel = value
        _state.update { it.copy(cloudModel = value) }
        connectionChanged()
    }

    fun setLlmBaseUrl(value: String) {
        settings.llmBaseUrl = value
        _state.update { it.copy(llmBaseUrl = value) }
        connectionChanged()
    }

    fun setLlmKey(value: String) {
        settings.llmKey = value
        _state.update { it.copy(llmKey = value) }
        connectionChanged()
    }

    fun setLlmModel(value: String) {
        settings.llmModel = value
        _state.update { it.copy(llmModel = value) }
        connectionChanged()
    }

    fun setCatalogUrl(value: String) {
        settings.catalogUrl = value
        _state.update { it.copy(catalogUrl = value) }
    }

    private fun connectionChanged() {
        // The in-flight run keeps the engine it started with; the new URL/key
        // applies on the next run. Do not relabel or close anything mid-run.
        if (_state.value.isGenerating) return
        resetEngine()
        refreshEnginePreview()
    }

    fun testRemote() {
        val url = _state.value.remoteUrl
        if (url.isBlank()) {
            _state.update { it.copy(message = "Enter the server URL first, e.g. http://192.168.1.20:7860") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(status = "Testing A1111 server…") }
            val probe = RemoteSdEngine(url, _state.value.remoteAuth)
            val result = probe.load(File(app.filesDir, "remote"))
            probe.close()
            _state.update {
                it.copy(
                    status = "",
                    message = result.fold(
                        onSuccess = { "A1111/Forge is reachable." },
                        onFailure = { error -> "A1111 test failed: ${error.message}" },
                    ),
                )
            }
        }
    }

    /**
     * Spends one real request so "does my key work" gets a truthful answer
     * instead of a shape check. Uses 1024x1024 because hosted models usually
     * reject 512x512.
     */
    fun testCloudRender() {
        val account = _state.value
        if (account.cloudBaseUrl.isBlank() || account.cloudKey.isBlank()) {
            _state.update { it.copy(message = "Enter the cloud base URL and API key first.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(status = "Sending a test render…") }
            val probe = OpenAiImageEngine(
                account.cloudBaseUrl,
                account.cloudKey,
                account.cloudModel.ifBlank { "gpt-image-1" },
            )
            val result = runCatching {
                probe.load(File(app.filesDir, "cloud")).getOrThrow()
                probe.generate(
                    GenerationRequest(
                        prompt = "a single red apple on a plain white background, product photo",
                        negativePrompt = "",
                        width = 1024,
                        height = 1024,
                        steps = 1,
                        guidance = 1f,
                        seed = 1L,
                    ),
                    onProgress = {},
                )
            }
            probe.close()
            _state.update {
                it.copy(
                    status = "",
                    message = result.fold(
                        onSuccess = { image ->
                            "Cloud test render succeeded (${image.width}×${image.height})."
                        },
                        onFailure = { error ->
                            "Cloud test render failed: ${error.message}"
                        },
                    ),
                )
            }
        }
    }

    fun testCloud() {
        val account = _state.value
        if (account.cloudBaseUrl.isBlank() || account.cloudKey.isBlank()) {
            _state.update { it.copy(message = "Enter the cloud base URL and API key first.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(status = "Checking cloud settings…") }
            val probe = OpenAiImageEngine(
                account.cloudBaseUrl,
                account.cloudKey,
                account.cloudModel.ifBlank { "gpt-image-1" },
            )
            val result = probe.load(File(app.filesDir, "cloud"))
            probe.close()
            _state.update {
                it.copy(
                    status = "",
                    message = result.fold(
                        onSuccess = { "Cloud settings look complete. Only a real render proves the model name." },
                        onFailure = { error -> "Cloud settings incomplete: ${error.message}" },
                    ),
                )
            }
        }
    }

    // ---------------------------------------------------------------- engine selection

    private fun resolveChoice(state: UiState): EngineChoice {
        if (state.engineChoice != EngineChoice.AUTO) return state.engineChoice
        val hasLocal = state.activeModel?.runnableLocally == true
        val hasRemote = state.remoteUrl.isNotBlank()
        val hasCloud = state.cloudBaseUrl.isNotBlank() && state.cloudKey.isNotBlank()
        val limited = state.plan?.tier == DeviceTier.LIMITED
        return when {
            limited && hasRemote -> EngineChoice.A1111
            limited && hasCloud -> EngineChoice.CLOUD
            hasLocal -> EngineChoice.LOCAL
            hasRemote -> EngineChoice.A1111
            hasCloud -> EngineChoice.CLOUD
            else -> EngineChoice.LOCAL
        }
    }

    fun refreshEnginePreview() {
        val current = _state.value
        val choice = resolveChoice(current)
        val local = current.activeModel
        val label = when (choice) {
            EngineChoice.LOCAL ->
                if (local?.runnableLocally == true) "On-device · ${local.name}" else "Preview · no model"
            EngineChoice.A1111 -> "Remote · A1111/Forge"
            EngineChoice.CLOUD -> "Cloud · BYOK"
            EngineChoice.AUTO -> "Auto"
        }
        val note = when {
            choice == EngineChoice.LOCAL && local?.runnableLocally != true ->
                "No runnable ONNX bundle is installed, so you will see a placeholder image. " +
                    "Import a bundle in Models or set up a remote."
            choice == EngineChoice.LOCAL ->
                local?.let { "Runs fully offline. ${it.format.name} · ${it.sizeMb} MB." }
                    ?: "No runnable ONNX bundle is installed."
            choice == EngineChoice.A1111 ->
                "Prompts, references and LoRAs are sent to ${current.remoteUrl.ifBlank { "your server" }}."
            choice == EngineChoice.CLOUD ->
                "Prompts are sent to ${current.cloudBaseUrl.ifBlank { "your cloud provider" }}. " +
                    "Most cloud APIs ignore negative prompts and LoRAs."
            else -> ""
        }
        _state.update {
            it.copy(
                engineLabel = label,
                engineNote = note,
                resolvedEngine = choice,
                // Keep the slider and the button honest when the resolved engine
                // only renders one image per call (cloud).
                batch = if (choice == EngineChoice.CLOUD) {
                    1
                } else {
                    val listedCap = min(it.plan?.batch ?: 1, 4).coerceAtLeast(1)
                    it.batch.coerceIn(1, listedCap)
                },
            )
        }
    }

    /**
     * Turbo and LCM checkpoints are unusable at the style defaults (28 steps,
     * CFG 7), so a bundle that declares its own recipe overrides them once.
     */
    private fun applyRecommendations(model: StoredModel) {
        if (model.recommendedSteps > 0) setSteps(model.recommendedSteps)
        if (model.recommendedGuidance > 0f) setGuidance(model.recommendedGuidance)
    }

    /**
     * A 4 GB tablet has roughly 2 GB left for the app; a 512px CFG run holds the
     * weights, two 64x64 UNet passes and the VAE at once and can be killed by
     * the OS. Drop the long edge to 384 (still a multiple of 64) below 6 GB.
     */
    private fun fitSizeToMemory(size: SizePreset): SizePreset {
        val local = when (_state.value.engineChoice) {
            EngineChoice.LOCAL -> true
            EngineChoice.AUTO -> _state.value.activeModel?.runnableLocally == true
            else -> false
        }
        val ram = _state.value.profile?.totalRamMb ?: return size
        val longEdge = maxOf(size.width, size.height)
        if (!local || ram >= 6000 || longEdge <= 384) return size
        val factor = 384f / longEdge
        fun snap(value: Int) = ((value * factor / 64f).roundToInt() * 64).coerceAtLeast(256)
        return size.copy(width = snap(size.width), height = snap(size.height))
    }

    private fun resetEngine() {
        if (_state.value.isGenerating) return
        closeEngine()
    }

    private fun closeEngine() {
        engine?.close()
        engine = null
        engineKey = ""
    }

    /**
     * Builds or reuses the engine for the resolved choice. Remote engines stay
     * loaded so a batch does not reconnect for every image.
     */
    private suspend fun ensureEngine(choice: EngineChoice): Result<Unit> {
        val current = _state.value
        val key = when (choice) {
            EngineChoice.LOCAL -> "local:${current.activeModel?.id ?: "mock"}"
            EngineChoice.A1111 -> "a1111:${current.remoteUrl}:${current.remoteAuth.hashCode()}"
            EngineChoice.CLOUD -> "cloud:${current.cloudBaseUrl}:${current.cloudModel}"
            EngineChoice.AUTO -> "auto"
        }
        engine?.let { existing ->
            if (engineKey == key && existing.isReady) return Result.success(Unit)
        }
        closeEngine()
        _state.update { it.copy(status = "Loading ${if (choice == EngineChoice.LOCAL) "model" else "connection"}…") }

        val candidate: Pair<DiffusionEngine, File> = when (choice) {
            EngineChoice.LOCAL -> {
                val model = current.activeModel?.takeIf { it.runnableLocally }
                if (model != null) {
                    OnnxDiffusionEngine(app) to model.dir
                } else {
                    MockDiffusionEngine() to File(app.filesDir, "models/mock")
                }
            }
            EngineChoice.A1111 -> {
                if (current.remoteUrl.isBlank()) {
                    return Result.failure(IllegalStateException("Add your A1111/Forge URL in Settings."))
                }
                RemoteSdEngine(current.remoteUrl, current.remoteAuth) to File(app.filesDir, "remote")
            }
            EngineChoice.CLOUD -> {
                if (current.cloudBaseUrl.isBlank() || current.cloudKey.isBlank()) {
                    return Result.failure(IllegalStateException("Add a cloud base URL and API key in Settings."))
                }
                OpenAiImageEngine(
                    current.cloudBaseUrl,
                    current.cloudKey,
                    current.cloudModel.ifBlank { "gpt-image-1" },
                ) to File(app.filesDir, "cloud")
            }
            EngineChoice.AUTO -> MockDiffusionEngine() to File(app.filesDir, "models/mock")
        }

        val load = candidate.first.load(candidate.second)
        if (load.isFailure) {
            candidate.first.close()
            return load
        }
        engine = candidate.first
        engineKey = key
        val label = if (choice == EngineChoice.LOCAL) {
            current.activeModel
                ?.takeIf { it.runnableLocally }
                ?.let { "On-device · ${it.name}" }
                ?: candidate.first.capabilities.label
        } else {
            candidate.first.capabilities.label
        }
        _state.update {
            it.copy(
                engineLabel = label,
                modelReady = candidate.first.isReady,
            )
        }
        return Result.success(Unit)
    }

    /**
     * Parses the free-text LoRA field. Accepts `name`, `name:0.7` and the A1111
     * `<lora:name:0.7>` form, separated by commas or newlines. Local ONNX ignores
     * these; the A1111 engine forwards them.
     */
    private fun parseLoras(text: String): List<LoraRef> =
        text.split(',', '\n').mapNotNull { raw ->
            val cleaned = raw.trim().removePrefix("<lora:").removeSuffix(">")
            if (cleaned.isBlank()) return@mapNotNull null
            val parts = cleaned.split(':')
            val name = parts.first().trim()
            if (name.isBlank()) return@mapNotNull null
            val weight = parts.getOrNull(1)?.trim()?.toFloatOrNull() ?: 0.8f
            LoraRef(name = name, weight = weight.coerceIn(0f, 2f))
        }

    // ---------------------------------------------------------------- generation

    fun generate() {
        val current = _state.value
        if (current.isGenerating) return
        if (current.primaryPrompt.isBlank() && current.sessionPrompt.isBlank() && current.systemPrompt.isBlank()) {
            _state.update { it.copy(error = "Write what you want in at least one prompt box.") }
            return
        }

        val guard = PromptGuard(safety.minorTerms, safety.realPeople, current.adultMode)
        val extraNegatives = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        val tiers = listOf(
            "System prompt" to current.systemPrompt,
            "Session prompt" to current.sessionPrompt,
            "Image prompt" to current.primaryPrompt,
        )
        for ((label, text) in tiers) {
            if (text.isBlank()) continue
            when (val verdict = guard.check(text)) {
                is PromptGuard.Verdict.Reject -> {
                    _state.update { it.copy(error = rejectMessage(label, verdict)) }
                    return
                }
                is PromptGuard.Verdict.Allow -> {
                    if (verdict.extraNegative.isNotBlank()) extraNegatives += verdict.extraNegative
                    warnings += verdict.warnings
                }
            }
        }

        val style = StylePresets.byId(current.styleId)
        val size = fitSizeToMemory(
            StylePresets.sizes[current.sizeIndex.coerceIn(0, StylePresets.sizes.lastIndex)],
        )
        val stack = PromptStack(current.systemPrompt, current.sessionPrompt, current.primaryPrompt)
        val baseNegative = listOf(EngineDefaults.NEGATIVE_BASE, current.negative)
            .filter { it.isNotBlank() }
            .joinToString(", ")
        val literal = PromptComposer.compose(
            stack = stack,
            stylePositive = style.positive,
            styleNegative = style.negative,
            baseNegative = baseNegative,
            extraNegative = extraNegatives.distinct().joinToString(", "),
        )
        // Each tier is checked above, but the engine sees them concatenated.
        // Re-check the whole prompt so a violation split across tiers cannot slip through.
        val combined = listOf(current.systemPrompt, current.sessionPrompt, current.primaryPrompt)
            .filter { it.isNotBlank() }
            .joinToString("\n")
        if (combined.isNotBlank()) {
            val combinedVerdict = guard.check(combined)
            if (combinedVerdict is PromptGuard.Verdict.Reject) {
                _state.update { it.copy(error = rejectMessage("combined prompt", combinedVerdict)) }
                return
            }
        }
        val seed = (current.seedText.toLongOrNull() ?: (System.nanoTime() and 0xFFFFFFFFL)) and 0xFFFFFFFFL
        val requested = current.batch.coerceIn(1, maxBatch())
        val reference = current.reference
        val strength = current.strength
        val adultMode = current.adultMode
        val loras = parseLoras(current.loraTags)
        val steps = current.steps
        val guidance = current.guidance

        _state.update {
            it.copy(
                isGenerating = true,
                celebrate = false,
                progress = 0f,
                error = null,
                warnings = warnings.distinct(),
                results = emptyList(),
                lastSeed = seed,
                status = "Preparing…",
            )
        }

        generationJob = viewModelScope.launch {
            try {
                val choice = resolveChoice(_state.value)
                _state.update { it.copy(status = "Loading engine…") }
                val prepared = ensureEngine(choice)
                if (prepared.isFailure) {
                    fail("Engine unavailable: ${prepared.exceptionOrNull()?.message}")
                    return@launch
                }
                val active = checkNotNull(engine) { "Engine not available" }
                val caps = active.capabilities

                if (reference != null && !caps.img2img) {
                    fail(
                        "“${caps.label}” cannot use a reference image. Switch to the A1111 remote " +
                            "in Settings, or install a bundle that includes vae_encoder/model.onnx.",
                    )
                    return@launch
                }

                val count = requested.coerceAtMost(caps.maxBatch.coerceAtLeast(1))
                var positive = literal.positive
                var negative = literal.negative
                val liveWarnings = warnings.toMutableList()

                if (loras.isNotEmpty() && !caps.lora) {
                    liveWarnings += "LoRA tags were ignored: ${caps.label} cannot apply them."
                }

                if (current.useLlmCompiler && current.llmBaseUrl.isNotBlank() && current.llmModel.isNotBlank()) {
                    _state.update { it.copy(status = "Compiling prompt…") }
                    val compiled = LlmPromptCompiler(
                        current.llmBaseUrl,
                        current.llmKey,
                        current.llmModel,
                    ).compile(stack, style.positive)
                    compiled.onSuccess { text ->
                        when (val verdict = guard.check(text)) {
                            is PromptGuard.Verdict.Reject ->
                                liveWarnings += "LLM prompt was blocked by the safety filter; used the literal composition."
                            is PromptGuard.Verdict.Allow -> {
                                val merged = listOf(style.positive, text).joinToString(", ")
                                positive = PromptComposer.truncateWords(
                                    merged,
                                    PromptComposer.CLIP_TOKENS - 3,
                                )
                                if (verdict.extraNegative.isNotBlank()) negative += ", " + verdict.extraNegative
                            }
                        }
                    }.onFailure {
                        liveWarnings += "LLM compiler unavailable; used the literal composition."
                    }
                }

                val produced = mutableListOf<GeneratedImage>()
                for (index in 0 until count) {
                    val imageSeed = (seed + index) and 0xFFFFFFFFL
                    val label = if (count > 1) "Image ${index + 1} of $count" else "Image"
                    _state.update { it.copy(status = "$label · starting…") }

                    val request = GenerationRequest(
                        prompt = positive,
                        negativePrompt = negative,
                        width = size.width,
                        height = size.height,
                        steps = steps,
                        guidance = guidance,
                        seed = imageSeed,
                        initImage = reference,
                        strength = strength,
                        loras = loras,
                    )

                    val bitmap = active.generate(request) { progress ->
                        val overall = (index + progress.step.toFloat() / progress.total.coerceAtLeast(1)) / count
                        _state.update {
                            it.copy(
                                progress = overall.coerceIn(0f, 1f),
                                status = "$label · step ${progress.step}/${progress.total} · " +
                                    "${progress.elapsedMs / 1000}s",
                            )
                        }
                    }

                    val savedUri = if (settings.autoSave) {
                        withContext(Dispatchers.IO) {
                            output.save(bitmap, "confusionengine_${imageSeed}").getOrNull()?.also { uri ->
                                generationIndex.record(
                                    GenerationRecord(
                                        uri = uri.toString(),
                                        composedPrompt = positive,
                                        systemPrompt = current.systemPrompt,
                                        sessionPrompt = current.sessionPrompt,
                                        primaryPrompt = current.primaryPrompt,
                                        negative = current.negative,
                                        seed = imageSeed,
                                        styleId = current.styleId,
                                        sizeIndex = current.sizeIndex,
                                        steps = steps,
                                        guidance = guidance,
                                        createdAt = System.currentTimeMillis(),
                                    ),
                                )
                            }
                        }
                    } else {
                        null
                    }
                    produced += GeneratedImage(
                        bitmap = bitmap,
                        seed = imageSeed,
                        prompt = positive,
                        savedUri = savedUri,
                        systemPrompt = current.systemPrompt,
                        sessionPrompt = current.sessionPrompt,
                        primaryPrompt = current.primaryPrompt,
                        negative = current.negative,
                        styleId = current.styleId,
                        sizeIndex = current.sizeIndex,
                        steps = steps,
                        guidance = guidance,
                    )
                    _state.update { it.copy(results = produced.toList()) }
                }

                if (adultMode) liveWarnings += "Adult mode: child-exclusion negatives were applied."

                _state.update {
                    it.copy(
                        isGenerating = false,
                        celebrate = true,
                        progress = 1f,
                        status = buildString {
                            append("Done · $count image")
                            if (count != 1) append('s')
                            append(" · ${size.label}")
                            if (settings.autoSave) append(" · saved to ${output.folderLabel}")
                        },
                        warnings = it.warnings + liveWarnings.distinct(),
                    )
                }
                viewModelScope.launch {
                    delay(2_500)
                    _state.update { it.copy(celebrate = false) }
                }
            } catch (cancelled: CancellationException) {
                _state.update { it.copy(isGenerating = false, celebrate = false, status = "Cancelled.") }
            } catch (error: Throwable) {
                fail(error.message ?: "Generation failed.")
            } finally {
                generationJob = null
            }
        }
    }

    fun cancelGeneration() {
        val job = generationJob
        if (job == null) {
            _state.update { it.copy(isGenerating = false, progress = 0f, status = "Cancelled.") }
            return
        }
        job.cancel()
        // The ONNX call itself is not interruptible, so keep the UI locked until
        // the current step returns instead of allowing a second concurrent run.
        _state.update { it.copy(status = "Cancelling after the current step…") }
    }

    private fun fail(message: String?) {
        _state.update {
            it.copy(
                isGenerating = false,
                progress = 0f,
                status = "",
                error = message ?: "Generation failed.",
            )
        }
    }

    private fun rejectMessage(label: String, reject: PromptGuard.Verdict.Reject): String = when (reject.reason) {
        PromptGuard.Reason.EMPTY -> "$label is empty."
        PromptGuard.Reason.MINOR_REFERENCE ->
            "Blocked in the $label: it references a minor (\"${reject.matched}\")."
        PromptGuard.Reason.REAL_PERSON ->
            "Blocked in the $label: real people cannot be depicted (\"${reject.matched}\")."
    }

    // ---------------------------------------------------------------- results

    fun saveResult(image: GeneratedImage) {
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) {
                output.save(image.bitmap, "confusionengine_${image.seed}").getOrNull()?.also { saved ->
                    generationIndex.record(
                        GenerationRecord(
                            uri = saved.toString(),
                            composedPrompt = image.prompt,
                            systemPrompt = image.systemPrompt,
                            sessionPrompt = image.sessionPrompt,
                            primaryPrompt = image.primaryPrompt,
                            negative = image.negative,
                            seed = image.seed,
                            styleId = image.styleId,
                            sizeIndex = image.sizeIndex,
                            steps = image.steps,
                            guidance = image.guidance,
                            createdAt = System.currentTimeMillis(),
                        ),
                    )
                }
            }
            if (uri == null) {
                _state.update { it.copy(message = "Could not save the image.") }
            } else {
                _state.update { current ->
                    current.copy(
                        results = current.results.map {
                            if (it.seed == image.seed) it.copy(savedUri = uri) else it
                        },
                        message = "Saved to ${output.folderLabel}.",
                    )
                }
            }
        }
    }

    fun openResult(image: GeneratedImage) {
        val uri = image.savedUri
        if (uri != null) {
            output.open(uri)
            return
        }
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                output.save(image.bitmap, "confusionengine_${image.seed}").getOrNull()
            }
            if (saved != null) {
                _state.update { current ->
                    current.copy(
                        results = current.results.map {
                            if (it.seed == image.seed) it.copy(savedUri = saved) else it
                        },
                    )
                }
                output.open(saved)
            } else {
                _state.update { it.copy(message = "Could not open the image.") }
            }
        }
    }

    override fun onCleared() {
        val job = generationJob
        generationJob = null
        if (job != null && job.isActive) {
            // The ONNX call is blocking; closing sessions under it can crash the
            // process. Close them only once the job has actually finished.
            job.invokeOnCompletion { closeEngine() }
            job.cancel()
        } else {
            closeEngine()
        }
        super.onCleared()
    }
}
