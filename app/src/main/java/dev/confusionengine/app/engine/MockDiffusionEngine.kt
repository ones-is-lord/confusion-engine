package dev.confusionengine.app.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Renders a placeholder so the whole UI + safety flow can be exercised without
 * 4 GB of weights installed.
 */
class MockDiffusionEngine : DiffusionEngine {

    @Volatile
    override var isReady: Boolean = false
        private set

    // Placeholder renderer: no img2img, no LoRA, animation-free batch.
    override val capabilities = EngineCapabilities(
        label = "Mock preview",
        onDevice = true,
        img2img = false,
        lora = false,
        maxBatch = 4,
    )

    override suspend fun load(modelDir: File): Result<Unit> {
        isReady = true
        return Result.success(Unit)
    }

    override suspend fun generate(
        request: GenerationRequest,
        onProgress: (StepProgress) -> Unit,
    ): Bitmap = withContext(Dispatchers.Default) {
        val total = request.steps.coerceAtLeast(1)
        for (step in 1..total) {
            delay(70)
            onProgress(StepProgress(step, total, step * 70L))
        }
        draw(request)
    }

    override fun close() {
        isReady = false
    }

    private fun draw(request: GenerationRequest): Bitmap {
        val width = request.width
        val height = request.height
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val hue = ((request.seed % 360 + 360) % 360).toFloat()
        val paint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                Color.HSVToColor(floatArrayOf(hue, 0.45f, 0.30f)),
                Color.HSVToColor(floatArrayOf((hue + 70f) % 360f, 0.55f, 0.12f)),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = width / 24f
        }
        canvas.drawText("MOCK OUTPUT", width * 0.06f, height * 0.14f, textPaint)
        textPaint.alpha = 190

        var y = height * 0.24f
        for (line in wrap(request.prompt, 44)) {
            canvas.drawText(line, width * 0.06f, y, textPaint)
            y += textPaint.textSize * 1.35f
        }
        return bitmap
    }

    private fun wrap(text: String, maxChars: Int): List<String> {
        val lines = mutableListOf<String>()
        val builder = StringBuilder()
        for (word in text.split(' ')) {
            if (builder.isEmpty()) {
                builder.append(word)
            } else if (builder.length + 1 + word.length <= maxChars) {
                builder.append(' ').append(word)
            } else {
                lines.add(builder.toString())
                builder.setLength(0)
                builder.append(word)
            }
            if (lines.size >= 8) return lines
        }
        if (builder.isNotEmpty() && lines.size < 8) lines.add(builder.toString())
        return lines
    }
}
