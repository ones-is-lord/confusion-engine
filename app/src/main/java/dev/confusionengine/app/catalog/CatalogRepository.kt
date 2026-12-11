package dev.confusionengine.app.catalog

import android.content.Context
import dev.confusionengine.app.model.ModelStore
import dev.confusionengine.app.model.StoredModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** One file of a multi-file bundle, e.g. unet/model.onnx from a Hugging Face repo. */
data class CatalogFile(
    val url: String,
    val path: String,
    val sizeMb: Int = 0,
    val sha256: String = "",
)

data class CatalogEntry(
    val id: String,
    val name: String,
    val baseModel: String,
    val sizeMb: Int,
    val minRamMb: Int,
    val nsfw: Boolean,
    val description: String,
    val license: String = "Model-specific — check the source",
    val triggerWords: List<String> = emptyList(),
    val zipUrl: String = "",
    val zipSha256: String = "",
    val files: List<CatalogFile> = emptyList(),
    val recommendedSteps: Int = 0,
    val recommendedGuidance: Float = 0f,
) {
    val configured: Boolean get() = zipUrl.isNotBlank() || files.isNotEmpty()

    /** Total download size, from the per-file sizes when the bundle is multi-file. */
    val totalMb: Int get() = if (files.isNotEmpty()) files.sumOf { it.sizeMb } else sizeMb

    fun fits(totalRamMb: Int): Boolean = totalRamMb >= minRamMb
}

/**
 * ONNX-only curated catalogue. The bundled JSON is a template: point
 * Settings → Catalog URL at a JSON file you host, or edit
 * assets/catalog/models.json. Entries without a zip URL are shown as
 * "source not configured" rather than failing at download time.
 */
class CatalogRepository(private val context: Context) {

