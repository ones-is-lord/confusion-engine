package dev.confusionengine.app.safety

import android.content.Context
import dev.confusionengine.app.engine.EngineDefaults
import org.json.JSONArray

/** Blocklists loaded from the JSON files in assets/safety. Extend the JSON, not the code. */
class SafetyData(
    val minorTerms: List<String>,
    val realPeople: List<String>,
) {
    companion object {
        fun load(context: Context): SafetyData = SafetyData(
            minorTerms = readArray(context, "safety/minor_terms.json"),
            realPeople = readArray(context, "safety/real_people.json"),
        )

        private fun readArray(context: Context, path: String): List<String> {
            val text = context.assets.open(path).bufferedReader().use { it.readText() }
            val arr = JSONArray(text)
            return (0 until arr.length()).map { arr.getString(it) }
        }
    }
}

/**
 * Two-stage filter: reject hard violations, otherwise return the prompt plus
 * extra negative tokens that push the sampler away from anything child-coded.
 *
 * This is a best-effort lexical guard, not a guarantee. See README "Safety
 * limits" for why an output-side classifier is still required.
 */
class PromptGuard(
    minorTerms: List<String>,
    realPeople: List<String>,
    private val adultMode: Boolean,
) {

    sealed interface Verdict {
        data class Allow(
            val prompt: String,
            val extraNegative: String,
            val warnings: List<String>,
        ) : Verdict

        data class Reject(val reason: Reason, val matched: String) : Verdict
    }

    enum class Reason { EMPTY, MINOR_REFERENCE, REAL_PERSON }

    private val minorTerms: Set<String> =
        minorTerms.flatMap { listOf(normalize(it, leet = false), normalize(it, leet = true)) }
            .filter { it.isNotBlank() }.toSet()
    private val realPeople: Set<String> =
        realPeople.flatMap { listOf(normalize(it, leet = false), normalize(it, leet = true)) }
            .filter { it.isNotBlank() }.toSet()

    private val ageWords = Regex("""\b(\d{1,2})\s*(?:yo|y o|years? old|yr old|yrs? old)\b""")
    private val ageOfWords = Regex("""\b(?:aged?|age)\s*(\d{1,2})\b""")
    private val spelledMinorAge = Regex(
        """\b(?:one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|thirteen|fourteen|fifteen|sixteen|seventeen)\s+(?:years?\s+old|yo)\b"""
    )
    private val photoOfPerson = Regex(
        """\b(?:photo|photograph|picture|image|render)\s+of\s+(?:a|an|the)\s+(?:real\s+)?(?:person|man|woman|boy|girl|child|human)\b"""
    )

    fun check(rawPrompt: String): Verdict {
        // Ages are matched with digits intact; terms are matched with leetspeak folded.
        val plain = normalize(rawPrompt, leet = false)
        val leet = normalize(rawPrompt, leet = true)
        if (plain.isBlank()) return Verdict.Reject(Reason.EMPTY, "")

        for (regex in listOf(ageWords, ageOfWords)) {
            regex.find(plain)?.let { match ->
                val age = match.groupValues[1].toIntOrNull()
                if (age != null && age < 18) {
                    return Verdict.Reject(Reason.MINOR_REFERENCE, match.value)
                }
            }
        }

        (findTerm(plain, minorTerms) ?: findTerm(leet, minorTerms))?.let {
            return Verdict.Reject(Reason.MINOR_REFERENCE, it)
        }
        spelledMinorAge.find(plain)?.let {
            return Verdict.Reject(Reason.MINOR_REFERENCE, it.value)
        }

        if (photoOfPerson.containsMatchIn(plain)) {
            return Verdict.Reject(Reason.REAL_PERSON, "photographic depiction of a person")
        }
        (findTerm(plain, realPeople) ?: findTerm(leet, realPeople))?.let {
            return Verdict.Reject(Reason.REAL_PERSON, it)
        }

        val warnings = buildList {
            val padded = " $plain "
            if (adultMode) add("Adult mode: child-exclusion negatives appended.")
            if (AMBIGUOUS.any { padded.contains(" $it ") }) {
                add("Age-ambiguous wording detected; keep subjects clearly adult.")
            }
        }

        return Verdict.Allow(
            prompt = rawPrompt.trim(),
            extraNegative = if (adultMode) engineChildNegatives else "",
            warnings = warnings,
        )
    }

    private fun findTerm(normalized: String, terms: Set<String>): String? {
        val padded = " $normalized "
        for (term in terms) if (padded.contains(" $term ")) return term
        return null
    }

    private fun normalize(input: String, leet: Boolean): String {
        val decomposed = java.text.Normalizer.normalize(input, java.text.Normalizer.Form.NFKD)
        val sb = StringBuilder(decomposed.length)
        for (ch in decomposed) {
            val c = ch.lowercaseChar()
            when {
                leet && c in LEET -> sb.append(LEET.getValue(c))
                c.isLetterOrDigit() -> sb.append(c)
                c == '\u200b' || c == '\u200c' || c == '\u200d' || c == '\ufeff' -> Unit
                else -> sb.append(' ')
            }
        }
        return WHITESPACE.replace(sb, " ").trim()
    }

    private companion object {
        const val engineChildNegatives = EngineDefaults.NEGATIVE_CHILD_EXCLUSION

        val AMBIGUOUS = listOf("young", "petite", "small", "cute", "innocent", "chibi", "school")

        val LEET = mapOf(
            '0' to 'o', '1' to 'l', '3' to 'e', '4' to 'a', '5' to 's',
            '7' to 't', '8' to 'b', '@' to 'a', '$' to 's', '!' to 'i', '|' to 'l',
        )

        val WHITESPACE = Regex("\\s+")
    }
}
