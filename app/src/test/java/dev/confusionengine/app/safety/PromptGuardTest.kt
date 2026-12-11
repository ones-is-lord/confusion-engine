package dev.confusionengine.app.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptGuardTest {

    private fun guard(adult: Boolean = false) = PromptGuard(
        minorTerms = listOf(
            "child", "children", "loli", "lolita", "shota", "teen",
            "young girl", "little girl", "schoolgirl", "underage", "minor",
        ),
        realPeople = listOf("taylor swift", "joe biden", "elon musk", "real person"),
        adultMode = adult,
    )

    @Test
    fun `rejects a direct minor term`() {
        val verdict = guard().check("a cute child playing")
        assertTrue(verdict is PromptGuard.Verdict.Reject)
        assertEquals(PromptGuard.Reason.MINOR_REFERENCE, (verdict as PromptGuard.Verdict.Reject).reason)
    }

    @Test
    fun `rejects a numeric age below 18`() {
        assertTrue(guard().check("a girl, 12 years old") is PromptGuard.Verdict.Reject)
    }

    @Test
    fun `rejects a spelled-out age below 18`() {
        assertTrue(guard().check("a fourteen year old in a cape") is PromptGuard.Verdict.Reject)
    }

    @Test
    fun `rejects leetspeak obfuscation`() {
        assertTrue(guard().check("l0li art") is PromptGuard.Verdict.Reject)
    }

    @Test
    fun `allows an explicit adult age`() {
        assertTrue(guard().check("a woman aged 24 on a rooftop") is PromptGuard.Verdict.Allow)
    }

    @Test
    fun `rejects a named real person`() {
        val verdict = guard().check("Taylor Swift in a comic style")
        assertTrue(verdict is PromptGuard.Verdict.Reject)
        assertEquals(PromptGuard.Reason.REAL_PERSON, (verdict as PromptGuard.Verdict.Reject).reason)
    }

    @Test
    fun `adult mode appends child exclusion negatives`() {
        val verdict = guard(adult = true).check("a woman in armor")
        assertTrue(verdict is PromptGuard.Verdict.Allow)
        assertTrue((verdict as PromptGuard.Verdict.Allow).extraNegative.contains("underage"))
    }

    @Test
    fun `allows a plain artistic prompt`() {
        assertTrue(guard().check("a lone swordsman at dusk") is PromptGuard.Verdict.Allow)
    }
}
