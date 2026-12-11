package dev.confusionengine.app.output

import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder

/** Generation settings captured when an image was produced. */
data class GenerationRecord(
    val uri: String,
    val composedPrompt: String,
    val systemPrompt: String,
    val sessionPrompt: String,
    val primaryPrompt: String,
    val negative: String,
    val seed: Long,
    val styleId: String,
    val sizeIndex: Int,
    val steps: Int,
    val guidance: Float,
    val createdAt: Long,
)

/**
 * Sidecar metadata for saved images. MediaStore keeps the picture but not the
 * prompt, so the gallery reads generation settings from this index.
 *
 * One tab-separated record per line, fields URL-encoded so prompts may contain
 * tabs and newlines. Unreadable lines are skipped rather than failing the list.
 */
class GenerationIndex(private val file: File) {

    fun load(): Map<String, GenerationRecord> =
        runCatching { readAll() }.getOrDefault(emptyMap())

    fun record(record: GenerationRecord) {
        val all = load().toMutableMap()
        all[record.uri] = record
        write(all.values)
    }

    fun remove(uri: String) {
        val all = load().toMutableMap()
        if (all.remove(uri) != null) write(all.values)
    }

    private fun readAll(): Map<String, GenerationRecord> {
        if (!file.exists()) return emptyMap()
        return file.readLines().mapNotNull(::parse).associateBy { it.uri }
    }

    private fun write(records: Collection<GenerationRecord>) {
        val dir = file.parentFile ?: file.absoluteFile.parentFile ?: return
        dir.mkdirs()
        val tmp = File(dir, "${file.name}.tmp")
        tmp.writeText(records.joinToString("\n") { format(it) })
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText())
            tmp.delete()
        }
    }

    private fun format(record: GenerationRecord): String = listOf(
        encode(record.uri),
        encode(record.composedPrompt),
        encode(record.systemPrompt),
        encode(record.sessionPrompt),
        encode(record.primaryPrompt),
        encode(record.negative),
        record.seed.toString(),
        encode(record.styleId),
        record.sizeIndex.toString(),
        record.steps.toString(),
        record.guidance.toString(),
        record.createdAt.toString(),
    ).joinToString("\t")

    private fun parse(line: String): GenerationRecord? {
        val parts = line.split('\t')
        if (parts.size != FIELD_COUNT) return null
        return runCatching {
            GenerationRecord(
                uri = decode(parts[0]),
                composedPrompt = decode(parts[1]),
                systemPrompt = decode(parts[2]),
                sessionPrompt = decode(parts[3]),
                primaryPrompt = decode(parts[4]),
                negative = decode(parts[5]),
                seed = parts[6].toLong(),
                styleId = decode(parts[7]),
                sizeIndex = parts[8].toInt(),
                steps = parts[9].toInt(),
                guidance = parts[10].toFloat(),
                createdAt = parts[11].toLong(),
            )
        }.getOrNull()
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun decode(value: String): String = URLDecoder.decode(value, "UTF-8")

    private companion object {
        const val FIELD_COUNT = 12
    }
}
