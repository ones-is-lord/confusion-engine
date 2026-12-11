package dev.confusionengine.app.engine

import android.graphics.Bitmap
import java.io.File

/** A LoRA reference. Local ONNX cannot apply these at runtime; remote engines can. */
data class LoraRef(val name: String, val weight: Float = 0.8f)

/**
 * A fully-resolved generation request. Style text is already baked in by the
 * prompt composer; [initImage] drives img2img when the engine supports it.
 */
data class GenerationRequest(
    val prompt: String,
    val negativePrompt: String,
    val width: Int,
    val height: Int,
    val steps: Int,
    val guidance: Float,
    val seed: Long,
    val initImage: Bitmap? = null,
    /** 0 = ignore reference, 1 = ignore prompt. Only used when initImage != null. */
    val strength: Float = 0.55f,
    val loras: List<LoraRef> = emptyList(),
)

data class StepProgress(val step: Int, val total: Int, val elapsedMs: Long)

data class EngineCapabilities(
    val label: String,
    val onDevice: Boolean,
    val img2img: Boolean,
    val lora: Boolean,
    val maxBatch: Int,
)

/**
 * Contract for a latent-diffusion backend. Implementations are single-flight;
 * callers serialise generation.
 */
interface DiffusionEngine {
    val capabilities: EngineCapabilities
    val isReady: Boolean

    suspend fun load(modelDir: File): Result<Unit>

    suspend fun generate(
        request: GenerationRequest,
        onProgress: (StepProgress) -> Unit,
    ): Bitmap

    fun close()
}

object EngineDefaults {
    const val NEGATIVE_BASE =
        "lowres, worst quality, low quality, blurry, jpeg artifacts, " +
            "text, watermark, signature, username, error, extra digits, " +
            "bad anatomy, bad hands, extra fingers, missing fingers, mutated hands, " +
            "deformed, disfigured, cropped, out of frame"

    /** Applied on top of NEGATIVE_BASE whenever adult mode is enabled. */
    const val NEGATIVE_CHILD_EXCLUSION =
        "child, children, kid, toddler, infant, baby, minor, underage, " +
            "loli, shota, chibi proportions, childlike body, flat chest, " +
            "school uniform, schoolgirl, schoolboy"

    const val VAE_SCALE = 0.18215f
}
