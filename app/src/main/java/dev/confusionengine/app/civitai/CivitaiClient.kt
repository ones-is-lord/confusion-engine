package dev.confusionengine.app.civitai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class CivitaiHit(
    val modelId: Int,
    val versionId: Int,
    val name: String,
    val type: String,
    val nsfw: Boolean,
    val author: String,
    val baseModel: String,
    val downloadUrl: String,
    val fileName: String,
    val sizeMb: Long,
    val sha256: String,
) {
    val runnableLocally: Boolean get() = fileName.endsWith(".onnx", ignoreCase = true)

    val compatibility: String
        get() = if (runnableLocally) {
            "ONNX · runs on this device"
        } else {
            "${fileName.substringAfterLast('.', "file").uppercase()} · convert to ONNX on a desktop first"
        }
}

/**
 * Thin Civitai API client. The user supplies their own API key (BYOK); we never
 * bundle one. Civitai's catalogue is mostly .safetensors, which the on-device
 * ONNX engine cannot load directly — [compatibility] says so up front instead of
 * letting a 6 GB download fail silently.
 */
class CivitaiClient(private val token: String) {

    suspend fun search(
        query: String,
        type: String? = null,
        allowNsfw: Boolean = false,
        limit: Int = 20,
    ): Result<List<CivitaiHit>> = withContext(Dispatchers.IO) {
        runCatching {
            val params = buildList {
                add("limit=$limit")
                if (query.isNotBlank()) add("query=${URLEncoder.encode(query, "UTF-8")}")
                if (!type.isNullOrBlank()) add("types=${URLEncoder.encode(type, "UTF-8")}")
                add("nsfw=${if (allowNsfw) "true" else "false"}")
            }
            val body = get("https://civitai.com/api/v1/models?" + params.joinToString("&"))
            parseModels(body)
        }
    }

    suspend fun download(
        hit: CivitaiHit,
        targetDir: File,
        onProgress: (copied: Long, total: Long) -> Unit = { _, _ -> },
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (hit.downloadUrl.isBlank()) error("This model has no downloadable file")
            targetDir.mkdirs()
            val output = File(targetDir, hit.fileName)
            val temp = File(targetDir, hit.fileName + ".part")

            val connection = URL(withToken(hit.downloadUrl)).openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = true
            connection.connectTimeout = 15_000
            connection.readTimeout = 60_000
            connection.setRequestProperty("User-Agent", "ConfusionEngine/0.1 (Android)")
            if (token.isNotBlank()) {
                connection.setRequestProperty("Authorization", "Bearer $token")
            }

            try {
                val code = connection.responseCode
                if (code !in 200..299) {
                    val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }?.take(200).orEmpty()
                    val hint = if (code == 401 || code == 403) {
                        " Add your Civitai API key in Settings."
                    } else {
                        ""
                    }
                    error("Civitai HTTP $code.$hint $detail")
                }

                val total = connection.contentLengthLong
                connection.inputStream.use { input ->
                    temp.outputStream().use { outputStream ->
                        val buffer = ByteArray(1 shl 16)
                        var copied = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            outputStream.write(buffer, 0, read)
                            copied += read
                            onProgress(copied, total)
                        }
                    }
                }

                if (!temp.renameTo(output)) {
                    temp.copyTo(output, overwrite = true)
                    temp.delete()
                }
                output
            } finally {
                connection.disconnect()
                temp.delete()
            }
        }
    }

    private fun get(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", "ConfusionEngine/0.1 (Android)")
        if (token.isNotBlank()) {
            connection.setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("Civitai HTTP $code: ${text.take(200)}")
            return text
        } finally {
            connection.disconnect()
        }
    }

    private fun parseModels(text: String): List<CivitaiHit> {
        val items = JSONObject(text).optJSONArray("items") ?: return emptyList()
        val hits = mutableListOf<CivitaiHit>()

        for (i in 0 until items.length()) {
            val item = items.getJSONObject(i)
            val versions = item.optJSONArray("modelVersions") ?: continue
            if (versions.length() == 0) continue
            val version = versions.getJSONObject(0)
            val files = version.optJSONArray("files") ?: continue
            if (files.length() == 0) continue

            var primary: JSONObject? = null
            var fallback: JSONObject? = null
            for (j in 0 until files.length()) {
                val file = files.getJSONObject(j)
                if (fallback == null) fallback = file
                if (file.optString("type") == "Model") {
                    primary = file
                    break
                }
            }
            val file = primary ?: fallback ?: continue
            val downloadUrl = file.optString("downloadUrl")
            if (downloadUrl.isBlank()) continue

            hits.add(
                CivitaiHit(
                    modelId = item.optInt("id"),
                    versionId = version.optInt("id"),
                    name = item.optString("name", "Untitled"),
                    type = item.optString("type", "Unknown"),
                    nsfw = item.optBoolean("nsfw", false),
                    author = item.optJSONObject("creator")?.optString("username") ?: "unknown",
                    baseModel = version.optString("baseModel", "Unknown"),
                    downloadUrl = downloadUrl,
                    fileName = file.optString("name", "model.bin"),
                    sizeMb = (file.optDouble("sizeKB", 0.0) / 1024).toLong(),
                    sha256 = file.optJSONObject("hashes")?.optString("SHA256").orEmpty(),
                )
            )
        }
        return hits
    }

    private fun withToken(url: String): String {
        if (token.isBlank() || url.contains("token=")) return url
        val separator = if (url.contains('?')) '&' else '?'
        return "$url${separator}token=$token"
    }
}
