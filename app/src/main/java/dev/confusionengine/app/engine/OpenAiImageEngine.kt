package dev.confusionengine.app.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * BYOK cloud engine for OpenAI-compatible `/images/generations` APIs.
 * Text-to-image only; most hosted providers do not accept a reference image or
 * LoRA tags. [baseUrl] should include the version segment, e.g.
 * https://api.openai.com/v1
 */
class OpenAiImageEngine(
    baseUrl: String,
    private val apiKey: String,
    private val model: String,
) : DiffusionEngine {

    // Users paste URLs with or without a trailing slash; keep the joins clean.
    private val baseUrl: String = baseUrl.trimEnd('/')

    override val capabilities = EngineCapabilities(
        label = "Cloud · BYOK",
        onDevice = false,
        img2img = false,
        lora = false,
        maxBatch = 1,
    )

    @Volatile
    override var isReady: Boolean = false
        private set

    override suspend fun load(modelDir: File): Result<Unit> = runCatching {
        require(baseUrl.isNotBlank()) { "Cloud base URL is empty" }
        require(apiKey.isNotBlank()) { "Cloud API key is empty" }
        require(model.isNotBlank()) { "Cloud model name is empty" }
        isReady = true
    }

    override suspend fun generate(
        request: GenerationRequest,
        onProgress: (StepProgress) -> Unit,
    ): Bitmap = withContext(Dispatchers.IO) {
        onProgress(StepProgress(0, request.steps, 0))

        val payload = JSONObject().apply {
            put("model", model)
            put("prompt", request.prompt)
            put("n", 1)
            put("size", "${request.width}x${request.height}")
        }

        val connection = (URL("$baseUrl/images/generations").openConnection() as HttpURLConnection)
            .apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 300_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $apiKey")
            }

        val bitmap = try {
            connection.outputStream.use { it.write(payload.toString().toByteArray()) }
            val code = connection.responseCode
            val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("Cloud HTTP $code: ${body.take(240)}")

            val data = JSONObject(body).getJSONArray("data")
            if (data.length() == 0) error("Cloud returned no images")
            val item = data.getJSONObject(0)
            val raw = item.optString("b64_json")
            val bytes = if (raw.isNotBlank()) {
                android.util.Base64.decode(raw, android.util.Base64.DEFAULT)
            } else {
                val url = item.optString("url")
                if (url.isBlank()) error("Cloud response had neither b64_json nor url")
                downloadBytes(url)
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: error("Could not decode the cloud image")
        } finally {
            connection.disconnect()
        }

        onProgress(StepProgress(request.steps, request.steps, 0))
        bitmap
    }

    override fun close() {
        isReady = false
    }

    private fun downloadBytes(url: String): ByteArray {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 120_000
            setRequestProperty("User-Agent", "ConfusionEngine/0.1 (Android)")
        }
        try {
            if (connection.responseCode !in 200..299) {
                error("Could not fetch the generated image (HTTP ${connection.responseCode})")
            }
            return connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }
}
