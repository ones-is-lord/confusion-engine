package dev.confusionengine.app.prompt

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Optional BYOK LLM pass that compresses the three prompt tiers into one tight
 * diffusion prompt. Falls back to literal composition on any failure, so the
 * app never depends on it.
 */
class LlmPromptCompiler(
    baseUrl: String,
    private val apiKey: String,
    private val model: String,
) {

    private val baseUrl: String = baseUrl.trimEnd('/')

    suspend fun compile(stack: PromptStack, styleAnchor: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(baseUrl.isNotBlank()) { "LLM base URL is empty" }
                require(model.isNotBlank()) { "LLM model is empty" }

                val instructions = """
                    You compress story notes into ONE positive prompt for Stable Diffusion 1.5.
                    Output only comma-separated descriptive phrases, at most 55 words.
                    Keep the subject, action, setting, and art style. No quotes, no markdown,
                    no explanations, no negative prompt.
                """.trimIndent()

                val notes = buildString {
                    if (stack.system.isNotBlank()) appendLine("Artist / style: ${stack.system}")
                    if (stack.session.isNotBlank()) appendLine("Session / story: ${stack.session}")
                    if (stack.primary.isNotBlank()) appendLine("This image: ${stack.primary}")
                    appendLine("Art style anchor: $styleAnchor")
                }

                val payload = JSONObject().apply {
                    put("model", model)
                    put("temperature", 0.3)
                    put(
                        "messages",
                        JSONArray().apply {
                            put(JSONObject().put("role", "system").put("content", instructions))
                            put(JSONObject().put("role", "user").put("content", notes))
                        },
                    )
                }

                val body = post("$baseUrl/chat/completions", payload)
                val content = JSONObject(body)
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")

                content.trim()
                    .removeSurrounding("\"")
                    .replace(Regex("\\s+"), " ")
                    .let { if (it.length > 420) it.take(420).substringBeforeLast(' ') else it }
            }
        }

    private fun post(url: String, payload: JSONObject): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            if (apiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer $apiKey")
        }
        try {
            connection.outputStream.use { it.write(payload.toString().toByteArray()) }
            val code = connection.responseCode
            val text = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("LLM HTTP $code: ${text.take(200)}")
            return text
        } finally {
            connection.disconnect()
        }
    }
}
