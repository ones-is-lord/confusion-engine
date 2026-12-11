package dev.confusionengine.app.model

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import dev.confusionengine.app.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class ModelKind { CHECKPOINT, LORA, UNKNOWN }

enum class ModelFormat {
    /** A folder with unet/model.onnx etc. — runnable on-device. */
    ONNX_BUNDLE,
    /** Civitai / PyTorch weights. Must be converted to ONNX on a desktop first. */
    SAFETENSORS,
    OTHER,
}

data class StoredModel(
    val id: String,
    val name: String,
    val kind: ModelKind,
    val format: ModelFormat,
    val baseModel: String,
    val sizeMb: Long,
    val dir: File,
    val source: String,
    val nsfw: Boolean,
    val triggerWords: List<String>,
    val hasVaeEncoder: Boolean = false,
    val recommendedSteps: Int = 0,
    val recommendedGuidance: Float = 0f,
) {
    val runnableLocally: Boolean get() = format == ModelFormat.ONNX_BUNDLE
    val note: String
        get() = when (format) {
            ModelFormat.ONNX_BUNDLE ->
                if (hasVaeEncoder) {
                    "Runs on this device · reference images supported"
                } else {
                    "Runs on this device · no vae_encoder graph, so no reference images"
                }
            ModelFormat.SAFETENSORS -> "Needs desktop conversion to ONNX before it can run here"
            ModelFormat.OTHER -> "Needs a full ONNX bundle (text_encoder/, unet/, vae_decoder/) to run here"
        }
}

/**
 * Models live in the app's external files dir (importable from anywhere via the
 * system file picker). Output images live in the public Pictures folder.
 */
class ModelStore(private val context: Context) {

    private val settings = AppSettings(context)

    val root: File
        get() = File(context.getExternalFilesDir(null) ?: context.filesDir, "models")

    fun list(): List<StoredModel> {
        val dirs = root.listFiles()
            ?.filter { it.isDirectory && !it.name.endsWith(".staging") }
            ?: emptyList()
        return dirs.mapNotNull { read(it) }
            .sortedWith(compareByDescending<StoredModel> { it.runnableLocally }.thenBy { it.name.lowercase() })
    }

    fun active(): StoredModel? {
        val id = settings.activeModelId
        return list().firstOrNull { it.id == id } ?: list().firstOrNull { it.runnableLocally }
    }

    fun loras(): List<StoredModel> = list().filter { it.kind == ModelKind.LORA }

    /** Imports a single file (safetensors, onnx, lora). */
    suspend fun importFile(uri: Uri, kind: ModelKind): Result<StoredModel> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = (queryDisplayName(uri) ?: "imported_${System.currentTimeMillis()}")
                .replace('/', '_')
                .replace("..", "_")
            val id = uniqueId(displayName.substringBeforeLast('.'))
            val dir = File(root, id).apply { mkdirs() }
            var installed = false
            try {
                val target = File(dir, displayName)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                } ?: error("Cannot read the selected file")

