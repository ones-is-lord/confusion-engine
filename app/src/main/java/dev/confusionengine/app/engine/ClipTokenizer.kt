package dev.confusionengine.app.engine

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * CLIP byte-level BPE tokenizer.
 *
 * Expects two assets (copy from any CLIP ViT-L/14 tokenizer, e.g. the
 * `tokenizer/` folder of a diffusers SD1.5 export):
 *   assets/tokenizer/vocab.json
 *   assets/tokenizer/merges.txt
 */
class ClipTokenizer private constructor(
    private val encoder: Map<String, Int>,
    private val ranks: Map<Pair<String, String>, Int>,
    private val bosId: Int,
    private val eosId: Int,
    private val padId: Int,
    val maxLength: Int,
) {

    fun encode(text: String): LongArray {
        val ids = ArrayList<Int>(maxLength)
        ids.add(bosId)

        val cleaned = WHITESPACE.replace(clean(text), " ").trim().lowercase()
        outer@ for (match in PATTERN.findAll(cleaned)) {
            val bytes = match.value.toByteArray(Charsets.UTF_8)
            val mapped = buildString(bytes.size) {
                for (b in bytes) append(BYTE_TO_UNICODE[b.toInt() and 0xFF])
            }
            for (piece in bpe(mapped)) {
                val id = encoder[piece] ?: continue
                ids.add(id)
                if (ids.size >= maxLength - 1) break@outer
            }
        }

        ids.add(eosId)
        while (ids.size < maxLength) ids.add(padId)
        return LongArray(maxLength) { ids[it].toLong() }
    }

    private fun bpe(token: String): List<String> {
        if (token.isEmpty()) return emptyList()
        var word = token.map { it.toString() }.toMutableList()
        word[word.lastIndex] = word.last() + "</w>"
        if (word.size == 1) return word

        while (true) {
            var bestRank = Int.MAX_VALUE
            var best: Pair<String, String>? = null
            for (i in 0 until word.size - 1) {
                val pair = word[i] to word[i + 1]
                val rank = ranks[pair]
                if (rank != null && rank < bestRank) {
                    bestRank = rank
                    best = pair
                }
            }
            val pair = best ?: break

            val merged = ArrayList<String>(word.size)
            var i = 0
            while (i < word.size) {
                if (i < word.size - 1 && word[i] == pair.first && word[i + 1] == pair.second) {
                    merged.add(pair.first + pair.second)
                    i += 2
                } else {
                    merged.add(word[i])
                    i++
                }
            }
            word = merged
            if (word.size == 1) break
        }
        return word
    }

    private fun clean(input: String): String = buildString(input.length) {
        for (c in input) {
            when {
                c.isWhitespace() -> append(' ')
                c.isISOControl() -> Unit
                else -> append(c)
            }
        }
    }

    companion object {
        fun load(context: Context, assetDir: String = "tokenizer"): ClipTokenizer {
            val vocabText = context.assets.open("$assetDir/vocab.json")
                .bufferedReader().use { it.readText() }
            val mergesText = context.assets.open("$assetDir/merges.txt")
                .bufferedReader().use { it.readText() }
            return parse(vocabText, mergesText)
        }

        /** Lets a model bundle carry its own tokenizer/ folder instead of requiring a rebuild. */
        fun load(dir: File): ClipTokenizer {
            val vocab = File(dir, "vocab.json")
            val merges = File(dir, "merges.txt")
            require(vocab.isFile && merges.isFile) {
                "Tokenizer folder must contain vocab.json and merges.txt"
            }
            return parse(
                vocab.bufferedReader().use { it.readText() },
                merges.bufferedReader().use { it.readText() },
            )
        }

        private fun parse(vocabText: String, mergesText: String): ClipTokenizer {
            val vocab = JSONObject(vocabText)
            val encoder = HashMap<String, Int>(vocab.length())
            for (key in vocab.keys()) encoder[key] = vocab.getInt(key)

            val ranks = HashMap<Pair<String, String>, Int>()
            var rank = 0
            mergesText.lineSequence().forEach { line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
                val parts = trimmed.split(' ')
                if (parts.size < 2) return@forEach
                ranks[parts[0] to parts[1]] = rank++
            }

            return ClipTokenizer(
                encoder = encoder,
                ranks = ranks,
                bosId = encoder["<|startoftext|>"] ?: 49406,
                eosId = encoder["<|endoftext|>"] ?: 49407,
                padId = encoder["<|endoftext|>"] ?: 49407,
                maxLength = 77,
            )
        }

        private val WHITESPACE = Regex("\\s+")

        // CLIP's pre-tokenizer pattern (HF CLIPTokenizer).
        private val PATTERN = Regex(
            """<\|startoftext\|>|<\|endoftext\|>|'s|'t|'re|'ve|'m|'ll|'d|[\p{L}]+|[\p{N}]|[^\s\p{L}\p{N}]+""",
            RegexOption.IGNORE_CASE,
        )

        // GPT-2 / CLIP bytes-to-unicode table.
        private val BYTE_TO_UNICODE: Array<String> by lazy {
            val bytes = ArrayList<Int>(256)
            for (b in '!'.code..'~'.code) bytes.add(b)
            for (b in 0xA1..0xAC) bytes.add(b)
            for (b in 0xAE..0xFF) bytes.add(b)

            val codepoints = ArrayList<Int>(bytes)
            var extra = 0
            for (b in 0..255) {
                if (b !in bytes) {
                    bytes.add(b)
                    codepoints.add(256 + extra)
                    extra++
                }
            }

            val table = arrayOfNulls<String>(256)
            for (i in bytes.indices) table[bytes[i]] = codepoints[i].toChar().toString()
            @Suppress("UNCHECKED_CAST")
            table as Array<String>
        }
    }
}
