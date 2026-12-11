package dev.confusionengine.app.engine

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.util.Random
import kotlin.math.roundToLong

/**
 * Latent diffusion via ONNX Runtime. Expects an Optimum-style export:
 *
 *   text_encoder/model.onnx  : input_ids int64[1,77]        -> last_hidden_state f32[1,77,768]
 *   unet/model.onnx          : sample f32[1,4,h,w], timestep int64[1],
 *                              encoder_hidden_states f32[1,77,768] -> f32[1,4,h,w]
 *   vae_decoder/model.onnx   : latent_sample f32[1,4,h,w]   -> sample f32[1,3,H,W] in [-1,1]
 *   vae_encoder/model.onnx   : sample f32[1,3,H,W] in [-1,1] -> latent_sample f32[1,4,h,w]
 *                              (optional; present = reference images work)
 *
 * VERIFY against your own export: tensor names, timestep dtype (int64 vs f32)
 * and whether the VAE output needs clamping. Those are the usual mismatches.
 */
class OnnxDiffusionEngine(private val context: Context) : DiffusionEngine {

    private var env: OrtEnvironment? = null
    private var textEncoder: OrtSession? = null
    private var unet: OrtSession? = null
    private var vaeDecoder: OrtSession? = null
    private var vaeEncoder: OrtSession? = null
    private var tokenizer: ClipTokenizer? = null
    private var sessionOptions: OrtSession.SessionOptions? = null
    private val scheduler = EulerAncestralScheduler()

    /**
     * Most SD1.5 ONNX exports take an int64 timestep, but some take float32.
     * Detect it at load time so the first run does not silently produce noise.
     */
    private var timestepIsFloat = false

    @Volatile
    override var isReady: Boolean = false
        private set

    // img2img is enabled once a vae_encoder graph is present (see load()).
    override val capabilities: EngineCapabilities
        get() = EngineCapabilities(
            label = "On-device · ONNX",
            onDevice = true,
            img2img = vaeEncoder != null,
            lora = false,
            maxBatch = 4,
        )