    suspend fun load(remoteUrl: String): Result<List<CatalogEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val text = if (remoteUrl.isBlank()) {
                context.assets.open("catalog/models.json").bufferedReader().use { it.readText() }
            } else {
                val connection = (URL(remoteUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    setRequestProperty("User-Agent", "ConfusionEngine/0.1 (Android)")
                }
                try {
                    val code = connection.responseCode
                    val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                        ?.bufferedReader()?.use { it.readText() }.orEmpty()
                    if (code !in 200..299) error("Catalog HTTP $code")
                    body
                } finally {
                    connection.disconnect()
                }
            }
            parse(text)
        }
    }

    suspend fun install(
        entry: CatalogEntry,
        store: ModelStore,
        onProgress: (Long, Long) -> Unit = { _, _ -> },
    ): Result<StoredModel> = withContext(Dispatchers.IO) {
        runCatching {
            if (!entry.configured) {
                error("No download URL for this catalogue entry yet. Add one or import an ONNX bundle manually.")
            }
            // IDs come from a user-supplied catalog; keep paths inside our own dirs.
            val safeId = entry.id
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                .take(48)
                .ifBlank { "catalog-model" }

            if (entry.files.isNotEmpty()) {
                return@runCatching installFiles(entry, store, safeId, onProgress)
            }

            val cacheDir = File(context.cacheDir, "catalog").apply { mkdirs() }
            val zip = File(cacheDir, "$safeId.zip")
            try {
                download(entry.zipUrl, zip, onProgress)

                if (entry.zipSha256.isNotBlank()) {
                    val actual = sha256(zip)
                    if (!actual.equals(entry.zipSha256, ignoreCase = true)) {
                        error("Checksum mismatch for ${entry.name}")
                    }
                }

                store.installZip(
                    zipFile = zip,
                    id = entry.id,
                    name = entry.name,
                    baseModel = entry.baseModel,
                    source = "catalog",
                    nsfw = entry.nsfw,
                    triggerWords = entry.triggerWords,
                    recommendedSteps = entry.recommendedSteps,
                    recommendedGuidance = entry.recommendedGuidance,
                ).getOrThrow()
            } finally {
                zip.delete()
            }
        }
    }

    /**
     * Pulls a bundle file by file. Staging lives next to the models directory so
     * the final move is a rename rather than a second gigabyte of copying, and
     * outside it so a half-finished download never shows up as a model.
     */
    private suspend fun installFiles(
        entry: CatalogEntry,
        store: ModelStore,
        safeId: String,
        onProgress: (Long, Long) -> Unit,
    ): StoredModel {
        val staging = File(store.root.parentFile ?: context.cacheDir, ".staging-$safeId")
        staging.deleteRecursively()
        staging.mkdirs()
        try {
            val expected = entry.files.sumOf { it.sizeMb.toLong() * 1024 * 1024 }
            var done = 0L
            entry.files.forEach { file ->
                val target = File(staging, file.path)
                val root = staging.canonicalFile
                if (!target.canonicalFile.toPath().startsWith(root.toPath())) {
                    error("Refusing a catalog path that escapes the bundle: ${file.path}")
                }
                target.parentFile?.mkdirs()
                val declared = file.sizeMb.toLong() * 1024 * 1024
                download(file.url, target) { copied, total ->
                    val size = if (total > 0) total else declared
                    onProgress(done + copied.coerceAtMost(size), expected)
                }
                if (file.sha256.isNotBlank() && !sha256(target).equals(file.sha256, true)) {
                    error("Checksum mismatch for ${file.path}")
                }
                done += if (declared > 0) declared else target.length()
            }
            return store.installDirectory(
                sourceDir = staging,
                id = entry.id,
                name = entry.name,
                baseModel = entry.baseModel,
                source = "catalog",
                nsfw = entry.nsfw,
                triggerWords = entry.triggerWords,
                recommendedSteps = entry.recommendedSteps,
                recommendedGuidance = entry.recommendedGuidance,
            ).getOrThrow()
        } finally {
            staging.deleteRecursively()
        }
    }

    private fun download(url: String, target: File, onProgress: (Long, Long) -> Unit) {
        val temp = File(target.parentFile, target.name + ".part")
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 60_000
            setRequestProperty("User-Agent", "ConfusionEngine/0.1 (Android)")
        }
        try {
            if (connection.responseCode !in 200..299) {
                error("Download HTTP ${connection.responseCode}")
            }
            val total = connection.contentLengthLong
            connection.inputStream.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(1 shl 16)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        onProgress(copied, total)
                    }
                }
            }
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
        } finally {
            connection.disconnect()
            temp.delete()
        }
    }

    private fun parse(text: String): List<CatalogEntry> {
        val array = JSONArray(text)
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val triggers = item.optJSONArray("triggerWords")?.let { list ->
                (0 until list.length()).map { list.getString(it) }
            } ?: emptyList()

            CatalogEntry(
                id = item.optString("id"),
                name = item.optString("name", "Unnamed model"),
                baseModel = item.optString("baseModel", "SD 1.5"),
                sizeMb = item.optInt("sizeMb", 0),
                minRamMb = item.optInt("minRamMb", 4000),
                nsfw = item.optBoolean("nsfw", false),
                description = item.optString("description", ""),
                license = item.optString("license", "Model-specific — check the source"),
                triggerWords = triggers,
                zipUrl = item.optString("zipUrl", ""),
                zipSha256 = item.optString("zipSha256", ""),
                files = item.optJSONArray("files")?.let { array ->
                    (0 until array.length()).mapNotNull { index ->
                        val file = array.optJSONObject(index) ?: return@mapNotNull null
                        val url = file.optString("url")
                        val path = file.optString("path")
                        if (url.isBlank() || path.isBlank()) {
                            null
                        } else {
                            CatalogFile(
                                url = url,
                                path = path,
                                sizeMb = file.optInt("sizeMb", 0),
                                sha256 = file.optString("sha256", ""),
                            )
                        }
                    }
                } ?: emptyList(),
                recommendedSteps = item.optInt("recommendedSteps", 0),
                recommendedGuidance = item.optDouble("recommendedGuidance", 0.0).toFloat(),
            )
        }
    }

    private fun sha256(file: File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { stream ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val read = stream.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
