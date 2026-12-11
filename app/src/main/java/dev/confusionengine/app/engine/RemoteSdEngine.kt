package dev.confusionengine.app.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * BYOK engine: talks to a user-run Automatic1111 / Forge / SD.Next web API on
 * the LAN or internet. This is the escape hatch for weak phones and the clean
 * way to use Civitai checkpoints and LoRAs — they stay on the machine that can
 * actually run them.
 */
class RemoteSdEngine(
    baseUrl: String,
    private val auth: String,
) : DiffusionEngine {

    // Users paste URLs with or without a trailing slash; keep the joins clean.
    private val baseUrl: String = baseUrl.trimEnd('/')

    override val capabilities = EngineCapabilities(
        label = "Remote · BYOK",
        onDevice = false,
        img2img = true,
        lora = true,
        maxBatch = 4,
    )

    @Volatile
    override var isReady: Boolean = false
        private set

    override suspend fun load(modelDir: File): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val connection = open("$baseUrl/sdapi/v1/options", "GET")
            try {
                if (connection.responseCode !in 200..299) {
                    error("Server responded ${connection.responseCode}")
                }
                connection.inputStream.use { it.readBytes() }
            } finally {
                connection.disconnect()
            }
            isReady = true
        }
    }

    override suspend fun generate(
        request: GenerationRequest,
        onProgress: (StepProgress) -> Unit,
    ): Bitmap = withContext(Dispatchers.IO) {
        val isImg2Img = request.initImage != null
        val endpoint = "$baseUrl/sdapi/v1/" + (if (isImg2Img) "img2img" else "txt2img")

        val payload = JSONObject().apply {
            put("prompt", buildPrompt(request))
            put("negative_prompt", request.negativePrompt)
            put("width", request.width)
            put("height", request.height)
            put("steps", request.steps)
            put("cfg_scale", request.guidance.toDouble())
            put("seed", request.seed)
            put("batch_size", 1)
            put("n_iter", 1)
            put("sampler_name", "DPM++ 2M Karras")
            if (isImg2Img) {
                put("init_images", JSONArray().put(toBase64(request.initImage!!)))
                put("denoising_strength", request.strength.toDouble())
            }
        }

        onProgress(StepProgress(0, request.steps, 0))

        val connection = open(endpoint, "POST")
        val bitmap = try {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(payload.toString().toByteArray()) }

            val code = connection.responseCode
            val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("Remote HTTP $code: ${body.take(200)}")

            // Some servers return HTTP 200 with an {"error": ...} body when
            // the model cannot accept the request (e.g. img2img on a
            // txt2img-only model). Surface that message to the user.
            val json = runCatching { JSONObject(body) }.getOrNull()
            if (json != null) {
                val error = json.optJSONObject("error")
                if (error != null) {
                    throw IllegalStateException(
                        error.optString("message", "Remote error"),
                    )
                }
            }

            val images = JSONObject(body).optJSONArray("images")
                ?: error("Remote response had no images array")
            if (images.length() == 0) error("Remote returned no images")
            val raw = images.getString(0).substringAfter("base64,")
            val bytes = Base64.decode(raw, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: error("Could not decode the remote image")
        } finally {
            connection.disconnect()
        }

        onProgress(StepProgress(request.steps, request.steps, 0))
        bitmap
    }

    override fun close() {
        isReady = false
    }

    private fun buildPrompt(request: GenerationRequest): String = buildString {
        append(request.prompt)
        for (lora in request.loras) {
            append(" <lora:").append(lora.name).append(':').append(lora.weight).append('>')
        }
    }

    private fun toBase64(bitmap: Bitmap): String {
        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        return Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
    }

    private fun open(url: String, method: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            // Remote SD servers can take minutes on a cold model load.
            readTimeout = 600_000
            if (auth.isNotBlank()) {
                val header = if (auth.contains(':')) {
                    val encoded = Base64.encodeToString(auth.toByteArray(), Base64.NO_WRAP)
                    "Basic $encoded"
                } else {
                    "Bearer $auth"
                }
                setRequestProperty("Authorization", header)
            }
        }
}