    override suspend fun load(modelDir: File): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            close()
            val environment = OrtEnvironment.getEnvironment()
            val options = OrtSession.SessionOptions().apply {
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(1, 4))
            }
            // SessionOptions must outlive every session created from it.
            sessionOptions = options
            textEncoder = environment.createSession(
                requireOnnx(modelDir, "text_encoder").absolutePath,
                options,
            )
            unet = environment.createSession(
                requireOnnx(modelDir, "unet").absolutePath,
                options,
            )
            vaeDecoder = environment.createSession(
                requireOnnx(modelDir, "vae_decoder").absolutePath,
                options,
            )
            vaeEncoder = findOnnx(modelDir, "vae_encoder")?.let { file ->
                environment.createSession(file.absolutePath, options)
            }
            timestepIsFloat = runCatching {
                val session = checkNotNull(unet)
                val name = inputName(session, "timestep", "timesteps", "t")
                (session.inputInfo[name]?.info as? TensorInfo)?.type == OnnxJavaType.FLOAT
            }.getOrDefault(false)
            tokenizer = loadTokenizer(modelDir)
            env = environment
            isReady = true
        }.onFailure { close() }
    }

    private fun loadTokenizer(modelDir: File): ClipTokenizer {
        val bundleDir = File(modelDir, "tokenizer")
        if (File(bundleDir, "vocab.json").isFile && File(bundleDir, "merges.txt").isFile) {
            return ClipTokenizer.load(bundleDir)
        }
        return runCatching { ClipTokenizer.load(context) }.getOrElse {
            error(
                "No CLIP tokenizer found. Add vocab.json and merges.txt to " +
                    "assets/tokenizer/ (build-time) or include a tokenizer/ folder " +
                    "in this model bundle.",
            )
        }
    }

    override suspend fun generate(
        request: GenerationRequest,
        onProgress: (StepProgress) -> Unit,
    ): Bitmap = withContext(Dispatchers.Default) {
        val environment = checkNotNull(env) { "engine not loaded" }
        val encoderSession = checkNotNull(textEncoder) { "text encoder missing" }
        val unetSession = checkNotNull(unet) { "unet missing" }
        val decoderSession = checkNotNull(vaeDecoder) { "vae missing" }
        val clip = checkNotNull(tokenizer) { "tokenizer missing" }

        val started = System.currentTimeMillis()
        val cond = runTextEncoder(environment, encoderSession, clip.encode(request.prompt))
        val uncond = if (request.guidance > 1.01f) {
            runTextEncoder(environment, encoderSession, clip.encode(request.negativePrompt))
        } else {
            cond
        }

        val latentHeight = request.height / 8
        val latentWidth = request.width / 8
        val count = 4 * latentHeight * latentWidth
        val schedule = scheduler.schedule(request.steps)
        val rng = Random(request.seed)

        val initLatents = request.initImage?.let { source ->
            val encoder = checkNotNull(vaeEncoder) {
                "This model bundle has no vae_encoder graph, so it cannot use a reference image."
            }
            runVaeEncode(environment, encoder, source, request.width, request.height)
        }

        // img2img: start part-way down the noise schedule, matching diffusers'
        // StableDiffusionImg2ImgPipeline:
        //   init_timestep = min(int(steps * strength), steps)
        //   t_start      = steps - init_timestep
        // strength 1 = ignore the reference, small values keep most of it.
        val startStep = if (initLatents != null) {
            val initTimestep = (request.steps * request.strength.coerceIn(0f, 1f)).toInt()
                .coerceAtMost(request.steps)
            (request.steps - initTimestep).coerceIn(0, request.steps - 1)
        } else {
            0
        }

        var latents = if (initLatents != null) {
            val startSigma = schedule.sigmas[startStep]
            FloatArray(count) { initLatents[it] + (rng.nextGaussian() * startSigma).toFloat() }
        } else {
            FloatArray(count) { (rng.nextGaussian() * scheduler.initNoiseSigma).toFloat() }
        }

        val totalSteps = request.steps - startStep
        for (step in startStep until request.steps) {
            val sigma = schedule.sigmas[step]
            val sigmaNext = schedule.sigmas[step + 1]
            val scaled = scheduler.scaleModelInput(latents, sigma)
            // Diffusers' linspace timesteps are fractional; keep the float for
            // exports that take a float timestep and round only for int64 ones.
            val timestep = schedule.timesteps[step]

            val condEps = runUnet(environment, unetSession, scaled, timestep, cond, latentHeight, latentWidth)
            val eps = if (request.guidance > 1.01f) {
                val uncondEps = runUnet(environment, unetSession, scaled, timestep, uncond, latentHeight, latentWidth)
                FloatArray(count) {
                    uncondEps[it] + request.guidance * (condEps[it] - uncondEps[it])
                }
            } else {
                condEps
            }

            latents = scheduler.step(eps, latents, sigma, sigmaNext, rng)
            onProgress(
                StepProgress(
                    step = step - startStep + 1,
                    total = totalSteps,
                    elapsedMs = System.currentTimeMillis() - started,
                ),
            )
        }

        decode(environment, decoderSession, latents, request.width, request.height)
    }

    private companion object {
        /**
         * Exporters name the graph differently: Optimum writes model.onnx, some
         * quantisers write model_fp16.onnx or model_int8.onnx. Accept the common
         * spellings instead of failing with a bare "file not found".
         */
        val GRAPH_NAMES = listOf(
            "model.onnx",
            "model_fp16.onnx",
            "model_int8.onnx",
            "model_fp32.onnx",
        )

        fun findOnnx(modelDir: File, component: String): File? {
            val dir = File(modelDir, component)
            if (!dir.isDirectory) return null
            return GRAPH_NAMES.map { File(dir, it) }.firstOrNull { it.isFile }
                ?: dir.listFiles()?.firstOrNull { it.isFile && it.extension == "onnx" }
        }

        fun requireOnnx(modelDir: File, component: String): File =
            findOnnx(modelDir, component)
                ?: error(
                    "Missing $component/model.onnx in ${modelDir.name}. " +
                        "An ONNX bundle needs text_encoder/, unet/ and vae_decoder/.",
                )
    }

    override fun close() {
        textEncoder?.close()
        unet?.close()
        vaeDecoder?.close()
        vaeEncoder?.close()
        textEncoder = null
        unet = null
        vaeDecoder = null
        vaeEncoder = null
        tokenizer = null
        timestepIsFloat = false
        env = null
        isReady = false
        // Close after the sessions, per the ORT lifetime rules.
        sessionOptions?.close()
        sessionOptions = null
        // OrtEnvironment is a process-wide singleton; never close it here.
    }

    private fun runTextEncoder(
        environment: OrtEnvironment,
        session: OrtSession,
        ids: LongArray,
    ): FloatArray {
        val shape = longArrayOf(1, ids.size.toLong())
        val tensor = OnnxTensor.createTensor(environment, LongBuffer.wrap(ids), shape)
        // Some exports want an attention mask alongside input_ids. Supplying it
        // when the graph declares it avoids a confusing "missing input" error.
        val extras = mutableListOf<OnnxTensor>()
        try {
            val inputs = mutableMapOf<String, OnnxTensor>()
            inputs[inputName(session, "input_ids", "input_ids_int64", "tokens")] = tensor
            if ("attention_mask" in session.inputNames) {
                val mask = LongArray(ids.size) { 1L }
                val maskTensor = OnnxTensor.createTensor(
                    environment,
                    LongBuffer.wrap(mask),
                    shape,
                )
                extras += maskTensor
                inputs["attention_mask"] = maskTensor
            }
            val result = session.run(inputs)
            try {
                return readFloats(firstTensor(result))
            } finally {
                result.close()
            }
        } finally {
            extras.forEach { it.close() }
            tensor.close()
        }
    }

    private fun runUnet(
        environment: OrtEnvironment,
        session: OrtSession,
        sample: FloatArray,
        timestep: Float,
        textEmbedding: FloatArray,
        latentHeight: Int,
        latentWidth: Int,
    ): FloatArray {
        val sampleTensor = OnnxTensor.createTensor(
            environment,
            FloatBuffer.wrap(sample),
            longArrayOf(1, 4, latentHeight.toLong(), latentWidth.toLong()),
        )
        val timestepTensor = if (timestepIsFloat) {
            OnnxTensor.createTensor(
                environment,
                FloatBuffer.wrap(floatArrayOf(timestep)),
                longArrayOf(1),
            )
        } else {
            OnnxTensor.createTensor(
                environment,
                LongBuffer.wrap(longArrayOf(timestep.roundToLong())),
                longArrayOf(1),
            )
        }
        val embeddingTensor = OnnxTensor.createTensor(
            environment,
            FloatBuffer.wrap(textEmbedding),
            longArrayOf(1, 77, 768),
        )
        try {
            val inputs = mapOf(
                inputName(session, "sample", "latent_model_input", "latents") to sampleTensor,
                inputName(session, "timestep", "timesteps", "t") to timestepTensor,
                inputName(
                    session,
                    "encoder_hidden_states",
                    "text_embeddings",
                    "encoder_hidden_states.1",
                ) to embeddingTensor,
            )
            val result = session.run(inputs)
            try {
                return readFloats(firstTensor(result))
            } finally {
                result.close()
            }
        } finally {
            sampleTensor.close()
            timestepTensor.close()
            embeddingTensor.close()
        }
    }

    /** Center-crops to the target aspect ratio instead of stretching faces. */
    private fun centerCrop(source: Bitmap, width: Int, height: Int): Bitmap {
        if (source.width == width && source.height == height) return source
        val targetRatio = width.toFloat() / height.toFloat()
        val sourceRatio = source.width.toFloat() / source.height.toFloat()
        val cropWidth = (if (sourceRatio > targetRatio) {
            (source.height * targetRatio).toInt().coerceAtMost(source.width)
        } else {
            source.width
        }).coerceAtLeast(1)
        val cropHeight = (if (sourceRatio > targetRatio) {
            source.height
        } else {
            (source.width / targetRatio).toInt().coerceAtMost(source.height)
        }).coerceAtLeast(1)
        val x = ((source.width - cropWidth) / 2).coerceAtLeast(0)
        val y = ((source.height - cropHeight) / 2).coerceAtLeast(0)
        val cropped = Bitmap.createBitmap(source, x, y, cropWidth, cropHeight)
        return Bitmap.createScaledBitmap(cropped, width, height, true)
    }

    private fun runVaeEncode(
        environment: OrtEnvironment,
        session: OrtSession,
        bitmap: Bitmap,
        width: Int,
        height: Int,
    ): FloatArray {
        val scaledBitmap = centerCrop(bitmap, width, height)
        val plane = width * height
        val pixels = IntArray(plane)
        scaledBitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val data = FloatArray(3 * plane)
        for (i in 0 until plane) {
            val pixel = pixels[i]
            data[i] = (((pixel shr 16) and 0xFF) / 127.5f) - 1f
            data[plane + i] = (((pixel shr 8) and 0xFF) / 127.5f) - 1f
            data[2 * plane + i] = ((pixel and 0xFF) / 127.5f) - 1f
        }

        val tensor = OnnxTensor.createTensor(
            environment,
            FloatBuffer.wrap(data),
            longArrayOf(1, 3, height.toLong(), width.toLong()),
        )
        try {
            val result = session.run(mapOf(inputName(session, "sample", "pixel_values", "input") to tensor))
            try {
                val raw = readFloats(firstTensor(result))
                val expected4 = 4 * (width / 8) * (height / 8)
                // Optimum exports either the mean latent [1,4,h,w] or the
                // concatenated distribution parameters [1,8,h,w]. For the latter
                // the first four channels are the mean, which is deterministic
                // and exactly what img2img wants.
                if (raw.size != expected4 && raw.size != expected4 * 2) {
                    error(
                        "VAE encoder returned ${raw.size} values; expected " +
                            "$expected4 (or ${expected4 * 2} for mean+logvar).",
                    )
                }
                // For mean+logvar exports the first four channels are the
                // deterministic mean latent; the logvar channels are dropped.
                return FloatArray(expected4) { raw[it] * EngineDefaults.VAE_SCALE }
            } finally {
                result.close()
            }
        } finally {
            tensor.close()
        }
    }

    private fun decode(
        environment: OrtEnvironment,
        session: OrtSession,
        latents: FloatArray,
        width: Int,
        height: Int,
    ): Bitmap {
        val scaled = FloatArray(latents.size) { latents[it] / EngineDefaults.VAE_SCALE }
        val tensor = OnnxTensor.createTensor(
            environment,
            FloatBuffer.wrap(scaled),
            longArrayOf(1, 4, (height / 8).toLong(), (width / 8).toLong()),
        )
        try {
            val result = session.run(
                mapOf(inputName(session, "latent_sample", "latents", "sample") to tensor),
            )
            try {
                val raw = readFloats(firstTensor(result))
                val expected = 3 * width * height
                if (raw.size != expected) {
                    error("VAE decoder returned ${raw.size} values; expected $expected (3×${width}×${height}).")
                }
                return toBitmap(raw, width, height)
            } finally {
                result.close()
            }
        } finally {
            tensor.close()
        }
    }

    private fun inputName(session: OrtSession, vararg preferred: String): String {
        val names = session.inputNames
        preferred.firstOrNull { it in names }?.let { return it }
        if (names.size == 1) return names.first()
        error(
            "Cannot map ${preferred.joinToString("/")} to inputs " +
                names.joinToString(prefix = "[", postfix = "]"),
        )
    }

    /** These exports each have a single output; iteration avoids Optional/get ambiguities. */
    private fun firstTensor(result: OrtSession.Result): OnnxTensor =
        result.iterator().next().value as OnnxTensor

    private fun readFloats(tensor: OnnxTensor): FloatArray {
        val buffer = tensor.floatBuffer
        buffer.rewind()
        val out = FloatArray(buffer.remaining())
        buffer.get(out)
        return out
    }

    private fun toBitmap(data: FloatArray, width: Int, height: Int): Bitmap {
        val plane = width * height
        val pixels = IntArray(plane)
        for (i in 0 until plane) {
            val r = toByte(data[i])
            val g = toByte(data[plane + i])
            val b = toByte(data[2 * plane + i])
            pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun toByte(value: Float): Int {
        val normalized = (value * 0.5f + 0.5f).coerceIn(0f, 1f)
        return (normalized * 255f + 0.5f).toInt()
    }
}
