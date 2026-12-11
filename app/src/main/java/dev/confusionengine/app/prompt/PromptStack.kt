package dev.confusionengine.app.prompt

import kotlin.math.ceil

/**
 * Three-tier prompt model:
 *  - system:  who the artist is / fixed style directive
 *  - session: continuity for a run (story, characters, page format)
 *  - primary: what this specific image should show
 */
data class PromptStack(
    val system: String = "",
    val session: String = "",
    val primary: String = "",
)

data class PromptSegment(val role: String, val text: String, val tokens: Int)

data class ComposedPrompt(
    val positive: String,
    val negative: String,
    val segments: List<PromptSegment>,
    val totalTokens: Int,
    val truncated: Boolean,
)

/**
 * CLIP only reads 77 tokens, so long session prompts silently lose information.
 * This composer gives every tier a token budget and reports what was cut, which
 * the UI surfaces *before* the user hits Generate.
 */
object PromptComposer {

    const val CLIP_TOKENS = 77

    // Budgets in approximate CLIP tokens. Sum stays under 75 to leave room for
    // BOS/EOS. Style is the strongest anchor, primary gets the most room.
    private const val STYLE_BUDGET = 22
    private const val SYSTEM_BUDGET = 10
    private const val SESSION_BUDGET = 16
    private const val PRIMARY_BUDGET = 24

    fun estimateTokens(text: String): Int {
        val words = text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
        if (words == 0) return 0
        // Roughly 1.3 CLIP tokens per word for English prose.
        return ceil(words * 1.3).toInt()
    }

    fun compose(
        stack: PromptStack,
        stylePositive: String,
        styleNegative: String,
        baseNegative: String,
        extraNegative: String = "",
        userNegative: String = "",
    ): ComposedPrompt {
        var truncated = false

        fun take(role: String, text: String, budget: Int): PromptSegment? {
            val trimmed = text.trim()
            if (trimmed.isEmpty()) return null
            val fitted = truncateWords(trimmed, budget)
            if (fitted != trimmed) truncated = true
            return PromptSegment(role, fitted, estimateTokens(fitted))
        }

        val segments = listOfNotNull(
            take("style", stylePositive, STYLE_BUDGET),
            take("system", stack.system, SYSTEM_BUDGET),
            take("session", stack.session, SESSION_BUDGET),
            take("primary", stack.primary, PRIMARY_BUDGET),
        )

        val positive = segments.joinToString(", ") { it.text }
        val negative = listOf(styleNegative, baseNegative, extraNegative, userNegative)
            .filter { it.isNotBlank() }
            .joinToString(", ")

        // Re-estimate the joined prompt: per-tier budgets are approximate, and a
        // prompt made of short words can still creep past CLIP's usable limit.
        val totalTokens = estimateTokens(positive)
        return ComposedPrompt(
            positive = positive,
            negative = negative,
            segments = segments,
            totalTokens = totalTokens,
            truncated = truncated || totalTokens > CLIP_TOKENS - 2,
        )
    }

    /** Truncates on word boundaries until the estimated token count fits. */
    fun truncateWords(text: String, maxTokens: Int): String {
        val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }
        val kept = StringBuilder()
        var tokens = 0.0
        for (word in words) {
            val next = tokens + word.length / 4.0 + 0.4
            if (next > maxTokens) break
            if (kept.isNotEmpty()) kept.append(' ')
            kept.append(word)
            tokens = next
        }
        return kept.toString().trim().ifEmpty { words.firstOrNull() ?: "" }
    }
}