                writeMeta(
                    dir = dir,
                    name = displayName.substringBeforeLast('.'),
                    kind = kind,
                    baseModel = "Unknown",
                    source = "import",
                    nsfw = false,
                    triggerWords = emptyList(),
                )
                val model = read(dir) ?: error("Import failed")
                installed = true
                model
            } finally {
                if (!installed) dir.deleteRecursively()
            }
        }
    }

    /** Imports a folder tree (an ONNX bundle exported on a desktop). */
    suspend fun importTree(uri: Uri, displayName: String? = null): Result<StoredModel> = withContext(Dispatchers.IO) {
        runCatching {
            val document = DocumentFile.fromTreeUri(context, uri)
                ?: error("Cannot open the selected folder")
            val name = displayName ?: document.name ?: "imported_folder"
            val id = uniqueId(name)
            val dir = File(root, id).apply { mkdirs() }
            var installed = false
            try {
                copyDocument(document, dir)
                val bundle = findBundleRoot(dir)
                if (bundle != dir) {
                    bundle.listFiles()?.forEach { moveInto(it, dir) }
                    bundle.deleteRecursively()
                }

                writeMeta(
                    dir = dir,
                    name = name,
                    kind = ModelKind.CHECKPOINT,
                    baseModel = "SD 1.5",
                    source = "import",
                    nsfw = false,
                    triggerWords = emptyList(),
                )
                val model = read(dir) ?: error("Import failed")
                installed = true
                model
            } finally {
                if (!installed) dir.deleteRecursively()
            }
        }
    }

    /** Registers a file already downloaded to [temp] (e.g. from Civitai). */
    suspend fun installDownloaded(
        temp: File,
        name: String,
        kind: ModelKind,
        baseModel: String,
        source: String,
        nsfw: Boolean,
        triggerWords: List<String> = emptyList(),
    ): Result<StoredModel> = withContext(Dispatchers.IO) {
        runCatching {
            val id = uniqueId(name)
            val dir = File(root, id).apply { mkdirs() }
            var installed = false
            try {
                val target = File(dir, temp.name)
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                    temp.delete()
                }
                writeMeta(dir, name, kind, baseModel, source, nsfw, triggerWords)
                val model = read(dir) ?: error("Registration failed")
                installed = true
                model
            } finally {
                if (!installed) dir.deleteRecursively()
            }
        }
    }

    /** Installs a zipped ONNX bundle (catalog download). */
    suspend fun installZip(
        zipFile: File,
        id: String,
        name: String,
        baseModel: String,
        source: String,
        nsfw: Boolean,
        triggerWords: List<String> = emptyList(),
        recommendedSteps: Int = 0,
        recommendedGuidance: Float = 0f,
    ): Result<StoredModel> = withContext(Dispatchers.IO) {
        runCatching {
            val staging = File(root, "unzip.staging")
            staging.deleteRecursively()
            staging.mkdirs()
            try {
                unzip(zipFile, staging)
                finalize(
                    source = findBundleRoot(staging),
                    id = id,
                    name = name,
                    baseModel = baseModel,
                    origin = source,
                    nsfw = nsfw,
                    triggerWords = triggerWords,
                    recommendedSteps = recommendedSteps,
                    recommendedGuidance = recommendedGuidance,
                )
            } finally {
                staging.deleteRecursively()
            }
        }
    }

    /**
     * Installs a bundle that has already been unpacked on disk, one file at a
     * time. Used by the catalog's multi-file download, where a single zip never
     * exists.
     */
    suspend fun installDirectory(
        sourceDir: File,
        id: String,
        name: String,
        baseModel: String,
        source: String,
        nsfw: Boolean,
        triggerWords: List<String> = emptyList(),
        recommendedSteps: Int = 0,
        recommendedGuidance: Float = 0f,
    ): Result<StoredModel> = withContext(Dispatchers.IO) {
        runCatching {
            finalize(
                source = findBundleRoot(sourceDir),
                id = id,
                name = name,
                baseModel = baseModel,
                origin = source,
                nsfw = nsfw,
                triggerWords = triggerWords,
                recommendedSteps = recommendedSteps,
                recommendedGuidance = recommendedGuidance,
            )
        }
    }

    private fun finalize(
        source: File,
        id: String,
        name: String,
        baseModel: String,
        origin: String,
        nsfw: Boolean,
        triggerWords: List<String>,
        recommendedSteps: Int,
        recommendedGuidance: Float,
    ): StoredModel {
        val dir = File(root, uniqueId(id))
        dir.mkdirs()
        var installed = false
        try {
            source.listFiles()?.forEach { moveInto(it, dir) }
            writeMeta(
                dir,
                name,
                ModelKind.CHECKPOINT,
                baseModel,
                origin,
                nsfw,
                triggerWords,
                recommendedSteps,
                recommendedGuidance,
            )
            val model = read(dir) ?: error("Installed bundle has no model files")
            if (!model.runnableLocally) {
                error("The bundle is missing text_encoder/, unet/ or vae_decoder/ ONNX graphs")
            }
            installed = true
            return model
        } finally {
            if (!installed) dir.deleteRecursively()
        }
    }

    /** Zips sometimes wrap the export in one top-level folder. */
    private fun findBundleRoot(dir: File): File {
        fun hasBundle(candidate: File): Boolean =
            graph(candidate, "unet") != null && graph(candidate, "text_encoder") != null

        if (hasBundle(dir)) return dir
        val children = dir.listFiles()?.filter { it.isDirectory } ?: emptyList()
        return children.firstOrNull { hasBundle(it) } ?: dir
    }

    /** Matches the engine: model.onnx, model_fp16.onnx, model_int8.onnx, … */
    private fun graph(root: File, component: String): File? {
        val dir = File(root, component)
        if (!dir.isDirectory) return null
        return dir.listFiles()
            ?.filter { it.isFile && it.extension.equals("onnx", ignoreCase = true) }
            ?.minByOrNull { file ->
                when (file.name) {
                    "model.onnx" -> 0
                    "model_fp16.onnx" -> 1
                    "model_int8.onnx" -> 2
                    else -> 3
                }
            }
    }

    private fun moveInto(source: File, targetDir: File) {
        val dest = File(targetDir, source.name)
        if (dest.exists()) dest.deleteRecursively()
        if (!source.renameTo(dest)) {
            source.copyRecursively(dest, overwrite = true)
            source.deleteRecursively()
        }
    }

    private fun unzip(zipFile: File, target: File) {
        val targetRoot = target.canonicalFile
        var totalBytes = 0L
        var entries = 0
        java.util.zip.ZipInputStream(zipFile.inputStream().buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                entries++
                if (entries > 20_000) error("Zip has too many entries")
                val outFile = File(targetRoot, entry.name)
                if (!outFile.canonicalPath.startsWith(targetRoot.canonicalPath + File.separator)) {
                    error("Unsafe path in zip: ${entry.name}")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    outFile.outputStream().use { out ->
                        totalBytes += zip.copyTo(out)
                    }
                    if (totalBytes > 6L * 1024 * 1024 * 1024) {
                        error("Zip expands to more than 6 GB")
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
    }

    fun delete(model: StoredModel): Boolean {
        val deleted = model.dir.deleteRecursively()
        if (deleted && settings.activeModelId == model.id) settings.activeModelId = ""
        return deleted
    }

    fun select(model: StoredModel) {
        settings.activeModelId = model.id
    }

    private fun read(dir: File): StoredModel? {
        val entries = dir.listFiles() ?: return null
        // Ignore empty or metadata-only leftovers from an interrupted import.
        if (entries.none { it.name != "confusionengine.json" }) return null
        val metaFile = File(dir, "confusionengine.json")
        val format = detectFormat(dir)
        val meta = runCatching { JSONObject(metaFile.readText()) }.getOrNull()

        val kind = meta?.optString("kind")?.let { runCatching { ModelKind.valueOf(it) }.getOrNull() }
            ?: if (dir.name.contains("lora", ignoreCase = true)) ModelKind.LORA else ModelKind.UNKNOWN
        val triggers = meta?.optJSONArray("triggerWords")?.let { array ->
            (0 until array.length()).map { array.getString(it) }
        } ?: emptyList()

        return StoredModel(
            id = dir.name,
            name = meta?.optString("name")?.ifBlank { null } ?: dir.name,
            kind = kind,
            format = format,
            baseModel = meta?.optString("baseModel")?.ifBlank { null } ?: "Unknown",
            sizeMb = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } / (1024 * 1024),
            dir = dir,
            source = meta?.optString("source")?.ifBlank { null } ?: "unknown",
            nsfw = meta?.optBoolean("nsfw") ?: false,
            triggerWords = triggers,
            hasVaeEncoder = graph(dir, "vae_encoder") != null,
            recommendedSteps = meta?.optInt("recommendedSteps") ?: 0,
            recommendedGuidance = (meta?.optDouble("recommendedGuidance") ?: 0.0).toFloat(),
        )
    }

    private fun writeMeta(
        dir: File,
        name: String,
        kind: ModelKind,
        baseModel: String,
        source: String,
        nsfw: Boolean,
        triggerWords: List<String>,
        recommendedSteps: Int = 0,
        recommendedGuidance: Float = 0f,
    ) {
        val json = JSONObject().apply {
            put("id", dir.name)
            put("name", name)
            put("kind", kind.name)
            put("baseModel", baseModel)
            put("source", source)
            put("nsfw", nsfw)
            put("triggerWords", JSONArray(triggerWords))
            if (recommendedSteps > 0) put("recommendedSteps", recommendedSteps)
            if (recommendedGuidance > 0f) put("recommendedGuidance", recommendedGuidance.toDouble())
        }
        File(dir, "confusionengine.json").writeText(json.toString(2))
    }

    private fun detectFormat(dir: File): ModelFormat {
        val hasText = graph(dir, "text_encoder") != null
        val hasUnet = graph(dir, "unet") != null
        val hasDecoder = graph(dir, "vae_decoder") != null
        if (hasText && hasUnet && hasDecoder) return ModelFormat.ONNX_BUNDLE
        val hasSafetensors = dir.walkTopDown().any { it.isFile && it.extension == "safetensors" }
        return if (hasSafetensors) ModelFormat.SAFETENSORS else ModelFormat.OTHER
    }

    private fun copyDocument(document: DocumentFile, target: File) {
        if (document.isDirectory) {
            target.mkdirs()
            for (child in document.listFiles()) {
                val childName = child.name
                    ?.replace('/', '_')
                    ?.replace("..", "_")
                    ?.ifBlank { null }
                    ?: "unnamed"
                copyDocument(child, File(target, childName))
            }
        } else {
            target.parentFile?.mkdirs()
            context.contentResolver.openInputStream(document.uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Cannot read ${document.name}")
        }
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull()

    private fun uniqueId(name: String): String {
        val base = name
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('.', '_', ' ')
            .take(48)
            .ifBlank { "model" }
        var candidate = base
        var index = 2
        while (File(root, candidate).exists()) {
            candidate = "${base}_$index"
            index++
        }
        return candidate
    }
}
