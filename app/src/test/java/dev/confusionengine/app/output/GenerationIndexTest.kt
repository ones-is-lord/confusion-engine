package dev.confusionengine.app.output

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GenerationIndexTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun index() = GenerationIndex(File(folder.root, "generation_index.tsv"))

    private fun record(
        uri: String = "content://media/external/images/media/1",
        prompt: String = "a lone courier on a rooftop",
    ) = GenerationRecord(
        uri = uri,
        composedPrompt = prompt,
        systemPrompt = "system tier",
        sessionPrompt = "session tier",
        primaryPrompt = "image tier",
        negative = "blurry",
        seed = 123456789L,
        styleId = "anime_cel",
        sizeIndex = 1,
        steps = 28,
        guidance = 7.5f,
        createdAt = 1_700_000_000_000L,
    )

    @Test
    fun `missing file loads as empty`() {
        assertTrue(index().load().isEmpty())
    }

    @Test
    fun `record round-trips every field`() {
        val index = index()
        val original = record()
        index.record(original)

        val loaded = index.load().getValue(original.uri)
        assertEquals(original, loaded)
    }

    @Test
    fun `prompts containing tabs, newlines, and unicode survive`() {
        val index = index()
        val original = record(prompt = "line one\tline two\nline three — ünïcode 日本語")
        index.record(original)

        assertEquals(original.composedPrompt, index.load().getValue(original.uri).composedPrompt)
    }

    @Test
    fun `recording the same uri replaces the earlier entry`() {
        val index = index()
        index.record(record(prompt = "first"))
        index.record(record(prompt = "second"))

        val all = index.load()
        assertEquals(1, all.size)
        assertEquals("second", all.getValue(record().uri).composedPrompt)
    }

    @Test
    fun `remove deletes only the requested entry`() {
        val index = index()
        index.record(record(uri = "a"))
        index.record(record(uri = "b"))

        index.remove("a")

        val all = index.load()
        assertEquals(setOf("b"), all.keys)
    }

    @Test
    fun `malformed lines are skipped instead of failing the whole index`() {
        val file = File(folder.root, "generation_index.tsv")
        val index = GenerationIndex(file)
        index.record(record(uri = "kept"))
        file.appendText("\nnot-a-record\n")

        val all = index.load()
        assertEquals(setOf("kept"), all.keys)
    }
}
